package com.tvcontrol.remote;

import android.hardware.*;
import android.os.*;

final class Tilt implements SensorEventListener {
    private final SensorManager manager;
    private final Sensor sensor,gravity;
    private final AirMotion motion=new AirMotion();
    private final TvRemote tv;
    private final Link link;
    boolean cursor;
    float speed=1f;
    private long last,previousStep;
    private float x,y;
    private boolean active;
    Tilt(MainActivity a,TvRemote remote){
        link=a.link;tv=remote;manager=a.getSystemService(SensorManager.class);
        Sensor g=manager.getDefaultSensor(Sensor.TYPE_GRAVITY);
        gravity=g!=null?g:manager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
        sensor=manager.getDefaultSensor(Sensor.TYPE_GYROSCOPE);
    }
    boolean available(){return sensor!=null;}
    void hold(boolean enable){
        manager.unregisterListener(this);
        motion.reset();last=previousStep=0;x=y=0;
        // Request unbatched 100 Hz while pointing. Always integrate the real sensor timestamps.
        active=enable && sensor!=null && manager.registerListener(this,sensor,cursor?10_000:SensorManager.SENSOR_DELAY_GAME,0);
        if(active&&gravity!=null)manager.registerListener(this,gravity,SensorManager.SENSOR_DELAY_GAME);
    }
    @Override public void onSensorChanged(SensorEvent e){
        if(!active)return;
        if(e.sensor==gravity){motion.gravity(e.values[1],e.values[2]);return;}
        long before=last;last=e.timestamp;
        if(before==0)return;
        float dt=(last-before)*1e-9f;
        motion.sample(e.values[0],e.values[1],e.values[2],dt,speed);
        if(cursor){if(motion.dx!=0||motion.dy!=0)link.move(motion.dx,motion.dy);return;}
        x=.97f*x+motion.dx/1500;y=.97f*y+motion.dy/1500;
        if(Math.max(Math.abs(x),Math.abs(y))>.115 && last-previousStep>155000000L){
            tv.key(Math.abs(x)>Math.abs(y)?(x>0?22:21):(y>0?20:19),3);
            previousStep=last;x=y=0;
        }
    }
    @Override public void onAccuracyChanged(Sensor sensor,int accuracy){}
}
