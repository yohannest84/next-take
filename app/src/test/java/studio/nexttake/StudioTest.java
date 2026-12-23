package studio.nexttake;

import android.view.*;
import android.widget.*;
import android.graphics.*;
import android.app.Dialog;
import java.io.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.robolectric.shadows.ShadowDialog;
import org.robolectric.util.ReflectionHelpers;
import android.net.Uri;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=34, qualifiers="w412dp-h892dp-420dpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class StudioTest {
    View find(View node,String label){
        if(node instanceof TextView t && label.contentEquals(t.getText()) || label.equals(node.getContentDescription()))return node;
        if(node instanceof ViewGroup g)for(int i=0;i<g.getChildCount();i++){
            View result=find(g.getChildAt(i),label);
            if(result!=null)return result;
        }
        return null;
    }
    View click(View root,String label){
        View target=find(root,label);assertNotNull(label,target);assertTrue(label,target.isEnabled());target.performClick();return target;
    }
    void render(View root,String file)throws Exception{
        int w=1080,h=2250;
        for(int i=0;i<3;i++){
            root.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));
            root.layout(0,0,w,h);
        }
        Bitmap out=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);
        root.draw(new Canvas(out));
        new File("build/previews").mkdirs();
        try(FileOutputStream stream=new FileOutputStream("build/previews/"+file+".png")){
            out.compress(Bitmap.CompressFormat.PNG,100,stream);
        }
    }
    @Test public void reviewActions() throws Exception {
        var prefs=RuntimeEnvironment.getApplication().getSharedPreferences("studio",0);
        Takes.save(prefs,"demo",0,Uri.parse("content://media/1"));
        Takes.save(prefs,"demo",0,Uri.parse("content://media/2"));
        Takes.save(prefs,"demo",1,Uri.parse("content://media/3"));
        try(var controller=Robolectric.buildActivity(Review.class).setup()){
            Review review=controller.get();
            View root=review.findViewById(android.R.id.content);
            render(root,"review");
            click(root,"2 takes");
            click(ShadowDialog.getLatestDialog().getWindow().getDecorView(),"Use take 1");
            assertEquals(1,review.takes.pick(0).number);
            click(root,"Skip");
            assertEquals(1,review.takes.cut().size());
            click(root,"Export full video");
            assertNotNull(find(ShadowDialog.getLatestDialog().getWindow().getDecorView(),"Export   1080p   ·   Full HD"));
            ShadowDialog.getLatestDialog().dismiss();
            click(root,"Delete");
            assertEquals(2,review.takes.all(0).size());
            ShadowDialog.getLatestDialog().dismiss();
            click(root,"Retake");
            assertEquals(0,Shadows.shadowOf(review).getResultIntent().getIntExtra("scene",-1));
        }
    }
    @Test public void takeWorkflow() throws Exception{
        Shadows.shadowOf(RuntimeEnvironment.getApplication()).grantPermissions(android.Manifest.permission.RECORD_AUDIO);
        try(var activity=Robolectric.buildActivity(Studio.class).setup()){
            Studio app=activity.get();
            View root=app.findViewById(android.R.id.content);
            Studio.Take take=new Studio.Take();
            ReflectionHelpers.setField(app,"pending",take);
            Camera.Events events=app.callbacks(ReflectionHelpers.getField(app,"generation"),take);
            java.util.List<String> names=new java.util.ArrayList<>();
            Camera source=new Camera(app,null,null,null,events){
                void start(String file,boolean audio){assertTrue(audio);names.add(file);events.started();}
                void stop(){events.finished(Uri.parse("content://media/external/video/media/"+names.size()),null);}
                void pause(boolean pause){events.paused(pause);}
                void close(){}
            };
            ReflectionHelpers.setField(app,"camera",source);
            events.ready();
            click(root,"Record");click(root,"Stop");
            assertNotNull(find(root,"Hook"));
            click(root,"Record");click(root,"Stop");
            assertTrue(names.get(0).contains("_S01_T01_"));
            assertTrue(names.get(1).contains("_S01_T02_"));
            click(root,"Next  ›");click(root,"Record");click(root,"Pause");
            click(root,"Next  ›");click(root,"Resume");click(root,"Stop");
            assertTrue(names.get(2).contains("_S02_T01_"));
            assertNotNull(find(root,"Retake"));
            click(root,"Review");
            assertEquals(Review.class.getName(),Shadows.shadowOf(app).getNextStartedActivityForResult().intent.getComponent().getClassName());
            ReflectionHelpers.setField(app,"delay",3);
            click(root,"Record");click(root,"Cancel countdown");
            assertEquals(3,names.size());
        }
    }
    @Test public void scriptWorkflow() throws Exception{
        try(var activity=Robolectric.buildActivity(Studio.class).setup()){
            Studio app=activity.get();
            View root=app.findViewById(android.R.id.content);
            assertNotNull(find(root,"Hook"));
            assertFalse(find(root,"Record").isEnabled());
            render(root,"initial");
            click(root,"Next  ›");
            assertNotNull(find(root,"The trick"));
            click(root,"‹  Prev");
            click(root,"Aa");
            Dialog d=ShadowDialog.getLatestDialog();
            click(d.getWindow().getDecorView(),"Hide prompt");
            click(root,"Cue");
            click(root,"Scripts");
            click(ShadowDialog.getLatestDialog().getWindow().getDecorView(),"New script or paste");
            View editor=ShadowDialog.getLatestDialog().getWindow().getDecorView();
            ((EditText)find(editor,"")).setText("# Today\n## Morning\nCoffee\n## Afternoon\nTea");
            click(editor,"Save script");
            assertNotNull(find(root,"Today"));
            app.onKeyDown(KeyEvent.KEYCODE_VOLUME_DOWN,new KeyEvent(KeyEvent.ACTION_DOWN,KeyEvent.KEYCODE_VOLUME_DOWN));
            assertNotNull(find(root,"Tea"));
            ((View)find(root,"02 / 02").getParent()).performClick();
            assertNotNull(find(ShadowDialog.getLatestDialog().getWindow().getDecorView(),"Open scripts"));
            ShadowDialog.getLatestDialog().dismiss();
            click(root,"Camera settings");
            assertTrue(ShadowDialog.getLatestDialog().isShowing());
            ShadowDialog.getLatestDialog().dismiss();
            activity.recreate();
            assertNotNull(find(activity.get().findViewById(android.R.id.content),"Tea"));
        }
    }
}
