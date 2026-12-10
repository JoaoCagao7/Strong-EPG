package net.streamnova.tv;

import java.io.*;
import java.util.*;
import net.streamnova.tv.LibraryPage.Entry;
import net.streamnova.tv.LibraryPage.Metadata;

/** One cache per activity/account. Never serialize credentials or playback URLs. */
final class Catalogue {
    private static final long TTL=4L*60*60*1000;
    static final class Data {
        final List<Entry> titles;
        final List<Models.Category> groups;
        final Map<String,Entry> index=new HashMap<>();
        long loaded;
        Data(List<Entry> titles,List<Models.Category> groups,long loaded){
            this.titles=titles;this.groups=groups;this.loaded=loaded;
            Map<String,String> labels=new HashMap<>();
            for(Models.Category c:groups)labels.put(c.id,c.name);
            Set<String> unsafe=new HashSet<>();
            for(Entry e:titles){
                e.catalogueYear=e.meta.year;
                index.put(e.id,e);
                String group=labels.get(e.category);
                if(group==null&&!e.category.isEmpty()){
                    group="Category "+e.category;
                    groups.add(new Models.Category(e.category,group));labels.put(e.category,group);
                }
                if(group!=null){e.groupName=group;if(e.quality.isEmpty())e.detectQuality(group);}
                e.ultraHD|="4K UHD".equals(e.quality);
                e.hd|="HD".equals(e.quality)||"720p".equals(e.quality)||"1080p".equals(e.quality);
                e.adult=e.meta.adult||Discovery.adult(e.name)||Discovery.adult(e.meta.genre)||Discovery.adult(group);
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
    void invalidate(){invalid=true;file.delete();memory.clear();}
    synchronized Data load(XtreamClient api)throws Exception{
        long now=System.currentTimeMillis();
        Data data=memory.get();
        if(data!=null&&now-data.loaded<TTL)return data;
        if(file.isFile()&&now-file.lastModified()<TTL){
            try{data=read();memory=new java.lang.ref.SoftReference<>(data);return data;}
            catch(IOException|RuntimeException bad){file.delete();}
        }
        List<Entry> list=api.catalog(movie);
        List<Models.Category> groups;
        try{groups=api.mediaGroups(movie);}catch(Exception unavailable){groups=new ArrayList<>();}
        data=new Data(list,groups,now);
        if(!invalid&&!list.isEmpty()&&!groups.isEmpty()){
            memory=new java.lang.ref.SoftReference<>(data);
            try{write(data);}catch(IOException ignored){}
        }
        return data;
    }
    private void write(Data data)throws IOException{
        File tmp=File.createTempFile("sn-vod",".tmp",file.getParentFile());
        try{
            try(DataOutputStream out=new DataOutputStream(new BufferedOutputStream(new FileOutputStream(tmp),65536))){
                out.writeInt(data.groups.size());
                for(Models.Category c:data.groups){out.writeUTF(c.id);out.writeUTF(c.name);}
                out.writeInt(data.titles.size());
                for(Entry e:data.titles){
                    Metadata m=e.meta;
                    for(String v:new String[]{e.name,e.id,e.art,e.ext,e.summary,e.category,e.quality,m.year,m.genre,m.rating,m.duration,m.backdrop,m.trailer})
                        out.writeUTF(v==null?"":v);
                    out.writeLong(m.added);out.writeDouble(m.rank);out.writeDouble(m.popularity);out.writeBoolean(e.adult);
                }
            }
            if(!invalid)tmp.renameTo(file);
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
    private Data read()throws IOException{
        List<Entry> titles=new ArrayList<>();
        List<Models.Category> groups=new ArrayList<>();
        try(DataInputStream in=new DataInputStream(new BufferedInputStream(new FileInputStream(file),65536))){
            int count=in.readInt();if(count<1||count>50000)throw new IOException();
            while(count-->0)groups.add(new Models.Category(in.readUTF(),in.readUTF()));
            count=in.readInt();if(count<1||count>500000)throw new IOException();
            while(count-->0){
                Entry e=new Entry(in.readUTF(),in.readUTF(),movie?"Movie":"Series",in.readUTF(),in.readUTF(),in.readUTF(),in.readUTF());
                e.quality=in.readUTF();Metadata m=e.meta;
                m.year=in.readUTF();m.genre=in.readUTF();m.rating=in.readUTF();m.duration=in.readUTF();
                m.backdrop=in.readUTF();m.trailer=in.readUTF();m.added=in.readLong();
                m.rank=in.readDouble();m.popularity=in.readDouble();m.adult=in.readBoolean();
                titles.add(e);
            }
        }
        return new Data(titles,groups,file.lastModified());
    }
}
