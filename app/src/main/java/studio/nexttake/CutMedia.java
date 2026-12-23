package studio.nexttake;

import android.graphics.*;
import android.text.*;
import androidx.media3.common.*;
import androidx.media3.common.audio.*;
import androidx.media3.effect.*;
import androidx.media3.transformer.*;
import java.util.*;

/** Shared by the interactive preview and the MP4 renderer. */
@androidx.annotation.OptIn(markerClass = androidx.media3.common.util.UnstableApi.class)
final class CutMedia {
    private static List<AudioProcessor> gain(int volume){
        if(volume==100)return Collections.emptyList();
        return Collections.singletonList(new GainProcessor(new DefaultGainProvider.Builder(volume/100f).build()));
    }
    private static List<AudioProcessor> sound(Cut.Part p){
        if(p.fadeIn==0 && p.fadeOut==0)return gain(p.volume);
        float amplitude=p.volume/100f;
        DefaultGainProvider.Builder envelope=new DefaultGainProvider.Builder(amplitude);
        long length=(p.out-p.in)*1000;
        long in=Math.min(length/2,p.fadeIn*1000L),out=Math.min(length/2,p.fadeOut*1000L);
        if(in>0)envelope.addFadeAt(0,in,(n,d)->amplitude*DefaultGainProvider.FADE_IN_LINEAR.getGainFactorAt(n,d));
        if(out>0)envelope.addFadeAt(length-out,out,(n,d)->amplitude*DefaultGainProvider.FADE_OUT_LINEAR.getGainFactorAt(n,d));
        return Collections.singletonList(new GainProcessor(envelope.build()));
    }
    private static Effect title(Cut.Part p,int width){
        TextPaint pen=new TextPaint(Paint.ANTI_ALIAS_FLAG);
        pen.setTypeface(Typeface.DEFAULT_BOLD);pen.setTextSize(p.captionSize);
        pen.setColor(p.yellow?0xffffde61:0xffffffff);
        StaticLayout layout=StaticLayout.Builder.obtain(p.caption,0,p.caption.length(),pen,612)
            .setAlignment(Layout.Alignment.ALIGN_CENTER).setIncludePad(true).build();
        int h=layout.getHeight()+16;
        Bitmap image=Bitmap.createBitmap(640,h,Bitmap.Config.ARGB_8888);
        Canvas canvas=new Canvas(image);
        Paint backing=new Paint(Paint.ANTI_ALIAS_FLAG);backing.setColor(0xbd080c10);
        float half=0;
        for(int i=0;i<layout.getLineCount();i++)half=Math.max(half,layout.getLineWidth(i)/2);
        canvas.drawRoundRect(306-half,0,334+half,h,12,12,backing);
        canvas.translate(14,8);layout.draw(canvas);
        float fit=Math.min(1,1100f/h),scale=fit*width/720f;
        float limit=Math.max(0,1-(h*fit+32)/1280f);
        float y=Math.max(-limit,Math.min(limit,p.captionY/100f));
        return new OverlayEffect(Collections.singletonList(BitmapOverlay.createStaticBitmapOverlay(image,
            new StaticOverlaySettings.Builder().setBackgroundFrameAnchor(0,y).setScale(scale,scale).build())));
    }
    static Composition compose(Cut cut,int width){
        EditedMediaItemSequence.Builder sequence=new EditedMediaItemSequence.Builder(
            new HashSet<>(Arrays.asList(C.TRACK_TYPE_AUDIO,C.TRACK_TYPE_VIDEO)));
        for(Cut.Part p:cut.parts){
            MediaItem.Builder media=new MediaItem.Builder().setUri(p.uri);
            if(p.in>0||p.out<p.duration){
                MediaItem.ClippingConfiguration.Builder range=new MediaItem.ClippingConfiguration.Builder().setStartPositionMs(p.in);
                if(p.out<p.duration)range.setEndPositionMs(p.out);
                media.setClippingConfiguration(range.build());
            }
            ArrayList<Effect> fx=new ArrayList<>();
            if(p.brightness!=0)fx.add(new Brightness(p.brightness/100f));
            if(p.contrast!=0)fx.add(new Contrast(p.contrast/100f));
            if(p.saturation!=0)fx.add(new HslAdjustment.Builder().adjustSaturation(p.saturation).build());
            if(p.mirror||p.rotation!=0)fx.add(new ScaleAndRotateTransformation.Builder()
                .setScale(p.mirror?-1:1,1).setRotationDegrees(-p.rotation).build());
            if(p.zoom>100){float r=100f/p.zoom;fx.add(new Crop(-r,r,-r,r));}
            fx.add(Presentation.createForWidthAndHeight(width,width*16/9,Presentation.LAYOUT_SCALE_TO_FIT));
            if(!p.caption.isEmpty())fx.add(title(p,width));
            EditedMediaItem.Builder item=new EditedMediaItem.Builder(media.build()).setEffects(new Effects(sound(p),fx));
            if(p.duration>0)item.setDurationUs(p.duration*1000);
            if(p.speed!=100)item.setSpeed(new SpeedProvider(){
                public float getSpeed(long timeUs){return p.speed/100f;}
                public long getNextSpeedChangeTimeUs(long timeUs){return C.TIME_UNSET;}
            });
            sequence.addItem(item.build());
        }
        if(cut.music==null)return new Composition.Builder(sequence.build()).build();
        EditedMediaItem.Builder track=new EditedMediaItem.Builder(MediaItem.fromUri(cut.music))
            .setRemoveVideo(true).setEffects(new Effects(gain(cut.musicVolume),Collections.emptyList()));
        if(cut.musicDuration>0)track.setDurationUs(cut.musicDuration*1000);
        EditedMediaItemSequence music=new EditedMediaItemSequence.Builder(Collections.singleton(C.TRACK_TYPE_AUDIO))
            .addItem(track.build()).setIsLooping(true).build();
        return new Composition.Builder(sequence.build(),music).build();
    }
}
