package net.streamnova.tv;

import android.app.*;
import android.content.*;
import android.graphics.Typeface;
import android.text.*;
import android.view.*;
import android.widget.*;
import androidx.recyclerview.widget.*;
import org.json.*;
import java.util.*;
import java.util.concurrent.*;

/** Movie, series and cross-library search share a recycled, remote-friendly result browser. */
final class LibraryPage extends TvDesign {
    private final MainActivity owner;
    private final XtreamClient api;
    private final WatchHistory history;
    private volatile String filter="All";
    private SearchPad pad;
    private int resultCount;
    private LinearLayout noHits;
    private TextView noHitsTitle;
    boolean backToInput(){
        if(pad==null)return false;
        if(grid.hasFocus()||!pad.root.hasFocus()){pad.focusInput();return true;}
        return pad.clearQuery();
    }
    void voiceButton(){if(pad!=null)pad.listen();}
    void stopListening(){if(pad!=null)pad.stopListening();}
    void microphone(boolean allowed){if(pad!=null)pad.permission(allowed);}
    void voice(Intent data){if(pad!=null)pad.result(data);}
    private final android.util.SparseArray<String> headers=new android.util.SparseArray<>();
    private int offset(int position){
        int index=headers.indexOfKey(position);return index>=0?position-index:position-(~index);
    }
    private boolean launched;
    private final List<TextView> filters=new ArrayList<>();
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private final ExecutorService loaders=Executors.newFixedThreadPool(2);
    private final EpisodeLookup lookupCache=new EpisodeLookup();
    private final ExecutorService metadataWorker=Executors.newSingleThreadExecutor();
    private volatile int seasonTicket;
    private final ExecutorService detailsWorker=Executors.newSingleThreadExecutor();
    // Limit the peak heap on older sticks when both saved catalogues need replacing.
    private final Object refreshLock=new Object();
    private final ExecutorService recommendations=Executors.newSingleThreadExecutor();
    private final Set<String> primed=new HashSet<>();
    private final Set<String> loading=new HashSet<>();
    private final Set<String> refreshing=new HashSet<>();
    private volatile int selection;
    private String opening;
    private final ExecutorService liveWorker=Executors.newSingleThreadExecutor();
    private final Map<String,Catalogue> sources=new HashMap<>();
    private String pendingId;
    private boolean pendingAuto;
    void openSaved(String id,boolean auto){pendingId=id;pendingAuto=auto;openPending();}
    private void openPending(){
        if(pendingId==null||!categoriesLoaded)return;
        String type=section.equals("Movies")?"Movie":"Series";
        Map<String,Entry> index=byId.get(type);
        if(index==null)return;
        Entry e=index.get(pendingId);pendingId=null;
        if(e==null||!e.safe()||prefs.get(type).hidden(e.category))return;
        
        select(e,pendingAuto);
    }

