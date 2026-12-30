package net.streamnova.tv;

import android.app.Activity;
import android.view.*;
import android.widget.*;
import java.util.*;

/** Lives only as long as the foreground activity. No alarm service or separate EPG requests. */
final class TeamAlerts implements Runnable {
    private final Activity screen;
    private final View root;
    private TextView card;
    TeamAlerts(Activity a){screen=a;root=a.getWindow().getDecorView();}
    void start(){root.removeCallbacks(this);root.postDelayed(this,1500);}
    void stop(){root.removeCallbacks(this);hide();}
    private void hide(){
        if(card!=null&&card.getParent() instanceof ViewGroup)((ViewGroup)card.getParent()).removeView(card);
        card=null;
    }
    public void run(){
        if(screen.isFinishing()||screen.isDestroyed())return;
        root.postDelayed(this,15000);
        MainActivity host=screen instanceof MainActivity?(MainActivity)screen:MainActivity.playerHost.get();
        if(host==null||host.isDestroyed()||host.sportsIndex==null||!screen.hasWindowFocus())return;
        TeamPrefs pref=new TeamPrefs(host);
        if(!pref.store.getBoolean("team_alerts",true)||pref.minutes==0||pref.picks.isEmpty())return;
        long now=System.currentTimeMillis();
        String current=screen.getIntent().getBooleanExtra("vod",false)?null:screen.getIntent().getStringExtra("channel_id");
        String key="shown/"+pref.scope;
        Set<String> shown=pref.store.getStringSet(key,Collections.emptySet());
        for(SportPage.Event e:host.sportsIndex.events){
            long left=e.start-now;
            if(left<=0||left>pref.minutes*60000L||e.feeds.isEmpty()||!pref.follows(e))continue;
            boolean watching=false;
            for(Models.Channel c:e.feeds)if(c.id.equals(current))watching=true;
            String id=e.start+"/"+(e.clubs.size()==2?new TreeSet<>(e.clubs).toString():VenueMap.norm(e.name));
            if(watching||shown.contains(id))continue;
            Set<String> keep=new HashSet<>();
            for(String s:shown)try{if(Long.parseLong(s.substring(0,s.indexOf('/')))>now)keep.add(s);}catch(RuntimeException ignored){}
            keep.add(id);pref.store.edit().putStringSet(key,keep).apply();
            hide();
            TextView v=card=new TextView(screen);
            v.setText(e.name+"\n"+e.caption()+"   ·   Starts in "+((left+59999)/60000)+" min");
            v.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
            v.setTextColor(0xffffffff);v.setTextSize(15);v.setMaxLines(3);v.setLineSpacing(Glass.px(screen,3),1);
            v.setEllipsize(android.text.TextUtils.TruncateAt.END);
            v.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
            v.setBackground(Glass.surface(screen,0xef49212b,0xef101015,0x77ff737e,18));
            int p=Glass.px(screen,16);v.setPadding(p,p*2/3,p,p*2/3);
            v.setMaxWidth(Glass.px(screen,330));v.setFocusable(false);v.setClickable(false);
            FrameLayout.LayoutParams lp=new FrameLayout.LayoutParams(-2,-2,Gravity.TOP|Gravity.END);
            lp.setMargins(p,p,p,p);
            ((ViewGroup)screen.findViewById(android.R.id.content)).addView(v,lp);
            if(BuildConfig.DEBUG)android.util.Log.i("NovaRender","Team reminder displayed");
            if(!TvPerformance.reduceMotion(screen))Glass.entrance(v);v.postDelayed(()->{if(card==v)hide();},8000);return;
        }
    }
}
