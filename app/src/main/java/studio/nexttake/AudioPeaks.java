package studio.nexttake;

import android.content.Context;
import android.media.*;
import android.net.Uri;
import java.nio.*;
import java.util.Arrays;

/** Decode once per source into 20 ms peak bins, without keeping the PCM in memory. */
final class AudioPeaks {
    static byte[] read(Context context,Uri uri,long duration) throws Exception {
        MediaExtractor source=new MediaExtractor();
        MediaCodec decoder=null;
        try{
            source.setDataSource(context,uri,null);
            MediaFormat format=null;
            for(int i=0;i<source.getTrackCount();i++){
                MediaFormat track=source.getTrackFormat(i);
                if(track.getString(MediaFormat.KEY_MIME).startsWith("audio/")){
                    source.selectTrack(i);format=track;break;
                }
            }
            if(format==null)return new byte[0];
            decoder=MediaCodec.createDecoderByType(format.getString(MediaFormat.KEY_MIME));
            decoder.configure(format,null,null,0);decoder.start();
            MediaCodec.BufferInfo info=new MediaCodec.BufferInfo();
            byte[] bins=new byte[(int)Math.min(4320000,(duration+19)/20)];
            boolean inputDone=false;
            int filled=0,stalls=0;
            while(!Thread.currentThread().isInterrupted() && stalls++<500){
                if(!inputDone){
                    int idx=decoder.dequeueInputBuffer(5000);
                    if(idx>=0){
                        int size=source.readSampleData(decoder.getInputBuffer(idx),0);
                        if(size<0){
                            decoder.queueInputBuffer(idx,0,0,0,MediaCodec.BUFFER_FLAG_END_OF_STREAM);
                            inputDone=true;
                        }else{
                            decoder.queueInputBuffer(idx,0,size,source.getSampleTime(),0);
                            source.advance();
                        }
                    }
                }
                int out=decoder.dequeueOutputBuffer(info,10000);
                if(out==MediaCodec.INFO_OUTPUT_FORMAT_CHANGED)format=decoder.getOutputFormat();
                if(out<0)continue;
                stalls=0;
                if(info.size>0){
                    ByteBuffer data=decoder.getOutputBuffer(out).order(ByteOrder.nativeOrder());
                    int encoding=format.getInteger(MediaFormat.KEY_PCM_ENCODING,AudioFormat.ENCODING_PCM_16BIT);
                    if(encoding!=AudioFormat.ENCODING_PCM_16BIT && encoding!=AudioFormat.ENCODING_PCM_FLOAT)return new byte[0];
                    filled=Math.max(filled,accumulate(data,info.presentationTimeUs,format.getInteger(MediaFormat.KEY_SAMPLE_RATE),
                        format.getInteger(MediaFormat.KEY_CHANNEL_COUNT),encoding==AudioFormat.ENCODING_PCM_FLOAT,bins));
                }
                decoder.releaseOutputBuffer(out,false);
                if((info.flags&MediaCodec.BUFFER_FLAG_END_OF_STREAM)!=0)return Arrays.copyOf(bins,filled);
            }
            return new byte[0];
        }finally{
            if(decoder!=null)decoder.release();
            source.release();
        }
    }
    static int accumulate(ByteBuffer data,long pts,int rate,int channels,boolean floating,byte[] bins){
        int frames=data.remaining()/((floating?4:2)*channels),filled=0;
        for(int f=0;f<frames;f++){
            int bin=(int)((pts+f*1000000L/rate)/20000);
            if(bin>=bins.length)break;
            int peak=0;
            for(int ch=0;ch<channels;ch++){
                int sample=floating?(int)(Math.abs(data.getFloat())*255):Math.abs((int)data.getShort())>>7;
                peak=Math.max(peak,sample);
            }
            if(bin<0)continue;
            bins[bin]=(byte)Math.min(255,Math.max(peak,bins[bin]&255));
            filled=bin+1;
        }
        return filled;
    }
}
