package studio.nexttake;

import org.junit.Test;
import static org.junit.Assert.*;
import static android.hardware.camera2.CameraMetadata.*;

public class WhiteBalanceTest {
    private final Lens.Settings s=new Lens.Settings();
    private final float[] gain=new float[3];
    private final WhiteBalance pixel=WhiteBalance.rendered(new int[]{CONTROL_AWB_MODE_AUTO,CONTROL_AWB_MODE_DAYLIGHT});
    @Test public void renderedScaleIsContinuousAndNeutralAtReference(){
        s.wb=CONTROL_AWB_MODE_OFF;
        assertEquals(CONTROL_AWB_MODE_DAYLIGHT,pixel.manualMode);
        assertEquals(800,pixel.steps);
        double previous=0;
        for(int i=0;i<=pixel.steps;i++){
            s.temp=pixel.kelvin(i);
            assertEquals(2000+i*10,s.temp);
            assertEquals(i,pixel.index(s.temp));
            pixel.gains(s,gain);
            if(s.temp==5500)assertArrayEquals(new float[]{1,1,1},gain,0f);
            double ratio=gain[0]/gain[2];
            assertTrue(ratio>previous);
            assertEquals(1,.2126*gain[0]+.7152*gain[1]+.0722*gain[2],1e-6);
            previous=ratio;
        }
    }
    @Test public void autoAndNativeAvoidDoubleCorrection(){
        s.temp=3000;s.tint=20;
        pixel.gains(s,gain);
        assertArrayEquals(new float[]{1,1,1},gain,0f);
        s.wb=CONTROL_AWB_MODE_OFF;
        WhiteBalance sensor=WhiteBalance.sensor(2500,8012,true);
        assertEquals(8012,sensor.kelvin(sensor.index(9999)));
        assertEquals(2500,sensor.kelvin(sensor.index(1500)));
        sensor.gains(s,gain);
        assertArrayEquals(new float[]{1,1,1},gain,0f);
        WhiteBalance.sensor(2500,8000,false).gains(s,gain);
        assertEquals(gain[0],gain[2],0f);
        assertTrue(gain[1]<gain[0]);
        assertEquals(CONTROL_AWB_MODE_AUTO,WhiteBalance.rendered(null).manualMode);
    }
}
