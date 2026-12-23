package studio.nexttake;

import android.graphics.*;
import android.hardware.camera2.*;
import android.hardware.camera2.params.*;
import android.util.*;
import android.os.Build;
import java.util.*;
import static android.hardware.camera2.CameraCharacteristics.*;

final class Lens {
    final String id, name, deviceId, physical;
    final CameraCharacteristics info;
    final boolean front, manual, lockable, torch, stabilized;
    final float near, minZoom, maxZoom, step;
    final Range<Integer> iso, ev;
    final WhiteBalance balance;
    final boolean wbLock;
    final Range<Long> time;
    final int[] wb, af;
    final int rotation;
    final ArrayList<Size> sizes=new ArrayList<>();
    final TreeSet<Float> stops=new TreeSet<>();
    private final StreamConfigurationMap streams;
    static boolean has(int[] list,int value) {
        if(list!=null) for(int i:list) if(i==value) return true;
        return false;
    }
    static String ratio(float r) {
        return String.format(Locale.US, "%.2f",r).replaceAll("0+$","").replaceAll("[.]$","")+"×";
    }
    Lens(CameraManager manager, String key, String component) throws CameraAccessException {
        deviceId=key;physical=component;id=component==null?key:key+"-"+component;
        info=manager.getCameraCharacteristics(key);
        CameraCharacteristics optics=component==null?info:manager.getCameraCharacteristics(component);
        front=Objects.equals(info.get(LENS_FACING),LENS_FACING_FRONT);
        rotation=optics.get(SENSOR_ORIENTATION);
        float[] lengths=optics.get(LENS_INFO_AVAILABLE_FOCAL_LENGTHS);
        name=(front?"Front":"Rear")+(component==null && !info.getPhysicalCameraIds().isEmpty()?"  ·  Auto lens":
            (lengths!=null && lengths.length>0 ? String.format(Locale.US,"  ·  %.1f mm",lengths[0]):"  ·  "+id)
            +(component==null?"":"  ·  Fixed lens"));
        StreamConfigurationMap map=streams=optics.get(SCALER_STREAM_CONFIGURATION_MAP);
        if(map!=null && map.getOutputSizes(SurfaceTexture.class)!=null) {
            List<Size> supported=Arrays.asList(map.getOutputSizes(SurfaceTexture.class));
            for(int w:new int[]{1280,1920,3840}) {
                Size size=new Size(w,w*9/16);
                if(supported.contains(size) && map.getOutputMinFrameDuration(SurfaceTexture.class,size)<=34_000_000L) sizes.add(size);
            }
            if(sizes.isEmpty()) {
                for(Size s:supported) if(s.getWidth()<=1920 && s.getWidth()>=640 &&
                    s.getWidth()*9==s.getHeight()*16) sizes.add(s);
            }
        }
        iso=info.get(SENSOR_INFO_SENSITIVITY_RANGE);
        time=info.get(SENSOR_INFO_EXPOSURE_TIME_RANGE);
        manual=has(info.get(REQUEST_AVAILABLE_CAPABILITIES),REQUEST_AVAILABLE_CAPABILITIES_MANUAL_SENSOR) && iso!=null && time!=null;
        ev=info.get(CONTROL_AE_COMPENSATION_RANGE);
        Rational fraction=info.get(CONTROL_AE_COMPENSATION_STEP);
        step=fraction==null?0:fraction.floatValue();
        lockable=Boolean.TRUE.equals(info.get(CONTROL_AE_LOCK_AVAILABLE));
        torch=Boolean.TRUE.equals(info.get(FLASH_INFO_AVAILABLE));
        stabilized=has(info.get(CONTROL_AVAILABLE_VIDEO_STABILIZATION_MODES),CONTROL_VIDEO_STABILIZATION_MODE_ON);
        af=info.get(CONTROL_AF_AVAILABLE_MODES);
        Float focus=optics.get(LENS_INFO_MINIMUM_FOCUS_DISTANCE);
        near=focus==null || !has(af,CONTROL_AF_MODE_OFF)?0:focus;
        wb=info.get(CONTROL_AWB_AVAILABLE_MODES);
        wbLock=Boolean.TRUE.equals(info.get(CONTROL_AWB_LOCK_AVAILABLE));
        Range<Integer> kelvin=Build.VERSION.SDK_INT>=36 && has(wb,CONTROL_AWB_MODE_OFF)
            && has(info.get(COLOR_CORRECTION_AVAILABLE_MODES),COLOR_CORRECTION_MODE_CCT)
            && info.getAvailableCaptureRequestKeys().contains(CaptureRequest.COLOR_CORRECTION_COLOR_TEMPERATURE)
            ?info.get(COLOR_CORRECTION_COLOR_TEMPERATURE_RANGE):null;
        boolean tint=Build.VERSION.SDK_INT>=36 && kelvin!=null
            && info.getAvailableCaptureRequestKeys().contains(CaptureRequest.COLOR_CORRECTION_COLOR_TINT);
        balance=kelvin==null?WhiteBalance.rendered(wb):WhiteBalance.sensor(kelvin.getLower(),kelvin.getUpper(),tint);
        Range<Float> zoom=Build.VERSION.SDK_INT>=30?info.get(CONTROL_ZOOM_RATIO_RANGE):null;
        Float max=info.get(SCALER_AVAILABLE_MAX_DIGITAL_ZOOM);
        minZoom=component!=null || zoom==null?1f:zoom.getLower();
        maxZoom=component!=null?1f:zoom==null?(max==null?1f:max):zoom.getUpper();
        stops.add(minZoom); stops.add(1f);
        for(float f:new float[]{2,3,5}) if(f<=maxZoom) stops.add(f);
        // Approximate the native fields of view of the logical camera's components.
        if(component==null && lengths!=null && lengths.length>0 && info.get(SENSOR_INFO_PHYSICAL_SIZE)!=null) {
            float base=lengths[0]/info.get(SENSOR_INFO_PHYSICAL_SIZE).getWidth();
            for(String child:info.getPhysicalCameraIds()) {
                try {
                    CameraCharacteristics c=manager.getCameraCharacteristics(child);
                    float r=c.get(LENS_INFO_AVAILABLE_FOCAL_LENGTHS)[0]/c.get(SENSOR_INFO_PHYSICAL_SIZE).getWidth()/base;
                    if(r>1.2 && r<maxZoom && Math.abs(Math.round(r)-r)>.15) stops.add(Math.round(r*10)/10f);
                } catch(Exception ignored) { /* Some component cameras are not publicly accessible. */ }
            }
        }
    }
    Range<Integer> rate(int fps){
        Range<Integer>[] options=info.get(CONTROL_AE_AVAILABLE_TARGET_FPS_RANGES);
        Range<Integer> best=null;
        if(options!=null)for(Range<Integer> r:options){
            if(r.getUpper()==fps && (best==null || r.getLower()>best.getLower()))best=r;
        }
        return best;
    }
    boolean supports(Size size,int fps){
        if(fps==30)return true;
        return rate(fps)!=null && streams.getOutputMinFrameDuration(SurfaceTexture.class,size)<=1_020_000_000L/fps;
    }
    static final class Settings implements Cloneable {
        int fps=30, bitrate, audioSource=android.media.MediaRecorder.AudioSource.CAMCORDER, flicker=-1;
        boolean hevc, silent, lockWbOnRecord;
        float angle;
        long exposure(){
            return angle==0?1_000_000_000L/Math.max(shutter,fps):(long)(1_000_000_000.0*angle/360/fps);
        }
        float zoom=1, focus=-1;
        boolean manual, locked, light, steady;
        int iso=200, shutter=60, ev, wb=CONTROL_AWB_MODE_AUTO;
        int temp=5500, tint;
        boolean freeze;
        Settings copy() {
            try {return (Settings)clone();} catch(CloneNotSupportedException e) {throw new AssertionError(e);}
        }
    }
    void apply(CaptureRequest.Builder b, Settings s) {
        b.set(CaptureRequest.CONTROL_MODE,CONTROL_MODE_AUTO);
        Range<Integer> best=rate(s.fps);
        if(best!=null) b.set(CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE,best);
        if(s.flicker>=0)b.set(CaptureRequest.CONTROL_AE_ANTIBANDING_MODE,s.flicker);
        if(Build.VERSION.SDK_INT>=30 && info.get(CONTROL_ZOOM_RATIO_RANGE)!=null) {
            b.set(CaptureRequest.CONTROL_ZOOM_RATIO,Math.min(maxZoom,Math.max(minZoom,s.zoom)));
        } else if(s.zoom>1) {
            Rect rect=new Rect(info.get(SENSOR_INFO_ACTIVE_ARRAY_SIZE));
            rect.inset((int)(rect.width()*(1-1/s.zoom)/2),(int)(rect.height()*(1-1/s.zoom)/2));
            b.set(CaptureRequest.SCALER_CROP_REGION,rect);
        }
        if(s.manual && manual) {
            b.set(CaptureRequest.CONTROL_AE_MODE,CONTROL_AE_MODE_OFF);
            b.set(CaptureRequest.SENSOR_SENSITIVITY,iso.clamp(s.iso));
            b.set(CaptureRequest.SENSOR_EXPOSURE_TIME,time.clamp(s.exposure()));
            b.set(CaptureRequest.SENSOR_FRAME_DURATION,1_000_000_000L/s.fps);
        } else {
            b.set(CaptureRequest.CONTROL_AE_MODE,CONTROL_AE_MODE_ON);
            if(ev!=null) b.set(CaptureRequest.CONTROL_AE_EXPOSURE_COMPENSATION,ev.clamp(s.ev));
            if(lockable) b.set(CaptureRequest.CONTROL_AE_LOCK,s.locked);
        }
        boolean manualWb=s.wb==CONTROL_AWB_MODE_OFF;
        int mode=manualWb?balance.manualMode:CONTROL_AWB_MODE_AUTO;
        if(has(wb,mode)) b.set(CaptureRequest.CONTROL_AWB_MODE,mode);
        if(wbLock)b.set(CaptureRequest.CONTROL_AWB_LOCK,mode==CONTROL_AWB_MODE_AUTO && (manualWb || s.freeze));
        if(Build.VERSION.SDK_INT>=36 && manualWb && balance.nativeCct()){
            b.set(CaptureRequest.COLOR_CORRECTION_MODE,COLOR_CORRECTION_MODE_CCT);
            b.set(CaptureRequest.COLOR_CORRECTION_COLOR_TEMPERATURE,balance.kelvin(balance.index(s.temp)));
            if(balance.nativeTint)b.set(CaptureRequest.COLOR_CORRECTION_COLOR_TINT,s.tint);
        }
        if(s.focus>=0 && near>0) {
            b.set(CaptureRequest.CONTROL_AF_MODE,CONTROL_AF_MODE_OFF);
            b.set(CaptureRequest.LENS_FOCUS_DISTANCE,Math.min(near,s.focus));
        } else if(has(af,CONTROL_AF_MODE_CONTINUOUS_VIDEO)) {
            b.set(CaptureRequest.CONTROL_AF_MODE,CONTROL_AF_MODE_CONTINUOUS_VIDEO);
        } else if(has(af,CONTROL_AF_MODE_CONTINUOUS_PICTURE)) {
            b.set(CaptureRequest.CONTROL_AF_MODE,CONTROL_AF_MODE_CONTINUOUS_PICTURE);
        }
        if(torch) b.set(CaptureRequest.FLASH_MODE,s.light?FLASH_MODE_TORCH:FLASH_MODE_OFF);
        if(stabilized) b.set(CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE,s.steady?
            CONTROL_VIDEO_STABILIZATION_MODE_ON:CONTROL_VIDEO_STABILIZATION_MODE_OFF);
    }
}
