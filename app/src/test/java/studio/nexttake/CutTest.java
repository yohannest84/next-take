package studio.nexttake;

import android.net.Uri;
import android.content.SharedPreferences;
import java.nio.*;
import java.util.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=34)
@androidx.annotation.OptIn(markerClass = androidx.media3.common.util.UnstableApi.class)
public class CutTest {
    final Uri a=Uri.parse("content://video/first"),b=Uri.parse("content://video/last");
    Cut sample(Uri... uris){
        Cut c=Cut.original(Arrays.asList(uris));
        for(Cut.Part p:c.parts)p.out=p.duration=3000;
        return c;
    }
    @Test public void crossClipRangeWorksBackwardsAtDifferentSpeeds(){
        Cut c=sample(a,b);
        c.parts.get(0).speed=200;c.parts.get(1).speed=50;
        assertEquals(7500,c.duration());
        assertTrue(c.remove(2500,1000));
        assertEquals(2000,c.parts.get(0).out);
        assertEquals(500,c.parts.get(1).in);
        assertEquals(6000,c.duration());
        assertFalse(c.remove(0,c.duration()));
        assertFalse(c.split(999));
        assertTrue(c.split(2000));
        assertEquals(1000,c.parts.get(2).in);
        assertEquals(2,c.at(2000));
        assertEquals(6000,c.duration());
    }
    @Test public void quietRemovalPreservesBreathAndLeavesUnknownAudioAlone(){
        Cut c=sample(a,b);
        byte[] bins=new byte[150];Arrays.fill(bins,(byte)201);
        Arrays.fill(bins,30,80,(byte)1);
        Arrays.fill(bins,100,110,(byte)0);
        assertEquals(1,c.silence(Collections.singletonMap(a,bins),3,400));
        assertEquals(680,c.parts.get(0).out);
        assertEquals(1520,c.parts.get(1).in);
        assertEquals(5160,c.duration());
        assertEquals(b,c.parts.get(2).uri);
        assertEquals(0,sample(a).silence(Collections.singletonMap(a,new byte[150]),3,400));
    }
    @Test public void pcmPeaksUseTimeAndBothChannels(){
        byte[] bins=new byte[10];
        ByteBuffer pcm=ByteBuffer.allocate(8).putShort((short)0).putShort(Short.MIN_VALUE)
            .putShort((short)16384).putShort((short)0);
        pcm.flip();
        assertEquals(4,AudioPeaks.accumulate(pcm,59999,48000,2,false,bins));
        assertEquals(255,bins[2]&255);assertEquals(128,bins[3]&255);
    }
    @Test public void movieAndSceneSelectionsAreIndependent()throws Exception{
        SharedPreferences db=RuntimeEnvironment.getApplication().getSharedPreferences("cut",0);
        List<Uri> selection=Arrays.asList(a,b);
        Cut scene=sample(a);scene.remove(500,1500);
        db.edit().putString(Cut.takeKey(a),scene.encode()).apply();
        Cut base=Cut.scenes(db,selection);
        assertEquals(3,base.parts.size());
        String key=Cut.movieKey("script",base);
        Cut full=base.copy();full.parts.remove(0);
        full.parts.get(0).caption="Hold this frame";full.music=b;full.musicDuration=1000;
        db.edit().putString(key,full.encode()).apply();
        assertEquals(full.encode(),Cut.movie(db,"script",selection).encode());
        assertNull(Cut.movie(db,"script",Arrays.asList(b,a)).music);
        assertEquals(base.encode(),Cut.scenes(db,selection).encode());
        assertEquals(3,Cut.movie(db,"other",selection).parts.size());
        assertEquals(scene.encode(),Cut.parse(scene.encode()).encode());
    }
    @Test public void mediaGraphClipsInSourceTime() {
        Cut c=sample(a,b);
        c.music=a;c.musicDuration=3000;
        Cut.Part p=c.parts.get(0);p.speed=200;p.volume=45;p.fadeIn=100;p.fadeOut=100;p.yellow=true;p.caption="Testing overlays";
        p.mirror=true;p.zoom=130;p.rotation=90;p.contrast=30;p.saturation=-50;
        p.in=500;p.out=2500;
        var result=CutMedia.compose(c,720);
        assertEquals(2,result.sequences.size());
        var item=result.sequences.get(0).editedMediaItems.get(0);
        assertEquals(500,item.mediaItem.clippingConfiguration.startPositionMs);
        assertEquals(2500,item.mediaItem.clippingConfiguration.endPositionMs);
        assertEquals(3000000,item.durationUs);
        assertTrue(result.sequences.get(1).isLooping);
    }
}
