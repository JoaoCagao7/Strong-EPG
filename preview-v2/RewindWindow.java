package net.streamnova.tv;

import java.util.Locale;

/** Media timestamps survive HLS playlist slides. Elapsed time is unaffected by TV clock changes. */
final class RewindWindow {
    static final class Range {
        final long start,first,live,position;
        Range(long start,long first,long live,long position){
            this.start=start;this.first=first;this.live=live;
            this.position=clamp(position);
        }
        long clamp(long at){return Math.max(first,Math.min(live,at));}
        long offset(long at){return clamp(at)-start;}
        long available(){return live-first;}
        long lag(long at){return live-clamp(at);}
        String status(long at){
            long lag=lag(at);
            return lag<=1250?"Live":format(lag)+" behind live";
        }
    }
    private long initial=-1,started;
    void clear(){initial=-1;}
    void begin(long mediaTime,long now){
        if(initial<0){initial=mediaTime;started=now;}
    }
    Range read(long start,long duration,long position,long oldest,long complete,long now){
        if(initial<0||duration<=0||oldest<0)return null;
        long first=Math.max(initial,Math.max(oldest,start));
        // The playlist also describes queued segments. Do not offer those as recorded video.
        long limit=Math.min(complete,start+duration-1);
        if(first>limit)return null;
        long head=Math.max(start+position,initial+Math.max(0,now-started));
        return new Range(start,first,Math.min(limit,Math.max(first,head)),start+position);
    }
    static String format(long ms){
        long s=Math.max(0,ms)/1000;
        return s<3600?String.format(Locale.US,"%d:%02d",s/60,s%60):
            String.format(Locale.US,"%d:%02d:%02d",s/3600,s/60%60,s%60);
    }
}
