package io.wotori.family;

import android.Manifest;
import android.graphics.Bitmap;
import android.graphics.ImageDecoder;
import android.media.ThumbnailUtils;
import android.util.Size;
import java.io.File;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import android.app.Dialog;
import android.content.pm.PackageManager;
import android.view.*;
import android.widget.*;

import static io.wotori.family.MainActivity.*;

final class Album {
    private static final int CAMERA_ACCESS=20, MIC_ACCESS=21;
    private final MainActivity a;
    private final CameraRoll roll;
    private Dialog dialog;
    private CameraSession camera;
    private boolean front;

    Album(MainActivity a){
        this.a=a;
        roll=new CameraRoll(a);
    }

    private LinearLayout page(){
        close();
        dialog=new Dialog(a,android.R.style.Theme_Material_Light_NoActionBar);
        LinearLayout p=a.column();
        p.setBackgroundColor(PAPER);
        int pad=a.dp(12);
        p.setOnApplyWindowInsetsListener((v,i)->{
            v.setPadding(pad+i.getSystemWindowInsetLeft(),a.dp(6)+i.getSystemWindowInsetTop(),
                    pad+i.getSystemWindowInsetRight(),pad+i.getSystemWindowInsetBottom());
            return i;
        });
        dialog.setContentView(p);
        dialog.setOnDismissListener(d->{if(d==dialog)close();});
        return p;
    }

    private void expand(LinearLayout p,View view){
        LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(-1,0,1);
        params.setMargins(0,a.dp(10),0,a.dp(10));
        p.addView(view,params);
    }

    void camera(){
        if(a.checkSelfPermission(Manifest.permission.CAMERA)!=PackageManager.PERMISSION_GRANTED){
            a.requestPermissions(new String[]{Manifest.permission.CAMERA},CAMERA_ACCESS);
            return;
        }
        LinearLayout p=page();
        LinearLayout bar=a.row();
        bar.addView(a.action(a.getString(R.string.back),WHITE,this::close),-2,-1);
        TextView title=a.action(a.getString(R.string.gallery),0xffcbe6df,this::gallery);
        LinearLayout.LayoutParams center=new LinearLayout.LayoutParams(0,-1,1);
        center.setMargins(a.dp(6),0,a.dp(6),0);
        bar.addView(title,center);
        Art flip=new Art(a,Art.Shape.FLIP);
        flip.setContentDescription(a.getString(R.string.flip_lens));
        int pad=a.dp(9);
        flip.setPadding(pad,pad,pad,pad);
        flip.setBackground(a.fill(WHITE,0));
        a.clickable(flip,()->{front=!front;camera();});
        flip.setVisibility(View.INVISIBLE);
        bar.addView(flip,a.dp(50),-1);
        p.addView(bar,-1,a.dp(50));
        FrameLayout stage=new FrameLayout(a);
        stage.setBackground(a.fill(INK,0));
        stage.setClipToOutline(true);
        TextureView view=new TextureView(a);
        stage.addView(view,-1,-1);
        expand(p,stage);
        LinearLayout row=a.row();
        a.tile(row,R.string.photo,Art.Shape.CAMERA,0xffa9e7cc,()->camera.photo());
        a.tile(row,R.string.movie,Art.Shape.VIDEO,0xffffc5a9,this::video);
        p.addView(row,-1,a.dp(76));
        TextView stop=a.action(a.getString(R.string.stop),0xffffad98,()->camera.stop());
        stop.setVisibility(View.GONE);
        p.addView(stop,-1,a.dp(76));
        row.getChildAt(0).setEnabled(false);
        row.getChildAt(1).setEnabled(false);
        dialog.getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        camera=new CameraSession(a,roll,view,front,new CameraSession.Events(){
            public void ready(boolean canFlip){
                flip.setVisibility(canFlip?View.VISIBLE:View.INVISIBLE);
                row.getChildAt(0).setEnabled(true);
                row.getChildAt(1).setEnabled(true);
            }
            public void recording(long seconds){
                if(stop.getVisibility()!=View.VISIBLE){
                    row.setVisibility(View.GONE);
                    flip.setVisibility(View.GONE);
                    stop.setVisibility(View.VISIBLE);
                    title.setEnabled(false);
                    title.setBackground(null);
                }
                title.setText(a.getString(R.string.camera_time,seconds/60,seconds%60));
            }
            public void saved(){
                a.toast(a.getString(R.string.album_saved));
                if(stop.getVisibility()==View.VISIBLE)camera();
                else{
                    view.animate().alpha(0.4f).setDuration(70)
                            .withEndAction(()->view.animate().alpha(1f).setDuration(150)).start();
                }
            }
            public void failed(int message){close();a.toast(a.getString(message));}
        });
        dialog.show();
    }

