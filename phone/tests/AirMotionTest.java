package com.tvcontrol.remote;

public class AirMotionTest {
    public static void main(String[] args){
        AirMotion m=new AirMotion();
        for(int angle=0;angle<=90;angle+=15){
            float y=(float)Math.sin(Math.toRadians(angle)),z=(float)Math.cos(Math.toRadians(angle));
            m.gravity(9.81f*y,9.81f*z);
            m.reset();
            m.sample(0,-y,-z,.02f,1);
            if(m.dx<30||m.dy!=0)throw new AssertionError("Right "+angle);
            m.sample(.005f,.004f,.006f,.02f,1);
            if(m.dx!=0||m.dy!=0)throw new AssertionError("Drift");
            m.sample(1,0,0,.02f,1);
            if(m.dy>=0||m.dx!=0)throw new AssertionError("Up");
            m.sample(0,1,1,.2f,1);
            if(m.dx!=0||m.dy!=0)throw new AssertionError("Gap");
        }
        m.gravity(0,9.81f);
        float slow=pan(m,.016f,100,1),normal=pan(m,.35f,100,1),fast=pan(m,1,100,1);
        if(slow<4||normal<610||normal>665||fast<=normal)throw new AssertionError("Response curve");
        if(Math.abs(normal-pan(m,.35f,50,1))>8)throw new AssertionError("Sampling dependence");
        if(Math.abs(2*normal-pan(m,.35f,100,2))>1)throw new AssertionError("Speed slider");
        m.sample(0,0,.006f,.01f,1);
        if(m.dx!=0||m.dy!=0)throw new AssertionError("Gliding after stop");
        m.sample(Float.NaN,0,0,.01f,1);
        if(m.dx!=0||m.dy!=0)throw new AssertionError("Invalid sensor reading");
        System.out.printf("PASS orientations, stops, sensitivity, gaps. One-second pans: %.1f, %.1f, %.1f px%n",slow,normal,fast);
    }
    static float pan(AirMotion m,float speed,int hz,float sensitivity){
        m.reset();float distance=0;
        for(int i=0;i<hz;i++){
            m.sample(0,0,-speed,1f/hz,sensitivity);
            distance+=m.dx;
        }
        return distance;
    }
}
