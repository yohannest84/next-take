package studio.nexttake;

import android.content.SharedPreferences;
import android.net.Uri;
import java.util.*;
import java.util.regex.*;

/** One independent cut per script. Keep serial numbers stable across deletes. */
final class Takes {
    static final class Clip {
        final String key;
        final Uri uri;
        final int scene,number;
        Clip(String key,Uri uri,int scene,int number){
            this.key=key;this.uri=uri;this.scene=scene;this.number=number;
        }
    }
    private final SharedPreferences db;
    private final String id;
    private final List<List<Clip>> scenes=new ArrayList<>();
    private static final Pattern OLD=Pattern.compile("^S(\\d+)\\s*/\\s*Take (\\d+)");
    Takes(SharedPreferences db,String id,int size){
        this.db=db;this.id=id;
        for(int n=0;n<size;n++)scenes.add(new ArrayList<>());
        for(String key:db.getAll().keySet()){
            if(!key.startsWith("take.")||!id.equals(db.getString("id."+key,null)))continue;
            int scene=db.getInt("scene."+key,-1), number=db.getInt("number."+key,0);
            if(scene<0){
                Matcher m=OLD.matcher(db.getString("label."+key,""));
                if(!m.find())continue;
                scene=Integer.parseInt(m.group(1))-1;
                number=Integer.parseInt(m.group(2));
            }
            if(scene>=0 && scene<size)scenes.get(scene).add(new Clip(key,Uri.parse(db.getString(key,"")),scene,number));
        }
        for(List<Clip> group:scenes)group.sort((a,b)->Integer.compare(b.number,a.number));
    }
    static int next(SharedPreferences db,String id,int scene){
        String tag=id+"."+scene;
        return db.getInt("serial."+tag,db.getInt("count."+tag,0))+1;
    }
    static void save(SharedPreferences db,String id,int scene,Uri uri){
        int number=next(db,id,scene);
        String key="take."+UUID.randomUUID(),tag=id+"."+scene;
        db.edit().putString(key,uri.toString()).putString("id."+key,id)
            .putInt("scene."+key,scene).putInt("number."+key,number)
            .putInt("serial."+tag,number).putInt("count."+tag,db.getInt("count."+tag,0)+1)
            .putInt("total."+id,db.getInt("total."+id,0)+1)
            .putString("pick."+tag,key).remove("skip."+tag).apply();
    }
    int size(){return scenes.size();}
    List<Clip> all(int n){return scenes.get(n);}
    boolean skipped(int n){return db.getBoolean("skip."+id+"."+n,false);}
    void skip(int n,boolean skip){db.edit().putBoolean("skip."+id+"."+n,skip).apply();}
    Clip pick(int n){
        List<Clip> list=all(n);
        String key=db.getString("pick."+id+"."+n,null);
        for(Clip clip:list)if(clip.key.equals(key))return clip;
        return list.isEmpty()?null:list.get(0);
    }
    void select(Clip clip){
        String tag=id+"."+clip.scene;
        db.edit().putString("pick."+tag,clip.key).remove("skip."+tag).apply();
    }
    List<Uri> cut(){
        List<Uri> out=new ArrayList<>();
        for(int n=0;n<scenes.size();n++)if(!skipped(n) && pick(n)!=null)out.add(pick(n).uri);
        return out;
    }
    int missing(){
        int count=0;
        for(int n=0;n<scenes.size();n++)if(!skipped(n) && pick(n)==null)count++;
        return count;
    }
    void forget(Clip clip){
        String key=clip.key,tag=id+"."+clip.scene;
        if(!all(clip.scene).remove(clip))return;
        SharedPreferences.Editor e=db.edit().remove(key).remove("id."+key).remove("scene."+key)
            .remove("number."+key).remove("label."+key)
            .putInt("serial."+tag,next(db,id,clip.scene)-1)
            .putInt("count."+tag,all(clip.scene).size())
            .putInt("total."+id,Math.max(0,db.getInt("total."+id,0)-1));
        if(key.equals(db.getString("pick."+tag,null)))e.remove("pick."+tag);
        e.apply();
    }
}
