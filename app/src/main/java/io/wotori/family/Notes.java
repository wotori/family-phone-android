package io.wotori.family;

import android.Manifest;
import android.app.AlertDialog;
import android.content.pm.PackageManager;
import android.graphics.SurfaceTexture;
import android.hardware.camera2.*;
import android.media.MediaPlayer;
import android.media.MediaRecorder;
import android.os.Handler;
import android.os.Looper;
import android.util.Size;
import android.view.Surface;
import android.view.TextureView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.*;

import static io.wotori.family.MainActivity.*;

/** A recording exists in cache until the child explicitly accepts it. */
final class Notes {
    private final MainActivity a;
    private final Handler handler=new Handler(Looper.getMainLooper());
    private AlertDialog dialog;
    private MediaRecorder recorder;
    private MediaPlayer player;
    private CameraDevice camera;
    private Surface surface;
    private File draft;
    private int generation;
    private long start;
    private boolean recording;
    private boolean video;
    private int parent;

    Notes(MainActivity a) {
        this.a=a;
        for(String ext:new String[]{"mp4","m4a"}) new File(a.getCacheDir(),"draft."+ext).delete();
    }

    void record(int who,boolean movie) {
        video=movie;
        parent=who;
        if(a.checkSelfPermission(Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED
                || movie && a.checkSelfPermission(Manifest.permission.CAMERA)!=PackageManager.PERMISSION_GRANTED){
            String[] perms=movie ? new String[]{Manifest.permission.RECORD_AUDIO,Manifest.permission.CAMERA}
                    :new String[]{Manifest.permission.RECORD_AUDIO};
            a.requestPermissions(perms,10);
            return;
        }
        close();
        int token=generation;
        draft=new File(a.getCacheDir(),movie?"draft.mp4":"draft.m4a");
        LinearLayout pane=pane();
        TextView time=a.label(a.getString(R.string.preparing),18,INK,true);
        if(movie){
            texture(pane,token,t->openCamera(token,t,time));
        }else pane.addView(new Art(a,Art.Shape.VOICE),a.dp(80),a.dp(80));
        pane.addView(time,-1,a.dp(54));
        pane.addView(a.action(a.getString(R.string.stop),0xffffb69b,this::stop),-1,-2);
        show(a.getString(movie?R.string.video_to:R.string.voice_to,a.messaging.shared()?a.getString(R.string.family_for):a.from(who)),pane);
        if(!movie) prepare(token,null,null,0,time);
    }

    private LinearLayout pane(){
        LinearLayout p=a.column();
        p.setPadding(a.dp(16),a.dp(14),a.dp(16),0);
        return p;
    }

    private void show(String title,LinearLayout p){
        android.widget.ScrollView sc=new android.widget.ScrollView(a);
        sc.addView(p);
        dialog=new AlertDialog.Builder(a).setTitle(title).setView(sc)
                .setNegativeButton(a.getString(R.string.close),null).create();
        dialog.setOnDismissListener(d->{ if(d==dialog) close(); });
        dialog.show();
    }

    private interface Ready { void accept(TextureView t); }
    private void texture(LinearLayout p,int token,Ready ready) {
        int n=Math.min(a.dp(202),a.getResources().getDisplayMetrics().widthPixels/2);
        TextureView t=new TextureView(a);
        p.addView(t,n,n);
        t.setOutlineProvider(new android.view.ViewOutlineProvider() {
            @Override public void getOutline(android.view.View v,android.graphics.Outline out) {
                out.setOval(0,0,v.getWidth(),v.getHeight());
            }
        });
        t.setClipToOutline(true);
        t.setSurfaceTextureListener(new TextureView.SurfaceTextureListener(){
            public void onSurfaceTextureAvailable(SurfaceTexture s,int w,int h){
                if(generation==token) ready.accept(t);
            }
            public boolean onSurfaceTextureDestroyed(SurfaceTexture s){return true;}
            public void onSurfaceTextureSizeChanged(SurfaceTexture s,int w,int h){}
            public void onSurfaceTextureUpdated(SurfaceTexture s){}
        });
    }

    private static void crop(TextureView t,int w,int h,boolean mirror) {
        if(w<1 || h<1)return;
        android.graphics.Matrix m=new android.graphics.Matrix();
        m.setScale((mirror?-1:1)*Math.max(1f,(float)w/h),Math.max(1f,(float)h/w),
                t.getWidth()/2f,t.getHeight()/2f);
        t.setTransform(m);
    }

    @android.annotation.SuppressLint("MissingPermission")
    private void openCamera(int token,TextureView t,TextView time){
        try {
            CameraManager cm=a.getSystemService(CameraManager.class);
            for(String id:cm.getCameraIdList()){
                CameraCharacteristics ch=cm.getCameraCharacteristics(id);
                if(!Objects.equals(ch.get(CameraCharacteristics.LENS_FACING),CameraCharacteristics.LENS_FACING_FRONT))continue;
                var config=Objects.requireNonNull(ch.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP));
                List<Size> supported=Arrays.asList(config.getOutputSizes(SurfaceTexture.class));
                Size size=Arrays.stream(config.getOutputSizes(MediaRecorder.class))
                        .filter(supported::contains).filter(s->s.getWidth()<=1280)
                        .min(Comparator.comparingInt(s->Math.abs(s.getWidth()-640))).orElseThrow();
                int angle=(ch.get(CameraCharacteristics.SENSOR_ORIENTATION)+
                        a.getWindowManager().getDefaultDisplay().getRotation()*90)%360;
                t.getSurfaceTexture().setDefaultBufferSize(size.getWidth(),size.getHeight());
                boolean swap=angle%180!=0;
                crop(t,swap?size.getHeight():size.getWidth(),swap?size.getWidth():size.getHeight(),true);
                surface=new Surface(t.getSurfaceTexture());
                cm.openCamera(id,new CameraDevice.StateCallback(){
                    public void onOpened(CameraDevice device){
                        if(token!=generation){ device.close();return; }
                        camera=device;
                        prepare(token,surface,size,angle,time);
                    }
                    public void onDisconnected(CameraDevice d){ d.close();fail(token); }
                    public void onError(CameraDevice d,int code){ d.close();fail(token); }
                },handler);
                return;
            }
        } catch(Exception e){ android.util.Log.w("Notes","Camera",e); }
        fail(token);
    }

