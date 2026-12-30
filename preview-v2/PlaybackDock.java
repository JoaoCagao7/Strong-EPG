package net.streamnova.tv;

import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.view.*;
import android.widget.*;

/** One remote focus target per action. Vector icons do not depend on TV emoji fonts. */
final class PlaybackDock extends TvDesign {
    TextView hint;
    PlaybackDock(Context c){super(c);}
    void backdrop(LinearLayout box){
        box.setPadding(dp(39),dp(68),dp(39),dp(21));
        box.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
            new int[]{0x00000000,0x51030407,0xb9040409,0xeb020205}));
    }
    LinearLayout flag(LinearLayout box,String kind,String subtitle){
        LinearLayout top=new LinearLayout(context);top.setGravity(Gravity.CENTER_VERTICAL);
        TextView badge=label("   "+kind+"   ",11,WHITE,true);badge.setGravity(Gravity.CENTER);
        badge.setBackground(Glass.surface(context,0xffff2b48,0xffc50024,0,12));
        badge.setSingleLine();badge.setIncludeFontPadding(false);
        // The live label changes after layout. Reserve the widest state to keep the channel still.
        if("LIVE".equals(kind)){
            float longest=0;
            for(String mode:new String[]{"PAUSED","REPLAY","REWIND"})
                longest=Math.max(longest,badge.getPaint().measureText("   "+mode+"   "));
            badge.setMinWidth((int)Math.ceil(longest)+dp(3));
        }
        LinearLayout.LayoutParams badgeSize=new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT,dp(22));
        badgeSize.rightMargin=dp(6);top.addView(badge,badgeSize);
        TextView detail=label(subtitle,14,WHITE,true);detail.setSingleLine();
        top.addView(detail,new LinearLayout.LayoutParams(0,-1,1));
        TextClock clock=new TextClock(context);clock.setTextSize(15);clock.setTextColor(WHITE);
        clock.setFormat12Hour("h:mm a");clock.setFormat24Hour("HH:mm");clock.setGravity(Gravity.CENTER_VERTICAL);
        if(context.getSharedPreferences("tv_settings",0).getBoolean("clock",true))top.addView(clock);
        box.addView(top,-1,dp(30));return top;
    }
    LinearLayout tray(LinearLayout parent){
        HorizontalScrollView scroll=new HorizontalScrollView(context);scroll.setHorizontalScrollBarEnabled(false);
        LinearLayout bar=new LinearLayout(context);bar.setGravity(Gravity.CENTER_VERTICAL);
        scroll.addView(bar);
        parent.addView(scroll,new LinearLayout.LayoutParams(-2,-2));return bar;
    }
    TextView pill(LinearLayout bar,String text,Runnable click){
        TextView button=super.action(text,click);Glass.pill(button,false);
        button.setTextSize(14);button.setSingleLine();
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(dp(75),dp(38));lp.leftMargin=dp(7);
        bar.addView(button,lp);return button;
    }
    LinearLayout split(LinearLayout panel,View title){
        LinearLayout line=new LinearLayout(context);line.setGravity(Gravity.CENTER_VERTICAL);
        line.addView(title,new LinearLayout.LayoutParams(0,-2,1));panel.addView(line,-1,dp(56));return line;
    }
    @Override TextView action(String name,Runnable click){
        Key b=new Key(context);b.setText(name);b.setFocusable(true);
        String caption=name.equals("◀◀")?"Rewind":name.equals("▶▶")?"Forward":name;
        b.setContentDescription(caption);b.setOnFocusChangeListener((v,on)->{if(on&&hint!=null)hint.setText(caption);});
        b.setOnClickListener(v->click.run());
        if(android.os.Build.VERSION.SDK_INT>=26)b.setDefaultFocusHighlightEnabled(false);
        return b;
    }
    @Override void item(LinearLayout row,View v,int w,int h){
        if(!(v instanceof Key)){super.item(row,v,w,h);return;}
        boolean episode="Next episode".contentEquals(((TextView)v).getText())||"Skip recap".contentEquals(((TextView)v).getText());
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(dp(episode?102:48),dp(46));
        lp.leftMargin=dp(6);row.addView(v,lp);
        Glass.pill((TextView)v,false);
    }
    private static final class Key extends TextView {
        final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        final Path path=new Path();
        Key(Context c){super(c);p.setStrokeCap(Paint.Cap.ROUND);p.setStrokeJoin(Paint.Join.ROUND);p.setTypeface(Typeface.DEFAULT_BOLD);}
        void line(Canvas c,float x,float y,float u,float v){c.drawLine(x,y,u,v,p);}
        void triangle(Canvas c,float x,float w){
            path.reset();path.moveTo(x,-7);path.lineTo(x+w,0);path.lineTo(x,7);path.close();c.drawPath(path,p);
        }
        private boolean checked;
        @Override protected void onDraw(Canvas c){
            String key=getText().toString(),caption=key;
            float d=getResources().getDisplayMetrics().density,w=getWidth()/d;
            c.save();c.scale(d,d);
            boolean on=isFocused()||isPressed();
            p.setStyle(Paint.Style.FILL);
            if(w>80){
                p.setTextSize(13);p.setTextAlign(Paint.Align.CENTER);p.setColor(on?0xff101116:Color.WHITE);
                c.drawText(key,w/2,28,p);c.restore();return;
            }
            c.translate(w/2,23);
            int tint=on?0xff111118:0xfff5f5f7;
            p.setColor(tint);p.setStrokeWidth(1.9f);p.setStyle(Paint.Style.STROKE);
            switch(key){
                case "Pause": p.setStrokeWidth(4);line(c,-4,-7,-4,7);line(c,4,-7,4,7);break;
                case "Resume":case "Play":p.setStyle(Paint.Style.FILL);triangle(c,-5,13);break;
                case "◀◀":case "▶▶":
                    boolean back=key.equals("◀◀");caption=back?"Rewind":"Forward";
                    p.setStyle(Paint.Style.FILL);triangle(c,0,back?-10:10);triangle(c,back?10:-10,back?-10:10);break;
                case "TV guide":caption="Guide";c.drawRoundRect(-10,-8,10,8,3,3,p);
                    line(c,-10,-2,10,-2);line(c,-3,-2,-3,8);break;
                case "Go Live":caption="Go live";p.setColor(Glass.RED);c.drawCircle(0,0,2,p);
                    for(int a:new int[]{-45,135})for(int r:new int[]{6,10})c.drawArc(-r,-r,r,r,a,90,false,p);break;
                case "Audio & subtitles":caption="Audio / CC";
                    c.drawRoundRect(-10,-8,10,8,3,3,p);line(c,-6,0,0,0);line(c,4,0,6,0);line(c,-6,4,-4,4);line(c,0,4,6,4);break;
                case "Picture size":caption="Picture";
                    for(int i=0;i<4;i++){line(c,4,-9,9,-9);line(c,9,-9,9,-4);c.rotate(90);}break;
                case "Multiview":for(int i=0;i<4;i++){c.drawRoundRect(2,2,9,9,1,1,p);c.rotate(90);}break;
                case "Change broadcast":caption="Feeds";
                    for(int i=-6;i<8;i+=6){line(c,-9,i,9,i);c.drawCircle(i==0?-4:4,i,2,p);}break;
                case "Add to favourites":case "Remove from favourites":
                    boolean saved=key.startsWith("Remove");caption=saved?"Saved":"Favourite";
                    if(saved){p.setColor(Glass.RED);p.setStyle(Paint.Style.FILL);}
                    path.reset();for(int i=0;i<10;i++){
                        double a=i*Math.PI/5;int r=i%2==0?10:5;
                        float x=(float)Math.sin(a)*r,y=-(float)Math.cos(a)*r;
                        if(i==0)path.moveTo(x,y);else path.lineTo(x,y);
                    }path.close();c.drawPath(path,p);break;
                case "Recent":c.drawCircle(0,0,9,p);line(c,0,-5,0,0);line(c,0,0,5,2);break;
                case "Speed":c.drawArc(-10,-9,10,11,145,250,false,p);line(c,0,2,6,-4);break;
                case "Episodes":c.drawRoundRect(-9,-5,9,8,2,2,p);line(c,-6,-9,6,-9);break;
                default:p.setStyle(Paint.Style.FILL);triangle(c,-7,11);p.setStrokeWidth(3);line(c,7,-6,7,6);
            }
            c.restore();
            if(BuildConfig.DEBUG&&!checked&&isShown()&&getWidth()>0){
                if("TV guide".equals(key))android.util.Log.i("NovaRender","Live dock visible");
                if("Speed".equals(key))android.util.Log.i("NovaRender","Movie dock visible");
                checked=true;
            }
        }
    }
}
