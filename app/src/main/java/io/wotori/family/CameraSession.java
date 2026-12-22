package io.wotori.family;

import android.graphics.ImageFormat;
import android.graphics.Matrix;
import android.graphics.SurfaceTexture;
import android.hardware.camera2.*;
import android.media.Image;
import android.media.ImageReader;
import android.media.MediaRecorder;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Size;
import android.view.Surface;
import android.view.TextureView;
import java.io.File;
import java.io.FileOutputStream;
import java.util.*;

import static android.hardware.camera2.CameraCharacteristics.*;

/** A single lens and preview. Every async callback belongs to this session only. */
final class CameraSession implements TextureView.SurfaceTextureListener {
    interface Events {
        void ready(boolean canFlip);
        void recording(long seconds);
        void saved();
        void failed(int message);
    }

    private final MainActivity a;
    private final CameraRoll roll;
    private final Events events;
    private final Handler handler=new Handler(Looper.getMainLooper());
    private final TextureView view;
    private final boolean preferFront;
    private CameraDevice camera;
    private CameraCaptureSession session;
    private Surface preview, input;
    private ImageReader reader;
    private MediaRecorder recorder;
    private Size size;
    private File draft;
    private boolean front, canFlip, closed, recording, busy=true;
    private int angle;
    private long started;

    CameraSession(MainActivity a,CameraRoll roll,TextureView view,boolean front,Events events){
        this.a=a;
        this.roll=roll;
        this.events=events;
        this.view=view;
        preferFront=front;
        view.setSurfaceTextureListener(this);
    }

    private static Size best(Size[] options,int width){
        return Arrays.stream(options).min(Comparator.comparingInt(s->Math.abs(width-s.getWidth()))).orElseThrow();
    }

    @android.annotation.SuppressLint("MissingPermission")
    public void onSurfaceTextureAvailable(SurfaceTexture texture,int w,int h){
        if(closed)return;
        try{
            CameraManager manager=a.getSystemService(CameraManager.class);
            String rear=null,selfie=null;
            for(String id:manager.getCameraIdList()){
                Integer facing=manager.getCameraCharacteristics(id).get(LENS_FACING);
                if(Objects.equals(facing,LENS_FACING_BACK) && rear==null)rear=id;
                if(Objects.equals(facing,LENS_FACING_FRONT) && selfie==null)selfie=id;
            }
            canFlip=rear!=null && selfie!=null;
            front=rear==null || preferFront && selfie!=null;
            String id=front?selfie:rear;
            CameraCharacteristics info=manager.getCameraCharacteristics(Objects.requireNonNull(id));
            int rotation=a.getWindowManager().getDefaultDisplay().getRotation()*90;
            angle=(info.get(SENSOR_ORIENTATION)+(front?rotation:-rotation)+360)%360;
            var config=Objects.requireNonNull(info.get(SCALER_STREAM_CONFIGURATION_MAP));
            List<Size> previews=Arrays.asList(config.getOutputSizes(SurfaceTexture.class));
            Size[] common=Arrays.stream(config.getOutputSizes(MediaRecorder.class))
                    .filter(previews::contains).filter(s->s.getWidth()<=1920).toArray(Size[]::new);
            size=best(common,1280);
            Size[] photos=config.getOutputSizes(ImageFormat.JPEG);
            Size[] same=Arrays.stream(photos)
                    .filter(s->s.getWidth()*size.getHeight()==s.getHeight()*size.getWidth()).toArray(Size[]::new);
            Size jpeg=best(same.length>0?same:photos,2560);
            reader=ImageReader.newInstance(jpeg.getWidth(),jpeg.getHeight(),ImageFormat.JPEG,2);
            reader.setOnImageAvailableListener(this::savePhoto,handler);
            texture.setDefaultBufferSize(size.getWidth(),size.getHeight());
            transform(w,h);
            preview=new Surface(texture);
            manager.openCamera(id,new CameraDevice.StateCallback(){
                public void onOpened(CameraDevice d){
                    if(closed){d.close();return;}
                    camera=d;
                    configure(false);
                }
                public void onDisconnected(CameraDevice d){d.close();fail();}
                public void onError(CameraDevice d,int error){d.close();fail();}
            },handler);
        }catch(Exception ex){fail();}
    }

    private void transform(int w,int h){
        if(size==null || w==0 || h==0)return;
        boolean swap=angle%180!=0;
        float ratio=swap?(float)size.getHeight()/size.getWidth():(float)size.getWidth()/size.getHeight();
        float scale=ratio*h/w;
        Matrix m=new Matrix();
        int display=a.getWindowManager().getDefaultDisplay().getRotation()*90;
        m.setScale(Math.max(1,scale),Math.max(1,1/scale),w/2f,h/2f);
        if(display%180!=0)m.postScale((float)h/w,(float)w/h,w/2f,h/2f);
        m.postRotate(-display,w/2f,h/2f);
        view.setTransform(m);
    }

