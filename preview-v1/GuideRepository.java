package net.streamnova.tv;

import android.content.Context;
import android.util.Xml;
import org.json.JSONArray;
import org.json.JSONObject;
import org.xmlpull.v1.XmlPullParser;
import java.io.*;
import java.net.HttpURLConnection;
import java.net.URL;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

/** Keeps a compressed parsed schedule between app launches; automatic refresh is due two hours after download. */
final class GuideRepository {
    private static final long REFRESH_MS = java.util.concurrent.TimeUnit.HOURS.toMillis(2);
    private static final String SNAPSHOT="streamnova-guide-parsed-v2.json.gz";
    private volatile Map<String,List<Models.Programme>> byId=Collections.emptyMap();
    private volatile Map<String,String> idByName=Collections.emptyMap();
    private volatile boolean ready=false;

    private final android.util.LruCache<String,GuideRepository> windows=new android.util.LruCache<>(8);
    void configure(PerformancePolicy policy){
        windows.resize(policy.windows);
        if(policy==PerformancePolicy.LIGHT)cancelWarm();
    }
    void trim(){cancelWarm();windows.evictAll();}
    GuideRepository cachedWindow(Context context,List<Models.Channel> channels,long start){
        return windows.get(windowKey(context,channels,start));
    }
    private volatile Thread warm;
    private String warming="";
    synchronized void cancelWarm(){
        if(warm!=null)warm.interrupt();
        warm=null;warming="";
    }
    synchronized void preload(Context ctx,List<Models.Channel> rows){
        if(rows.isEmpty()||!ready)return;
        Context app=ctx.getApplicationContext();
        Calendar date=Calendar.getInstance();date.add(Calendar.DAY_OF_MONTH,1);
        date.set(Calendar.HOUR_OF_DAY,8);date.set(Calendar.MINUTE,0);date.set(Calendar.SECOND,0);
        long start=date.getTimeInMillis()/PreviewGuide.HALF*PreviewGuide.HALF;
        String key=windowKey(app,rows,start);
        if(windows.get(key)!=null||key.equals(warming))return;
        cancelWarm();warming=key;
        warm=new Thread(()->{
            android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND);
            try{Thread.sleep(TvPerformance.current()==PerformancePolicy.LIGHT?4000:1800);window(app,rows,start,start+PreviewGuide.SPAN);}
            catch(Exception ignored){/* normal foreground lookup can retry */}
            finally{synchronized(GuideRepository.this){if(warm==Thread.currentThread()){warm=null;warming="";}}}
        },"Tomorrow guide");
        warm.start();
    }
    private String windowKey(Context context,List<Models.Channel> channels,long start){
        StringBuilder key=new StringBuilder().append(lastRefresh(context)).append('/').append(start/21600000L);
        for(Models.Channel ch:channels)key.append('/').append(ch.id);
        return key.toString();
    }
    private final Object windowLock=new Object();
    GuideRepository window(Context context,List<Models.Channel> channels,long start,long end)throws Exception{
        long interval=6*3600000L;
        long base=start/interval*interval;
        String name=windowKey(context,channels,start);
        GuideRepository cached=windows.get(name);
        if(cached!=null)return cached;
        if(Thread.currentThread()!=warm){
            synchronized(this){if(!name.equals(warming))cancelWarm();}
        }
        synchronized(windowLock){
        if(Thread.currentThread().isInterrupted())throw new InterruptedIOException();
        GuideRepository found=windows.get(name);
        if(found!=null)return found;
        GuideRepository slice=new GuideRepository();
        slice.readWindow(context,channels,base,base+interval+PreviewGuide.SPAN);
        if(!Thread.currentThread().isInterrupted())windows.put(name,slice);
        return slice;
        }
    }
    boolean hasSchedule(){return ready;}
    void clearMemory(){cancelWarm();windows.evictAll();ready=false;byId=Collections.emptyMap();idByName=Collections.emptyMap();}

    interface ProgressListener { void onProgress(int percent); }
    private static void progress(ProgressListener listener,int percent) {
        if(listener!=null)listener.onProgress(Math.max(0,Math.min(100,percent)));
    }

    private static final class CountingInput extends FilterInputStream {
        final long total;final ProgressListener listener;
        long readBytes=0;int lastPercent=34;
        CountingInput(InputStream source,long total,ProgressListener listener) {
            super(source);this.total=Math.max(1,total);this.listener=listener;
        }
        private void advance(int amount) {
            if(amount<=0)return;
            readBytes+=amount;
            int pct=35+(int)(60L*Math.min(total,readBytes)/total);
            if(pct>lastPercent){
                lastPercent=pct;
                progress(listener,pct);
            }
        }
        @Override public int read() throws IOException {
            int value=super.read();
            if(value!=-1)advance(1);
            return value;
        }
        @Override public int read(byte[] bytes,int start,int count) throws IOException {
            int length=super.read(bytes,start,count);
            if(length>0)advance(length);
            return length;
        }
    }

    private static final java.util.regex.Pattern QUALITY=java.util.regex.Pattern.compile("\\b(hd|fhd|sd|uhd|4k|hevc|vip)\\b");
    private static final java.util.regex.Pattern SYMBOLS=java.util.regex.Pattern.compile("[^a-z0-9+]");
    private static String norm(String s){
        return s==null?"":SYMBOLS.matcher(QUALITY.matcher(s.toLowerCase(Locale.US)).replaceAll("")).replaceAll("");
    }
    /** XMLTV repeats identical start/stop times across many stations. */
    private static final class Times{
        final android.util.LruCache<String,Long> recent=new android.util.LruCache<>(4096);
        final Map<String,SimpleDateFormat> formats=new HashMap<>();
        long parse(String raw){
            if(raw==null)return 0;
            Long cached=recent.get(raw);if(cached!=null)return cached;
            String value=raw.trim();int space=value.indexOf(' ');
            int digits=space<0?value.length():space;
            String pattern=digits==14?"yyyyMMddHHmmss":digits==12?"yyyyMMddHHmm":null;
            if(pattern==null)return 0;
            if(space>=0)pattern+=" Z";
            SimpleDateFormat fmt=formats.get(pattern);
            if(fmt==null){fmt=new SimpleDateFormat(pattern,Locale.US);fmt.setLenient(false);fmt.setTimeZone(TimeZone.getTimeZone("UTC"));formats.put(pattern,fmt);}
            java.text.ParsePosition pos=new java.text.ParsePosition(0);Date parsed=fmt.parse(value,pos);
            long time=parsed!=null&&pos.getIndex()==value.length()?parsed.getTime():0;recent.put(raw,time);return time;
        }
    }
    private static long ticks(){return android.os.SystemClock.elapsedRealtime();}
    private static void timing(String stage,long began){android.util.Log.i("StreamNovaGuide",stage+" ms="+(ticks()-began));}
    private File snapshot(Context c){return new File(c.getFilesDir(),SNAPSHOT);}
    long lastRefresh(Context c){return snapshot(c).lastModified();}
    boolean isFresh(Context c) {
        File f=snapshot(c);
        return f.isFile() && System.currentTimeMillis()-f.lastModified()<REFRESH_MS;
    }

    /** Called off the UI thread. Returns immediately if already restored. */
    boolean restore(Context context) {
        if(ready)return true;
        File file=snapshot(context);
        if(!file.isFile())return false;
        long began=ticks();
        try(android.util.JsonReader in=new android.util.JsonReader(new InputStreamReader(new GZIPInputStream(new BufferedInputStream(new FileInputStream(file))),"UTF-8"))){
            int version=0;Map<String,String> names=new HashMap<>();Map<String,List<Models.Programme>> shows=new HashMap<>();
            in.beginObject();
            while(in.hasNext()){
                String field=in.nextName();
                if(field.equals("version"))version=in.nextInt();
                else if(field.equals("names")){
                    in.beginObject();while(in.hasNext())names.put(in.nextName(),in.nextString());in.endObject();
                }else if(field.equals("shows")){
                    in.beginObject();while(in.hasNext()){
                        String id=in.nextName();List<Models.Programme> rows=new ArrayList<>();
                        in.beginArray();while(in.hasNext()){
                            in.beginArray();String title=in.nextString();long start=in.nextLong(),end=in.nextLong();
                            String desc=in.hasNext()?in.nextString():"";
                            String subtitle=in.hasNext()?in.nextString():"";
                            Models.Programme programme=new Models.Programme(title,start,end,desc,subtitle);
                            if(in.hasNext())programme.genre=in.nextString();
                            while(in.hasNext())in.skipValue();in.endArray();
                            rows.add(programme);
                        }in.endArray();shows.put(id,rows);
                    }in.endObject();
                }else in.skipValue();
            }in.endObject();
            if(version!=2)return false;
            timing("restore",began);
            byId=shows;idByName=names;ready=true;
            return true;
        }catch(Exception e){return false;}
    }

    private File guideFile(Context context,boolean force,ProgressListener listener) throws Exception {
        File target=new File(context.getCacheDir(),"streamnova-guide.xml.gz");
        if(!force && target.isFile() && target.length()>100 &&
            System.currentTimeMillis()-target.lastModified()<REFRESH_MS){progress(listener,35);return target;}
        HttpURLConnection conn=(HttpURLConnection)new URL(BuildConfig.EPG_URL).openConnection();
        conn.setConnectTimeout(15000);conn.setReadTimeout(90000);
        conn.setInstanceFollowRedirects(false);
        File tmp=new File(context.getCacheDir(),"streamnova-guide.part");
        try{
            if(conn.getResponseCode()!=200)throw new IOException("EPG download failed");
            int size=0,previous=-1;
            final long contentLength=conn.getContentLengthLong();
            try(InputStream in=new BufferedInputStream(conn.getInputStream());
                OutputStream out=new BufferedOutputStream(new FileOutputStream(tmp))){
                byte[] b=new byte[32768];int n;
                while((n=in.read(b))!=-1){
                    size+=n;
                    if(size>80*1024*1024)throw new IOException("Guide file exceeds limit");
                    out.write(b,0,n);
                    if(contentLength>0){
                        int percent=(int)Math.min(34,34L*size/contentLength);
                        if(percent!=previous){progress(listener,percent);previous=percent;}
                    }
                }
            }
            if(size<100)throw new IOException("Empty guide file");
            if(!tmp.renameTo(target))throw new IOException("Unable to replace guide file");
            progress(listener,35);
            return target;
        }catch(Exception ex){
            tmp.delete();
            if(target.isFile()&&target.length()>100){progress(listener,35);return target;}
            throw ex;
        }finally{conn.disconnect();}
    }

    void refresh(Context context,List<Models.Channel> channels,boolean force) throws Exception {
        refresh(context,channels,force,null);
    }

    void refresh(Context context,List<Models.Channel> channels,boolean force,
                 ProgressListener listener) throws Exception {
        progress(listener,0);
        boolean restored=restore(context);
        if(!force && restored && isFresh(context)){
            progress(listener,100);
            return;
        }
        long began=ticks();
        File xmlFile=guideFile(context,force,listener);timing("fetch or cache",began);began=ticks();
        long now=System.currentTimeMillis();
        Map<String,List<Models.Programme>> programmes=new HashMap<>();
        Map<String,String> names=new HashMap<>();
        parse(xmlFile,channels,now,now+16L*60*60*1000,listener,programmes,names);
        // Don't replace the working schedule until parsing has fully succeeded.
        progress(listener,98);
        trim();
        byId=programmes;idByName=names;ready=true;
        timing("match and parse",began);began=ticks();
        save(context,programmes,names);snapshot(context).setLastModified(xmlFile.lastModified());timing("save",began);
        progress(listener,100);
    }

    // Read distant dates for just the visible rows, without retaining days of data for every station.
    void readWindow(Context context,List<Models.Channel> channels,long start,long end) throws Exception {
        File file=new File(context.getCacheDir(),"streamnova-guide.xml.gz");
        Map<String,List<Models.Programme>> shows=new HashMap<>();
        Map<String,String> names=new HashMap<>();
        parse(file,channels,start,end,null,shows,names);
        byId=shows;
        idByName=names;
    }

    private void parse(File xmlFile,List<Models.Channel> channels,long now,long cutoff,
                       ProgressListener listener,Map<String,List<Models.Programme>> programmes,
                       Map<String,String> names) throws Exception {
        Times times=new Times();
        Set<String> wanted=new HashSet<>();
        Set<String> wantedNames=new HashSet<>();
        for(Models.Channel ch:channels){
            if(!ch.epgId.isEmpty())wanted.add(ch.epgId.toLowerCase(Locale.US));
            wantedNames.add(norm(ch.name));
        }


        try(InputStream counted=new CountingInput(
                new BufferedInputStream(new FileInputStream(xmlFile)),xmlFile.length(),listener);
            InputStream input=new GZIPInputStream(counted,65536)){
            XmlPullParser xml=Xml.newPullParser();
            xml.setInput(input,"UTF-8");
            while(xml.next()!=XmlPullParser.END_DOCUMENT){
                if(Thread.currentThread().isInterrupted())throw new InterruptedIOException();
                if(xml.getEventType()!=XmlPullParser.START_TAG)continue;
                if("channel".equals(xml.getName())){
                    String id=xml.getAttributeValue(null,"id");
                    boolean used=id!=null && wanted.contains(id.toLowerCase(Locale.US));
                    while(xml.next()!=XmlPullParser.END_DOCUMENT){
                        if(xml.getEventType()==XmlPullParser.START_TAG&&"display-name".equals(xml.getName())){
                            String label=norm(xml.nextText());
                            if(id!=null&&!label.isEmpty()&&(used||wantedNames.contains(label))){
                                names.put(label,id.toLowerCase(Locale.US));
                                used=true;
                            }
                        }else if(xml.getEventType()==XmlPullParser.END_TAG&&"channel".equals(xml.getName()))break;
                    }
                    if(used && id!=null)wanted.add(id.toLowerCase(Locale.US));
                }else if("programme".equals(xml.getName())){
                    String id=xml.getAttributeValue(null,"channel");
                    String key=id==null?"":id.toLowerCase(Locale.US);
                    boolean keep=wanted.contains(key);
                    long start=keep?times.parse(xml.getAttributeValue(null,"start")):0;
                    long end=keep?times.parse(xml.getAttributeValue(null,"stop")):0;
                    boolean inWindow=keep&&end>now&&start<cutoff&&start<end;
                    String title="",description="",subtitle="",genre="";
                    while(xml.next()!=XmlPullParser.END_DOCUMENT){
                        if(inWindow && xml.getEventType()==XmlPullParser.START_TAG&&"title".equals(xml.getName())){
                            title=xml.nextText();
                        }else if(inWindow && xml.getEventType()==XmlPullParser.START_TAG&&"sub-title".equals(xml.getName())){
                            String value=xml.nextText();if(subtitle.isEmpty())subtitle=value.substring(0,Math.min(160,value.length()));
                        }else if(inWindow && xml.getEventType()==XmlPullParser.START_TAG&&"category".equals(xml.getName())){
                            String value=xml.nextText();
                            if(genre.isEmpty())genre=value.substring(0,Math.min(48,value.length()));
                        }else if(inWindow && xml.getEventType()==XmlPullParser.START_TAG&&"desc".equals(xml.getName())){
                            String value=xml.nextText();description=value.substring(0,Math.min(420,value.length()));
                        }else if(xml.getEventType()==XmlPullParser.END_TAG&&"programme".equals(xml.getName()))break;
                    }
                    if(!inWindow||title.trim().isEmpty())continue;
                    List<Models.Programme> list=programmes.get(key);
                    if(list==null){list=new ArrayList<>();programmes.put(key,list);}
                    Models.Programme programme=new Models.Programme(title.trim(),start,end,description,subtitle);
                    programme.genre=genre;
                    list.add(programme);
                }
            }
        }
        for(List<Models.Programme> list:programmes.values())
            Collections.sort(list,(a,b)->Long.compare(a.start,b.start));
    }

    private void save(Context context,Map<String,List<Models.Programme>> shows,Map<String,String> names) throws Exception {
        File target=snapshot(context),tmp=new File(context.getFilesDir(),SNAPSHOT+".part");
        try(android.util.JsonWriter out=new android.util.JsonWriter(new BufferedWriter(new OutputStreamWriter(
                new GZIPOutputStream(new BufferedOutputStream(new FileOutputStream(tmp))),"UTF-8")))){
            out.beginObject().name("version").value(2).name("names").beginObject();
            for(Map.Entry<String,String> e:names.entrySet())out.name(e.getKey()).value(e.getValue());
            out.endObject().name("shows").beginObject();
            for(Map.Entry<String,List<Models.Programme>> e:shows.entrySet()){
                out.name(e.getKey()).beginArray();
                for(Models.Programme p:e.getValue()){
                    out.beginArray().value(p.title).value(p.start).value(p.end).value(p.description);
                    if(!p.subtitle.isEmpty() || !p.genre.isEmpty())out.value(p.subtitle);
                    if(!p.genre.isEmpty())out.value(p.genre);
                    out.endArray();
                }
                out.endArray();
            }out.endObject().endObject();
        }
        if(!tmp.renameTo(target))throw new IOException("Unable to save parsed guide");
    }

    List<Models.Programme> forChannel(Models.Channel channel){
        String id=channel.epgId.toLowerCase(Locale.US);
        List<Models.Programme> found=byId.get(id);
        if(found!=null)return found;
        if(idByName.isEmpty())return null;
        String matched=idByName.get(norm(channel.name));
        return matched==null?null:byId.get(matched);
    }

    private Models.Programme airing(Models.Channel channel){
        List<Models.Programme> shows=forChannel(channel);
        if(shows!=null){
            long now=System.currentTimeMillis();
            for(Models.Programme p:shows)if(p.start<=now&&p.end>now)return p;
        }
        return null;
    }
    String nowText(Models.Channel channel){
        Models.Programme p=airing(channel);
        return p==null?"Schedule unavailable":p.title;
    }
    String liveListing(Models.Channel channel){
        Models.Programme p=airing(channel);
        return p==null?"Schedule unavailable":SportsListing.label(p.title,p.subtitle,p.description);
    }
    String nextText(Models.Channel channel){
        List<Models.Programme> shows=forChannel(channel);
        if(shows!=null){
            long now=System.currentTimeMillis();
            for(Models.Programme p:shows)if(p.start>now)return p.title;
        }
        return "";
    }
}
