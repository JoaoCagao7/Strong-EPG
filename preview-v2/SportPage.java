package net.streamnova.tv;

import android.app.*;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.*;
import android.widget.*;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import java.util.*;
import java.util.regex.Pattern;

/** Discover events by airtime. The index is built by the activity's cancellable sports worker. */
final class SportPage extends TvDesign {
    enum Sport {
        ALL("All sports",R.drawable.sport_arena,""),
        NFL("NFL",R.drawable.sport_football,"nfl|american football|super bowl"),
        NHL("NHL",R.drawable.ice,"nhl|hockey|stanley cup"),
        F1("F1",R.drawable.sport_racing,"formula (?:one|1)|f1|grand prix"),
        SOCCER("Soccer",R.drawable.stadium,"soccer|futebol|premier league|epl|la liga|laliga|serie a|ligue 1|primeira liga|liga portugal|uefa|benfica|porto"),
        PT("Portuguese Sports",R.drawable.stadium,""),
        NBA("NBA",R.drawable.sport_basketball,"nba|basketball"),
        MLB("MLB",R.drawable.sport_baseball,"mlb|baseball");
        final String title; final int art; final Pattern pattern;
        Sport(String title,int art,String expr){this.title=title;this.art=art;pattern=word(expr);}
    }
    private static Pattern word(String expr){return Pattern.compile("\\b(?:"+expr+")\\b",Pattern.CASE_INSENSITIVE);}
    static final Pattern SPORTS=word("sports?|desportes?|desportos?|tsn|sportsnet|espn|dazn|nhl|nba|nfl|mlb|f1|soccer|hockey|football|futebol|ppv");
    static final Pattern MATCH=Pattern.compile("(?i)\\b(?:vs?\\.?|versus|at|grand prix|qualifying|sprint|fight night)\\b| (?:@|x) ");
    private static final Pattern PORTUGAL=word("pt|prt|portugal|portuguese|português");
    private static final Pattern PT_CHANNEL=word("dazn\\s*\\d*|eleven\\s*sports?\\s*\\d*|sport\\s*tv(?:\\s*\\d+|plus|nba)?|rtp\\s*[12]|benfica\\s*tv\\d*|btv");
    private static final Pattern PT_UNIQUE=word("rtp\\s*[12]|benfica\\s*tv");
    private static final Pattern GENERAL=word("rtp\\s*[12]");
    private static final Pattern EVENT=word("race|practice|qualifying|sprint|corrida|treinos?|qualificação|playoffs?|final|semifinal|grande prémio");
    private static final Pattern EXCLUDE=word("rebroadcast|replay|highlights|resumos?|repetição|antevisão|estúdio|magazine|preview|postgame|pregame");
    private static final Pattern KEY=Pattern.compile("[^\\p{L}\\p{N}]+");
    private static final Pattern VERSUS=Pattern.compile("(?i)\\s+(?:v\\.?|vs\\.?|x|versus)\\s+");
    private static final Pattern LIVE_SUFFIX=Pattern.compile("(?i)\\s*\\((?:direto|live|directo)\\)\\s*$");
    private static final Pattern CRICKET=word("cricket|indian premier league|tata ipl|ipl|t20|rajasthan royals|super kings");
    private static final Pattern ROUND=Pattern.compile("(?i)\\s*\\((?:MW|matchweek|matchday)\\s*(\\d+)\\)");
    private static final Pattern LEAGUE_SUFFIX=Pattern.compile("(?i)\\s+[-–:]\\s*(?:english premier league|premier league|epl|la\\s?liga|serie a|(?:uefa )?(?:champions|europa(?: conference)?|conference) league)(?:\\s+\\d{4}(?:[/–-]\\d{2,4})?)?\\s*$");
    private static final Pattern[] COMPETITIONS={
        word("uefa (?:europa )?conference league|(?:europa )?conference league|uecl|liga conferência"),
        word("(?:uefa )?europa league|uel|liga europa"),
        word("(?:uefa )?champions league|ucl|liga dos campeões|ligue des champions"),
        word("uefa"),word("premier league|epl"),word("la liga|laliga"),word("serie a"),
        word("primeira liga|liga portugal(?!\\s*(?:2|ii)\\b)|liga betclic|liga nos|liga bwin"),
        word("nfl|super bowl"),word("nhl|stanley cup"),word("mlb|major league baseball"),
        word("nba"),word("f1|formula (?:one|1)"),word("ligue 1")
    };
    private static final String[] LABELS={"Conference League","Europa League","Champions League","UEFA","Premier League","La Liga","Serie A","Liga Portugal","NFL","NHL","MLB","NBA","F1","Ligue 1"};
    private static final int[] BADGES={R.drawable.badge_uecl,R.drawable.badge_uel,R.drawable.badge_ucl,R.drawable.badge_uefa,
        R.drawable.badge_epl,R.drawable.badge_laliga,R.drawable.badge_seriea,R.drawable.badge_portugal,R.drawable.badge_nfl,
        R.drawable.badge_nhl,R.drawable.badge_mlb,R.drawable.badge_nba,R.drawable.badge_f1,0};
    private static String competition(String text){
        if(CRICKET.matcher(text).find())return "";
        for(int i=0;i<COMPETITIONS.length;i++)if(COMPETITIONS[i].matcher(text).find())return LABELS[i];
        return "";
    }
    private static boolean european(String league){
        return league.equals("UEFA")||league.equals("Conference League")||league.equals("Europa League")||league.equals("Champions League");
    }
    private static final Pattern TITLE_SEPARATOR=Pattern.compile("\\s[-–]\\s|:\\s+");
    static String displayTitle(String raw){
        String name=LIVE_SUFFIX.matcher(raw).replaceFirst("").trim();
        name=ROUND.matcher(LEAGUE_SUFFIX.matcher(name).replaceFirst("")).replaceAll("").trim();
        java.util.regex.Matcher sep=TITLE_SEPARATOR.matcher(name);
        if(sep.find()&&VERSUS.matcher(name.substring(sep.end())).find()&&!VERSUS.matcher(name.substring(0,sep.start())).find())
            name=name.substring(sep.end());
        return VERSUS.matcher(name).replaceAll(" vs ");
    }
    static final class Event{
        final String name,raw,round;final long start,end;final List<Models.Channel> feeds=new ArrayList<>();
        final Set<String> leagues=new HashSet<>();
        final EnumSet<Sport> sports=EnumSet.noneOf(Sport.class);
        Event(String title,long start,long end){
            raw=title;name=displayTitle(title);this.start=start;this.end=end;
            java.util.regex.Matcher match=ROUND.matcher(title);
            round=match.find()?"Matchweek "+match.group(1):"";
        }
        List<String> clubs=Collections.emptyList();
        void resolve(){
            String league=leagues.contains("Champions League")?"Champions League":caption();
            clubs=VenueMap.clubs(name,league);
        }
        int special(){
            if(leagues.contains("Champions League"))return R.drawable.match_ucl;
            return primary()==Sport.F1?R.drawable.match_f1:0;
        }
        boolean matchesLeague(String filter){
            if("All soccer".equals(filter)||leagues.contains(filter))return true;
            if("UEFA".equals(filter))for(String league:leagues)if(european(league))return true;
            return false;
        }
        int badge(){
            if(leagues.size()!=1)return 0;
            String label=leagues.iterator().next();
            for(int i=0;i<LABELS.length;i++)if(LABELS[i].equals(label))return BADGES[i];
            return 0;
        }
        Sport primary(){for(Sport s:sports)if(s!=Sport.PT)return s;return sports.contains(Sport.PT)?Sport.PT:Sport.ALL;}
        String caption(){if(leagues.size()==1)return leagues.iterator().next();if(sports.contains(Sport.PT)&&primary()==Sport.SOCCER)return Sport.PT.title;return primary()==Sport.ALL?"Sports":primary().title;}
    }
    static final class Index {
        final List<Event> events=new ArrayList<>();
        final List<Models.Channel> channels=new ArrayList<>(),portugueseChannels=new ArrayList<>();
        final Map<String,String> category=new HashMap<>();
        boolean isPortugueseChannel(Models.Channel ch){
            String station=ch.name+" "+ch.epgId;
            return PT_UNIQUE.matcher(ch.name).find()||
                (PORTUGAL.matcher(station+" "+category.get(ch.categoryId)).find()&&PT_CHANNEL.matcher(station).find());
        }
        Index(){}
        Index(Models.Lineup lineup,Set<String> hidden,GuideRepository guide){
            for(Models.Category c:lineup.categories)category.put(c.id,c.name);
            Map<String,Event> merged=new LinkedHashMap<>(),unconfirmed=new LinkedHashMap<>();
            Map<String,String> recent=new HashMap<>();
            Set<String> scheduledNames=new HashSet<>();long now=System.currentTimeMillis();
            for(Models.Channel ch:lineup.channels){
                if(Thread.currentThread().isInterrupted())return;
                if(hidden.contains(ch.categoryId))continue;
                List<Models.Programme> list=guide.forChannel(ch);if(list==null)list=Collections.emptyList();
                String source=ch.name+" "+category.get(ch.categoryId)+" "+ch.epgId;
                if(SportsFilter.fight(ch.name+" "+ch.epgId)||Discovery.adult(ch.name)||Discovery.adult(category.get(ch.categoryId)))continue;
                boolean pt=isPortugueseChannel(ch);
                if(pt)portugueseChannels.add(ch);
                boolean general=GENERAL.matcher(ch.name+" "+ch.epgId).find();
                EnumSet<Sport> base=classify(source);
                boolean sportsSource=pt||!base.isEmpty()||SPORTS.matcher(source).find();
                String sourceCompetition=competition(source);
                boolean used=false;
                for(Models.Programme p:list){
                    if(p.end<=now||p.start>now+86400000L||EXCLUDE.matcher(p.title).find()||CRICKET.matcher(p.title).find())continue;
                    if(SportsFilter.fight(p.title)||Discovery.adult(p.title))continue;
                    boolean match=MATCH.matcher(p.title).find();
                    if(!match&&!EVENT.matcher(p.title).find()&&!(sportsSource&&p.title.contains(" - ")&&!general&&p.description!=null&&SPORTS.matcher(p.description).find()))continue;
                    EnumSet<Sport> tags=classify(p.title);
                    String league=competition(p.title);
                    if(european(league)||league.equals("Liga Portugal"))tags.add(Sport.SOCCER);
                    if((general||!sportsSource)&&tags.isEmpty()&&!SPORTS.matcher(p.title+" "+p.description).find()){
                        continue;
                    }
                    if(pt)tags.add(Sport.PT);
                    if(tags.isEmpty()||(tags.size()==1&&tags.contains(Sport.PT)))tags.addAll(base);
                    if(tags.contains(Sport.NBA)&&!SportsFilter.nba(p.title,ch.name+" "+ch.epgId))continue;
                    String display=displayTitle(p.title);
                    String titleKey=KEY.matcher(VERSUS.matcher(display.toLowerCase(Locale.ROOT)).replaceAll(" vs ")).replaceAll(" ").trim();
                    scheduledNames.add(titleKey);
                    String key=titleKey+"|"+p.start;
                    // Match the same fixture across feeds whose start times differ slightly.
                    String prior=recent.get(titleKey);
                    if(prior!=null&&Math.abs(merged.get(prior).start-p.start)<=120000)key=prior;
                    recent.put(titleKey,key);
                    Event e=merged.get(key);if(e==null){e=new Event(p.title,p.start,p.end);merged.put(key,e);}
                    if(league.isEmpty()&&(tags.isEmpty()||base.containsAll(tags)||tags.equals(EnumSet.of(Sport.PT))))league=sourceCompetition;
                    if(!league.isEmpty()){
                        e.leagues.add(league);
                        if(european(league)||league.equals("Premier League")||league.equals("La Liga")||league.equals("Serie A")||league.equals("Ligue 1")||league.equals("Liga Portugal"))tags.add(Sport.SOCCER);
                    }
                    e.sports.addAll(tags);if(!e.feeds.contains(ch))e.feeds.add(ch);used=true;
                }
                if(!used&&sportsSource&&list.isEmpty()&&!SportsFilter.unverified(source)&&!CRICKET.matcher(source).find()&&MATCH.matcher(ch.name).find()){
                    if(base.contains(Sport.NBA)&&!SportsFilter.nba(ch.name,source))continue;
                    for(String fragment:ch.name.split("[|]")){
                        if(!VERSUS.matcher(fragment).find()&&!fragment.contains(" @ "))continue;
                        String title=displayTitle(fragment);String key=KEY.matcher(title.toLowerCase(Locale.ROOT)).replaceAll(" ").trim();
                        Event e=unconfirmed.get(key);
                        if(e==null){e=new Event(fragment,Long.MAX_VALUE,Long.MAX_VALUE);unconfirmed.put(key,e);}
                        if(!sourceCompetition.isEmpty())e.leagues.add(sourceCompetition);
                        e.feeds.add(ch);e.sports.addAll(base);if(pt)e.sports.add(Sport.PT);
                        used=true;break;
                    }
                }
                if(used||pt)channels.add(ch);
            }
            for(Map.Entry<String,Event> entry:unconfirmed.entrySet())if(!scheduledNames.contains(entry.getKey()))events.add(entry.getValue());
            events.addAll(merged.values());Collections.sort(events,(a,b)->Long.compare(a.start,b.start));
        }
        private EnumSet<Sport> classify(String text){
            EnumSet<Sport> result=EnumSet.noneOf(Sport.class);
            for(Sport s:Sport.values())if(s!=Sport.ALL&&s!=Sport.PT&&s.pattern.matcher(text).find())result.add(s);
            return result;
        }
    }

