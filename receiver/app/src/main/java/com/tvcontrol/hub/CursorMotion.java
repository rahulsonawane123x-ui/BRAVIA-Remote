package com.tvcontrol.hub;

/** Screen coordinates are local to the TV. Only the display thread updates this state. */
final class CursorMotion {
    static final int SIZE=28;
    private final float maxX,maxY;
    private float targetX,targetY;
    float x,y;

    CursorMotion(int width,int height){
        maxX=Math.max(0,width-SIZE);maxY=Math.max(0,height-SIZE);
        center();
    }
    void center(){targetX=maxX*.5f;targetY=maxY*.5f;finish();}
    void move(float dx,float dy){
        if(!Float.isFinite(dx)||!Float.isFinite(dy))return;
        targetX=Math.min(maxX,Math.max(0,targetX+dx));
        targetY=Math.min(maxY,Math.max(0,targetY+dy));
    }
    void finish(){x=targetX;y=targetY;}
    boolean frame(){
        // Absorb packet bursts without queuing historical positions or predicting past the target.
        x=advance(x,targetX);y=advance(y,targetY);
        return x!=targetX||y!=targetY;
    }
    private static float advance(float from,float to){
        float delta=to-from;
        if(Math.abs(delta)<1.4f)return to;
        // Never trail a fast sweep by more than 12 pixels.
        return to-Math.max(-12f,Math.min(12f,delta*.24f));
    }
}
