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
    static final int WHITE=0xfff7fafb, MINT=0xff88f2d0, MUTED=0xffa6b1b9, DIM=0xff23292f,
        INK=0xff0b0e10, PANEL=0xff14191e, RED=0xffff514e;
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
        TextView v=text(s,14,WHITE,true);v.setGravity(CENTER);single(v);pad(v,10,10);
        surface(v,DIM,14);v.setMinHeight(dp(46));v.setOnClickListener(x->action.run());return v;
    }
    TextView primary(String s,Runnable action) {
        TextView v=button(s,action);v.setTextColor(INK);surface(v,MINT,14);return v;
    }
    void enabled(View v,boolean on) {v.setEnabled(on);v.setAlpha(on?1:.38f);}
    void toast(String s){Toast.makeText(this,s,Toast.LENGTH_SHORT).show();}
    class Icon extends View {
        String kind;
        final Paint pen=new Paint(Paint.ANTI_ALIAS_FLAG);
        Icon(String name,String desc,Runnable click) {
            super(Widgets.this);kind=name;setContentDescription(desc);
            surface(this,0,22);setOnClickListener(v->click.run());
            pen.setStrokeCap(Paint.Cap.ROUND);pen.setStrokeJoin(Paint.Join.ROUND);
        }
        void line(Canvas c,float a,float b,float x,float y){c.drawLine(a,b,x,y,pen);}
        void path(Canvas c,float... p){
            Path z=new Path();z.moveTo(p[0],p[1]);for(int i=2;i<p.length;i+=2)z.lineTo(p[i],p[i+1]);c.drawPath(z,pen);
        }
        protected void onDraw(Canvas c) {
            super.onDraw(c);
            c.translate(getWidth()/2f,getHeight()/2f);
            if(kind.equals("rec")||kind.equals("stop")) {
                float r=Math.min(getWidth(),getHeight())*.46f;
                pen.setColor(WHITE);pen.setStrokeWidth(dp(3));pen.setStyle(Paint.Style.STROKE);
                c.drawCircle(0,0,r,pen);
                pen.setColor(RED);pen.setStyle(Paint.Style.FILL);
                if(kind.equals("rec")) c.drawCircle(0,0,r-dp(5),pen);
                else {float d=r*.42f;c.drawRoundRect(-d,-d,d,d,dp(5),dp(5),pen);}
                return;
            }
            c.scale(dp(23)/24f,dp(23)/24f);c.translate(-12,-12);
            pen.setStyle(Paint.Style.STROKE);pen.setStrokeWidth(1.8f);pen.setColor(WHITE);
            switch(kind) {
                case "script" -> {
                    c.drawRoundRect(4,2,20,22,3,3,pen);
                    for(int y=7;y<=17;y+=5)line(c,8,y,y==17?12:16,y);
                }
                case "takes" -> {
                    c.drawRoundRect(2,6,22,21,3,3,pen);line(c,6,2,18,2);
                    pen.setStyle(Paint.Style.FILL);path(c,10,10,16,13.5f,10,17,10,10);
                }
                case "tune" -> {
                    for(int i=0;i<3;i++){
                        int x=i==1?15:8,y=5+7*i;
                        line(c,2,y,x-2,y);line(c,x+2,y,22,y);c.drawCircle(x,y,2.2f,pen);
                    }
                }
                case "flip" -> {
                    c.drawArc(3,3,21,21,195,125,false,pen);path(c,20,2,20,8,14,8);
                    c.drawArc(3,3,21,21,15,125,false,pen);path(c,4,22,4,16,10,16);
                    c.drawCircle(12,12,2,pen);
                }
                case "grid" -> {
                    c.drawRoundRect(2,2,22,22,3,3,pen);
                    for(int p:new int[]{9,15}){line(c,p,2,p,22);line(c,2,p,22,p);}
                }
                case "close" -> {line(c,5,5,19,19);line(c,19,5,5,19);}
                case "edit" -> {path(c,3,21,4,16,17,3,21,7,8,20,3,21);line(c,14,6,18,10);}
            }
        }
    }
    class Sheet {
        final Dialog dialog=new Dialog(Widgets.this,android.R.style.Theme_Material_NoActionBar);
        final LinearLayout box=column();
        final LinearLayout wrap=column();
        Sheet(String title) {
            Window w=dialog.getWindow();
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            w.setGravity(Gravity.BOTTOM);
            w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            w.setDimAmount(.35f);
            w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
            wrap.setBackground(shape(PANEL,24));pad(wrap,18,12);
            LinearLayout bar=row();TextView h=text(title,20,WHITE,true);single(h);
            add(bar,h,0,48,1);add(bar,new Icon("close","Close",this::close),46,46,0);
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
            TextView b=selected?primary(name,run):button(name,run);b.setGravity(Gravity.CENTER_VERTICAL);
            add(box,b,FULL,48,0);gap(box,6);
        }
        void slider(String label,int max,int pos,IntFunction<String> format,IntConsumer change) {
            TextView v=text(label+"    "+format.apply(pos),15,WHITE,true);add(box,v,FULL,34,0);
            SeekBar s=new SeekBar(Widgets.this);s.setMax(max);s.setProgress(pos);
            s.setContentDescription(label);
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
