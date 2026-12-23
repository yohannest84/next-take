package studio.nexttake;

import android.graphics.*;
import android.view.*;
import android.widget.FrameLayout;
import static studio.nexttake.Widgets.*;

final class DialDisplay extends View implements Scrub.Display {
    private final float d;
    private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
    private Scrub.Scale scale;
    private final Runnable dismiss=()->setVisibility(GONE);
    DialDisplay(Widgets host,FrameLayout stage){
        super(host);d=getResources().getDisplayMetrics().density;
        setBackground(host.shape(0xf41a1a1a,10));
        setVisibility(GONE);
        FrameLayout.LayoutParams params=new FrameLayout.LayoutParams(host.dp(268),host.dp(68),Gravity.CENTER_HORIZONTAL|Gravity.BOTTOM);
        params.bottomMargin=host.dp(114);
        stage.addView(this,params);
    }
    public void show(Scrub.Scale value){
        removeCallbacks(dismiss);
        scale=value;setVisibility(VISIBLE);invalidate();
    }
    public void end(){removeCallbacks(dismiss);postDelayed(dismiss,620);}
    protected void onDraw(Canvas c){
        if(scale==null)return;
        float center=getWidth()/2f;
        p.setTextAlign(Paint.Align.CENTER);p.setTypeface(Typeface.DEFAULT_BOLD);
        p.setTextSize(15*d);p.setColor(WHITE);
        String line=scale.name+"   "+scale.format.apply(scale.value);
        if(p.measureText(line)>getWidth()-20*d)p.setTextSize(p.getTextSize()*(getWidth()-20*d)/p.measureText(line));
        c.drawText(line,center,(scale.min==scale.max?39:26)*d,p);
        if(scale.min==scale.max)return;
        p.setStrokeCap(Paint.Cap.ROUND);
        for(int i=-12;i<=12;i++){
            int n=scale.value+i;
            if(n<scale.min||n>scale.max)continue;
            float x=center+i*9*d;
            p.setColor(i==0?AMBER:n%5==0?WHITE:MUTED);
            p.setStrokeWidth((i==0?3:1.35f)*d);
            c.drawLine(x,(i==0?36:n%5==0?42:47)*d,x,55*d,p);
        }
    }
}
