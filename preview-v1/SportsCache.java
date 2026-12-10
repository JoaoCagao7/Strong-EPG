package net.streamnova.tv;

import android.content.Context;
import android.util.AtomicFile;
import java.io.*;
import java.util.*;
import java.util.zip.*;

/** Derived schedule in app-private storage. Bind every feed to the current lineup on restore. */
final class SportsCache {
    private final AtomicFile file;
    private final long fingerprint;
    private final Set<String> hidden;
    private final Models.Lineup lineup;
    SportsCache(Context context,String account,Models.Lineup lineup,Set<String> hidden){
        file=new AtomicFile(new File(context.getCacheDir(),"sports-events-v1-"+account));
        this.lineup=lineup;this.hidden=hidden;
        long hash=1;
        for(Models.Channel c:lineup.channels){
            hash=31*hash+c.id.hashCode();hash=31*hash+c.categoryId.hashCode();
            hash=31*hash+c.epgId.hashCode();hash=31*hash+c.name.hashCode();
        }
        for(Models.Category c:lineup.categories)hash=31*hash+c.name.hashCode();
        fingerprint=hash;
    }
    private static int count(DataInputStream in,int max)throws IOException{
        int n=in.readInt();
        if(n<0||n>max)throw new IOException("Invalid cache size");
        return n;
    }
    SportPage.Index read(){
        try(DataInputStream in=new DataInputStream(new BufferedInputStream(new GZIPInputStream(file.openRead())))){
            if(in.readInt()!=3||in.readLong()!=fingerprint)return null;
            long age=System.currentTimeMillis()-in.readLong();
            if(age<0||age>86400000L)return null;
            Set<String> previous=new HashSet<>();
            for(int n=count(in,100000);n>0;n--)previous.add(in.readUTF());
            if(!hidden.equals(previous))return null;
            SportPage.Index index=new SportPage.Index();
            Map<String,Models.Channel> allowed=new HashMap<>();
            for(Models.Channel ch:lineup.channels)if(!hidden.contains(ch.categoryId))allowed.put(ch.id,ch);
            for(Models.Category cat:lineup.categories)index.category.put(cat.id,cat.name);
            Set<Models.Channel> used=new HashSet<>();
            long now=System.currentTimeMillis();
            for(int n=count(in,200000);n>0;n--){
                if(Thread.currentThread().isInterrupted())return null;
                SportPage.Event e=new SportPage.Event(in.readUTF(),in.readLong(),in.readLong());
                for(int j=count(in,32);j>0;j--)e.leagues.add(in.readUTF());
                for(int j=count(in,32);j>0;j--)e.sports.add(SportPage.Sport.valueOf(in.readUTF()));
                for(int j=count(in,100000);j>0;j--){
                    Models.Channel ch=allowed.get(in.readUTF());
                    if(ch!=null)e.feeds.add(ch);
                }
                if(e.end>now&&!e.feeds.isEmpty()){index.events.add(e);used.addAll(e.feeds);}
            }
            for(Models.Channel ch:lineup.channels){
                if(hidden.contains(ch.categoryId))continue;
                boolean pt=index.isPortugueseChannel(ch);
                if(pt)index.portugueseChannels.add(ch);
                if(pt||used.contains(ch))index.channels.add(ch);
            }
            return index;
        }catch(IOException|IllegalArgumentException ignored){return null;}
    }
    void write(SportPage.Index index){
        FileOutputStream raw=null;
        try{
            raw=file.startWrite();
            try(GZIPOutputStream zip=new GZIPOutputStream(raw);DataOutputStream out=new DataOutputStream(new BufferedOutputStream(zip))){
                out.writeInt(3);out.writeLong(fingerprint);out.writeLong(System.currentTimeMillis());
                out.writeInt(hidden.size());for(String id:hidden)out.writeUTF(id);
                out.writeInt(index.events.size());
                for(SportPage.Event e:index.events){
                    if(Thread.currentThread().isInterrupted())throw new InterruptedIOException();
                    out.writeUTF(e.raw);out.writeLong(e.start);out.writeLong(e.end);
                    out.writeInt(e.leagues.size());for(String league:e.leagues)out.writeUTF(league);
                    out.writeInt(e.sports.size());for(SportPage.Sport sport:e.sports)out.writeUTF(sport.name());
                    out.writeInt(e.feeds.size());for(Models.Channel ch:e.feeds)out.writeUTF(ch.id);
                }
                out.flush();zip.finish();file.finishWrite(raw);
            }
        }catch(IOException ex){if(raw!=null)file.failWrite(raw);}
    }
}
