package io.wotori.family;

import android.media.*;
import android.os.SystemClock;
import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;

/** Center-crop our own H.264 recordings on device. Preserve rotation and copy the AAC track. */
final class SquareNote {
    static File encode(File source,File cache) throws Exception {
        File dest=File.createTempFile("circle-",".mp4",cache);
        try{
            new SquareNote().convert(source,dest);
            return dest;
        }catch(Exception ex){dest.delete();throw ex;}
    }

    private MediaCodec decoder,encoder;
    private MediaMuxer mux;
    private int videoTrack=-1,audioTrack;
    private final MediaExtractor video=new MediaExtractor(),audio=new MediaExtractor();

    private static MediaFormat select(MediaExtractor extractor,File f,String mime) throws IOException {
        extractor.setDataSource(f.getPath());
        for(int i=0;i<extractor.getTrackCount();i++){
            MediaFormat format=extractor.getTrackFormat(i);
            if(mime.equals(format.getString(MediaFormat.KEY_MIME))){
                extractor.selectTrack(i);
                return format;
            }
        }
        throw new IOException();
    }

    private void convert(File source,File dest) throws Exception {
        try{
            String avc=MediaFormat.MIMETYPE_VIDEO_AVC;
            MediaFormat input=select(video,source,avc);
            MediaFormat sound=select(audio,source,MediaFormat.MIMETYPE_AUDIO_AAC);
            int side=Math.min(input.getInteger(MediaFormat.KEY_WIDTH),input.getInteger(MediaFormat.KEY_HEIGHT))/16*16;
            if(side<16 || side>1280)throw new IOException();
            int color=MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible;
            MediaFormat output=MediaFormat.createVideoFormat(avc,side,side);
            output.setInteger(MediaFormat.KEY_COLOR_FORMAT,color);
            output.setInteger(MediaFormat.KEY_FRAME_RATE,30);
            output.setInteger(MediaFormat.KEY_I_FRAME_INTERVAL,1);
            output.setInteger(MediaFormat.KEY_BIT_RATE,1100000);
            encoder=MediaCodec.createEncoderByType(avc);
            encoder.configure(output,null,null,MediaCodec.CONFIGURE_FLAG_ENCODE);
            encoder.start();
            input.setInteger(MediaFormat.KEY_COLOR_FORMAT,color);
            decoder=MediaCodec.createDecoderByType(avc);
            decoder.configure(input,null,null,0);
            decoder.start();
            mux=new MediaMuxer(dest.getPath(),MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
            mux.setOrientationHint(input.getInteger(MediaFormat.KEY_ROTATION,0));
            audioTrack=mux.addTrack(sound);
            transcode(side);
            ByteBuffer packet=ByteBuffer.allocate(65536);
            MediaCodec.BufferInfo info=new MediaCodec.BufferInfo();
            while(audio.getSampleTime()>=0){
                int bytes=audio.readSampleData(packet,0);
                if(bytes<0)break;
                info.set(0,bytes,audio.getSampleTime(),MediaCodec.BUFFER_FLAG_KEY_FRAME);
                mux.writeSampleData(audioTrack,packet,info);
                packet.clear();
                audio.advance();
            }
            mux.stop();
        }finally{
            video.release();audio.release();
            if(decoder!=null)decoder.release();
            if(encoder!=null)encoder.release();
            if(mux!=null)mux.release();
        }
    }

    private void transcode(int side) throws IOException {
        MediaCodec.BufferInfo decoded=new MediaCodec.BufferInfo(),encoded=new MediaCodec.BufferInfo();
        boolean inputDone=false,end=false;
        int pending=-1;
        long deadline=SystemClock.elapsedRealtime()+60000;
        int eos=MediaCodec.BUFFER_FLAG_END_OF_STREAM;
        byte[] row=new byte[side];
        while(true){
            if(Thread.currentThread().isInterrupted() || SystemClock.elapsedRealtime()>deadline)throw new IOException();
            if(!inputDone){
                int slot=decoder.dequeueInputBuffer(0);
                if(slot>=0){
                    int bytes=video.readSampleData(decoder.getInputBuffer(slot),0);
                    inputDone=bytes<0;
                    decoder.queueInputBuffer(slot,0,inputDone?0:bytes,inputDone?0:video.getSampleTime(),inputDone?eos:0);
                    if(!inputDone)video.advance();
                }
            }
            if(!end){
                if(pending<0)pending=decoder.dequeueOutputBuffer(decoded,1000);
                if(pending>=0){
                    int slot=encoder.dequeueInputBuffer(0);
                    if(slot>=0){
                        end=(decoded.flags&eos)!=0;
                        int length=0;
                        if(decoded.size>0){
                            Image src=decoder.getOutputImage(pending),dst=encoder.getInputImage(slot);
                            if(src==null || dst==null)throw new IOException();
                            crop(src,dst,side,row);
                            length=side*side*3/2;
                        }
                        encoder.queueInputBuffer(slot,0,length,decoded.presentationTimeUs,end?eos:0);
                        decoder.releaseOutputBuffer(pending,false);
                        pending=-1;
                    }
                }
            }
            int slot=encoder.dequeueOutputBuffer(encoded,1000);
            if(slot==MediaCodec.INFO_OUTPUT_FORMAT_CHANGED){
                videoTrack=mux.addTrack(encoder.getOutputFormat());
                mux.start();
            }else if(slot>=0){
                if(encoded.size>0 && (encoded.flags&MediaCodec.BUFFER_FLAG_CODEC_CONFIG)==0)
                    mux.writeSampleData(videoTrack,encoder.getOutputBuffer(slot),encoded);
                encoder.releaseOutputBuffer(slot,false);
                if((encoded.flags&eos)!=0)return;
            }
        }
    }

    private static void crop(Image src,Image dst,int side,byte[] row){
        android.graphics.Rect rect=src.getCropRect();
        int left=(rect.left+(rect.width()-side)/2)&~1;
        int top=(rect.top+(rect.height()-side)/2)&~1;
        Image.Plane[] in=src.getPlanes(),out=dst.getPlanes();
        for(int k=0;k<3;k++){
            int scale=k==0?1:2,n=side/scale;
            int si=in[k].getPixelStride(),so=out[k].getPixelStride();
            ByteBuffer from=in[k].getBuffer(),to=out[k].getBuffer();
            for(int y=0;y<n;y++){
                int start=(top/scale+y)*in[k].getRowStride()+left/scale*si;
                int target=y*out[k].getRowStride();
                if(si==1 && so==1){
                    from.position(start);from.get(row,0,n);
                    to.position(target);to.put(row,0,n);
                }else{
                    for(int x=0;x<n;x++)to.put(target+x*so,from.get(start+x*si));
                }
            }
        }
    }
}
