package studio.nexttake;

import android.view.*;
import java.util.function.*;

/** One gesture owns its original readout until lift, even outside the row. */
final class Scrub implements View.OnTouchListener {
    static final class Scale {
        final String name;
        final int min, max;
        final float spacing;
        final IntFunction<String> format;
        final IntConsumer update;
        final IntConsumer commit;
        int value;

        Scale(String name,int min,int max,int current,float spacing,IntFunction<String> format,IntConsumer update){
            this(name,min,max,current,spacing,format,update,null);
        }
        Scale(String name,int min,int max,int current,float spacing,IntFunction<String> format,IntConsumer update,IntConsumer commit){
            this.name=name;this.min=min;this.max=max;this.spacing=spacing;
            this.value=Math.max(min,Math.min(max,current));
            this.format=format;this.update=update;this.commit=commit;
        }
        static Scale message(String message){
            return new Scale(message,0,0,0,20,n->"",n->{});
        }
    }
    interface Display {
        void show(Scale scale);
        void end();
    }
    private final View target;
    private final Function<Boolean,Scale> open;
    private final Display display;
    private final float density,slop;
    private float startX,startY,offset,last;
    private boolean horizontal,blocked,dragging,down,changed;
    private Scale scale;
    private final Runnable hold;

    Scrub(View target,Function<Boolean,Scale> open,Display display,Runnable reset){
        this.target=target;this.open=open;this.display=display;
        density=target.getResources().getDisplayMetrics().density;
        slop=ViewConfiguration.get(target.getContext()).getScaledTouchSlop();
        hold=reset==null?null:()->{
            if(down && !blocked && !dragging && target.isAttachedToWindow()){
                blocked=true;target.setPressed(false);
                target.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
                reset.run();
            }
        };
        target.setOnTouchListener(this);
        target.setOnGenericMotionListener((v,e)->{
            if(down || e.getActionMasked()!=MotionEvent.ACTION_SCROLL)return false;
            float steps=e.getAxisValue(MotionEvent.AXIS_VSCROLL);
            if(steps==0)steps=e.getAxisValue(MotionEvent.AXIS_SCROLL);
            if(steps==0)return false;
            scale=open.apply(false);
            move(steps>0?1:-1);
            if(changed && scale.commit!=null)scale.commit.accept(scale.value);
            changed=false;display.show(scale);display.end();scale=null;return true;
        });
    }
    private void move(int steps){
        int next=Math.max(scale.min,Math.min(scale.max,scale.value+steps));
        if(next==scale.value)return;
        changed=true;
        scale.value=next;
        scale.update.accept(next);
        if(scale.spacing>=9)target.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
    }
    private void track(MotionEvent e){
        float dx=e.getRawX()-startX,dy=startY-e.getRawY();
        if(!dragging){
            if(Math.max(Math.abs(dx),Math.abs(dy))<=slop)return;
            dragging=true;
            if(hold!=null)target.removeCallbacks(hold);
            target.setPressed(false);
            horizontal=Math.abs(dx)>Math.abs(dy);
            scale=open.apply(horizontal);
            last=Math.copySign(slop,horizontal?dx:dy);
            offset=0;
            display.show(scale);
        }
        float current=horizontal?dx:dy;
        offset+=(current-last)/(density*scale.spacing);
        last=current;
        int steps=(int)Math.copySign(Math.floor(Math.abs(offset)+.5f),offset);
        if(steps!=0){
            move(steps);offset-=steps;display.show(scale);
        }
        // No dead zone on reversal when the finger has passed a limit.
        if((scale.value==scale.max && offset>0)||(scale.value==scale.min && offset<0))offset=0;
    }
    public boolean onTouch(View v,MotionEvent e){
        switch(e.getActionMasked()){
            case MotionEvent.ACTION_DOWN:
                startX=e.getRawX();startY=e.getRawY();
                down=true;dragging=changed=blocked=false;
                target.setPressed(true);
                if(target.getParent()!=null)target.getParent().requestDisallowInterceptTouchEvent(true);
                if(hold!=null)target.postDelayed(hold,650);
                return true;
            case MotionEvent.ACTION_POINTER_DOWN:
                blocked=true;target.setPressed(false);return true;
            case MotionEvent.ACTION_MOVE:
                if(down && !blocked)track(e);
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                if(!down)return true;
                if(hold!=null)target.removeCallbacks(hold);
                boolean accept=e.getActionMasked()==MotionEvent.ACTION_UP && !blocked;
                if(accept)track(e);
                target.setPressed(false);down=false;
                if(target.getParent()!=null)target.getParent().requestDisallowInterceptTouchEvent(false);
                if(dragging){
                    if(accept && changed && scale.commit!=null)scale.commit.accept(scale.value);
                    display.end();
                }else if(accept)target.performClick();
                scale=null;
                return true;
            default:return true;
        }
    }
}
