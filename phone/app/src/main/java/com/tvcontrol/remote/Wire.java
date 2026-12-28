package com.tvcontrol.remote;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Small length-delimited protobuf codec for the Android TV Remote Service v2 messages. */
final class Wire {
    static final int LIMIT=262144;
    private final ByteArrayOutputStream out=new ByteArrayOutputStream();
    private final Map<Integer,byte[]> fields=new HashMap<>();
    private final Map<Integer,Integer> numbers=new HashMap<>();
    private static void varint(OutputStream os,int value) throws IOException{
        while((value & ~127)!=0){os.write((value&127)|128);value>>>=7;}
        os.write(value);
    }
    private static int integer(InputStream input) throws IOException{
        int v=0;
        for(int i=0;i<10;i++){
            int b=input.read();if(b<0)throw new EOFException();
            if(i<5)v|=(b&127)<<(7*i);
            if((b&128)==0)return v;
        }
        throw new IOException("Invalid protobuf integer");
    }
    private static byte[] block(InputStream input,int n)throws IOException{
        if(n<0 || n>LIMIT)throw new IOException("Invalid message size");
        byte[] b=new byte[n];
        new DataInputStream(input).readFully(b);return b;
    }
    private Wire add(int n,int value,byte[] b){
        try{
            varint(out,(n<<3)|(b==null?0:2));
            varint(out,value);if(b!=null)out.write(b);
        }catch(IOException impossible){throw new AssertionError(impossible);}
        return this;
    }
    Wire put(int field,int value){return add(field,value,null);}
    Wire put(int field,byte[] b){return add(field,b.length,b);}
    Wire put(int field,String value){return put(field,value.getBytes(StandardCharsets.UTF_8));}
    Wire put(int field,Wire nested){return put(field,nested.out.toByteArray());}
    int num(int field){return numbers.getOrDefault(field,0);}
    boolean has(int field){return fields.containsKey(field);}
    byte[] bytes(int field){return fields.getOrDefault(field,new byte[0]);}
    String string(int field){return new String(bytes(field),StandardCharsets.UTF_8);}
    Wire child(int field)throws IOException{return decode(bytes(field));}
    void send(OutputStream socket)throws IOException{
        varint(socket,out.size());out.writeTo(socket);socket.flush();
    }
    static Wire read(InputStream input)throws IOException{return decode(block(input,integer(input)));}
    private static Wire decode(byte[] raw)throws IOException{
        ByteArrayInputStream input=new ByteArrayInputStream(raw);
        Wire w=new Wire();
        while(input.available()>0){
            int tag=integer(input),field=tag>>>3;
            if(field==0)throw new IOException("Missing field");
            switch(tag&7){
                case 0:w.numbers.put(field,integer(input));break;
                case 1:block(input,8);break;
                case 2:
                    int size=integer(input);
                    if(size>input.available())throw new EOFException();
                    w.fields.put(field,block(input,size));break;
                case 5:block(input,4);break;
                default:throw new IOException("Invalid wire type");
            }
        }
        return w;
    }
}
