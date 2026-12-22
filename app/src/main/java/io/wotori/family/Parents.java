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
        e.setSingleLine(true);
        e.setInputType(type);
        if(type==(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD)
                || type==(InputType.TYPE_CLASS_NUMBER|InputType.TYPE_NUMBER_VARIATION_PASSWORD)){
            e.setTransformationMethod(android.text.method.PasswordTransformationMethod.getInstance());
            e.setSaveEnabled(false);
            e.setImeOptions(android.view.inputmethod.EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING);
        }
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
            channels();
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

    private void channels(){
        LinearLayout p=a.column();
        Messaging m=a.messaging;
        int label=R.string.local_only;
        if(m.mode()==MessageRoute.BOT)label=m.shared()?R.string.family_chat:R.string.my_bot;
        if(m.directConfigured())label=R.string.personal;
        if(m.mode()==MessageRoute.RELAY)label=R.string.use_relay;
        p.addView(a.label(a.getString(R.string.active_route,a.getString(label)),16,GREEN,true));
        spacer(p);
        p.addView(a.action(a.getString(R.string.my_bot),0xffa9e7cc,this::bot),-1,-2);
        spacer(p);
        p.addView(a.action(a.getString(R.string.personal),0xffb7dbfc,this::personal),-1,-2);
        spacer(p);
        p.addView(a.action(a.getString(R.string.use_relay),0xffe1d3fa,this::configureRelay),-1,-2);
        spacer(p);
        p.addView(a.action(a.getString(R.string.local_only),0xffeeeadd,()->{m.local();edit();}),-1,-2);
        AlertDialog d=dialog(a.getString(R.string.choose_mode),p,null);
        d.getButton(-2).setOnClickListener(v->edit());
    }

    private void forget(LinearLayout p,MessageRoute route){
        spacer(p);
        p.addView(a.action(a.getString(R.string.disconnect),0xffffd7c6,()->{
            close();
            active=new AlertDialog.Builder(a).setTitle(R.string.disconnect)
                    .setNegativeButton(R.string.back,(d,i)->channels())
                    .setPositiveButton(R.string.yes,(d,i)->{a.messaging.forget(route);channels();}).show();
        }),-1,-2);
    }

    private void personal(){
        LinearLayout p=a.column();
        p.addView(a.label(a.getString(R.string.personal_help),15,INK,false));
        EditText[] phones=new EditText[2];
        for(int i=0;i<2;i++){
            p.addView(a.label(a.name(i),15,INK,true));
            phones[i]=field(p,"+…",InputType.TYPE_CLASS_PHONE,a.messaging.phone(i));
        }
        if(!a.messaging.phone(0).isEmpty())forget(p,MessageRoute.DIRECT);
        AlertDialog d=dialog(a.getString(R.string.personal),p,a.getString(R.string.activate));
        d.getButton(-2).setOnClickListener(v->channels());
        d.getButton(-1).setOnClickListener(v->{
            if(!a.messaging.direct(phones[0].getText().toString().replaceAll("[ ()-]",""),
                    phones[1].getText().toString().replaceAll("[ ()-]",""))){
                a.toast(a.getString(R.string.distinct_parents));return;
            }
            channels();
        });
    }

    private void bot(){
        Messaging m=a.messaging;
        LinearLayout p=a.column();
        p.addView(a.label(a.getString(R.string.bot_help),14,INK,false));
        EditText token=field(p,a.getString(m.hasBot()?R.string.keep_token:R.string.bot_token),
                InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD,"");
        int numeric=InputType.TYPE_CLASS_NUMBER;
        p.addView(a.label(a.getString(R.string.mom_id),15,INK,true));
        EditText mom=field(p,a.getString(R.string.mom_id),numeric,m.botId("mom"));
        p.addView(a.label(a.getString(R.string.dad_id),15,INK,true));
        EditText dad=field(p,a.getString(R.string.dad_id),numeric,m.botId("dad"));
        CheckBox shared=new CheckBox(a);
        shared.setText(R.string.share_group);
        shared.setChecked(!m.hasBot() || !m.botId("group").isEmpty());
        p.addView(shared,-1,-2);
        EditText group=field(p,a.getString(R.string.group_id),numeric|InputType.TYPE_NUMBER_FLAG_SIGNED,m.botId("group"));
        TextView details=a.label("",14,INK,false);
        p.addView(details,-1,-2);
        Runnable explain=()->{
            details.setText(shared.isChecked()?R.string.shared_help:R.string.private_help);
            group.setVisibility(shared.isChecked()?android.view.View.VISIBLE:android.view.View.GONE);
        };
        shared.setOnCheckedChangeListener((b,on)->explain.run());
        explain.run();
        if(!m.hasBot()){
            String code=Integer.toString(10000000+new java.security.SecureRandom().nextInt(90000000));
            TextView help=a.label(a.getString(R.string.pair_help,code),14,INK,false);
            help.setVisibility(android.view.View.GONE);
            p.addView(help,-1,-2);
            TextView find=a.action(a.getString(R.string.find_ids),0xffb7dbfc,()->{});
            p.addView(find,-1,-2);
            find.setOnClickListener(v->{
                if(help.getVisibility()!=android.view.View.VISIBLE){
                    help.setVisibility(android.view.View.VISIBLE);
                    find.setText(R.string.read_ids);
                    return;
                }
                if(Vpn.active(a)==null){a.toast(a.getString(R.string.need_vpn));return;}
                String value=token.getText().toString().trim();
                boolean together=shared.isChecked();
                find.setEnabled(false);
                BotPairing.find(a,value,code,together,match->{
                    if(!find.isAttachedToWindow())return;
                    find.setEnabled(true);
                    if(together!=shared.isChecked() || !value.equals(token.getText().toString().trim()))return;
                    if(match==null){a.toast(a.getString(R.string.pair_missing));return;}
                    mom.setText(String.format(java.util.Locale.ROOT,"%d",match.mom));
                    dad.setText(String.format(java.util.Locale.ROOT,"%d",match.dad));
                    group.setText(together?String.format(java.util.Locale.ROOT,"%d",match.group):"");
                    a.toast(a.getString(R.string.verify_ids));
                });
            });
        }

        if(m.mode()==MessageRoute.BOT && m.sends())verification(p,()->token.length()==0 &&
                mom.getText().toString().equals(m.botId("mom")) && dad.getText().toString().equals(m.botId("dad")) &&
                shared.isChecked()==m.shared() && (!shared.isChecked() || group.getText().toString().equals(m.botId("group"))));
        if(m.hasBot())forget(p,MessageRoute.BOT);
        AlertDialog d=dialog(a.getString(R.string.my_bot),p,a.getString(R.string.activate));
        d.getButton(-2).setOnClickListener(v->channels());
        d.getButton(-1).setOnClickListener(v->{
            if(shared.isChecked() && group.length()==0){group.setError(a.getString(R.string.group_id));return;}
            if(!m.bot(token.getText().toString().trim(),mom.getText().toString(),dad.getText().toString(),
                    shared.isChecked()?group.getText().toString():"")){
                a.toast(a.getString(R.string.bot_error));return;
            }
            token.setText("");
            channels();
        });
    }

    private void configureRelay(){
        LinearLayout p=a.column();
        Messaging m=a.messaging;
        p.addView(a.label(a.getString(R.string.relay_instructions),15,INK,false));
        EditText url=field(p,"https://…",InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_URI,m.address());
        EditText key=field(p,a.getString(R.string.device_key),InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD,"");
        if(m.mode()==MessageRoute.RELAY && m.sends())verification(p,()->url.getText().toString().equals(m.address()) && key.length()==0);
        if(!m.address().isEmpty())forget(p,MessageRoute.RELAY);
        AlertDialog d=dialog(a.getString(R.string.use_relay),p,a.getString(R.string.activate));
        d.getButton(-2).setOnClickListener(v->channels());
        d.getButton(-1).setOnClickListener(v->{
            String u=url.getText().toString().trim().replaceAll("/+$","");
            if(!m.relay(u,key.getText().toString().trim())){
                a.toast(a.getString(R.string.relay_error));return;
            }
            channels();
        });
    }

    private void verification(LinearLayout p,java.util.function.BooleanSupplier unchanged){
        TextView status=a.label(a.messaging.status(),15,GREEN,true);
        status.setAccessibilityLiveRegion(android.view.View.ACCESSIBILITY_LIVE_REGION_POLITE);
        p.addView(status,-1,-2);
        TextView check=a.action(a.getString(R.string.verify_relay),0xffb7dbfc,()->{});
        p.addView(check,-1,-2);
        check.setOnClickListener(v->{
            if(!unchanged.getAsBoolean()){status.setText(R.string.save_first);return;}
            status.setText(R.string.checking);
            check.setEnabled(false);
            a.messaging.verify(message->{
                if(status.isAttachedToWindow()){status.setText(message);check.setEnabled(true);}
            });
        });
    }

    private void confirmKiosk(){
        active=new AlertDialog.Builder(a).setTitle(a.getString(R.string.enable_kiosk))
                .setMessage(a.getString(R.string.kiosk_details))
                .setNegativeButton(a.getString(R.string.back),null).setPositiveButton(a.getString(R.string.enable),(d,i)->{kiosk.enter();a.home();}).show();
    }

}
