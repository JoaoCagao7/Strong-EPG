package net.streamnova.tv;

/** Immutable budgets. Only the resource tier changes, never the available library or single-stream resolution. */
enum PerformancePolicy {
    LIGHT(6,384,960,1,3,48),
    BALANCED(14,512,1280,2,8,96),
    PREMIUM(24,768,1920,3,12,160);

    static final String[] LABELS={"Automatic","Lightweight","Balanced","Premium"};
    static final String KEY="performance_mode";
    static final int MB=1024*1024;
    final int artMB,poster,hero,workers,windows,thumbnailCount;
    PerformancePolicy(int mb,int poster,int hero,int workers,int windows,int thumbnails){
        this.artMB=mb;this.poster=poster;this.hero=hero;
        this.workers=workers;this.windows=windows;this.thumbnailCount=thumbnails;
    }
    static PerformancePolicy choose(int request,boolean low,long ramMB,int heapMB,int cores,boolean shield){
        // Avoid oversubscribing constrained hardware even after a manual override.
        if(request==1||low||heapMB<=128||(ramMB>0&&ramMB<1800))return LIGHT;
        if(request==2)return BALANCED;
        boolean capable=shield||(ramMB>=2600&&cores>=4);
        if(request==3)return heapMB>=192?PREMIUM:BALANCED;
        if(capable&&heapMB>=192)return PREMIUM;
        return heapMB<=192?LIGHT:BALANCED;
    }
    String label(){return LABELS[ordinal()+1];}
    int artBytes(long heap){return (int)Math.max(1,Math.min((long)artMB*MB,heap/12));}
    boolean compactBuffer(int heapMB){return this==LIGHT||heapMB<=192;}
}
