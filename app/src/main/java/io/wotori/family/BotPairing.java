package io.wotori.family;

import android.net.Network;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.URL;
import java.util.function.Consumer;
import javax.net.ssl.HttpsURLConnection;
import org.json.JSONObject;

/** A parent explicitly asks to read pending commands. Never acknowledge or send updates here. */
final class BotPairing {
    static void find(MainActivity a,String token,String code,boolean group,Consumer<MessageRoute.Family> callback){
        Network vpn=Vpn.active(a);
        if(vpn==null || !FamilyBot.valid(token)){
            callback.accept(null);
            return;
        }
        new Thread(()->{
            MessageRoute.Family match=null;
            try{
                URL url=new URL("https://api.telegram.org/bot"+token+"/getUpdates?limit=100&timeout=0");
                HttpsURLConnection c=(HttpsURLConnection)vpn.openConnection(url);
                c.setConnectTimeout(6000);
                c.setReadTimeout(10000);
                c.setInstanceFollowRedirects(false);
                c.setUseCaches(false);
                try(InputStream stream=c.getInputStream();ByteArrayOutputStream bytes=new ByteArrayOutputStream()){
                    byte[] buffer=new byte[8192];
                    int n;
                    while((n=stream.read(buffer))!=-1){
                        if(bytes.size()+n>2_000_000)throw new java.io.IOException();
                        bytes.write(buffer,0,n);
                    }
                    JSONObject json=new JSONObject(bytes.toString("UTF-8"));
                    if(json.getBoolean("ok"))match=BotPolicy.pair(json.getJSONArray("result"),code,group);
                }finally{c.disconnect();}
            }catch(Exception ignored){/* Never log a URL containing a bot credential. */}
            MessageRoute.Family result=match;
            a.runOnUiThread(()->callback.accept(result));
        },"check-family-ids").start();
    }
}
