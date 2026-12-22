package io.wotori.family;

import android.content.SharedPreferences;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.os.Handler;
import android.os.Looper;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;

import java.io.*;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.spec.GCMParameterSpec;
import javax.net.ssl.HttpsURLConnection;

/** Optional foreground-only transport. No direct Telegram access on the phone. */
final class Relay {
    private static final ExecutorService IO=Executors.newSingleThreadExecutor();
    private static final int LIMIT=12_000_000;
    private final MainActivity a;
    private final Handler ui=new Handler(Looper.getMainLooper());
    private final SharedPreferences prefs;
    private boolean resumed, checking;
    private int state=R.string.checking;

    Relay(MainActivity activity){
        a=activity;
        prefs=a.getSharedPreferences("parent",0);
    }

    boolean enabled(){return !address().isEmpty();}
    String address(){return prefs.getString("url","");}
    String status(){return vpn()==null?a.getString(R.string.need_vpn):a.getString(state);}

    private Cipher cipher(byte[] iv) throws Exception {
        String alias="family-relay";
        KeyStore store=KeyStore.getInstance("AndroidKeyStore");
        store.load(null);
        if(iv==null && !store.containsAlias(alias)){
            KeyGenerator gen=KeyGenerator.getInstance("AES","AndroidKeyStore");
            gen.init(new KeyGenParameterSpec.Builder(alias,KeyProperties.PURPOSE_ENCRYPT|KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build());
            gen.generateKey();
        }
        Cipher c=Cipher.getInstance("AES/GCM/NoPadding");
        if(iv==null)c.init(Cipher.ENCRYPT_MODE,store.getKey(alias,null));
        else c.init(Cipher.DECRYPT_MODE,store.getKey(alias,null),new GCMParameterSpec(128,iv));
        return c;
    }

    boolean configure(String url,String key){
        if(url.isEmpty() && key.isEmpty()){
            prefs.edit().remove("url").remove("token").remove("iv").apply();
            return true;
        }
        if(url.equals(address())&&key.isEmpty())return true;
        if(!url.matches("https://[a-zA-Z0-9.-]+(:[0-9]{1,5})?")||!key.matches("[0-9a-f]{64}"))return false;
        try {
            Cipher c=cipher(null);
            c.updateAAD(url.getBytes(StandardCharsets.UTF_8));
            byte[] blob=c.doFinal(key.getBytes(StandardCharsets.US_ASCII));
            prefs.edit().putString("url",url).putString("token",Base64.encodeToString(blob,Base64.NO_WRAP))
                    .putString("iv",Base64.encodeToString(c.getIV(),Base64.NO_WRAP)).apply();
            state=R.string.checking;
            check();
            return true;
        } catch(Exception ex){return false;}
    }

    boolean hasVpn(){return vpn()!=null;}

    void verify(java.util.function.IntConsumer result){
        String url=address();
        if(url.isEmpty()){result.accept(R.string.relay_missing);return;}
        if(!hasVpn()){result.accept(R.string.need_vpn);return;}
        IO.execute(()->{
            int message;
            try{
                HttpsURLConnection conn=connect(url,"/check");
                try{
                    int code=conn.getResponseCode();
                    String parent=conn.getHeaderField("X-Parent");
                    if(code==204)message=R.string.bot_ready;
                    else if(code==401)message=R.string.key_rejected;
                    else if(code==502 && "0".equals(parent))message=R.string.check_mom;
                    else if(code==502 && "1".equals(parent))message=R.string.check_dad;
                    else message=R.string.check_failed;
                }finally{conn.disconnect();}
            }catch(Exception ex){message=R.string.check_failed;}
            final int outcome=message;
            ui.post(()->{if(resumed && url.equals(address()))result.accept(outcome);});
        });
    }

    private Network vpn(){
        ConnectivityManager cm=a.getSystemService(ConnectivityManager.class);
        Network n=cm.getActiveNetwork();
        NetworkCapabilities caps=cm.getNetworkCapabilities(n);
        return caps!=null && caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)?n:null;
    }

