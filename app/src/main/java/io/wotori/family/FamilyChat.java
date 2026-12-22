package io.wotori.family;

import android.app.Dialog;
import android.graphics.Bitmap;
import android.graphics.drawable.GradientDrawable;
import android.media.MediaMetadataRetriever;
import android.util.LruCache;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.*;
import java.io.File;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import static io.wotori.family.MainActivity.*;

/** Browsing never changes the recipient on the home screen. */
final class FamilyChat {
    private final MainActivity a;
    private final Notes notes;
    private final Dialog dialog;
    private final ListView list;
    private final LinearLayout tabs;
    private final TextView empty;
    private final Messages adapter=new Messages();
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private final LruCache<File,Preview> previews=new LruCache<>(32);
    private final List<ChatEntry> visible=new ArrayList<>();
    private List<ChatEntry> entries=Collections.emptyList();
    private final SimpleDateFormat date;
    private final boolean compact;
    private int filter=ChatEntry.ALL;
    private int revision;

    FamilyChat(MainActivity activity,Notes notes){
        a=activity;
        this.notes=notes;
        compact=a.getResources().getConfiguration().screenWidthDp<356;
        Locale locale=a.getResources().getConfiguration().getLocales().get(0);
        date=new SimpleDateFormat(android.text.format.DateFormat.getBestDateTimePattern(locale,"MMMdHHmm"),locale);
        dialog=new Dialog(a,R.style.Family);
        dialog.setOnDismissListener(d->{
            revision++;
            worker.shutdownNow();
            previews.evictAll();
            a.chatClosed(this);
        });
        LinearLayout root=a.column();
        root.setOnApplyWindowInsetsListener((v,i)->{
            v.setPadding(a.dp(12)+i.getSystemWindowInsetLeft(),i.getSystemWindowInsetTop(),
                    a.dp(12)+i.getSystemWindowInsetRight(),i.getSystemWindowInsetBottom());
            return i;
        });
        LinearLayout header=a.row();
        Art back=new Art(a,Art.Shape.ARROW);
        back.setRotation(180);
        back.setPadding(a.dp(8),a.dp(8),a.dp(8),a.dp(8));
        back.setContentDescription(a.getString(R.string.back));
        a.clickable(back,dialog::dismiss);
        header.addView(back,a.dp(48),a.dp(48));
        header.addView(a.label(a.getString(R.string.family_chat),22,INK,true),new LinearLayout.LayoutParams(0,-2,1));
        header.addView(new View(a),a.dp(48),1);
        root.addView(header,-1,a.dp(60));
        tabs=a.row();
        root.addView(tabs,-1,-2);
        buildTabs();
        list=new ListView(a);
        list.setDivider(null);
        list.setPadding(0,a.dp(8),0,a.dp(8));
        list.setClipToPadding(false);
        list.setAdapter(adapter);
        list.setOnItemClickListener((p,v,i,id)->notes.open(visible.get(i)));
        empty=a.label(a.getString(R.string.loading),18,INK,false);
        empty.setPadding(a.dp(20),0,a.dp(20),0);
        list.setEmptyView(empty);
        root.addView(empty,new LinearLayout.LayoutParams(-1,0,1));
        root.addView(list,new LinearLayout.LayoutParams(-1,0,1));
        dialog.setContentView(root);
    }

    void show(){
        dialog.show();
        refresh();
    }
    void dismiss(){dialog.dismiss();}

