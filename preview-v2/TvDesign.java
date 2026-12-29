package net.streamnova.tv;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.*;

class TvDesign {
    static final int FOCUS=0xff441925, INK=0xff060609, TILE=0xe01d1c22, WHITE=0xfffafafd, MIST=0xffc7c4cb, ICE=0xffff6074;
    final Context context;
    TvDesign(Context context){this.context=context;}
    int dp(float size){return Math.round(size*context.getResources().getDisplayMetrics().density);}
    LinearLayout column(){LinearLayout v=new LinearLayout(context);v.setOrientation(LinearLayout.VERTICAL);return v;}
    TextView label(String value,int size,int color,boolean bold){
        TextView t=new TextView(context);t.setText(value);t.setTextColor(color);t.setTextSize(size);
        t.setTypeface(Typeface.create(bold?"sans-serif-medium":"sans-serif",Typeface.NORMAL));
        if(size>=21){t.setLetterSpacing(-.027f);t.setTypeface(Typeface.DEFAULT_BOLD);}t.setGravity(Gravity.CENTER_VERTICAL);t.setEllipsize(TextUtils.TruncateAt.END);return t;
    }
    LinearLayout wordmark(int size){
        LinearLayout mark=new LinearLayout(context);mark.setGravity(Gravity.CENTER_VERTICAL);
        ImageView symbol=new ImageView(context);symbol.setImageResource(R.drawable.tv_icon);
        mark.addView(symbol,dp(size*1.8f),dp(size*1.8f));
        TextView name=label("StreamNova",size,WHITE,true);name.setSingleLine();
        name.setTypeface(Typeface.create("sans-serif",Typeface.BOLD));mark.addView(name);
        return mark;
    }
    GradientDrawable shape(int fill,int border){
        GradientDrawable d=new GradientDrawable();d.setColor(fill);d.setCornerRadius(dp(10));d.setStroke(dp(1.5f),border==WHITE?Glass.RED:border);return d;
    }
    void focus(View v,int fill){
        StateListDrawable bg=new StateListDrawable();
        bg.addState(new int[]{android.R.attr.state_focused},Glass.surface(context,0xff622036,0xfa2c101e,Glass.RED,12));
        bg.addState(new int[]{},fill==0?shape(0,0):Glass.surface(context,fill==TILE?0xdf323137:fill,fill,0x32ffffff,12));
        v.setBackground(bg);v.setFocusable(true);if(android.os.Build.VERSION.SDK_INT>=26)v.setDefaultFocusHighlightEnabled(false);
    }
    TextView action(String name,Runnable click){
        TextView t=label(name,15,WHITE,true);t.setGravity(Gravity.CENTER);t.setMaxLines(2);
        t.setPadding(dp(6),0,dp(6),0);focus(t,TILE);t.setOnClickListener(v->click.run());return t;
    }
    TextView primary(String name,Runnable click){
        TextView v=action(name,click);
        StateListDrawable bg=new StateListDrawable();
        bg.addState(new int[]{android.R.attr.state_focused},shape(WHITE,0xfffd284c));
        bg.addState(new int[]{},shape(0xffe6e6eb,0));
        Glass.accent(v);spotlight(v);return v;
    }
    void spotlight(View v){
        if(TvPerformance.reduceMotion(context))return;
        android.animation.StateListAnimator states=new android.animation.StateListAnimator();
        for(boolean on:new boolean[]{true,false}){
            float z=on?1.017f:1f;
            android.animation.ObjectAnimator move=android.animation.ObjectAnimator.ofPropertyValuesHolder(v,
                android.animation.PropertyValuesHolder.ofFloat(View.SCALE_X,z),
                android.animation.PropertyValuesHolder.ofFloat(View.SCALE_Y,z));
            move.setDuration(165);states.addState(on?new int[]{android.R.attr.state_focused}:new int[]{},move);
        }
        v.setStateListAnimator(states);
    }
    View meter(int percent){
        ProgressBar v=new ProgressBar(context,null,android.R.attr.progressBarStyleHorizontal);
        v.setProgressTintList(ColorStateList.valueOf(0xffef2241));v.setProgressBackgroundTintList(ColorStateList.valueOf(0xff505057));
        v.setProgress(percent);v.setPadding(0,0,0,0);return v;
    }
    void shade(FrameLayout frame){
        View fade=new View(context);fade.setBackground(new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
            new int[]{INK,0xd0060609,0x79060609,0x1a060609,0x00060609}));frame.addView(fade,-1,-1);
        View bottom=new View(context);bottom.setBackground(new GradientDrawable(GradientDrawable.Orientation.BOTTOM_TOP,
            new int[]{INK,0x5009090c,0x0009090c}));frame.addView(bottom,new FrameLayout.LayoutParams(-1,dp(80),Gravity.BOTTOM));
    }
    void item(LinearLayout row,View v,int width,int height){
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(dp(width),dp(height));p.rightMargin=dp(6);row.addView(v,p);
    }
}
