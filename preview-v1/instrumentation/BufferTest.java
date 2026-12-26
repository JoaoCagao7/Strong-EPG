package net.streamnova.tv;
import com.sun.net.httpserver.HttpServer;
import java.io.*;
import java.net.*;
import java.nio.file.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
/** A deterministic ten-minute media window, without a ten-minute wall-clock wait. */
public final class BufferTest {
    private static void growingSegment()throws Exception{
        HttpServer server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
        CountDownLatch firstBytes=new CountDownLatch(1),finish=new CountDownLatch(1),ready=new CountDownLatch(1);
        AtomicInteger firstRequests=new AtomicInteger();
        server.createContext("/",e->{
            String path=e.getRequestURI().getPath();
            if(path.equals("/index")){
                byte[] body=("#EXTM3U\n#EXT-X-MEDIA-SEQUENCE:1\n#EXTINF:6,\n1.ts\n#EXTINF:6,\n2.ts\n").getBytes();
                e.sendResponseHeaders(200,body.length);try(OutputStream out=e.getResponseBody()){out.write(body);}return;
            }
            e.sendResponseHeaders(200,2);
            try(OutputStream out=e.getResponseBody()){
                out.write(42);out.flush();
                if(path.equals("/1.ts")){
                    firstRequests.incrementAndGet();firstBytes.countDown();
                    try{if(!finish.await(5,TimeUnit.SECONDS))throw new IOException();}catch(InterruptedException ex){throw new IOException(ex);}
                }
                out.write(11);
            }
        });
        server.start();File parent=Files.createTempDirectory("streaming-test").toFile(),dir=new File(parent,"session");
        LiveBuffer b=new LiveBuffer(dir,new URL("http://127.0.0.1:"+server.getAddress().getPort()+"/index"),10,new ProviderRoute(()->new ProviderRoute.Network(0,false)),
            new LiveBuffer.Listener(){public void ready(File p,long t){ready.countDown();}public void unavailable(){}});
        ExecutorService clients=Executors.newSingleThreadExecutor();
        try{
            b.start();
            if(!ready.await(3,TimeUnit.SECONDS)||!firstBytes.await(3,TimeUnit.SECONDS)||
                !Files.readString(new File(dir,"live.m3u8").toPath()).contains("2.ts"))throw new AssertionError("Initial window unavailable");
            try(LiveBuffer.Cursor cursor=b.cursor(new File(dir,"1.ts"),0)){
                byte[] block=new byte[8];
                Future<Integer> start=clients.submit(()->cursor.read(block,0,block.length));
                if(start.get(1,TimeUnit.SECONDS)!=1||block[0]!=42)throw new AssertionError("First byte waited for segment completion");
                finish.countDown();
                if(cursor.read(block,0,block.length)!=1||block[0]!=11||cursor.read(block,0,block.length)!=-1)
                    throw new AssertionError("Truncated stream");
            }
            if(firstRequests.get()!=1)throw new AssertionError("Duplicate upstream stream");
        }finally{finish.countDown();b.close();clients.shutdownNow();server.stop(0);parent.delete();}
    }
    public static void main(String[] args)throws Exception{
        growingSegment();
        if(LiveBuffer.startIndex(new long[]{4000,4000,4000,4000})!=0||
           LiveBuffer.startIndex(new long[]{6000,6000})!=0||
           LiveBuffer.startIndex(new long[]{10000,10000})!=0||
           LiveBuffer.startIndex(new long[]{10000,10000,10000,10000})!=1||
           LiveBuffer.startIndex(new long[]{12000,12000,12000})!=1||
           LiveBuffer.startIndex(new long[]{15000,15000,15000})!=1||
           LiveBuffer.startIndex(new long[]{17000,17000})!=1||
           LiveBuffer.startIndex(new long[]{6000,6000,6000,6000,6000})!=1||
           LiveBuffer.startIndex(new long[]{9000,11000,10000})!=0||
           LiveBuffer.startIndex(new long[]{3000})!=0)throw new AssertionError("Incorrect starting segment");
        AtomicInteger transientErrors=new AtomicInteger();
        AtomicInteger seq=new AtomicInteger(),requests=new AtomicInteger();
        HttpServer server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
        server.createContext("/",e->{
            String path=e.getRequestURI().getPath();byte[] data;
            if(path.equals("/index")){
                int n=seq.get();StringBuilder p=new StringBuilder("#EXTM3U\n#EXT-X-MEDIA-SEQUENCE:"+Math.max(0,n-12)+"\n");
                for(int i=Math.max(0,n-12);i<=n;i++)p.append("#EXTINF:60,\n/"+i+".ts\n");
                data=p.toString().getBytes();
            }else {
                if(path.equals("/4.ts")&&transientErrors.getAndIncrement()==0){e.sendResponseHeaders(503,-1);e.close();return;}
                if(path.equals("/6.ts"))try{Thread.sleep(450);}catch(InterruptedException ex){Thread.currentThread().interrupt();}
                requests.incrementAndGet();data=path.getBytes();
            }
            e.sendResponseHeaders(200,data.length);try(OutputStream out=e.getResponseBody()){out.write(data);}
        });
        server.start();File parent=Files.createTempDirectory("buffer-test").toFile(),dir=new File(parent,"session");
        CountDownLatch ready=new CountDownLatch(1);AtomicBoolean failed=new AtomicBoolean();
        LiveBuffer b=new LiveBuffer(dir,new URL("http://127.0.0.1:"+server.getAddress().getPort()+"/index"),10,new ProviderRoute(()->new ProviderRoute.Network(0,false)),new LiveBuffer.Listener(){
            public void ready(File p,long start){ready.countDown();}public void unavailable(){failed.set(true);}
        });
        try{
            b.start();if(!ready.await(5,TimeUnit.SECONDS))throw new AssertionError("No playable window");
            seq.set(12);File index=new File(dir,"live.m3u8");long end=System.nanoTime()+TimeUnit.SECONDS.toNanos(10);
            String s="";
            while(System.nanoTime()<end){s=Files.readString(index.toPath());if(s.contains("#EXT-X-MEDIA-SEQUENCE:3\n")&&requests.get()==13)break;Thread.sleep(25);}
            if(!s.contains("12.ts")||!s.contains("#EXT-X-MEDIA-SEQUENCE:3\n")||s.lines().filter(l->l.startsWith("#EXTINF:")).count()!=10||
                    requests.get()!=13||transientErrors.get()!=2||failed.get())throw new AssertionError("Incorrect rolling window or repeated download");
        }finally{b.close();server.stop(0);}
        for(int i=0;i<100&&dir.exists();i++)Thread.sleep(30);
        if(dir.exists())throw new AssertionError("Recording files retained");
        parent.delete();System.out.println("Ten-minute rolling media window, startup reserve, delayed segment, HTTP 503 recovery and cleanup passed.");
    }
}
