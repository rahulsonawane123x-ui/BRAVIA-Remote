package com.tvcontrol.remote;

/** Portrait phone. Project angular velocity onto the vertical axis for yaw. */
final class AirMotion {
    private float upY,upZ=1,fx,fy;
    float dx,dy;
    void gravity(float y,float z){
        float length=(float)Math.hypot(y,z);
        if(length<3)return;
        upY=y/length;upZ=z/length;
    }
    void reset(){fx=fy=dx=dy=0;}
    void sample(float x,float y,float z,float dt,float sensitivity){
        if(!(dt>0&&dt<=.08f)||!Float.isFinite(x+y+z+sensitivity)){reset();return;}
        float yaw=-(upY*y+upZ*z),pitch=-x;
        float rate=(float)Math.hypot(yaw,pitch);
        // Hysteresis keeps the pointer still at rest without losing small corrections.
        float threshold=(fx==0&&fy==0) ? .012f : .009f;
        if(rate<threshold){reset();return;}
        float blend=dt/(dt+.016f/(1+rate*10));
        fx+=blend*(yaw-fx);fy+=blend*(pitch-fy);
        float velocity=(float)Math.hypot(fx,fy);
        // Retain the filter state below threshold so a slow pan can build up.
        if(velocity<=.009f){dx=dy=0;return;}
        float gain=1200+1350*Math.min(1,velocity/.70f);
        float scale=gain*dt*Math.max(.35f,Math.min(2.5f,sensitivity))*(1-.009f/velocity);
        dx=scale*fx;dy=scale*fy;
    }
}
