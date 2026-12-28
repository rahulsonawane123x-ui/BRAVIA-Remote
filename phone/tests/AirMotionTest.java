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
        System.out.println("PASS seven orientations, pitch, drift and delayed samples");
    }
}
