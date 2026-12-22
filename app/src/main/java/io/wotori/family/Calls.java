package io.wotori.family;

import android.Manifest;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.telecom.TelecomManager;
import java.util.EnumMap;

import static io.wotori.family.CallPlan.*;

final class Calls {
    private interface Dialer { void start(CallPlan plan); }
    private final EnumMap<Provider,Dialer> dialers=new EnumMap<>(Provider.class);
    private final MainActivity a;
    private final Kiosk kiosk;
    private final SharedPreferences prefs;
    private AlertDialog prompt;

    Calls(MainActivity a,Kiosk kiosk){
        this.a=a;
        this.kiosk=kiosk;
        prefs=a.getSharedPreferences("parent",0);
        dialers.put(Provider.SIM,this::sim);
        dialers.put(Provider.TELEGRAM,this::telegram);
    }

    Provider audio(){
        return Provider.valueOf(prefs.getString("audioProvider",Provider.SIM.name()));
    }

    CallPlan plan(int who,Mode mode){
        return new CallPlan(mode,prefs.getString("tel"+who,""),audio(),
                prefs.getBoolean("real",false),prefs.getBoolean("videoCalls",false),
                kiosk.enabled() || kiosk.locked());
    }

    void close(){
        if(prompt!=null){prompt.dismiss();prompt=null;}
    }

    void confirm(int who,Mode mode){
        close();
        CallPlan plan=plan(who,mode);
        int title=mode==Mode.VIDEO?R.string.video_confirm:R.string.call_confirm;
        int message=!plan.live?R.string.simulated_call:
                plan.provider==Provider.SIM?R.string.real_call:R.string.open_telegram;
        prompt=new AlertDialog.Builder(a).setTitle(a.getString(title,a.to(who)))
                .setMessage(message)
                .setNegativeButton(R.string.back,null).setPositiveButton(R.string.yes,(d,i)->{
                    if(!plan.live){a.toast(a.getString(R.string.trial));return;}
                    CallPlan current=plan(who,mode);
                    if(!current.live || current.provider!=plan.provider || !current.number.equals(plan.number))return;
                    try{dialers.get(plan.provider).start(plan);}
                    catch(RuntimeException e){a.toast(a.getString(R.string.call_failed));}
                }).show();
    }

    private void sim(CallPlan plan){
        if(a.checkSelfPermission(Manifest.permission.CALL_PHONE)!=PackageManager.PERMISSION_GRANTED){
            a.requestPermissions(new String[]{Manifest.permission.CALL_PHONE},11);
            return;
        }
        a.getSystemService(TelecomManager.class).placeCall(Uri.fromParts("tel",plan.number,null),null);
    }

    private Intent telegramIntent(Uri uri){
        for(String pkg:new String[]{"org.telegram.messenger","org.telegram.messenger.web"}){
            Intent intent=new Intent(Intent.ACTION_VIEW,uri).setPackage(pkg);
            if(intent.resolveActivity(a.getPackageManager())!=null)return intent;
        }
        return null;
    }

    boolean installed(){return telegramIntent(Uri.parse("tg://call"))!=null;}

    private void telegram(CallPlan plan){
        Intent intent=telegramIntent(Uri.parse(plan.telegramUri()));
        if(intent==null){a.toast(a.getString(R.string.no_telegram));return;}
        if(!a.relay.hasVpn()){a.toast(a.getString(R.string.need_vpn));return;}
        a.startActivity(intent);
    }
}