    private void video(){
        if(a.checkSelfPermission(Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED){
            a.requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO},MIC_ACCESS);
            return;
        }
        camera.video();
    }

    void permission(int code,int[] grants){
        if(code!=CAMERA_ACCESS && code!=MIC_ACCESS)return;
        if(grants.length==0 || grants[0]!=PackageManager.PERMISSION_GRANTED){
            a.toast(a.getString(code==CAMERA_ACCESS?R.string.camera_permission:R.string.audio_permission));
            return;
        }
        camera();
        if(code==MIC_ACCESS)a.toast(a.getString(R.string.tap_record));
    }

private VideoView player;
    private TextView playButton;
    private android.app.AlertDialog confirm;
    private final android.os.Handler ui=new android.os.Handler(android.os.Looper.getMainLooper());
    private static final ExecutorService IMAGES=Executors.newFixedThreadPool(2);
    private volatile int generation;
    private int firstVisible;

    void gallery(){
        firstVisible=0;
        browse();
    }

    private void browse(){
        LinearLayout p=page();
        int token=generation;
        LinearLayout bar=a.row();
        bar.addView(a.action(a.getString(R.string.back),WHITE,this::close),-2,-1);
        bar.addView(a.label(a.getString(R.string.gallery),19,INK,true),new LinearLayout.LayoutParams(0,-1,1));
        bar.addView(icon(Art.Shape.CAMERA,R.string.camera,this::camera),a.dp(50),-1);
        p.addView(bar,-1,a.dp(50));
        FrameLayout content=new FrameLayout(a);
        expand(p,content);
        TextView info=a.label(a.getString(R.string.loading),17,INK,true);
        content.addView(info,-1,-1);
        dialog.show();
        IMAGES.execute(()->{
            File[] files=roll.list();
            ui.post(()->{
                if(token!=generation)return;
                if(files.length==0){info.setText(R.string.album_empty);return;}
                content.removeAllViews();
                GridView grid=new GridView(a);
                int gap=a.dp(6);
                grid.setNumColumns(3);
                grid.setHorizontalSpacing(gap);
                grid.setVerticalSpacing(gap);
                grid.setAdapter(new Thumbnails(files,token));
                grid.setOnItemClickListener((parent,v,index,id)->{
                    firstVisible=grid.getFirstVisiblePosition();
                    show(files,index);
                });
                content.addView(grid,-1,-1);
                grid.setSelection(Math.min(firstVisible,files.length-1));
            });
        });
    }

    private Art icon(Art.Shape shape,int description,Runnable click){
        Art button=new Art(a,shape);
        button.setContentDescription(a.getString(description));
        int pad=a.dp(10);
        button.setPadding(pad,pad,pad,pad);
        button.setBackground(a.fill(WHITE,0));
        a.clickable(button,click);
        return button;
    }

    private final class Thumbnails extends BaseAdapter {
        private final File[] files;
        private final int token;
        private final int edge;
        Thumbnails(File[] files,int token){
            this.files=files;
            this.token=token;
            edge=(a.getResources().getDisplayMetrics().widthPixels-a.dp(36))/3;
        }
        public int getCount(){return files.length;}
        public File getItem(int index){return files[index];}
        public long getItemId(int index){return index;}
        public View getView(int index,View recycled,ViewGroup parent){
            FrameLayout frame=(FrameLayout)recycled;
            if(frame==null){
                frame=new FrameLayout(a);
                frame.setLayoutParams(new AbsListView.LayoutParams(-1,edge));
                frame.setBackground(a.fill(0xffe2eae7,0));
                frame.setClipToOutline(true);
                ImageView photo=new ImageView(a);
                photo.setScaleType(ImageView.ScaleType.CENTER_CROP);
                frame.addView(photo,-1,-1);
                Art play=new Art(a,Art.Shape.PLAY);
                play.setBackground(a.fill(0xeaffffff,0));
                frame.addView(play,new FrameLayout.LayoutParams(a.dp(32),a.dp(32),Gravity.CENTER));
            }
            File file=files[index];
            boolean movie=file.getName().endsWith(".mp4");
            frame.setContentDescription(a.getString(movie?R.string.album_clip:R.string.album_photo,index+1));
            frame.getChildAt(1).setVisibility(movie?View.VISIBLE:View.GONE);
            ImageView image=(ImageView)frame.getChildAt(0);
            if(image.getTag()!=file)load(image,file,movie,edge,token);
            return frame;
        }
    }

    private void load(ImageView image,File file,boolean movie,int edge,int token){
        image.setTag(file);
        image.setImageDrawable(null);
        IMAGES.execute(()->{
            if(token!=generation)return;
            try{
                Bitmap bitmap;
                if(edge==0){
                    int limit=Math.max(a.getResources().getDisplayMetrics().widthPixels,
                            a.getResources().getDisplayMetrics().heightPixels);
                    bitmap=ImageDecoder.decodeBitmap(ImageDecoder.createSource(file),(decoder,info,source)->{
                        Size size=info.getSize();
                        int max=Math.max(size.getWidth(),size.getHeight());
                        if(max>limit)decoder.setTargetSize(Math.max(1,size.getWidth()*limit/max),
                                Math.max(1,size.getHeight()*limit/max));
                    });
                }else{
                    Size thumb=new Size(edge,edge);
                    bitmap=movie?ThumbnailUtils.createVideoThumbnail(file,thumb,null)
                            :ThumbnailUtils.createImageThumbnail(file,thumb,null);
                }
                ui.post(()->{
                    if(token==generation && image.getTag()==file)image.setImageBitmap(bitmap);
                });
            }catch(Exception e){
                ui.post(()->{
                    if(token==generation && image.getTag()==file){
                        image.setImageResource(android.R.drawable.ic_dialog_alert);
                        if(edge==0)a.toast(a.getString(R.string.album_error));
                    }
                });
            }
        });
    }

    private void show(File[] files,int index){
        File file=files[index];
        boolean movie=file.getName().endsWith(".mp4");
        LinearLayout p=page();
        int token=generation;
        LinearLayout bar=a.row();
        bar.addView(a.action(a.getString(R.string.gallery),WHITE,this::browse),-2,-1);
        bar.addView(a.label(a.getString(R.string.position,index+1,files.length),16,INK,true),
                new LinearLayout.LayoutParams(0,-1,1));
        bar.addView(a.action(a.getString(R.string.delete),0xffffd7c6,()->remove(file)),-2,-1);
        p.addView(bar,-1,a.dp(50));
        FrameLayout stage=new FrameLayout(a){
            private float x;
            @Override public boolean performClick(){return super.performClick();}
            @Override public boolean onTouchEvent(MotionEvent event){
                if(event.getActionMasked()==MotionEvent.ACTION_DOWN)x=event.getX();
                if(event.getActionMasked()==MotionEvent.ACTION_UP){
                    float delta=event.getX()-x;
                    if(delta>a.dp(50) && index>0)show(files,index-1);
                    else if(delta<-a.dp(50) && index+1<files.length)show(files,index+1);
                    else if(Math.abs(delta)<a.dp(12))performClick();
                }
                return true;
            }
        };
        stage.setBackgroundColor(INK);
        expand(p,stage);
        LinearLayout nav=a.row();
        Art prev=icon(Art.Shape.ARROW,R.string.previous,()->show(files,index-1));
        prev.setRotation(180);
        if(index==0)prev.setVisibility(View.INVISIBLE);
        nav.addView(prev,a.dp(50),-1);
        TextView center=a.label("",16,INK,true);
        LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(0,-1,1);
        params.setMargins(a.dp(8),0,a.dp(8),0);
        nav.addView(center,params);
        Art next=icon(Art.Shape.ARROW,R.string.next,()->show(files,index+1));
        if(index==files.length-1)next.setVisibility(View.INVISIBLE);
        nav.addView(next,a.dp(50),-1);
        p.addView(nav,-1,a.dp(52));
        if(movie){
            VideoView clip=new VideoView(a);
            player=clip;
            playButton=center;
            stage.addView(clip,new FrameLayout.LayoutParams(-1,-1,Gravity.CENTER));
            center.setText(R.string.loading);
            center.setBackground(a.fill(0xffa9e7cc,0));
            clip.setOnPreparedListener(mp->{
                if(token!=generation)return;
                Runnable toggle=()->{
                    if(token!=generation)return;
                    if(clip.isPlaying()){clip.pause();center.setText(R.string.resume);}
                    else{clip.start();center.setText(R.string.pause);}
                };
                a.clickable(center,toggle);
                stage.setOnClickListener(v->toggle.run());
                if(confirm==null || !confirm.isShowing())toggle.run();
                else center.setText(R.string.resume);
            });
            clip.setOnCompletionListener(mp->{if(token==generation)center.setText(R.string.replay);});
            clip.setOnErrorListener((mp,what,extra)->{
                if(token==generation)center.setText(R.string.album_error);
                return true;
            });
            clip.setVideoPath(file.getPath());
        }else{
            ImageView image=new ImageView(a);
            image.setScaleType(ImageView.ScaleType.FIT_CENTER);
            stage.addView(image,-1,-1);
            load(image,file,false,0,token);
            center.setText(android.text.format.DateFormat.getDateFormat(a).format(new java.util.Date(file.lastModified())));
        }
        dialog.setOnCancelListener(d->{if(d==dialog)browse();});
        dialog.show();
    }

    private void remove(File file){
        if(player!=null && player.isPlaying())playButton.performClick();
        confirm=new android.app.AlertDialog.Builder(a)
                .setMessage(R.string.album_delete)
                .setNegativeButton(R.string.back,null)
                .setPositiveButton(R.string.delete,(d,id)->{
                    if(!file.delete())a.toast(a.getString(R.string.delete_failed));
                    browse();
                }).show();
    }

    void close(){
        generation++;
        if(confirm!=null){confirm.dismiss();confirm=null;}
        if(player!=null){player.stopPlayback();player=null;playButton=null;}
        if(camera!=null){camera.close();camera=null;}
        if(dialog!=null){dialog.dismiss();dialog=null;}
    }
}
