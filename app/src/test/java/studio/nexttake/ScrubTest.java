package studio.nexttake;
import org.junit.Test;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;
import android.view.*;
import android.widget.*;
import java.util.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=34)
public class ScrubTest {
    private void touch(View v,int action,float x,float y){
        MotionEvent e=MotionEvent.obtain(100,200,action,x,y,0);
        v.dispatchTouchEvent(e);e.recycle();
    }
    @Test public void dragDoesNotOpenDialogAndCanReverseAtLimit(){
        View v=new TextView(RuntimeEnvironment.getApplication());
        int[] a={0,5,0,0};
        v.setOnClickListener(b->a[0]++);
        new Scrub(v,horizontal->new Scrub.Scale("test",1,8,a[1],12,String::valueOf,n->a[1]=n,n->a[2]++),
            new Scrub.Display(){public void show(Scrub.Scale s){}public void end(){a[3]++;}},null);
        touch(v,0,0,0);touch(v,1,1,1);assertEquals(1,a[0]);
        touch(v,0,0,0);touch(v,2,0,-600);assertEquals(8,a[1]);
        touch(v,2,0,-550);assertTrue(a[1]<8);touch(v,1,0,-550);
        assertEquals(1,a[0]);assertEquals(1,a[2]);assertEquals(1,a[3]);
        touch(v,0,0,0);touch(v,2,300,0);touch(v,3,300,0);assertEquals(1,a[2]);
    }
    @Test public void manualStepsBracketLiveExposure(){
        var options=DialStops.supported(DialStops.ISO,75,940,812);
        assertEquals(Arrays.asList(800,812,940),options.subList(options.size()-3,options.size()));
        assertEquals(75,(int)options.get(0));
    }
}
