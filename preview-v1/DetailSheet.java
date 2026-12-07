package net.streamnova.tv;

import android.app.Activity;
import android.app.Dialog;
import android.graphics.Typeface;
import android.view.*;
import android.widget.*;

/** Split artwork and focusable actions for a match, movie or episode list. */
final class DetailSheet extends TvDesign {
    private final Dialog dialog;
    private final LinearLayout copy,actions;
    DetailSheet(Activity owner,String section,String title,String description,String image,int fallback){
        super(owner);dialog=new Dialog(owner,android.R.style.Theme_Material_NoActionBar_Fullscreen);
        LinearLayout body=new LinearLayout(owner);body.setBackgroundColor(INK);
        if(fallback!=0||image!=null&&!image.isEmpty()){
            ImageView art=new ImageView(owner);art.setScaleType(fallback!=0?ImageView.ScaleType.CENTER_CROP:ImageView.ScaleType.FIT_CENTER);
            if(fallback!=0)art.setImageResource(fallback);ChannelArt.load(image,art);
            body.addView(art,new LinearLayout.LayoutParams(0,-1,0.9f));
        }
        copy=column();copy.setPadding(dp(32),dp(28),dp(32),dp(12));
        body.addView(copy,new LinearLayout.LayoutParams(0,-1,1));
        copy.addView(label(section.toUpperCase(java.util.Locale.ROOT),14,ICE,true));
        TextView heading=label(title,32,WHITE,true);heading.setTypeface(Typeface.create("sans-serif-condensed",Typeface.BOLD));
        heading.setMaxLines(2);copy.addView(heading);
        if(description!=null&&!description.isEmpty()){TextView sub=label(description,16,MIST,false);sub.setMaxLines(4);copy.addView(sub);}
        ScrollView scroll=new ScrollView(owner);actions=column();scroll.addView(actions);copy.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        copy.addView(action("Back",dialog::dismiss),dp(96),dp(38));dialog.setContentView(body);
    }
    void option(String title,Runnable next){
        TextView button=action(title,()->{dialog.dismiss();next.run();});button.setGravity(Gravity.CENTER_VERTICAL);
        button.setPadding(dp(14),0,dp(14),0);LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,dp(46));p.topMargin=dp(5);actions.addView(button,p);
    }
    void show(){dialog.show();if(actions.getChildCount()>0)actions.getChildAt(0).requestFocus();}
}
