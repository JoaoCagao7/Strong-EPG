package net.streamnova.tv;

import android.app.Activity;
import android.app.Dialog;
import android.graphics.Typeface;
import android.view.*;
import android.widget.*;

/** Split artwork and focusable actions for a match, movie or episode list. */
final class DetailSheet extends TvDesign {
    private ImageView artwork;
    private TextView heading;
    void match(SportPage.Event e){
        artwork.setVisibility(View.VISIBLE);artwork.setScaleType(ImageView.ScaleType.FIT_XY);
        artwork.setImageDrawable(new MatchArt(context,e,true));
    }
    void refresh(String title,String url){
        heading.setText(title);
        if(artwork!=null&&!url.isEmpty()){artwork.setVisibility(View.VISIBLE);ChannelArt.load(url,artwork);}
    }
    private final Dialog dialog;
    private final LinearLayout copy,actions;
    DetailSheet(Activity owner,String section,String title,String description,String image,int fallback){
        super(owner);dialog=new Dialog(owner,R.style.StreamNovaFullscreen);
        LinearLayout body=new LinearLayout(owner);body.setBackground(Glass.ambient(context));
        {
            ImageView art=artwork=new ImageView(owner);if(fallback==0&&(image==null||image.isEmpty()))art.setVisibility(View.GONE);art.setScaleType(fallback!=0?ImageView.ScaleType.CENTER_CROP:ImageView.ScaleType.FIT_CENTER);
            if(fallback!=0)art.setImageResource(fallback);ChannelArt.load(image,art);
            body.addView(art,new LinearLayout.LayoutParams(0,-1,0.9f));
        }
        copy=column();copy.setPadding(dp(32),dp(28),dp(32),dp(12));
        body.addView(copy,new LinearLayout.LayoutParams(0,-1,1));
        copy.addView(label(section.toUpperCase(java.util.Locale.ROOT),14,ICE,true));
        heading=label(title,32,WHITE,true);heading.setTypeface(Typeface.DEFAULT_BOLD);
        heading.setMaxLines(2);copy.addView(heading);
        
        ScrollView scroll=new ScrollView(owner);actions=column();scroll.addView(actions);copy.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        details=label(description,16,MIST,false);actions.addView(details);
        copy.addView(action("Back",dialog::dismiss),dp(96),dp(38));dialog.setContentView(body);
    }
    private final TextView details;
    void description(String value){details.setText(value);}
    TextView stay(String title,Runnable next){
        TextView button=action(title,next);add(button);return button;
    }
    void option(String title,Runnable next){
        TextView button=action(title,()->{dialog.dismiss();next.run();});add(button);
    }
    private void add(TextView button){Glass.pill(button,false);button.setGravity(Gravity.CENTER_VERTICAL);
        button.setPadding(dp(14),0,dp(14),0);LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,dp(46));p.topMargin=dp(5);actions.addView(button,p);
    }
    boolean showing(){return dialog.isShowing();}
    void dismiss(){dialog.dismiss();}
    void show(){
        dialog.show();
        if(actions.getChildCount()>1)actions.getChildAt(1).requestFocus();
        if(BuildConfig.DEBUG&&"Choose broadcast".contentEquals(details.getText())){
            actions.postDelayed(()->{
                if(dialog.isShowing()&&details.isShown()&&actions.getChildCount()>1&&actions.getChildAt(1).isShown()
                        &&actions.getChildAt(1).hasFocus()&&actions.getChildAt(1).isClickable())
                    android.util.Log.i("NovaRender","Broadcast picker focused");
            },350);
        }
    }
}
