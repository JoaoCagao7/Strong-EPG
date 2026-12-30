package net.streamnova.tv;

import android.content.Context;
import android.graphics.*;
import android.view.KeyEvent;
import android.widget.SeekBar;

/** Use the retained range for replay and programme progress for live-only channels. */
final class ProgrammeBar extends SeekBar {
    interface Choose {void time(long clock);}
    private final Paint ink=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Choose choose;
    private long axisStart,axisEnd,first,last,position,step;
    private boolean dragging;
    ProgrammeBar(Context context,int seconds,Choose choose){
        super(context);this.choose=choose;step=seconds*1000L;setMax(10000);setContentDescription("Rewind timeline");
        int inset=Math.round(getResources().getDisplayMetrics().density*9);setPadding(inset,0,inset,0);
        setOnSeekBarChangeListener(new OnSeekBarChangeListener(){
            public void onStartTrackingTouch(SeekBar bar){dragging=true;}
            public void onStopTrackingTouch(SeekBar bar){dragging=false;choose.time(clamp(position));}
            public void onProgressChanged(SeekBar bar,int value,boolean user){
                if(user){position=clamp(axisStart+Math.round((axisEnd-axisStart)*value/10000.0));
                    if(!dragging)choose.time(position);invalidate();}
            }
        });
    }
    long configure(long start,long end,long low,long high,long current){
        first=low;last=high;
        if(!dragging){axisStart=start;axisEnd=Math.max(start+1,end);position=current;
            setProgress((int)Math.round(10000*fraction(current)));}
        invalidate();return position;
    }
    private long clamp(long time){return Math.max(first,Math.min(last,time));}
    private double fraction(long time){return Math.max(0d,Math.min(1d,(time-axisStart)/(double)Math.max(1,axisEnd-axisStart)));}
    private float x(long time){return getPaddingLeft()+(float)fraction(time)*(getWidth()-getPaddingLeft()-getPaddingRight());}
    @Override protected synchronized void onDraw(Canvas c){
        float y=getHeight()/2f,d=getResources().getDisplayMetrics().density;
        ink.setStrokeCap(Paint.Cap.ROUND);ink.setStrokeWidth(4*d);ink.setColor(0x77ffffff);
        c.drawLine(getPaddingLeft(),y,getWidth()-getPaddingRight(),y,ink);
        if(isEnabled()){
            ink.setColor(0xffff2345);c.drawLine(x(first),y,x(position),y,ink);
            c.drawCircle(x(last),y,4*d,ink);
        }
        ink.setColor(0x51ff2847);c.drawCircle(x(position),y,(hasFocus()?11:8)*d,ink);ink.setColor(0xffffffff);c.drawCircle(x(position),y,(hasFocus()?7:5)*d,ink);
    }
    @Override public boolean onKeyDown(int key,KeyEvent e){
        if(isEnabled()&&(key==KeyEvent.KEYCODE_DPAD_LEFT||key==KeyEvent.KEYCODE_DPAD_RIGHT)){
            position=clamp(position+(key==KeyEvent.KEYCODE_DPAD_RIGHT?step:-step));choose.time(position);invalidate();return true;
        }
        return super.onKeyDown(key,e);
    }
}
