package studio.nexttake;
import org.junit.Test;
import static org.junit.Assert.*;
import java.io.*;
public class ScriptTest {
    @Test public void paragraphsAndHeadings() {
        Script s=new Script("\uFEFF# On set\r\n\r\n## Intro\r\nHello!\r\n\r\nStill here.\r\n## End\r\nGoodbye.");
        assertEquals("On set",s.title);
        assertEquals("Hello!\n\nStill here.",s.scenes.get(0).words);
        assertEquals("End",s.scenes.get(1).label);
        assertEquals(2,new Script("Line 1\nLine 2\n \nNext").scenes.size());
        assertEquals(2,new Script("one\n\ntwo\n---\nthree").scenes.size());
        assertEquals(4,new Script(Script.SAMPLE).scenes.size());
        assertThrows(IllegalArgumentException.class,()->new Script("# Title\n## Empty"));
        assertThrows(IllegalArgumentException.class,()->new Script(" \r\n"));
    }
    @Test public void cube() throws Exception {
        String sample="TITLE \"Default\"\nLUT_3D_SIZE 2\nDOMAIN_MIN -1 -1 -1\n"+"0.5 0.25 1 # note\n".repeat(8);
        Look l=Look.parse(new StringReader(sample),"Sample");
        assertEquals(128,l.data[0]&255);
        assertEquals(64,l.data[1]&255);
        assertEquals(255,l.data[2]&255);
        assertEquals(-1,l.min[1],0);
        assertThrows(IOException.class,()->Look.parse(new StringReader("LUT_3D_SIZE 17\n"),"Short"));
        assertThrows(IllegalArgumentException.class,()->Look.parse(new StringReader("LUT_3D_SIZE 1000\n"),"Large"));
        assertThrows(IllegalArgumentException.class,()->Look.parse(new StringReader(sample.replace("0.5","NaN")),"Invalid"));
        assertEquals(255,Look.preset(0).data[48]&255);
        assertEquals(0,Look.preset(0).data[49]&255);
        for(int i=0;i<Look.NAMES.length;i++)assertEquals(17*17*17*3,Look.preset(i).data.length);
    }
}
