package studio.nexttake;

import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class GradeBookTest {
    @Test public void uniqueNamesAndDistinctTransforms(){
        assertEquals(105,Look.NAMES.length);
        assertEquals(105,new HashSet<>(Arrays.asList(Look.NAMES)).size());
        int[] counts=new int[GradeBook.GROUPS.length];
        for(int i=0;i<Look.NAMES.length;i++){
            counts[GradeBook.group(i)]++;
            byte[] a=Look.preset(i).data;
            for(int j=0;j<i;j++){
                byte[] b=Look.preset(j).data;
                long diff=0;
                for(int k=0;k<a.length;k++)diff+=Math.abs((a[k]&255)-(b[k]&255));
                assertTrue(Look.NAMES[i]+" vs "+Look.NAMES[j],diff>a.length);
            }
        }
        assertEquals(5,counts[0]);
        for(int i=1;i<counts.length;i++)assertEquals(10,counts[i]);
    }
}
