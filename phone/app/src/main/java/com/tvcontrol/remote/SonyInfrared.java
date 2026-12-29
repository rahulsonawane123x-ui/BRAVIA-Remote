package com.tvcontrol.remote;

/** Sony SIRC-12, TV address 1. Commands are sent least-significant bit first. */
final class SonyInfrared {
    static final int HZ=40000;
    static int[] power(boolean toggle){
        int code=(1<<7)|(toggle?21:46);
        int[] pulses=new int[3*26];
        for(int frame=0;frame<3;frame++){
            int i=26*frame;
            pulses[i++]=2400;
            pulses[i++]=600;
            int elapsed=3000;
            for(int bit=0;bit<12;bit++){
                int mark=(code&(1<<bit))==0?600:1200;
                pulses[i++]=mark;
                pulses[i++]=600;
                elapsed+=mark+600;
            }
            pulses[i-1]+=45000-elapsed;
        }
        return pulses;
    }
}
