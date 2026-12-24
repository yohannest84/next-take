package studio.nexttake;

import android.app.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.content.*;
import android.view.*;
import android.widget.*;
import android.text.*;
import java.util.function.*;

abstract class Widgets extends Activity {
    static final int WHITE=0xfff7f9fd, ZINC=0xffa4b4ce, MUTED=0xffbfcade, DIM=0xff2b3340,
        INK=0xff0f1115, PANEL=0xff1d222c, EDGE=0xff373f4e, RED=0xffff493d;
    static final int FULL=-1, FIT=-2, CENTER=Gravity.CENTER;
    int dp(float v){return Math.round(v*getResources().getDisplayMetrics().density);}
    GradientDrawable shape(int bg,int radius) {
        GradientDrawable d=new GradientDrawable();
        d.setColor(bg); d.setCornerRadius(dp(radius)); return d;
    }
    void surface(View v,int color,int radius) {
        v.setBackground(new RippleDrawable(android.content.res.ColorStateList.valueOf(0x40ffffff),
            shape(color,radius),shape(WHITE,radius)));
    }
    LinearLayout row() {
        LinearLayout v=new LinearLayout(this); v.setGravity(Gravity.CENTER_VERTICAL); return v;
    }
    LinearLayout column() {
        LinearLayout v=new LinearLayout(this);v.setOrientation(LinearLayout.VERTICAL);return v;
    }
    void pad(View v,int h,int y){v.setPadding(dp(h),dp(y),dp(h),dp(y));}
    void add(LinearLayout box,View v,int w,int h,float weight) {
        box.addView(v,new LinearLayout.LayoutParams(w>0?dp(w):w,h>0?dp(h):h,weight));
    }
    void gap(LinearLayout box,int n) {
        add(box,new Space(this),n,n,0);
    }
    TextView text(String s,int size,int color,boolean medium) {
        TextView t=new TextView(this);
        t.setText(s);t.setTextSize(size);t.setTextColor(color);t.setIncludeFontPadding(false);
        if(medium)t.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
        t.setGravity(Gravity.CENTER_VERTICAL);
        return t;
    }
    void single(TextView v) { v.setSingleLine(true);v.setEllipsize(TextUtils.TruncateAt.END); }
    TextView button(String s,Runnable action) {
        TextView v=new Action();v.setText(s);v.setTextSize(14);v.setTextColor(WHITE);v.setGravity(CENTER);single(v);v.setHorizontallyScrolling(false);pad(v,10,10);
        surface(v,DIM,9);v.setMinHeight(dp(46));v.setOnClickListener(x->action.run());return v;
    }
    TextView primary(String s,Runnable action) {
        TextView v=button(s,action);v.setTextColor(INK);surface(v,ZINC,9);return v;
    }
    void enabled(View v,boolean on) {v.setEnabled(on);v.setAlpha(on?1:.38f);}
    void toast(String s){Toast.makeText(this,s,Toast.LENGTH_SHORT).show();}
    // Keep the label and icon centered as a pair, even in a weighted row.
    // The app uses platform Material activities and widgets, including their ripple and text metrics.
    @android.annotation.SuppressLint("AppCompatCustomView")
    final class Action extends TextView {
        Glyph symbol;
        int size;
        final Paint brush=new Paint(Paint.ANTI_ALIAS_FLAG);
        Action(){
            super(Widgets.this);setIncludeFontPadding(false);
            setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
        }
        protected void onDraw(Canvas canvas){
            super.onDraw(canvas);
            if(symbol==null)return;
            float x=getWidth()/2f;
            if(length()>0 && getLayout()!=null)
                x=getCompoundPaddingLeft()+getLayout().getLineLeft(0)-dp(6)-size/2f;
            symbol.draw(canvas,brush,x,getHeight()/2f,size,getCurrentTextColor());
        }
    }
    TextView inline(TextView b,Glyph glyph,int size){
        Action v=(Action)b;v.symbol=glyph;v.size=dp(size);
        v.setPadding(v.length()>0?dp(size+11):0,0,v.length()>0?dp(5):0,0);v.invalidate();
        return b;
    }
    TextView stacked(TextView b,Glyph glyph,int size){
        b.setCompoundDrawables(null,glyph.drawable(b,dp(size)),null,null);
        b.setCompoundDrawablePadding(dp(3));b.setGravity(CENTER);
        b.setSingleLine(false);b.setMaxLines(1);b.setEllipsize(TextUtils.TruncateAt.END);
        b.setPadding(dp(1),dp(7),dp(1),dp(3));b.setTextSize(11);surface(b,0,7);return b;
    }
    void rule(LinearLayout box){
        View v=new View(this);v.setBackgroundColor(EDGE);box.addView(v,new LinearLayout.LayoutParams(FULL,1));
    }
    class Icon extends View {
        Glyph glyph;
        int tint=WHITE;
        boolean stopping;
        void change(Glyph next,String label){
            glyph=next;setContentDescription(label);setTooltipText(label);invalidate();
        }
        final Paint pen=new Paint(Paint.ANTI_ALIAS_FLAG);
        Icon(Glyph glyph,String desc,Runnable click){
            super(Widgets.this);this.glyph=glyph;setContentDescription(desc);setTooltipText(desc);
            surface(this,0,24);setOnClickListener(v->click.run());
        }
        protected void onDraw(Canvas c){
            super.onDraw(c);
            float x=getWidth()/2f,y=getHeight()/2f;
            if(glyph!=Glyph.RECORD){glyph.draw(c,pen,x,y,dp(22),isSelected()?ZINC:tint);return;}
            float r=Math.min(x,y)*.89f;
            pen.setColor(WHITE);pen.setStrokeWidth(dp(2.5f));pen.setStyle(Paint.Style.STROKE);
            c.drawCircle(x,y,r,pen);pen.setColor(RED);pen.setStyle(Paint.Style.FILL);
            if(!stopping)c.drawCircle(x,y,r-dp(6),pen);
            else{float d=r*.43f;c.drawRoundRect(x-d,y-d,x+d,y+d,dp(5),dp(5),pen);}
        }
    }
    class Sheet {
        final Dialog dialog=new Dialog(Widgets.this,android.R.style.Theme_Material_NoActionBar);
        final LinearLayout box=column();
        final LinearLayout wrap=column();
        final Icon dismiss=new Icon(Glyph.CLOSE,"Close",this::close);
        Sheet(String title) {
            Window w=dialog.getWindow();
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            w.setGravity(Gravity.BOTTOM);
            w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            w.setDimAmount(.35f);
            w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
            wrap.setBackground(shape(PANEL,18));pad(wrap,18,10);
            View handle=new View(Widgets.this);handle.setBackground(shape(0xff566276,2));
            LinearLayout.LayoutParams grip=new LinearLayout.LayoutParams(dp(35),dp(4));grip.gravity=CENTER;wrap.addView(handle,grip);
            LinearLayout bar=row();TextView h=text(title,20,WHITE,true);single(h);
            add(bar,h,0,48,1);add(bar,dismiss,46,46,0);
            add(wrap,bar,FULL,48,0);
            ScrollView scroll=new ScrollView(Widgets.this);scroll.addView(box);
            add(wrap,scroll,FULL,FIT,1);
            dialog.setContentView(wrap);
            dialog.setCanceledOnTouchOutside(true);
        }
        void close(){dialog.dismiss();}
        void show(){
            dialog.show();
            Window w=dialog.getWindow();
            w.setLayout(FULL,FIT);
            w.getDecorView().setOnApplyWindowInsetsListener((v,insets)->{
                if(android.os.Build.VERSION.SDK_INT>=30) {
                    android.graphics.Insets bars=insets.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.ime()|WindowInsets.Type.displayCutout());
                    v.setPadding(bars.left,bars.top,bars.right,bars.bottom);
                }
                return insets;
            });
        }
        void label(String s) {TextView t=text(s,13,MUTED,true);t.setPadding(0,dp(14),0,dp(9));box.addView(t);}
        void action(String name,boolean selected,Runnable run) {
            action(selected?Glyph.CHECK:null,name,selected,run);
        }
        TextView action(Glyph glyph,String name,boolean selected,Runnable run){
            TextView b=button(name,run);b.setGravity(Gravity.CENTER_VERTICAL);
            pad(b,13,0);surface(b,selected?0xff35435a:DIM,9);b.setTextColor(selected?ZINC:WHITE);
            if(glyph!=null){
                b.setCompoundDrawablePadding(dp(12));
                b.setCompoundDrawables(glyph.drawable(b,dp(19)),null,null,null);
            }
            add(box,b,FULL,48,0);gap(box,5);return b;
        }
        void slider(String label,int max,int pos,IntFunction<String> format,IntConsumer change) {
            TextView v=text(label+"    "+format.apply(pos),15,WHITE,true);add(box,v,FULL,34,0);
            SeekBar s=new SeekBar(Widgets.this);s.setMax(max);s.setProgress(pos);
            s.setContentDescription(label);
            android.content.res.ColorStateList accent=android.content.res.ColorStateList.valueOf(ZINC);
            s.setProgressTintList(accent);s.setThumbTintList(accent);
            s.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
                public void onStartTrackingTouch(SeekBar b){}
                public void onStopTrackingTouch(SeekBar b){}
                public void onProgressChanged(SeekBar b,int n,boolean user){
                    if(user){v.setText(label+"    "+format.apply(n));change.accept(n);}
                }
            });add(box,s,FULL,46,0);
        }
    }
}
