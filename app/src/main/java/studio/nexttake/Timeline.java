package studio.nexttake;

import android.content.Context;
import android.graphics.*;
import android.net.Uri;
import android.view.*;
import java.util.*;
import java.util.function.LongConsumer;
import static studio.nexttake.Widgets.*;

/** Coordinates are in edited time. Thumbnails and peaks are looked up in source time. */
final class Timeline extends View {
    final Map<Uri,byte[]> peaks=new HashMap<>();
    final Map<Uri,Bitmap[]> frames=new HashMap<>();
    private final Paint ink=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
    private final float d;
    private final LongConsumer scrub;
    private final ScaleGestureDetector scale;
    private final RectF destination=new RectF();
    interface TrimListener {void trim(int index,boolean left,long boundary);}
    TrimListener trim;
    private float pixels,down;
    private int edge,clip;
    private long boundary;
    private long start;
    private boolean pinch,drag;
    Cut cut;
    long position,mark=-1;

    Timeline(Context c,LongConsumer scrub){
        super(c);this.scrub=scrub;d=getResources().getDisplayMetrics().density;pixels=.09f*d;
        setBackgroundColor(INK);setContentDescription("Timeline. Drag to seek or pinch to zoom.");
        scale=new ScaleGestureDetector(c,new ScaleGestureDetector.SimpleOnScaleGestureListener(){
            public boolean onScale(ScaleGestureDetector detector){
                zoom(detector.getScaleFactor());return true;
            }
        });
    }
    void zoom(float factor){pixels=Math.max(.012f*d,Math.min(.85f*d,pixels*factor));invalidate();}
    private float x(long t){return getWidth()*.5f+(t-position)*pixels;}
    private long time(float x){return position+Math.round((x-getWidth()*.5f)/pixels);}
    private void label(Canvas c,String text,float x,float y,int color){
        ink.setTextSize(10*d);ink.setColor(color);c.drawText(text,x,y*d,ink);
    }
    private void wave(Canvas c,byte[] data,float l,float r,float mid,float height,int color,long offset,float rate,long loop){
        if(data==null||data.length==0)return;
        ink.setColor(color);ink.setStrokeWidth(d*1.45f);
        float step=2.2f*d;
        for(float f=Math.max(0,l);f<Math.min(getWidth(),r);f+=step){
            long sample=(long)((time(f)-offset)*rate);
            if(loop>0)sample%=loop;
            int lo=(int)Math.max(0,sample/20),hi=Math.min(data.length,lo+Math.max(1,(int)(step*rate/pixels/20)));
            int peak=0;
            for(int i=lo;i<hi;i++)peak=Math.max(peak,data[i]&255);
            float h=d*(.5f+height*(float)Math.sqrt(peak/255f));
            c.drawLine(f,(mid*d)-h,f,(mid*d)+h,ink);
        }
    }
    protected void onDraw(Canvas c){
        if(cut==null)return;
        long total=cut.duration();
        int interval=pixels>.48*d?100:pixels>.18*d?250:pixels>.08*d?500:pixels>.04*d?1000:pixels>.02*d?2000:5000;
        for(long t=Math.max(0,time(0)/interval*interval);t<=Math.min(total,time(getWidth()));t+=interval){
            float x=x(t);
            ink.setColor(0xff666562);ink.setStrokeWidth(d);c.drawLine(x,16*d,x,21*d,ink);
            if(t%(interval*2L)==0)label(c,t%1000==0?t/1000+"s":String.format(Locale.US,"%.1fs",t/1000f),x+2*d,12,MUTED);
        }
        int selected=cut.at(position);
        long t=0;
        for(int i=0;i<cut.parts.size();i++){
            Cut.Part p=cut.parts.get(i);
            long end=t+p.length();
            float l=x(t),r=x(end);
            if(l>getWidth())break;
            if(r>0){
                c.save();c.clipRect(l,24*d,r,109*d);
                ink.setColor(i==selected?0xff403322:DIM);c.drawRoundRect(l,24*d,r,109*d,5*d,5*d,ink);
                Bitmap[] thumbs=frames.get(p.uri);
                if(thumbs!=null){
                    float step=30*d;
                    for(float f=l+Math.max(0,(int)(-l/step))*step;f<Math.min(r,getWidth());f+=step){
                        int idx=(int)(p.source(time(f)-t)*thumbs.length/p.duration);
                        Bitmap img=thumbs[Math.min(thumbs.length-1,idx)];
                        destination.set(f,24*d,f+step,77*d);
                        if(img!=null)c.drawBitmap(img,null,destination,ink);
                    }
                }
                ink.setColor(0x99000000);c.drawRoundRect(l+3*d,27*d,l+31*d,43*d,3*d,3*d,ink);
                label(c,""+(i+1),l+8*d,39,WHITE);
                if(!p.caption.isEmpty())label(c,"Aa",l+5*d,70,WHITE);
                byte[] data=peaks.get(p.uri);
                if(p.volume==0||data==null||data.length==0)
                    label(c,p.volume==0?"Muted":data==null?"Reading…":"No audio",l+6*d,97,MUTED);
                else wave(c,data,l,r,93,13,i==selected?AMBER:0xffb1afab,t-Math.round(p.in*100.0/p.speed),p.speed/100f,0);
                ink.setStyle(Paint.Style.STROKE);ink.setStrokeWidth(2*d);ink.setColor(i==selected?AMBER:INK);
                c.drawRoundRect(l+d,25*d,r-d,108*d,4*d,4*d,ink);ink.setStyle(Paint.Style.FILL);c.restore();
            }
            t=end;
        }
        if(mark<0){
            float l=x(cut.time(selected)),r=x(cut.time(selected+1));
            if(r-l>=38*d){
                if(edge!=0 && drag){
                    Cut.Part p=cut.parts.get(selected);
                    float delta=(float)((boundary-(edge<0?p.in:p.out))*100.0/p.speed*pixels);
                    float from=edge<0?l:r,to=from+delta;
                    ink.setColor(delta*edge>0?0x88ffc35c:0xc0101010);
                    c.drawRect(Math.min(from,to),24*d,Math.max(from,to),109*d,ink);
                    if(edge<0)l=to;else r=to;
                    label(c,String.format(Locale.US,"%.2fs",(edge<0?p.out-boundary:boundary-p.in)/(10f*p.speed)),
                        Math.max(2*d,Math.min(to+11*d,getWidth()-48*d)),56,AMBER);
                }
                handle(c,l+4*d);handle(c,r-4*d);
            }
        }
        if(cut.music!=null){
            ink.setColor(0xff29282d);c.drawRect(x(0),114*d,x(total),139*d,ink);
            wave(c,peaks.get(cut.music),x(0),x(total),126,10,0xffd6c8f1,0,1,cut.musicDuration);
        }
        if(mark>=0){
            float a=x(mark),b=x(position);
            ink.setColor(0x69ff524c);c.drawRect(Math.min(a,b),23*d,Math.max(a,b),110*d,ink);
            ink.setColor(RED);ink.setStrokeWidth(2*d);c.drawLine(a,17*d,a,111*d,ink);
        }
        float center=getWidth()*.5f;
        ink.setColor(WHITE);ink.setStrokeWidth(d*1.7f);c.drawLine(center,7*d,center,getHeight()-2*d,ink);
        c.drawRoundRect(center-4*d,2*d,center+4*d,12*d,2*d,2*d,ink);
    }
    private void handle(Canvas c,float mid){
        ink.setColor(AMBER);c.drawRoundRect(mid-5*d,35*d,mid+5*d,69*d,3*d,3*d,ink);
        ink.setColor(INK);ink.setStrokeWidth(d*1.7f);c.drawLine(mid,45*d,mid,59*d,ink);
    }
    private void chooseEdge(MotionEvent event){
        edge=0;
        if(trim==null||mark>=0||event.getY()<27*d||event.getY()>76*d)return;
        clip=cut.at(position);
        float l=x(cut.time(clip)),r=x(cut.time(clip+1));
        if(r-l<38*d||cut.parts.get(clip).out-cut.parts.get(clip).in<Cut.MIN_MS)return;
        if(Math.abs(down-l-4*d)<13*d)edge=-1;
        else if(Math.abs(down-r+4*d)<13*d)edge=1;
    }
    public boolean onTouchEvent(MotionEvent e){
        if(cut==null)return false;
        scale.onTouchEvent(e);
        switch(e.getActionMasked()){
            case MotionEvent.ACTION_DOWN -> {down=e.getX();start=position;pinch=false;drag=false;scrub.accept(position);chooseEdge(e);}
            case MotionEvent.ACTION_POINTER_DOWN -> {pinch=true;edge=0;invalidate();}
            case MotionEvent.ACTION_MOVE -> {
                if(!pinch && (drag||Math.abs(down-e.getX())>d*3)){
                    drag=true;
                    if(edge==0)scrub.accept(start+Math.round((down-e.getX())/pixels));
                    else{
                        Cut.Part p=cut.parts.get(clip);
                        long delta=Math.round((e.getX()-down)*p.speed/(pixels*100));
                        boundary=edge<0?Math.max(0,Math.min(p.out-Cut.MIN_MS,p.in+delta))
                            :Math.min(p.duration,Math.max(p.in+Cut.MIN_MS,p.out+delta));
                        invalidate();
                    }
                }
            }
            case MotionEvent.ACTION_UP -> {
                if(!pinch&&!drag){scrub.accept(time(e.getX()));performClick();}
                else if(edge!=0 && drag)trim.trim(clip,edge<0,boundary);
                edge=0;invalidate();
            }
            case MotionEvent.ACTION_CANCEL -> {edge=0;invalidate();}
        }
        return true;
    }
    public boolean performClick(){super.performClick();return true;}
}
