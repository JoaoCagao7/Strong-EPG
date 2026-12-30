package net.streamnova.tv;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.*;

/** One sequential HLS reader. The player reads only the atomically published local playlist. */
final class LiveBuffer implements Runnable {
    interface Listener {void ready(File playlist,long windowStart);void unavailable();}
    private static final long MIB=1024L*1024, RESERVE=128*MIB;
    private final File dir;
    private final URL source;
    private final ProviderRoute route;
    private final Listener listener;
    private final long durationLimit,byteLimit;
    // Published together. The UI never walks the writer's queue or touches disk.
    static final class Saved {
        final long first,end,bytes;
        Saved(long first,long end,long bytes){this.first=first;this.end=end;this.bytes=bytes;}
    }
    private volatile Saved saved;
    private volatile boolean lowSpace;
    private long completed=-1;
    Saved saved(){return closed||failed?null:saved;}
    boolean lowSpace(){return lowSpace;}
    private void snapshot(){saved=new Saved(firstClock,completed,bytes);}
    private final Thread worker;
    private final ArrayDeque<Segment> history=new ArrayDeque<>();
    private final Map<String,Segment> planned=new HashMap<>();
    private volatile boolean closed,failed;
    private volatile HttpURLConnection active;
    private long next=-1,bytes,firstClock,discontinuities;
    static final int LIVE_MS=24000;
    private int target=1;
    // Round up to whole segments. With 10–15 s segments the old 16 s cap
    // left one segment and no margin for a delayed playlist refresh.
    private static final int MAX_WINDOW_MS=32000;
    static int startIndex(long[] lengths){
        int first=lengths.length;
        long ahead=0;
        while(first>0&&ahead<LIVE_MS&&lengths.length-first<12){
            if(ahead>0&&lengths[first-1]+ahead>MAX_WINDOW_MS)break;
            ahead+=lengths[--first];
        }
        return first;
    }
    private static final class Segment {
        long seq,ms,size;boolean cut,finished;URL url;File file;
    }
    LiveBuffer(File dir,URL source,int minutes,ProviderRoute route,Listener listener){
        this.route=route;
        this.dir=dir;this.source=source;this.listener=listener;
        durationLimit=minutes*60000L;byteLimit=512*MIB;
        worker=new Thread(this,"Live recording");
    }
    void start(){worker.start();}
    synchronized void close(){
        if(closed)return;
        closed=true;notifyAll();worker.interrupt();
        HttpURLConnection inFlight=active;
        if(inFlight!=null&&worker.isAlive()){
            // Free the previous channel connection without blocking the remote's key handler.
            new Thread(inFlight::disconnect,"Close live stream").start();
        }
    }
    boolean owns(File file){return dir.equals(file.getParentFile())&&file.getName().endsWith(".ts");}

