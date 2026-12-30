package com.tvcontrol.remote;

import java.io.Closeable;
import java.util.ArrayDeque;
import java.util.concurrent.TimeUnit;

/** Ordered, independently authenticated cursor traffic. One writer, one reply reader.
 * Keep only the accumulated displacement between button events, even on a slow link. */
final class PointerPipe {
    interface Connection extends Closeable {
        void send(String action,float x,float y) throws Exception;
        void receive() throws Exception;
    }
    interface Factory { Connection open() throws Exception; }
    private static final int WINDOW=12, MAX_PENDING=24;
    private static final long PERIOD=10_000_000L, KEEPALIVE=3_000_000_000L;
    private final Factory factory;
    private Session session;
    private long retryAfter;
    PointerPipe(Factory factory){this.factory=factory;}

    private static final class Event {
        final String action;
        long time;
        float x,y;
        Event(String action,long now){this.action=action;time=now;}
    }
    synchronized void move(float x,float y){
        if(!Float.isFinite(x)||!Float.isFinite(y)||(x==0&&y==0))return;
        submit("move",x,y);
    }
    synchronized void button(String action){submit(action,0,0);}
    private void submit(String action,float x,float y){
        if(session==null){
            if("hide".equals(action)||System.nanoTime()<retryAfter)return;
            session=new Session();
            new Thread(session,"Pointer sender").start();
        }
        ArrayDeque<Event> queue=session.pending;
        long now=System.nanoTime();
        Event event=queue.peekLast();
        if("center".equals(action)||"hide".equals(action)){
            if(event!=null&&"move".equals(event.action))queue.removeLast();
        }
        if(!"move".equals(action)||event==null||!"move".equals(event.action)){
            if(queue.size()>=MAX_PENDING){
                if(!"hide".equals(action))return;
                queue.clear();
            }
            queue.addLast(event=new Event(action,now));
        }
        event.x+=x;event.y+=y;event.time=now;
        notifyAll();
    }
    synchronized void reset(){
        // The sender closes its socket off the UI thread. Never replay clicks on reconnect.
        session=null;retryAfter=0;notifyAll();
    }
    private final class Session implements Runnable {
        final ArrayDeque<Event> pending=new ArrayDeque<>();
        int inFlight;
        boolean hidden;
        long nextMove,lastSend;
        private Event take() throws InterruptedException {
            synchronized(PointerPipe.this){
                while(session==this){
                    long now=System.nanoTime();
                    if(inFlight>=WINDOW){PointerPipe.this.wait();continue;}
                    Event e=pending.peekFirst();
                    if(e==null){
                        if(hidden&&inFlight==0){session=null;return null;}
                        long delay=KEEPALIVE-(now-lastSend);
                        if(delay>0){TimeUnit.NANOSECONDS.timedWait(PointerPipe.this,delay);continue;}
                        e=new Event("pointer_ping",now);
                    }else{
                        boolean move="move".equals(e.action);
                        if(move&&pending.size()==1&&now<nextMove){
                            TimeUnit.NANOSECONDS.timedWait(PointerPipe.this,nextMove-now);continue;
                        }
                        pending.removeFirst();
                        if(!"hide".equals(e.action)&&!"center".equals(e.action)&&now-e.time>500_000_000L){
                            if(pending.isEmpty()&&inFlight==0){session=null;return null;}
                            continue;
                        }
                        if(move)nextMove=now+PERIOD;
                        hidden="hide".equals(e.action);
                    }
                    inFlight++;lastSend=now;return e;
                }
                return null;
            }
        }
        private void read(Connection c){
            try{
                while(true){
                    c.receive();
                    synchronized(PointerPipe.this){
                        if(session!=this)return;
                        inFlight--;PointerPipe.this.notifyAll();
                    }
                }
            }catch(Exception closed){finish();}
        }
        private void finish(){
            synchronized(PointerPipe.this){
                if(session==this){
                    reset();
                    retryAfter=System.nanoTime()+200_000_000L;
                }
            }
        }
        @Override public void run(){
            try(Connection c=factory.open()){
                synchronized(PointerPipe.this){if(session!=this)return;}
                new Thread(()->read(c),"Pointer responses").start();
                for(Event e;(e=take())!=null;)c.send(e.action,e.x,e.y);
            }catch(Exception closed){
                // A new input starts a new stream without disturbing the remote or retrying a click.
            }finally{finish();}
        }
    }
}
