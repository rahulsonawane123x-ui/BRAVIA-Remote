package com.tvcontrol.hub;

public final class CursorMotionTest {
    public static void main(String[] args){
        CursorMotion motion=new CursorMotion(1920,1080);
        check(motion.x==946&&motion.y==526,"Center");
        for(int i=0;i<10;i++)motion.move(.25f,.5f);
        settle(motion);
        check(motion.x==948.5f&&motion.y==531,"Fractional input");
        motion.move(200,-60);motion.frame();
        check(motion.x>=1136.5f&&motion.x<=1148.5f&&motion.y<=483,"Bounded lag");
        motion.move(-100,0);motion.finish();
        check(motion.x==1048.5f&&motion.y==471,"Select at final position");
        motion.move(5000,-5000);settle(motion);
        check(motion.x==1892&&motion.y==0,"Edges");
        motion.move(-3,4);settle(motion);
        check(motion.x==1889&&motion.y==4,"Reverse at edge");
        motion.move(Float.NaN,-2);motion.frame();
        check(motion.x==1889&&motion.y==4,"Invalid input");
        motion.center();check(!motion.frame()&&motion.x==946&&motion.y==526,"Reset");
        System.out.println("PASS cursor timing, bounds, subpixels, reversals and click alignment");
    }
    static void settle(CursorMotion m){
        for(int i=0;i<5;i++)if(!m.frame())return;
        throw new AssertionError("Pointer kept gliding");
    }
    static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
}