    final class Cursor implements Closeable {
        private final Segment segment;
        private RandomAccessFile input;
        private long position;
        Cursor(Segment segment,long position){this.segment=segment;this.position=position;}
        int read(byte[] data,int offset,int count)throws IOException{
            int available;
            synchronized(LiveBuffer.this){
                while(!closed&&!failed&&!segment.finished&&segment.size<=position){
                    try{LiveBuffer.this.wait();}catch(InterruptedException ex){
                        Thread.currentThread().interrupt();throw new InterruptedIOException();
                    }
                }
                if(closed||failed)throw new InterruptedIOException();
                if(position>=segment.size)return -1;
                available=(int)Math.min(count,segment.size-position);
                if(input==null){input=new RandomAccessFile(segment.file,"r");input.seek(position);}
            }
            int n=input.read(data,offset,available);
            if(n<=0)throw new EOFException();
            position+=n;return n;
        }
        public void close()throws IOException{if(input!=null)input.close();}
    }
    synchronized Cursor cursor(File file,long position)throws IOException{
        Segment s=planned.get(file.getName());
        if(closed||failed||s==null||!owns(file))throw new FileNotFoundException();
        return new Cursor(s,position);
    }
    private HttpURLConnection open(URL url)throws IOException{
        for(int i=0;i<6;i++){
            if(closed)throw new InterruptedIOException();
            if(!url.getProtocol().equals("http")&&!url.getProtocol().equals("https"))throw new IOException();
            HttpURLConnection c=(HttpURLConnection)url.openConnection();active=c;
            c.setInstanceFollowRedirects(false);c.setConnectTimeout(6500);c.setReadTimeout(next<0?6500:14000);
            c.setUseCaches(false);
            int status;
            try{status=c.getResponseCode();}catch(IOException ex){c.disconnect();throw ex;}
            if(status==200)return c;
            String location=c.getHeaderField("Location");c.disconnect();
            if(ProviderRoute.gateway(status))throw new ProviderRoute.GatewayFailure(status);
            if(status<300||status>=400||location==null)throw new IOException();
            url=new URL(url,location);
        }
        throw new IOException();
    }
    private void transfer(InputStream in,OutputStream out,long limit)throws IOException{
        byte[] block=new byte[32768];long count=0;
        for(int n;(n=in.read(block))!=-1;){
            count+=n;if(closed||count>limit)throw new IOException();
            out.write(block,0,n);
        }
        if(count==0)throw new EOFException();
    }
    private List<Segment> poll(URL url,int depth)throws IOException{
        HttpURLConnection c;
        if(next<0 && depth==0 && ProviderRoute.mediaEntry(url.toString())){
            c=route.open(url.toString(),true,address->{
                URL selected=new URL(address);
                HttpURLConnection connection=open(selected);
                media=selected;
                return connection;
            });
        }else c=open(url);
        URL base=c.getURL();String text;
        try(InputStream in=c.getInputStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){
            transfer(in,out,MIB);text=out.toString("UTF-8");
        }finally{c.disconnect();active=null;}
        if(!text.trim().startsWith("#EXTM3U")||depth>2)throw new IOException();
        if(text.contains("#EXT-X-MEDIA:")||text.contains("#EXT-X-MAP:")||text.contains("#EXT-X-BYTERANGE:")||
           text.contains("#EXT-X-KEY:")||text.contains("#EXT-X-GAP")||text.contains("#EXT-X-ENDLIST"))throw new IOException();
        long seq=0,ms=0;boolean cut=false,variant=false;
        List<Segment> found=new ArrayList<>();
        for(String raw:text.split("\n")){
            String line=raw.trim();
            if(line.startsWith("#EXT-X-STREAM-INF:"))variant=true;
            else if(line.startsWith("#EXT-X-MEDIA-SEQUENCE:"))seq=Long.parseLong(line.substring(line.indexOf(':')+1));
            else if(line.equals("#EXT-X-DISCONTINUITY"))cut=true;
            else if(line.startsWith("#EXTINF:"))ms=Math.round(1000*Double.parseDouble(line.substring(8).split(",",2)[0]));
            else if(!line.isEmpty()&&!line.startsWith("#")){
                if(variant){media=new URL(base,line);return poll(media,depth+1);}
                if(ms<=0||ms>180000)throw new IOException();
                Segment s=new Segment();s.seq=seq++;s.ms=ms;s.cut=cut;s.url=new URL(base,line);found.add(s);cut=false;ms=0;
            }
        }
        if(found.isEmpty())throw new IOException();return found;
    }
    private URL media;
    private void checkStorage()throws IOException{
        if(dir.getUsableSpace()<RESERVE+32*MIB){lowSpace=true;throw new IOException("Storage reserve");}
    }
    private void save(Segment s)throws IOException{
        checkStorage();
        HttpURLConnection c=open(s.url);
        try(InputStream in=c.getInputStream()){
            int expected=c.getContentLength();
            if(expected>32*MIB)throw new IOException();
            long incoming=expected>0&&c.getContentEncoding()==null?expected:32*MIB;
            if(bytes+incoming>byteLimit){
                List<File> expired=prune(incoming);
                if(!expired.isEmpty())publish(expired);
                if(bytes+incoming>byteLimit)throw new IOException();
            }
            try(FileOutputStream out=new FileOutputStream(s.file)){
                byte[] block=new byte[32768];
                for(int n;(n=in.read(block))!=-1;){
                    if(closed||s.size+n>incoming)throw new IOException();
                    out.write(block,0,n);
                    synchronized(this){s.size+=n;notifyAll();}
                }
            }
            if(s.size==0||(expected>0&&c.getContentEncoding()==null&&s.size!=expected))throw new EOFException();
        }finally{c.disconnect();active=null;}
        synchronized(this){s.finished=true;s.url=null;notifyAll();}
        bytes+=s.size;
        completed=(completed<0?firstClock:completed)+s.ms;
        // Announce a new end only after its matching oldest segment has rolled off disk.
        List<File> expired=prune(0);
        if(expired.isEmpty())snapshot();else publish(expired);
    }
    private void schedule(Segment s){
        s.file=new File(dir,s.seq+".ts");history.add(s);
        synchronized(this){planned.put(s.file.getName(),s);}
        target=Math.max(target,(int)((s.ms+999)/1000));
    }
    private List<File> prune(long incoming){
        List<File> expired=new ArrayList<>();
        while(history.size()>1&&history.peek().finished&&(completed-firstClock-history.peek().ms>=durationLimit||bytes+incoming>byteLimit)){
            Segment old=history.remove();bytes-=old.size;firstClock+=old.ms;
            synchronized(this){planned.remove(old.file.getName());}
            if(old.cut)discontinuities++;expired.add(old.file);
        }
        return expired;
    }
    private File publish(List<File> expired)throws IOException{
        File tmp=new File(dir,"new.m3u8"),playlist=new File(dir,"live.m3u8");
        try(Writer out=new OutputStreamWriter(new FileOutputStream(tmp),StandardCharsets.UTF_8)){
            out.write("#EXTM3U\n#EXT-X-VERSION:3\n#EXT-X-TARGETDURATION:"+target+"\n#EXT-X-MEDIA-SEQUENCE:"+history.peek().seq+"\n#EXT-X-DISCONTINUITY-SEQUENCE:"+discontinuities+"\n");
            SimpleDateFormat fmt=new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",Locale.US);fmt.setTimeZone(TimeZone.getTimeZone("UTC"));
            out.write("#EXT-X-PROGRAM-DATE-TIME:"+fmt.format(new Date(firstClock))+"\n");
            for(Segment seg:history){
                if(seg.cut)out.write("#EXT-X-DISCONTINUITY\n");
                out.write("#EXTINF:"+(seg.ms/1000.0)+",\n"+seg.file.getName()+"\n");
            }
        }
        if(!tmp.renameTo(playlist))throw new IOException();
        for(File old:expired)if(!old.delete()&&old.exists())throw new IOException("Cannot release rewind storage");
        if(!expired.isEmpty())snapshot();
        return playlist;
    }
    // Snapshot before any session creates a directory. Never sweep a newly tuned channel.
    private static boolean scanned;
    private static synchronized void cleanup(File parent){
        if(scanned||parent==null)return;
        scanned=true;
        File[] stale=parent.listFiles();
        if(stale==null||stale.length==0)return;
        Thread cleaner=new Thread(()->{
            for(File folder:stale){
                if(!folder.getName().matches("[0-9a-f-]{36}"))continue;
                File[] parts=folder.listFiles();
                if(parts!=null)for(File part:parts)part.delete();
                folder.delete();
            }
        },"Clean previous rewind sessions");
        cleaner.setPriority(Thread.MIN_PRIORITY);
        cleaner.start();
    }
    public void run(){
        try{
            cleanup(dir.getParentFile());
            if(closed)return;
            if(!dir.mkdirs())throw new IOException();
            checkStorage();
            media=source;long last=System.nanoTime();
            while(!closed){
                long pollStarted=System.nanoTime();
                List<Segment> segments;
                // A brief CDN miss must not tear down a healthy local window.
                // Never spend an extra retry budget on the initial format probe.
                for(int retry=0;;retry++){
                    try{segments=poll(media,0);break;}
                    catch(IOException ex){
                        if(next<0||closed||retry>=2||System.nanoTime()-pollStarted>2500000000L)throw ex;
                        Thread.sleep(retry==0?220:520);
                    }
                }
                if(next>=0&&(segments.get(0).seq>next||segments.get(segments.size()-1).seq+1<next))throw new IOException();
                int first=0;
                if(next<0){
                    long[] lengths=new long[segments.size()];
                    for(int i=0;i<lengths.length;i++)lengths[i]=segments.get(i).ms;
                    first=startIndex(lengths);
                    firstClock=System.currentTimeMillis();
                    for(int i=first;i<lengths.length;i++)firstClock-=lengths[i];
                }
                List<Segment> batch=new ArrayList<>();
                for(int i=first;i<segments.size();i++){
                    Segment s=segments.get(i);
                    if(s.seq<next)continue;
                    schedule(s);batch.add(s);
                }
                if(!batch.isEmpty()){
                    File playlist=publish(prune(0));
                    if(next<0)listener.ready(playlist,firstClock);
                    for(Segment s:batch){
                        long start=System.nanoTime();
                        for(int retry=0;;retry++){
                            try{save(s);break;}catch(IOException ex){
                                // Only retry before exposing bytes to the decoder.
                                if(lowSpace||closed||s.size>0||retry>=2||System.nanoTime()-start>2500000000L)throw ex;
                                Thread.sleep(retry==0?180:480);
                            }
                        }
                        next=s.seq+1;last=System.nanoTime();
                    }

                }
                if(System.nanoTime()-last>Math.max(25L,target*4L)*1000000000L)throw new IOException();
                // A slow download should not add another full poll interval.
                long interval=Math.max(450,Math.min(1700,target*300));
                long spent=(System.nanoTime()-pollStarted)/1000000L;
                Thread.sleep(Math.max(100L,interval-spent));
            }
        }catch(Exception ex){synchronized(this){failed=true;notifyAll();}if(!closed)listener.unavailable();}
        finally{if(active!=null)active.disconnect();File[] files=dir.listFiles();if(files!=null)for(File f:files)f.delete();dir.delete();}
    }
}
