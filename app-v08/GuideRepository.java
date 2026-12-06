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

/** Keeps a compressed parsed schedule between app launches; refreshes at most every four hours. */
final class GuideRepository {
    private static final long REFRESH_MS=LineupCache.REFRESH_MS;
    private static final String SNAPSHOT="streamnova-guide-parsed-v2.json.gz";
    private volatile Map<String,List<Models.Programme>> byId=Collections.emptyMap();
    private volatile Map<String,String> idByName=Collections.emptyMap();
    private volatile boolean ready=false;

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

    private static String norm(String s) {
        if(s==null)return "";
        return s.toLowerCase(Locale.US).replaceAll("\\b(hd|fhd|sd|uhd|4k|hevc|vip)\\b","")
            .replaceAll("[^a-z0-9+]","");
    }

    private static long parseTime(String value) {
        if(value==null)return 0;
        for(String format:new String[]{"yyyyMMddHHmmss Z","yyyyMMddHHmm Z","yyyyMMddHHmmss","yyyyMMddHHmm"}) {
            try{
                SimpleDateFormat f=new SimpleDateFormat(format,Locale.US);
                f.setLenient(false);f.setTimeZone(TimeZone.getTimeZone("UTC"));
                return f.parse(value.trim()).getTime();
            }catch(Exception ignored){}
        }
        return 0;
    }

    private File snapshot(Context c){return new File(c.getFilesDir(),SNAPSHOT);}
    boolean isFresh(Context c) {
        File f=snapshot(c);
        return f.isFile() && System.currentTimeMillis()-f.lastModified()<REFRESH_MS;
    }

