package studio.nexttake;

import android.text.SpannableString;
import android.text.style.*;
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
    private static Effect title(Cut.Part p,int width){
        StringBuilder lines=new StringBuilder();
        int n=0;
        for(String word:p.caption.trim().split("\\s+")){
            if(n>0){
                if(n+1+word.length()>25){lines.append('\n');n=0;}
                else{lines.append(' ');n++;}
            }
            lines.append(word);n+=word.length();
        }
        SpannableString text=new SpannableString(lines);
        for(Object span:new Object[]{new AbsoluteSizeSpan(36),new StyleSpan(android.graphics.Typeface.BOLD),
            new ForegroundColorSpan(0xffffffff),new BackgroundColorSpan(0xb0000000),
            new AlignmentSpan.Standard(android.text.Layout.Alignment.ALIGN_CENTER)})
            text.setSpan(span,0,text.length(),android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        float scale=width/720f;
        return new OverlayEffect(Collections.singletonList(TextOverlay.createStaticTextOverlay(text,
            new StaticOverlaySettings.Builder().setBackgroundFrameAnchor(0,p.captionY/100f).setScale(scale,scale).build())));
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
            EditedMediaItem.Builder item=new EditedMediaItem.Builder(media.build()).setEffects(new Effects(gain(p.volume),fx));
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
