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
        if(dt<=0 || dt>.08f){reset();return;}
        float yaw=-(upY*y+upZ*z),pitch=-x;
        float rate=(float)Math.hypot(yaw,pitch);
        // Smooth small corrections more than deliberate sweeps.
        float blend=dt/(dt+.032f/(1+rate*12));
        fx+=blend*(yaw-fx);fy+=blend*(pitch-fy);
        float velocity=(float)Math.hypot(fx,fy);
        if(rate<.012f || velocity<=.012f){reset();return;}
        float gain=780+1300*Math.min(1,velocity/.95f);
        float scale=gain*dt*sensitivity*(1-.012f/velocity);
        dx=scale*fx;dy=scale*fy;
    }
}
