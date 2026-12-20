package net.streamnova.tv;

import android.app.ActivityManager;
import android.content.Context;
import android.os.SystemClock;
import java.util.Locale;

final class TvPerformance {
    private static volatile PerformancePolicy current;
    private static volatile int heapMB=128;
    private static final java.util.concurrent.atomic.AtomicInteger trims=new java.util.concurrent.atomic.AtomicInteger();
    private static volatile long started,home=-1;
    static PerformancePolicy current(){
        PerformancePolicy p=current;
        return p==null?PerformancePolicy.BALANCED:p;
    }
    static PerformancePolicy ensure(Context c){
        return current==null?configure(c):current;
    }
    static PerformancePolicy configure(Context c){
        ActivityManager am=(ActivityManager)c.getSystemService(Context.ACTIVITY_SERVICE);
        ActivityManager.MemoryInfo info=new ActivityManager.MemoryInfo();
        if(am!=null)am.getMemoryInfo(info);
        Runtime vm=Runtime.getRuntime();
        heapMB=(int)Math.min(vm.maxMemory()/PerformancePolicy.MB,am==null?128:am.getMemoryClass());
        int requested=c.getSharedPreferences("tv_settings",0).getInt(PerformancePolicy.KEY,0);
        PerformancePolicy tier=PerformancePolicy.choose(requested,am==null||am.isLowRamDevice(),
            info.totalMem/PerformancePolicy.MB,heapMB,vm.availableProcessors(),
            android.os.Build.MODEL.toLowerCase(Locale.ROOT).contains("shield"));
        current=tier;
        ChannelArt.configure(tier);
        return tier;
    }
    static boolean compactBuffer(Context context){return ensure(context).compactBuffer(heapMB);}
    static boolean reduceMotion(Context c){
        return c.getSharedPreferences("tv_settings",0).getBoolean("reduce_motion",current()==PerformancePolicy.LIGHT);
    }
    static void begin(){started=SystemClock.elapsedRealtime();home=-1;}
    static void ready(){
        if(home>=0)return;
        home=SystemClock.elapsedRealtime()-started;
        android.util.Log.i("StreamNovaPerf","Home ready ms="+home+" profile="+current().label());
    }
    static void trim(){trims.incrementAndGet();ChannelArt.trim();}
    static String status(){
        Runtime vm=Runtime.getRuntime();
        return "Active profile • "+current().label()+"\nApp heap • "+(vm.totalMemory()-vm.freeMemory())/PerformancePolicy.MB+
            " / "+heapMB+" MB  •  Memory trims "+trims.get()+"\nArtwork • "+ChannelArt.bytes()/1024+" / "+
            ChannelArt.capacity()/1024+" KB"+(home<0?"":"\nFirst Home • "+home+" ms");
    }
}
