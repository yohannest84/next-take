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
    private Bitmap portrait()throws Exception{
        try(InputStream input=getClass().getResourceAsStream("/presenter.png")){
            return BitmapFactory.decodeStream(input);
        }
    }
    private void sample(FrameLayout target)throws Exception{
        ImageView image=new ImageView(target.getContext());
        image.setImageBitmap(portrait());image.setScaleType(ImageView.ScaleType.FIT_CENTER);
        target.addView(image,new FrameLayout.LayoutParams(-1,-1));
    }
    void render(View root,String file)throws Exception{render(root,file,null);}
    void render(View root,String file,Dialog sheet)throws Exception{
        int w=1080,h=2250;
        for(int i=0;i<3;i++){
            root.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));
            root.layout(0,0,w,h);
        }
        Bitmap out=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);
        root.getViewTreeObserver().dispatchOnPreDraw();
        Canvas canvas=new Canvas(out);
        root.draw(canvas);
        if(sheet!=null){
            View content=sheet.findViewById(android.R.id.content);
            for(int pass=0;pass<3;pass++){
                content.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.AT_MOST));
                content.layout(0,0,w,content.getMeasuredHeight());
                content.getViewTreeObserver().dispatchOnPreDraw();
            }
            canvas.drawColor(0x59000000);canvas.translate(0,h-content.getHeight());content.draw(canvas);
        }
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
            android.util.LruCache<String,Bitmap> images=ReflectionHelpers.getField(review,"images");
            for(int n=0;n<2;n++)images.put(review.takes.pick(n).key,portrait());
            render(root,"review");
            click(root,"Edit");
            var scene=Shadows.shadowOf(review).getNextStartedActivity();
            assertEquals(Editor.class.getName(),scene.getComponent().getClassName());
            assertEquals(review.takes.pick(0).uri,scene.getData());
            click(root,"Edit full video");
            var movie=Shadows.shadowOf(review).getNextStartedActivity();
            assertEquals(Editor.class.getName(),movie.getComponent().getClassName());
            assertNull(movie.getData());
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
    @Test public void timelineWorkflow() throws Exception{
        var context=RuntimeEnvironment.getApplication();
        var prefs=context.getSharedPreferences("studio",0);
        Uri uri=Uri.parse("content://media/test-edit");
        Takes.save(prefs,"demo",0,uri);
        var data=org.robolectric.shadows.util.DataSource.toDataSource(context,uri);
        org.robolectric.shadows.ShadowMediaMetadataRetriever.addMetadata(data,android.media.MediaMetadataRetriever.METADATA_KEY_DURATION,"6000");
        org.robolectric.shadows.ShadowMediaMetadataRetriever.addMetadata(data,android.media.MediaMetadataRetriever.METADATA_KEY_HAS_VIDEO,"yes");
        var intent=new android.content.Intent(context,Editor.class).setData(uri).putExtra("label","Scene 2  ·  Take 4");
        try(var activity=Robolectric.buildActivity(Editor.class,intent).create()){
            Editor editor=activity.get();
            // Exercise the visible UI without starting a hardware preview in Robolectric.
            ReflectionHelpers.setField(editor,"rendering",true);
            activity.start().resume().visible();
            var files=(java.util.concurrent.ExecutorService)ReflectionHelpers.getField(editor,"files");
            files.submit(()->{}).get(5,java.util.concurrent.TimeUnit.SECONDS);
            Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
            Timeline timeline=ReflectionHelpers.getField(editor,"timeline");
            assertNotNull(timeline.cut);
            View root=editor.findViewById(android.R.id.content);
            byte[] wave=new byte[300];
            java.util.Random random=new java.util.Random(11);
            for(int i=0;i<wave.length;i++)wave[i]=(byte)(random.nextInt(240)*Math.pow(Math.sin(i*.075),2));
            timeline.peaks.put(uri,wave);timeline.frames.put(uri,new Bitmap[]{portrait()});
            sample(ReflectionHelpers.getField(editor,"screen"));
            ReflectionHelpers.callInstanceMethod(editor,"seek",ReflectionHelpers.ClassParameter.from(long.class,1200L));
            click(root,"Mark start");
            ReflectionHelpers.callInstanceMethod(editor,"seek",ReflectionHelpers.ClassParameter.from(long.class,2300L));
            click(root,"Cut range");
            assertEquals(4900,timeline.cut.duration());
            assertEquals(2,timeline.cut.parts.size());
            render(root,"editor");
            click(root,"Expand preview");assertEquals(View.GONE,timeline.getVisibility());
            click(root,"Show timeline");assertEquals(View.VISIBLE,timeline.getVisibility());
            float d=editor.getResources().getDisplayMetrics().density;
            float start=timeline.getWidth()/2f+4*d;
            for(int event:new int[]{MotionEvent.ACTION_DOWN,MotionEvent.ACTION_MOVE,MotionEvent.ACTION_UP}){
                MotionEvent motion=MotionEvent.obtain(0,100,event,start+(event==MotionEvent.ACTION_DOWN?0:45*d),55*d,0);
                timeline.onTouchEvent(motion);motion.recycle();
            }
            assertEquals(4400,timeline.cut.duration());
            click(root,"Undo");assertEquals(4900,timeline.cut.duration());
            click(root,"Undo");assertEquals(6000,timeline.cut.duration());
            assertFalse(prefs.contains(Cut.takeKey(uri)));
            click(root,"Redo");assertEquals(4900,timeline.cut.duration());
            click(root,"Delete");assertEquals(1200,timeline.cut.duration());
            assertEquals(1200,Cut.parse(prefs.getString(Cut.takeKey(uri),"")).duration());
            click(root,"Text");
            View sheet=ShadowDialog.getLatestDialog().getWindow().getDecorView();
            click(sheet,"Use scene 1 script");
            click(sheet,"Apply text");
            assertEquals(new Script(Script.SAMPLE).scenes.get(0).words,timeline.cut.parts.get(0).caption);
            click(root,"Export");
            assertNotNull(find(ShadowDialog.getLatestDialog().getWindow().getDecorView(),"Export   1080p   ·   Full HD"));
            ShadowDialog.getLatestDialog().dismiss();
        }
    }
    private void touch(View v,int action,float x,float y){
        MotionEvent e=MotionEvent.obtain(100,200,action,x,y,0);
        v.dispatchTouchEvent(e);e.recycle();
    }
    @Test public void dragWhiteBalanceOnFrontAndRearPresetCameras()throws Exception{
        try(var activity=Robolectric.buildActivity(Studio.class).setup()){
            Studio studio=activity.get();
            var manager=studio.getSystemService(android.hardware.camera2.CameraManager.class);
            View root=studio.findViewById(android.R.id.content);
            View wb=find(root,"WB, swipe up or down to adjust, hold to reset");
            Lens.Settings config=ReflectionHelpers.getField(studio,"config");
            for(int facing:new int[]{0,1}){
                var info=org.robolectric.shadows.ShadowCameraCharacteristics.newCameraCharacteristics();
                var data=Shadows.shadowOf(info);
                data.set(android.hardware.camera2.CameraCharacteristics.LENS_FACING,facing);
                data.set(android.hardware.camera2.CameraCharacteristics.SENSOR_ORIENTATION,90);
                data.set(android.hardware.camera2.CameraCharacteristics.CONTROL_AWB_AVAILABLE_MODES,new int[]{0,1,2,3,4,5,6,7,8});
                data.set(android.hardware.camera2.CameraCharacteristics.CONTROL_AWB_LOCK_AVAILABLE,true);
                String id="test"+facing;
                Shadows.shadowOf(manager).addCamera(id,info);
                ReflectionHelpers.setField(studio,"lens",new Lens(manager,id,id));
                ReflectionHelpers.setField(studio,"ready",true);
                touch(wb,0,0,0);touch(wb,2,0,-130);touch(wb,1,0,-130);
                assertTrue(config.temp>5500);
                assertEquals(0,config.temp%10);
                assertNotNull(find(root,config.temp+"K"));
                touch(wb,0,0,0);touch(wb,2,0,230);touch(wb,1,0,230);
                assertTrue(config.temp<5500);
                int kelvin=config.temp;
                touch(wb,0,0,0);touch(wb,2,140,0);touch(wb,1,140,0);
                assertTrue(config.tint>0);
                assertEquals(kelvin,config.temp);
                touch(wb,0,0,0);
                Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(700));
                touch(wb,1,0,0);
                assertEquals(1,config.wb);
                assertEquals(0,config.tint);
            }
        }
    }
    @Test public void colorLibrary()throws Exception{
        Shadows.shadowOf(RuntimeEnvironment.getApplication()).grantPermissions(android.Manifest.permission.RECORD_AUDIO);
        var db=RuntimeEnvironment.getApplication().getSharedPreferences("studio",0);
        Takes.save(db,"demo",0,Uri.parse("content://media/8"));
        Takes.save(db,"demo",0,Uri.parse("content://media/9"));
        try(var activity=Robolectric.buildActivity(Studio.class).setup()){
            Studio studio=activity.get();
            View root=studio.findViewById(android.R.id.content);
            FrameLayout frame=ReflectionHelpers.getField(studio,"frame");
            sample(frame);
            ReflectionHelpers.setField(studio,"size",new android.util.Size(3840,2160));
            ReflectionHelpers.setField(studio,"ready",true);
            ((View)ReflectionHelpers.getField(studio,"notice")).setVisibility(View.GONE);
            ReflectionHelpers.callInstanceMethod(studio,"refresh");
            render(root,"camera");
            WhiteBalance wb=WhiteBalance.rendered(new int[]{1,5});
            Scrub.Scale scale=studio.balanceDial(wb,false);
            scale.update.accept(scale.value+13);
            assertNotNull(find(root,"5630K"));
            studio.balanceDial(wb,true).update.accept(4);
            Widgets.Sheet balance=studio.new Sheet("White balance");
            studio.balanceSheet(balance,wb,true);
            balance.show();
            assertNotNull(find(balance.box,"Temperature    5630 K"));
            assertNotNull(find(balance.box,"Tint    +4"));
            assertNull(find(balance.box,"Daylight"));
            render(root,"wb",balance.dialog);
            click(balance.box,"Auto white balance");
            Lens.Settings config=ReflectionHelpers.getField(studio,"config");
            assertEquals(android.hardware.camera2.CameraMetadata.CONTROL_AWB_MODE_AUTO,config.wb);
            assertEquals(0,config.tint);
            String dial="LUT, swipe up or down to adjust, hold to reset";
            click(root,dial);
            Dialog sheet=ShadowDialog.getLatestDialog();
            View menu=sheet.getWindow().getDecorView();
            for(String category:GradeBook.GROUPS){
                click(menu,category);
                for(int i=0;i<Look.NAMES.length;i++)if(GradeBook.GROUPS[GradeBook.group(i)].equals(category))
                    assertNotNull(Look.NAMES[i],find(menu,Look.NAMES[i]));
            }
            click(menu,"Portrait");
            assertTrue(find(menu,"Soft Key").performLongClick());
            render(root,"looks",sheet);
            click(menu,"Favorites");
            click(menu,"Soft Key");
            assertEquals("Soft Key",((Look)ReflectionHelpers.getField(studio,"grade")).name);
            click(root,dial);
            menu=ShadowDialog.getLatestDialog().getWindow().getDecorView();
            click(menu,"Mono");click(menu,"Fog");
            assertEquals("Fog",((Look)ReflectionHelpers.getField(studio,"grade")).name);
            activity.recreate();
            root=activity.get().findViewById(android.R.id.content);
            click(root,dial);menu=ShadowDialog.getLatestDialog().getWindow().getDecorView();
            click(menu,"Favorites");assertTrue(find(menu,"Soft Key").performLongClick());
            assertNull(find(menu,"Soft Key"));ShadowDialog.getLatestDialog().dismiss();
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
            assertNotNull(find(root,"2 takes"));
            assertNotNull(find(root,"Scene 1, 2 takes"));
            click(root,"Scene 2, 0 takes");
            assertNotNull(find(root,"The trick"));
            click(root,"Scene 1, 2 takes");
            click(root,"Next");click(root,"Record");click(root,"Pause");
            click(root,"Next");click(root,"Resume");click(root,"Stop");
            assertTrue(names.get(2).contains("_S02_T01_"));
            assertNotNull(find(root,"Retake"));
            click(root,"Review");
            assertEquals(Review.class.getName(),Shadows.shadowOf(app).getNextStartedActivityForResult().intent.getComponent().getClassName());
            ReflectionHelpers.setField(app,"delay",3);
            click(root,"Record");click(root,"Cancel countdown");
            assertEquals(3,names.size());
        }
    }
    private View sheet(){return ShadowDialog.getLatestDialog().getWindow().getDecorView();}
    @Test public void projectLibraryAndReset()throws Exception{
        var db=RuntimeEnvironment.getApplication().getSharedPreferences("studio",0);
        db.edit().putString("script.1763134800000","# The first customer\n\nOne tip\n\nSecond tip\n\nThird tip")
            .putInt("at.1763134800000",1).putString("active","1763134800000").apply();
        Uri clip=Uri.parse("content://media/42");
        Takes.save(db,"1763134800000",0,clip);
        db.edit().putString("edit.full.1763134800000.demo","draft").apply();
        try(var controller=Robolectric.buildActivity(Studio.class).setup()){
            Studio app=controller.get();
            View root=app.findViewById(android.R.id.content);
            sample(ReflectionHelpers.getField(app,"frame"));
            ((View)ReflectionHelpers.getField(app,"notice")).setVisibility(View.GONE);
            click(root,"Aa");click(sheet(),"Hide prompt");
            click(root,"Scripts");click(sheet(),"New script or paste");
            ((EditText)find(sheet(),"")).setText("# A better setup\n## Lighting\nThis small change made a big difference to my videos.\n## Sound\nCheck the sound.");
            click(sheet(),"Save script");
            String id=Projects.active(db);
            assertNotNull(find(root,"01 / 02"));
            assertNotNull(find(root,"Scene 1, 0 takes"));
            assertEquals(View.VISIBLE,((View)ReflectionHelpers.getField(app,"card")).getVisibility());
            Takes.save(db,id,0,Uri.parse("content://media/43"));
            Takes.save(db,id,0,Uri.parse("content://media/44"));
            db.edit().putLong("created."+id,1763232600000L).apply();
            click(root,"Next");
            click(root,"Scripts");
            render(root,"projects",ShadowDialog.getLatestDialog());
            ((View)find(sheet(),"The first customer").getParent()).performClick();
            assertNotNull(find(root,"Second tip"));
            assertNotNull(find(root,"Scene 1, 1 take"));
            assertEquals("draft",db.getString("edit.full.1763134800000.demo",null));
            click(root,"Scripts");
            ((View)find(sheet(),"A better setup").getParent()).performClick();
            assertNotNull(find(root,"Check the sound."));
            click(root,"Scripts");View library=sheet();click(library,"Clear all takes");
            assertFalse(((CheckBox)find(sheet(),"Also delete original videos from phone")).isChecked());
            render(root,"reset",ShadowDialog.getLatestDialog());
            click(sheet(),"Cancel");assertEquals(2,db.getInt("total."+id,0));
            click(library,"Clear all takes");click(sheet(),"Clear all takes");
            assertNotNull(find(root,"01 / 02"));
            assertNotNull(find(root,"Scene 1, 0 takes"));
            assertEquals(1,Takes.next(db,id,0));
            click(root,"Scripts");click(sheet(),"Delete project A better setup");click(sheet(),"Delete project");
            assertFalse(db.contains("script."+id));
            assertEquals("",Projects.active(db));
            assertFalse(find(root,"Record").isEnabled());
            assertNotNull(find(root,"Start a new project"));
            controller.recreate();
            root=controller.get().findViewById(android.R.id.content);
            assertEquals(View.VISIBLE,((View)ReflectionHelpers.getField(controller.get(),"empty")).getVisibility());
            click(root,"Scripts");((View)find(sheet(),"The first customer").getParent()).performClick();
            assertNotNull(find(root,"Second tip"));
            assertEquals(clip,new Takes(db,Projects.active(db),3).pick(0).uri);
        }
    }
    @Test public void fileImportActivatesImmediatelyAndProtectsOlderEdits()throws Exception{
        var db=RuntimeEnvironment.getApplication().getSharedPreferences("studio",0);
        Takes.save(db,"demo",0,Uri.parse("content://media/11"));
        try(var controller=Robolectric.buildActivity(Studio.class).setup()){
            Studio app=controller.get();
            View root=app.findViewById(android.R.id.content);
            click(root,"Next");click(root,"Scripts");click(sheet(),"Import from files");
            int request=Shadows.shadowOf(app).getNextStartedActivityForResult().requestCode;
            Uri uri=Uri.parse("content://fixtures/script");
            var resolver=Shadows.shadowOf(app.getContentResolver());
            java.util.concurrent.ExecutorService files=ReflectionHelpers.getField(app,"files");
            for(int attempt=0;attempt<2;attempt++){
                String before=Projects.active(db);
                resolver.registerInputStream(uri,new ByteArrayInputStream(Script.SAMPLE.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
                app.onActivityResult(request,android.app.Activity.RESULT_OK,new android.content.Intent().setData(uri));
                files.submit(()->{}).get(5,java.util.concurrent.TimeUnit.SECONDS);
                Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
                assertNotEquals(before,Projects.active(db));
                assertNotNull(find(root,"Scene 1, 0 takes"));
                assertNotNull(find(root,"01 / 04"));
                assertFalse(ShadowDialog.getLatestDialog().isShowing());
                click(root,"Next");
            }
            assertEquals(3,Projects.list(db).size());
            assertEquals(1,db.getInt("at.demo",0));
            assertEquals(1,new Takes(db,"demo",4).cut().size());
        }
    }
    @Test public void scriptWorkflow() throws Exception{
        try(var activity=Robolectric.buildActivity(Studio.class).setup()){
            Studio app=activity.get();
            View root=app.findViewById(android.R.id.content);
            assertNotNull(find(root,"Hook"));
            assertFalse(find(root,"Record").isEnabled());
            render(root,"initial");
            click(root,"Next");
            assertNotNull(find(root,"The trick"));
            click(root,"Previous");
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
