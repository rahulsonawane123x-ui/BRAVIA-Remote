package com.tvcontrol.remote;

public final class SonyInfraredTest {
    public static void main(String[] args){
        verify(false,0x750);
        verify(true,0xA90);
        System.out.println("PASS SIRC power-on and toggle, three 45 ms frames at 40 kHz");
    }
    private static void verify(boolean toggle,int expected){
        int[] pulse=SonyInfrared.power(toggle);
        if(pulse.length!=78||SonyInfrared.HZ!=40000)throw new AssertionError();
        for(int i=0;i<78;i+=26){
            if(pulse[i]!=2400||pulse[i+1]!=600)throw new AssertionError("header");
            int duration=3000,word=0;
            for(int n=i+2;n<i+26;n+=2){
                if(pulse[n]!=600&&pulse[n]!=1200)throw new AssertionError("mark");
                if(n<i+24&&pulse[n+1]!=600)throw new AssertionError("space");
                word=(word<<1)|(pulse[n]==1200?1:0);
                duration+=pulse[n]+pulse[n+1];
            }
            if(word!=expected||duration!=45000)throw new AssertionError("word or duration");
        }
    }
}
