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
    static final int FOCUS=0xffa40d32, INK=0xff0d0d10, TILE=0xff202025, WHITE=0xfff3f8fc, MIST=0xffc4c1c4, ICE=0xffff6570;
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
        GradientDrawable d=new GradientDrawable();d.setColor(fill);d.setCornerRadius(dp(7));d.setStroke(dp(2),border);return d;
    }
    void focus(View v,int fill){
        StateListDrawable bg=new StateListDrawable();
        bg.addState(new int[]{android.R.attr.state_focused},shape(FOCUS,WHITE));
        bg.addState(new int[]{},shape(fill,0x33777777));
        v.setBackground(bg);v.setFocusable(true);
    }
    TextView action(String name,Runnable click){
        TextView t=label(name,15,WHITE,true);t.setGravity(Gravity.CENTER);t.setMaxLines(2);
        t.setPadding(dp(6),0,dp(6),0);focus(t,TILE);t.setOnClickListener(v->click.run());return t;
    }
    void item(LinearLayout row,View v,int width,int height){
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(dp(width),dp(height));p.rightMargin=dp(6);row.addView(v,p);
    }
}
