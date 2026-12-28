package com.tvcontrol.remote;

import android.hardware.*;
import android.os.*;

final class Tilt implements SensorEventListener {
    private final SensorManager manager;
    private final Sensor sensor;
    private final TvRemote tv;
    private final Link link;
    boolean cursor;
    float speed=1f;
    private long last,previousStep;
    private float x,y;
    private boolean active;
    Tilt(MainActivity a,TvRemote remote){
        link=a.link;tv=remote;manager=a.getSystemService(SensorManager.class);
        sensor=manager.getDefaultSensor(Sensor.TYPE_GYROSCOPE);
    }
    boolean available(){return sensor!=null;}
    void hold(boolean enable){
        manager.unregisterListener(this);
        last=previousStep=0;x=y=0;
        active=enable && sensor!=null && manager.registerListener(this,sensor,SensorManager.SENSOR_DELAY_GAME);
    }
    @Override public void onSensorChanged(SensorEvent e){
        if(!active)return;
        long before=last;last=e.timestamp;
        if(before==0)return;
        float dt=Math.min(.05f,(last-before)*1e-9f);
        if(cursor){link.move(-dt*e.values[1]*1500f*speed,-dt*e.values[0]*1500f*speed);return;}
        x=.97f*x-dt*e.values[1];y=.97f*y-dt*e.values[0];
        if(Math.max(Math.abs(x),Math.abs(y))>.115 && last-previousStep>155000000L){
            tv.key(Math.abs(x)>Math.abs(y)?(x>0?22:21):(y>0?20:19),3);
            previousStep=last;x=y=0;
        }
    }
    @Override public void onAccuracyChanged(Sensor sensor,int accuracy){}
}
