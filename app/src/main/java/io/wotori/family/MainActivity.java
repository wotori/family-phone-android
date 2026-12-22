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
    private FamilyChat chat;
    private Album album;
    private Kiosk kiosk;
    private Parents parents;
    Messaging messaging;
    Calls calls;
    private TextView status;
    private LinearLayout body;
    private ScrollView scroll;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        who = state == null ? getSharedPreferences("parent",0).getInt("recipient",0) : state.getInt("who");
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
        notes=new Notes(this);
        album=new Album(this);
        kiosk=new Kiosk(this);
        messaging=new Messaging(this,kiosk);
        calls=new Calls(this,kiosk);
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
    void cell(LinearLayout row,View view){
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,-1,1);
        if(row.getChildCount()==0)p.rightMargin=dp(4);else p.leftMargin=dp(4);
        row.addView(view,p);
    }

    void tile(LinearLayout parent,int text,Art.Shape icon,int color,Runnable run) {
        LinearLayout item=column();
        item.setBackground(fill(color,0));
        item.setContentDescription(getString(text));
        item.addView(new Art(this,icon),dp(36),dp(36));
        item.addView(label(getString(text),16,INK,true));
        clickable(item,run);
        cell(parent,item);
    }

    void contact(LinearLayout parent,int id) {
        boolean selected=id==who;
        LinearLayout item=column();
        item.setContentDescription(name(id));
        item.setSelected(selected);
        Art avatar=new Art(this,id==0?MOM:DAD);
        int pad=dp(5);
        avatar.setPadding(pad,pad,pad,pad);
        GradientDrawable ring=fill(WHITE,selected?GREEN:0);
        ring.setShape(GradientDrawable.OVAL);
        avatar.setBackground(ring);
        item.addView(avatar,dp(62),dp(62));
        TextView title=label(name(id),17,selected?WHITE:INK,true);
        if(selected)title.setBackground(fill(GREEN,0));
        title.setPadding(dp(12),0,dp(12),dp(1));
        item.addView(title,-2,-2);
        clickable(item,()->{
            if(who==id)return;
            who=id;
            getSharedPreferences("parent",0).edit().putInt("recipient",id).apply();
            home();
        });
        cell(parent,item);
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
        status=label("",14,0xff546665,false);
        band(status,24,0);
        LinearLayout upper=row(),lower=row();
        tile(upper,R.string.call,PHONE,0xffa9e7cc,()->calls.confirm(who,CallPlan.Mode.AUDIO));
        tile(upper,R.string.video_call,VIDEO,0xffb7dbfc,()->calls.confirm(who,CallPlan.Mode.VIDEO));
        tile(lower,R.string.voice,VOICE,0xffffc5a9,()->record(false));
        tile(lower,R.string.video,NOTE,0xffe1d3fa,()->record(true));
        band(upper,68,1);
        band(lower,68,1);
        LinearLayout media=row();
        tile(media,R.string.camera,CAMERA,0xffffe6a6,album::camera);
        tile(media,R.string.gallery,GALLERY,0xffcbe6df,album::gallery);
        band(media,68,1);
        LinearLayout inbox=row();
        inbox.setBackground(fill(WHITE,0));
        inbox.addView(new Art(this,PLAY),dp(28),dp(28));
        TextView caption=label(messaging.directConfigured()?getString(R.string.messages_for,name(who)):getString(R.string.family_chat),16,INK,true);
        caption.setPadding(dp(8),0,0,0);
        inbox.addView(caption);
        inbox.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        clickable(inbox,this::messages);
        band(inbox,48,0);
        LinearLayout people=row();
        people.setAccessibilityPaneTitle(getString(R.string.choose_parent));
        contact(people,0);
        contact(people,1);
        band(people,94,0);
        updateStatus();
    }

    void updateStatus(){
        CallPlan audio=calls.plan(who,CallPlan.Mode.AUDIO);
        boolean sim=audio.live && audio.provider==CallPlan.Provider.SIM;
        boolean online=audio.live || calls.plan(who,CallPlan.Mode.VIDEO).live;
        if(messaging.shared()){
            status.setText(getString(R.string.group_status,messaging.status()));
        }else if(messaging.directConfigured()){
            status.setText(messaging.status());
        }else if(messaging.sends()){
            status.setText(getString(sim?R.string.relay_live:online?R.string.relay_online:R.string.relay_demo,messaging.status()));
        }else{
            status.setText(kiosk.locked()?R.string.mode_kiosk:sim?R.string.mode_live:online?R.string.mode_online:R.string.mode_demo);
        }
    }
    @Override protected void onResume(){
        super.onResume();
        messaging.resume();
        kiosk.restore();
        home();
    }

    @Override public void onWindowFocusChanged(boolean focus){
        super.onWindowFocusChanged(focus);
        if(focus&&kiosk!=null)kiosk.restore();
    }


    private void settings(){parents.unlock();}
    private void record(boolean video){if(!messaging.openChat(who))notes.record(who,video);}
    private void messages(){
        if(messaging.openChat(who))return;
        chat=new FamilyChat(this,notes);
        chat.show();
        messaging.check();
    }

    void chatClosed(FamilyChat closed){if(chat==closed)chat=null;}
    void refreshChat(){if(chat!=null)chat.refresh();}

    @Override public void onRequestPermissionsResult(int code,String[] permissions,int[] grants) {
        super.onRequestPermissionsResult(code,permissions,grants);
        album.permission(code,grants);
        if(code==11) toast(getString(R.string.tap_call));
        if(code==10) toast(getString(R.string.tap_record));
    }

    @Override protected void onPause() {
        if(chat!=null){chat.dismiss();chat=null;}
        messaging.pause();
        calls.close();
        parents.close();
        notes.close();
        album.close();
        super.onPause();
    }
}