    private final Map<String,Map<String,Entry>> byId=new ConcurrentHashMap<>();
    private final Map<String,List<Entry>> cache=new ConcurrentHashMap<>();
    private final Map<String,List<Models.Category>> groups=new HashMap<>();
    private final Map<String,CategorySettings> prefs=new HashMap<>();
    private MediaCategories rail;
    private boolean categoriesLoaded;
    private String selectedGroup="",collection="",namedShelf="";
    private List<Entry> catalogueMatches=Collections.emptyList();
    static final String[] LAYOUTS={"Cinematic","Landscape","Grid"};
    static String layoutKey(MainActivity host,String section){return "libraryView/"+host.watchAccount()+"/"+section;}
    private int layoutMode;
    private Cinema.Spotlight banner;
    private int columns;
    private final List<Entry> continuing=new ArrayList<>();
    private final List<Entry> early=new ArrayList<>();
    private final Set<String> onDeck=new HashSet<>();
    private boolean awaitingDeck;
    private final Map<View,Entry> tracked=new IdentityHashMap<>();
    private boolean measured;
    private long entered;
    private void measureRow(View row){
        if(measured||row==null||!BuildConfig.DEBUG)return;
        row.getViewTreeObserver().addOnPreDrawListener(new android.view.ViewTreeObserver.OnPreDrawListener(){
            public boolean onPreDraw(){
                row.getViewTreeObserver().removeOnPreDrawListener(this);
                if(!measured&&row.isShown()&&row.getWidth()>0&&!closed){
                    measured=true;
                    android.util.Log.i("StreamNovaMovies",section+" first row frame ms="+(android.os.SystemClock.elapsedRealtime()-entered)+" mode="+LAYOUTS[layoutMode]);
                }
                return true;
            }
        });
    }
    void showFavourites(){rail.showFavourites();collection="Favourites";if(categoriesLoaded)applyCollection();}
    private void applyCollection(){
        if(featured==null)return;
        boolean landing=layoutMode==0&&(collection.equals("Discover")||collection.equals("Trending"));
        if(collection.equals("Discover")||collection.isEmpty())matches=catalogueMatches;
        else if(collection.startsWith("Recently A")||collection.equals("Recently Updated"))matches=newTitles;
        else if(collection.equals("Popular"))matches=popular;
        else if(collection.equals("Trending"))matches=trending;
        else if(collection.equals("Collections")&&section.equals("Series")){
            String type="Series";
            Map<String,Entry> index=byId.get(type);
            List<Entry> items=new ArrayList<>();
            if(index!=null)for(String id:new LibraryTools(owner,history).members(type,namedShelf)){
                if(!id.startsWith(type+"/"))continue;
                Entry entry=index.get(id.substring(type.length()+1));
                if(entry!=null&&entry.safe()&&!prefs.get(type).hidden(entry.category))items.add(entry);
            }
            Collections.sort(items,(a,b)->a.name.compareToIgnoreCase(b.name));
            matches=items;
        }
        else{
            String type=section.equals("Movies")?"Movie":"Series";
            Map<String,Entry> index=byId.get(type);
            List<Entry> list=new ArrayList<>();
            boolean fav=collection.equals("Favourites");
            String prefix=(fav?"fav/":"recent/")+type+"/";
            if(index!=null)for(String key:history.store.getAll().keySet()){
                if(!key.startsWith(prefix))continue;
                Entry e=index.get(key.substring(prefix.length()));
                if(e==null||!e.safe()||prefs.get(type).hidden(e.category))continue;
                if(fav&&!history.favourite(e.key()))continue;
                if(collection.equals("Continue Watching")&&!history.onShelf(e.key(),cinema.mediaKey(e)))continue;
                list.add(e);
            }
            if(fav)Collections.sort(list,(a,b)->a.name.compareToIgnoreCase(b.name));
            else Collections.sort(list,(a,b)->Long.compare(history.recent(b.key()),history.recent(a.key())));
            matches=list;
        }
        if(landing){grid.setVisibility(View.GONE);deck.setVisibility(View.VISIBLE);}
        render();grid.scrollToPosition(0);
        if(deck!=null){
            if(landing)buildDeck();
            boolean show=landing&&shelves.getChildCount()>0;
            grid.setVisibility(show?View.GONE:View.VISIBLE);
            deck.setVisibility(show?View.VISIBLE:View.GONE);
        }
    }
    private ScrollView deck;
    private LinearLayout shelves;
    private List<Entry> picks=Collections.emptyList();
    private View firstCard;
    private void buildDeck(){
        if(!awaitingDeck){
            shelves.removeAllViews();firstCard=null;deck.scrollTo(0,0);onDeck.clear();tracked.clear();
            if(!collection.equals("Trending"))leadRows();
        }
        awaitingDeck=false;
        rankedShelf();
        if(collection.equals("Trending"))return;
        addShelf("Recommended for you",picks,onDeck);
        addShelf(section.equals("Movies")?"Recently added":"Recently updated",newTitles,onDeck);
        addShelf("Popular",popular,onDeck);
        addShelf("Explore "+section.toLowerCase(Locale.ROOT),catalogueMatches,onDeck);
        if(firstCard!=null)measureRow(firstCard);
    }
    private void leadRows(){
        if(!continuing.isEmpty())addShelf("Continue Watching",continuing,onDeck);
        else if(!early.isEmpty())addShelf("Featured "+section.toLowerCase(Locale.ROOT),early,onDeck);
    }
    private String chartSource="";
    private static final java.util.regex.Pattern TREND_GROUP=java.util.regex.Pattern.compile("(?i)\\b(trending|top 10|top ten)\\b");
    private static double trendRank(Entry e){
        double best=e.meta.rank;
        if(e.variants!=null)for(Entry v:e.variants)
            if(v.meta.rank>0&&(!(best>0)||v.meta.rank<best))best=v.meta.rank;
        return best;
    }
    private void rankedShelf(){
        if(trending.isEmpty())return;
        String heading=section.equals("Movies")?"Trending movies":"Trending series";
        LinearLayout header=new LinearLayout(context);header.setGravity(Gravity.CENTER_VERTICAL);
        TextView title=label(heading,18,WHITE,true);title.setPadding(dp(5),0,dp(12),0);header.addView(title);
        header.addView(label(chartSource,12,MIST,false));shelves.addView(header,-1,dp(31));
        HorizontalScrollView strip=new HorizontalScrollView(context);strip.setHorizontalScrollBarEnabled(false);
        LinearLayout lane=new LinearLayout(context);strip.addView(lane);
        shelves.addView(strip,-1,dp(184));
        for(int i=0;i<trending.size();i++){
            Entry e=trending.get(i);
            onDeck.add(e.key());if(e.variants!=null)for(Entry v:e.variants)onDeck.add(v.key());
            final String number=String.valueOf(i+1);
            FrameLayout tile=new FrameLayout(context);tile.setFocusable(true);
            if(android.os.Build.VERSION.SDK_INT>=26)tile.setDefaultFocusHighlightEnabled(false);
            View digit=new View(context){
                final android.graphics.Paint paint=new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
                @Override protected void onDraw(android.graphics.Canvas canvas){
                    paint.setTypeface(Typeface.create("sans-serif-condensed",Typeface.BOLD));
                    paint.setTextSize(dp(143));paint.setStyle(android.graphics.Paint.Style.STROKE);
                    paint.setStrokeWidth(dp(1.7f));paint.setColor(tile.hasFocus()?Glass.RED:0xffaaa7b0);
                    paint.setTextAlign(android.graphics.Paint.Align.RIGHT);
                    canvas.drawText(number,getWidth()-dp(2),dp(124),paint);
                }
            };
            int offset=i==9?107:53;
            tile.addView(digit,dp(offset+18),-1);
            FrameLayout poster=new FrameLayout(context);focus(poster,TILE);poster.setFocusable(false);
            poster.setDuplicateParentStateEnabled(true);poster.setClipToOutline(true);
            FrameLayout.LayoutParams box=new FrameLayout.LayoutParams(dp(118),dp(174),Gravity.CENTER_VERTICAL);
            box.leftMargin=dp(offset);tile.addView(poster,box);
            FrameLayout face=new FrameLayout(context);face.setBackground(Glass.surface(context,0xff36232b,INK,0,10));face.setClipToOutline(true);
            FrameLayout.LayoutParams inside=new FrameLayout.LayoutParams(-1,-1);inside.setMargins(dp(3),dp(3),dp(3),dp(3));poster.addView(face,inside);
            ImageView image=new ImageView(context);image.setScaleType(ImageView.ScaleType.CENTER_CROP);
            face.addView(image,-1,-1);ChannelArt.load(e.art.isEmpty()?e.image():e.art,image);
            TextView name=label(e.name,13,WHITE,true);name.setMaxLines(2);name.setGravity(Gravity.BOTTOM);
            name.setPadding(dp(7),0,dp(7),dp(8));name.setBackground(new android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.BOTTOM_TOP,new int[]{0xf5050507,0xbf050508,0x00050508}));
            face.addView(name,new FrameLayout.LayoutParams(-1,dp(61),Gravity.BOTTOM));
            if(MediaFields.valid(e.meta.rating,10)>0){
                TextView badge=label(e.meta.stars(),12,WHITE,true);badge.setGravity(Gravity.CENTER);
                badge.setBackground(Glass.surface(context,0xe018171e,0xc009090c,Glass.RIM,12));
                FrameLayout.LayoutParams pos=new FrameLayout.LayoutParams(dp(34),dp(21),Gravity.TOP|Gravity.RIGHT);
                pos.topMargin=dp(6);pos.rightMargin=dp(6);face.addView(badge,pos);
            }
            tile.setTag("chart/"+e.key());tile.setContentDescription(heading+", "+number+", "+e.name);
            tile.setOnClickListener(v->select(e));attachMenu(tile,e,false);
            tile.setOnFocusChangeListener((v,on)->{digit.invalidate();if(on){
                feature(e);
                deck.smoothScrollTo(0,header.getTop());
            }});
            if(firstCard==null)firstCard=tile;
            if(collection.equals("Trending"))tile.setOnKeyListener((v,k,ev)->{
                if(k!=KeyEvent.KEYCODE_DPAD_UP)return false;
                if(ev.getAction()==KeyEvent.ACTION_DOWN)rail.focusSelected();return true;
            });
            lane.addView(tile,dp(offset+126),-1);
        }
    }
    private void addShelf(String heading,List<Entry> entries,Set<String> seen){
        if(entries.isEmpty())return;
        HorizontalScrollView strip=new HorizontalScrollView(context);strip.setHorizontalScrollBarEnabled(false);
        LinearLayout lane=new LinearLayout(context);lane.setPadding(dp(4),dp(4),dp(4),dp(7));
        strip.addView(lane);
        int width=Math.max(160,(context.getResources().getConfiguration().screenWidthDp-131)/3);
        int limit=TvPerformance.current()==PerformancePolicy.LIGHT?6:10;
        for(Entry title:entries){
            if(!title.safe()||seen.contains(title.key()))continue;
            if(title.variants!=null){
                boolean used=false;
                for(Entry version:title.variants)if(seen.contains(version.key()))used=true;
                if(used)continue;
                for(Entry version:title.variants)seen.add(version.key());
            }
            seen.add(title.key());
            LinearLayout card=column();card.setPadding(dp(3),dp(3),dp(3),dp(3));
            focus(card,TILE);spotlight(card);
            FrameLayout frame=new FrameLayout(context);frame.setBackground(shape(TILE,0));frame.setClipToOutline(true);
            frame.setBackground(Glass.surface(context,0xff401622,0xff130d11,0x32ffffff,12));
            ImageView img=new ImageView(context);img.setScaleType(ImageView.ScaleType.FIT_END);
            frame.addView(img,-1,-1);ChannelArt.landscape(title.image(),img);
            TextView caption=label(title.name,19,WHITE,true);
            caption.setGravity(Gravity.BOTTOM|Gravity.START);caption.setMaxLines(2);
            int pct=history.percent(cinema.mediaKey(title));
            boolean partial=pct>0&&pct<100;
            caption.setPadding(dp(12),0,dp(10),dp(18));
            caption.setBackground(new android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.BOTTOM_TOP,new int[]{0xf3040408,0x9807070d,0x0007080c}));
            frame.addView(caption,new FrameLayout.LayoutParams(-1,dp(87),Gravity.BOTTOM));
            {
                FrameLayout.LayoutParams line=new FrameLayout.LayoutParams(-1,dp(7),Gravity.BOTTOM);
                line.setMargins(dp(12),0,dp(12),dp(8));View progress=meter(pct);progress.setVisibility(partial?View.VISIBLE:View.GONE);
                tracked.put(progress,title);frame.addView(progress,line);
            }
            card.addView(frame,-1,dp(width*9/16));
            card.setTag(title.key());card.setContentDescription(heading+", "+title.name);
            card.setOnClickListener(v->select(title));attachMenu(card,title,false);
            card.setOnFocusChangeListener((v,on)->{if(on)feature(title);});
            if(firstCard==null)firstCard=card;
            if(shelves.getChildCount()==0)card.setOnKeyListener((v,key,event)->{
                if(key!=KeyEvent.KEYCODE_DPAD_UP)return false;
                if(event.getAction()==KeyEvent.ACTION_DOWN)rail.focusSelected();return true;
            });
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(dp(width),-2);
            lp.rightMargin=dp(8);lane.addView(card,lp);
            if(lane.getChildCount()==limit)break;
        }
        if(lane.getChildCount()==0)return;
        TextView row=label(heading,18,WHITE,true);row.setPadding(dp(5),0,0,0);
        shelves.addView(row,-1,dp(32));shelves.addView(strip,-1,-2);
    }
    private RecyclerView grid;
    private final Posters posters=new Posters();
    private FrameLayout featured;
    private volatile int generation;

    private volatile boolean closed;
    private String query="",section="";
    private LinearLayout root;
    private TextView status;
    private List<Entry> matches=Collections.emptyList();
    private final List<Models.Channel> channels;
    private final GuideRepository guide;
    private final PreviewHome.Watch watch;

    static final int EPISODE_REQUEST=512;
    private Entry upNext, nextAlternate;
    private final List<Entry> choices=new ArrayList<>();
    void chooseEpisode(Activity activity){
        String[] names=new String[choices.size()];int selected=0;
        for(int i=0;i<choices.size();i++){
            Entry ep=choices.get(i);
            names[i]="S"+ep.season+" E"+ep.episode+"   "+ep.name;
            if(ep.key().equals(activity.getIntent().getStringExtra("watch_media")))selected=i;
        }
        final int current=selected;
        new AlertDialog.Builder(activity).setTitle("Episodes").setSingleChoiceItems(names,current,(d,n)->{
            d.dismiss();if(n==current)return;
            upNext=choices.get(n);activity.setResult(Activity.RESULT_OK);activity.finish();
        }).setNegativeButton("Back",null).show();
    }
    private final Cinema cinema;
    private List<Entry> newTitles=Collections.emptyList(), popular=Collections.emptyList(), trending=Collections.emptyList();

    static class Metadata {
        String ratings="",imdb="";
        String year="", duration="", genre="", rating="", cast="", director="", backdrop="", trailer="";
        boolean adult;
        String stars(){return String.format(Locale.ROOT,"%.1f",score(rating));}
        long added;
        double popularity,rank;
        static double score(String value){
            try{return Double.parseDouble(value);}catch(NumberFormatException invalid){return 0;}
        }
        static long timestamp(String text){
            long time=(long)score(text);
            return time>100000000000L ? time : time*1000;
        }
        private static final java.util.regex.Pattern YEAR=java.util.regex.Pattern.compile("(19|20)[0-9]{2}");
        void setYear(String text){
            if(text!=null && text.length()>=4 && YEAR.matcher(text).region(0,4).matches())year=text.substring(0,4);
        }
        private String field(JSONObject info,String key,String fallback){
            String value=info.optString(key,"").trim();
            return value.isEmpty() || value.equalsIgnoreCase("null") ? fallback : value;
        }
        void fill(JSONObject info){
            if(info==null)return;
            fill(info,new EpisodeInfo(info));
        }
        void fill(JSONObject info,EpisodeInfo fields){
            setYear(field(info,"releasedate",field(info,"release_date",field(info,"releaseDate",field(info,"year","")))));
            genre=field(info,"genre",genre);
            cast=field(info,"cast",field(info,"actors",cast));
            director=field(info,"director",director);
            String score=fields.rating(),runtime=fields.runtime(),wide=fields.backdrop();
            if(!score.isEmpty())rating=score;
            String labels=fields.ratings();
            if(!labels.isEmpty())ratings=labels;
            if(!runtime.isEmpty())duration=runtime;
            if(!wide.isEmpty())backdrop=wide;
            trailer=field(info,"youtube_trailer",trailer);
        }
    }
    static class Entry {
        String name,id,type,art,ext,summary;
        final String category;
        boolean ultraHD,hd,adult,unclassified;
        String groupName="";
        volatile String matchKey;
        boolean safe(){return !adult&&!unclassified;}
        private static final java.util.regex.Pattern UHD=java.util.regex.Pattern.compile("(?i)\\b(4k|uhd|2160p)\\b");
        private static final java.util.regex.Pattern HD=java.util.regex.Pattern.compile("(?i)\\b(fhd|hd|1080p|720p)\\b");
        private static final java.util.regex.Pattern PREFIX=java.util.regex.Pattern.compile("(?i)^\\s*(?:4K(?:[-:](?:TOP|NF))?|FHD|HD|1080P|720P|UHD|TOP)\\s*[-|:]\\s*");
        static String cleanTitle(String name){return PREFIX.matcher(name).replaceFirst("");}
        Metadata meta;
        String quality="",catalogueYear="";
        List<Entry> variants;
        Entry next;
        String image(){return meta.backdrop.startsWith("http")?meta.backdrop:art;}
        private static final java.util.regex.Pattern FULL_HD=java.util.regex.Pattern.compile("(?i)\\b(1080p|fhd)\\b");
        private static final java.util.regex.Pattern HD_720=java.util.regex.Pattern.compile("(?i)\\b720p\\b");
        private static final java.util.regex.Pattern SD=java.util.regex.Pattern.compile("(?i)\\b(sd|480p)\\b");
        void detectQuality(String text){
            if(UHD.matcher(text).find())quality="4K UHD";
            else if(FULL_HD.matcher(text).find())quality="1080p";
            else if(HD_720.matcher(text).find())quality="720p";
            else if(HD.matcher(text).find())quality="HD";
            else if(SD.matcher(text).find())quality="SD";
        }
        Models.Channel channel;
        Entry series;
        String season="",episode="",airDate="",credit="";
        long recapStart=-1,recapEnd=-1;
        Models.Programme programme;
        String key(){return type+"/"+id;}
        Entry(String title,String key,String kind,String image,String extension,String info){
            this(title,key,kind,image,extension,info,"");
        }
        Entry(String title,String key,String kind,String image,String extension,String info,String group){
            this(title,key,kind,image,extension,info,group,new Metadata(),null);
        }
        Entry(String title,String key,String kind,String image,String extension,String info,String group,Metadata data,String savedQuality){
            category=group;id=key;type=kind;art=image;ext=extension;summary=info;meta=data;
            if(savedQuality!=null){
                // Cache rows already contain the cleaned title and resolved quality.
                name=title;quality=savedQuality;
            }else{
                name=cleanTitle(title);
                if(kind.equals("Movie")||kind.equals("Series"))detectQuality(title);
            }
        }
    }
    LibraryPage(MainActivity host,XtreamClient api,List<Models.Channel> live,GuideRepository guide,PreviewHome.Watch watch){
        super(host);owner=host;history=new WatchHistory(host,host.watchAccount());cinema=new Cinema(host,history);
        sources.put("Movie",host.catalogue(true));sources.put("Series",host.catalogue(false));
        prefs.put("Movie",host.mediaPrefs(true));prefs.put("Series",host.mediaPrefs(false));this.api=api;channels=live;this.guide=guide;this.watch=watch;
    }
    void close(){
        if(pad!=null)pad.stop();
        closed=true;generation++;
        worker.shutdownNow();
        liveWorker.shutdownNow();
        loaders.shutdownNow();
        recommendations.shutdownNow();
        detailsWorker.shutdownNow();metadataWorker.shutdownNow();featureWorker.shutdownNow();
    }
    View open(String mode){
        entered=android.os.SystemClock.elapsedRealtime();
        section=mode;query="";
        layoutMode=mode.equals("Search")?0:owner.getSharedPreferences("tv_settings",0).getInt(layoutKey(owner,mode),0);
        if(layoutMode<0||layoutMode>=LAYOUTS.length)layoutMode=0;
        root=column();root.setPadding(dp(14),0,dp(15),0);
        columns=mode.equals("Search")||layoutMode==1?3:7;if(!mode.equals("Search"))collection="Discover";
        EditText input=new EditText(context);input.setSingleLine(true);input.setTextColor(WHITE);
        input.setHintTextColor(MIST);input.setHint(mode.equals("Search")?"Title, team or channel":"Search "+mode.toLowerCase(Locale.ROOT));
        input.setTextSize(18);
        LinearLayout results=root;
        if(mode.equals("Search")){
            root.setPadding(dp(19),0,dp(19),0);
            LinearLayout brand=new LinearLayout(context);brand.setGravity(Gravity.CENTER_VERTICAL);
            brand.setPadding(0,0,dp(102),0);
            brand.addView(wordmark(16),new LinearLayout.LayoutParams(0,-1,1));owner.profileBadge(brand);
            root.addView(brand,-1,dp(44));root.addView(label("Search",34,WHITE,true),-1,dp(54));
            LinearLayout split=new LinearLayout(context);root.addView(split,new LinearLayout.LayoutParams(-1,0,1));
            prepareSearch("Movie");
            prepareSearch("Series");
            pad=new SearchPad(owner,input);ScrollView keypad=new ScrollView(context);keypad.addView(pad.root);
            keypad.setVerticalScrollBarEnabled(false);
            split.addView(keypad,dp(261),-1);results=column();results.setPadding(dp(16),dp(2),dp(5),dp(6));split.addView(results,new LinearLayout.LayoutParams(0,-1,1));
            // Keep the usual 95dp buttons on wide screens. Let them share
            // any width deficit instead of focusing a button beyond the edge.
            LinearLayout tabs=new LinearLayout(context);
            results.addView(tabs,ViewGroup.LayoutParams.WRAP_CONTENT,dp(35));
            for(String choice:new String[]{"All","Channels","On now","Movies","Series","Upcoming"}){
                TextView chip=action(choice,()->{
                    filter=choice;styleFilters();search();
                    // Keep the remote on the chosen tab while results are replaced.
                    if(!root.isInTouchMode())focusSearchFilter();
                });
                chip.setOnKeyListener(this::downToResults);
                chip.setContentDescription("Filter: "+choice);filters.add(chip);
                chip.setPadding(dp(2),0,dp(2),0);chip.setMaxLines(1);
                if(android.os.Build.VERSION.SDK_INT>=26)
                    chip.setAutoSizeTextTypeUniformWithConfiguration(9,15,1,android.util.TypedValue.COMPLEX_UNIT_SP);
                LinearLayout.LayoutParams button=new LinearLayout.LayoutParams(dp(85),-1,1);
                button.rightMargin=dp(6);tabs.addView(chip,button);
            }
            pad.toResults=this::focusSearchFilter;
            styleFilters();
        }
        status=label("",13,MIST,false);status.setSingleLine();status.setPadding(dp(7),0,0,0);
        if(!mode.equals("Search")){
            FrameLayout header=new FrameLayout(context);
            root.addView(header,-1,dp(layoutMode==0?Math.min(261,context.getResources().getConfiguration().screenHeightDp*48/100):143));
            featured=new FrameLayout(context){
                @Override public boolean dispatchKeyEvent(KeyEvent event){
                    if(event.getKeyCode()==KeyEvent.KEYCODE_DPAD_DOWN&&rail!=null){
                        if(event.getAction()==KeyEvent.ACTION_DOWN)rail.focusSelected();
                        return true;
                    }
                    return super.dispatchKeyEvent(event);
                }
            };
            header.addView(featured,-1,-1);
            FrameLayout.LayoutParams count=new FrameLayout.LayoutParams(dp(285),dp(39),Gravity.TOP|Gravity.END);
            count.rightMargin=dp(99);status.setGravity(Gravity.END|Gravity.CENTER_VERTICAL);
            status.setShadowLayer(4,1,1,android.graphics.Color.BLACK);header.addView(status,count);
            boolean movies=mode.equals("Movies");
            rail=new MediaCategories(owner,movies,prefs.get(movies?"Movie":"Series"),id->{
                String shelf=MediaCategories.shelfName(id);
                if(!movies&&shelf.equals("Collections")){
                    new LibraryTools(owner,history).browse("Series",name->{
                        if(closed)return;
                        namedShelf=name;selectedGroup="";
                        collection=name.isEmpty()?"Discover":"Collections";
                        rail.selectNamed(name);search();
                    });
                    return;
                }
                if(input.length()>0)input.setText("");
                selectedGroup=shelf.isEmpty()?id:"";collection=shelf;search();
            },this::focusPosters,featured);
            root.addView(rail.root,-1,dp(44));
        }else results.addView(status,-1,dp(32));
        if(rail!=null){
            deck=new ScrollView(context);deck.setVerticalScrollBarEnabled(false);
            deck.setVisibility(View.GONE);shelves=column();deck.addView(shelves);
            results.addView(deck,new LinearLayout.LayoutParams(-1,0,1));
        }
        grid=rail==null?new SearchGrid():new RemoteGrid(context,1,columns,rail::focusSelected);
        GridLayoutManager layout=new GridLayoutManager(context,columns);
        layout.setSpanSizeLookup(new GridLayoutManager.SpanSizeLookup(){
            public int getSpanSize(int position){return (pad==null?position==0:headers.get(position)!=null)?columns:1;}
        });
        grid.setLayoutManager(layout);grid.setItemAnimator(null);grid.setAdapter(posters);
        if(pad!=null){
            noHits=column();noHits.setGravity(Gravity.CENTER);noHits.setBackground(Glass.pane(context));
            noHits.setPadding(dp(20),dp(16),dp(20),dp(16));
            noHitsTitle=label("",23,WHITE,true);noHitsTitle.setSingleLine();noHitsTitle.setGravity(Gravity.CENTER);
            noHits.addView(noHitsTitle,-1,dp(47));
            TextView idea=label("Try another title, team or channel.",15,MIST,false);
            idea.setGravity(Gravity.CENTER);noHits.addView(idea,-1,dp(36));
            TextView reset=action("Clear search",()->{filter="All";styleFilters();pad.clearQuery();});
            Glass.pill(reset,false);noHits.addView(reset,dp(158),dp(42));
            noHits.setVisibility(View.GONE);results.addView(noHits,-1,dp(189));
        }
        results.addView(grid,new LinearLayout.LayoutParams(-1,0,1));
        android.os.Handler delay=new android.os.Handler(android.os.Looper.getMainLooper());
        Runnable update=()->{if(!closed&&activeKey.isEmpty()&&opening==null)search();};
        input.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            public void onTextChanged(CharSequence s,int start,int before,int count){
                if(rail!=null&&!collection.isEmpty())rail.reset();
                collection="";
                query=s.toString().trim().toLowerCase(Locale.ROOT);
                activeKey="";opening=null;
                if(pad!=null){
                    status.setText("Searching…");grid.setVisibility(View.INVISIBLE);noHits.setVisibility(View.GONE);
                }
                generation++;selection++;
                // Read only an existing local cache during the typing delay. The
                // actual search still owns all downloads and refresh decisions.
                if(section.equals("Search")&&!query.isEmpty()){
                    for(String type:new String[]{"Movie","Series"}){
                        if(!includes(type)||cache.containsKey(type)||!primed.add(type))continue;
                        Catalogue source=sources.get(type);
                        loaders.execute(()->{if(!closed)source.saved();});
                    }
                }
                delay.removeCallbacks(update);
                delay.postDelayed(update,100);
            }
            public void afterTextChanged(Editable e){}
        });
        if(rail!=null){
            ImageView cover=new ImageView(context);cover.setScaleType(ImageView.ScaleType.CENTER_CROP);
            cover.setImageResource(mode.equals("Movies")?R.drawable.collection_1:R.drawable.collection_2);
            featured.addView(cover,-1,-1);shade(featured);
            TextView welcome=label(mode,34,WHITE,true);welcome.setPadding(dp(24),0,0,0);featured.addView(welcome,-1,-1);
        }
        search();if(rail!=null)root.post(rail::initialFocus);else root.post(input::requestFocus);return root;
    }
    private void focusPosters(){
        if(deck!=null&&deck.isShown()&&firstCard!=null){firstCard.requestFocus();return;}
        if(matches.isEmpty())return;
        ((RemoteGrid)grid).go(1);
    }
    private List<Entry> library(String type)throws Exception{
        if(cache.containsKey(type))return cache.get(type);
        Catalogue source=sources.get(type);
        Catalogue.Data data=source.peek();
        if(data==null)data=source.saved();
        if(closed)throw new InterruptedException();
        if(data==null){
            // Release the browser worker as soon as classification completes, before disk I/O.
            ArrayBlockingQueue<Catalogue.Data> ready=new ArrayBlockingQueue<>(1);
            CountDownLatch done=new CountDownLatch(1);
            loaders.execute(()->{
                try{source.load(api,d->{ready.offer(d);done.countDown();});}
                catch(Exception unavailable){if(BuildConfig.DEBUG)android.util.Log.e("StreamNovaMovies","Load failed",unavailable);}
                finally{done.countDown();}
            });
            done.await();
            data=ready.poll();
            if(data==null)throw new java.io.IOException("Catalogue unavailable");
        }else if(!data.fresh()){
            // Never reset the active selection while the viewer is browsing.
            loaders.execute(()->{
                try{if(!closed)source.load(api,d->{});}
                catch(Exception unavailable){/* Keep the last complete catalogue. */}
            });
        }
        byId.put(type,data.index);groups.put(type,data.groups);cache.put(type,data.titles);
        return data.titles;
    }
    private boolean focusSearchFilter(){
        for(TextView chip:filters){
            if(filter.contentEquals(chip.getText()))return chip.requestFocus(View.FOCUS_UP);
        }
        return false;
    }
    private int firstRowEnd(){
        // A short group ends at the next full-width header, even mid-row.
        int limit=headers.keyAt(0)+1+columns;
        return Math.min(limit,headers.size()>1?headers.keyAt(1):posters.getItemCount());
    }
    private boolean downToResults(View chip,int key,KeyEvent event){
        if(key!=KeyEvent.KEYCODE_DPAD_DOWN||headers.size()==0)return false;
        if(event.getAction()!=KeyEvent.ACTION_DOWN)return true;
        // Tabs and results share the same left edge. Stay in this panel even
        // when the keyboard happens to have a closer key in the next row.
        int center=chip.getLeft()+chip.getWidth()/2;
        View nearest=null;
        int distance=Integer.MAX_VALUE;
        for(int i=headers.keyAt(0)+1,end=firstRowEnd();i<end;i++){
            RecyclerView.ViewHolder holder=grid.findViewHolderForAdapterPosition(i);
            if(holder==null)continue;
            View tile=holder.itemView;
            int delta=Math.abs(tile.getLeft()+tile.getWidth()/2-center);
            if(delta<distance){distance=delta;nearest=tile;}
        }
        if(nearest!=null)nearest.requestFocus(View.FOCUS_DOWN);
        return true;
    }
    private final class SearchGrid extends RecyclerView {
        SearchGrid(){super(LibraryPage.this.context);}

        @Override public boolean dispatchKeyEvent(KeyEvent event){
            if(event.getKeyCode()==KeyEvent.KEYCODE_DPAD_UP
                    &&event.getAction()==KeyEvent.ACTION_DOWN&&inFirstRow()){
                // Route Up before RecyclerView tries to scroll. The query's filter
                // stays authoritative even as Android changes view selection.
                if(focusSearchFilter())return true;
            }
            return super.dispatchKeyEvent(event);
        }

        private boolean inFirstRow(){
            View child=getFocusedChild();
            if(child==null||headers.size()==0)return false;
            int position=getChildAdapterPosition(child);
            return position>headers.keyAt(0)&&position<firstRowEnd();
        }
    }
    private void styleFilters(){
        for(TextView chip:filters){boolean active=filter.contentEquals(chip.getText());
            chip.setSelected(active);Glass.pill(chip,active);}
    }
    private final Map<String,List<Entry>> partial=new LinkedHashMap<>();
    private final Set<String> unavailable=new LinkedHashSet<>();
    private final Set<String> pending=new HashSet<>();

    // Each catalogue fills independently. Query changes never restart a download.
    private void prepareSearch(String type){
        if(cache.containsKey(type)||!loading.add(type))return;
        Catalogue source=sources.get(type);
        loaders.execute(()->{
            try{
                Catalogue.Data saved=source.saved();
                if(closed)return;
                if(saved!=null){
                    boolean stale=!saved.fresh();
                    publishSearch(type,saved,stale);
                    if(!stale)return;
                }
                if(saved==null){
                    if(!closed)source.load(api,data->publishSearch(type,data,false));
                }else synchronized(refreshLock){
                    if(!closed)source.load(api,data->publishSearch(type,data,false));
                }
            }catch(Exception error){
                // Keep provider addresses, credentials and exception messages out of logs.
                if(!closed){
                    android.util.Log.w("StreamNovaSearch",type+" "+error.getClass().getSimpleName());
                    for(StackTraceElement frame:error.getStackTrace()){
                        android.util.Log.w("StreamNovaSearch",frame.toString());
                        if(frame.getClassName().equals(Catalogue.class.getName()))break;
                    }
                }
                publishSearch(type,null,false);
            }
        });
    }
    private void publishSearch(String type,Catalogue.Data data,boolean stale){
        owner.runOnUiThread(()->{
            if(closed)return;
            if(data!=null)cache.put(type,data.titles);
            if(stale)refreshing.add(type);
            else{loading.remove(type);refreshing.remove(type);}
            if(activeKey.isEmpty()&&query.isEmpty()&&!filter.equals("All")&&includes(type)){suggestions();return;}
            if(activeKey.isEmpty()||!includes(type))return;
            if(data==null&&cache.containsKey(type)){
                unavailable.add(type+" refresh");
                refreshStatus();
                return;
            }
            searchTitles(generation,type,activeKey);
        });
    }
    private void suggestions(){
        String type=filter.equals("Movies")?"Movie":"Series";
        List<Entry> entries=cache.get(type);
        if(entries==null)return;
        List<Entry> sample=new ArrayList<>();
        for(int i=0;i<Math.min(100,entries.size())&&sample.size()<6;i++){
            Entry e=entries.get(i);
            if(e.safe()&&!prefs.get(type).hidden(e.category))sample.add(e);
        }
        if(sample.isEmpty())return;
        headers.clear();headers.put(0,"Browse "+filter.toLowerCase(Locale.ROOT));
        matches=sample;render();status.setText("Type a name or use Voice");
    }
    private boolean includes(String type){
        return filter.equals("All")||filter.equals(type.equals("Movie")?"Movies":"Series");
    }
    private volatile String activeKey="";
    // Worker-confined. Keep raw hits, before joining movie quality variants.
    private static final class LastHits {
        final String key;
        final java.lang.ref.WeakReference<List<Entry>> source;
        final List<Entry> hits;
        LastHits(String key,List<Entry> source,List<Entry> hits){
            this.key=key;this.source=new java.lang.ref.WeakReference<>(source);this.hits=hits;
        }
    }
    private final Map<String,LastHits> recentHits=new HashMap<>();
    private void searchTitles(int task,String type,String key){
        List<Entry> titles=cache.get(type);
        if(titles==null){
            report(task,type,Collections.emptyList(),true,true);
            return;
        }
        CategorySettings visibility=prefs.get(type);
        worker.execute(()->{
            if(closed||task!=generation||titles!=cache.get(type))return;
            List<Entry> found=new ArrayList<>();
            LastHits previous=recentHits.remove(type);
            List<Entry> candidates=previous!=null&&previous.source.get()==titles&&Discovery.refines(previous.key,key)
                    ?previous.hits:titles;
            for(Entry e:candidates){
                if(closed||task!=generation)return;
                if(Discovery.matches(e.name,key)&&!visibility.hidden(e.category))found.add(e);
            }
            if(closed||task!=generation||titles!=cache.get(type))return;
            if(found.size()<=4096)recentHits.put(type,new LastHits(key,titles,found));
            report(task,type,type.equals("Movie")?groupMovies(found):found,true,false);
        });
    }
    private void refreshStatus(){
        if(opening!=null){status.setText("Loading "+opening+"…");return;}
        int count=resultCount;
        boolean busy=!pending.isEmpty();
        for(String type:refreshing)if(includes(type))busy=true;
        status.setText(count==0?(busy?"Searching…":"0 results"):
            java.text.NumberFormat.getIntegerInstance().format(count)+(count==1?" result":" results")+
            (count>matches.size()?"    •    Choose a filter to see all":""));
        if(!busy&&count==0&&unavailable.isEmpty()){
            noHitsTitle.setText("No results for “"+query+"”");noHits.setVisibility(View.VISIBLE);
        }else noHits.setVisibility(View.GONE);
        if(busy&&count>0)status.append("   •   Searching…");
        if(!unavailable.isEmpty())status.append("   •   "+TextUtils.join(", ",unavailable)+" unavailable. Select the filter to retry.");
    }
    private void report(int task,String source,List<Entry> entries,boolean last,boolean failed){
        if(closed||task!=generation)return;
        String key=activeKey;
        List<Entry> batch=new ArrayList<>(entries.size());
        List<Entry> rest=new ArrayList<>();
        for(Entry e:entries){
            if(closed||task!=generation)return;
            (Discovery.folded(e.name).equals(key)?batch:rest).add(e);
        }
        batch.addAll(rest);
        owner.runOnUiThread(()->{
            if(closed||task!=generation)return;
            if(last)pending.remove(source.equals("Upcoming")?"Live TV":source);
            if(failed)unavailable.add(source);
            partial.put(source,batch);
            Entry held=null;
            View focused=grid.getFocusedChild();
            if(focused!=null){
                int index=grid.getChildAdapterPosition(focused);
                if(index>=0&&headers.get(index)==null&&offset(index)<matches.size())held=matches.get(offset(index));
            }
            ArrayList<Entry> all=new ArrayList<>();headers.clear();resultCount=0;
            int restore=-1;
            for(String type:new String[]{"Live TV","On now","Movie","Series","Upcoming"}){
                List<Entry> items=partial.get(type);
                if(items==null||items.isEmpty())continue;
                String label=type.equals("Movie")?"Movies":type.equals("Live TV")?"Channels":type;
                if(!filter.equals("All")&&!filter.equals(label))continue;
                int size=items.size(),displayed=filter.equals("All")?Math.min(columns,size):size;
                resultCount+=size;
                headers.put(all.size()+headers.size(),label+"    ·    "+size);
                if(held!=null){
                    int found=items.indexOf(held);
                    if(found>=0&&found<displayed)restore=all.size()+headers.size()+found;
                }
                all.addAll(items.subList(0,displayed));
            }
            matches=all;render();
            refreshStatus();
            if(restore>=0){
                final int to=restore;
                grid.scrollToPosition(to);
                grid.post(()->{
                    if(!closed&&task==generation&&grid.hasFocus()){
                        RecyclerView.ViewHolder target=grid.findViewHolderForAdapterPosition(to);
                        if(target!=null)target.itemView.requestFocus();
                    }
                });
            }
        });
    }
    private void liveSearch(int task,String key){
        List<Entry> stations=new ArrayList<>();
        for(Models.Channel ch:channels){
            if(task!=generation||closed)return;
            if(Discovery.matches(ch.name,key)||(!ch.name.equals(ch.display)&&Discovery.matches(ch.display,key))){
                Entry e=new Entry(ch.display,ch.id,"Live TV",ch.logo,"",guide.nowText(ch));e.channel=ch;stations.add(e);
            }
        }
        boolean onlyStations=filter.equals("Channels");
        report(task,"Live TV",stations,onlyStations,false);
        if(onlyStations)return;
        long now=System.currentTimeMillis();
        java.text.DateFormat clock=android.text.format.DateFormat.getTimeFormat(owner);
        java.text.DateFormat day=new java.text.SimpleDateFormat("EEE",Locale.getDefault());
        List<Entry> airing=new ArrayList<>(),upcoming=new ArrayList<>();
        for(Models.Channel ch:channels){
            if(task!=generation||closed)return;
            List<Models.Programme> schedule=GuideFixture.listings(ch,guide.forChannel(ch));
            if(schedule==null)continue;
            for(Models.Programme show:schedule){
                if(show.end<=now||!Discovery.matches(show.title,key))continue;
                Date start=new Date(show.start);
                String when=(show.start<=now?"On now":day.format(start))+"  "+clock.format(start);
                Entry e=new Entry(show.title,ch.id,"Live TV",ch.logo,"",ch.display+"  •  "+when);
                e.channel=ch;e.programme=show;(show.start<=now?airing:upcoming).add(e);
            }
        }
        report(task,"On now",airing,false,false);
        if(task!=generation||closed)return;
        Collections.sort(upcoming,(a,b)->Long.compare(a.programme.start,b.programme.start));
        report(task,"Upcoming",upcoming,true,false);
    }
    private void search(){
        selection++;opening=null;
        final int task=++generation;final String term=query,group=selectedGroup,scope=filter;
        final boolean universal=section.equals("Search");
        final String key=Discovery.folded(term);
        if(universal){
            pad.hideIme();
            activeKey=key;
            headers.clear();partial.clear();unavailable.clear();pending.clear();matches=Collections.emptyList();posters.notifyDataSetChanged();
            grid.scrollToPosition(0);
            resultCount=0;grid.setVisibility(View.VISIBLE);noHits.setVisibility(View.GONE);
            if(key.isEmpty()){
                status.setText("Type a name or use Voice");
                if(scope.equals("All")||scope.equals("Channels")||scope.equals("On now")||scope.equals("Upcoming")){
                    liveWorker.execute(()->{
                        long now=System.currentTimeMillis();List<Entry> sample=new ArrayList<>();
                        for(Models.Channel c:channels){
                            if(closed||task!=generation||sample.size()>=6)break;
                            Models.Programme show=owner.programmeAt(c,now);
                            if(scope.equals("Upcoming"))show=show==null?null:owner.programmeAt(c,show.end);
                            if(show==null&&!scope.equals("All")&&!scope.equals("Channels"))continue;
                            if(scope.equals("Channels"))show=null;
                            String name=show==null?c.display:show.title;
                            if(Discovery.adult(name)||Discovery.adult(c.display))continue;
                            Entry e=new Entry(name,c.id,"Live TV",c.logo,"",show==null?"":c.display);
                            e.channel=c;e.programme=show;sample.add(e);
                        }
                        owner.runOnUiThread(()->{
                            if(closed||generation!=task||sample.isEmpty())return;
                            headers.put(0,scope.equals("Upcoming")?"Coming up":scope.equals("Channels")?"Channels":"Live TV");
                            matches=sample;render();status.setText("Type a name or use Voice");
                        });
                    });
                }else suggestions();
                return;
            }
            status.setText("Searching…");
            if(scope.equals("All")||scope.equals("Channels")||scope.equals("On now")||scope.equals("Upcoming")){
                pending.add("Live TV");liveWorker.execute(()->{
                    try{liveSearch(task,key);}catch(RuntimeException failure){
                        report(task,"Upcoming",Collections.emptyList(),true,true);
                    }
                });
            }
            for(String type:new String[]{"Movie","Series"}){
                if(!includes(type))continue;
                pending.add(type);
                if(cache.containsKey(type))searchTitles(task,type,key);
                else prepareSearch(type);
            }
            return;
        }
        final long started=android.os.SystemClock.elapsedRealtime();
        final boolean firstLoad=!categoriesLoaded&&group.isEmpty()&&term.isEmpty();
        status.setText("Loading…");
        worker.execute(()->{
            if(task!=generation||closed)return;
            List<Entry> found=new ArrayList<>();List<String> missing=new ArrayList<>();
            for(String type:new String[]{"Movie","Series"}){
                if(type.equals("Movie")&&section.equals("Series")||type.equals("Series")&&section.equals("Movies"))continue;
                found.clear();
                try{
                    List<Entry> data=library(type);
                    if(firstLoad){
                        android.util.Log.i("StreamNovaMovies",section+" count="+data.size()+" catalogue ready ms="+(android.os.SystemClock.elapsedRealtime()-started));
                        ArrayList<Entry> lead=new ArrayList<>(),resume=new ArrayList<>();
                        Set<String> keys=new HashSet<>();
                        Map<String,Entry> index=byId.get(type);
                        if(layoutMode==0&&index!=null)for(String keyName:history.store.getAll().keySet()){
                            if(!keyName.startsWith("recent/"+type+"/"))continue;
                            Entry saved=index.get(keyName.substring(("recent/"+type+"/").length()));
                            if(saved!=null&&saved.safe()&&!prefs.get(type).hidden(saved.category)&&history.onShelf(saved.key(),cinema.mediaKey(saved)))resume.add(saved);
                        }
                        Collections.sort(resume,(a,b)->Long.compare(history.recent(b.key()),history.recent(a.key())));
                        for(Entry item:data){
                            if(item.safe()&&!prefs.get(type).hidden(item.category)&&keys.add(item.quality.isEmpty()?item.key():identity(item)))lead.add(item);
                            if(lead.size()==6)break;
                        }
                        if(!lead.isEmpty())owner.runOnUiThread(()->{
                            if(closed||generation!=task||!collection.equals("Discover")||categoriesLoaded)return;
                            early.clear();early.addAll(lead);continuing.clear();continuing.addAll(resume);
                            feature(continuing.isEmpty()?lead.get(0):continuing.get(0));
                            if(layoutMode==0&&shelves.getChildCount()==0){
                                awaitingDeck=true;leadRows();
                                grid.setVisibility(View.GONE);deck.setVisibility(View.VISIBLE);measureRow(firstCard);
                            }
                            android.util.Log.i("StreamNovaMovies",section+" first shelf bound ms="+(android.os.SystemClock.elapsedRealtime()-started));
                        });
                    }
                    for(Entry entry:data){
                    if(closed||generation!=task)return;
                    if(!prefs.get(type).hidden(entry.category)&&(group.isEmpty()||prefs.get(type).contains(group,entry.category))
                            &&(term.isEmpty()||Discovery.matches(entry.name,key)))found.add(entry);
                }}
                catch(Exception e){if(BuildConfig.DEBUG)android.util.Log.e("StreamNovaMovies","Read failed",e);missing.add(type);}
            }
            if(prefs.get(section.equals("Movies")?"Movie":"Series").isMerged(group)){
                Set<String> seen=new HashSet<>();
                java.util.Iterator<Entry> it=found.iterator();while(it.hasNext())if(!seen.add(it.next().id))it.remove();
                Collections.sort(found,(a,b)->CategorySettings.compareNames(a.name,b.name));
            }
            List<Entry> results=groupMovies(found);
            List<Entry> recommended=new ArrayList<>();
            List<Entry> latest=new ArrayList<>(), ranked=new ArrayList<>(), hot=new ArrayList<>();
            List<Entry> providerChart=new ArrayList<>();
            Map<String,Boolean> chartGroups=new HashMap<>();
            if(featured!=null && group.isEmpty() && term.isEmpty()){
                for(Entry e:results){
                    if(!e.safe())continue;
                    if(e.meta.added>0)latest.add(e);
                    if(e.meta.popularity>0)ranked.add(e);
                    if(trendRank(e)>0)hot.add(e);
                    Boolean inChart=chartGroups.get(e.groupName);
                    if(inChart==null){inChart=TREND_GROUP.matcher(e.groupName).find();chartGroups.put(e.groupName,inChart);}
                    if(inChart)providerChart.add(e);
                }
                // Compute once per catalogue generation on the existing worker.
                Set<String> tastes=new HashSet<>();
                Map<String,?> stored=history.store.getAll();
                String mediaType=section.equals("Movies")?"Movie":"Series";
                Map<String,Entry> indexed=byId.get(mediaType);
                if(indexed!=null)for(String saved:stored.keySet()){
                    if(!saved.startsWith("recent/"+mediaType+"/")&&!(saved.startsWith("fav/"+mediaType+"/")&&Boolean.TRUE.equals(stored.get(saved))))continue;
                    Entry e=indexed.get(saved.substring(saved.lastIndexOf('/')+1));
                    if(e==null||!e.safe()||prefs.get(mediaType).hidden(e.category))continue;
                    tastes.addAll(Discovery.tags(e.meta.genre+" "+e.groupName));
                    if(tastes.size()>=6)break;
                }
                if(!tastes.isEmpty())for(Entry e:results){
                    if(!e.safe()||stored.containsKey("recent/"+e.key()))continue;
                    if(!Collections.disjoint(tastes,Discovery.tags(e.meta.genre+" "+e.groupName)))recommended.add(e);
                    if(recommended.size()>=48)break;
                }
                Collections.sort(latest,(a,b)->Long.compare(b.meta.added,a.meta.added));
                Collections.sort(ranked,(a,b)->Double.compare(b.meta.popularity,a.meta.popularity));
                Collections.sort(hot,(a,b)->Double.compare(trendRank(a),trendRank(b)));
            }
            // Never use release dates or star ratings as evidence of a trend.
            String chartLabel=!hot.isEmpty()?"":!providerChart.isEmpty()?"Provider picks":"By provider popularity";
            List<Entry> chart=new ArrayList<>(10);
            Set<String> chartKeys=new HashSet<>();
            List<Entry> candidates=!hot.isEmpty()?hot:!providerChart.isEmpty()?providerChart:ranked;
            for(Entry entry:candidates){
                if(chartKeys.add(identity(entry)))chart.add(entry);
                if(chart.size()==10)break;
            }
            owner.runOnUiThread(()->{if(!closed&&task==generation){
                if(firstLoad)android.util.Log.i("StreamNovaMovies",section+" all shelves ready ms="+(android.os.SystemClock.elapsedRealtime()-started));
                newTitles=latest;popular=ranked;trending=chart;chartSource=chartLabel;picks=recommended;
                if(rail!=null&&!categoriesLoaded){
                    List<Models.Category> available=groups.get(section.equals("Movies")?"Movie":"Series");
                    if(available!=null){rail.load(available,!ranked.isEmpty(),!chart.isEmpty());categoriesLoaded=true;}
                }
                boolean restore=deck!=null&&deck.hasFocus()&&!awaitingDeck;
                Object anchor=restore&&deck.findFocus()!=null?deck.findFocus().getTag():null;
                catalogueMatches=results;applyCollection();
                if(restore&&firstCard!=null){
                    View kept=anchor==null?null:shelves.findViewWithTag(anchor);
                    (kept!=null?kept:firstCard).requestFocus();
                }
                openPending();if(!missing.isEmpty())status.append("   •   Unavailable: "+TextUtils.join(", ",missing));
            }});
        });
    }
    private static final java.util.regex.Pattern QUALITY_TAG=java.util.regex.Pattern.compile(
            "(?i)\\s*[-|:]?\\s*[\\[(]?(?:4k|uhd|fhd|hd|1080p|720p|2160p)[\\])]?$");
    private String identity(Entry e){
        if(e.matchKey==null)e.matchKey=QUALITY_TAG.matcher(e.name).replaceFirst("").trim().toLowerCase(Locale.ROOT)+"|"+e.catalogueYear;
        return e.matchKey;
    }

    // Only combine unambiguous, explicitly labelled qualities. Keep every provider ID for history.
    private List<Entry> groupMovies(List<Entry> source){
        // Most titles have only one quality. Allocate variant lists only for collisions.
        Map<String,Entry> singles=new HashMap<>();
        Map<String,List<Entry>> groups=new HashMap<>();
        for(Entry e:source){
            if(!e.type.equals("Movie") || e.quality.isEmpty())continue;
            String key=identity(e);
            Entry first=singles.get(key);
            if(first==null){singles.put(key,e);continue;}
            List<Entry> options=groups.get(key);
            if(options==null){options=new ArrayList<>(3);options.add(first);groups.put(key,options);}
            options.add(e);
        }
        if(groups.isEmpty())return source;
        List<Entry> result=new ArrayList<>(source.size());
        for(Entry e:source){
            if(!e.type.equals("Movie")||e.quality.isEmpty()){result.add(e);continue;}
            List<Entry> options=groups.get(identity(e));
            if(options==null || options.size()>5){result.add(e);continue;}
            Set<String> qualities=new HashSet<>();
            for(Entry option:options)qualities.add(option.quality);
            if(qualities.size()!=options.size()){result.add(e);continue;}
            if(e!=options.get(0))continue;
            List<Entry> ordered=new ArrayList<>(options);
            Collections.sort(ordered,(a,b)->Integer.compare(qualityOrder(a),qualityOrder(b)));
            Entry first=ordered.get(0);
            Entry card=new Entry(first.name,first.id,first.type,first.art,first.ext,first.summary,first.category);
            card.catalogueYear=first.catalogueYear;card.groupName=first.groupName;
            for(Entry v:ordered){card.adult|=v.adult;card.unclassified|=v.unclassified;}
            card.meta=first.meta;card.ultraHD=first.ultraHD;card.quality=first.quality;card.variants=ordered;
            result.add(card);
        }
        return result;
    }
    private int qualityOrder(Entry e){
        return Arrays.asList("4K UHD","1080p","720p","HD","SD").indexOf(e.quality);
    }
    private volatile Entry featuredEntry;
    private final ExecutorService featureWorker=Executors.newSingleThreadExecutor();
    private final Map<String,Long> absentArt=new LinkedHashMap<>();
    private void requestWideArt(View hero,Entry item){
        if(Cinema.hasWide(item)||!item.safe()||closed)return;
        Long last=absentArt.get(item.key());
        if(last!=null&&android.os.SystemClock.elapsedRealtime()-last<60000){
            cinema.refreshArt(hero,item);return;
        }
        hero.postDelayed(()->{
            if(closed||featuredEntry!=item||!hero.isShown()||opening!=null)return;
            featureWorker.execute(()->{
                if(closed||featuredEntry!=item)return;
                String result="";
                try{
                    JSONObject data=api.details(item.type.equals("Movie"),item.id);
                    result=new EpisodeInfo(data).backdrop();
                }catch(Exception unavailable){/* Fall back to the poster only after the attempt. */}
                final String wide=result;
                owner.runOnUiThread(()->{
                    if(closed)return;
                    if(!wide.isEmpty()&&!wide.equals(item.art))item.meta.backdrop=wide;
                    else{
                        absentArt.put(item.key(),android.os.SystemClock.elapsedRealtime());
                        if(absentArt.size()>64)absentArt.remove(absentArt.keySet().iterator().next());
                    }
                    if(featuredEntry==item&&hero.isAttachedToWindow())cinema.refreshArt(hero,item);
                });
            });
        },110);
    }
    private void feature(Entry item){
        if(featured==null||item==featuredEntry||!item.safe())return;
        featuredEntry=item;
        if(banner==null)banner=cinema.new Spotlight(layoutMode!=0);
        if(banner.frame.getParent()!=featured){
            featured.removeAllViews();featured.addView(banner.frame,-1,-1);
        }
        banner.bind(item,()->select(item),()->select(item,true));
        requestWideArt(banner.frame,item);
    }
    private String countLabel(int count){
        return count==0?"No matches":java.text.NumberFormat.getIntegerInstance().format(count)+(count==1?" title":" titles");
    }
    private void render(){
        if(grid instanceof RemoteGrid)((RemoteGrid)grid).cancelMove();
        posters.notifyDataSetChanged();
        int count=matches.size();
        status.setText(countLabel(count));
        if(featured!=null){
            featured.setVisibility(View.VISIBLE);
            if(count==0){
                featuredEntry=null;featured.removeAllViews();
                TextView empty=label(collection.isEmpty()?"No titles to display":collection.equals("Collections")?namedShelf+"   •   Hold OK on a title to add it":collection+"   •   No titles yet",24,WHITE,true);
                empty.setGravity(Gravity.CENTER);featured.addView(empty,-1,-1);
            }
            if(count>0){
                Entry pick=null;
                for(Entry entry:matches)if(entry.safe()){pick=entry;break;}
                if(layoutMode==0&&collection.equals("Discover")){
                    if(awaitingDeck&&featuredEntry!=null)pick=featuredEntry;
                    else if(!continuing.isEmpty())pick=continuing.get(0);
                    else if(!early.isEmpty())pick=early.get(0);
                }
                if(pick!=null)feature(pick);
                else{featured.removeAllViews();featuredEntry=null;featured.setVisibility(View.GONE);}
            }
        }
    }
    private final class Card extends RecyclerView.ViewHolder {
        final ImageView image;
        final TextView name,kind,badge,score,placeholder;
        Card(LinearLayout tile,boolean header){
            super(tile);
            if(header){
                tile.setLayoutParams(new RecyclerView.LayoutParams(-1,pad==null?0:dp(30)));
                name=label("",18,WHITE,true);tile.addView(name,-1,-1);image=null;kind=null;badge=null;score=null;placeholder=null;return;
            }
            focus(tile,0);spotlight(tile);tile.setFocusableInTouchMode(true);tile.setPadding(dp(3),dp(3),dp(3),dp(3));
            FrameLayout cover=new FrameLayout(context);cover.setBackground(shape(TILE,0));cover.setClipToOutline(true);
            int width=context.getResources().getConfiguration().screenWidthDp;
            tile.addView(cover,-1,dp(section.equals("Search")?90:layoutMode==1?(width-138)*3/16:Math.max(117,((width-84)/columns-10)*3/2)));
            placeholder=label("",15,WHITE,true);placeholder.setGravity(Gravity.CENTER);
            placeholder.setMaxLines(3);placeholder.setPadding(dp(9),dp(16),dp(9),dp(4));
            cover.addView(placeholder,-1,-1);
            image=new ImageView(context);image.setScaleType(ImageView.ScaleType.CENTER_CROP);cover.addView(image,-1,-1);
            badge=label("",11,WHITE,true);badge.setBackground(shape(0xcc0b0b0e,0));
            cover.addView(badge,new FrameLayout.LayoutParams(-2,-2,Gravity.TOP|Gravity.START));
            score=label("",11,0xffffd272,true);score.setBackground(shape(0xcc0b0b0e,0));
            cover.addView(score,new FrameLayout.LayoutParams(-2,-2,Gravity.TOP|Gravity.END));
            name=label("",13,WHITE,true);name.setSingleLine();name.setGravity(Gravity.CENTER);tile.addView(name,-1,dp(21));
            kind=label("",13,MIST,false);kind.setMaxLines(2);tile.addView(kind);
            RecyclerView.LayoutParams lp=new RecyclerView.LayoutParams(-1,-2);lp.setMargins(dp(2),dp(2),dp(2),dp(2));tile.setLayoutParams(lp);
        }
    }
    private final class Posters extends RecyclerView.Adapter<Card>{
        public int getItemCount(){return matches.size()+(pad==null?1:headers.size());}
        public int getItemViewType(int position){return (pad==null?position==0:headers.get(position)!=null)?0:1;}
        public Card onCreateViewHolder(ViewGroup parent,int type){return new Card(column(),type==0);}
        public void onBindViewHolder(Card card,int position){
            if(getItemViewType(position)==0){if(pad!=null)card.name.setText(headers.get(position));return;}
            if(layoutMode!=0&&!measured&&position==1)measureRow(card.itemView);
            Entry e=matches.get(pad==null?position-1:offset(position));card.name.setText(collection.equals("Trending")?position+"   "+e.name:e.name);
            card.placeholder.setText(e.channel==null?e.name:e.channel.display);
            card.placeholder.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            card.image.setImageDrawable(null);card.image.setVisibility(View.INVISIBLE);card.image.setBackgroundColor(TILE);
            card.image.setScaleType(e.channel==null?ImageView.ScaleType.CENTER_CROP:ImageView.ScaleType.FIT_CENTER);
            if((pad!=null||layoutMode==1)&&e.channel==null)ChannelArt.landscape(e.image(),card.image);
            else ChannelArt.load(e.art,card.image);
            String rating=Metadata.score(e.meta.rating)>0?"★ "+e.meta.stars():"";
            String tag=e.quality.equals("4K UHD")?"4K":e.quality;
            card.score.setText(" "+rating+" ");
            card.score.setVisibility(rating.isEmpty()?View.GONE:View.VISIBLE);
            card.badge.setText(" "+tag+" ");
            card.badge.setVisibility(tag.isEmpty()?View.GONE:View.VISIBLE);
            card.itemView.setOnFocusChangeListener((v,focused)->{if(focused)feature(e);});
            card.kind.setVisibility(section.equals("Search")?View.VISIBLE:View.GONE);
            card.kind.setSingleLine();card.kind.setGravity(Gravity.CENTER);
            card.kind.setText(e.channel==null?e.type:e.summary.isEmpty()?"Live TV":e.summary);
            card.itemView.setContentDescription(e.programme!=null?e.name+", "+e.summary:
                    collection.isEmpty()?e.name:collection+", "+e.name);
            attachMenu(card.itemView,e,collection.equals("Recently watched")||collection.equals("Continue Watching"));card.itemView.setOnClickListener(v->select(e));
        }
    }
    private void updateContinuing(){
        if(closed||featured==null)return;
        if(!collection.equals("Discover")||layoutMode!=0){refreshShelves();return;}
        String type=section.equals("Movies")?"Movie":"Series";
        Map<String,Entry> index=byId.get(type);
        if(index==null)return;
        List<Entry> updated=new ArrayList<>();
        for(String key:history.unfinished()){
            if(!key.startsWith(type+"/"))continue;
            Entry e=index.get(key.substring(type.length()+1));
            if(e!=null&&e.safe()&&!prefs.get(type).hidden(e.category))updated.add(e);
        }
        Collections.sort(updated,(a,b)->Long.compare(history.recent(b.key()),history.recent(a.key())));
        if(continuing.equals(updated))return;
        continuing.clear();continuing.addAll(updated);
        boolean focus=deck.hasFocus();
        Object anchor=focus&&deck.findFocus()!=null?deck.findFocus().getTag():null;
        awaitingDeck=false;
        if(!categoriesLoaded){
            shelves.removeAllViews();firstCard=null;onDeck.clear();tracked.clear();leadRows();awaitingDeck=true;
        }else applyCollection();
        if(focus&&firstCard!=null){
            View kept=anchor==null?null:shelves.findViewWithTag(anchor);
            (kept==null?firstCard:kept).requestFocus();
        }
    }
    void returnFromPlayback(){
        if(!launched)return;
        launched=false;
        if(collection.equals("Discover"))updateContinuing();
        if(collection.equals("Continue Watching")||collection.equals("Recently watched"))refreshShelves();
        else if(deck!=null&&deck.isShown()){
            for(Map.Entry<View,Entry> card:tracked.entrySet()){
                ProgressBar bar=(ProgressBar)card.getKey();
                int pct=history.percent(cinema.mediaKey(card.getValue()));
                bar.setProgress(pct);bar.setVisibility(pct>0&&pct<100?View.VISIBLE:View.GONE);
            }
        }
        if(featuredEntry!=null){
            Entry current=featuredEntry;
            featuredEntry=null;
            feature(current);
        }
    }
    private void refreshShelves(){
        if(featured==null||collection.isEmpty()||collection.equals("Discover")||collection.equals("Trending"))return;
        View focused=grid.getFocusedChild();
        int before=focused==null?-1:grid.getChildAdapterPosition(focused);
        String key=before>0&&before<=matches.size()?matches.get(before-1).key():null;
        int top=focused==null?0:focused.getTop();
        applyCollection();
        if(key!=null&&!matches.isEmpty()){
            int pos=Math.min(before,matches.size());
            for(int i=0;i<matches.size();i++)if(matches.get(i).key().equals(key)){pos=i+1;break;}
            ((GridLayoutManager)grid.getLayoutManager()).scrollToPositionWithOffset(pos,top);
            final int dest=pos;
            grid.post(()->{if(!closed&&grid.isShown())((RemoteGrid)grid).go(dest);});
        }
    }
    private String favouriteText(Entry e){return history.favourite(e.key())?"Remove from favourites":"Add to favourites";}
    private void toggle(Entry e){if(owner.mirrored())return;history.toggle(e.key());refreshShelves();}
    private void attachMenu(View view,Entry e,boolean recent){
        view.setOnLongClickListener(v->{
            v.requestFocus();
            if(e.channel!=null){owner.channelOptions(e.channel,()->watch.play(e.channel));return true;}
            String media=e.type.equals("Series")?history.lastEpisode(e.key()):e.key();
            long pos=history.position(media);
            List<String> actions=new ArrayList<>();actions.add("Open");actions.add(favouriteText(e));
            if(pos>0)actions.add("Resume from "+WatchHistory.time(pos));
            if(e.safe()&&e.type.equals("Series"))actions.add("Save to collection");
            if(history.onShelf(e.key(),media)){
                actions.add("Remove from Continue Watching");
                actions.add("Clear Continue Watching…");
            }
            if(recent&&collection.equals("Recently watched"))actions.add("Remove from recently watched");
            TitleMenu.show(owner,e.name,actions,section.equals("Search"),(d,i)->{
                if(i==0)select(e);else if(i==1)toggle(e);
                else if(actions.get(i).startsWith("Resume"))select(e,true);
                else if(actions.get(i).equals("Save to collection"))
                    new LibraryTools(owner,history).membership(e.key(),()->{if(!closed&&collection.equals("Collections"))refreshShelves();});
                else if(actions.get(i).startsWith("Clear"))new LibraryTools(owner,history).confirmClear(this::updateContinuing);
                else if(actions.get(i).equals("Remove from Continue Watching")){
                    history.dismiss(Collections.singletonList(e.key()));updateContinuing();
                }else{history.forget(e.key());refreshShelves();}
            });return true;
        });
    }
    private void select(Entry e){select(e,false);}
    private void select(Entry e,boolean resume){
        final int task=++selection;
        opening=null;
        if(pad!=null&&(e.channel!=null||e.safe()))pad.remember();
        if(e.channel!=null){
            if(e.programme!=null&&e.programme.start>System.currentTimeMillis()){
                String key=e.programme.start+"/"+e.channel.id;
                new AlertDialog.Builder(owner).setTitle(e.name).setMessage(e.summary)
                    .setNeutralButton(GuideReminders.has(key)?"Remove reminder":"Remind me in app",
                        (d,i)->GuideReminders.toggle(key,e.channel.display+" • "+e.name))
                    .setNegativeButton("Back",null).setPositiveButton("Watch channel live",(d,i)->watch.play(e.channel)).show();
            }else watch.play(e.channel);
            return;
        }
        opening=e.name;status.setText("Loading "+e.name+"…");
        detailsWorker.execute(()->{
            if(closed||task!=selection)return;
            try{
                boolean movie=e.type.equals("Movie");
                JSONObject data=api.details(movie,e.id);
                EpisodeInfo details=new EpisodeInfo(data);
                List<Entry> versions=movie?versions(e):Collections.emptyList();
                Entry alternate=hdVersion(e);
                owner.runOnUiThread(()->{
                    if(closed||task!=selection)return;
                    opening=null;
                    if(pad!=null)status.setText(e.name);else status.setText(countLabel(matches.size()));
                    e.meta.fill(data,details);
                    e.meta.fill(EpisodeInfo.object(data.opt(movie?"movie_data":"series_info")));
                    e.meta.fill(EpisodeInfo.object(data.opt("info")));
                    String imdb=details.imdbId();
                    if(!imdb.isEmpty())e.meta.imdb=imdb;
                    String overview=details.synopsis();
                    if(!overview.isEmpty())e.summary=plain(overview);
                    if(e.art.isEmpty())e.art=details.artwork(false,"movie_image","cover","poster_path","stream_icon");
                    if(featuredEntry==e&&featured!=null)cinema.refreshArt(featured,e);
                    if(movie){
                        if(resume)play(e,alternate,history.position(e.key()));
                        else movieDetails(e,alternate,versions);
                    }else seasons(e,data.optJSONObject("episodes"),alternate,resume);
                });
            }catch(Exception ex){
                owner.runOnUiThread(()->{
                    if(closed||task!=selection)return;
                    opening=null;
                    status.setText("Details unavailable");
                    if(e.type.equals("Movie")){
                        if(resume)play(e,null,history.position(e.key()));
                        else movieDetails(e,null,e.variants==null?Collections.singletonList(e):e.variants);
                    }
                });
            }
        });
    }

    private void showDetails(Cinema.Details sheet,Entry e){
        sheet.show();
        int task=selection;
        recommendations.execute(()->{
            if(closed||selection!=task)return;
            List<Entry> related=suggestions(e,task);
            owner.runOnUiThread(()->{
                if(!closed&&selection==task&&sheet.dialog.isShowing())sheet.related(related,this::select);
            });
        });
    }
    private List<Entry> suggestions(Entry e,int task){
        String genre=e.meta.genre;
        if(!e.safe())return Collections.emptyList();
        Set<String> tags=Discovery.tags(genre+" "+e.groupName);
        String series=familyName(e.name);
        boolean generic=Discovery.tags(e.groupName).isEmpty();
        TreeMap<Integer,List<Entry>> ranked=new TreeMap<>(Collections.reverseOrder());
        for(Entry other:cache.get(e.type)){
            if(closed||selection!=task)return Collections.emptyList();
            if(!other.safe()||prefs.get(e.type).hidden(other.category)||other.id.equals(e.id))continue;
            boolean same=series.length()>=5&&other.name.regionMatches(true,0,series,0,series.length())
                &&series.equalsIgnoreCase(familyName(other.name));
            if(!same&&other.meta.genre.isEmpty()&&other.groupName.equals(e.groupName)&&generic)continue;
            int rank=Discovery.rank(tags,Discovery.tags(other.meta.genre+" "+other.groupName),same);
            if(rank<=0)continue;
            List<Entry> bucket=ranked.get(rank);
            if(bucket==null){bucket=new ArrayList<>();ranked.put(rank,bucket);}
            if(bucket.size()<40)bucket.add(other);
        }
        Set<String> names=new HashSet<>();names.add(identity(e));
        List<Entry> related=new ArrayList<>();
        for(List<Entry> bucket:ranked.values())for(Entry item:bucket){
            if(names.add(identity(item)))related.add(item);
            if(related.size()==16)return related;
        }
        return related;
    }
    private String familyName(String title){
        return title.replaceFirst("\\s*\\((?:19|20)\\d{2}\\).*","").replaceFirst("[:：].*$","")
            .replaceFirst("(?i)\\s+(?:\\d{1,2}|II|III|IV|VI|VII|VIII)$","").trim();
    }
    private boolean samePrefix(Entry a,Entry b){
        String key=identity(a);
        int length=Math.min(5,key.lastIndexOf('|'));
        return length==0||b.name.trim().regionMatches(true,0,key,0,length);
    }
    private List<Entry> versions(Entry e){
        if(e.quality.isEmpty())return Collections.singletonList(e);
        String key=identity(e);
        Map<String,Entry> byQuality=new LinkedHashMap<>();
        for(Entry item:cache.get(e.type)){
            if(!item.catalogueYear.equals(e.catalogueYear)||!samePrefix(e,item))continue;
            if(!item.safe()||item.quality.isEmpty() || prefs.get(e.type).hidden(item.category) || !identity(item).equals(key))continue;
            Entry old=byQuality.put(item.quality,item);
            if(old!=null && !item.id.equals(old.id))return Collections.singletonList(e);
        }
        List<Entry> options=new ArrayList<>(byQuality.values());
        Collections.sort(options,(a,b)->Integer.compare(qualityOrder(a),qualityOrder(b)));
        return options;
    }
    private void movieDetails(Entry e,Entry alternate,List<Entry> versions){
        Cinema.Details sheet=cinema.new Details(e);
        long pos=history.position(e.key());
        if(pos>0)sheet.option("Resume from "+WatchHistory.time(pos),()->play(e,alternate,pos));
        sheet.option(pos>0?"Start over":"Play movie",()->play(e,alternate,0));
        sheet.extras(favouriteText(e),()->toggle(e));
        sheet.versions(versions,source->start(e,source,source.ultraHD?alternate:null,pos));
        showDetails(sheet,e);
    }
    private Entry episode(Entry series,String season,JSONObject row,int index){
        if(row==null||!row.optString("id").matches("[0-9]+"))return null;
        EpisodeInfo info=new EpisodeInfo(row);
        String still=info.artwork(true,"still_path","episode_image","still","thumbnail","image","movie_image","cover","stream_icon");
        String plot=plain(info.synopsis());
        if(still.equals(series.art)||still.equals(series.image())||!still.startsWith("http"))still="";
        String title=info.field("title","name").trim().replaceFirst("(?i)^.*?\\bS\\d{1,3}\\s*E\\d{1,4}\\b\\s*[-:|–.]*\\s*","");
        String episodeNumber=EpisodeInfo.episodeNumber(row,String.valueOf(index+1));
        if(title.isEmpty()||title.equalsIgnoreCase("null"))title="Episode "+episodeNumber;
        Entry ep=new Entry(title,row.optString("id"),"Episode",
            still,row.optString("container_extension","mp4"),plot);
        ep.meta.fill(EpisodeInfo.object(row.opt("info")));
        ep.meta.duration=info.runtime();
        ep.meta.rating=info.rating();ep.meta.ratings=info.ratings();
        ep.airDate=info.field("air_date","airdate","release_date","releasedate","releaseDate","first_aired");
        ep.recapStart=info.recapStart;ep.recapEnd=info.recapEnd;
        ep.meta.added=Metadata.timestamp(row.optString("added",""));
        ep.series=series;
        String ordinal=MediaFields.ordinal(season,true);
        ep.season=ordinal.isEmpty()?season:ordinal;
        ep.episode=episodeNumber;
        return ep;
    }
    private static String plain(String value){
        return value.contains("<")?android.text.Html.fromHtml(value).toString().trim():value.trim();
    }
    private String description(Entry ep){
        String facts="S"+ep.season+" E"+ep.episode;
        if(!ep.meta.duration.isEmpty())facts+="   •   "+ep.meta.duration;
        if(!ep.airDate.isEmpty())facts+="   •   "+ep.airDate;
        if(!ep.meta.ratings.isEmpty())facts+="\n"+ep.meta.ratings;
        else if(Metadata.score(ep.meta.rating)>0)facts+="   •   ★ "+ep.meta.stars()+"/10";
        return facts+"\n"+(ep.summary.isEmpty()?"Episode synopsis unavailable.":ep.summary)+ep.credit;
    }
    private void mark(List<Entry> items,boolean watched){
        history.mark(items,choices,watched);refreshShelves();
    }
    private boolean missing(Entry ep){
        return ep.summary.isEmpty()||ep.art.isEmpty()||ep.airDate.isEmpty()||MediaFields.generic(ep.name)
                ||ep.meta.duration.isEmpty()||Metadata.score(ep.meta.rating)<=0;
    }
    private boolean enrich(Entry ep,JSONObject data){
        if(data==null||number(ep.season)!=data.optInt("season",-1)||number(ep.episode)!=data.optInt("number",-1))return false;
        EpisodeInfo fields=new EpisodeInfo(data);
        String title=fields.field("name"),plot=fields.field("summary");
        if(MediaFields.generic(ep.name)&&!title.isEmpty())ep.name=title;
        if(ep.summary.isEmpty()&&!plot.isEmpty())ep.summary=plain(plot);
        if(ep.airDate.isEmpty())ep.airDate=fields.field("airdate");
        if(ep.meta.duration.isEmpty()&&data.optInt("runtime")>0)ep.meta.duration=data.optInt("runtime")+" min";
        if(ep.art.isEmpty())ep.art=fields.artwork(true,"image");
        JSONObject score=data.optJSONObject("rating");
        if(score!=null&&Metadata.score(ep.meta.rating)<=0){
            String value=MediaFields.score(score.optString("average",""),10);
            if(!value.isEmpty()){
                ep.meta.rating=value;
                ep.meta.ratings+=(ep.meta.ratings.isEmpty()?"":"   •   ")+"TVmaze "+value+"/10";
            }
        }
        ep.credit="\nEpisode information from TVmaze (CC BY-SA).";
        return true;
    }
    private void fillSeason(List<Entry> entries,RecyclerView list,TextView counter){
        int token=++seasonTicket;
        Entry first=entries.get(0),series=first.series;
        if(closed||!series.safe()||!owner.autoEpisodeDetails())return;
        boolean needed=false;
        for(Entry ep:entries)if(missing(ep)){needed=true;break;}
        if(!needed)return;
        String title=series.name,year=series.meta.year,id=series.meta.imdb;
        final String original=counter.getText().toString();
        counter.setText(original+"    •    Loading episode details…");
        list.postDelayed(()->{
            if(closed||token!=seasonTicket||!list.isAttachedToWindow()||!owner.autoEpisodeDetails())return;
            metadataWorker.execute(()->{
                if(closed||token!=seasonTicket||!owner.autoEpisodeDetails())return;
                Map<Integer,JSONObject> byNumber=new HashMap<>();
                try{
                    JSONArray rows=lookupCache.season(title,year,id,series.groupName,first.season);
                    if(rows!=null)for(int i=0;i<rows.length();i++){
                        JSONObject item=rows.optJSONObject(i);
                        if(item!=null&&item.optInt("number",-1)>0)byNumber.put(item.optInt("number"),item);
                    }
                }catch(Exception unavailable){
                    owner.runOnUiThread(()->{
                        if(!closed&&token==seasonTicket&&list.isAttachedToWindow())
                            counter.setText(original);
                    });
                    return;
                }
                owner.runOnUiThread(()->{
                    if(closed||token!=seasonTicket||!list.isAttachedToWindow()||!owner.autoEpisodeDetails())return;
                    boolean changed=false;
                    for(Entry ep:entries)if(missing(ep))changed|=enrich(ep,byNumber.get(number(ep.episode)));
                    if(changed){
                        counter.setText(original+"    •    TVmaze (CC BY-SA)");
                        list.getAdapter().notifyItemRangeChanged(0,entries.size(),"metadata");
                    }else counter.setText(original);
                });
            });
        },100);
    }
    private void episodeOptions(Entry ep,Entry alternate){
        long pos=history.position(ep.key());
        DetailSheet sheet=new DetailSheet(owner,"Season "+ep.season,ep.name,description(ep),ep.art,0);
        if(pos<=0)sheet.option("Play episode",()->playEpisode(ep,alternate,0));
        else sheet.option("Resume from "+WatchHistory.time(pos),()->playEpisode(ep,alternate,pos));
        if(pos>0)sheet.option("Start over",()->playEpisode(ep,alternate,0));
        TextView watched=sheet.stay(history.completed(ep.key())?"Mark as unwatched":"Mark as watched",()->{});
        watched.setOnClickListener(v->{
            mark(Collections.singletonList(ep),!history.completed(ep.key()));
            // Rebuild actions so old resume positions cannot be selected after a manual change.
            sheet.dismiss();episodeOptions(ep,alternate);
        });
        if(missing(ep)&&ep.series.safe()){
            TextView lookup=sheet.stay("Find details on TVmaze",()->{});
            lookup.setOnClickListener(v->lookupEpisode(ep,sheet,lookup,false));
            if(owner.autoEpisodeDetails()&&ep.summary.isEmpty()){
                // The list is detached when the viewer presses OK. Finish on the new sheet.
                lookup.post(()->{if(!closed&&sheet.showing()&&lookup.isEnabled()&&owner.autoEpisodeDetails())
                    lookupEpisode(ep,sheet,lookup,true);});
            }
        }
        if(ep.next!=null)sheet.option("Next episode",()->episodeOptions(ep.next,alternate));
        sheet.show();
    }
    private void lookupEpisode(Entry ep,DetailSheet sheet,TextView lookup,boolean automatic){
        lookup.setEnabled(false);lookup.setText("Looking up episode…");
        if(ep.summary.isEmpty())sheet.description(description(ep).replace("Episode synopsis unavailable.","Loading synopsis…"));
        metadataWorker.execute(()->{
            if(closed||automatic&&!owner.autoEpisodeDetails())return;
            JSONObject found=null;
            boolean failed=false;
            try{
                String name=ep.series.name,year=ep.series.meta.year,id=ep.series.meta.imdb;
                if(automatic){
                    JSONArray season=lookupCache.season(name,year,id,ep.series.groupName,ep.season);
                    for(int i=0;season!=null&&i<season.length();i++){
                        JSONObject row=season.optJSONObject(i);
                        if(row!=null&&row.optInt("number",-1)==number(ep.episode)){found=row;break;}
                    }
                }else found=EpisodeLookup.find(name,year,id,ep.series.groupName,ep.season,ep.episode);
            }catch(Exception unavailable){failed=true;}
            final JSONObject data=found;
            final boolean error=failed;
            owner.runOnUiThread(()->{
                if(closed||!sheet.showing()||automatic&&!owner.autoEpisodeDetails())return;
                boolean matched=enrich(ep,data);
                if(matched)sheet.refresh(ep.name,ep.art);
                sheet.description(description(ep));
                lookup.setEnabled(true);
                lookup.setText(error?"Lookup unavailable • Retry":matched?"Refresh episode details":"No matching episode • Retry");
                String link=matched?data.optString("url",""):"";
                if(!ep.summary.isEmpty()&&link.startsWith("https://www.tvmaze.com/episodes/")){
                    lookup.setText("TVmaze episode page");
                    lookup.setOnClickListener(x->{try{
                        owner.startActivity(new Intent(Intent.ACTION_VIEW,android.net.Uri.parse(link)));
                    }catch(ActivityNotFoundException ignored){}});
                }
            });
        });
    }
    private void seasons(Entry e,JSONObject episodes,Entry alternate,boolean resume){
        if(episodes==null||episodes.length()==0){status.setText("No episodes listed");return;}
        List<String> keys=new ArrayList<>();
        for(Iterator<String> it=episodes.keys();it.hasNext();)keys.add(it.next());
        Collections.sort(keys,(a,b)->Integer.compare(number(MediaFields.ordinal(a,true)),number(MediaFields.ordinal(b,true))));
        String last=history.lastEpisode(e.key());
        Entry previous=null, saved=null;
        List<List<Entry>> seasons=new ArrayList<>();
        for(String season:keys){
            JSONArray rows=episodes.optJSONArray(season);
            if(rows==null)continue;
            List<Entry> entries=new ArrayList<>();
            for(int i=0;i<rows.length();i++){
                Entry ep=episode(e,season,rows.optJSONObject(i),i);
                if(ep==null)continue;
                entries.add(ep);
                if(ep.key().equals(last))saved=ep;
            }
            if(entries.isEmpty())continue;
            Collections.sort(entries,(x,y)->Integer.compare(number(x.episode),number(y.episode)));
            for(Entry episode:entries){
                if(previous!=null)previous.next=episode;
                previous=episode;
            }
            seasons.add(entries);
        }
        if(seasons.isEmpty()){status.setText("No playable episodes listed");return;}
        choices.clear();for(List<Entry> season:seasons)choices.addAll(season);
        if(saved==null)saved=choices.get(0);
        while(history.completed(saved.key())&&saved.next!=null)saved=saved.next;
        final Entry current=saved==null?seasons.get(0).get(0):saved;
        long position=history.position(current.key());
        if(resume){playEpisode(current,alternate,position);return;}
        Cinema.Details sheet=cinema.new Details(e);
        String code="S"+current.season+" E"+current.episode;
        if(position>0){
            sheet.option("Resume "+code+" from "+WatchHistory.time(position),()->playEpisode(current,alternate,position));
            sheet.option("Start episode over",()->playEpisode(current,alternate,0));
        }else sheet.option("Play "+code,()->playEpisode(current,alternate,0));
        sheet.extras(favouriteText(e),()->toggle(e));
        sheet.onSeason=this::fillSeason;
        sheet.seasons(seasons,current,ep->episodeOptions(ep,alternate),(entries,watched)->{
            mark(entries,watched);sheet.dialog.dismiss();seasons(e,episodes,alternate,false);
        });
        showDetails(sheet,e);
    }
    void returnEpisode(boolean accepted){
        Entry episode=upNext, alternate=nextAlternate;
        upNext=null;
        nextAlternate=null;
        if(accepted && episode!=null && !closed)playEpisode(episode,alternate,history.position(episode.key()));
    }
    private int number(String s){try{return Integer.parseInt(s);}catch(NumberFormatException ex){return Integer.MAX_VALUE;}}
    private Entry hdVersion(Entry title){
        if(!title.ultraHD)return null;
        Entry found=null;
        for(Entry other:cache.get(title.type)){
            if(!other.safe()||other.ultraHD||!other.hd||other.id.equals(title.id)||prefs.get(title.type).hidden(other.category)
                    ||!samePrefix(title,other)||!identity(title).equals(identity(other)))continue;
            if(found!=null)return null;
            found=other;
        }
        return found;
    }
    private void playEpisode(Entry episode,Entry alternate,long position){
        upNext=episode.next;
        nextAlternate=alternate;
        String season=episode.season,number=episode.episode;
        if(alternate==null||!number.matches("[0-9]+")){play(episode,null,position);return;}
        int task=++selection;
        detailsWorker.execute(()->{
            Entry match=null;
            try{
                JSONObject seasons=api.details(false,alternate.id).optJSONObject("episodes");
                JSONArray list=seasons==null?null:seasons.optJSONArray(season);
                if(list==null&&seasons!=null&&!season.isEmpty()){
                    for(Iterator<String> keys=seasons.keys();keys.hasNext();){
                        String key=keys.next();
                        if(!season.equals(MediaFields.ordinal(key,true)))continue;
                        if(list!=null){list=null;break;}
                        list=seasons.optJSONArray(key);
                    }
                }
                for(int i=0;list!=null&&i<list.length();i++){
                    JSONObject row=list.optJSONObject(i);
                    if(row==null||!number.equals(EpisodeInfo.episodeNumber(row,""))||!row.optString("id").matches("[0-9]+")
                            ||row.optString("id").equals(episode.id))continue;
                    if(match!=null){match=null;break;}
                    match=new Entry(episode.name,row.optString("id"),"Episode","",row.optString("container_extension","mp4"),"");
                }
            }catch(Exception ignored){}
            final Entry hd=match;
            owner.runOnUiThread(()->{if(!closed&&task==selection)play(episode,hd,position);});
        });
    }
    private void play(Entry e,Entry alternate,long position){start(e,e,alternate,position);}
    private void start(Entry e,Entry source,Entry alternate,long position){
        Intent intent=new Intent(owner,PlayerActivity.class);intent.putExtra("vod",true);intent.putExtra("channel",e.name);
        intent.putExtra("watch_account",owner.watchAccount());intent.putExtra("watch_media",e.key());
        Entry parent=e.series==null?e:e.series;
        intent.putExtra("watch_title",parent.key());
        if(parent.safe()){
            ChannelArt.remember(owner,owner.watchAccount(),parent.key(),parent.image());
            intent.putExtra("history_name",parent.name);intent.putExtra("history_category",parent.category);
            android.net.Uri art=android.net.Uri.parse(parent.image()==null?"":parent.image());
            if(art.getHost()!=null&&art.getUserInfo()==null&&art.getQuery()==null&&art.getHost().endsWith(".tmdb.org"))
                intent.putExtra("history_art",art.toString());
        }
        owner.markMedia(parent);
        intent.putExtra("watch_episode",e.series==null?"":"S"+e.season+" E"+e.episode);
        intent.putExtra("watch_position",position);
        if(alternate!=null)intent.putExtra("hd_url",api.media(e.type.equals("Movie"),alternate.id,alternate.ext));
        intent.putExtra("url",api.media(e.type.equals("Movie"),source.id,source.ext));launched=true;
        MainActivity.playerHost=new java.lang.ref.WeakReference<>(owner);
        if(e.series!=null){
            if(source==e&&e.recapStart>=0&&e.recapEnd>e.recapStart){
                intent.putExtra("recap_start",e.recapStart);intent.putExtra("recap_end",e.recapEnd);
            }
            if(upNext!=null){
                String label="S"+upNext.season+" E"+upNext.episode;
                intent.putExtra("next_episode",label+" • "+upNext.name)
                    .putExtra("next_key",upNext.key()).putExtra("next_label",label);
            }
            owner.startActivityForResult(intent,EPISODE_REQUEST);
        }else owner.startActivity(intent);
    }
}
