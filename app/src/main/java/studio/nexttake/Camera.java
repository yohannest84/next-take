package studio.nexttake;

import android.annotation.SuppressLint;
import android.content.*;
import android.hardware.camera2.*;
import android.hardware.camera2.params.*;
import android.media.*;
import android.net.Uri;
import android.os.*;
import android.provider.MediaStore;
import android.util.*;
import android.view.Surface;
import java.util.*;

/** Enqueues all state transitions and frame delivery on one looper. */
class Camera {
    interface Events {
        void ready();
        void failed(String reason);
        void started();
        void paused(boolean pause);
        void finished(Uri uri, String error);
        void warning(String reason);
        default void meter(int iso,int shutter){}
    }
    private final Handler io, ui=new Handler(Looper.getMainLooper());
    private final Context app;
    private final Lens lens;
    private final Size size;
    private final Events events;
    private final Pipeline gl=new Pipeline();
    private CameraDevice device;
    private CameraCaptureSession session;
    private Lens.Settings settings;
    private boolean closed, ready, paused;
    private MediaRecorder recorder;
    private Uri uri;
    private ParcelFileDescriptor fd;
    private Surface output, screen;
    private int frames;
    private boolean hasSound;
    private long lastMeter;
    volatile float audioPeak;
    volatile float measuredFocus=-1;
    private MeteringRectangle[] point;
    private int pointToken;
    private long lastReading;
    private final CameraCaptureSession.CaptureCallback readings=new CameraCaptureSession.CaptureCallback(){
        public void onCaptureCompleted(CameraCaptureSession s,CaptureRequest request,TotalCaptureResult result){
            long now=SystemClock.uptimeMillis();
            if(closed || now-lastReading<450)return;
            lastReading=now;
            Integer iso=result.get(CaptureResult.SENSOR_SENSITIVITY);
            Long time=result.get(CaptureResult.SENSOR_EXPOSURE_TIME);
            Float distance=result.get(CaptureResult.LENS_FOCUS_DISTANCE);
            if(distance!=null)measuredFocus=distance;
            if(iso!=null && time!=null && time>0)ui.post(()->events.meter(iso,Math.round(1_000_000_000f/time)));
        }
    };

