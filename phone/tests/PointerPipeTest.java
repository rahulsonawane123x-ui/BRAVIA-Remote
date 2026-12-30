package com.tvcontrol.remote;

import java.io.IOException;
import java.util.*;
import java.util.concurrent.*;

/** A deterministic delayed transport. No network, phone identity or TV is needed. */
public final class PointerPipeTest {
    static final class Fake implements PointerPipe.Connection {
        final List<String> events=Collections.synchronizedList(new ArrayList<>());
        final Semaphore responses=new Semaphore(0);
        final CountDownLatch closed=new CountDownLatch(1);
        volatile float distance;
        public void send(String action,float x,float y){
            distance+=x;events.add(action);
        }
        public void receive()throws Exception{
            responses.acquire();
            if(closed.getCount()==0)throw new IOException();
        }
        public void close(){closed.countDown();responses.release();}
        void awaitCount(int count)throws Exception{
            long end=System.nanoTime()+TimeUnit.SECONDS.toNanos(2);
            while(events.size()<count&&System.nanoTime()<end)Thread.sleep(2);
            check(events.size()>=count,"Timed out: "+events);
        }
    }
    static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
    public static void main(String[] args)throws Exception{
        Fake first=new Fake(),second=new Fake();
        ArrayDeque<Fake> channels=new ArrayDeque<>(Arrays.asList(first,second));
        PointerPipe pipe=new PointerPipe(channels::remove);
        try{
            pipe.button("center");
            for(int i=1;i<12;i++){pipe.move(.25f,0);first.awaitCount(i+1);}
            // No replies yet. A synchronous client could send only one packet here.
            for(int i=0;i<500;i++)pipe.move(.125f,0);
            pipe.button("tap");pipe.button("hold_options");
            Thread.sleep(30);
            check(first.events.size()==12,"Backpressure limit");
            first.responses.release(15);
            first.awaitCount(15);
            check(first.events.subList(12,15).equals(Arrays.asList("move","tap","hold_options")),"Button order");
            check(first.distance==65.25f,"Lost motion "+first.distance);
            pipe.button("hide");first.awaitCount(16);first.responses.release();
            check(first.closed.await(1,TimeUnit.SECONDS),"Idle connection");
            pipe.button("center");second.awaitCount(1);
            pipe.reset();
            check(second.closed.await(1,TimeUnit.SECONDS),"Reset");
            check(second.events.equals(Collections.singletonList("center")),"Replayed events");
            System.out.println("PASS 12 packets before first reply, bounded backlog, 500 inputs combined, click order, clean reconnect");
        }finally{pipe.reset();first.close();second.close();}
    }
}
