package studio.nexttake;

import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.*;
import java.io.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=34)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class LauncherTest {
    @Test public void standardAndThemedArtworkFitLauncherMasks() throws Exception {
        Context app=RuntimeEnvironment.getApplication();
        AdaptiveIconDrawable icon=(AdaptiveIconDrawable) app.getDrawable(app.getApplicationInfo().icon);
        assertNotNull(icon);
        assertNotNull(icon.getMonochrome());
        Bitmap foreground=Bitmap.createBitmap(324,324,Bitmap.Config.ARGB_8888);
        Drawable art=icon.getForeground();
        art.setBounds(0,0,324,324);
        art.draw(new Canvas(foreground));
        int solid=0;
        for(int y=0;y<324;y++)for(int x=0;x<324;x++){
            if(Color.alpha(foreground.getPixel(x,y))<128)continue;
            solid++;
            assertTrue("Clipped art at "+x+","+y,Math.hypot(x-161.5,y-161.5)<108);
        }
        assertTrue("Glyph too small: "+solid,solid>9000);
        Bitmap sheet=Bitmap.createBitmap(768,256,Bitmap.Config.ARGB_8888);
        Canvas c=new Canvas(sheet);
        for(int i=0;i<3;i++){
            c.save();
            c.translate(20+256*i,20);
            Path mask=new Path();
            float radius=i==1?48:108;
            mask.addRoundRect(0,0,216,216,radius,radius,Path.Direction.CW);
            c.clipPath(mask);
            Drawable mark=i==2?icon.getMonochrome().mutate():art;
            if(i==2){
                c.drawColor(0xffc0efdf);
                mark.setTint(0xff133832);
            }else{
                icon.getBackground().setBounds(-54,-54,270,270);
                icon.getBackground().draw(c);
            }
            mark.setBounds(-54,-54,270,270);
            mark.draw(c);
            c.restore();
        }
        new File("build/previews").mkdirs();
        try(FileOutputStream out=new FileOutputStream("build/previews/launcher.png")){
            sheet.compress(Bitmap.CompressFormat.PNG,100,out);
        }
    }
}
