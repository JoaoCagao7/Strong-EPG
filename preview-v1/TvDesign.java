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
    static final int FOCUS=0xff303036, INK=0xff09090c, TILE=0xff19191e, WHITE=0xfff3f8fc, MIST=0xffbebec5, ICE=0xffff6570;
    final Context context;
    TvDesign(Context context){this.context=context;}
    int dp(float size){return Math.round(size*context.getResources().getDisplayMetrics().density);}
    LinearLayout column(){LinearLayout v=new LinearLayout(context);v.setOrientation(LinearLayout.VERTICAL);return v;}
    TextView label(String value,int size,int color,boolean bold){
        TextView t=new TextView(context);t.setText(value);t.setTextColor(color);t.setTextSize(size);
        t.setTypeface(Typeface.create(bold?"sans-serif-medium":"sans-serif",Typeface.NORMAL));
        t.setGravity(Gravity.CENTER_VERTICAL);t.setEllipsize(TextUtils.TruncateAt.END);return t;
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
        GradientDrawable d=new GradientDrawable();d.setColor(fill);d.setCornerRadius(dp(5));d.setStroke(dp(1.5f),border);return d;
    }
    void focus(View v,int fill){
        StateListDrawable bg=new StateListDrawable();
        bg.addState(new int[]{android.R.attr.state_focused},shape(FOCUS,WHITE));
        bg.addState(new int[]{},shape(fill,0));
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
        v.setTextColor(INK);v.setBackground(bg);return v;
    }
    void spotlight(View v){
        if(context.getSharedPreferences("tv_settings",0).getBoolean("reduce_motion",false))return;
        android.animation.StateListAnimator states=new android.animation.StateListAnimator();
        for(boolean on:new boolean[]{true,false}){
            float z=on?1.025f:1f;
            android.animation.ObjectAnimator move=android.animation.ObjectAnimator.ofPropertyValuesHolder(v,
                android.animation.PropertyValuesHolder.ofFloat(View.SCALE_X,z),
                android.animation.PropertyValuesHolder.ofFloat(View.SCALE_Y,z));
            move.setDuration(120);states.addState(on?new int[]{android.R.attr.state_focused}:new int[]{},move);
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
            new int[]{INK,0xbe09090c,0x3709090c,0x0009090c}));frame.addView(fade,-1,-1);
        View bottom=new View(context);bottom.setBackground(new GradientDrawable(GradientDrawable.Orientation.BOTTOM_TOP,
            new int[]{INK,0x5009090c,0x0009090c}));frame.addView(bottom,new FrameLayout.LayoutParams(-1,dp(102),Gravity.BOTTOM));
    }
    void item(LinearLayout row,View v,int width,int height){
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(dp(width),dp(height));p.rightMargin=dp(6);row.addView(v,p);
    }
}
