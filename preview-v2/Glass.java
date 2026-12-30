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
    // Static light pools, sized to the display. No framebuffer capture or blur.
    static Drawable ambient(Context c){
        float w=c.getResources().getDisplayMetrics().widthPixels;
        GradientDrawable red=new GradientDrawable();
        red.setColors(new int[]{0xff870021,0xff330819,0xff100b10,DARK});
        red.setGradientType(GradientDrawable.RADIAL_GRADIENT);
        red.setGradientCenter(.015f,1.1f);red.setGradientRadius(.52f*w);
        GradientDrawable gleam=new GradientDrawable();
        gleam.setColors(new int[]{0x7870464f,0x5036141c,0x00060609});
        gleam.setGradientType(GradientDrawable.RADIAL_GRADIENT);
        gleam.setGradientCenter(.92f,-.09f);gleam.setGradientRadius(.46f*w);
        return new LayerDrawable(new Drawable[]{red,gleam});
    }
    static void pill(TextView text,boolean selected){
        Context c=text.getContext();
        StateListDrawable bg=new StateListDrawable();
        bg.addState(new int[]{android.R.attr.state_focused},surface(c,0xffffffff,0xffe4e3e7,0xffffffff,32));
        bg.addState(new int[]{},selected?surface(c,0xb7b31d3b,0x8f701328,RED,32):
            surface(c,0x583f4048,0x99212025,0x55ffffff,32));
        text.setBackground(bg);
        text.setTextColor(new android.content.res.ColorStateList(new int[][]{{android.R.attr.state_focused},{}},new int[]{0xff100f14,0xffffffff}));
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
    private static final String NOTICE="streamnova_notice";
    static void notice(android.app.Activity host,String message){
        if(host.isFinishing()||host.isDestroyed())return;
        FrameLayout layer=host.findViewById(android.R.id.content);
        if(layer==null)return;
        View previous=layer.findViewWithTag(NOTICE);
        if(previous!=null)layer.removeView(previous);
        TextView text=new TvDesign(host).label(message,15,TvDesign.WHITE,true);
        text.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        text.setTag(NOTICE);text.setGravity(Gravity.CENTER);text.setMaxWidth(px(host,560));
        text.setPadding(px(host,23),px(host,13),px(host,23),px(host,13));
        text.setBackground(surface(host,0xfc38262d,0xfd100d12,0xadff637d,24));
        FrameLayout.LayoutParams lp=new FrameLayout.LayoutParams(-2,-2,Gravity.CENTER_HORIZONTAL|Gravity.BOTTOM);
        lp.bottomMargin=px(host,26);layer.addView(text,lp);entrance(text);
        text.postDelayed(()->layer.removeView(text),4200);
    }
    static FrameLayout load(Context c,String message){
        TvDesign ui=new TvDesign(c);
        FrameLayout page=backdrop(c);
        LinearLayout box=ui.column();box.setGravity(Gravity.CENTER);
        box.addView(ui.wordmark(28));
        ProgressBar bar=new ProgressBar(c);bar.setIndeterminateTintList(android.content.res.ColorStateList.valueOf(RED));
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(px(c,27),px(c,27));
        lp.setMargins(0,px(c,22),0,px(c,14));if(!TvPerformance.reduceMotion(c))box.addView(bar,lp);
        else box.addView(new Space(c),1,px(c,14));
        box.addView(ui.label(message,15,TvDesign.MIST,false));
        page.addView(box,new FrameLayout.LayoutParams(-1,-1));return page;
    }
}
