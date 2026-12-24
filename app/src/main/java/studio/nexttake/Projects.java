package studio.nexttake;

import android.content.*;
import android.net.Uri;
import android.provider.MediaStore;
import java.io.FileNotFoundException;
import java.util.*;

/** Project IDs, never script titles, own scene state. Older releases used numeric IDs and an implicit demo. */
final class Projects {
    private Projects(){}
    static String active(SharedPreferences db){
        return db.getString("active",db.getBoolean("demoHidden",false)?"":"demo");
    }
    static String text(SharedPreferences db,String id){
        String fallback=id.equals("demo") && !db.getBoolean("demoHidden",false)?Script.SAMPLE:null;
        return db.getString("script."+id,fallback);
    }
    static long created(SharedPreferences db,String id){
        try{return Long.parseLong(id);}
        catch(NumberFormatException ignored){return db.getLong("created."+id,0);}
    }
    static List<String> list(SharedPreferences db){
        List<String> ids=new ArrayList<>();
        for(String key:db.getAll().keySet())if(key.startsWith("script."))ids.add(key.substring(7));
        if(!ids.contains("demo") && text(db,"demo")!=null)ids.add("demo");
        ids.sort(Comparator.comparingLong((String id)->created(db,id)).reversed());
        String current=active(db);
        if(ids.remove(current))ids.add(0,current);
        return ids;
    }
    static int position(SharedPreferences db,String id,Script script){
        return Math.max(0,Math.min(script.scenes.size()-1,db.getInt("at."+id,0)));
    }
    static String create(SharedPreferences db,String raw){
        new Script(raw); // Validate before changing the active project.
        String id=UUID.randomUUID().toString();
        db.edit().putString("script."+id,raw).putLong("created."+id,System.currentTimeMillis())
            .putInt("at."+id,0).putString("active",id).apply();
        return id;
    }
    static boolean hasHistory(SharedPreferences db,String id){
        if(db.getInt("total."+id,0)>0)return true;
        for(String key:db.getAll().keySet()){
            if(key.startsWith("serial."+id+".") || key.startsWith("skip."+id+".") ||
                key.startsWith("movie."+id+".") || key.startsWith("edit.full."+id+"."))return true;
        }
        return false;
    }

    /** Snapshot exactly the takes shown in the confirmation, including old label-based records. */
    static final class Reset {
        final String id,raw;
        final boolean delete;
        final Map<String,String> clips=new HashMap<>();
        final Set<String> protectedUris=new HashSet<>();
        Reset(SharedPreferences db,String id,boolean delete){
            this.id=id;this.delete=delete;raw=Objects.requireNonNull(text(db,id));
            Map<String,?> all=db.getAll();
            for(String key:all.keySet()){
                if(key.startsWith("take.")){
                    String uri=(String)all.get(key);
                    if(id.equals(all.get("id."+key)))clips.put(key,uri);
                    else protectedUris.add(uri);
                }else if(key.startsWith("movie."))protectedUris.add((String)all.get(key));
            }
        }
        // Only exact MediaStore video items created by the recorder. Never delete a collection or a linked script.
        void eraseVideos(ContentResolver resolver,Set<String> failed){
            for(String uri:new HashSet<>(clips.values())){
                if(protectedUris.contains(uri))continue;
                try{
                    Uri item=Uri.parse(uri);
                    long number=ContentUris.parseId(item);
                    if(number<0 || !item.equals(ContentUris.withAppendedId(MediaStore.Video.Media.EXTERNAL_CONTENT_URI,number))){
                        failed.add(uri);continue;
                    }
                    if(resolver.delete(item,null,null)==0){
                        try(var file=resolver.openFileDescriptor(item,"r")){
                            failed.add(uri);
                        }catch(FileNotFoundException gone){ /* Already removed from the gallery. */ }
                    }
                }catch(Exception unavailable){failed.add(uri);}
            }
        }
        // Only discard the project when all requested removals succeeded. Keep failed takes available to retry.
        boolean finish(SharedPreferences db,Set<String> failed){
            if(!raw.equals(text(db,id)))return false;
            Reset latest=new Reset(db,id,delete);
            SharedPreferences.Editor e=db.edit();
            boolean complete=failed.isEmpty() && clips.equals(latest.clips);
            Map<String,Takes.Clip> remaining=new HashMap<>();
            Takes takes=null;
            if(!complete){
                takes=new Takes(db,id,new Script(raw).scenes.size());
                for(int n=0;n<takes.size();n++)for(Takes.Clip clip:takes.all(n))remaining.put(clip.key,clip);
            }
            for(Map.Entry<String,String> clip:clips.entrySet()){
                String key=clip.getKey(),uri=clip.getValue();
                if(!uri.equals(latest.clips.get(key)) || failed.contains(uri))continue;
                if(complete){
                    e.remove(key).remove("id."+key).remove("scene."+key).remove("number."+key).remove("label."+key);
                }else if(remaining.containsKey(key))takes.forget(remaining.get(key));
                if(!latest.protectedUris.contains(uri))e.remove(Cut.takeKey(Uri.parse(uri)));
            }
            if(complete){
                for(String key:db.getAll().keySet()){
                    for(String prefix:SCENE_KEYS)if(key.startsWith(prefix+id+"."))e.remove(key);
                    if(delete && key.startsWith("movie."+id+"."))e.remove(key);
                }
                e.remove("total."+id).remove("at."+id);
                if(delete){
                    e.remove("script."+id).remove("source."+id).remove("created."+id);
                    if(id.equals("demo"))e.putBoolean("demoHidden",true);
                    if(active(db).equals(id))e.putString("active","");
                }
            }
            e.apply();
            return complete;
        }
        private static final String[] SCENE_KEYS={"count.","serial.","pick.","skip.","edit.full.","modified.edit.full."};
    }
}
