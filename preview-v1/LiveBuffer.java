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
    private final Listener listener;
    private final long durationLimit,byteLimit;
    private final Thread worker;
    private final ArrayDeque<Segment> history=new ArrayDeque<>();
    private volatile boolean closed;
    private volatile HttpURLConnection active;
    private long next=-1,bytes,duration,firstClock,discontinuities;
    static final int LIVE_MS=9500;
    private int target=1;
    // Start with a short cushion of already-published media. Hand off after
    // ONE download and continue reading sequentially while the player starts.
    static int startIndex(long[] lengths){
        int first=lengths.length;
        long ahead=0;
        while(first>0&&ahead<LIVE_MS&&lengths.length-first<6){
            if(ahead>0&&lengths[first-1]+ahead>16000)break;
            ahead+=lengths[--first];
        }
        return first;
    }
    private static final class Segment {
        long seq,ms,size;boolean cut;URL url;File file;
    }
    LiveBuffer(File dir,URL source,int minutes,Listener listener){
        this.dir=dir;this.source=source;this.listener=listener;
        durationLimit=minutes*60000L;byteLimit=512*MIB;
        worker=new Thread(this,"Live recording");
    }
    void start(){worker.start();}
    void close(){closed=true;worker.interrupt();}
    private HttpURLConnection open(URL url)throws IOException{
        for(int i=0;i<6;i++){
            if(closed)throw new InterruptedIOException();
            if(!url.getProtocol().equals("http")&&!url.getProtocol().equals("https"))throw new IOException();
            HttpURLConnection c=(HttpURLConnection)url.openConnection();active=c;
            c.setInstanceFollowRedirects(false);c.setConnectTimeout(6500);c.setReadTimeout(6500);
            c.setUseCaches(false);
            int status=c.getResponseCode();
            if(status==200)return c;
            String location=c.getHeaderField("Location");c.disconnect();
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
        HttpURLConnection c=open(url);URL base=c.getURL();String text;
        try(InputStream in=c.getInputStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){
            transfer(in,out,MIB);text=out.toString("UTF-8");
        }finally{c.disconnect();}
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
    private void save(Segment s)throws IOException{
        s.file=new File(dir,s.seq+".ts");
        if(dir.getUsableSpace()<RESERVE+32*MIB)throw new IOException();
        HttpURLConnection c=open(s.url);
        try(InputStream in=c.getInputStream();OutputStream out=new BufferedOutputStream(new FileOutputStream(s.file))){
            int expected=c.getContentLength();
            transfer(in,out,32*MIB);
            out.flush();
            if(expected>0&&c.getContentEncoding()==null&&s.file.length()!=expected)throw new EOFException();
        }finally{c.disconnect();}
        s.size=s.file.length();s.url=null;
        history.add(s);bytes+=s.size;duration+=s.ms;target=Math.max(target,(int)((s.ms+999)/1000));
        List<File> expired=new ArrayList<>();
        while(history.size()>1&&(duration-history.peek().ms>=durationLimit||bytes>byteLimit)){
            Segment old=history.remove();duration-=old.ms;bytes-=old.size;firstClock+=old.ms;
            if(old.cut)discontinuities++;expired.add(old.file);
        }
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
        for(File old:expired)old.delete();
        if(next<0)listener.ready(playlist,firstClock);
        next=s.seq+1;
    }
    public void run(){
        try{
            if(!dir.mkdirs())throw new IOException();
            media=source;long last=System.nanoTime();
            while(!closed){
                List<Segment> segments;
                try{segments=poll(media,0);}
                catch(IOException ex){
                    if(next<0||closed)throw ex;
                    Thread.sleep(250);segments=poll(media,0);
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
                for(int i=first;i<segments.size();i++)if(segments.get(i).seq>=next){
                    Segment s=segments.get(i);
                    try{save(s);}
                    catch(IOException ex){
                        if(closed||s.url==null)throw ex;
                        Thread.sleep(180);save(s);
                    }
                    last=System.nanoTime();
                }
                if(System.nanoTime()-last>Math.max(25L,target*4L)*1000000000L)throw new IOException();
                Thread.sleep(Math.max(450,Math.min(1700,target*300)));
            }
        }catch(Exception ex){if(!closed)listener.unavailable();}
        finally{if(active!=null)active.disconnect();File[] files=dir.listFiles();if(files!=null)for(File f:files)f.delete();dir.delete();}
    }
}
