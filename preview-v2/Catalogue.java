package net.streamnova.tv;

import java.io.*;
import java.util.*;
import net.streamnova.tv.LibraryPage.Entry;
import net.streamnova.tv.LibraryPage.Metadata;

/** One cache per activity/account. Never serialize credentials or playback URLs. */
final class Catalogue {
    private static final long SNAPSHOT_LIMIT=48L*1024*1024;
    private static final long MAX_AGE=7L*24*60*60*1000;
    private static final long TTL=4L*60*60*1000;
    static final class Data {
        final List<Entry> titles;
        final List<Models.Category> groups;
        final Map<String,Entry> index;
        final long loaded;
        boolean fresh(){long age=System.currentTimeMillis()-loaded;return age>=0&&age<TTL;}
        Data(List<Entry> titles,List<Models.Category> groups,long loaded){
            this(titles,groups,loaded,false);
        }
        Data(List<Entry> titles,List<Models.Category> groups,long loaded,boolean classified){
            this.titles=titles;this.groups=groups;this.loaded=loaded;
            index=new HashMap<>(titles.size()*4/3+1);
            Map<String,Boolean> genres=new HashMap<>();
            Map<String,String> labels=new HashMap<>();
            for(Models.Category c:groups)labels.put(c.id,c.name);
            Set<String> unsafe=new HashSet<>();
            Map<String,Boolean> restricted=new HashMap<>();
            Map<String,String> qualities=new HashMap<>();
            for(Entry e:titles){
                e.catalogueYear=e.meta.year;
                index.put(e.id,e);
                String group=labels.get(e.category);
                if(group==null&&!e.category.isEmpty()){
                    group="Category "+e.category;
                    groups.add(new Models.Category(e.category,group));labels.put(e.category,group);
                }
                if(group!=null){
                    e.groupName=group;
                    if(e.quality.isEmpty()){
                        String quality=qualities.get(group);
                        if(quality==null){e.detectQuality(group);qualities.put(group,e.quality);}
                        else e.quality=quality;
                    }
                    if(!restricted.containsKey(group))restricted.put(group,Discovery.adult(group));
                }
                e.ultraHD|="4K UHD".equals(e.quality);
                e.hd|="HD".equals(e.quality)||"720p".equals(e.quality)||"1080p".equals(e.quality);
                // The current cache stores the fully evaluated safety flag, including
                // unsafe aliases. Older files must still run every classification rule.
                e.adult=e.meta.adult||Boolean.TRUE.equals(restricted.get(group));
                if(!classified&&!e.adult){
                    e.adult=Discovery.adult(e.name);
                    if(!e.adult&&!e.meta.genre.isEmpty()){
                        Boolean flag=genres.get(e.meta.genre);
                        if(flag==null){
                            flag=Discovery.adult(e.meta.genre);
                            if(genres.size()<512)genres.put(e.meta.genre,flag);
                        }
                        e.adult=flag;
                    }
                }
                e.unclassified=group==null||group.equals("Category "+e.category);
                if(e.adult)unsafe.add(e.id);
            }
            for(Entry e:titles)if(unsafe.contains(e.id))e.adult=true;
        }
    }
    private volatile java.lang.ref.SoftReference<Data> memory=new java.lang.ref.SoftReference<>(null);
    private final File file;
    private final boolean movie;
    Catalogue(File dir,String account,boolean movie){
        file=new File(dir,"catalogue-v151-"+account+(movie?"-m":"-s"));this.movie=movie;
    }
    private volatile boolean invalid;
    Data peek(){return invalid?null:memory.get();}
    void release(){memory.clear();}
    void clearDebugDisk(){if(BuildConfig.DEBUG)file.delete();}
    private final Object publish=new Object();
    void invalidate(){synchronized(publish){invalid=true;file.delete();memory.clear();}}
    private long nextWarm;
    // Called only on the serial background worker. Foreground opens can always retry.
    void warm(XtreamClient api,boolean compact)throws Exception{
        long clock=System.nanoTime();
        if(invalid||Thread.currentThread().isInterrupted()||(nextWarm!=0&&clock-nextWarm<0))return;
        nextWarm=clock+java.util.concurrent.TimeUnit.MINUTES.toNanos(5);
        Data current=peek();
        if(current!=null&&current.fresh())return;
        if(!movie&&compact){
            // Don't retain two catalogues on a stick. Only refresh an existing stale series snapshot.
            if(!file.exists()||System.currentTimeMillis()-file.lastModified()<TTL)return;
        }
        Runtime vm=Runtime.getRuntime();
        long free=vm.maxMemory()-(vm.totalMemory()-vm.freeMemory());
        if(free<Math.max(36L*1024*1024,Math.min(SNAPSHOT_LIMIT,file.length())*4L))return;
        load(api);
    }
    interface Ready {void accept(Data data);}
    synchronized Data saved(){
        if(invalid)return null;
        Data data=peek();
        if(data!=null)return data;
        if(!file.isFile())return null;
        if(file.length()>SNAPSHOT_LIMIT||System.currentTimeMillis()-file.lastModified()>MAX_AGE){
            file.delete();return null;
        }
        try{
            data=read();
            if(invalid)return null;
            memory=new java.lang.ref.SoftReference<>(data);
            return data;
        }catch(IOException|RuntimeException bad){file.delete();return null;}
    }
    Data load(XtreamClient api)throws Exception{return load(api,null);}
    // A joining browser gets the classified titles when the shared fetch finishes.
    // Only the owner persists the snapshot. Neither the network nor write holds the read lock.
    private java.util.concurrent.FutureTask<Data> pending;
    Data load(XtreamClient api,Ready ready)throws Exception{
        Data data=saved();
        if(data!=null&&data.fresh()){
            if(ready!=null)ready.accept(data);
            return data;
        }
        if(invalid||Thread.currentThread().isInterrupted())throw new InterruptedIOException();
        java.util.concurrent.FutureTask<Data> flight;
        boolean leader;
        synchronized(this){
            data=peek();
            boolean need=data==null||!data.fresh();
            leader=need&&pending==null;
            if(leader)pending=new java.util.concurrent.FutureTask<>(()->download(api));
            flight=need?pending:null;
        }
        if(flight!=null)try{
            if(leader)flight.run();
            data=flight.get();
        }catch(java.util.concurrent.ExecutionException failure){
            Throwable e=failure.getCause();
            if(e instanceof Exception)throw (Exception)e;
            throw new IOException(e);
        }finally{
            if(leader)synchronized(this){pending=null;}
        }
        if(invalid)throw new InterruptedIOException();
        if(ready!=null)ready.accept(data);
        if(leader&&data!=null&&!data.titles.isEmpty()&&!data.groups.isEmpty()){
            try{write(data);}catch(IOException ignored){}
        }
        return data;
    }
    private Data download(XtreamClient api)throws Exception{
        long now=System.currentTimeMillis();
        Data data=peek();
        List<Entry> list=api.catalog(movie);
        List<Models.Category> groups;
        try{groups=api.mediaGroups(movie);}catch(Exception unavailable){groups=new ArrayList<>();}
        if(groups.isEmpty()&&data!=null)throw new IOException("Missing refreshed categories");
        data=new Data(list,groups,now);
        if(invalid||Thread.currentThread().isInterrupted())throw new InterruptedIOException();
        if(list.isEmpty() && peek()!=null)throw new IOException("Empty catalogue refresh");
        boolean cacheable=!list.isEmpty()&&!groups.isEmpty();
        if(cacheable)synchronized(publish){
            if(invalid)throw new InterruptedIOException();
            memory=new java.lang.ref.SoftReference<>(data);
        }
        return data;
    }
    private static final class SnapshotOutput extends FileOutputStream {
        long remaining=SNAPSHOT_LIMIT;
        SnapshotOutput(File file)throws IOException{super(file);}
        @Override public void write(byte[] bytes,int offset,int count)throws IOException{
            if(count>remaining)throw new IOException("Snapshot budget exceeded");
            super.write(bytes,offset,count);remaining-=count;
        }
        @Override public void write(int b)throws IOException{
            if(remaining--<=0)throw new IOException("Snapshot budget exceeded");
            super.write(b);
        }
    }
    private void write(Data data)throws IOException{
        if(file.getParentFile().getUsableSpace()<SNAPSHOT_LIMIT+16L*1024*1024)return;
        File tmp=File.createTempFile("sn-vod",".tmp",file.getParentFile());
        try{
            try(DataOutputStream out=new DataOutputStream(new BufferedOutputStream(new SnapshotOutput(tmp),65536))){
                out.writeInt(data.groups.size());
                for(Models.Category c:data.groups){out.writeUTF(c.id);out.writeUTF(c.name);}
                out.writeInt(data.titles.size());
                for(Entry e:data.titles){
                    Metadata m=e.meta;
                    for(String v:new String[]{e.name,e.id,e.art,e.ext,e.summary,e.category,e.quality,m.year,m.genre,m.rating,m.duration,m.backdrop,m.trailer})
                        out.writeUTF(v==null?"":v);
                    out.writeLong(m.added);out.writeDouble(m.rank);out.writeDouble(m.popularity);out.writeBoolean(e.adult);
                }
                out.writeInt(CLASSIFIER_VERSION);
                // Optional tail keeps the old title rows and thumbnail offsets intact.
                if(!movie){
                    out.writeInt(IMDB_IDS);
                    for(Entry e:data.titles)out.writeUTF(e.meta.imdb);
                }
            }
            synchronized(publish){
                if(!invalid&&peek()==data)tmp.renameTo(file);
            }
        }finally{tmp.delete();}
    }
    // Recover pre-upgrade thumbnails from the current account's local catalogue
    // without fetching the playlist or instantiating thousands of title objects.
    Map<String,String> savedArt(Set<String> ids){
        Map<String,String> result=new HashMap<>();
        if(invalid||!file.isFile())return result;
        try(DataInputStream in=new DataInputStream(new BufferedInputStream(new FileInputStream(file),65536))){
            int groups=in.readInt();if(groups<1||groups>50000)return result;
            Set<String> restricted=new HashSet<>();
            while(groups-->0){String id=in.readUTF();if(Discovery.adult(in.readUTF()))restricted.add(id);}
            int count=in.readInt();if(count<1||count>500000)return result;
            while(count-->0&&!ids.isEmpty()&&!invalid){
                skipField(in);
                String id=in.readUTF();
                if(!ids.remove(id)){
                    for(int i=0;i<11;i++)skipField(in);
                    skipBytes(in,25);continue;
                }
                String poster=in.readUTF();skipField(in);skipField(in);String group=in.readUTF();
                for(int i=0;i<5;i++)skipField(in);
                String backdrop=in.readUTF();skipField(in);skipBytes(in,24);
                if(!in.readBoolean()&&!restricted.contains(group))
                    result.put(id,backdrop.startsWith("http")?backdrop:poster);
            }
        }catch(IOException|RuntimeException ignored){result.clear();}
        return result;
    }
    private static void skipField(DataInputStream in)throws IOException{skipBytes(in,in.readUnsignedShort());}
    private static void skipBytes(DataInputStream in,int length)throws IOException{
        if(in.skipBytes(length)!=length)throw new EOFException();
    }
    // Bump this marker whenever a content classification rule changes. A missing
    // or unknown footer triggers full reclassification without flushing old caches.
    private static final int IMDB_IDS=0x494d4442;
    private static final int CLASSIFIER_VERSION=0x534e1801;
    private static final class RowInput extends BufferedInputStream {
        private final DataInputStream data=new DataInputStream(this);
        private final Map<String,String> common=new HashMap<>();
        RowInput(File file)throws IOException{super(new FileInputStream(file),65536);}
        String field()throws IOException{
            // Most optional fields are empty. Bypass UTF allocation only when both
            // length bytes are buffered. DataInputStream handles all other cases.
            if(count-pos>=2&&buf[pos]==0&&buf[pos+1]==0){pos+=2;return "";}
            return data.readUTF();
        }
        String shared()throws IOException{
            String s=field();
            if(s.isEmpty())return "";
            String prior=common.get(s);
            if(prior!=null)return prior;
            if(common.size()<2048&&s.length()<=80)common.put(s,s);
            return s;
        }
    }
    private Data read()throws IOException{
        boolean classified=false;
        ArrayList<Entry> titles=new ArrayList<>();
        List<Models.Category> groups=new ArrayList<>();
        try(RowInput rows=new RowInput(file)){
            DataInputStream in=rows.data;
            int count=in.readInt();if(count<1||count>50000)throw new IOException();
            while(count-->0)groups.add(new Models.Category(in.readUTF(),in.readUTF()));
            count=in.readInt();if(count<1||count>500000)throw new IOException();
            titles.ensureCapacity(Math.min(count,65536));
            while(count-->0){
                Metadata m=new Metadata();
                Entry e=new Entry(rows.field(),rows.field(),movie?"Movie":"Series",rows.field(),rows.shared(),rows.field(),rows.shared(),m,rows.shared());
                m.year=rows.shared();m.genre=rows.shared();m.rating=rows.shared();m.duration=rows.shared();
                m.backdrop=rows.field();m.trailer=rows.field();m.added=in.readLong();
                m.rank=in.readDouble();m.popularity=in.readDouble();m.adult=in.readBoolean();
                titles.add(e);
            }
            try{
                classified=in.readInt()==CLASSIFIER_VERSION;
                if(!movie&&in.readInt()==IMDB_IDS)
                    for(Entry e:titles)e.meta.imdb=rows.field();
            }catch(EOFException legacy){/* Older catalogues may lack one or both markers. */}
        }
        return new Data(titles,groups,file.lastModified(),classified);
    }
}
