package net.streamnova.tv;

import java.util.Locale;

/** Monotonic time only. One record per tune, shared across transport retries. */
final class LiveHealth {
    static final long OPEN_MS=18000, STALL_MS=14000, STILL_MS=20000, RESET_MS=90000;
    static final int START_BUFFER_MS=2800, REBUFFER_MS=6500;
    enum Reason {
        OPEN("Slow start"), STARVED("Buffer empty"), FROZEN("Playback stopped advancing"),
        VIDEO("Picture stopped advancing"), ENDED("Stream ended"), SOURCE("Source error"),
        WINDOW("Rewind window expired"), RECORDER("Rewind unavailable"), SPACE("Low storage");
        final String text;
        Reason(String text){this.text=text;}
    }
    enum Action { LIVE_EDGE, DIRECT, RETRY, NEXT, STOP }
    final long tuned;
    long firstFrame=-1, outage=-1, totalOutage, lastRecovery=-1, minimum=-1;
    int early, stalls, attempts, switches;
    String latest="";
    private long waiting,still,stable=-1,previous=-1,lastFrames=-1;
    private boolean retried,returned;
    LiveHealth(long now){tuned=now;resetProgress(now);}
    void resetProgress(long now){
        waiting=still=now;previous=lastFrames=-1;stable=-1;
    }
    void frame(long now){if(firstFrame<0)firstFrame=now-tuned;}
    void interrupted(long now){if(outage<0&&firstFrame>=0)outage=now;}
    void running(long now){
        if(outage<0)return;
        long ms=now-outage;
        if(ms>=300){
            if(outage-tuned<300000)early++;
            stalls++;totalOutage+=ms;lastRecovery=ms;
        }
        outage=-1;
    }
    // Sample player progress as well as STATE_BUFFERING. A frozen decoder can remain READY.
    Reason sample(long now,boolean ready,boolean moving,long pos,long frames,long buffered){
        if(!ready)return now-waiting>=OPEN_MS?Reason.OPEN:null;
        if(!moving){
            previous=lastFrames=-1;stable=-1;still=now;
            return now-waiting>=STALL_MS?Reason.STARVED:null;
        }
        if(previous<0||pos!=previous)waiting=now;
        else if(now-waiting>=STALL_MS)return Reason.FROZEN;
        previous=pos;
        if(frames<0||frames!=lastFrames)still=now;
        else if(now-still>=STILL_MS)return Reason.VIDEO;
        lastFrames=frames;
        if(stable<0)stable=now;
        if(now-stable>=RESET_MS){retried=false;returned=false;}
        if(now-tuned<=300000&&buffered>=0&&(minimum<0||buffered<minimum))minimum=buffered;
        return null;
    }
    Action recover(Reason reason,boolean rewind,boolean started,boolean hasNext){
        latest=reason.text;
        if(reason==Reason.WINDOW&&!returned){returned=true;attempts++;return Action.LIVE_EDGE;}
        if(rewind){attempts++;return Action.DIRECT;}
        if(started&&!retried){retried=true;attempts++;return Action.RETRY;}
        if(hasNext){switches++;return Action.NEXT;}
        return Action.STOP;
    }
    static String seconds(long n){return n<0?"—":String.format(Locale.US,"%.1f s",n/1000d);}
    String summary(){
        return "First picture  "+seconds(firstFrame)+"    •    Reconnects  "+attempts+"    •    Fallbacks  "+switches+
            "\nFirst 5 min  ·  "+early+" stalls    •    Lowest buffer  "+seconds(minimum)+
            "\nTotal  ·  "+stalls+" stalls    •    "+seconds(totalOutage)+" interrupted"+
            (latest.isEmpty()?"":"\nLast issue  ·  "+latest);
    }
}
