package io.wotori.family;

import android.app.Activity;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import static io.wotori.family.Art.Shape.*;

public final class MainActivity extends Activity {
    static final int INK=0xff173337, GREEN=0xff007663, PAPER=0xfff6f6ee, WHITE=0xffffffff;
    @Override protected void attachBaseContext(android.content.Context base) {
        super.attachBaseContext(Languages.wrap(base));
    }

    String name(int id) { return getString(id==0 ? R.string.mom : R.string.dad); }
    String to(int id) { return getString(id==0 ? R.string.to_mom : R.string.to_dad); }
    String from(int id) { return getString(id==0 ? R.string.from_mom : R.string.from_dad); }

    private int who;
    private Notes notes;
    private Kiosk kiosk;
    private Parents parents;
    Relay relay;
    private TextView status;
    private LinearLayout body;
    private ScrollView scroll;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        who = state == null ? 0 : state.getInt("who");
        scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setOnApplyWindowInsetsListener((v,i)->{
            v.setPadding(i.getSystemWindowInsetLeft(),i.getSystemWindowInsetTop(),
                    i.getSystemWindowInsetRight(),i.getSystemWindowInsetBottom());
            return i;
        });
        body = column();
        body.setPadding(dp(16),dp(8),dp(16),dp(12));
        scroll.addView(body);
        setContentView(scroll);
        relay=new Relay(this);
        notes=new Notes(this);
        kiosk=new Kiosk(this);
        parents=new Parents(this,kiosk);
        if(android.os.Build.VERSION.SDK_INT>=33){
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                    android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT,()->{
                        if(!kiosk.enabled())moveTaskToBack(true);
                    });
        }
        home();
    }

    @Override protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putInt("who",who);
    }

    int dp(int n) { return Math.round(n*getResources().getDisplayMetrics().density); }
    LinearLayout column() {
        LinearLayout v=new LinearLayout(this);
        v.setOrientation(LinearLayout.VERTICAL);
        v.setGravity(Gravity.CENTER);
        return v;
    }
    LinearLayout row() {
        LinearLayout v=column();
        v.setOrientation(LinearLayout.HORIZONTAL);
        return v;
    }
    TextView label(String text,int size,int color,boolean bold) {
        TextView v=new TextView(this);
        v.setText(text);
        v.setTextSize(size);
        v.setTextColor(color);
        if(bold) v.setTypeface(Typeface.DEFAULT_BOLD);
        v.setGravity(Gravity.CENTER);
        return v;
    }
    GradientDrawable fill(int color,int border) {
        GradientDrawable bg=new GradientDrawable();
        bg.setColor(color);
        bg.setCornerRadius(dp(25));
        if(border!=0) bg.setStroke(dp(3),border);
        return bg;
    }
    void clickable(View v,Runnable run) {
        v.setFocusable(true);
        v.setOnClickListener(x->run.run());
        android.util.TypedValue tv=new android.util.TypedValue();
        getTheme().resolveAttribute(android.R.attr.selectableItemBackground,tv,true);
        v.setForeground(getDrawable(tv.resourceId));
        v.setClipToOutline(true);
    }
    TextView action(String title,int color,Runnable run) {
        TextView b=label(title,17,INK,true);
        b.setPadding(dp(9),dp(12),dp(9),dp(12));
        b.setMinHeight(dp(50));
        b.setBackground(fill(color,0));
        clickable(b,run);
        return b;
    }
    void band(View v,int height,float weight) {
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,dp(height),weight);
        p.setMargins(0,dp(4),0,dp(4));
        body.addView(v,p);
    }
    void tile(LinearLayout parent,String title,Art.Shape icon,int color,int index,Runnable run) {
        LinearLayout cell=column();
        boolean person=index>=0;
        cell.setBackground(fill(color,person && who==index ? GREEN : 0));
        cell.setContentDescription(title);
        if(person) cell.setSelected(index==who);
        int w=dp(person?55:39);
        cell.addView(new Art(this,icon),w,w);
        TextView t=label(title,person?19:17,INK,true);
        t.setPadding(0,dp(4),0,0);
        cell.addView(t);
        clickable(cell,run);
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,-1,1);
        int gap=dp(4);
        if(parent.getChildCount()==0) p.rightMargin=gap; else p.leftMargin=gap;
        parent.addView(cell,p);
    }
    void toast(String text) { Toast.makeText(this,text,Toast.LENGTH_SHORT).show(); }
    void home() {
        body.removeAllViews();
        LinearLayout top=row();
        top.addView(new Art(this,WAVE),dp(30),dp(30));
        TextView title=label(getString(R.string.app_name),24,INK,true);
        title.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);
        title.setPadding(dp(8),0,0,0);
        top.addView(title,new LinearLayout.LayoutParams(0,-1,1));
        Art lock=new Art(this,LOCK);
        lock.setPadding(dp(11),dp(11),dp(11),dp(11));
        lock.setContentDescription(getString(R.string.parents));
        clickable(lock,this::settings);
        top.addView(lock,dp(48),dp(48));
        band(top,48,0);
        LinearLayout people=row();
        for(int i=0;i<2;i++){
            int id=i;
            tile(people,name(i),i==0?MOM:DAD,WHITE,i,()->{who=id;home();});
        }
        band(people,100,1);
        band(label(getString(R.string.send_to,to(who)),16,GREEN,true),30,0);
        LinearLayout upper=row(),lower=row();
        tile(upper,getString(R.string.voice),VOICE,0xffffc5a9,-1,()->record(false));
        tile(upper,getString(R.string.video),VIDEO,0xffb7dbfc,-1,()->record(true));
        tile(lower,getString(R.string.call),PHONE,0xffa9e7cc,-1,this::call);
        tile(lower,getString(R.string.messages),PLAY,0xffe1d3fa,-1,this::messages);
        band(upper,90,1);
        band(lower,90,1);
        status=label("",14,0xff546665,false);
        band(status,26,0);
        updateStatus();
    }

    void updateStatus(){
        String mode=kiosk.locked()?getString(R.string.mode_kiosk):parents.live()?getString(R.string.mode_live):getString(R.string.mode_demo);
        if(relay.enabled()){
            mode=getString(parents.live()?R.string.relay_live:R.string.relay_demo,relay.status());
        }
        status.setText(mode);
    }
    @Override protected void onResume(){
        super.onResume();
        relay.resume();
        kiosk.restore();
        home();
    }

    @Override public void onWindowFocusChanged(boolean focus){
        super.onWindowFocusChanged(focus);
        if(focus&&kiosk!=null)kiosk.restore();
    }


    private void call(){parents.call(who);}
    private void settings(){parents.unlock();}
    private void record(boolean video){notes.record(who,video);}
    private void messages(){relay.check();notes.messages(who);}

    @Override public void onRequestPermissionsResult(int code,String[] permissions,int[] grants) {
        super.onRequestPermissionsResult(code,permissions,grants);
        if(code==11) toast(getString(R.string.tap_call));
        if(code==10) toast(getString(R.string.tap_record));
    }

    @Override protected void onPause() {
        relay.pause();
        parents.close();
        notes.close();
        super.onPause();
    }
}
