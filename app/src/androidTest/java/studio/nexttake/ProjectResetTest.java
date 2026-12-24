package studio.nexttake;

import android.content.*;
import android.net.Uri;
import android.provider.MediaStore;
import androidx.test.platform.app.InstrumentationRegistry;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

/** Isolated fixture database and temporary, unpublished media owned by the .dev build. */
public class ProjectResetTest {
    @Test public void physicalDeletionOnlyTouchesConfirmedItems()throws Exception{
        var device=InstrumentationRegistry.getInstrumentation();
        Context app=device.getTargetContext();
        assertTrue(app.getPackageName().endsWith(".dev"));
        ContentResolver resolver=app.getContentResolver();
        String fixture="reset-"+UUID.randomUUID();
        SharedPreferences db=app.getSharedPreferences(fixture,0);
        List<Uri> files=new ArrayList<>();
        try{
            for(int i=0;i<3;i++){
                ContentValues values=new ContentValues();
                values.put(MediaStore.Video.Media.DISPLAY_NAME,fixture+"-"+i+".mp4");
                values.put(MediaStore.Video.Media.MIME_TYPE,"video/mp4");
                values.put(MediaStore.Video.Media.IS_PENDING,1);
                Uri item=Objects.requireNonNull(resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI,values));
                files.add(item);
                try(var in=device.getContext().getAssets().open("first.mp4");var out=resolver.openOutputStream(item)){
                    byte[] buf=new byte[8192];int n;
                    while((n=in.read(buf))>0)out.write(buf,0,n);
                }
            }
            String id=Projects.create(db,"A test scene");
            Takes.save(db,id,0,files.get(0));
            Takes.save(db,"demo",0,files.get(1));
            db.edit().putString("movie."+id+".saved",files.get(2).toString()).apply();
            Projects.Reset clear=new Projects.Reset(db,id,false);
            assertTrue(clear.finish(db,Collections.emptySet()));
            try(var fd=resolver.openFileDescriptor(files.get(0),"r")){assertNotNull(fd);}
            Takes.save(db,id,0,files.get(0));
            Projects.Reset delete=new Projects.Reset(db,id,true);
            Set<String> failed=new HashSet<>();
            delete.eraseVideos(resolver,failed);
            assertTrue(failed.isEmpty());
            assertTrue(delete.finish(db,failed));
            try(var cursor=resolver.query(files.get(0),new String[]{"_id"},null,null,null)){
                assertTrue(cursor==null || cursor.getCount()==0);
            }
            for(int i=1;i<=2;i++)try(var fd=resolver.openFileDescriptor(files.get(i),"r")){assertNotNull(fd);}
        }finally{
            for(Uri item:files){
                try(var cursor=resolver.query(item,new String[]{"_id"},null,null,null)){
                    if(cursor!=null && cursor.moveToFirst())resolver.delete(item,null,null);
                }
            }
            app.deleteSharedPreferences(fixture);
        }
    }
}
