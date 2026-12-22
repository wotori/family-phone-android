package io.wotori.family;

import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.text.InputType;
import android.util.Base64;
import android.view.WindowManager;
import android.widget.*;

import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import java.security.MessageDigest;
import javax.crypto.*;

import static io.wotori.family.MainActivity.*;

final class Parents {
    private final MainActivity a;
    private final SharedPreferences prefs;
    private final Kiosk kiosk;
    private AlertDialog active;
    private int pendingLanguage;

    Parents(MainActivity a,Kiosk kiosk) {
        this.a=a;
        this.kiosk=kiosk;
        prefs=a.getSharedPreferences("parent",0);
    }

    private byte[] proof(String pin,boolean create) throws Exception {
        KeyStore store=KeyStore.getInstance("AndroidKeyStore");
        store.load(null);
        if(create && !store.containsAlias("parent")){
            KeyGenerator kg=KeyGenerator.getInstance("HmacSHA256","AndroidKeyStore");
            kg.init(new KeyGenParameterSpec.Builder("parent",KeyProperties.PURPOSE_SIGN)
                    .setDigests(KeyProperties.DIGEST_SHA256).build());
            kg.generateKey();
        }
        Mac mac=Mac.getInstance("HmacSHA256");
        mac.init(store.getKey("parent",null));
        return mac.doFinal(pin.getBytes(StandardCharsets.UTF_8));
    }

    private EditText field(LinearLayout p,String hint,int type,String value){
        EditText e=new EditText(a);
        e.setHint(hint);
        e.setTextSize(16);
        e.setInputType(type);
        e.setSingleLine(true);
        e.setText(value);
        e.setImportantForAutofill(android.view.View.IMPORTANT_FOR_AUTOFILL_NO);
        p.addView(e,-1,-2);
        return e;
    }

    void close(){ if(active!=null){active.dismiss();active=null;} }

    private AlertDialog dialog(String title,LinearLayout p,String positive){
        close();
        ScrollView sc=new ScrollView(a);
        int pad=a.dp(18);
        p.setPadding(pad,pad,pad,0);
        sc.addView(p);
        active=new AlertDialog.Builder(a).setTitle(title).setView(sc)
                .setNegativeButton(a.getString(R.string.back),null).setPositiveButton(positive,null).create();
        active.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        active.show();
        return active;
    }

    void unlock(){
        boolean first=!prefs.contains("pin");
        LinearLayout p=a.column();
        int type=InputType.TYPE_CLASS_NUMBER|InputType.TYPE_NUMBER_VARIATION_PASSWORD;
        EditText pin=field(p,a.getString(R.string.pin_digits),type,"");
        EditText again=first?field(p,a.getString(R.string.pin_repeat),type,""):null;
        AlertDialog d=dialog(first?a.getString(R.string.pin_create):a.getString(R.string.pin_title),p,a.getString(R.string.unlock));
        d.getButton(-1).setOnClickListener(v->{
            long now=System.currentTimeMillis();
            if(prefs.getLong("blocked",0)>now){a.toast(a.getString(R.string.wait));return;}
            String s=pin.getText().toString();
            if(!s.matches("[0-9]{6}") || first&&!s.equals(again.getText().toString())){
                pin.setError(a.getString(first?R.string.pin_match:R.string.pin_invalid));return;
            }
            try {
                byte[] code=proof(s,first);
                if(!first && !MessageDigest.isEqual(code,Base64.decode(prefs.getString("pin",""),Base64.NO_WRAP))){
                    int attempts=prefs.getInt("errors",0)+1;
                    prefs.edit().putInt("errors",attempts%5).putLong("blocked",attempts>=5?now+30000:0).apply();
                    pin.setText("");pin.setError(a.getString(R.string.pin_wrong));return;
                }
                prefs.edit().putString("pin",Base64.encodeToString(code,Base64.NO_WRAP))
                        .remove("errors").remove("blocked").apply();
                pendingLanguage=Languages.selected(a);
                edit();
            }catch(Exception e){a.toast(a.getString(R.string.keystore_error));}
        });
    }

    private void edit(){
        LinearLayout p=a.column();
        TextView caption=a.label(a.getString(R.string.language),16,INK,true);
        Spinner languages=new Spinner(a);
        languages.setId(android.view.View.generateViewId());
        caption.setLabelFor(languages.getId());
        languages.setPrompt(a.getString(R.string.language));
        String[] labels={a.getString(R.string.system_language),"Русский","English","简体中文"};
        ArrayAdapter<String> adapter=new ArrayAdapter<>(a,android.R.layout.simple_spinner_item,labels);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        languages.setAdapter(adapter);
        languages.setSelection(pendingLanguage);
        p.addView(caption,-1,-2);
        p.addView(languages,-1,a.dp(48));
        p.addView(a.action(a.getString(R.string.call_settings),0xffa9e7cc,()->{
            pendingLanguage=languages.getSelectedItemPosition();
            configureCalls();
        }),-1,-2);
        spacer(p);
        p.addView(a.action(a.getString(R.string.relay_settings),0xffe1d3fa,()->{
            pendingLanguage=languages.getSelectedItemPosition();
            configureRelay();
        }),-1,-2);
        spacer(p);
        if(kiosk.owner()){
            boolean on=kiosk.enabled()||kiosk.locked();
            p.addView(a.action(on?a.getString(R.string.exit_kiosk):a.getString(R.string.setup_kiosk),0xffb7dbfc,()->{
                close();
                if(on){kiosk.exit();a.home();}
                else confirmKiosk();
            }),-1,-2);
        }else p.addView(a.label(a.getString(R.string.owner_required),14,INK,false),-1,a.dp(50));
        AlertDialog d=dialog(a.getString(R.string.parents),p,a.getString(R.string.save));
        d.getButton(-1).setOnClickListener(v->{
            close();a.home();
            Languages.apply(a,languages.getSelectedItemPosition());
        });
    }