    Camera(Context context, Handler io, Lens lens, Size size, Events events) {
        app=context.getApplicationContext();
        this.io=io; this.lens=lens; this.size=size; this.events=events;
    }
    @SuppressLint("MissingPermission")
    void open(Surface target, Lens.Settings initial, Look look, float amount) {
        io.post(()->{
            screen=target; settings=initial;
            try {
                gl.open(target,size.getWidth(),size.getHeight(),lens.rotation,lens.front,look,this::frame);
                gl.amount=amount;
                lens.balance.gains(settings,gl.wbGain);
                app.getSystemService(CameraManager.class).openCamera(lens.deviceId,new CameraDevice.StateCallback(){
                    public void onOpened(CameraDevice d) {
                        if(closed) { d.close(); return; }
                        device=d;
                        try {
                            OutputConfiguration dest=new OutputConfiguration(gl.input);
                            if(lens.physical!=null) dest.setPhysicalCameraId(lens.physical);
                            d.createCaptureSession(new SessionConfiguration(SessionConfiguration.SESSION_REGULAR,
                                Collections.singletonList(dest),io::post,new CameraCaptureSession.StateCallback(){
                                public void onConfigured(CameraCaptureSession s) {
                                    if(closed) {s.close();return;}
                                    session=s;
                                    try { repeat(); }
                                    catch(Exception e) {fail("Camera settings rejected. Try another lens.",e);}
                                }
                                public void onConfigureFailed(CameraCaptureSession s) {
                                    fail("Try a smaller video size or another lens.",null);
                                }
                            }));
                        } catch(Exception e) {fail("Could not start camera preview.",e);}
                    }
                    public void onError(CameraDevice d,int code) {d.close();fail("Camera error "+code+". Close other camera apps and retry.",null);}
                    public void onDisconnected(CameraDevice d) {d.close();fail("Camera disconnected.",null);}
                },io);
                io.postDelayed(()->{if(!ready && !closed) fail("No camera frames. Try another lens or size.",null);},15000);
            } catch(Exception e) {fail("Preview unavailable. Check camera access and retry.",e);}
        });
    }
    private void repeat() throws CameraAccessException {
        CaptureRequest.Builder b=device.createCaptureRequest(CameraDevice.TEMPLATE_RECORD);
        b.addTarget(gl.input); lens.apply(b,settings);
        if(recorder!=null && lens.wbLock && settings.lockWbOnRecord && settings.wb==CaptureRequest.CONTROL_AWB_MODE_AUTO)
            b.set(CaptureRequest.CONTROL_AWB_LOCK,true);
        if(point!=null && settings.focus<0){
            b.set(CaptureRequest.CONTROL_AF_REGIONS,point);
            if(lens.info.get(CameraCharacteristics.CONTROL_MAX_REGIONS_AE)>0 && !settings.manual)
                b.set(CaptureRequest.CONTROL_AE_REGIONS,point);
        }
        session.setRepeatingRequest(b.build(),readings,io);
    }
    void spot(float x,float y){
        io.post(()->{
            if(closed || session==null)return;
            android.graphics.Rect rect=lens.info.get(CameraCharacteristics.SENSOR_INFO_ACTIVE_ARRAY_SIZE);
            if(rect==null)return;
            // Undo preview reflection and the portrait transform, then account for the 16:9 sensor crop.
            float u=lens.front?1-x:x;
            float sx=lens.rotation==270?1-y:y, sy=lens.rotation==270?u:1-u;
            float w=Math.min(rect.width(),rect.height()*16f/9),h=w*9/16;
            if(Build.VERSION.SDK_INT<30 || lens.info.get(CameraCharacteristics.CONTROL_ZOOM_RATIO_RANGE)==null){
                w/=settings.zoom;h/=settings.zoom;
            }
            int radius=Math.max(5,(int)(h*.07f));
            int cx=(int)(rect.centerX()+(sx-.5f)*w),cy=(int)(rect.centerY()+(sy-.5f)*h);
            cx=Math.min(rect.right-radius,Math.max(rect.left+radius,cx));
            cy=Math.min(rect.bottom-radius,Math.max(rect.top+radius,cy));
            point=new MeteringRectangle[]{new MeteringRectangle(cx-radius,cy-radius,2*radius,2*radius,1000)};
            int token=++pointToken;
            try{repeat();}catch(Exception e){point=null;Log.w("NextTake","Focus region",e);}
            io.postDelayed(()->{
                if(closed || pointToken!=token)return;
                point=null;
                try{repeat();}catch(Exception e){Log.w("NextTake","Reset region",e);}
            },3500);
        });
    }
    void apply(Lens.Settings value) { apply(value,false); }
    void apply(Lens.Settings value,boolean balanceOnly) {
        io.post(()->{
            if(closed) return;
            // Once the camera is on a fixed reference, only the shader changes during a drag.
            boolean shaderOnly=balanceOnly && !lens.balance.nativeCct()
                && settings.wb==CaptureRequest.CONTROL_AWB_MODE_OFF && value.wb==settings.wb;
            settings=value;
            lens.balance.gains(settings,gl.wbGain);
            if(shaderOnly)return;
            try { if(session!=null) repeat(); }
            catch(Exception e) { Log.w("Next Take","Settings",e); ui.post(()->events.warning("The camera rejected that combination.")); }
        });
    }
    void monitor(int mode,int threshold,boolean previewOnly,boolean mirror){
        io.post(()->{
            gl.assist=mode;gl.threshold=threshold/100f;gl.previewOnly=previewOnly;gl.mirrorVideo=mirror;
        });
    }
    void look(Look look,float strength) {
        io.post(()->{
            if(closed) return;
            try { if(look!=null) gl.grade(look); gl.amount=strength; }
            catch(Exception e) {fail("Could not load this look.",e);}
        });
    }
    private void frame() {
        if(closed) return;
        try {
            boolean writing=recorder!=null && !paused;
            gl.frame(writing);
            if(writing) {
                frames++;
                if(hasSound && SystemClock.uptimeMillis()-lastMeter>75){
                    lastMeter=SystemClock.uptimeMillis();
                    try{audioPeak=recorder.getMaxAmplitude()/32767f;}catch(IllegalStateException ignored){}
                }
            }
            if(!ready) {ready=true; ui.post(events::ready);}
        } catch(Exception e) {fail("Preview interrupted. Tap to retry.",e);}
    }
    void start(String file,boolean audio) {
        io.post(()->{
            if(closed || !ready || recorder!=null) { ui.post(()->events.finished(null,"Camera unavailable.")); return; }
            try {
                ContentValues v=new ContentValues();
                v.put(MediaStore.Video.Media.DISPLAY_NAME,file+".mp4");
                v.put(MediaStore.Video.Media.MIME_TYPE,"video/mp4");
                v.put(MediaStore.Video.Media.RELATIVE_PATH,Environment.DIRECTORY_MOVIES+"/NextTake");
                v.put(MediaStore.Video.Media.IS_PENDING,1);
                ContentResolver resolver=app.getContentResolver();
                uri=Objects.requireNonNull(resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI,v));
                fd=Objects.requireNonNull(resolver.openFileDescriptor(uri,"rw"));
                MediaRecorder r=Build.VERSION.SDK_INT>=31?new MediaRecorder(app):new MediaRecorder();
                recorder=r;
                r.setOnErrorListener((source,what,extra)->{
                    if(recorder==source) finish(false,"Recording interrupted.");
                });
                r.setOnInfoListener((source,what,extra)->{
                    if(recorder==source && what==MediaRecorder.MEDIA_RECORDER_INFO_MAX_FILESIZE_REACHED) finish(true,"File limit reached.");
                });
                hasSound=audio;
                if(audio) r.setAudioSource(settings.audioSource);
                r.setVideoSource(MediaRecorder.VideoSource.SURFACE);
                r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);
                r.setVideoEncoder(settings.hevc?MediaRecorder.VideoEncoder.HEVC:MediaRecorder.VideoEncoder.H264);
                int mbps=settings.bitrate>0?settings.bitrate:(size.getWidth()>=3840?55:size.getWidth()>=1920?18:8)*(settings.fps>30?2:1);
                r.setVideoEncodingBitRate(mbps*1_000_000);
                r.setVideoFrameRate(settings.fps);
                r.setVideoSize(size.getHeight(),size.getWidth());
                if(audio) {
                    r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC);
                    r.setAudioSamplingRate(48000);
                    r.setAudioEncodingBitRate(160000);
                }
                r.setOutputFile(fd.getFileDescriptor());
                r.prepare();
                output=r.getSurface();
                gl.attach(output);
                frames=0; paused=false;
                r.start();
                if(settings.lockWbOnRecord)repeat();
                ui.post(events::started);
            } catch(Exception e) {
                Log.e("Next Take","Start recording",e);
                finish(false,"Can't record. Check storage or try a lower resolution.");
            }
        });
    }
    void pause(boolean pause) {
        io.post(()->{
            if(recorder==null || paused==pause) return;
            try {
                if(pause) recorder.pause(); else recorder.resume();
                paused=pause;
                ui.post(()->events.paused(pause));
            } catch(Exception e) {finish(true,"Could not pause or resume. Take ended.");}
        });
    }
    void stop() { io.post(()->{if(recorder!=null) finish(true,null);}); }
    private void finish(boolean save,String error) {
        Uri result=null;
        gl.detach();
        if(recorder!=null) {
            if(save) try {recorder.stop();} catch(RuntimeException e) {
                Log.e("Next Take","Finalize",e); save=false; error="Take couldn't be finalized. Try a longer take.";
            }
            recorder.release(); recorder=null;
            audioPeak=0;
            if(!closed && settings.lockWbOnRecord)try{repeat();}catch(Exception e){Log.w("Next Take","Restore white balance",e);}
        }
        if(output!=null) {output.release();output=null;}
        if(fd!=null) {try{fd.close();}catch(Exception ignored){} fd=null;}
        if(uri!=null) {
            try {
                if(save && frames>0) {
                    ContentValues v=new ContentValues();
                    v.put(MediaStore.Video.Media.IS_PENDING,0);
                    if(app.getContentResolver().update(uri,v,null,null)>0) result=uri;
                }
                if(result==null) app.getContentResolver().delete(uri,null,null);
            } catch(Exception e) {Log.e("Next Take","Publish",e);error="Check storage. Couldn't publish this take.";}
            uri=null;
        }
        Uri saved=result;
        String message=error==null && saved==null?"No frames saved. Try again.":error;
        ui.post(()->events.finished(saved,message));
    }
    private void fail(String reason,Exception e) {
        if(closed) return;
        Log.e("Next Take",reason,e);
        release();
        ui.post(()->events.failed(reason));
    }
    void close(){ io.post(this::release); }
    private void release() {
        if(closed) return;
        closed=true;
        if(recorder!=null) finish(true,null);
        if(session!=null) session.close();
        if(device!=null) device.close();
        gl.close();
        if(screen!=null) screen.release();
    }
}
