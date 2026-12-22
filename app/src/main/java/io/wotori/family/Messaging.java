package io.wotori.family;

import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.net.Uri;
import java.io.File;
import java.util.UUID;
import java.util.function.IntConsumer;

/** The only message dispatcher. Calls use their own settings. */
final class Messaging {
    private final MainActivity a;
    private final SharedPreferences prefs;
    private final Kiosk kiosk;
    private final Vault relayKey;
    private Mailbox mailbox;
    private AlertDialog prompt;
    private boolean foreground;
    private MessageRoute mode;

    Messaging(MainActivity a,Kiosk kiosk){
        this.a=a;
        this.kiosk=kiosk;
        prefs=a.getSharedPreferences("parent",0);
        relayKey=new Vault(prefs,"","family-relay");
        // Do not send old, unclassified recordings after an upgrade.
        mode=MessageRoute.read(prefs.getString("route",prefs.contains("url")?
                MessageRoute.LOCAL.name():null));
    }

    MessageRoute mode(){return mode;}
    String address(){return prefs.getString("url","");}
    String phone(int parent){return prefs.getString("direct"+parent,"");}
    boolean shared(){return false;}
    String to(int parent){return shared()?a.getString(R.string.family_to):a.to(parent);}
    boolean sends(){return mailbox!=null;}

    File directory(int parent){
        File dir=(mode==MessageRoute.DIRECT?MessageRoute.LOCAL:mode).folder(a.getFilesDir(),prefs.getString("profile-"+mode,"default"),parent);
        dir.mkdirs();
        return dir;
    }

    private void activate(MessageRoute route,SharedPreferences.Editor edit,boolean changed){
        stop();
        if(changed)edit.putString("profile-"+route,UUID.randomUUID().toString());
        edit.putString("route",route.name()).apply();
        mode=route;
        start();
        a.home();
    }

    void local(){activate(MessageRoute.LOCAL,prefs.edit(),false);}

    boolean direct(String mom,String dad){
        if(!CallPlan.valid(mom)||!CallPlan.valid(dad)||mom.equals(dad))return false;
        boolean changed=!mom.equals(phone(0)) || !dad.equals(phone(1));
        activate(MessageRoute.DIRECT,prefs.edit().putString("direct0",mom).putString("direct1",dad),changed);
        return true;
    }

    boolean relay(String url,String key){
        if(!url.matches("https://[a-zA-Z0-9.-]+(:[0-9]{1,5})?"))return false;
        boolean changed=!url.equals(address()) || !key.isEmpty();
        SharedPreferences.Editor edit=prefs.edit();
        if(changed){
            if(!key.matches("[0-9a-f]{64}"))return false;
            try{relayKey.store(edit,url,key);}catch(Exception e){return false;}
        }
        activate(MessageRoute.RELAY,edit.putString("url",url),changed);
        return true;
    }

    void forget(MessageRoute target){
        SharedPreferences.Editor edit=prefs.edit();
        if(target==MessageRoute.RELAY){relayKey.clear(edit);edit.remove("url");}
        if(target==MessageRoute.DIRECT)edit.remove("direct0").remove("direct1");
        if(mode==target)activate(MessageRoute.LOCAL,edit,false);
        else edit.apply();
    }

    void resume(){foreground=true;start();}
    void pause(){
        foreground=false;
        if(prompt!=null){prompt.dismiss();prompt=null;}
        stop();
    }
    private void stop(){
        if(mailbox!=null){mailbox.stop();mailbox=null;}
    }
    private void start(){
        if(!foreground || mailbox!=null)return;
        if(mode==MessageRoute.RELAY && !address().isEmpty()){
            mailbox=new Relay(a,new File[]{directory(0),directory(1)},address(),relayKey);
        }
        check();
    }
    void check(){if(mailbox!=null)mailbox.check();}
    void verify(IntConsumer callback){if(mailbox!=null)mailbox.verify(callback);}
    void send(File file,int who,boolean movie){if(mailbox!=null)mailbox.send(file,who,movie);}

    boolean directConfigured(){return mode==MessageRoute.DIRECT && CallPlan.valid(phone(0)) && CallPlan.valid(phone(1));}
    String status(){
        if(mailbox!=null)return mailbox.status();
        if(directConfigured())return a.getString(kiosk.locked()||kiosk.enabled()?R.string.direct_locked:R.string.personal);
        return a.getString(R.string.mode_demo);
    }

    /** External client handles both composing and receiving. Never share files or launch it from kiosk. */
    boolean openChat(int who){
        if(!directConfigured())return false;
        if(kiosk.enabled() || kiosk.locked()){a.toast(a.getString(R.string.direct_locked));return true;}
        String number=phone(who);
        prompt=new AlertDialog.Builder(a).setTitle(a.getString(R.string.chat_with,a.name(who)))
                .setMessage(R.string.chat_warning)
                .setNegativeButton(R.string.back,null).setPositiveButton(R.string.open_chat,(d,i)->{
                    if(!foreground || !directConfigured() || !number.equals(phone(who)) || kiosk.enabled() || kiosk.locked())return;
                    if(Vpn.active(a)==null){a.toast(a.getString(R.string.need_vpn));return;}
                    try{
                        var intent=TelegramClient.find(a,Uri.parse("tg://resolve?phone="+number.substring(1)));
                        if(intent==null){a.toast(a.getString(R.string.need_client));return;}
                        a.startActivity(intent);
                    }catch(RuntimeException e){a.toast(a.getString(R.string.need_client));}
                }).show();
        return true;
    }
}