    private void buildTabs(){
        tabs.removeAllViews();
        for(int i=ChatEntry.ALL;i<=1;i++){
            int choice=i;
            boolean active=choice==filter;
            String name=i==ChatEntry.ALL?a.getString(R.string.chat_all):a.name(i);
            LinearLayout tab=a.row();
            tab.setSelected(active);
            tab.setContentDescription(name);
            tab.setBackground(a.fill(active?GREEN:WHITE,0));
            if(i!=ChatEntry.ALL){
                tab.addView(new Art(a,i==0?Art.Shape.MOM:Art.Shape.DAD),a.dp(30),a.dp(30));
            }
            TextView title=a.label(name,16,active?WHITE:INK,true);
            title.setPadding(a.dp(4),0,0,0);
            tab.addView(title);
            a.clickable(tab,()->{
                if(choice==filter)return;
                filter=choice;
                buildTabs();
                display(false);
            });
            LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,a.dp(50),1);
            p.setMargins(a.dp(3),0,a.dp(3),0);
            tabs.addView(tab,p);
        }
    }

    void refresh(){
        if(!dialog.isShowing())return;
        int request=++revision;
        File mom=a.messaging.directory(0), dad=a.messaging.directory(1);
        worker.execute(()->{
            List<ChatEntry> result=ChatEntry.read(mom,dad);
            a.runOnUiThread(()->{
                if(request!=revision || !dialog.isShowing())return;
                entries=result;
                display(true);
            });
        });
    }

    private void display(boolean keepPosition){
        int first=list.getFirstVisiblePosition();
        View row=list.getChildAt(0);
        int top=row==null?0:row.getTop()-list.getPaddingTop();
        File anchor=keepPosition && (first>0 || top<0) && first>=0 && first<visible.size()
                ?visible.get(first).file:null;
        visible.clear();
        int position=0;
        for(ChatEntry e:entries){
            if(!e.matches(filter))continue;
            if(e.file.equals(anchor))position=visible.size();
            visible.add(e);
        }
        empty.setText(R.string.empty);
        adapter.notifyDataSetChanged();
        list.setSelectionFromTop(position,anchor==null?0:top);
    }

    private final class Messages extends BaseAdapter {
        public int getCount(){return visible.size();}
        public ChatEntry getItem(int i){return visible.get(i);}
        public long getItemId(int i){return i;}
        public View getView(int i,View recycled,ViewGroup parent){
            Row row=recycled==null?new Row():(Row)recycled;
            row.bind(getItem(i));
            return row;
        }
    }

    private final class Row extends LinearLayout {
        final LinearLayout card=a.row();
        final TextView sender=a.label("",19,INK,true);
        final TextView kind=a.label("",16,INK,false);
        final TextView when=a.label("",13,0xff425959,false);
        final ImageView thumbnail=new ImageView(a);
        final Art play=new Art(a,Art.Shape.PLAY);
        final FrameLayout icon=new FrameLayout(a);
        volatile ChatEntry bound;

        Row(){
            super(FamilyChat.this.a);
            setOrientation(HORIZONTAL);
            addView(card,-1,-2);
            card.setPadding(a.dp(12),a.dp(14),a.dp(12),a.dp(14));
            int face=a.dp(compact?44:56);
            card.addView(icon,face,face);
            LinearLayout text=a.column();
            text.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);
            text.setPadding(a.dp(10),0,a.dp(4),0);
            for(TextView label:new TextView[]{sender,kind,when}){
                label.setGravity(Gravity.START);
                text.addView(label);
            }
            kind.setPadding(0,a.dp(2),0,a.dp(3));
            card.addView(text,new LinearLayout.LayoutParams(0,-2,1));
            FrameLayout media=new FrameLayout(a);
            GradientDrawable bg=a.fill(WHITE,0);
            bg.setShape(GradientDrawable.OVAL);
            thumbnail.setBackground(bg);
            thumbnail.setClipToOutline(true);
            thumbnail.setScaleType(ImageView.ScaleType.CENTER_CROP);
            media.addView(thumbnail,-1,-1);
            GradientDrawable button=a.fill(WHITE,0);
            button.setShape(GradientDrawable.OVAL);
            play.setBackground(button);
            media.addView(play);
            int size=a.dp(compact?62:76);
            card.addView(media,size,size);
        }

        void bind(ChatEntry e){
            if(bound==e)return;
            bound=e;
            setPadding(e.incoming?0:a.dp(compact?16:24),a.dp(5),e.incoming?a.dp(compact?10:18):0,a.dp(5));
            card.setBackground(a.fill(!e.incoming?0xffd3f2e4:e.parent==0?0xffffdfcd:0xffd7ebff,0));
            icon.removeAllViews();
            icon.addView(new Art(a,e.incoming?(e.parent==0?Art.Shape.MOM:Art.Shape.DAD)
                    :(e.video?Art.Shape.NOTE:Art.Shape.VOICE)),-1,-1);
            sender.setText(e.incoming?a.name(e.parent):a.getString(R.string.chat_me,a.messaging.to(e.parent)));
            when.setText(date.format(new Date(e.time)));
            Preview cached=previews.get(e.file);
            render(e,cached);
            if(cached==null && !worker.isShutdown()){
                worker.execute(()->{
                    if(bound!=e)return;
                    Preview preview=new Preview(e);
                    a.runOnUiThread(()->{
                        if(!dialog.isShowing())return;
                        previews.put(e.file,preview);
                        if(bound==e)render(e,preview);
                    });
                });
            }
        }

        void render(ChatEntry e,Preview preview){
            String type=a.getString(e.video?R.string.video:R.string.chat_audio);
            kind.setText(preview==null || preview.duration.isEmpty()?type:type+" · "+preview.duration);
            Bitmap frame=preview==null?null:preview.frame;
            thumbnail.setImageBitmap(frame);
            int size=a.dp(frame==null?48:32);
            play.setLayoutParams(new FrameLayout.LayoutParams(size,size,
                    frame==null?Gravity.CENTER:Gravity.BOTTOM|Gravity.END));
            setContentDescription(sender.getText()+", "+kind.getText()+", "+when.getText());
        }
    }

    private static final class Preview {
        String duration="";
        Bitmap frame;
        Preview(ChatEntry entry){
            MediaMetadataRetriever reader=new MediaMetadataRetriever();
            try{
                reader.setDataSource(entry.file.getPath());
                String ms=reader.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION);
                if(ms!=null){
                    long seconds=Math.max(1,Math.round(Long.parseLong(ms)/1000d));
                    duration=String.format(Locale.ROOT,"%d:%02d",seconds/60,seconds%60);
                }
                if(entry.video)frame=reader.getScaledFrameAtTime(0,MediaMetadataRetriever.OPTION_CLOSEST_SYNC,256,256);
            }catch(RuntimeException ignored){
                // The player can still try opening media without readable metadata.
            }finally{try{reader.release();}catch(Exception ignored){}}
        }
    }
}
