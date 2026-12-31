package net.streamnova.tv;

import android.app.*;
import android.graphics.Typeface;
import androidx.media3.common.MediaItem;
import androidx.media3.common.Player;
import androidx.media3.exoplayer.ExoPlayer;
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
        NHL("NHL",R.drawable.ice,"nhl|pwhl|ahl|hockey|stanley cup"),
        F1("F1",R.drawable.sport_racing,"formula (?:one|1)|f1|grand prix"),
        SOCCER("Soccer",R.drawable.stadium,"soccer|futebol|mls|fifa|concacaf|copa america|premier league|epl|la liga|laliga|serie a|ligue 1|primeira liga|liga portugal|uefa|benfica|porto"),
        PT("Portuguese Sports",R.drawable.stadium,""),
        NBA("NBA",R.drawable.sport_basketball,"nba|basketball"),
        MLB("MLB",R.drawable.sport_baseball,"mlb|baseball|world series"),
        CRICKET("Cricket",0,"cricket|indian premier league|tata ipl|ipl|t20|rajasthan royals|super kings|odi cricket"),
        TENNIS("Tennis",0,"tennis|wimbledon|atp|wta|roland garros"),
        GOLF("Golf",0,"golf|pga|lpga|ryder cup|dp world tour"),
        MMA("MMA",0,"mma|ufc[0-9]*|bellator|ultimate fighting championship|fight night"),
        BOXING("Boxing",0,"boxing|boxe|heavyweight title"),
        RUGBY("Rugby",0,"rugby|six nations|nrl"),
        VOLLEYBALL("Volleyball",0,"volleyball|vôlei|voleibol"),
        RACING("Motorsport",0,"nascar|indycar|motogp|motorsports?|le mans|formula e|wrc|superbike"),
        FOOTBALL("Football",0,"cfl|ncaa football|college football|canadian football"),
        BASKETBALL("Basketball",0,"wnba|fiba|euroleague|college basketball|basketball champions league"),
        CURLING("Curling",0,"curling|brier|scotties tournament of hearts"),
        LACROSSE("Lacrosse",0,"lacrosse|nll"),
        OTHER("Other",0,"");
        String label(){
            switch(this){
                case NFL:return "Football";
                case NHL:return "Hockey";
                case NBA:return "Basketball";
                case MLB:return "Baseball";
                case F1:return "Formula 1";
                default:return title;
            }
        }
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
    private static final Pattern EVENT=word("round [0-9]+|first round|second round|third round|final round|main card|prelims|race|practice|qualifying|sprint|corrida|treinos?|qualificação|playoffs?|final|semifinal|grande prémio");
    private static final Pattern EXCLUDE=word("rebroadcast|re-run|rerun|replays?|repeat|tape delay|classic matches|classics|tba|tbd|to be announced|highlights|recap|post[ -]game|pre[ -]game|analysis|encore|delayed broadcast|resumos?|repetição|antevisão|estúdio|magazine|preview|postgame|pregame");
    private static final Pattern KEY=Pattern.compile("[^\\p{L}\\p{N}]+");
    private static final Pattern VERSUS=Pattern.compile("(?i)\\s+(?:v\\.?|vs\\.?|x|versus)\\s+");
    private static final Pattern LIVE_SUFFIX=Pattern.compile("(?i)\\s*\\((?:direto|live|directo)\\)\\s*$");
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
        if(Sport.CRICKET.pattern.matcher(text).find()||Sport.BASKETBALL.pattern.matcher(text).find()||Sport.RACING.pattern.matcher(text).find())return "";
        for(int i=0;i<COMPETITIONS.length;i++)if(COMPETITIONS[i].matcher(text).find())return LABELS[i];
        return "";
    }
    private static boolean european(String league){
        return league.equals("UEFA")||league.equals("Conference League")||league.equals("Europa League")||league.equals("Champions League");
    }
    private static final Pattern TITLE_SEPARATOR=Pattern.compile("\\s[-–·]\\s|:\\s+");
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
        boolean onAir(long now){return !feeds.isEmpty()&&start>0&&start<=now&&now<end&&end!=Long.MAX_VALUE;}
        boolean in(Sport sport){
            if(sport==Sport.ALL)return true;
            if(sport==Sport.OTHER)return sports.isEmpty()||(sports.size()==1&&sports.contains(Sport.PT));
            return sports.contains(sport)||(sport==Sport.NBA&&sports.contains(Sport.BASKETBALL))
                ||(sport==Sport.NFL&&sports.contains(Sport.FOOTBALL));
        }
        void resolve(){
            String league=leagues.contains("Champions League")?"Champions League":caption();
            // Some general sports channels only list the two teams, with no league.
            if(leagues.isEmpty()&&(primary()==Sport.NHL||primary()==Sport.NFL||primary()==Sport.NBA))
                league=primary().title;
            clubs=VenueMap.clubs(name,league);
            if(clubs.size()==2&&in(Sport.OTHER)){
                String one=VenueMap.norm(clubs.get(0)),two=VenueMap.norm(clubs.get(1));
                for(String key:VenueMap.teams.keySet()){
                    Map<String,VenueMap.Art> group=VenueMap.teams.get(key);
                    if(!group.containsKey(one)||!group.containsKey(two))continue;
                    // Infer the sport only. The same clubs can meet in a cup or in a league.
                    if("NHL".equals(key))sports.add(Sport.NHL);
                    else if("NFL".equals(key))sports.add(Sport.NFL);
                    else if("NBA".equals(key))sports.add(Sport.NBA);
                    else if(Arrays.asList("Premier League","Serie A","Ligue 1","La Liga","Liga Portugal").contains(key))sports.add(Sport.SOCCER);
                    break;
                }
            }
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
        String caption(){if(leagues.size()==1)return leagues.iterator().next();if(sports.contains(Sport.PT)&&primary()==Sport.SOCCER)return Sport.PT.title;return primary()==Sport.ALL?"Sports":primary().label();}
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
            this(lineup,hidden,guide,0,System.currentTimeMillis()+86400000L);
        }
        Index(Models.Lineup lineup,Set<String> hidden,GuideRepository guide,long from,long until){
            for(Models.Category c:lineup.categories)category.put(c.id,c.name);
            Map<String,Event> merged=new LinkedHashMap<>(),unconfirmed=new LinkedHashMap<>();
            Map<String,String> recent=new HashMap<>();
            Set<String> scheduledNames=new HashSet<>();long now=System.currentTimeMillis();
            for(Models.Channel ch:lineup.channels){
                if(Thread.currentThread().isInterrupted())return;
                if(hidden.contains(ch.categoryId))continue;
                List<Models.Programme> list=guide.forChannel(ch);if(list==null)list=Collections.emptyList();
                String source=ch.name+" "+category.get(ch.categoryId)+" "+ch.epgId;
                if(Discovery.adult(ch.name)||Discovery.adult(category.get(ch.categoryId)))continue;
                boolean pt=isPortugueseChannel(ch);
                if(pt)portugueseChannels.add(ch);
                boolean general=GENERAL.matcher(ch.name+" "+ch.epgId).find();
                EnumSet<Sport> base=classify(source);
                boolean sportsSource=pt||!base.isEmpty()||SPORTS.matcher(source).find();
                String sourceCompetition=competition(source);
                boolean used=false;
                for(Models.Programme p:list){
                    if(p.end<=now||p.start>=until||(from>now&&p.start<from)||EXCLUDE.matcher(p.title).find())continue;

                    if(p.start<=0||p.end<=p.start||p.end==Long.MAX_VALUE)continue;
                    if(Discovery.adult(p.title))continue;
                    String listing=SportsListing.label(p.title,p.subtitle==null?"":p.subtitle,p.description==null?"":p.description);
                    if(!listing.equals(p.title)&&(EXCLUDE.matcher(listing).find()||Discovery.adult(listing)))continue;
                    if(p.subtitle!=null&&EXCLUDE.matcher(p.subtitle).find())continue;
                    boolean namedSession=!listing.equals(p.title)&&listing.contains(" · ");
                    boolean match=MATCH.matcher(listing).find();
                    if(!namedSession&&!match&&!EVENT.matcher(listing).find()&&!(sportsSource&&listing.contains(" - ")&&!general&&p.description!=null&&SPORTS.matcher(p.description).find()))continue;
                    EnumSet<Sport> tags=classify(listing);
                    String league=competition(listing);
                    if(european(league)||league.equals("Liga Portugal"))tags.add(Sport.SOCCER);
                    if((general||!sportsSource)&&tags.isEmpty()&&!SPORTS.matcher(listing+" "+p.description).find()){
                        continue;
                    }
                    if(pt)tags.add(Sport.PT);
                    if(tags.isEmpty()||(tags.size()==1&&tags.contains(Sport.PT)))tags.addAll(base);
                    if(tags.contains(Sport.NBA)&&!SportsFilter.nba(listing,ch.name+" "+ch.epgId)){
                        tags.remove(Sport.NBA);
                        if(!Sport.NBA.pattern.matcher(listing).find()&&!Sport.BASKETBALL.pattern.matcher(listing).find())continue;
                        tags.add(Sport.BASKETBALL);league="";
                    }
                    String display=displayTitle(listing);
                    String titleKey=KEY.matcher(VERSUS.matcher(display.toLowerCase(Locale.ROOT)).replaceAll(" vs ")).replaceAll(" ").trim();
                    scheduledNames.add(titleKey);
                    String key=titleKey+"|"+p.start;
                    // Match the same fixture across feeds whose start times differ slightly.
                    String prior=recent.get(titleKey);
                    if(prior!=null&&Math.abs(merged.get(prior).start-p.start)<=120000)key=prior;
                    recent.put(titleKey,key);
                    Event e=merged.get(key);if(e==null){e=new Event(listing,p.start,p.end);merged.put(key,e);}
                    if(league.isEmpty()&&(tags.isEmpty()||base.containsAll(tags)||tags.equals(EnumSet.of(Sport.PT))))league=sourceCompetition;
                    if(!league.isEmpty()){
                        e.leagues.add(league);
                        if(european(league)||league.equals("Premier League")||league.equals("La Liga")||league.equals("Serie A")||league.equals("Ligue 1")||league.equals("Liga Portugal"))tags.add(Sport.SOCCER);
                    }
                    e.sports.addAll(tags);if(!e.feeds.contains(ch))e.feeds.add(ch);used=true;
                }
                if(from==0&&!used&&sportsSource&&list.isEmpty()&&!SportsFilter.unverified(source)&&MATCH.matcher(ch.name).find()){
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
        static EnumSet<Sport> classify(String text){
            EnumSet<Sport> result=EnumSet.noneOf(Sport.class);
            for(Sport s:Sport.values())if(s!=Sport.ALL&&s!=Sport.PT&&s!=Sport.OTHER&&s.pattern.matcher(text).find())result.add(s);
            if(result.contains(Sport.CRICKET)||result.contains(Sport.BASKETBALL)||result.contains(Sport.RUGBY))result.remove(Sport.SOCCER);
            if(result.contains(Sport.RACING))result.remove(Sport.F1);
            if(result.contains(Sport.BASKETBALL))result.remove(Sport.NBA);
            if(result.contains(Sport.BOXING))result.remove(Sport.MMA);
            return result;
        }
    }

    final MainActivity owner;private List<Event> events;final LinearLayout root;
    final Index index;final PreviewHome.Watch watch;
    private final LinearLayout tabs,filters,body,soccerBar;
    private final HorizontalScrollView sportStrip;
    private final HorizontalScrollView leaguesStrip;
    private final ScrollView scroll;
    private final FrameLayout screen;
    private final ImageView artwork,mark;
    private final TextView league,teams,airtime,network,hint,status,summary,guide,all,mine,channels;
    private final Map<Sport,TextView> buttons=new EnumMap<>(Sport.class);
    private final List<View> levels=new ArrayList<>();
    private final Map<View,View> last=new IdentityHashMap<>();
    private static final Sport[] ORDER={Sport.ALL,Sport.SOCCER,Sport.NHL,Sport.NBA,Sport.NFL,Sport.MLB,
        Sport.F1,Sport.GOLF,Sport.TENNIS,Sport.MMA,Sport.BOXING,Sport.CRICKET,Sport.RACING,Sport.RUGBY,Sport.VOLLEYBALL,Sport.CURLING,Sport.LACROSSE,Sport.OTHER};
    String subleague;
    Sport selected;
    private final TextView calendar;
    private long dayStart;
    private int request;
    private boolean reading,missing;
    private java.util.concurrent.Future<?> task;
    private void cancelDay(){
        request++;
        if(task!=null)task.cancel(true);
        task=null;reading=false;missing=false;
    }
    private String dateLabel(long millis){
        return new java.text.SimpleDateFormat("EEE, MMM d",Locale.getDefault()).format(new Date(millis));
    }
    private void dates(){
        Calendar c=Calendar.getInstance();
        c.set(Calendar.HOUR_OF_DAY,0);c.set(Calendar.MINUTE,0);c.set(Calendar.SECOND,0);c.set(Calendar.MILLISECOND,0);
        long[] starts=new long[9];String[] names=new String[8];
        names[0]="Live and upcoming";
        int checked=0;
        for(int i=1;i<=8;i++){
            starts[i]=c.getTimeInMillis();c.add(Calendar.DATE,1);
            if(i==8)break;
            if(starts[i]==dayStart)checked=i;
            names[i]=(i==1?"Today    ·    ":i==2?"Tomorrow    ·    ":"")+dateLabel(starts[i]);
        }
        SettingsPanel.choose(owner,"Sports calendar",names,checked,i->{
            if(!root.isAttachedToWindow())return;
            if(i==0){switchTab(0);return;}
            loadDay(starts[i],starts[i+1]);
        });
    }
    private void loadDay(long from,long until){
        cancelDay();tab=0;dayStart=from;
        if(subleague.equals("My Teams")||subleague.equals("Channels"))subleague="All soccer";
        int token=request;
        reading=true;events=Collections.emptyList();change();
        task=owner.sportsDay(from,until,day->{
            if(request!=token||!root.isAttachedToWindow())return;
            reading=false;missing=day==null;task=null;
            events=day==null?Collections.emptyList():day.events;
            change();
        });
    }
    private int tab;
    private Event featured,playing;
    private ExoPlayer player;
    private TextureView video;
    private final Runnable tick=this::render;
    private int activeLevel(){
        for(int i=0;i<levels.size();i++)if(levels.get(i).hasFocus())return i;
        return -1;
    }
    private boolean enterLevel(int i){
        if(i<0||i>=levels.size())return false;
        View target=levels.get(i),prior=last.get(target);
        if(target==filters)return buttons.get(selected).requestFocus();
        if(target==tabs)return (dayStart!=0?calendar:tabs.getChildAt(tab)).requestFocus();
        if(prior!=null&&prior.getParent()==target&&prior.requestFocus())return true;
        if(target==soccerBar){
            for(int j=0;j<soccerBar.getChildCount();j++){
                TextView league=(TextView)soccerBar.getChildAt(j);
                if(subleague.contentEquals(league.getText()))return league.requestFocus();
            }
        }
        if(target instanceof RecyclerView){
            RecyclerView row=(RecyclerView)target;
            return row.getChildCount()>0&&row.getChildAt(0).requestFocus();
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
        if(levels.get(next)==filters||levels.get(next)==soccerBar)scroll.scrollTo(0,0);
    }
    private TextView chip(LinearLayout strip,String text,Runnable click,int height){
        TextView b=action(text,click);b.setSingleLine();b.setTextSize(14);b.setPadding(dp(13),0,dp(13),0);
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-2,dp(height));lp.rightMargin=dp(6);
        strip.addView(b,lp);return b;
    }
    private HorizontalScrollView strip(LinearLayout row,int height){
        HorizontalScrollView strip=new HorizontalScrollView(owner);strip.setHorizontalScrollBarEnabled(false);
        strip.setHorizontalFadingEdgeEnabled(true);strip.setFadingEdgeLength(dp(22));strip.setFocusable(false);row.setGravity(Gravity.CENTER_VERTICAL);strip.addView(row,-2,-1);root.addView(strip,-1,dp(height));return strip;
    }
    private void switchTab(int page){
        cancelDay();dayStart=0;events=index.events;tab=page;subleague=tab==1?"My Teams":tab==2?"Channels":"All soccer";
        selected=Sport.ALL;sportStrip.scrollTo(0,0);change();
    }
    private void change(){
        stopPreview();featured=null;scroll.scrollTo(0,0);render();
    }
    SportPage(MainActivity owner,Index data,PreviewHome.Watch watch,Sport initialSport,String initialLeague){
        super(owner);selected=initialSport;subleague=initialLeague;this.owner=owner;index=data;events=data.events;this.watch=watch;
        tab="My Teams".equals(initialLeague)?1:"Channels".equals(initialLeague)?2:0;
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
        root.setOrientation(LinearLayout.VERTICAL);root.setPadding(dp(14),dp(4),dp(24),dp(7));
        LinearLayout head=new LinearLayout(owner);head.setGravity(Gravity.CENTER_VERTICAL);root.addView(head,-1,dp(58));
        head.addView(label("Sports Hub",27,WHITE,true),dp(177),-1);
        tabs=new LinearLayout(owner);head.addView(tabs);
        all=chip(tabs,"Schedule",()->switchTab(0),32);
        mine=chip(tabs,"My Teams",()->switchTab(1),32);
        channels=chip(tabs,"Channels",()->switchTab(2),32);
        calendar=chip(tabs,"Calendar",this::dates,32);
        summary=label("",14,MIST,true);summary.setGravity(Gravity.CENTER_VERTICAL|Gravity.RIGHT);summary.setSingleLine();
        head.addView(summary,new LinearLayout.LayoutParams(0,-1,1));

        LinearLayout hero=new LinearLayout(owner);root.addView(hero,-1,dp(174));
        screen=new FrameLayout(owner);screen.setBackground(Glass.surface(owner,0xff24212a,INK,Glass.RIM,17));
        screen.setClipToOutline(true);hero.addView(screen,dp(309),-1);
        artwork=new ImageView(owner);artwork.setScaleType(ImageView.ScaleType.CENTER_CROP);screen.addView(artwork,-1,-1);
        hint=label("",13,WHITE,true);hint.setGravity(Gravity.CENTER);
        hint.setBackground(new GradientDrawable(GradientDrawable.Orientation.BOTTOM_TOP,new int[]{0xf9060609,0x00060609}));
        hint.setPadding(0,dp(11),0,0);screen.addView(hint,new FrameLayout.LayoutParams(-1,dp(48),Gravity.BOTTOM));
        FrameLayout board=new FrameLayout(owner);
        board.setBackground(Glass.surface(owner,0xf0312c34,0xea160e16,0x4cffffff,17));
        LinearLayout.LayoutParams bp=new LinearLayout.LayoutParams(0,-1,1);bp.leftMargin=dp(12);hero.addView(board,bp);
        mark=new ImageView(owner);mark.setAlpha(.13f);mark.setScaleType(ImageView.ScaleType.FIT_CENTER);
        FrameLayout.LayoutParams mp=new FrameLayout.LayoutParams(dp(142),dp(130),Gravity.RIGHT|Gravity.CENTER_VERTICAL);mp.rightMargin=dp(20);
        board.addView(mark,mp);
        LinearLayout info=column();info.setPadding(dp(21),dp(12),dp(19),dp(12));board.addView(info,-1,-1);
        LinearLayout brand=new LinearLayout(owner);brand.setGravity(Gravity.CENTER_VERTICAL);info.addView(brand,-1,dp(25));
        league=label("",14,ICE,true);league.setLetterSpacing(.07f);league.setSingleLine();
        brand.addView(league,new LinearLayout.LayoutParams(0,-1,1));
        status=liveTag();brand.addView(status,dp(59),dp(23));
        teams=label("",26,WHITE,true);teams.setMaxLines(2);info.addView(teams,new LinearLayout.LayoutParams(-1,0,1));
        airtime=label("",14,WHITE,true);airtime.setSingleLine();info.addView(airtime,-1,dp(22));
        network=label("",13,MIST,false);network.setSingleLine();info.addView(network,-1,dp(21));
        filters=new LinearLayout(owner);sportStrip=strip(filters,52);
        soccerBar=new LinearLayout(owner);leaguesStrip=strip(soccerBar,36);
        for(Sport sport:ORDER){
            TextView b=chip(filters,sport.label(),()->{selected=sport;if(tab==0){subleague="All soccer";leaguesStrip.scrollTo(0,0);}change();},34);
            buttons.put(sport,b);
        }
        for(String name:new String[]{"All soccer","Premier League","La Liga","Serie A","Ligue 1","Liga Portugal","UEFA","Champions League"}){
            TextView b=chip(soccerBar,name,()->{subleague=name;change();},30);b.setTextSize(13);
        }
        scroll=new ScrollView(owner);scroll.setVerticalScrollBarEnabled(false);scroll.setFocusable(false);body=column();scroll.addView(body);
        root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        guide=label("",13,MIST,true);guide.setSingleLine();root.addView(guide,-1,dp(28));
        root.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener(){
            public void onViewDetachedFromWindow(View v){v.removeCallbacks(tick);cancelDay();stopPreview();}
            public void onViewAttachedToWindow(View v){
                render();
                v.post(()->{
                    if(!v.isAttachedToWindow())return;
                    TextView current=tab==0?buttons.get(selected):(TextView)tabs.getChildAt(tab);
                    current.setFocusableInTouchMode(true);current.requestFocus();
                });
            }
        });
    }
    private TextView liveTag(){
        TextView t=label("●  LIVE",11,WHITE,true);t.setGravity(Gravity.CENTER);
        t.setBackground(Glass.surface(owner,Glass.RED,0xffc9082b,0x7fff6275,7));return t;
    }
    private String clock(long t){return android.text.format.DateFormat.getTimeFormat(owner).format(new Date(t));}
    private boolean today(long t){
        Calendar day=Calendar.getInstance(),other=(Calendar)day.clone();other.setTimeInMillis(t);
        return day.get(Calendar.YEAR)==other.get(Calendar.YEAR)&&day.get(Calendar.DAY_OF_YEAR)==other.get(Calendar.DAY_OF_YEAR);
    }
    private void indicator(Sport sport,boolean live){
        TextView button=buttons.get(sport);
        GradientDrawable dot=null;
        if(live){
            dot=new GradientDrawable();dot.setShape(GradientDrawable.OVAL);dot.setColor(0xffff2847);
            dot.setBounds(0,0,dp(9),dp(9));button.setCompoundDrawablePadding(dp(7));
        }
        button.setCompoundDrawables(null,null,dot,null);
        button.setContentDescription(sport.label()+(live?", live now":""));
        Glass.pill(button,selected==sport);
    }
    private void render(){
        int restore=body.hasFocus()?activeLevel():-1;
        root.removeCallbacks(tick);body.removeAllViews();
        levels.clear();last.clear();levels.add(tabs);levels.add(filters);
        boolean soccer=selected==Sport.SOCCER&&tab==0;
        if(soccer)levels.add(soccerBar);
        TeamPrefs pref=new TeamPrefs(owner);
        calendar.setText(dayStart==0?"Calendar":dateLabel(dayStart));
        Glass.pill(calendar,dayStart!=0);
        Glass.pill(all,tab==0&&dayStart==0);Glass.pill(mine,tab==1);Glass.pill(channels,tab==2);
        if(tab==1){
            TextView manage=action("Manage teams   ·   "+pref.picks.size()+" followed   ·   Reminders "+pref.lead(),()->pref.edit(owner,this::change));
            body.addView(manage,-1,dp(36));levels.add(manage);
        }
        leaguesStrip.setVisibility(soccer?View.VISIBLE:View.GONE);
        for(int i=0;i<soccerBar.getChildCount();i++){
            TextView b=(TextView)soccerBar.getChildAt(i);Glass.pill(b,subleague.contentEquals(b.getText()));
        }
        long now=System.currentTimeMillis(),next=Long.MAX_VALUE;
        List<Event> live=new ArrayList<>(),later=new ArrayList<>(),tomorrow=new ArrayList<>(),unscheduled=new ArrayList<>();
        EnumSet<Sport> active=EnumSet.noneOf(Sport.class);
        Set<Models.Channel> feeds=new LinkedHashSet<>();
        Calendar boundary=Calendar.getInstance();boundary.add(Calendar.DATE,1);boundary.set(Calendar.HOUR_OF_DAY,0);boundary.set(Calendar.MINUTE,0);boundary.set(Calendar.SECOND,0);boundary.set(Calendar.MILLISECOND,0);
        long tomorrowStarts=boundary.getTimeInMillis();
        for(Event e:events){
            if(e.end<=now||e.feeds.isEmpty())continue;
            // A game can start or end while the viewer is browsing a different sport.
            boolean on=e.onAir(now);
            if(e.start!=Long.MAX_VALUE&&(on||e.start>now))next=Math.min(next,on?e.end:e.start);
            if(tab==1&&!pref.follows(e)&&!pref.league(e))continue;
            if(on)for(Sport sport:ORDER)if(e.in(sport))active.add(sport);
            if(!e.in(selected)||(soccer&&!e.matchesLeague(subleague)))continue;
            if(tab==2)feeds.addAll(e.feeds);
            if(e.start==Long.MAX_VALUE)unscheduled.add(e);
            else if(on)live.add(e);
            else (e.start<tomorrowStarts?later:tomorrow).add(e);
        }
        for(Sport sport:ORDER)indicator(sport,active.contains(sport));
        summary.setText(dayStart!=0?(reading?"Reading TV guide…":(live.size()+later.size()+tomorrow.size())+" events"):
            live.size()+" live now     /     Upcoming");
        if(playing!=null&&!live.contains(playing))stopPreview();
        Event first=!live.isEmpty()?live.get(0):!later.isEmpty()?later.get(0):!tomorrow.isEmpty()?tomorrow.get(0):!unscheduled.isEmpty()?unscheduled.get(0):null;
        hero(playing!=null?playing:first);
        if(tab==2){
            if(selected==Sport.ALL)feeds.addAll(index.portugueseChannels);
            channelShelf("Sports channels",new ArrayList<>(feeds));
        }else{
            shelf("Live now",live,true);shelf("Later today",later,false);shelf(dayStart==0?"Tomorrow":dateLabel(dayStart),tomorrow,false);shelf("Time unconfirmed",unscheduled,false);
            if(soccer&&subleague.equals("Liga Portugal"))channelShelf("Portuguese channels",index.portugueseChannels);
        }
        if(dayStart!=0&&first==null){
            teams.setText(reading?"Reading the TV guide…":missing?"Guide unavailable":"No scheduled events");
            airtime.setText(reading?"":events.isEmpty()?"Try another date or refresh the TV guide.":"Try All sports or another date.");
            guide.setText("Calendar    Choose date         Schedule    Return to live events");
        }
        if(restore>=0)root.post(()->{
            if(root.isAttachedToWindow())enterLevel(Math.min(restore,levels.size()-1));
        });
        if(next!=Long.MAX_VALUE&&root.isAttachedToWindow())
            root.postDelayed(tick,Math.max(1000,Math.min(next,tomorrowStarts)-now+50));
    }
    private String timing(Event e){
        if(e.onAir(System.currentTimeMillis())&&!today(e.start))return "Live until "+clock(e.end);
        return e.start==Long.MAX_VALUE?"Time unconfirmed":(today(e.start)?"Today":dateLabel(e.start))+"   ·   "+clock(e.start)+" – "+clock(e.end);
    }
    private String station(Event e){
        int others=e.feeds.size()-1;
        return e.feeds.get(0).display+(others==0?"":"   +"+others+" more");
    }
    private void hero(Event e){
        if(playing!=null&&playing!=e)stopPreview();
        featured=e;
        boolean on=e!=null&&e.onAir(System.currentTimeMillis());
        if(e!=null&&e.special()!=0)artwork.setImageResource(e.special());
        else if(e==null||e.clubs.isEmpty())artwork.setImageResource(R.drawable.ribbon);
        else artwork.setImageDrawable(new MatchArt(owner,e,true));
        setBadge(mark,e==null?0:e.badge());
        status.setVisibility(on?View.VISIBLE:View.GONE);
        league.setText((e==null?selected.label():e.caption()).toUpperCase(Locale.ROOT));
        teams.setText(e==null?"No scheduled events":e.name.replaceFirst("(?i) (?:vs|at|@) ","\n"));
        airtime.setText(e==null?(tab==1?"Manage your teams and competitions below.":"Try another sport or check the TV guide."):timing(e)+(e.round.isEmpty()?"":"   ·   "+e.round));
        network.setText(e==null?"":station(e));
        hint.setText(e==null?"":tab==2?"Select a channel to watch":on?"Press OK on a game to preview":"Select a match for details");
        guide.setText(tab==2?"OK   Watch channel         BACK   Return":on?"OK   Preview         OK again   Full screen         Hold OK   Broadcasts         BACK   Return":"OK   Select         BACK   Return");
    }
    void stopPreview(){
        ExoPlayer old=player;player=null;playing=null;
        if(old!=null){old.release();screen.setKeepScreenOn(false);screen.setContentDescription(null);if(video!=null)screen.removeView(video);video=null;hint.setVisibility(View.VISIBLE);hint.setText("Press OK on a game to preview");}
    }
    private void activate(Event e){
        if(!e.onAir(System.currentTimeMillis())){stopPreview();choose(e);return;}
        Models.Channel ch=e.feeds.get(0);
        if(playing==e){stopPreview();watch.play(ch);return;}
        stopPreview();hero(e);
        String url=owner.liveIntent(ch).getStringExtra("url_ts");
        if(url==null||url.isEmpty()){choose(e);return;}
        try{
            // Only one preview decoder, with a smaller buffer than the full-screen player.
            androidx.media3.exoplayer.DefaultLoadControl buffers=new androidx.media3.exoplayer.DefaultLoadControl.Builder()
                .setBufferDurationsMs(5000,15000,1200,2600).setTargetBufferBytes(10*1024*1024).build();
            ExoPlayer session=new ExoPlayer.Builder(owner).setMediaSourceFactory(ProviderMedia.sources(owner)).setLoadControl(buffers).build();
            player=session;playing=e;screen.setKeepScreenOn(true);hint.setText("Opening preview…");
            video=new TextureView(owner);video.setFocusable(false);screen.addView(video,1,new FrameLayout.LayoutParams(-1,-1));
            session.setVideoTextureView(video);
            session.addListener(new Player.Listener(){
                @Override public void onRenderedFirstFrame(){
                    if(player==session){hint.setVisibility(View.GONE);screen.setContentDescription("Playing preview");}
                }
                @Override public void onPlayerError(androidx.media3.common.PlaybackException error){
                    if(player==session)root.post(()->{if(player==session){stopPreview();choose(e);}});
                }
                @Override public void onPlaybackStateChanged(int state){
                    if(state==Player.STATE_ENDED&&player==session)root.post(()->{if(player==session)stopPreview();});
                }
            });
            session.setMediaItem(MediaItem.fromUri(url));session.prepare();session.play();
        }catch(RuntimeException failure){stopPreview();choose(e);}
    }
    private void shelf(String heading,List<Event> entries,boolean live){
        if(entries.isEmpty())return;
        TextView text=label(heading,20,WHITE,true);body.addView(text,-1,dp(35));
        RecyclerView row=new RecyclerView(owner);row.setClipToPadding(false);
        row.setHorizontalFadingEdgeEnabled(true);row.setFadingEdgeLength(dp(22));
        row.setLayoutManager(new LinearLayoutManager(owner,LinearLayoutManager.HORIZONTAL,false));row.setItemAnimator(null);
        row.setAdapter(new Cards(entries,live,heading));body.addView(row,-1,dp(117));levels.add(row);
    }
    private void channelShelf(String heading,List<Models.Channel> list){
        if(list.isEmpty())return;
        TextView title=label(heading,21,WHITE,true);body.addView(title,-1,dp(34));
        RecyclerView row=new RecyclerView(owner);row.setPadding(dp(16),0,dp(16),0);row.setClipToPadding(false);
        row.setHorizontalFadingEdgeEnabled(true);row.setFadingEdgeLength(dp(22));
        row.setLayoutManager(new LinearLayoutManager(owner,LinearLayoutManager.HORIZONTAL,false));
        row.setAdapter(new RecyclerView.Adapter<ChannelTile>(){
            public int getItemCount(){return list.size();}
            public ChannelTile onCreateViewHolder(ViewGroup parent,int type){return new ChannelTile();}
            public void onBindViewHolder(ChannelTile tile,int i){
                Models.Channel ch=list.get(i);tile.text.setText(ch.display);
                tile.text.setOnFocusChangeListener((v,on)->{
                    if(!on)return;
                    for(Event e:events)if(e.feeds.contains(ch)&&e.in(selected)&&e.end>System.currentTimeMillis()){hero(e);return;}
                    hero(null);
                });tile.text.setOnClickListener(v->watch.play(ch));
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
        final ImageView picture;final TextView meta,title,channel,live;
        Tile(FrameLayout card){
            super(card);focus(card,TILE);
            // Consume the entire OK gesture here. Opening on key-up keeps repeats
            // and the trailing release out of the newly focused broadcast dialog.
            card.setOnKeyListener(new View.OnKeyListener(){
                boolean pressed,held;
                public boolean onKey(View v,int key,KeyEvent event){
                    if(key!=KeyEvent.KEYCODE_DPAD_CENTER&&key!=KeyEvent.KEYCODE_ENTER&&key!=KeyEvent.KEYCODE_NUMPAD_ENTER)return false;
                    if(event.getAction()==KeyEvent.ACTION_DOWN){
                        if(event.getRepeatCount()==0){pressed=true;held=false;}
                        if(event.isLongPress())held=true;
                    }else if(event.getAction()==KeyEvent.ACTION_UP&&pressed){
                        pressed=false;
                        if(!event.isCanceled()){
                            if(held||event.getEventTime()-event.getDownTime()>=ViewConfiguration.getLongPressTimeout())v.performLongClick();
                            else v.performClick();
                        }
                    }
                    return true;
                }
            });
            picture=new ImageView(owner);picture.setScaleType(ImageView.ScaleType.FIT_CENTER);picture.setAlpha(.14f);
            FrameLayout.LayoutParams pp=new FrameLayout.LayoutParams(dp(79),dp(79),Gravity.CENTER_VERTICAL|Gravity.RIGHT);
            pp.rightMargin=dp(9);card.addView(picture,pp);
            LinearLayout copy=column();copy.setPadding(dp(13),dp(9),dp(12),dp(9));card.addView(copy,-1,-1);
            LinearLayout row=new LinearLayout(owner);row.setGravity(Gravity.CENTER_VERTICAL);copy.addView(row,-1,dp(21));
            meta=label("",12,MIST,true);meta.setSingleLine();row.addView(meta,new LinearLayout.LayoutParams(0,-1,1));
            live=liveTag();row.addView(live,dp(52),-1);
            title=label("",17,WHITE,true);title.setMaxLines(2);copy.addView(title,new LinearLayout.LayoutParams(-1,0,1));
            channel=label("",13,MIST,false);channel.setSingleLine();copy.addView(channel,-1,dp(19));
            int width=owner.getResources().getConfiguration().screenWidthDp;
            RecyclerView.LayoutParams lp=new RecyclerView.LayoutParams(dp(Math.max(231,(width-150)*4/13)),-1);lp.rightMargin=dp(10);card.setLayoutParams(lp);
        }
    }
    private final class Cards extends RecyclerView.Adapter<Tile>{
        final List<Event> entries;final boolean live;
        final String heading;
        Cards(List<Event> entries,boolean live,String heading){this.entries=entries;this.live=live;this.heading=heading;}
        public int getItemCount(){return entries.size();}
        public Tile onCreateViewHolder(ViewGroup parent,int type){return new Tile(new FrameLayout(owner));}
        public void onBindViewHolder(Tile tile,int pos){
            Event e=entries.get(pos);setBadge(tile.picture,e.badge());
            tile.meta.setText(e.caption());tile.live.setVisibility(live?View.VISIBLE:View.GONE);
            tile.title.setText(e.name.replaceFirst("(?i) (?:vs|at|@) ","\n"));
            tile.channel.setText((live||e.start==Long.MAX_VALUE?"":clock(e.start)+"   ·   ")+station(e));
            tile.itemView.setContentDescription(heading+", "+e.name);
            tile.itemView.setOnFocusChangeListener((v,on)->{if(on&&featured!=e)hero(e);});
            tile.itemView.setOnClickListener(v->activate(e));
            tile.itemView.setOnLongClickListener(v->{stopPreview();choose(e);return true;});
        }
    }
    void choose(Event e){
        boolean live=e.onAir(System.currentTimeMillis());
        boolean selectable=live||e.start==Long.MAX_VALUE;
        String info=live?"Choose broadcast":e.start==Long.MAX_VALUE?"Schedule unconfirmed • Available channels":(today(e.start)?"Today":dateLabel(e.start))+"   •   "+clock(e.start);
        if(!e.raw.equals(e.name))info+="\n"+e.raw;
        if(selectable&&!live&&e.feeds.size()>20){
            String[] labels=new String[e.feeds.size()];for(int i=0;i<labels.length;i++)labels[i]=feedName(e.feeds.get(i));
            new AlertDialog.Builder(owner).setTitle(e.raw).setItems(labels,(d,i)->watch.play(e.feeds.get(i))).setNegativeButton("Back",null).show();return;
        }
        DetailSheet sheet=new DetailSheet(owner,e.caption(),e.name,info,"",e.special());
        if(e.special()==0)sheet.match(e);
        if(selectable)for(int i=0;i<e.feeds.size();i++){
            Models.Channel ch=e.feeds.get(i);
            sheet.option(feedName(ch),()->{stopPreview();watch.play(ch);});
            if(live&&i==0)sheet.option("Open Multiview",()->{
                if(e.onAir(System.currentTimeMillis())){stopPreview();owner.startGrid(ch,index.channels);}
                else change();
            });
        }
        sheet.show();
    }
    private String feedName(Models.Channel ch){return ch.display+"   ·   "+index.category.get(ch.categoryId);}
}
