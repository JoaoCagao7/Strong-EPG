package net.streamnova.tv;

/** A pending seek never changes the underlying position until confirmed. */
final class SeekSession {
    int direction,rate;
    long target;
    void press(int sign,long position,long step,long low,long high){
        if(rate==0)target=position;
        rate=direction==sign?Math.min(3,rate+1):1;
        direction=sign;
        target=clamp(target+sign*step,low,high);
    }
    int speed(){return rate==3?60:rate==2?30:rate==1?10:0;}
    void move(int sign,int repeats,long step,long low,long high){
        rate=direction=0;
        long stride=repeats>=24?12:repeats>=8?3:1;
        target=clamp(target+sign*step*stride,low,high);
    }
    long at(long millis,long low,long high){
        return clamp(target+direction*speed()*millis,low,high);
    }
    static long clamp(long v,long min,long max){return Math.min(max,Math.max(min,v));}
}