    public void onSurfaceTextureSizeChanged(SurfaceTexture s,int w,int h){transform(w,h);}
    public void onSurfaceTextureUpdated(SurfaceTexture s){}
    public boolean onSurfaceTextureDestroyed(SurfaceTexture s){close();return true;}

    private void configure(boolean movie){
        try{
            if(session!=null){session.close();session=null;}
            Surface output=movie?input:reader.getSurface();
            int template=movie?CameraDevice.TEMPLATE_RECORD:CameraDevice.TEMPLATE_PREVIEW;
            var request=camera.createCaptureRequest(template);
            request.addTarget(preview);
            if(movie)request.addTarget(output);
            camera.createCaptureSession(Arrays.asList(preview,output),new CameraCaptureSession.StateCallback(){
                public void onConfigureFailed(CameraCaptureSession s){fail();}
                public void onConfigured(CameraCaptureSession s){
                    if(closed){s.close();return;}
                    session=s;
                    try{
                        s.setRepeatingRequest(request.build(),null,handler);
                        if(movie){
                            recorder.start();
                            recording=true;
                            started=SystemClock.elapsedRealtime();
                            tick();
                        }else{
                            busy=false;
                            events.ready(canFlip);
                        }
                    }catch(Exception e){fail();}
                }
            },handler);
        }catch(Exception e){fail();}
    }

    void photo(){
        if(busy || closed)return;
        busy=true;
        try{
            var snap=camera.createCaptureRequest(CameraDevice.TEMPLATE_STILL_CAPTURE);
            snap.addTarget(reader.getSurface());
            snap.set(CaptureRequest.JPEG_ORIENTATION,angle);
            session.capture(snap.build(),new CameraCaptureSession.CaptureCallback(){
                @Override public void onCaptureFailed(CameraCaptureSession s,CaptureRequest r,CaptureFailure f){fail();}
            },handler);
        }catch(Exception e){fail();}
    }

    private void savePhoto(ImageReader source){
        if(closed)return;
        try(Image image=source.acquireLatestImage()){
            if(image==null)return;
            draft=roll.draft();
            try(FileOutputStream out=new FileOutputStream(draft)){
                var bytes=image.getPlanes()[0].getBuffer();
                while(bytes.hasRemaining())out.getChannel().write(bytes);
            }
            if(!roll.save(draft,false))throw new java.io.IOException();
            draft=null;
            busy=false;
            events.ready(canFlip);
            events.saved();
        }catch(Exception e){fail();}
    }

    void video(){
        if(busy || closed)return;
        busy=true;
        try{
            draft=roll.draft();
            recorder=new MediaRecorder();
            recorder.setAudioSource(MediaRecorder.AudioSource.MIC);
            recorder.setVideoSource(MediaRecorder.VideoSource.SURFACE);
            recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);
            recorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC);
            recorder.setAudioSamplingRate(44100);
            recorder.setAudioEncodingBitRate(96000);
            recorder.setVideoEncoder(MediaRecorder.VideoEncoder.H264);
            recorder.setVideoSize(size.getWidth(),size.getHeight());
            recorder.setVideoFrameRate(30);
            recorder.setVideoEncodingBitRate(3500000);
            recorder.setOrientationHint(angle);
            recorder.setOutputFile(draft.getPath());
            recorder.setOnErrorListener((r,x,y)->fail());
            recorder.prepare();
            input=recorder.getSurface();
            configure(true);
        }catch(Exception e){fail();}
    }

    private void tick(){
        if(closed || !recording)return;
        long seconds=(SystemClock.elapsedRealtime()-started)/1000;
        if(seconds>=120){stop();return;}
        events.recording(seconds);
        handler.postDelayed(this::tick,250);
    }

    void stop(){
        if(!recording)return;
        if(SystemClock.elapsedRealtime()-started<900){a.toast(a.getString(R.string.short_record));return;}
        recording=false;
        boolean saved=finishVideo();
        close();
        if(saved)events.saved();
        else events.failed(R.string.save_failed);
    }

    private boolean finishVideo(){
        try{
            if(session!=null)session.stopRepeating();
            recorder.stop();
            return roll.save(draft,true);
        }catch(Exception ex){return false;}
    }

    private void fail(){
        if(closed)return;
        close();
        events.failed(R.string.camera_error);
    }

    void close(){
        if(closed)return;
        closed=true;
        if(recording){recording=false;finishVideo();}
        if(session!=null)session.close();
        if(camera!=null)camera.close();
        if(reader!=null)reader.close();
        if(recorder!=null)recorder.release();
        if(input!=null)input.release();
        if(preview!=null)preview.release();
        if(draft!=null)draft.delete();
    }
}
