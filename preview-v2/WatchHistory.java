package net.streamnova.tv;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import java.util.Locale;

/** Positions belong to individual movies/episodes. Series recency belongs to the series. */
final class WatchHistory {
    final SharedPreferences store,settings;
    WatchHistory(Context context,String account){
        settings=context.getSharedPreferences("tv_settings",0);
        store=context.getSharedPreferences("watch_"+account,Context.MODE_PRIVATE);
    }
    boolean favourite(String title){return store.getBoolean("fav/"+title,false);}
    void toggle(String title){store.edit().putBoolean("fav/"+title,!favourite(title)).apply();}
    long recent(String title){return store.getLong("recent/"+title,0);}
    void forget(String title){store.edit().remove("recent/"+title).putLong("removed/"+title,System.currentTimeMillis()).apply();}
    long position(String media){return settings.getBoolean("resume_enabled",true)?store.getLong("position/"+media,0):0;}
    String lastEpisode(String title){return store.getString("last/"+title,"");}
    String episodeLabel(String title){return store.getString("label/"+title,"");}
    boolean completed(String key){return store.getBoolean("done/"+key,false);}
    int percent(String key){
        if(completed(key))return 100;
        long duration=store.getLong("length/"+key,0);
        return duration<=0?0:(int)Math.min(100,position(key)*100/duration);
    }
    boolean resumable(String title,String media){
        return position(media)>0||(settings.getBoolean("resume_enabled",true)&&store.getBoolean("queued/"+title,false));
    }
    // Dismissing the shelf item keeps the resume point and the Recently watched row.
    // The paired-TV merge already uses the later of removed and recent for each title.
    boolean onShelf(String title,String media){
        return recent(title)>store.getLong("removed/"+title,0)&&resumable(title,media);
    }
    java.util.List<String> unfinished(){
        java.util.List<String> keys=new java.util.ArrayList<>();
        for(String k:store.getAll().keySet()){
            if(!k.startsWith("recent/Movie/")&&!k.startsWith("recent/Series/"))continue;
            String title=k.substring(7);
            if(onShelf(title,title.startsWith("Series/")?lastEpisode(title):title))keys.add(title);
        }
        return keys;
    }
    void dismiss(java.util.List<String> titles){
        SharedPreferences.Editor edits=store.edit();
        long now=System.currentTimeMillis();
        for(String title:titles)edits.putLong("removed/"+title,Math.max(now,recent(title)+1));
        edits.apply();
    }
    private long nextTime(String title){
        return Math.max(System.currentTimeMillis(),store.getLong("removed/"+title,0)+1);
    }
    void mark(java.util.List<LibraryPage.Entry> items,java.util.List<LibraryPage.Entry> order,boolean watched){
        LibraryPage.Entry parent=items.get(0).series;
        String title=parent.key(),last=lastEpisode(title);
        SharedPreferences.Editor edits=store.edit();
        java.util.Set<String> changed=new java.util.HashSet<>();
        for(LibraryPage.Entry ep:items){
            changed.add(ep.key());edits.putLong("changed/"+ep.key(),System.currentTimeMillis()).putBoolean("done/"+ep.key(),watched).remove("position/"+ep.key());
        }
        LibraryPage.Entry next=null;
        for(LibraryPage.Entry ep:order){
            if(changed.contains(ep.key())?watched:completed(ep.key()))continue;
            if(!watched&&changed.contains(ep.key())){next=ep;break;}
            if(next==null||(watched&&ep.key().equals(last))){next=ep;if(ep.key().equals(last))break;}
        }
        if(next==null)edits.remove("last/"+title).remove("label/"+title).remove("queued/"+title);
        else edits.putString("last/"+title,next.key()).putString("label/"+title,"S"+next.season+" E"+next.episode)
            .putBoolean("queued/"+title,true);
        if(parent.safe())edits.putString("name/"+title,parent.name).putString("category/"+title,parent.category)
            .putLong("recent/"+title,nextTime(title)).remove("removed/"+title);
        edits.apply();
    }
    void record(Intent source,long position,boolean completed){
        String title=source.getStringExtra("watch_title"),media=source.getStringExtra("watch_media");
        if(title==null||media==null)return;
        SharedPreferences.Editor edits=store.edit().putLong("recent/"+title,nextTime(title)).remove("removed/"+title);
        if(source.hasExtra("history_name")){
            edits.putString("name/"+title,source.getStringExtra("history_name"));
            edits.putString("category/"+title,source.getStringExtra("history_category"));
            edits.putString("art/"+title,source.getStringExtra("history_art"));
        }else edits.remove("art/"+title).remove("name/"+title).remove("category/"+title);
        long duration=source.getLongExtra("watch_length",0);
        if(duration>0)edits.putLong("length/"+media,duration);
        edits.putLong("changed/"+media,System.currentTimeMillis()).remove("queued/"+title).putBoolean("done/"+media,completed);
        if(completed)edits.remove("position/"+media);else edits.putLong("position/"+media,Math.max(0,position));
        if(media.startsWith("Episode/")){
            edits.putString("last/"+title,media);
            edits.putString("label/"+title,source.getStringExtra("watch_episode"));
            String next=source.getStringExtra("next_key");
            if(completed&&next!=null&&!completed(next)){
                edits.putString("last/"+title,next).putString("label/"+title,source.getStringExtra("next_label"))
                    .putBoolean("queued/"+title,true);
            }
        }
        edits.apply();
    }
    static String time(long millis){
        long s=millis/1000;
        return s>=3600?String.format(Locale.ROOT,"%d:%02d:%02d",s/3600,s/60%60,s%60):
                String.format(Locale.ROOT,"%d:%02d",s/60,s%60);
    }
}