    private void prepare(int token,Surface preview,Size size,int angle,TextView time){
        try {
            recorder=new MediaRecorder();
            recorder.setAudioSource(MediaRecorder.AudioSource.MIC);
            if(video)recorder.setVideoSource(MediaRecorder.VideoSource.SURFACE);
            recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);
            recorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC);
            recorder.setAudioSamplingRate(44100);
            recorder.setAudioEncodingBitRate(64000);
            if(video){
                recorder.setVideoEncoder(MediaRecorder.VideoEncoder.H264);
                recorder.setVideoSize(size.getWidth(),size.getHeight());
                recorder.setVideoFrameRate(30);
                recorder.setVideoEncodingBitRate(1200000);
                recorder.setOrientationHint(angle);
            }
            recorder.setOutputFile(draft.getPath());
            recorder.setOnErrorListener((r,w,x)->fail(token));
            recorder.prepare();
            if(!video){ begin(token,time);return; }
            Surface input=recorder.getSurface();
            var request=camera.createCaptureRequest(CameraDevice.TEMPLATE_RECORD);
            request.addTarget(preview);
            request.addTarget(input);
            camera.createCaptureSession(Arrays.asList(preview,input),new CameraCaptureSession.StateCallback(){
                public void onConfigureFailed(CameraCaptureSession s){fail(token);}
                public void onConfigured(CameraCaptureSession s){
                    if(token!=generation){s.close();return;}
                    try{
                        s.setRepeatingRequest(request.build(),null,handler);
                        begin(token,time);
                    }catch(Exception e){fail(token);}
                }
            },handler);
        } catch(Exception e){ android.util.Log.w("Notes","Recorder",e);fail(token); }
    }

    private void begin(int token,TextView time){
        try{
            recorder.start();
            recording=true;
            start=android.os.SystemClock.elapsedRealtime();
            handler.post(new Runnable(){
                public void run(){
                    if(token!=generation||!recording)return;
                    long sec=(android.os.SystemClock.elapsedRealtime()-start)/1000;
                    if(sec>=20){ stop();return; }
                    time.setText(a.getString(R.string.record_seconds,sec));
                    handler.postDelayed(this,200);
                }
            });
        }catch(Exception e){fail(token);}
    }

    private void stop(){
        if(!recording)return;
        if(android.os.SystemClock.elapsedRealtime()-start<900){a.toast(a.getString(R.string.short_record));return;}
        recording=false;
        try{ recorder.stop(); }catch(RuntimeException e){fail(generation);return;}
        File f=draft;
        draft=null;
        close();
        play(f,true);
    }

    void messages(int who) {
        parent=who;
        File[] files=a.messaging.directory(who).listFiles((dir,name)->name.endsWith(".mp4")||name.endsWith(".m4a")||name.endsWith(".ogg"));
        if(files==null||files.length==0){a.toast(a.getString(R.string.empty));return;}
        Arrays.sort(files,Comparator.comparingLong(File::lastModified).reversed());
        String[] items=new String[files.length];
        Locale locale=a.getResources().getConfiguration().getLocales().get(0);
        String pattern=android.text.format.DateFormat.getBestDateTimePattern(locale,"MMddHHmm");
        SimpleDateFormat fmt=new SimpleDateFormat(pattern,locale);
        for(int i=0;i<files.length;i++){
            String name=files[i].getName();
            boolean movie=name.endsWith(".mp4");
            String when=fmt.format(files[i].lastModified());
            int sender=a.messaging.shared() && name.startsWith("in-1-")?1:a.messaging.shared()?0:who;
            items[i]=name.startsWith("in-")
                    ? a.getString(movie?R.string.received_video:R.string.received_voice,a.from(sender),when)
                    : a.getString(movie?R.string.my_video:R.string.my_voice,when);
        }
        new AlertDialog.Builder(a).setTitle(a.messaging.shared()?a.getString(R.string.family_chat):a.name(who)).setItems(items,(d,i)->play(files[i],false))
                .setNegativeButton(a.getString(R.string.back),null).show();
    }

    private void play(File f,boolean review) {
        close();
        if(review)draft=f;
        int token=generation;
        LinearLayout p=pane();
        TextView replay=a.action(a.getString(R.string.loading),0xffb7dbfc,()->{});
        replay.setEnabled(false);
        boolean movie=f.getName().endsWith(".mp4");
        if(movie) texture(p,token,t->load(token,f,t,replay));
        else p.addView(new Art(a,Art.Shape.VOICE),a.dp(70),a.dp(70));
        p.addView(replay,-1,-2);
        if(review){
            boolean connected=a.messaging.sends();
            TextView save=a.action(connected?a.getString(R.string.send_to,a.messaging.to(parent)):a.getString(R.string.save_demo),0xffa9e7cc,()->{
                File saved=new File(a.messaging.directory(parent),"local-"+UUID.randomUUID()+(movie?".mp4":".m4a"));
                if(!f.renameTo(saved)){
                    a.toast(a.getString(R.string.save_failed));return;
                }
                draft=null;close();
                if(connected)a.messaging.send(saved,parent,movie);
                else a.toast(a.getString(R.string.saved));
            });
            p.addView(save,-1,-2);
        }else {
            if(a.messaging.sends() && f.getName().startsWith("local-")){
                p.addView(a.action(a.getString(R.string.send_to,a.messaging.to(parent)),0xffa9e7cc,()->
                        new AlertDialog.Builder(a).setTitle(a.getString(R.string.resend,a.messaging.to(parent)))
                                .setMessage(a.getString(R.string.duplicate))
                                .setNegativeButton(a.getString(R.string.no),null)
                                .setPositiveButton(a.getString(R.string.yes),(d,i)->{close();a.messaging.send(f,parent,movie);}).show()),-1,-2);
            }
            p.addView(a.action(a.getString(R.string.delete),0xffffc5a9,()->new AlertDialog.Builder(a)
                .setMessage(a.getString(R.string.delete_confirm)).setNegativeButton(a.getString(R.string.back),null)
                .setPositiveButton(a.getString(R.string.delete),(d,i)->{close();if(!f.delete())a.toast(a.getString(R.string.delete_failed));}).show()),-1,-2);
        }
        show(review?a.getString(R.string.review,a.messaging.shared()?a.getString(R.string.family_for):a.from(parent)):a.messaging.shared()?a.getString(R.string.family_chat):a.name(parent),p);
        if(!movie)load(token,f,null,replay);
    }

    private void load(int token,File f,TextureView t,TextView button) {
        try{
            player=new MediaPlayer();
            if(t!=null){
                surface=new Surface(t.getSurfaceTexture());
                player.setSurface(surface);
                player.setOnVideoSizeChangedListener((mp,w,h)->crop(t,w,h,false));
            }
            player.setDataSource(f.getPath());
            player.setOnPreparedListener(mp->{
                if(token!=generation)return;
                button.setEnabled(true);
                button.setText(a.getString(R.string.pause));
                mp.setOnCompletionListener(done->button.setText(a.getString(R.string.replay)));
                a.clickable(button,()->{
                    if(mp.isPlaying()){mp.pause();button.setText(a.getString(R.string.resume));}
                    else {mp.start();button.setText(a.getString(R.string.pause));}
                });
                mp.start();
            });
            player.setOnErrorListener((mp,w,x)->{fail(token);return true;});
            player.prepareAsync();
        }catch(Exception e){fail(token);}
    }

    private void fail(int token) {
        if(token!=generation)return;
        close();
        a.toast(a.getString(R.string.media_error));
    }

    void close() {
        generation++;
        handler.removeCallbacksAndMessages(null);
        recording=false;
        if(dialog!=null){dialog.dismiss(); dialog=null;}
        if(camera!=null){camera.close();camera=null;}
        if(recorder!=null){recorder.release();recorder=null;}
        if(player!=null){player.release();player=null;}
        if(surface!=null){surface.release();surface=null;}
        if(draft!=null){draft.delete();draft=null;}
    }
}
