package net.streamnova.tv;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.*;

/** A single, temporary file on one local interface. No filesystem routing. */
final class LocalTransfer implements Closeable {
    final String address,path,filename,url;
    private final ServerSocket listener;
    private final File source;
    private volatile Socket current;
    private volatile boolean closed;
    private final Timer timer=new Timer(true);
    interface Result { void finish(boolean sent); }
    private final Result result;
    LocalTransfer(InetAddress local,File data,String name,Result result)throws IOException{
        if(!(local instanceof Inet4Address)||(!local.isSiteLocalAddress()&&!local.isLoopbackAddress())
            ||!name.matches("StreamNova-[a-z]+\\.txt"))throw new IOException();
        this.result=result;source=data;filename=name;
        byte[] bytes=new byte[18];new SecureRandom().nextBytes(bytes);
        StringBuilder secret=new StringBuilder("/");
        for(byte b:bytes)secret.append(Integer.toHexString((b&255)+256).substring(1));
        path=secret.toString();
        listener=new ServerSocket(0,5,local);
        address=local.getHostAddress()+":"+listener.getLocalPort();
        url="http://"+address+path;
    }
    void start(long ms){
        timer.schedule(new TimerTask(){public void run(){finish(false);}},ms);
        new Thread(()->{
            while(!closed){
                try(Socket socket=listener.accept()){
                    current=socket;if(closed)return;
                    socket.setSoTimeout(3500);
                    InetAddress peer=socket.getInetAddress();
                    if((peer.isSiteLocalAddress()||peer.isLoopbackAddress())&&serve(socket)){
                        finish(true);return;
                    }
                }catch(IOException ignored){if(listener.isClosed())return;}
                finally{current=null;}
            }
        },"TV file transfer").start();
    }
    private synchronized void finish(boolean sent){
        if(closed)return;
        closed=true;timer.cancel();
        try{listener.close();}catch(IOException ignored){}
        Socket socket=current;
        if(socket!=null)try{socket.close();}catch(IOException ignored){}
        source.delete();result.finish(sent);
    }
    public void close(){finish(false);}
    private static void write(OutputStream out,String s)throws IOException{
        out.write(s.getBytes(StandardCharsets.UTF_8));
    }
    private boolean serve(Socket socket)throws IOException{
        InputStream in=new BufferedInputStream(socket.getInputStream());
        StringBuilder request=new StringBuilder();
        int tail=0;
        while(tail!=0x0d0a0d0a){
            int b=in.read();if(b<0||request.length()>=8192)return false;
            request.append((char)b);tail=(tail<<8)|b;
        }
        String[] lines=request.toString().split("\r\n");
        if(lines.length<2)return false;
        String[] start=lines[0].split(" ");
        boolean host=false,post=start.length==3&&start[0].equals("POST");
        for(int i=1;i<lines.length;i++){
            String header=lines[i].toLowerCase(Locale.ROOT);
            if(header.startsWith("host:")){
                if(host||!header.substring(5).trim().equals(address))return false;
                host=true;
            }
            if(header.startsWith("origin:")&&!header.substring(7).trim().equals("http://"+address))return false;
            if(header.startsWith("transfer-encoding:")||
                header.startsWith("content-length:")&&!header.substring(15).trim().equals("0"))return false;
        }
        OutputStream out=new BufferedOutputStream(socket.getOutputStream());
        if(!host||start.length!=3||!start[1].equals(path)||( !post&&!start[0].equals("GET")&&!start[0].equals("HEAD"))){
            write(out,"HTTP/1.1 404 Not Found\r\nConnection: close\r\nContent-Length: 0\r\n\r\n");out.flush();return false;
        }
        write(out,"HTTP/1.1 200 OK\r\nCache-Control: no-store\r\nConnection: close\r\nReferrer-Policy: no-referrer\r\nX-Content-Type-Options: nosniff\r\n");
        if(!post){
            String kind=filename.contains("catalogue")?"catalogue":"diagnostics";
            String html="<!doctype html><meta name=viewport content='width=device-width,initial-scale=1'><title>StreamNova TV</title>"
                +"<style>body{background:#101014;color:#fafafa;font:18px system-ui;margin:12vh auto;padding:24px;max-width:410px}b{color:#ff5268}p{color:#ccc;line-height:1.5}button{background:#fff;color:#141418;border:none;width:100%;padding:17px;border-radius:16px;font:bold 17px system-ui}</style>"
                +"<b>StreamNova TV</b><h1>Your "+kind+"</h1><p>Keep the QR code open on your TV until the download finishes.</p>"
                +"<form method=post><button>Download "+kind+"</button></form><p>On iPhone, open Files → Downloads and attach "+filename+" in ChatGPT.</p>";
            write(out,"Content-Type: text/html; charset=utf-8\r\nContent-Security-Policy: default-src 'none'; style-src 'unsafe-inline'; form-action 'self'; frame-ancestors 'none'\r\nContent-Length: "+html.getBytes(StandardCharsets.UTF_8).length+"\r\n\r\n");
            if(!start[0].equals("HEAD"))write(out,html);out.flush();return false;
        }
        write(out,"Content-Type: application/octet-stream\r\nContent-Disposition: attachment; filename=\""+filename+"\"\r\nContent-Length: "+source.length()+"\r\n\r\n");
        try(InputStream file=new FileInputStream(source)){
            byte[] buffer=new byte[16384];int n;
            while((n=file.read(buffer))!=-1)out.write(buffer,0,n);
        }
        out.flush();return true;
    }
}