    final MainActivity owner;final List<Event> events;final LinearLayout root;
    final Index index;final PreviewHome.Watch watch;
    private final LinearLayout filters,body,soccerBar;
    private HorizontalScrollView leaguesStrip;
    String subleague="All soccer";
    private final ScrollView scroll;
    private final Map<Sport,TextView> buttons=new EnumMap<>(Sport.class);
    Sport selected=Sport.ALL;
    boolean mine;
    private final TextView myTeams;
    // Every visible content row participates exactly once in vertical D-pad travel.
    private final List<View> levels=new ArrayList<>();
    private final Map<View,View> last=new IdentityHashMap<>();
    private int activeLevel(){
        for(int i=0;i<levels.size();i++)if(levels.get(i).hasFocus())return i;
        return -1;
    }
    private boolean enterLevel(int i){
        if(i<0||i>=levels.size())return false;
        View target=levels.get(i),prior=last.get(target);
        if(prior!=null&&prior.getParent()==target&&prior.requestFocus())return true;
        if(target==filters)return (mine?myTeams:buttons.get(selected)).requestFocus();
        if(target==soccerBar){
            for(int j=0;j<soccerBar.getChildCount();j++){
                TextView league=(TextView)soccerBar.getChildAt(j);
                if(subleague.contentEquals(league.getText()))return league.requestFocus();
            }
        }
        if(target instanceof RecyclerView){
            RecyclerView row=(RecyclerView)target;
            if(row.getChildCount()==0)return false;
            return row.getChildAt(0).requestFocus();
        }
        return target.requestFocus();
    }
    private void vertical(int step){
        int at=activeLevel();
        if(at<0){enterLevel(0);return;}
        View current=levels.get(at);
        if(current instanceof ViewGroup)last.put(current,((ViewGroup)current).getFocusedChild());
        int next=at+step;
        if(next<0||next>=levels.size())return;
        if(!enterLevel(next))root.postOnAnimation(()->{if(activeLevel()==at)enterLevel(next);});
        if(levels.get(next)==filters||levels.get(next)==soccerBar)scrollTop();
    }
    private final Runnable tick=()->render();
    SportPage(MainActivity owner,Index data,PreviewHome.Watch watch,Sport initialSport,String initialLeague){
        super(owner);selected=initialSport;subleague=initialLeague;this.owner=owner;index=data;events=data.events;this.watch=watch;
        root=new LinearLayout(owner){
            @Override public boolean dispatchKeyEvent(KeyEvent e){
                int key=e.getKeyCode();
                if(key==KeyEvent.KEYCODE_DPAD_DOWN||key==KeyEvent.KEYCODE_DPAD_UP){
                    if(e.getAction()==KeyEvent.ACTION_DOWN)vertical(key==KeyEvent.KEYCODE_DPAD_DOWN?1:-1);
                    return true;
                }
                return super.dispatchKeyEvent(e);
            }
        };
        root.setOrientation(LinearLayout.VERTICAL);
        HorizontalScrollView strip=new HorizontalScrollView(owner);strip.setHorizontalScrollBarEnabled(false);
        strip.setBackground(Glass.surface(context,0xdd29232a,0xd7101013,0x30ffffff,17));filters=new LinearLayout(owner);filters.setPadding(dp(16),dp(3),dp(8),dp(3));strip.addView(filters);root.addView(strip,-1,dp(37));
        mine="My Teams".equals(initialLeague);
        myTeams=action("My Teams",()->{mine=true;selected=Sport.ALL;subleague="My Teams";scrollTop();render();});
        myTeams.setSingleLine();myTeams.setPadding(dp(11),0,dp(11),0);filters.addView(myTeams,-2,-1);
        for(Sport sport:Sport.values()){
            if(sport==Sport.PT)continue;
            TextView btn=action(sport.title,()->{mine=false;selected=sport;subleague="All soccer";scrollTop();render();});
            btn.setSingleLine();btn.setPadding(dp(11),0,dp(11),0);buttons.put(sport,btn);filters.addView(btn,-2,-1);
        }
        soccerBar=new LinearLayout(owner);soccerBar.setPadding(dp(16),0,0,0);leaguesStrip=new HorizontalScrollView(owner);leaguesStrip.setHorizontalScrollBarEnabled(false);
        leaguesStrip.addView(soccerBar);root.addView(leaguesStrip,-1,dp(39));
        for(String name:new String[]{"All soccer","Premier League","La Liga","Serie A","Ligue 1","Liga Portugal","UEFA","Champions League"}){
            TextView button=action(name,()->{subleague=name;scrollTop();render();});button.setSingleLine();button.setPadding(dp(15),0,dp(15),0);
            if(name.equals("Liga Portugal")){
                android.graphics.drawable.Drawable logo=owner.getDrawable(R.drawable.badge_portugal).mutate();
                logo.setBounds(0,0,dp(23),dp(23));button.setCompoundDrawables(logo,null,null,null);button.setCompoundDrawablePadding(dp(5));
            }
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-2,dp(36));lp.rightMargin=dp(6);soccerBar.addView(button,lp);
        }
        scroll=new ScrollView(owner);scroll.setVerticalScrollBarEnabled(false);body=column();scroll.addView(body);root.addView(scroll);
        root.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener(){
            public void onViewDetachedFromWindow(View v){v.removeCallbacks(tick);}
            public void onViewAttachedToWindow(View v){
                render();
                v.post(()->{
                    if(!v.isAttachedToWindow())return;
                    TextView current=mine?myTeams:buttons.get(selected);
                    current.setFocusableInTouchMode(true);current.requestFocus();
                });
            }
        });
    }
    private void scrollTop(){scroll.scrollTo(0,0);}
    private String clock(long t){return android.text.format.DateFormat.getTimeFormat(owner).format(new Date(t));}
    private boolean today(long t){
        Calendar day=Calendar.getInstance(),other=(Calendar)day.clone();other.setTimeInMillis(t);
        return day.get(Calendar.YEAR)==other.get(Calendar.YEAR)&&day.get(Calendar.DAY_OF_YEAR)==other.get(Calendar.DAY_OF_YEAR);
    }
    private void render(){
        int restore=body.hasFocus()?activeLevel():-1;
        root.removeCallbacks(tick);body.removeAllViews();
        levels.clear();last.clear();levels.add(filters);
        if(selected==Sport.SOCCER)levels.add(soccerBar);
        TeamPrefs pref=new TeamPrefs(owner);
        focus(myTeams,mine?0xffaa1530:INK);
        if(mine){
            TextView manage=action("Manage teams   ·   "+pref.picks.size()+" followed   ·   Reminders "+pref.lead(),()->pref.edit(owner,this::render));
            body.addView(manage,-1,dp(39));levels.add(manage);
        }
        for(Sport s:buttons.keySet())focus(buttons.get(s),!mine&&s==selected?0xffaa1530:INK);
        leaguesStrip.setVisibility(selected==Sport.SOCCER?View.VISIBLE:View.GONE);
        for(int i=0;i<soccerBar.getChildCount();i++){
            TextView button=(TextView)soccerBar.getChildAt(i);focus(button,subleague.contentEquals(button.getText())?0xff9b1528:INK);
        }
        long now=System.currentTimeMillis(),next=Long.MAX_VALUE;
        List<Event> live=new ArrayList<>(),later=new ArrayList<>(),tomorrow=new ArrayList<>(),unscheduled=new ArrayList<>();
        Calendar boundary=Calendar.getInstance();boundary.add(Calendar.DATE,1);boundary.set(Calendar.HOUR_OF_DAY,0);boundary.set(Calendar.MINUTE,0);boundary.set(Calendar.SECOND,0);boundary.set(Calendar.MILLISECOND,0);
        long tomorrowStarts=boundary.getTimeInMillis();
        for(Event e:events){
            if(mine&&!pref.follows(e)&&!pref.league(e))continue;
            if(e.end<=now||(selected!=Sport.ALL&&!e.sports.contains(selected)))continue;
            if(selected==Sport.SOCCER&&!e.matchesLeague(subleague))continue;
            if(e.start==Long.MAX_VALUE){unscheduled.add(e);continue;}
            if(e.start<=now){live.add(e);next=Math.min(next,e.end);}
            else{(e.start<tomorrowStarts?later:tomorrow).add(e);next=Math.min(next,e.start);}
        }
        boolean onAir=!live.isEmpty();
        Event feature=onAir?live.remove(0):!later.isEmpty()?later.remove(0):!tomorrow.isEmpty()?tomorrow.remove(0):!unscheduled.isEmpty()?unscheduled.remove(0):null;
        hero(feature,onAir);
        shelf("On now",live,true);shelf("Later today",later,false);shelf("Tomorrow",tomorrow,false);shelf("Time unconfirmed",unscheduled,false);
        if(selected==Sport.SOCCER&&subleague.equals("Liga Portugal"))portugueseShelf();
        if(restore>=0)root.post(()->{
            if(root.isAttachedToWindow())enterLevel(Math.min(restore,levels.size()-1));
        });
        if(next!=Long.MAX_VALUE&&root.isAttachedToWindow()){
            Calendar midnight=Calendar.getInstance();midnight.add(Calendar.DATE,1);midnight.set(Calendar.HOUR_OF_DAY,0);midnight.set(Calendar.MINUTE,0);midnight.set(Calendar.SECOND,0);
            root.postDelayed(tick,Math.max(1000,Math.min(next,midnight.getTimeInMillis())-now+50));
        }
    }
    private ImageView photo(FrameLayout frame,int image){
        ImageView art=new ImageView(owner);art.setScaleType(ImageView.ScaleType.CENTER_CROP);art.setImageResource(image);
        frame.addView(art,-1,-1);return art;
    }
    private void shade(FrameLayout frame,GradientDrawable.Orientation direction,int... colours){
        View shade=new View(owner);shade.setBackground(new GradientDrawable(direction,colours));frame.addView(shade,-1,-1);
    }
    private void hero(Event e,boolean live){
        FrameLayout frame=new FrameLayout(owner);body.addView(frame,-1,dp(192));
        if(e!=null&&e.special()!=0)photo(frame,e.special());
        else frame.setBackground(new MatchArt(context,e));
        shade(frame,GradientDrawable.Orientation.LEFT_RIGHT,INK,0xc009090c,0x0809090c);
        LinearLayout copy=column();copy.setGravity(Gravity.CENTER_VERTICAL);copy.setPadding(dp(25),0,dp(20),0);
        frame.addView(copy,dp(owner.getResources().getConfiguration().screenWidthDp*2/3),-1);
        if(e==null){
            copy.addView(label(mine?"My Teams":selected.title,15,ICE,true));
            copy.addView(label("No scheduled events",31,WHITE,true));
            String hint=mine?"Choose teams or competitions above to follow their broadcasts.":selected==Sport.SOCCER&&subleague.equals("Liga Portugal")&&!index.portugueseChannels.isEmpty()
                ?"Choose a Portuguese channel below.":"Choose another sport or explore the TV guide.";
            copy.addView(label(hint,16,MIST,false));return;
        }
        LinearLayout brand=new LinearLayout(owner);brand.setGravity(Gravity.CENTER_VERTICAL);
        if(e.badge()!=0){
            ImageView mark=new ImageView(owner);setBadge(mark,e.badge());mark.setScaleType(ImageView.ScaleType.FIT_CENTER);
            brand.addView(mark,dp(42),dp(31));
        }
        TextView competition=label(e.caption().toUpperCase(Locale.ROOT),14,WHITE,true);
        if(e.badge()==0)brand.addView(competition);copy.addView(brand);
        TextView title=label(e.name,33,WHITE,true);title.setMaxLines(2);title.setTypeface(Typeface.DEFAULT_BOLD);copy.addView(title);
        String airtime=live?"LIVE   •   "+clock(e.start)+" – "+clock(e.end):e.start==Long.MAX_VALUE?"Schedule unconfirmed":(today(e.start)?"Today":"Tomorrow")+"   •   "+clock(e.start);
        copy.addView(label(airtime+(e.round.isEmpty()?"":"   •   "+e.round),15,live?ICE:WHITE,true));
        TextView open=action(live?"Watch event":"Event details",()->choose(e));focus(open,0xffaf1029);
        copy.addView(open,dp(145),dp(38));
        levels.add(open);
    }
    private void shelf(String heading,List<Event> entries,boolean live){
        if(entries.isEmpty())return;
        TextView text=label(heading,21,WHITE,true);text.setPadding(dp(20),0,0,0);body.addView(text,-1,dp(34));
        RecyclerView row=new RecyclerView(owner);row.setPadding(dp(16),0,dp(16),0);row.setClipToPadding(false);
        row.setLayoutManager(new LinearLayoutManager(owner,LinearLayoutManager.HORIZONTAL,false));row.setItemAnimator(null);
        row.setAdapter(new Cards(entries,live,heading));body.addView(row,-1,dp(110));levels.add(row);
    }
    private void portugueseShelf(){
        if(index.portugueseChannels.isEmpty())return;
        TextView title=label("Portuguese channels",21,WHITE,true);title.setPadding(dp(20),0,0,0);body.addView(title,-1,dp(34));
        RecyclerView row=new RecyclerView(owner);row.setPadding(dp(16),0,dp(16),0);row.setClipToPadding(false);
        row.setLayoutManager(new LinearLayoutManager(owner,LinearLayoutManager.HORIZONTAL,false));
        row.setAdapter(new RecyclerView.Adapter<ChannelTile>(){
            public int getItemCount(){return index.portugueseChannels.size();}
            public ChannelTile onCreateViewHolder(ViewGroup parent,int type){return new ChannelTile();}
            public void onBindViewHolder(ChannelTile tile,int i){
                Models.Channel ch=index.portugueseChannels.get(i);tile.text.setText(ch.display);tile.text.setOnClickListener(v->watch.play(ch));
            }
        });
        body.addView(row,-1,dp(50));levels.add(row);
    }
    private final class ChannelTile extends RecyclerView.ViewHolder{
        final TextView text;
        ChannelTile(){super(action("",()->{}));text=(TextView)itemView;text.setMaxLines(2);
            RecyclerView.LayoutParams lp=new RecyclerView.LayoutParams(dp(168),-1);lp.rightMargin=dp(8);text.setLayoutParams(lp);}
    }
    private void setBadge(ImageView view,int badge){
        view.setImageResource(badge);view.clearColorFilter();
        if(badge==R.drawable.badge_epl||badge==R.drawable.badge_laliga||badge==R.drawable.badge_ucl||
                badge==R.drawable.badge_uefa||badge==R.drawable.badge_uecl||badge==R.drawable.badge_nba)
            view.setColorFilter(WHITE,android.graphics.PorterDuff.Mode.SRC_IN);
        // The Europa lockup combines orange artwork with black lettering.
        if(badge==R.drawable.badge_uel)view.setColorFilter(0xffffab55,android.graphics.PorterDuff.Mode.SRC_IN);
    }
    private final class Tile extends RecyclerView.ViewHolder{
        final ImageView picture;final View divider;final TextView meta,title;final FrameLayout frame;
        Tile(FrameLayout card){
            super(card);frame=card;focus(card,0xff1d2028);
            LinearLayout row=new LinearLayout(owner);row.setGravity(Gravity.CENTER_VERTICAL);row.setPadding(dp(11),dp(6),dp(10),dp(6));card.addView(row,-1,-1);
            picture=new ImageView(owner);picture.setScaleType(ImageView.ScaleType.FIT_CENTER);
            picture.setPadding(dp(5),dp(6),dp(5),dp(6));
            row.addView(picture,dp(69),dp(65));divider=new View(owner);divider.setBackgroundColor(0x44ffffff);row.addView(divider,dp(1),dp(48));
            LinearLayout copy=column();copy.setGravity(Gravity.CENTER_VERTICAL);copy.setPadding(dp(10),0,0,0);
            row.addView(copy,new LinearLayout.LayoutParams(0,-1,1));meta=label("",12,MIST,true);meta.setMaxLines(2);
            title=label("",17,WHITE,true);title.setMaxLines(3);copy.addView(title);copy.addView(meta);
            RecyclerView.LayoutParams lp=new RecyclerView.LayoutParams(dp((owner.getResources().getConfiguration().screenWidthDp-60)/3),-1);lp.rightMargin=dp(8);card.setLayoutParams(lp);
        }
    }
    private final class Cards extends RecyclerView.Adapter<Tile>{
        final List<Event> entries;final boolean live;
        final String heading;
        Cards(List<Event> entries,boolean live,String heading){this.entries=entries;this.live=live;this.heading=heading;}
        public int getItemCount(){return entries.size();}
        public Tile onCreateViewHolder(ViewGroup parent,int type){return new Tile(new FrameLayout(owner));}
        public void onBindViewHolder(Tile tile,int pos){
            Event e=entries.get(pos);int badge=e.badge();setBadge(tile.picture,badge);tile.divider.setVisibility(badge==0?View.GONE:View.VISIBLE);tile.picture.setVisibility(badge==0?View.GONE:View.VISIBLE);
            tile.meta.setText((live?"LIVE   •   ":e.start==Long.MAX_VALUE?"":clock(e.start)+"   •   ")+e.caption());
            tile.title.setText(e.name);tile.frame.setContentDescription(heading+", "+e.name);tile.frame.setOnClickListener(v->choose(e));
        }
    }
    void choose(Event e){
        boolean live=e.start<=System.currentTimeMillis()&&e.end>System.currentTimeMillis();
        boolean selectable=live||e.start==Long.MAX_VALUE;
        String info=live?"Choose broadcast":e.start==Long.MAX_VALUE?"Schedule unconfirmed • Available channels":(today(e.start)?"Today":"Tomorrow")+"   •   "+clock(e.start);
        if(!e.raw.equals(e.name))info+="\n"+e.raw;
        if(selectable&&e.feeds.size()>20){
            String[] labels=new String[e.feeds.size()];for(int i=0;i<labels.length;i++)labels[i]=feedName(e.feeds.get(i));
            new AlertDialog.Builder(owner).setTitle(e.raw).setItems(labels,(d,i)->watch.play(e.feeds.get(i))).setNegativeButton("Back",null).show();return;
        }
        DetailSheet sheet=new DetailSheet(owner,e.caption(),e.name,info,"",e.special());
        if(e.special()==0)sheet.match(e);
        if(selectable)for(Models.Channel ch:e.feeds)sheet.option(feedName(ch),()->watch.play(ch));
        sheet.show();
    }
    private String feedName(Models.Channel ch){return ch.display+"   ·   "+index.category.get(ch.categoryId);}
}
