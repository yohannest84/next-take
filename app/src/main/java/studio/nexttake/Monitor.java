package studio.nexttake;

import android.graphics.*;
import android.view.*;
import java.util.Arrays;
import static studio.nexttake.Widgets.*;

/** Low-rate display scopes. Camera frames and the recording surface are never modified. */
final class Monitor extends View {
    final TextureView preview;
    private final Paint pen=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final int[] bins=new int[48],pixels=new int[54*96];
    private final Bitmap small=Bitmap.createBitmap(54,96,Bitmap.Config.ARGB_8888);
    private long last;
    boolean histogram,safe,thirds;
    Camera audio;
    private final float d;
    Monitor(TextureView preview){
        super(preview.getContext());this.preview=preview;
        d=getResources().getDisplayMetrics().density;
    }
    protected void onDraw(Canvas c){
        float w=getWidth(),h=getHeight();
        pen.setStrokeWidth(d*.7f);pen.setStyle(Paint.Style.STROKE);
        if(thirds){
            pen.setColor(0x78ffffff);
            for(int i=1;i<=2;i++){
                float x=w*i/3,y=h*i/3;
                c.drawLine(x,0,x,h,pen);c.drawLine(0,y,w,y,pen);
            }
        }
        if(safe){
            pen.setColor(0xb5ffc35c);
            c.drawRect(.06f*w,.10f*h,.86f*w,.79f*h,pen);
        }
        pen.setStyle(Paint.Style.FILL);
        if(histogram && preview.isAvailable()){
            long time=android.os.SystemClock.uptimeMillis();
            if(time-last>=350){
                last=time;
                if(preview.getBitmap(small)!=null){
                    small.getPixels(pixels,0,54,0,0,54,96);
                    Arrays.fill(bins,0);
                    for(int p:pixels){
                        int y=54*Color.red(p)+183*Color.green(p)+19*Color.blue(p);
                        bins[y*48/65536]++;
                    }
                }
            }
            int peak=1;
            for(int n:bins)peak=Math.max(peak,n);
            float base=h-126*d;
            pen.setColor(0xb0000000);c.drawRoundRect(10*d,base-54*d,118*d,base+5*d,6*d,6*d,pen);
            pen.setColor(WHITE);
            for(int i=0;i<48;i++)c.drawRect((16+i*2)*d,base-48*d*bins[i]/peak,(18+i*2)*d,base,pen);
        }
        if(audio!=null){
            double level=Math.max(0,1+20*Math.log10(Math.max(.001,audio.audioPeak))/60);
            float right=w-12*d,base=h-126*d;
            pen.setColor(0xb0000000);c.drawRoundRect(right-102*d,base-16*d,right,base+3*d,6*d,6*d,pen);
            for(int i=0;i<23;i++){
                pen.setColor(i>=level*23?0x60ffffff:i>20?RED:i>16?0xffffd466:AMBER);
                c.drawRect(right-(96-4*i)*d,base-11*d,right-(93-4*i)*d,base-2*d,pen);
            }
        }
        if(audio!=null||histogram)postInvalidateDelayed(audio!=null?90:360);
    }
}
