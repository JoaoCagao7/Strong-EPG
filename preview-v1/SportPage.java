package net.streamnova.tv;

import android.app.*;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.*;
import android.widget.*;
import java.util.*;
import java.util.regex.Pattern;

final class SportPage extends TvDesign {
    static final String[] LEAGUES={"All","NFL","NHL","UFC","Formula 1","NBA","MLB","Premier League","La Liga","Serie A","Liga Portugal"};
    static final String[] ALIASES={"","nfl|american football","nhl|hockey","ufc|mma","formula (1|one)|f1|grand prix","nba|basketball","mlb|baseball","premier league|epl","la liga|laliga","serie a","liga portugal|primeira liga"};
    static final Pattern SPORTS=Pattern.compile("(?i)\\b(sports?|sporting events|tsn|sportsnet|espn|dazn|ppv|soccer|football|futebol|ufc|mma|nba|nhl|nfl|f1|mlb|hockey|baseball|basketball|formula (one|1)|premier league|la liga|serie a|liga portugal|primeira liga)\\b");
    static final Pattern MATCH=Pattern.compile("(?i)\\b(vs?\\.?|at|versus|grand prix|ufc [0-9]+)\\b| @ ");
    static class Event{
        final String name;final long start,end;final List<Models.Channel> feeds=new ArrayList<>();
        String terms;
        Event(String n,long s,long e,String terms){name=n;start=s;end=e;this.terms=terms;}
    }
    final MainActivity owner;final List<Event> events=new ArrayList<>();final List<Models.Channel> channels=new ArrayList<>();
    final Map<String,String> category=new HashMap<>();final LinearLayout root,rows;final TextView more;
    final PreviewHome.Watch watch;String league="All";int page=0;
    SportPage(MainActivity owner,Models.Lineup lineup,CategorySettings prefs,GuideRepository guide,PreviewHome.Watch watch){
        super(owner);this.owner=owner;this.watch=watch;
        for(Models.Category cat:lineup.categories)category.put(cat.id,cat.name);
        long now=System.currentTimeMillis();Map<String,Event> byName=new LinkedHashMap<>();
        for(Models.Channel ch:lineup.channels){
            if(prefs.hidden(ch.categoryId))continue;
            String cat=category.get(ch.categoryId);String terms=(ch.name+" "+(cat==null?"":cat));
            boolean sports=SPORTS.matcher(terms).find();
            List<Models.Programme> list=guide.forChannel(ch);
            boolean found=false;
            if(list!=null)for(Models.Programme p:list){
                if(p.end<=now||p.start>now+24*3600000L)continue;
                if(!MATCH.matcher(p.title).find()||(!sports&&!SPORTS.matcher(p.title).find()))continue;
                String key=p.title.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]+"," ").trim()+"|"+p.start;
                Event event=byName.get(key);if(event==null){event=new Event(p.title,p.start,p.end,terms+" "+p.title);byName.put(key,event);}
                event.feeds.add(ch);found=true;
            }
            if(!found&&sports&&MATCH.matcher(ch.name).find()){
                String title=ch.name;
                for(String part:ch.name.split("[|]"))if(MATCH.matcher(part).find()){title=part.trim();break;}
                String key="channel:"+title.toLowerCase(Locale.ROOT);
                Event event=byName.get(key);
                if(event==null){event=new Event(title,Long.MAX_VALUE,Long.MAX_VALUE,terms);byName.put(key,event);}
                event.feeds.add(ch);
            }
            if(sports||found)channels.add(ch);
        }
        events.addAll(byName.values());Collections.sort(events,(a,b)->Long.compare(a.start,b.start));
        root=column();root.setBackgroundColor(INK);FrameLayout hero=new FrameLayout(owner);root.addView(hero,-1,dp(128));
        ImageView art=new ImageView(owner);art.setScaleType(ImageView.ScaleType.CENTER_CROP);art.setImageResource(R.drawable.ice);hero.addView(art,-1,-1);
        LinearLayout headline=column();headline.setPadding(dp(24),dp(15),dp(20),0);headline.setBackground(new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,new int[]{0xf009090c,0x1109090c}));
        hero.addView(headline,-1,-1);headline.addView(label("STREAMNOVA  /  SPORTS",13,WHITE,true));
        TextView feature=label(events.isEmpty()?"Match centre":events.get(0).name,32,WHITE,true);feature.setSingleLine(true);headline.addView(feature);
        if(!events.isEmpty())headline.addView(action("Match details",()->choose(events.get(0))),dp(130),dp(35));
        HorizontalScrollView rail=new HorizontalScrollView(owner);LinearLayout options=new LinearLayout(owner);rail.addView(options);root.addView(rail);
        for(String name:LEAGUES)item(options,action(name,()->{league=name;page=0;render();}),Math.max(62,name.length()*9+16),38);
        more=label("",17,WHITE,true);root.addView(more,-1,dp(32));
        ScrollView scroll=new ScrollView(owner);rows=column();scroll.addView(rows);root.addView(scroll);render();
    }
    private void render(){
        rows.removeAllViews();more.setText("   "+league+"   /   Events and channels");
        Pattern filter=Pattern.compile(ALIASES[Arrays.asList(LEAGUES).indexOf(league)],Pattern.CASE_INSENSITIVE);
        int count=0;long now=System.currentTimeMillis();
        for(Event e:events)if(filter.matcher(e.terms).find()){
            if(count/12==page){String time=e.start==Long.MAX_VALUE?"Event channel":e.start<=now?"LIVE":android.text.format.DateFormat.getTimeFormat(owner).format(new Date(e.start));
                add(time+"     "+e.name+"    ·    "+e.feeds.size()+" feed"+(e.feeds.size()==1?"":"s"),()->choose(e));}count++;
        }
        for(Models.Channel c:channels)if(filter.matcher(c.name+" "+category.get(c.categoryId)).find()){
            if(count/12==page)add(c.name+"     ·     Live channel",()->watch.play(c));count++;
        }
        if(count==0)rows.addView(label("No listings for "+league,17,MIST,false));
        if(page>0)add("Previous page",()->{page--;render();});if((page+1)*12<count)add("Next page",()->{page++;render();});
    }
    private void add(String name,Runnable fn){TextView t=action(name,fn);t.setGravity(Gravity.CENTER_VERTICAL);t.setPadding(dp(24),0,dp(12),0);rows.addView(t,-1,dp(44));}
    void choose(Event e){
        String[] labels=new String[e.feeds.size()];for(int i=0;i<labels.length;i++){Models.Channel c=e.feeds.get(i);labels[i]=c.name+"   ·   "+category.get(c.categoryId);}
        int art=e.terms.toLowerCase(Locale.ROOT).matches(".*(nhl|hockey|leafs|bruins).*")?R.drawable.ice:R.drawable.stadium;
        DetailSheet sheet=new DetailSheet(owner,"Sports",e.name,"Choose broadcast","",art);
        for(int i=0;i<labels.length;i++){final Models.Channel ch=e.feeds.get(i);sheet.option(labels[i],()->watch.play(ch));}
        sheet.show();
    }
}
