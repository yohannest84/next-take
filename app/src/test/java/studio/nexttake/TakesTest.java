package studio.nexttake;

import android.content.SharedPreferences;
import android.net.Uri;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import java.util.*;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=34)
public class TakesTest {
    @Test public void migratedTakesStayOrderedAcrossSelectionSkipAndDeletion(){
        SharedPreferences db=RuntimeEnvironment.getApplication().getSharedPreferences("test",0);
        Uri a=Uri.parse("content://media/1"),b=Uri.parse("content://media/2"),c=Uri.parse("content://media/3");
        db.edit().putString("take.1",a.toString()).putString("id.take.1","demo")
            .putString("label.take.1","S2   /   Take 1     My video").putInt("count.demo.1",1)
            .putInt("total.demo",1).apply();
        Takes.save(db,"demo",0,b);
        Takes.save(db,"demo",1,c);
        Takes.save(db,"another",0,c);
        Takes t=new Takes(db,"demo",3);
        assertEquals(Arrays.asList(b,c),t.cut());assertEquals(1,t.missing());
        t.select(t.all(1).get(1));t.skip(2,true);
        t=new Takes(db,"demo",3);
        assertEquals(Arrays.asList(b,a),t.cut());assertEquals(0,t.missing());
        t.skip(0,true);assertEquals(Collections.singletonList(a),t.cut());
        t.forget(t.pick(1));assertEquals(Collections.singletonList(c),t.cut());
        t.forget(t.pick(1));assertTrue(t.cut().isEmpty());
        assertEquals(3,Takes.next(db,"demo",1));
        assertEquals(1,new Takes(db,"another",1).cut().size());
    }
}
