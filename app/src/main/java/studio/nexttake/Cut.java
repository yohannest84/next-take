package studio.nexttake;

import android.content.*;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import org.json.*;
import java.io.IOException;
import java.util.*;

/** A cut only references source files. All boundaries are source milliseconds. */
final class Cut {
    static final int MIN_MS=100;
    static final class Part implements Cloneable {
        final Uri uri;
        long in,out,duration;
        int speed=100,volume=100,brightness,contrast,saturation,zoom=100,rotation,captionY=-55;
        boolean mirror;
        int fadeIn,fadeOut,captionSize=36;
        boolean yellow;
        String caption="";
        Part(Uri uri){this.uri=uri;}
        long length(){return Math.max(1,Math.round((out-in)*100.0/speed));}
        long source(long local){return Math.min(out,Math.max(in,in+Math.round(local*speed/100.0)));}
        Part copy(){
            try{return (Part)clone();}catch(CloneNotSupportedException e){throw new AssertionError(e);}
        }
        Part slice(long a,long b){Part p=copy();p.in=a;p.out=b;
            if(a!=in)p.fadeIn=0;
            if(b!=out)p.fadeOut=0;
            return p;}
        JSONArray encode(){
            return new JSONArray().put(uri.toString()).put(in).put(out).put(duration).put(speed).put(volume)
                .put(brightness).put(contrast).put(saturation).put(zoom).put(rotation).put(mirror).put(caption).put(captionY)
                .put(fadeIn).put(fadeOut).put(captionSize).put(yellow);
        }
        Part(JSONArray a)throws JSONException{
            this(Uri.parse(a.getString(0)));in=a.getLong(1);out=a.getLong(2);duration=a.getLong(3);
            speed=a.getInt(4);volume=a.getInt(5);brightness=a.getInt(6);contrast=a.getInt(7);
            saturation=a.getInt(8);zoom=a.getInt(9);rotation=a.getInt(10);mirror=a.getBoolean(11);
            caption=a.getString(12);captionY=a.getInt(13);
            fadeIn=a.optInt(14);fadeOut=a.optInt(15);captionSize=a.optInt(16,36);yellow=a.optBoolean(17);
        }
    }
    final ArrayList<Part> parts=new ArrayList<>();
    Uri music;
    int musicVolume=20;
    long musicDuration;
    static Cut original(List<Uri> uris){
        Cut c=new Cut();
        for(Uri uri:uris)c.parts.add(new Part(uri));
        return c;
    }
    Cut copy(){
        Cut c=new Cut();c.music=music;c.musicDuration=musicDuration;c.musicVolume=musicVolume;
        for(Part p:parts)c.parts.add(p.copy());
        return c;
    }
    String encode(){
        JSONArray a=new JSONArray().put(music==null?"":music.toString()).put(musicVolume).put(musicDuration);
        for(Part p:parts)a.put(p.encode());
        return a.toString();
    }
    static Cut parse(String text)throws JSONException{
        JSONArray a=new JSONArray(text);
        Cut c=new Cut();if(!a.getString(0).isEmpty())c.music=Uri.parse(a.getString(0));
        c.musicVolume=a.getInt(1);c.musicDuration=a.getLong(2);
        for(int i=3;i<a.length();i++)c.parts.add(new Part(a.getJSONArray(i)));
        if(c.parts.isEmpty())throw new JSONException("No clips");
        return c;
    }
    static Cut load(SharedPreferences db,String key,Cut original){
        String saved=db.getString(key,null);
        if(saved!=null)try{return parse(saved);}catch(JSONException e){android.util.Log.e("NextTake","Invalid saved cut",e);}
        return original;
    }
    static String takeKey(Uri uri){return "edit.take."+uri;}
    static Cut scenes(SharedPreferences db,List<Uri> uris){
        Cut c=new Cut();
        for(Uri uri:uris)c.parts.addAll(load(db,takeKey(uri),original(Collections.singletonList(uri))).parts);
        return c;
    }
    // A changed take or scene edit gets a fresh cut. Restoring the earlier selection recovers its edits.
    static String movieKey(String project,Cut scenes){
        return "edit.full."+project+"."+UUID.nameUUIDFromBytes(scenes.encode().getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }
    static Cut movie(SharedPreferences db,String project,List<Uri> uris){
        Cut base=scenes(db,uris);
        return load(db,movieKey(project,base),base);
    }
    void resolve(Context app)throws IOException{
        HashMap<Uri,Long> lengths=new HashMap<>();
        for(Part p:parts){
            if(!lengths.containsKey(p.uri)){
                try(MediaMetadataRetriever r=new MediaMetadataRetriever()){
                    r.setDataSource(app,p.uri);
                    if(!"yes".equals(r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_VIDEO)))throw new IOException("No video");
                    lengths.put(p.uri,Long.parseLong(r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)));
                }
            }
            p.duration=lengths.get(p.uri);
            p.out=p.out<=0?p.duration:Math.min(p.duration,p.out);
            if(p.out<=p.in)throw new IOException("Clip duration changed");
        }
    }
    long time(int index){
        long pos=0;
        for(int i=0;i<index;i++)pos+=parts.get(i).length();
        return pos;
    }
    long duration(){return time(parts.size());}
    int at(long t){
        for(int i=0;i<parts.size();i++){
            t-=parts.get(i).length();
            if(t<0)return i;
        }
        return parts.size()-1;
    }
    boolean split(long at){
        int i=at(at);Part p=parts.get(i);long point=p.source(at-time(i));
        if(point-p.in<MIN_MS||p.out-point<MIN_MS)return false;
        parts.set(i,p.slice(p.in,point));parts.add(i+1,p.slice(point,p.out));return true;
    }
    boolean remove(long a,long b){
        long start=Math.min(a,b),end=Math.max(a,b),pos=0;
        if(end-start<MIN_MS)return false;
        List<Part> keep=new ArrayList<>();
        for(Part p:parts){
            long next=pos+p.length();
            if(next<=start||pos>=end)keep.add(p);
            else{
                long left=p.source(start-pos),right=p.source(end-pos);
                if(left-p.in>=MIN_MS)keep.add(p.slice(p.in,left));
                if(p.out-right>=MIN_MS)keep.add(p.slice(right,p.out));
            }
            pos=next;
        }
        if(keep.isEmpty())return false;
        parts.clear();parts.addAll(keep);return true;
    }
    int silence(Map<Uri,byte[]> wave,int threshold,int minimumMs){
        List<Part> keep=new ArrayList<>();int cuts=0;
        for(Part p:parts){
            byte[] levels=wave.get(p.uri);
            if(levels==null||levels.length==0){keep.add(p);continue;}
            long begin=p.in;
            int a=(int)((p.in+19)/20),end=Math.min(levels.length,(int)(p.out/20));
            for(int n=a;n<end;){
                if((levels[n]&255)>threshold){n++;continue;}
                int first=n;
                while(n<end && (levels[n]&255)<=threshold)n++;
                if((n-first)*20<minimumMs)continue;
                long left=first*20L+80,right=n*20L-80;
                if(left-begin>=MIN_MS)keep.add(p.slice(begin,left));
                begin=right;cuts++;
            }
            if(p.out-begin>=MIN_MS)keep.add(p.slice(begin,p.out));
        }
        if(keep.isEmpty() || cuts==0)return 0;
        parts.clear();parts.addAll(keep);return cuts;
    }
}
