package com.tvcontrol.hub;

import android.media.*;
import android.media.projection.MediaProjection;

final class PlaybackAudio {
    private AudioRecord recorder;
    void start(MediaProjection grant){
        try {
            AudioPlaybackCaptureConfiguration config=new AudioPlaybackCaptureConfiguration.Builder(grant)
                .addMatchingUsage(AudioAttributes.USAGE_MEDIA)
                .addMatchingUsage(AudioAttributes.USAGE_GAME)
                .addMatchingUsage(AudioAttributes.USAGE_UNKNOWN).build();
            AudioFormat format=new AudioFormat.Builder().setSampleRate(16000)
                .setChannelMask(AudioFormat.CHANNEL_IN_MONO).setEncoding(AudioFormat.ENCODING_PCM_16BIT).build();
            recorder=new AudioRecord.Builder().setAudioPlaybackCaptureConfig(config)
                .setAudioFormat(format).setBufferSizeInBytes(Math.max(6400,AudioRecord.getMinBufferSize(16000,16,2))).build();
            recorder.startRecording();
        } catch(RuntimeException e){stop();}
    }
    boolean ready(){return recorder!=null&&recorder.getRecordingState()==AudioRecord.RECORDSTATE_RECORDING;}
    synchronized byte[] read(){
        if(!ready())return null;
        byte[] data=new byte[3200];
        int count=recorder.read(data,0,data.length);
        return count>0?java.util.Arrays.copyOf(data,count):null;
    }
    synchronized void stop(){
        if(recorder!=null){try{recorder.stop();}catch(RuntimeException ignored){}recorder.release();recorder=null;}
    }
}
