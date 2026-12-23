package studio.nexttake;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.hardware.camera2.CameraMetadata;
import android.hardware.camera2.CameraManager;
import androidx.test.platform.app.InstrumentationRegistry;
import android.media.Image;
import android.media.ImageReader;
import android.os.Handler;
import android.os.HandlerThread;
import java.nio.ByteBuffer;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import org.junit.Test;
import static org.junit.Assert.*;

/** Exercise the real camera shader with synthetic pixels and no camera or microphone. */
public class BalancePipelineTest {
    @Test public void verifyTemperatureScaleForEachAvailableCamera() throws Exception {
        var app=InstrumentationRegistry.getInstrumentation().getTargetContext();
        CameraManager manager=app.getSystemService(CameraManager.class);
        int tested=0;
        for(String id:manager.getCameraIdList()){
            Lens lens=new Lens(manager,id,null);
            if(lens.sizes.isEmpty())continue;
            WhiteBalance wb=lens.balance;
            assertTrue(wb.steps>0);
            assertEquals(wb.min,wb.kelvin(0));
            assertEquals(wb.max,wb.kelvin(wb.steps));
            if(wb.manualMode!=CameraMetadata.CONTROL_AWB_MODE_AUTO)
                assertTrue(Lens.has(lens.wb,wb.manualMode));
            Lens.Settings s=new Lens.Settings();
            s.wb=CameraMetadata.CONTROL_AWB_MODE_OFF;
            float[] gain=new float[3];
            float last=0;
            for(int i=0;i<=wb.steps;i++){
                s.temp=wb.kelvin(i);
                wb.gains(s,gain);
                if(!wb.nativeCct())assertTrue(gain[0]/gain[2]>last);
                last=gain[0]/gain[2];
            }
            android.util.Log.i("BalanceTest",(lens.front?"Front":"Rear")+" "+wb.min+"-"+wb.max+" native="+wb.nativeCct());
            tested++;
        }
        assertTrue(tested>0);
    }
    @Test public void temperatureReachesPreviewAndMovieWithPreviewOnlyLut() throws Exception {
        HandlerThread worker=new HandlerThread("Balance test");
        worker.start();
        FutureTask<Void> task=new FutureTask<>(()->{
            try(ImageReader preview=reader();ImageReader movie=reader()){
                Pipeline gl=new Pipeline();
                try{
                    gl.open(preview.getSurface(),64,64,0,false,Look.preset(0),()->{});
                    gl.attach(movie.getSurface());
                    gl.previewOnly=true;gl.amount=1;
                    WhiteBalance wb=WhiteBalance.rendered(new int[]{CameraMetadata.CONTROL_AWB_MODE_DAYLIGHT});
                    Lens.Settings s=new Lens.Settings();
                    for(int k:new int[]{3000,8500,0}){
                        s.wb=k==0?CameraMetadata.CONTROL_AWB_MODE_AUTO:CameraMetadata.CONTROL_AWB_MODE_OFF;
                        s.temp=k;
                        wb.gains(s,gl.wbGain);
                        Canvas c=gl.input.lockCanvas(null);
                        c.drawColor(Color.rgb(120,120,120));
                        gl.input.unlockCanvasAndPost(c);
                        gl.frame(true);
                        int screen=redMinusBlue(preview),output=redMinusBlue(movie);
                        assertEquals(output,screen,3);
                        if(k==0)assertEquals(0,output,2);
                        else if(k<5500)assertTrue(output < -10);
                        else assertTrue(output > 10);
                    }
                }finally{gl.close();}
            }
            return null;
        });
        new Handler(worker.getLooper()).post(task);
        try{task.get(10,TimeUnit.SECONDS);}finally{worker.quitSafely();}
    }
    private ImageReader reader(){return ImageReader.newInstance(64,64,PixelFormat.RGBA_8888,2);}
    private int redMinusBlue(ImageReader reader)throws Exception{
        for(int i=0;i<100;i++){
            try(Image image=reader.acquireNextImage()){
                if(image!=null){
                    ByteBuffer data=image.getPlanes()[0].getBuffer();
                    return (data.get(0)&255)-(data.get(2)&255);
                }
            }
            Thread.sleep(5);
        }
        throw new AssertionError("Missing output frame");
    }
}
