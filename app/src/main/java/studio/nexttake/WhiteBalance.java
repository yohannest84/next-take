package studio.nexttake;

import static android.hardware.camera2.CameraMetadata.*;

/** A single temperature scale for native CCT and the rendered RGB fallback. */
final class WhiteBalance {
    static final int STEP=10;
    final int min,max,steps;
    final int manualMode,reference;
    final boolean nativeTint;

    private WhiteBalance(int low,int high,int mode,int reference,boolean nativeTint){
        min=low;max=high;steps=(high-low+STEP-1)/STEP;
        manualMode=mode;this.reference=reference;this.nativeTint=nativeTint;
    }
    static WhiteBalance sensor(int low,int high,boolean nativeTint){
        return new WhiteBalance(low,high,CONTROL_AWB_MODE_OFF,0,nativeTint);
    }
    static WhiteBalance rendered(int[] available){
        // Keep the sensor on one illuminant for the entire drag. These are nominal anchors.
        int[][] anchors={{CONTROL_AWB_MODE_DAYLIGHT,5500},{CONTROL_AWB_MODE_CLOUDY_DAYLIGHT,6500},
            {CONTROL_AWB_MODE_SHADE,7500},{CONTROL_AWB_MODE_INCANDESCENT,3000}};
        for(int[] a:anchors)if(Lens.has(available,a[0]))
            return new WhiteBalance(2000,10000,a[0],a[1],false);
        return new WhiteBalance(2000,10000,CONTROL_AWB_MODE_AUTO,5500,false);
    }
    boolean nativeCct(){return manualMode==CONTROL_AWB_MODE_OFF;}
    int kelvin(int index){return Math.min(max,min+Math.max(0,index)*STEP);}
    int index(int k){return k>=max?steps:Math.max(0,Math.round((k-min)/(float)STEP));}
    void gains(Lens.Settings settings,float[] out){
        if(settings.wb!=CONTROL_AWB_MODE_OFF){
            out[0]=out[1]=out[2]=1;
            return;
        }
        int k=Math.max(min,Math.min(max,settings.temp));
        double r=1,g=1,b=1;
        if(!nativeCct() && k!=reference){
            r=channel(610,k);g=channel(550,k);b=channel(460,k);
        }
        if(!nativeTint)g*=Math.exp(-settings.tint*.003);
        // Preserve luma on a neutral patch before applying the creative look.
        double y=.2126*r+.7152*g+.0722*b;
        out[0]=(float)(r/y);out[1]=(float)(g/y);out[2]=(float)(b/y);
    }
    private double channel(int nm,int k){
        // Approximate the inverse Planck radiance ratio in gamma-encoded camera RGB.
        double c=14_387_769.0/nm;
        return Math.pow(Math.expm1(c/k)/Math.expm1(c/reference),1/2.2);
    }
}
