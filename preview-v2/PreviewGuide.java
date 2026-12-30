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
    final MainActivity host;
    private List<Models.Category> groups;
    final CategorySettings prefs;
    final PreviewHome.Watch watch;
    final Runnable back;
    final LinearLayout root;
    final DateFormat clock;
    List<Models.Channel> channels;
    String filter;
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
            for(Runnable update:cellClocks)update.run();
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
        headline.setText(programme==null?station.display:SportsListing.label(programme.title,programme.subtitle,programme.description));
        selectedStart=programme==null?0:programme.start;
        selectedEnd=programme==null?0:programme.end;
        String range=programme==null?"":time(selectedStart)+" – "+time(selectedEnd);
        timing.setText(station.display+"   •   "+(range.isEmpty()?time(timeFocus):range));
        detail.setText(programme==null?"Programme information unavailable":programme.description);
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
    private void schedule(long start,long end){
        List<String> names=new ArrayList<>();
        List<Runnable> open=new ArrayList<>();
        names.add("Jump to date");open.add(this::dates);
        if(start>System.currentTimeMillis()){names.add("Earlier");open.add(()->jump(start-SPAN));}
        names.add("Later");open.add(()->jump(end));
        if(page>0){names.add("Previous rows");open.add(()->{page--;channelFocus="";render();});}
        if((page+1)*ROWS<channels.size()){names.add("Next rows");open.add(()->{page++;channelFocus="";render();});}
        if(mini){names.add("Recent channels");open.add(()->((PlayerActivity)activity).recent());}
        new AlertDialog.Builder(activity).setTitle("TV guide").setItems(names.toArray(new String[0]),(d,i)->open.get(i).run()).show();
    }
    private final List<Runnable> cellClocks=new ArrayList<>();
    private GuideTint palette;
    PreviewGuide(Activity activity,MainActivity host,GuideRepository guide,CategorySettings prefs,
                 String category,String channel,PreviewHome.Watch play,Runnable back){
        super(activity);this.activity=activity;this.host=host;this.guide=guide;this.prefs=prefs;
        this.watch=ch->{
            channelFocus=ch.id;
            cancelSave();
            host.guideTune(this,ch);
            play.play(ch);
        };
        this.back=back;this.clock=android.text.format.DateFormat.getTimeFormat(activity);
        mini=activity instanceof PlayerActivity;
        groups=host.guideGroups();
        select(category,channel,mini);
        root=column();
        if(mini)root.setBackground(Glass.ambient(context));
        root.setPadding(dp(17),dp(8),dp(17),dp(8));
        root.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener(){
            public void onViewAttachedToWindow(View v){root.post(progressTick);}
            public void onViewDetachedFromWindow(View v){
                root.removeCallbacks(progressTick);
                cancelSave();
                if(drawer!=null)drawer.dismiss();
                if(pendingLookup!=null)root.removeCallbacks(pendingLookup);
                if(lookup!=null)lookup.interrupt();
            }
        });
        render();
    }
    String time(long ts){return clock.format(new Date(ts));}
    private final Runnable persist=this::savePosition;
    void cancelSave(){root.removeCallbacks(persist);}
    void savePosition(){
        cancelSave();
        host.saveGuide(filter,channelFocus);
    }
    private void focused(String id){
        channelFocus=id;
        cancelSave();
        root.postDelayed(persist,350);
    }
    private int groupIndex(String id){
        for(int i=0;i<groups.size();i++)if(groups.get(i).id.equals(id))return i;
        return -1;
    }
    private int rowIndex(String id){
        for(int i=0;i<channels.size();i++)if(channels.get(i).id.equals(id))return i;
        return -1;
    }
    private void select(String requested,String id,boolean playing){
        Models.Channel target=id.isEmpty()?null:host.channelById(id);
        String natural=target==null?null:prefs.groupFor(target.categoryId);
        if(requested!=null&&groupIndex(requested)<0)requested=prefs.groupFor(requested);
        filter=groupIndex(requested)>=0?requested:groupIndex(natural)>=0?natural:"ALL";
        channels=host.guideChannels(filter);
        int index=rowIndex(id);
        // A tune from Search or Recent can leave the last category. Never
        // silently replace an explicit All, Favourite or merged group that fits.
        if(playing&&index<0&&target!=null&&!prefs.hidden(target.categoryId)){
            filter=groupIndex(natural)>=0?natural:"ALL";
            channels=host.guideChannels(filter);
            index=rowIndex(id);
        }
        index=Math.max(0,index);
        page=index/ROWS;
        channelFocus=channels.isEmpty()?"":channels.get(index).id;
        timeFocus=System.currentTimeMillis();
        base=timeFocus/HALF*HALF;
        stationColumn=false;
    }
    void refreshFavourites(){
        if("FAV".equals(filter))select(filter,channelFocus,false);
        render();
    }
    private android.app.Dialog drawer;
    private int highlighted;
    private void highlightGroup(ListView list,int index){
        highlighted=Math.max(0,Math.min(groups.size()-1,index));
        list.setSelection(highlighted);
        ((BaseAdapter)list.getAdapter()).notifyDataSetChanged();
    }
    private void pickGroup(int index){
        if(index<0||index>=groups.size())return;
        String next=groups.get(index).id;
        drawer.dismiss();
        if(next.equals(filter)){
            if(root.findFocus()==null)render();
            return;
        }
        select(next,"",false);
        savePosition();render();
    }
    void choose(){
        if(drawer!=null||!root.isAttachedToWindow())return;
        final android.app.Dialog dialog=new android.app.Dialog(activity,android.R.style.Theme_Material_NoActionBar);
        drawer=dialog;
        dialog.setOnDismissListener(d->{if(drawer==dialog)drawer=null;});
        LinearLayout body=column();body.setBackground(Glass.pane(context));
        body.setPadding(dp(15),dp(18),dp(15),dp(12));
        TextView title=label("Categories",22,WHITE,true);
        title.setPadding(dp(10),0,0,0);body.addView(title,-1,dp(43));
        highlighted=Math.max(0,groupIndex(filter));
        ListView list=new ListView(context);
        list.setDivider(null);list.setSelector(new android.graphics.drawable.ColorDrawable(0));
        list.setAdapter(new BaseAdapter(){
            public int getCount(){return groups.size();}
            public Models.Category getItem(int i){return groups.get(i);}
            public long getItemId(int i){return i;}
            public View getView(int i,View old,ViewGroup parent){
                TextView row=old==null?label("",16,WHITE,true):(TextView)old;
                Models.Category group=getItem(i);
                boolean current=filter.equals(group.id);
                row.setText(group.name);row.setSingleLine();
                row.setPadding(dp(12),0,dp(8),0);
                row.setLayoutParams(new AbsListView.LayoutParams(-1,dp(44)));
                android.graphics.drawable.StateListDrawable bg=new android.graphics.drawable.StateListDrawable();

                bg.addState(new int[]{android.R.attr.state_pressed},shape(FOCUS,WHITE));
                bg.addState(new int[]{},shape(current?0xff85112b:i==highlighted?FOCUS:0,i==highlighted?WHITE:0));
                row.setBackground(bg);
                return row;
            }
        });
        list.setOnItemClickListener((parent,v,i,id)->pickGroup(i));
        // ListView can report INVALID_POSITION when all categories fit or a
        // touch event preceded the remote. Own the cursor for the whole dialog.
        dialog.setOnKeyListener(new android.content.DialogInterface.OnKeyListener(){
            boolean held;
            public boolean onKey(android.content.DialogInterface d,int key,KeyEvent e){
                boolean down=e.getAction()==KeyEvent.ACTION_DOWN;
                if(key==KeyEvent.KEYCODE_DPAD_UP||key==KeyEvent.KEYCODE_DPAD_DOWN){
                    if(down)highlightGroup(list,highlighted+(key==KeyEvent.KEYCODE_DPAD_DOWN?1:-1));
                    return true;
                }
                if(key==KeyEvent.KEYCODE_DPAD_RIGHT){
                    if(!down&&!e.isCanceled())pickGroup(highlighted);
                    return true;
                }
                if(key!=KeyEvent.KEYCODE_DPAD_CENTER&&key!=KeyEvent.KEYCODE_ENTER)return false;
                if(down){
                    if(e.getRepeatCount()==0)held=false;
                    else if(!held&&highlighted>=3){
                        held=true;
                        list.getOnItemLongClickListener().onItemLongClick(list,null,highlighted,highlighted);
                    }
                }else if(!held&&!e.isCanceled())pickGroup(highlighted);
                return true;
            }
        });
        list.setOnItemLongClickListener((parent,v,index,rowId)->{
            if(index<3)return false;
            Models.Category group=groups.get(index);
            new AlertDialog.Builder(activity).setTitle(group.name)
                .setItems(new String[]{"Move to top","Hide category"},(d,i)->{
                    host.editGroup(group.id,i==1);
                    groups=host.guideGroups();
                    select(filter,channelFocus,false);savePosition();render();
                    if(i==1)dialog.dismiss();
                    else{
                        highlightGroup(list,groupIndex(group.id));
                    }
                }).setNegativeButton("Cancel",null).show();
            return true;
        });
        body.addView(list,new LinearLayout.LayoutParams(-1,0,1));
        body.addView(label("OK or →   Open category",13,MIST,false),-1,dp(32));
        dialog.setContentView(body);
        Window w=dialog.getWindow();
        w.setGravity(Gravity.LEFT|Gravity.CENTER_VERTICAL);
        w.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(INK));
        w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);w.setDimAmount(.42f);
        w.setLayout(dp(300),-1);
        dialog.show();
        list.requestFocusFromTouch();
        list.setSelection(highlighted);
    }
    private boolean options(View anchor,Models.Channel channel){
        anchor.requestFocusFromTouch();
        List<String> items=new ArrayList<>(Arrays.asList("Play",host.favouriteLabel(channel.id),"View in TV guide"));
        TitleMenu.show(activity,channel.display,items,false,(d,i)->{
            if(i==0)watch.play(channel);
            else if(i==1){host.toggleFavourite(channel.id);if(mini)refreshFavourites();}
            else{channelFocus=channel.id;jump(0);}
        });
        return true;
    }
    void tool(LinearLayout bar,String name,int width,Runnable run,boolean enabled){
        TextView v=action(name,run);Glass.pill(v,false);v.setEnabled(enabled);v.setFocusable(enabled);v.setAlpha(enabled?1f:.35f);item(bar,v,width,36);
    }
    private boolean stationColumn;
    private void edge(View view,int index,boolean station,long from,long until){
        Models.Channel channel=channels.get(index);
        view.setOnLongClickListener(v->options(v,channel));
        view.setOnKeyListener((v,key,e)->{
            long now=System.currentTimeMillis();
            if(key==KeyEvent.KEYCODE_DPAD_LEFT&&(station||from<=now&&now<until)){
                if(e.getAction()==KeyEvent.ACTION_DOWN&&e.getRepeatCount()==0)choose();
                return true;
            }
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
        cellClocks.clear();root.removeAllViews();
        LinearLayout top=new LinearLayout(context);
        root.addView(top,-1,dp(174));
        LinearLayout copy=column();
        copy.setGravity(Gravity.CENTER_VERTICAL);
        top.addView(copy,new LinearLayout.LayoutParams(0,-1,1));
        if(mini)top.addView(new Space(context),dp(324),-1);
        else{
            FrameLayout banner=new FrameLayout(context);
            banner.setBackground(new android.graphics.drawable.GradientDrawable(android.graphics.drawable.GradientDrawable.Orientation.BL_TR,
                new int[]{0xff0b0b0e,0xff211e23,0xff400d1b}));
            banner.setBackground(Glass.pane(context));banner.setClipToOutline(true);stationArt=new ImageView(context);stationArt.setScaleType(ImageView.ScaleType.FIT_CENTER);
            ImageView stage=new ImageView(context);stage.setImageResource(R.drawable.collection_0);
            stage.setScaleType(ImageView.ScaleType.CENTER_CROP);stage.setAlpha(.37f);banner.addView(stage,-1,-1);
            stationArt.setPadding(dp(16),dp(7),dp(16),dp(35));banner.addView(stationArt,-1,-1);
            stationText=label("Select a channel to preview",13,WHITE,true);stationText.setGravity(Gravity.CENTER);
            stationText.setSingleLine();banner.addView(stationText,new FrameLayout.LayoutParams(-1,dp(34),Gravity.BOTTOM));
            top.addView(new Space(context),dp(19),-1);top.addView(banner,dp(288),dp(162));
        }
        LinearLayout heading=new LinearLayout(context);heading.setGravity(Gravity.CENTER_VERTICAL);
        TextView category=label("Live TV",21,WHITE,true);
        category.setSingleLine();heading.addView(category,new LinearLayout.LayoutParams(0,dp(27),1));
        if(context.getSharedPreferences("tv_settings",0).getBoolean("clock",true)){
            TextClock now=new TextClock(context);now.setTextSize(14);now.setTextColor(WHITE);heading.addView(now);
        }
        copy.addView(heading);
        timing=label("",13,ICE,true);timing.setSingleLine();copy.addView(timing,-1,dp(29));
        headline=label(loading?"Loading listings…":"TV guide",29,WHITE,true);
        headline.setSingleLine();
        copy.addView(headline);

        detail=label("",14,MIST,false);detail.setMaxLines(2);copy.addView(detail);
        elapsed=new ProgressBar(context,null,android.R.attr.progressBarStyleHorizontal);
        elapsed.setProgressTintList(android.content.res.ColorStateList.valueOf(0xffef2442));
        elapsed.setMax(1000);copy.addView(elapsed,dp(346),dp(14));
        LinearLayout bar=new LinearLayout(context);bar.setGravity(Gravity.CENTER_VERTICAL);root.addView(bar,-1,dp(43));
        String group=groups.get(groupIndex(filter)).name;
        TextView categories=action(group,this::choose);categories.setSingleLine();Glass.pill(categories,false);
        categories.setContentDescription("Categories, "+group);item(bar,categories,149,34);
        tool(bar,mini?"Full screen":"Menu",mini?108:78,back,true);
        tool(bar,"Now",67,()->jump(0),true);
        tool(bar,"Schedule",102,()->schedule(start,end),true);
        TextView dateLabel=label(android.text.format.DateFormat.format("EEE, MMM d",start)+"     •     "+(page+1)+" / "+Math.max(1,(channels.size()+ROWS-1)/ROWS),14,MIST,true);
        dateLabel.setGravity(Gravity.END|Gravity.CENTER_VERTICAL);bar.addView(dateLabel,new LinearLayout.LayoutParams(0,-1,1));
        if(loading)return;
        LinearLayout header=new LinearLayout(context);root.addView(header);
        header.addView(label("   "+channels.size()+" channels",12,MIST,true),dp(155),dp(26));
        for(int j=0;j<4;j++)header.addView(label("  "+time(start+j*HALF),13,MIST,true),new LinearLayout.LayoutParams(0,dp(26),1));
        ScrollView scroll=new ScrollView(context){
            final android.graphics.Paint line=new android.graphics.Paint();
            @Override protected void dispatchDraw(android.graphics.Canvas canvas){
                super.dispatchDraw(canvas);float progress=(System.currentTimeMillis()-start)/(float)SPAN;
                if(progress>=0&&progress<=1){line.setColor(0xffff2747);line.setStrokeWidth(dp(1));
                    float x=dp(155)+(getWidth()-dp(155))*progress;canvas.drawLine(x,getScrollY(),x,getScrollY()+getHeight(),line);canvas.drawCircle(x,getScrollY()+dp(4),dp(4),line);postInvalidateDelayed(15000);}
            }
        };LinearLayout rows=column();scroll.addView(rows);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        if(channels.isEmpty()){
            rows.addView(label("No channels in this category. Choose another category.",17,MIST,false));
            
            categories.post(()->{if(categories.isAttachedToWindow())categories.requestFocusFromTouch();});
            return;
        }
        int focusedIndex=rowIndex(channelFocus);
        if(focusedIndex<0||focusedIndex/ROWS!=page)channelFocus=channels.get(page*ROWS).id;
        final String target=channelFocus;
        final long instant=timeFocus;
        View initial=null;
        for(int i=page*ROWS;i<Math.min(channels.size(),(page+1)*ROWS);i++){
            Models.Channel ch=channels.get(i);LinearLayout row=new LinearLayout(context);rows.addView(row,-1,dp(46));
            LinearLayout station=new LinearLayout(context);station.setGravity(Gravity.CENTER_VERTICAL);palette=new GuideTint(context,row);palette.paint(station,true);
            ImageView logo=palette;logo.setVisibility(View.GONE);logo.setScaleType(ImageView.ScaleType.FIT_CENTER);
            station.addView(logo,dp(40),dp(30));
            TextView stationName=label(ch.display,14,WHITE,true);stationName.setMaxLines(2);stationName.setGravity(Gravity.CENTER);station.addView(stationName,new LinearLayout.LayoutParams(0,-1,1));
            station.setContentDescription(ch.display);station.setOnClickListener(v->watch.play(ch));row.addView(station,dp(155),-1);ChannelArt.load(ch.logo,logo);
            station.setOnFocusChangeListener((v,focused)->{
                if(!focused)return;
                focused(ch.id);
                Models.Programme current=null;
                List<Models.Programme> listings=GuideFixture.listings(ch,pageGuide.forChannel(ch));
                if(listings!=null)for(Models.Programme listing:listings){
                    if(listing.start<=timeFocus && listing.end>timeFocus){current=listing;break;}
                }
                describe(ch,current);
            });
            edge(station,i,true,0,0);
            long cursor=start;List<Models.Programme> shows=GuideFixture.listings(ch,pageGuide.forChannel(ch));
            if(shows!=null)for(Models.Programme p:shows){
                if(p.end<=cursor)continue;if(p.start>=end)break;
                long a=Math.max(cursor,p.start),b=Math.min(end,p.end);
                if(a>cursor){
                    View gap=cell(row,i,ch,null,cursor,a);
                    if(ch.id.equals(target)&&cursor<=instant&&instant<a)initial=gap;
                }
                if(b>a){View v=cell(row,i,ch,p,a,b);if(ch.id.equals(target)&&a<=instant&&instant<b)initial=v;}
                cursor=b;if(cursor>=end)break;
            }
            if(cursor<end){View v=cell(row,i,ch,null,cursor,end);if(ch.id.equals(target)&&instant>=cursor)initial=v;}
            if(ch.id.equals(target)&&(stationColumn||initial==null))initial=station;
        }
        stationColumn=false;
        if(initial!=null){
            View v=initial;
            root.post(()->{
                if(v.isAttachedToWindow() && !v.requestFocus())v.requestFocusFromTouch();
            });
        }
    }
    View cell(LinearLayout row,int index,Models.Channel ch,Models.Programme p,long a,long b){
        String name=p==null?"No listing":SportsListing.label(p.title,p.subtitle,p.description);
        String info=p==null?ch.display+"   ·   No programme listed":time(p.start)+"–"+time(p.end)+"   "+p.title;
        TextView cell=action(name,()->{
            if(p==null || (p.start<=System.currentTimeMillis()&&p.end>System.currentTimeMillis()))watch.play(ch);
            else future(ch,p);
        });
        cell.setTextSize(14);cell.setGravity(Gravity.CENTER_VERTICAL);cell.setSingleLine();
        palette.paint(cell,false);
        if(p!=null){
            Runnable clockUpdate=()->{
                long now=System.currentTimeMillis();
                boolean running=p.start<=now&&now<p.end;
                if(running!=cell.isActivated()){
                    cell.setActivated(running);
                    cell.setTypeface(android.graphics.Typeface.DEFAULT,running?android.graphics.Typeface.BOLD:android.graphics.Typeface.NORMAL);
                    cell.setTextColor(running?WHITE:0xffd9d8e1);
                }
            };
            cell.setTextColor(0xffd9d8e1);cellClocks.add(clockUpdate);clockUpdate.run();
        }else cell.setTextColor(MIST);
        edge(cell,index,false,a,b);
        cell.setOnFocusChangeListener((v,f)->{if(f){
            focused(ch.id);
            long now=System.currentTimeMillis();
            timeFocus=a<=now&&now<b?now:a;
            describe(ch,p);
        }});
        cell.setContentDescription(ch.display+", "+info);
        row.addView(cell,new LinearLayout.LayoutParams(0,-1,(float)(b-a)/SPAN));return cell;
    }
}