    private void spacer(LinearLayout p){p.addView(new Space(a),-1,a.dp(8));}

    private void configureCalls(){
        LinearLayout p=a.column();
        p.addView(a.label(a.getString(R.string.numbers),15,INK,true));
        EditText[] numbers=new EditText[2];
        for(int i=0;i<2;i++){
            p.addView(a.label(a.name(i),14,INK,true));
            numbers[i]=field(p,"+…",InputType.TYPE_CLASS_PHONE,prefs.getString("tel"+i,""));
            numbers[i].setContentDescription(a.name(i));
        }
        CheckBox voice=new CheckBox(a);
        voice.setText(R.string.sim_calls);
        voice.setChecked(prefs.getBoolean("real",false));
        p.addView(voice,-1,-2);
        TextView caption=a.label(a.getString(R.string.voice_provider),15,INK,true);
        Spinner audio=new Spinner(a);
        audio.setId(android.view.View.generateViewId());
        caption.setLabelFor(audio.getId());
        audio.setPrompt(a.getString(R.string.voice_provider));
        CallPlan.Provider[] providers=CallPlan.Provider.values();
        ArrayAdapter<String> choices=new ArrayAdapter<>(a,android.R.layout.simple_spinner_item,new String[]{"SIM","Telegram"});
        choices.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        audio.setAdapter(choices);
        audio.setSelection(a.calls.audio().ordinal());
        p.addView(caption,-1,-2);
        p.addView(audio,-1,a.dp(48));
        CheckBox video=new CheckBox(a);
        video.setText(R.string.video_calls);
        video.setChecked(prefs.getBoolean("videoCalls",false));
        p.addView(video,-1,-2);
        p.addView(a.label(a.getString(a.calls.installed()?R.string.tg_installed:R.string.no_telegram),14,GREEN,true));
        spacer(p);
        p.addView(a.label(a.getString(R.string.tg_warning),14,INK,false));
        AlertDialog d=dialog(a.getString(R.string.call_settings),p,a.getString(R.string.save));
        d.getButton(-2).setOnClickListener(v->edit());
        d.getButton(-1).setOnClickListener(v->{
            SharedPreferences.Editor e=prefs.edit();
            for(int i=0;i<2;i++){
                String tel=numbers[i].getText().toString().replaceAll("[ ()-]","");
                if(!CallPlan.valid(tel) && (!tel.isEmpty() || voice.isChecked() || video.isChecked())){
                    numbers[i].setError(a.getString(R.string.phone_error));
                    numbers[i].requestFocus();return;
                }
                e.putString("tel"+i,tel);
            }
            e.putBoolean("real",voice.isChecked()).putBoolean("videoCalls",video.isChecked())
                .putString("audioProvider",providers[audio.getSelectedItemPosition()].name()).apply();
            a.home();edit();
        });
    }

    private void configureRelay(){
        LinearLayout p=a.column();
        p.addView(a.label(a.getString(R.string.relay_instructions),15,INK,false));
        EditText url=field(p,"https://…",InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_URI,a.relay.address());
        EditText key=field(p,a.getString(R.string.device_key),InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD,"");
        TextView status=a.label(a.relay.enabled()?a.relay.status():a.getString(R.string.relay_missing),15,GREEN,true);
        status.setAccessibilityLiveRegion(android.view.View.ACCESSIBILITY_LIVE_REGION_POLITE);
        p.addView(status,-1,-2);
        TextView check=a.action(a.getString(R.string.verify_relay),0xffb7dbfc,()->{});
        p.addView(check,-1,-2);
        AlertDialog d=dialog(a.getString(R.string.vpn_only),p,a.getString(R.string.save));
        d.getButton(-2).setOnClickListener(v->edit());
        check.setOnClickListener(v->{
            if(!url.getText().toString().trim().equals(a.relay.address()) || key.length()!=0){
                status.setText(R.string.save_first);return;
            }
            status.setText(R.string.checking);
            check.setEnabled(false);
            a.relay.verify(message->{
                if(d.isShowing()){status.setText(message);check.setEnabled(true);}
            });
        });
        d.getButton(-1).setOnClickListener(v->{
            String u=url.getText().toString().trim().replaceAll("/+$","");
            if(!a.relay.configure(u,key.getText().toString().trim())){
                a.toast(a.getString(R.string.relay_error));return;
            }
            a.home();edit();
        });
    }

    private void confirmKiosk(){
        active=new AlertDialog.Builder(a).setTitle(a.getString(R.string.enable_kiosk))
                .setMessage(a.getString(R.string.kiosk_details))
                .setNegativeButton(a.getString(R.string.back),null).setPositiveButton(a.getString(R.string.enable),(d,i)->{kiosk.enter();a.home();}).show();
    }

}