    /** Called off the UI thread. Returns immediately if already restored. */
    boolean restore(Context context) {
        if(ready)return true;
        File file=snapshot(context);
        if(!file.isFile())return false;
        try(GZIPInputStream in=new GZIPInputStream(new BufferedInputStream(new FileInputStream(file)));
            ByteArrayOutputStream output=new ByteArrayOutputStream()){
            int total=0,n;byte[] buffer=new byte[32768];
            while((n=in.read(buffer))!=-1){
                total+=n;if(total>70*1024*1024)return false;
                output.write(buffer,0,n);
            }
            JSONObject json=new JSONObject(output.toString("UTF-8"));
            if(json.optInt("version")!=2)return false;
            JSONObject rawNames=json.getJSONObject("names");
            Map<String,String> names=new HashMap<>();
            Iterator<String> ni=rawNames.keys();
            while(ni.hasNext()){
                String key=ni.next();
                names.put(key,rawNames.optString(key));
            }
            JSONObject rawShows=json.getJSONObject("shows");
            Map<String,List<Models.Programme>> shows=new HashMap<>();
            Iterator<String> ids=rawShows.keys();
            while(ids.hasNext()){
                String id=ids.next();
                JSONArray list=rawShows.optJSONArray(id);
                if(list==null)continue;
                List<Models.Programme> programmes=new ArrayList<>(list.length());
                for(int i=0;i<list.length();i++){
                    JSONArray p=list.optJSONArray(i);if(p==null||p.length()<3)continue;
                    programmes.add(new Models.Programme(p.optString(0),p.optLong(1),p.optLong(2)));
                }
                shows.put(id,programmes);
            }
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
            int size=0;
            final long contentLength=conn.getContentLengthLong();
            try(InputStream in=new BufferedInputStream(conn.getInputStream());
                OutputStream out=new BufferedOutputStream(new FileOutputStream(tmp))){
                byte[] b=new byte[32768];int n;
                while((n=in.read(b))!=-1){
                    size+=n;
                    if(size>80*1024*1024)throw new IOException("Guide file exceeds limit");
                    out.write(b,0,n);
                    if(contentLength>0)
                        progress(listener,(int)Math.min(34,34L*size/contentLength));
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
        if(!force && isFresh(context) && restore(context)){
            progress(listener,100);
            return;
        }
        File xmlFile=guideFile(context,force,listener);
        Set<String> wanted=new HashSet<>();
        Set<String> wantedNames=new HashSet<>();
        for(Models.Channel ch:channels){
            if(!ch.epgId.isEmpty())wanted.add(ch.epgId.toLowerCase(Locale.US));
            wantedNames.add(norm(ch.name));
        }
        Map<String,List<Models.Programme>> programmes=new HashMap<>();
        Map<String,String> names=new HashMap<>();
        long now=System.currentTimeMillis(),cutoff=now+16L*60*60*1000;
        try(InputStream counted=new CountingInput(
                new BufferedInputStream(new FileInputStream(xmlFile)),xmlFile.length(),listener);
            InputStream input=new GZIPInputStream(counted,65536)){
            XmlPullParser xml=Xml.newPullParser();
            xml.setInput(input,"UTF-8");
            while(xml.next()!=XmlPullParser.END_DOCUMENT){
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
                    long start=keep?parseTime(xml.getAttributeValue(null,"start")):0;
                    long end=keep?parseTime(xml.getAttributeValue(null,"stop")):0;
                    boolean inWindow=keep&&end>now&&start<cutoff&&start<end;
                    String title="";
                    while(xml.next()!=XmlPullParser.END_DOCUMENT){
                        if(inWindow && xml.getEventType()==XmlPullParser.START_TAG&&"title".equals(xml.getName())){
                            title=xml.nextText();
                        }else if(xml.getEventType()==XmlPullParser.END_TAG&&"programme".equals(xml.getName()))break;
                    }
                    if(!inWindow||title.trim().isEmpty())continue;
                    List<Models.Programme> list=programmes.get(key);
                    if(list==null){list=new ArrayList<>();programmes.put(key,list);}
                    list.add(new Models.Programme(title.trim(),start,end));
                }
            }
        }
        for(List<Models.Programme> list:programmes.values())
            Collections.sort(list,(a,b)->Long.compare(a.start,b.start));
        // Don't replace the working schedule until parsing has fully succeeded.
        progress(listener,98);
        byId=programmes;idByName=names;ready=true;
        save(context,programmes,names);
        progress(listener,100);
    }

    private void save(Context context,Map<String,List<Models.Programme>> shows,Map<String,String> names) throws Exception {
        JSONObject json=new JSONObject();
        json.put("version",2);json.put("names",new JSONObject(names));
        JSONObject all=new JSONObject();
        for(Map.Entry<String,List<Models.Programme>> entry:shows.entrySet()){
            JSONArray rows=new JSONArray();
            for(Models.Programme p:entry.getValue()){
                JSONArray item=new JSONArray();
                item.put(p.title);item.put(p.start);item.put(p.end);
                rows.put(item);
            }
            all.put(entry.getKey(),rows);
        }
        json.put("shows",all);
        File target=snapshot(context),tmp=new File(context.getFilesDir(),SNAPSHOT+".part");
        try(FileOutputStream file=new FileOutputStream(tmp);GZIPOutputStream zip=new GZIPOutputStream(file)){
            zip.write(json.toString().getBytes("UTF-8"));zip.finish();
        }
        if(!tmp.renameTo(target))throw new IOException("Unable to save parsed guide");
    }

    private List<Models.Programme> forChannel(Models.Channel channel){
        String id=channel.epgId.toLowerCase(Locale.US);
        List<Models.Programme> found=byId.get(id);
        if(found!=null)return found;
        String matched=idByName.get(norm(channel.name));
        return matched==null?null:byId.get(matched);
    }

    String nowText(Models.Channel channel){
        List<Models.Programme> shows=forChannel(channel);
        if(shows!=null){
            long now=System.currentTimeMillis();
            for(Models.Programme p:shows)if(p.start<=now&&p.end>now)return p.title;
        }
        return "Schedule unavailable";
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