    private HttpsURLConnection connect(String url,String path) throws Exception {
        Network n=vpn();
        if(n==null || url.isEmpty() || !url.equals(address()))throw new IOException();
        Cipher c=cipher(Base64.decode(prefs.getString("iv",""),Base64.NO_WRAP));
        c.updateAAD(url.getBytes(StandardCharsets.UTF_8));
        byte[] key=c.doFinal(Base64.decode(prefs.getString("token",""),Base64.NO_WRAP));
        HttpsURLConnection conn=(HttpsURLConnection)n.openConnection(new URL(url+path));
        conn.setConnectTimeout(6000);
        conn.setReadTimeout(45000);
        conn.setInstanceFollowRedirects(false);
        conn.setUseCaches(false);
        conn.setRequestProperty("Authorization","Bearer "+new String(key,StandardCharsets.US_ASCII));
        return conn;
    }

    private void post(String url,String path,File f) throws Exception {
        HttpsURLConnection conn=connect(url,path);
        try {
            conn.setRequestMethod("POST");
            conn.setDoOutput(true);
            conn.setFixedLengthStreamingMode(f==null?0:f.length());
            conn.setRequestProperty("Content-Type","application/octet-stream");
            try(OutputStream out=conn.getOutputStream()){
                if(f!=null)java.nio.file.Files.copy(f.toPath(),out);
            }
            if(conn.getResponseCode()!=200)throw new IOException();
        }finally{conn.disconnect();}
    }

    void send(File f,int who,boolean movie){
        String url=address();
        if(vpn()==null){
            a.toast(a.getString(R.string.offline_saved));
            return;
        }
        a.toast(a.getString(R.string.sending));
        IO.execute(()->{
            try {
                post(url,"/out/"+who+"/"+(movie?"video":"voice"),f);
                ui.post(()->{if(resumed)a.toast(a.getString(R.string.sent,a.to(who)));});
            } catch(Exception e){
                ui.post(()->{if(resumed)a.toast(a.getString(R.string.no_ack));});
            }
        });
    }

    private int receive(String url) throws Exception {
        HttpsURLConnection conn=connect(url,"/next");
        String id;
        int parent;
        try{
            if(conn.getResponseCode()==204)return -1;
            if(conn.getResponseCode()!=200)throw new IOException();
            id=conn.getHeaderField("X-Id");
            parent=Integer.parseInt(conn.getHeaderField("X-Parent"));
            String type=conn.getHeaderField("X-Kind");
            if(id==null||!id.matches("[0-9]{1,15}") || parent<0 || parent>1 ||
                    !("video".equals(type)||"voice".equals(type)))throw new IOException();
            File dir=Notes.directory(a,parent);
            File dest=new File(dir,"in-"+id+(type.equals("video")?".mp4":".m4a"));
            if(!dest.exists()){
                File part=File.createTempFile("incoming",".part",dir);
                try {
                    try(InputStream in=conn.getInputStream(); OutputStream out=new FileOutputStream(part)){
                        byte[] buf=new byte[8192];
                        int count=0,len;
                        while((len=in.read(buf))!=-1){
                            count+=len;
                            if(count>LIMIT)throw new IOException();
                            out.write(buf,0,len);
                        }
                        if(count==0 || conn.getContentLengthLong()>0 && count!=conn.getContentLengthLong())
                            throw new IOException();
                    }
                    if(!part.renameTo(dest))throw new IOException();
                }finally{part.delete();}
            }
        } finally {conn.disconnect();}
        post(url,"/ack/"+id,null);
        return parent;
    }

    void resume(){resumed=true;check();}
    void pause(){resumed=false;ui.removeCallbacks(tick);}
    private final Runnable tick=this::check;

    void check(){
        if(!resumed || !enabled() || checking)return;
        ui.removeCallbacks(tick);
        checking=true;
        String url=address();
        IO.execute(()->{
            try {
                int parent=receive(url);
                ui.post(()->{
                    state=R.string.connected;
                    if(parent>=0 && resumed)a.toast(a.getString(R.string.new_message,a.name(parent)));
                    finish(parent>=0?1000:30000);
                });
            }catch(Exception e){ui.post(()->{state=R.string.offline;finish(30000);});}
        });
    }

    private void finish(int delay){
        checking=false;
        if(!resumed)return;
        a.updateStatus();
        ui.postDelayed(tick,delay);
    }
}
