package io.wotori.family;

import android.Manifest;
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
        TextView title=a.label(a.getString(R.string.camera),18,INK,true);
        bar.addView(title,new LinearLayout.LayoutParams(0,-1,1));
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
                row.setVisibility(View.GONE);
                flip.setVisibility(View.INVISIBLE);
                stop.setVisibility(View.VISIBLE);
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

    void close(){
        if(camera!=null){camera.close();camera=null;}
        if(dialog!=null){dialog.dismiss();dialog=null;}
    }
}
