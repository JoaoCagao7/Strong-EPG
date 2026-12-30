package net.streamnova.tv;

import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.*;
import android.view.View;
import android.widget.*;
import android.view.Gravity;

/** Layered tinted surfaces. Gradients are built once per surface, with no live blur passes. */
final class Glass {
    static final int RED=0xffff2445, RIM=0x50ffffff, DARK=0xff060609;
    static int px(Context c,float dp){return Math.round(c.getResources().getDisplayMetrics().density*dp);}
    static GradientDrawable surface(Context c,int top,int bottom,int edge,float radius){
        GradientDrawable d=new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{top,bottom});
        d.setCornerRadius(px(c,radius));
        if(edge!=0)d.setStroke(Math.max(1,px(c,edge==RED?1.8f:.7f)),edge);
        return d;
    }
    static GradientDrawable night(){
        return new GradientDrawable(GradientDrawable.Orientation.TR_BL,new int[]{0xff2d0b14,0xff100d12,DARK,DARK});
    }
    static GradientDrawable pane(Context c){return surface(c,0xc12b282e,0xe0111016,0x50ffffff,27);}
    static void accent(View v){
        Context c=v.getContext();
        StateListDrawable bg=new StateListDrawable();
        bg.addState(new int[]{android.R.attr.state_focused},surface(c,0xffff435b,0xffd40728,Color.WHITE,24));
        bg.addState(new int[]{},surface(c,0xffe51c3d,0xffad0021,0x6affb8c5,24));
        v.setBackground(bg);
        if(v instanceof TextView)((TextView)v).setTextColor(Color.WHITE);
    }
    static void entrance(View v){
        if(TvPerformance.reduceMotion(v.getContext()))return;
        v.setAlpha(.45f);v.setTranslationY(px(v.getContext(),6));
        v.animate().alpha(1).translationY(0).setDuration(200).start();
    }
    static void insetRail(FrameLayout shell,NavigationRail rail,int dp){
        Context c=rail.getContext();
        FrameLayout.LayoutParams pos=new FrameLayout.LayoutParams(px(c,dp),-1);
        pos.setMargins(px(c,10),px(c,30),0,px(c,30));
        shell.addView(rail,pos);
    }
    static FrameLayout backdrop(Context c){
        FrameLayout view=new FrameLayout(c);
        ImageView art=new ImageView(c);
        art.setScaleType(ImageView.ScaleType.CENTER_CROP);
        art.setImageResource(R.drawable.ribbon);
        view.addView(art,-1,-1);
        return view;
    }
    static FrameLayout load(Context c,String message){
        TvDesign ui=new TvDesign(c);
        FrameLayout page=backdrop(c);
        LinearLayout box=ui.column();box.setGravity(Gravity.CENTER);
        box.addView(ui.wordmark(28));
        ProgressBar bar=new ProgressBar(c);bar.setIndeterminateTintList(android.content.res.ColorStateList.valueOf(RED));
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(px(c,27),px(c,27));
        lp.setMargins(0,px(c,22),0,px(c,14));box.addView(bar,lp);
        box.addView(ui.label(message,15,TvDesign.MIST,false));
        page.addView(box,new FrameLayout.LayoutParams(-1,-1));return page;
    }
}
