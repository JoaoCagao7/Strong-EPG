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
    static final class Index {
        final List<Event> events=new ArrayList<>();
        final List<Models.Channel> channels=new ArrayList<>();
        final Map<String,String> category=new HashMap<>();
        final List<List<Event>> leagueEvents=new ArrayList<>();
        final List<List<Models.Channel>> leagueChannels=new ArrayList<>();
        Index(Models.Lineup lineup,Set<String> hidden,GuideRepository guide){
            for(Models.Category cat:lineup.categories)category.put(cat.id,cat.name);
            long now=System.currentTimeMillis();Map<String,Event> byName=new LinkedHashMap<>();
            for(Models.Channel ch:lineup.channels){
                if(Thread.currentThread().isInterrupted())return;
                if(hidden.contains(ch.categoryId))continue;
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
            leagueEvents.add(events);leagueChannels.add(channels);
            for(int i=1;i<ALIASES.length;i++){
                Pattern filter=Pattern.compile(ALIASES[i],Pattern.CASE_INSENSITIVE);
                List<Event> matches=new ArrayList<>();List<Models.Channel> stations=new ArrayList<>();
                for(Event e:events)if(filter.matcher(e.terms).find())matches.add(e);
                for(Models.Channel c:channels){
                    if(Thread.currentThread().isInterrupted())return;
                    if(filter.matcher(c.name+" "+category.get(c.categoryId)).find())stations.add(c);
                }
                leagueEvents.add(matches);leagueChannels.add(stations);
            }
        }
    }
    final MainActivity owner;
    final Index index;
    final List<Event> events;
    final List<Models.Channel> channels;
    final Map<String,String> category;
    final LinearLayout root,rows;
    final TextView more;
    final PreviewHome.Watch watch;
    String league="All"; int page=0;
    boolean browseChannels;
    SportPage(MainActivity owner,Index data,PreviewHome.Watch watch){
        super(owner);index=data;this.owner=owner;this.watch=watch;
        events=data.events;channels=data.channels;category=data.category;
        root=column();root.setBackgroundColor(INK);FrameLayout hero=new FrameLayout(owner);root.addView(hero,-1,dp(128));
        ImageView art=new ImageView(owner);art.setScaleType(ImageView.ScaleType.CENTER_CROP);art.setImageResource(R.drawable.ice);hero.addView(art,-1,-1);
        LinearLayout headline=column();headline.setPadding(dp(24),dp(15),dp(20),0);headline.setBackground(new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,new int[]{0xf009090c,0x1109090c}));
        hero.addView(headline,-1,-1);headline.addView(label("STREAMNOVA  /  SPORTS",13,WHITE,true));
        TextView feature=label(events.isEmpty()?"Match centre":events.get(0).name,32,WHITE,true);feature.setSingleLine(true);headline.addView(feature);
        if(!events.isEmpty())headline.addView(action("Match details",()->choose(events.get(0))),dp(130),dp(35));
        HorizontalScrollView rail=new HorizontalScrollView(owner);LinearLayout options=new LinearLayout(owner);rail.addView(options);root.addView(rail);
        for(String name:LEAGUES)item(options,action(name,()->{league=name;page=0;browseChannels=false;render();}),Math.max(62,name.length()*9+16),38);
        more=label("",17,WHITE,true);root.addView(more,-1,dp(32));
        ScrollView scroll=new ScrollView(owner);rows=column();scroll.addView(rows);root.addView(scroll);render();
    }
    private void render(){
        rows.removeAllViews();
        int group=Arrays.asList(LEAGUES).indexOf(league);
        List<Event> matches=index.leagueEvents.get(group);
        List<Models.Channel> stations=index.leagueChannels.get(group);
        boolean channelsOnly=browseChannels||matches.isEmpty();
        int count=channelsOnly?stations.size():matches.size();
        more.setText("   "+(league.equals("All")?"All sports":league)+"   /   "+(channelsOnly?"Channels":"Events"));
        if(!matches.isEmpty()&&!stations.isEmpty())
            add(channelsOnly?"Show events":"Browse sports channels ("+stations.size()+")",()->{browseChannels=!channelsOnly;page=0;render();});
        long now=System.currentTimeMillis();
        LinearLayout row=null;
        for(int i=page*12;i<Math.min(count,(page+1)*12);i++){
            if(i%3==0){row=new LinearLayout(owner);rows.addView(row);}
            String title,detail;Runnable open;
            if(channelsOnly){
                Models.Channel ch=stations.get(i);title=ch.name;detail=category.get(ch.categoryId);open=()->watch.play(ch);
            }else{
                Event event=matches.get(i);title=event.name;
                String time=event.start==Long.MAX_VALUE?"Event channel":event.start<=now?"Live now":android.text.format.DateFormat.getTimeFormat(owner).format(new Date(event.start));
                detail=time+"   •   "+event.feeds.size()+(event.feeds.size()==1?" broadcast":" broadcasts");
                open=()->choose(event);
            }
            LinearLayout card=column();focus(card,TILE);card.setGravity(Gravity.CENTER_VERTICAL);
            card.setPadding(dp(12),0,dp(10),0);
            TextView meta=label(detail==null?"":detail,13,ICE,true);meta.setSingleLine();card.addView(meta);
            TextView name=label(title,19,WHITE,true);name.setMaxLines(2);card.addView(name);
            card.setOnClickListener(v->open.run());
            LinearLayout.LayoutParams layout=new LinearLayout.LayoutParams(dp((owner.getResources().getConfiguration().screenWidthDp-48)/3),dp(80));
            layout.setMargins(dp(4),dp(3),dp(4),dp(3));row.addView(card,layout);
        }
        if(count==0)rows.addView(label("No listings for "+league,17,MIST,false));
        if(page>0)add("Previous page",()->{page--;render();});
        if((page+1)*12<count)add("Next page",()->{page++;render();});
    }
    private void add(String name,Runnable fn){TextView t=action(name,fn);t.setGravity(Gravity.CENTER_VERTICAL);t.setPadding(dp(24),0,dp(12),0);rows.addView(t,-1,dp(44));}
    void choose(Event e){
        String[] labels=new String[e.feeds.size()];for(int i=0;i<labels.length;i++){Models.Channel c=e.feeds.get(i);labels[i]=c.name+"   ·   "+category.get(c.categoryId);}
        if(labels.length>20){
            new AlertDialog.Builder(owner).setTitle(e.name).setItems(labels,(dialog,i)->watch.play(e.feeds.get(i))).setNegativeButton("Back",null).show();
            return;
        }
        int art=e.terms.toLowerCase(Locale.ROOT).matches(".*(nhl|hockey|leafs|bruins).*")?R.drawable.ice:R.drawable.stadium;
        DetailSheet sheet=new DetailSheet(owner,"Sports",e.name,"Choose broadcast","",art);
        for(int i=0;i<labels.length;i++){final Models.Channel ch=e.feeds.get(i);sheet.option(labels[i],()->watch.play(ch));}
        sheet.show();
    }
}
