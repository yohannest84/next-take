package studio.nexttake;

import android.content.SharedPreferences;
import android.net.Uri;
import java.util.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=34)
public class ProjectsTest {
    private SharedPreferences db;
    private final Uri video=Uri.parse("content://media/external/video/media/71");
    @Before public void setup(){db=RuntimeEnvironment.getApplication().getSharedPreferences("studio",0);}

    @Test public void repeatImportsAlwaysStartAtOneEvenWithSameTitle(){
        String id=Projects.create(db,Script.SAMPLE);
        Takes.save(db,id,1,video);
        db.edit().putInt("at."+id,1).putString("source."+id,"linked").apply();
        String next=Projects.create(db,Script.SAMPLE);
        assertNotEquals(id,next);
        assertEquals(next,Projects.active(db));
        assertEquals(0,Projects.position(db,next,new Script(Script.SAMPLE)));
        assertNull(db.getString("source."+next,null));
        assertEquals(1,new Takes(db,id,4).cut().size());
        assertEquals(0,new Takes(db,next,4).cut().size());
        assertThrows(IllegalArgumentException.class,()->Projects.create(db,"# Empty"));
        assertEquals(next,Projects.active(db));
    }
    @Test public void clearingIsScopedAndRestartsNumbering(){
        String id="123",other="1234";
        db.edit().putString("active",id).putString("script."+id,Script.SAMPLE).putString("source."+id,"linked")
            .putInt("at."+id,2).putString("movie.123.done","export").putString("edit.full.123.abc","timeline")
            .putLong("modified.edit.full.123.abc",1).putString(Cut.takeKey(video),"edit")
            .putString("script."+other,Script.SAMPLE).putString("edit.full.1234.abc","safe")
            .putBoolean("skip.123.3",true).putBoolean("grid",true)
            .putString("take.old","content://media/12").putString("id.take.old",id).putString("label.take.old","S02 / Take 1").apply();
        Takes.save(db,id,0,video);Takes.save(db,other,0,Uri.parse("content://media/9"));
        assertTrue(new Projects.Reset(db,id,false).finish(db,Collections.emptySet()));
        assertEquals(id,Projects.active(db));
        assertEquals("linked",db.getString("source.123",null));
        assertEquals("export",db.getString("movie.123.done",null));
        assertEquals("safe",db.getString("edit.full.1234.abc",null));
        assertTrue(db.getBoolean("grid",false));
        assertEquals(2,Takes.next(db,other,0));
        for(String key:new String[]{"take.old","id.take.old","label.take.old","at.123","total.123","pick.123.0","count.123.0",
                "skip.123.3","serial.123.0","edit.full.123.abc","modified.edit.full.123.abc",Cut.takeKey(video)})
            assertFalse(key,db.contains(key));
        assertTrue(new Takes(db,id,4).cut().isEmpty());
        Takes.save(db,id,0,video);
        assertEquals(1,new Takes(db,id,4).pick(0).number);
    }
    @Test public void deletionRespectsSharedFilesAndInactiveProjects(){
        String id=Projects.create(db,Script.SAMPLE);
        Takes.save(db,"demo",0,video);
        Takes.save(db,id,0,video);
        db.edit().putString(Cut.takeKey(video),"keep").putString("source."+id,"link").apply();
        Projects.Reset reset=new Projects.Reset(db,"demo",true);
        assertTrue(reset.protectedUris.contains(video.toString()));
        assertTrue(reset.finish(db,Collections.emptySet()));
        assertEquals(Collections.singletonList(id),Projects.list(db));
        assertEquals("keep",db.getString(Cut.takeKey(video),null));
        assertEquals(id,Projects.active(db));
        assertTrue(new Projects.Reset(db,id,true).finish(db,Collections.emptySet()));
        assertTrue(Projects.list(db).isEmpty());
        assertFalse(db.contains("source."+id));
        assertEquals("",Projects.active(db));
    }
    @Test public void failedFilesStayAttachedAndNewTakesSurvive(){
        String id=Projects.create(db,Script.SAMPLE);
        Uri failed=Uri.parse("content://media/external/video/media/72");
        Takes.save(db,id,0,video);Takes.save(db,id,0,failed);
        Projects.Reset reset=new Projects.Reset(db,id,true);
        Takes.save(db,id,1,Uri.parse("content://media/73"));
        assertFalse(reset.finish(db,Collections.singleton(failed.toString())));
        Takes left=new Takes(db,id,4);
        assertEquals(2,db.getInt("total."+id,0));
        assertEquals(failed,left.pick(0).uri);
        assertEquals(1,left.all(1).size());
        assertNotNull(Projects.text(db,id));
    }
}
