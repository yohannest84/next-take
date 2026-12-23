package studio.nexttake;

import org.junit.Test;
import static org.junit.Assert.*;

public class OrientationTest {
    @Test public void pixelPortraitStreamsAreAlreadyRotated() {
        float[] rear={0,-.999f,0,0,-.999f,0};
        float[] front={0,.999f,0,0,.999f,0};
        for(float[] stream:new float[][]{front,rear}){
            assertEquals(0,Orientation.remaining(stream,90));
            assertEquals(0,Orientation.remaining(stream,270));
            assertEquals(1f,Orientation.unmirror(stream),0f);
        }
        assertEquals(-1f,Orientation.unmirror(new float[]{0,.99f,0,0,-.99f,0}),0f);
    }
    @Test public void rawLandscapeStreamNeedsOneQuarterTurn(){
        float[] raw={.999f,0,0,0,0,-.999f};
        assertEquals(90,Orientation.remaining(raw,90));
        assertEquals(270,Orientation.remaining(raw,270));
        assertEquals(1f,Orientation.unmirror(raw),0f);
    }
}
