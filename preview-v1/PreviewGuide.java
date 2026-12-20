package net.streamnova.tv;

import android.app.Activity;
import android.app.AlertDialog;
import android.view.*;
import android.widget.*;
import java.text.DateFormat;
import java.util.*;

final class PreviewGuide extends TvDesign {
    static final long HALF=30*60_000L, SPAN=4*HALF;
    static final int ROWS=12;
    final Activity activity;
    final GuideRepository guide;
    final List<Models.Channel> visible;
    final List<Models.Category> groups;
    final CategorySettings prefs;
    final Set<String> favourites;
    final PreviewHome.Watch watch;
    final Runnable back;
    final LinearLayout root;
    final DateFormat clock;
    List<Models.Channel> channels;
    String filter=null;
    int page=0;
    long base=System.currentTimeMillis()/HALF*HALF;
    String channelFocus="";
    long timeFocus=0;
    TextView detail, headline, timing;
    ProgressBar elapsed;
    private ImageView stationArt;
    private TextView stationText;
    private Thread lookup;
    private Runnable pendingLookup;
    private GuideRepository pageGuide;
    private final boolean mini;
    private long selectedStart,selectedEnd;
    private final Runnable progressTick = new Runnable() {
        public void run() {
            if (!root.isAttachedToWindow()) return;
            progress();
            root.postDelayed(this,15000);
        }
    };
    private void progress() {
        long now=System.currentTimeMillis();
        boolean current=selectedStart<=now && selectedEnd>now;
        elapsed.setVisibility(current?View.VISIBLE:View.INVISIBLE);
        if(current)elapsed.setProgress((int)(1000*(now-selectedStart)/(selectedEnd-selectedStart)));
    }
    private void describe(Models.Channel station,Models.Programme programme) {
        if(stationArt!=null){
            stationArt.setImageDrawable(null);ChannelArt.load(station.logo,stationArt);
            stationText.setText(station.display+"    •    OK to preview");
        }
        headline.setText(programme==null?"No listing":SportsListing.label(programme.title,programme.subtitle,programme.description));
        selectedStart=programme==null?0:programme.start;
        selectedEnd=programme==null?0:programme.end;
        String range=programme==null?"":time(selectedStart)+" – "+time(selectedEnd);
        timing.setText(station.display+"   •   "+(range.isEmpty()?time(timeFocus):range));
        detail.setText(programme==null?"No programme listed":programme.description);
        progress();
    }
    private void jump(long when) {
        long now=System.currentTimeMillis();
        base=Math.max(now,when)/HALF*HALF;
        timeFocus=Math.max(now,when);
        render();
    }
    private void dates() {
        Calendar tonight=Calendar.getInstance();
        tonight.set(Calendar.HOUR_OF_DAY,20);
        tonight.set(Calendar.MINUTE,0);
        Calendar tomorrow=Calendar.getInstance();
        tomorrow.add(Calendar.DATE,1);
        tomorrow.set(Calendar.HOUR_OF_DAY,8);
        tomorrow.set(Calendar.MINUTE,0);
        new AlertDialog.Builder(activity).setTitle("Jump to date").setItems(
            new String[]{"Now","Tonight","Tomorrow morning","Choose date and time"},(dialog,index)->{
                if(index==0)jump(0);
                else if(index==1)jump(tonight.getTimeInMillis());
                else if(index==2)jump(tomorrow.getTimeInMillis());
                else {
                    Calendar date=Calendar.getInstance();
                    android.app.DatePickerDialog picker=new android.app.DatePickerDialog(activity,(v,y,m,d)->{
                        date.set(y,m,d);
                        new android.app.TimePickerDialog(activity,(clock,hour,minute)->{
                            date.set(Calendar.HOUR_OF_DAY,hour);
                            date.set(Calendar.MINUTE,minute);
                            jump(date.getTimeInMillis());
                        },20,0,android.text.format.DateFormat.is24HourFormat(context)).show();
                    },date.get(Calendar.YEAR),date.get(Calendar.MONTH),date.get(Calendar.DAY_OF_MONTH));
                    picker.getDatePicker().setMinDate(System.currentTimeMillis());
                    picker.show();
                }
            }).show();
    }
    private void future(Models.Channel channel,Models.Programme programme) {
        String key=programme.start+"/"+channel.id;
        AlertDialog.Builder prompt=new AlertDialog.Builder(activity).setTitle(programme.title)
            .setMessage(channel.display+"   •   "+time(programme.start)+" – "+time(programme.end)+"\n"+programme.description)
            .setNegativeButton("Close",null).setPositiveButton("Watch channel live",(d,w)->watch.play(channel));
        if(programme.start>System.currentTimeMillis())
            prompt.setNeutralButton(GuideReminders.has(key)?"Remove reminder":"Remind me in app",
                (d,w)->GuideReminders.toggle(key,channel.display+" • "+programme.title));
        prompt.show();
    }
    private static final java.util.regex.Pattern[] GENRE_PATTERNS={
        java.util.regex.Pattern.compile("sport|soccer|football|hockey|nba|nhl|basketball|tennis"),
        java.util.regex.Pattern.compile("news|journal|documentary"),
        java.util.regex.Pattern.compile("movie|film|drama"),
        java.util.regex.Pattern.compile("kids|children|cartoon")
    };
    private static final int[] GENRE_COLORS={0xffed3248,0xff40bd91,0xffbc83ee,0xffffbe55};
    private int genre(Models.Programme show) {
        if(show==null)return 0xff333338;
        String value=(show.genre+" "+show.title).toLowerCase(Locale.ROOT);
        for(int i=0;i<GENRE_PATTERNS.length;i++)if(GENRE_PATTERNS[i].matcher(value).find())return GENRE_COLORS[i];
        return 0xff488acf;
    }

