package io.wotori.family;

import android.net.Network;
import android.os.Handler;
import android.os.Looper;
import java.io.*;
import java.net.URL;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.IntConsumer;
import javax.net.ssl.HttpsURLConnection;

/** One immutable endpoint and one foreground lifetime. Never reuse a stopped mailbox. */
abstract class Mailbox {
    static final int LIMIT=12_000_000;
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private final Handler ui=new Handler(Looper.getMainLooper());
    private final MainActivity a;
    private final File[] folders;
    private volatile boolean stopped;
    private volatile HttpsURLConnection inFlight;
    private boolean polling;
    private int state=R.string.checking;

    Mailbox(MainActivity a,File[] folders){
        this.a=a;
        this.folders=folders;
    }

    static final class GroupUnavailable extends IOException {}

    abstract int verify() throws Exception;
    abstract void upload(File file,int who,boolean movie) throws Exception;
    abstract int receive() throws Exception;

    final void guard() throws IOException {
        if(stopped || Thread.currentThread().isInterrupted())throw new InterruptedIOException();
    }

    final HttpsURLConnection connect(String url) throws Exception {
        guard();
        Network network=Vpn.active(a);
        if(network==null)throw new IOException();
        HttpsURLConnection c=(HttpsURLConnection)network.openConnection(new URL(url));
        c.setConnectTimeout(6000);
        c.setReadTimeout(45000);
        c.setUseCaches(false);
        c.setInstanceFollowRedirects(false);
        inFlight=c;
        guard();
        return c;
    }

    final void download(HttpsURLConnection c,int parent,String name) throws Exception {
        File dest=new File(folders[parent],name);
        if(dest.exists())return;
        File part=File.createTempFile("incoming",".part",folders[parent]);
        try{
            try(InputStream in=c.getInputStream();OutputStream out=new FileOutputStream(part)){
                byte[] buf=new byte[8192];
                int count=0,len;
                while((len=in.read(buf))!=-1){
                    guard();
                    count+=len;
                    if(count>LIMIT)throw new IOException();
                    out.write(buf,0,len);
                }
                if(count==0 || c.getContentLengthLong()>0 && count!=c.getContentLengthLong())throw new IOException();
            }
            guard();
            if(!part.renameTo(dest))throw new IOException();
        }finally{part.delete();}
    }

    final void stop(){
        stopped=true;
        ui.removeCallbacksAndMessages(null);
        worker.shutdownNow();
        HttpsURLConnection c=inFlight;
        if(c!=null)new Thread(c::disconnect,"close-mailbox").start();
    }

    final String status(){
        return a.getString(Vpn.active(a)==null?R.string.need_vpn:state);
    }

    final void verify(IntConsumer result){
        if(stopped)return;
        if(Vpn.active(a)==null){result.accept(R.string.need_vpn);return;}
        worker.execute(()->{
            int message;
            try{guard();message=verify();}catch(Exception e){message=R.string.check_failed;}
            int outcome=message;
            ui.post(()->{if(!stopped)result.accept(outcome);});
        });
    }

    final void send(File f,int who,boolean movie){
        if(stopped || who<0 || who>1 || !folders[who].equals(f.getParentFile())
                || !f.getName().startsWith("local-"))return;
        if(Vpn.active(a)==null){a.toast(a.getString(R.string.offline_saved));return;}
        a.toast(a.getString(R.string.sending));
        worker.execute(()->{
            try{
                guard();
                upload(f,who,movie);
                ui.post(()->{if(!stopped)a.toast(a.getString(R.string.sent,a.messaging.to(who)));});
            }catch(GroupUnavailable e){
                ui.post(()->{if(!stopped)a.toast(a.getString(R.string.no_group_send));});
            }catch(Exception e){
                ui.post(()->{if(!stopped)a.toast(a.getString(R.string.no_ack));});
            }
        });
    }

    private final Runnable tick=this::check;
    final void check(){
        if(stopped || polling)return;
        ui.removeCallbacks(tick);
        polling=true;
        worker.execute(()->{
            int result;
            try{guard();result=receive();}catch(Exception e){result=-2;}
            int parent=result;
            ui.post(()->{
                if(stopped)return;
                polling=false;
                state=parent==-2?R.string.offline:R.string.connected;
                if(parent>=0){
                    a.toast(a.getString(R.string.new_message,a.name(parent)));
                    a.refreshChat();
                }
                a.updateStatus();
                ui.postDelayed(tick,parent>=0?1000:30000);
            });
        });
    }
}
