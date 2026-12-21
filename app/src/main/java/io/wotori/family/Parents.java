package io.wotori.family;

import android.Manifest;
import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.telecom.TelecomManager;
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
                .setNegativeButton("Назад",null).setPositiveButton(positive,null).create();
        active.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        active.show();
        return active;
    }

    void unlock(){
        boolean first=!prefs.contains("pin");
        LinearLayout p=a.column();
        int type=InputType.TYPE_CLASS_NUMBER|InputType.TYPE_NUMBER_VARIATION_PASSWORD;
        EditText pin=field(p,"6 цифр",type,"");
        EditText again=first?field(p,"Повторите PIN",type,""):null;
        AlertDialog d=dialog(first?"Создайте PIN родителя":"PIN родителя",p,"Войти");
        d.getButton(-1).setOnClickListener(v->{
            long now=System.currentTimeMillis();
            if(prefs.getLong("blocked",0)>now){a.toast("Подождите 30 секунд");return;}
            String s=pin.getText().toString();
            if(!s.matches("[0-9]{6}") || first&&!s.equals(again.getText().toString())){
                pin.setError("Нужен одинаковый шестизначный PIN");return;
            }
            try {
                byte[] code=proof(s,first);
                if(!first && !MessageDigest.isEqual(code,Base64.decode(prefs.getString("pin",""),Base64.NO_WRAP))){
                    int attempts=prefs.getInt("errors",0)+1;
                    prefs.edit().putInt("errors",attempts%5).putLong("blocked",attempts>=5?now+30000:0).apply();
                    pin.setText("");pin.setError("Неверный PIN");return;
                }
                prefs.edit().putString("pin",Base64.encodeToString(code,Base64.NO_WRAP))
                        .remove("errors").remove("blocked").apply();
                edit();
            }catch(Exception e){a.toast("Хранилище ключей недоступно");}
        });
    }

    private void edit(){
        LinearLayout p=a.column();
        EditText[] numbers=new EditText[2];
        for(int i=0;i<2;i++) numbers[i]=field(p,NAMES[i]+"   +…",InputType.TYPE_CLASS_PHONE,
                prefs.getString("tel"+i,""));
        CheckBox real=new CheckBox(a);
        real.setText(R.string.sim_calls);
        real.setChecked(prefs.getBoolean("real",false));
        p.addView(real,-1,-2);
        p.addView(a.action("Telegram и VPN",0xffe1d3fa,this::configureRelay),-1,-2);
        if(kiosk.owner()){
            boolean on=kiosk.enabled()||kiosk.locked();
            p.addView(a.action(on?"Выйти из киоска":"Настроить киоск",0xffb7dbfc,()->{
                close();
                if(on){kiosk.exit();a.home();}
                else confirmKiosk();
            }),-1,-2);
        }else p.addView(a.label("Для киоска нужен Device Owner",14,INK,false),-1,a.dp(50));
        AlertDialog d=dialog("Для родителей",p,"Сохранить");
        d.getButton(-1).setOnClickListener(v->{
            SharedPreferences.Editor e=prefs.edit();
            for(int i=0;i<2;i++){
                String tel=numbers[i].getText().toString().replaceAll("[ ()-]","");
                if(!tel.matches("[+][1-9][0-9]{6,14}")&&(!tel.isEmpty()||real.isChecked())){
                    numbers[i].setError("Нужен полный номер с кодом страны и +");return;
                }
                e.putString("tel"+i,tel);
            }
            e.putBoolean("real",real.isChecked()).apply();
            close();a.home();
        });
    }

    private void configureRelay(){
        LinearLayout p=a.column();
        p.addView(a.label("Укажите адрес семейного шлюза и ключ устройства. Для отключения очистите оба поля.",15,INK,false));
        EditText url=field(p,"https://…",InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_URI,a.relay.address());
        EditText key=field(p,"Ключ устройства",InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD,"");
        AlertDialog d=dialog("Только через VPN",p,"Сохранить");
        d.getButton(-1).setOnClickListener(v->{
            String u=url.getText().toString().trim().replaceAll("/+$","");
            if(!a.relay.configure(u,key.getText().toString().trim())){
                a.toast("Нужны адрес HTTPS без пути и ключ из 64 символов 0–9, a–f");return;
            }
            close();a.home();
        });
    }

    private void confirmKiosk(){
        active=new AlertDialog.Builder(a).setTitle("Включить киоск?")
                .setMessage("Останется только «Рядом». Для выхода нажмите замок и введите PIN. В этой версии в киоске доступны лишь пробные звонки. Используйте только тестовый аппарат.")
                .setNegativeButton("Назад",null).setPositiveButton("Включить",(d,i)->{kiosk.enter();a.home();}).show();
    }

    boolean live(){return prefs.getBoolean("real",false)&&!kiosk.enabled()&&!kiosk.locked();}

    void call(int who){
        boolean real=live();
        new AlertDialog.Builder(a).setTitle("Позвонить "+TO[who]+"?")
                .setMessage(real?"Обычный звонок по SIM":"Пробный звонок без набора номера")
                .setNegativeButton("Назад",null).setPositiveButton("Да",(d,i)->{
                    if(!real){a.toast("Пробный звонок");return;}
                    if(!live())return;
                    if(a.checkSelfPermission(Manifest.permission.CALL_PHONE)!=PackageManager.PERMISSION_GRANTED){
                        a.requestPermissions(new String[]{Manifest.permission.CALL_PHONE},11);return;
                    }
                    String tel=prefs.getString("tel"+who,"");
                    if(!tel.matches("[+][1-9][0-9]{6,14}"))return;
                    try{
                        a.getSystemService(TelecomManager.class).placeCall(Uri.fromParts("tel",tel,null),null);
                    }catch(RuntimeException ex){a.toast("Звонок недоступен");}
                }).show();
    }
}