    PreviewGuide(Activity activity,GuideRepository guide,Models.Lineup lineup,CategorySettings prefs,
                 Set<String> favourites,String channel,PreviewHome.Watch watch,Runnable back){
        super(activity);this.activity=activity;this.guide=guide;this.prefs=prefs;this.favourites=favourites;
        this.watch=watch;this.back=back;this.clock=android.text.format.DateFormat.getTimeFormat(activity);
        visible=new ArrayList<>();groups=prefs.ordered(lineup.categories,false);
        for(Models.Channel ch:lineup.channels)if(!prefs.hidden(ch.categoryId))visible.add(ch);
        channels=visible;channelFocus=channel;timeFocus=System.currentTimeMillis();
        for(int i=0;i<channels.size();i++)if(channels.get(i).id.equals(channel)){page=i/ROWS;break;}
        mini=activity instanceof PlayerActivity;
        if(mini){
            MainActivity host=MainActivity.playerHost.get();
            if(host!=null&&host.grid!=null&&host.grid.channels.contains(host.channelById(channel))){
                channels=host.grid.channels;filter=host.grid.filter;
                page=channels.indexOf(host.channelById(channel))/ROWS;
            }
        }
        root=column();
        root.setBackgroundColor(INK);
        root.setPadding(dp(17),dp(8),dp(17),dp(8));
        root.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener(){
            public void onViewAttachedToWindow(View v){root.post(progressTick);}
            public void onViewDetachedFromWindow(View v){
                root.removeCallbacks(progressTick);
                if(pendingLookup!=null)root.removeCallbacks(pendingLookup);
                if(lookup!=null)lookup.interrupt();
            }
        });
        render();
    }
    String time(long ts){return clock.format(new Date(ts));}
    void choose(){
        List<String> labels=new ArrayList<>(Arrays.asList("All channels","Favourite channels"));
        for(Models.Category group:groups)labels.add(prefs.name(group));
        new AlertDialog.Builder(activity).setTitle("Guide categories").setItems(labels.toArray(new String[0]),(d,i)->{
            filter=i==0?null:i==1?"":groups.get(i-2).id;
            channels=new ArrayList<>();
            for(Models.Channel ch:visible)if(filter==null || (filter.isEmpty()?favourites.contains(ch.id):prefs.contains(filter,ch.categoryId)))channels.add(ch);
            prefs.sortMergedChannels(filter,channels);page=0;channelFocus="";render();
        }).show();
    }
    void tool(LinearLayout bar,String name,int width,Runnable run,boolean enabled){
        View v=action(name,run);v.setEnabled(enabled);v.setFocusable(enabled);v.setAlpha(enabled?1f:.35f);item(bar,v,width,36);
    }
    private boolean stationColumn;
    private void edge(View view,int index,boolean station){
        if(index%ROWS!=0&&index%ROWS!=ROWS-1)return;
        view.setOnKeyListener((v,key,e)->{
            boolean next=key==KeyEvent.KEYCODE_DPAD_DOWN&&index%ROWS==ROWS-1;
            boolean previous=key==KeyEvent.KEYCODE_DPAD_UP&&index%ROWS==0;
            if(!next&&!previous)return false;
            int dest=index+(next?1:-1);
            if(dest<0||dest>=channels.size())return false;
            if(e.getAction()==KeyEvent.ACTION_DOWN){
                page=dest/ROWS;channelFocus=channels.get(dest).id;stationColumn=station;
                render();
            }
            return true;
        });
    }
    void render(){
        if(lookup!=null)lookup.interrupt();
        lookup=null;
        if(pendingLookup!=null)root.removeCallbacks(pendingLookup);
        pendingLookup=null;
        pageGuide=guide;
        long start=base,end=start+SPAN;
        long cachedUntil=guide.lastRefresh(context)+16*60*60_000L;
        boolean distant=end>cachedUntil && cachedUntil>16*60*60_000L && page*ROWS<channels.size();
        List<Models.Channel> slice=distant?new ArrayList<>(channels.subList(page*ROWS,
                Math.min(channels.size(),(page+1)*ROWS))):Collections.emptyList();
        if(distant){
            GuideRepository cached=guide.cachedWindow(context,slice,start);
            if(cached!=null){pageGuide=cached;draw(start,end,false);return;}
        }
        draw(start,end,distant);
        if(!distant){
            if(!mini&&page*ROWS<channels.size())guide.preload(context,new ArrayList<>(channels.subList(page*ROWS,Math.min(channels.size(),(page+1)*ROWS))));
            return;
        }
        Thread request=new Thread(()->{

            Thread token=Thread.currentThread();
            try{
                GuideRepository extra=guide.window(context,slice,start,end);
                activity.runOnUiThread(()->{
                    if(token!=lookup || !root.isAttachedToWindow())return;
                    pageGuide=extra;
                    draw(start,end,false);
                });
            }catch(Exception failed){
                activity.runOnUiThread(()->{
                    if(token==lookup && root.isAttachedToWindow())headline.setText("Listings unavailable for this date");
                });
            }
        },"GuideDate");
        lookup=request;
        // A held D-pad can traverse several pages before a compressed guide is read.
        pendingLookup=()->{if(lookup==request&&root.isAttachedToWindow())request.start();};
        root.postDelayed(pendingLookup,100);
    }
    private void draw(long start,long end,boolean loading){
        root.removeAllViews();
        LinearLayout top=new LinearLayout(context);
        root.addView(top,-1,dp(174));
        if(mini)top.addView(new Space(context),dp(324),-1);
        else{
            FrameLayout banner=new FrameLayout(context);
            banner.setBackground(new android.graphics.drawable.GradientDrawable(android.graphics.drawable.GradientDrawable.Orientation.BL_TR,
                new int[]{0xff07080c,0xff222636,0xff25232b}));
            stationArt=new ImageView(context);stationArt.setScaleType(ImageView.ScaleType.FIT_CENTER);
            stationArt.setPadding(dp(16),dp(7),dp(16),dp(35));banner.addView(stationArt,-1,-1);
            stationText=label("Select a channel to preview",13,WHITE,true);stationText.setGravity(Gravity.CENTER);
            stationText.setSingleLine();banner.addView(stationText,new FrameLayout.LayoutParams(-1,dp(34),Gravity.BOTTOM));
            top.addView(banner,dp(288),dp(162));top.addView(new Space(context),dp(19),-1);
        }
        LinearLayout copy=column();
        copy.setGravity(Gravity.CENTER_VERTICAL);
        top.addView(copy,new LinearLayout.LayoutParams(0,-1,1));
        LinearLayout heading=new LinearLayout(context);
        heading.addView(label("TV GUIDE",13,MIST,true),new LinearLayout.LayoutParams(0,dp(27),1));
        if(context.getSharedPreferences("tv_settings",0).getBoolean("clock",true)){
            TextClock now=new TextClock(context);now.setTextSize(14);now.setTextColor(WHITE);heading.addView(now);
        }
        copy.addView(heading);
        headline=label(loading?"Loading listings…":"TV guide",24,WHITE,true);
        headline.setSingleLine();
        copy.addView(headline);
        timing=label("",14,ICE,true);timing.setSingleLine();copy.addView(timing);
        detail=label("",15,MIST,false);detail.setMaxLines(mini?3:2);copy.addView(detail);
        elapsed=new ProgressBar(context,null,android.R.attr.progressBarStyleHorizontal);
        elapsed.setProgressTintList(android.content.res.ColorStateList.valueOf(0xffef2442));
        elapsed.setMax(1000);copy.addView(elapsed,-1,dp(12));
        LinearLayout bar=new LinearLayout(context);root.addView(bar);
        tool(bar,mini?"Full screen":"Back",mini?94:54,back,true);
        tool(bar,"Categories",96,this::choose,true);
        tool(bar,"Earlier",66,()->jump(start-SPAN),start>System.currentTimeMillis());
        tool(bar,"Later",60,()->jump(end),true);
        tool(bar,"Now",54,()->jump(0),true);
        tool(bar,"Jump to date",112,this::dates,true);
        tool(bar,"Prev rows",85,()->{page--;channelFocus="";render();},page>0);
        tool(bar,"Next rows",85,()->{page++;channelFocus="";render();},(page+1)*ROWS<channels.size());
        if(mini)tool(bar,"Recent",75,()->((PlayerActivity)activity).recent(),true);
        if(loading)return;
        LinearLayout header=new LinearLayout(context);root.addView(header);
        header.addView(label(android.text.format.DateFormat.format("EEE, MMM d",start)+"   •   "+(page+1)+"/"+Math.max(1,(channels.size()+ROWS-1)/ROWS),13,MIST,false),dp(155),dp(24));
        for(int j=0;j<4;j++)header.addView(label(time(start+j*HALF),13,MIST,true),new LinearLayout.LayoutParams(0,dp(24),1));
        ScrollView scroll=new ScrollView(context){
            final android.graphics.Paint line=new android.graphics.Paint();
            @Override protected void dispatchDraw(android.graphics.Canvas canvas){
                super.dispatchDraw(canvas);float progress=(System.currentTimeMillis()-start)/(float)SPAN;
                if(progress>=0&&progress<=1){line.setColor(0xffea3341);line.setStrokeWidth(dp(2));
                    float x=dp(155)+(getWidth()-dp(155))*progress;canvas.drawLine(x,getScrollY(),x,getScrollY()+getHeight(),line);postInvalidateDelayed(30000);}
            }
        };LinearLayout rows=column();scroll.addView(rows);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        if(channels.isEmpty()){rows.addView(label("No channels in this category.",17,MIST,false));return;}
        View initial=null;
        for(int i=page*ROWS;i<Math.min(channels.size(),(page+1)*ROWS);i++){
            Models.Channel ch=channels.get(i);LinearLayout row=new LinearLayout(context);rows.addView(row,-1,dp(44));
            LinearLayout station=new LinearLayout(context);station.setGravity(Gravity.CENTER_VERTICAL);focus(station,0xff101014);
            ImageView logo=new ImageView(context);logo.setVisibility(View.GONE);logo.setScaleType(ImageView.ScaleType.FIT_CENTER);
            station.addView(logo,dp(40),dp(30));ChannelArt.load(ch.logo,logo);
            TextView stationName=label(ch.display,14,WHITE,true);stationName.setMaxLines(2);station.addView(stationName,new LinearLayout.LayoutParams(0,-1,1));
            station.setContentDescription(ch.display);station.setOnClickListener(v->watch.play(ch));row.addView(station,dp(155),-1);
            if(activity instanceof MainActivity)station.setOnLongClickListener(v->{
                ((MainActivity)activity).channelOptions(ch,()->watch.play(ch));return true;});
            station.setOnFocusChangeListener((v,focused)->{
                if(!focused)return;
                channelFocus=ch.id;
                Models.Programme current=null;
                List<Models.Programme> listings=pageGuide.forChannel(ch);
                if(listings!=null)for(Models.Programme listing:listings){
                    if(listing.start<=timeFocus && listing.end>timeFocus){current=listing;break;}
                }
                describe(ch,current);
            });
            edge(station,i,true);
            long cursor=start;List<Models.Programme> shows=pageGuide.forChannel(ch);
            if(shows!=null)for(Models.Programme p:shows){
                if(p.end<=cursor)continue;if(p.start>=end)break;
                long a=Math.max(cursor,p.start),b=Math.min(end,p.end);
                if(a>cursor)cell(row,ch,null,cursor,a);
                if(b>a){View v=cell(row,ch,p,a,b);if(ch.id.equals(channelFocus)&&a<=timeFocus&&timeFocus<b)initial=v;}
                cursor=b;if(cursor>=end)break;
            }
            if(cursor<end){View v=cell(row,ch,null,cursor,end);if(ch.id.equals(channelFocus)&&timeFocus>=cursor)initial=v;}
            for(int j=1;j<row.getChildCount();j++)edge(row.getChildAt(j),i,false);
            if(ch.id.equals(channelFocus)&&(stationColumn||initial==null))initial=station;
            if(initial==null&&i==page*ROWS)initial=station;
        }
        stationColumn=false;
        if(initial!=null){
            View v=initial;
            root.post(()->{
                if(v.isAttachedToWindow() && !v.requestFocus())v.requestFocusFromTouch();
            });
        }
    }
    View cell(LinearLayout row,Models.Channel ch,Models.Programme p,long a,long b){
        String name=p==null?"No listing":SportsListing.label(p.title,p.subtitle,p.description);
        String info=p==null?ch.display+"   ·   No programme listed":time(p.start)+"–"+time(p.end)+"   "+p.title;
        boolean live=p!=null&&p.start<=System.currentTimeMillis()&&p.end>System.currentTimeMillis();
        TextView cell=action(name,()->{
            if(p==null || (p.start<=System.currentTimeMillis()&&p.end>System.currentTimeMillis()))watch.play(ch);
            else future(ch,p);
        });
        cell.setTextSize(14);cell.setGravity(Gravity.CENTER_VERTICAL);focus(cell,live?0xff291620:TILE);
        android.graphics.drawable.StateListDrawable bg=new android.graphics.drawable.StateListDrawable();
        bg.addState(new int[]{android.R.attr.state_focused},shape(live?0xff60142c:FOCUS,WHITE));
        bg.addState(new int[]{},shape(live?0xff291620:TILE,INK));cell.setBackground(bg);
        android.graphics.drawable.GradientDrawable accent=shape(genre(p),0);
        accent.setBounds(0,0,dp(3),dp(28));
        cell.setCompoundDrawables(accent,null,null,null);
        cell.setCompoundDrawablePadding(dp(6));
        cell.setOnFocusChangeListener((v,f)->{if(f){channelFocus=ch.id;timeFocus=a;describe(ch,p);}});
        cell.setContentDescription(ch.display+", "+info);
        row.addView(cell,new LinearLayout.LayoutParams(0,-1,(float)(b-a)/SPAN));return cell;
    }
}
