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
    int page=0,window=0;
    final long base=System.currentTimeMillis()/HALF*HALF;
    String channelFocus="";
    long timeFocus=0;
    TextView detail;

    PreviewGuide(Activity activity,GuideRepository guide,Models.Lineup lineup,CategorySettings prefs,
                 Set<String> favourites,String channel,PreviewHome.Watch watch,Runnable back){
        super(activity);this.activity=activity;this.guide=guide;this.prefs=prefs;this.favourites=favourites;
        this.watch=watch;this.back=back;this.clock=android.text.format.DateFormat.getTimeFormat(activity);
        visible=new ArrayList<>();groups=prefs.ordered(lineup.categories,false);
        for(Models.Channel ch:lineup.channels)if(!prefs.hidden(ch.categoryId))visible.add(ch);
        channels=visible;channelFocus=channel;timeFocus=System.currentTimeMillis();
        for(int i=0;i<channels.size();i++)if(channels.get(i).id.equals(channel)){page=i/ROWS;break;}
        root=column();root.setBackgroundColor(INK);root.setPadding(dp(17),dp(8),dp(17),dp(8));render();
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
    void render(){
        root.removeAllViews();long start=base+window*SPAN,end=start+SPAN;
        LinearLayout title=new LinearLayout(context);root.addView(title);
        title.addView(label("TV guide",26,WHITE,true),new LinearLayout.LayoutParams(0,dp(38),1));
        title.addView(label(android.text.format.DateFormat.format("EEE, MMM d",start)+"   "+time(start)+" – "+time(end),15,MIST,true));
        LinearLayout bar=new LinearLayout(context);root.addView(bar);
        tool(bar,"Back",54,back,true);tool(bar,"Categories",94,this::choose,true);
        tool(bar,"Earlier",65,()->{window--;timeFocus=base+SPAN*window;render();},window>0);
        tool(bar,"Later",61,()->{window++;timeFocus=base+SPAN*window;render();},window<7);
        tool(bar,"Now",53,()->{window=0;timeFocus=System.currentTimeMillis();render();},true);
        tool(bar,"Prev rows",83,()->{page--;channelFocus="";render();},page>0);
        tool(bar,"Next rows",83,()->{page++;channelFocus="";render();},(page+1)*ROWS<channels.size());
        detail=label("",16,WHITE,false);detail.setMaxLines(3);root.addView(detail,-1,dp(61));
        LinearLayout header=new LinearLayout(context);root.addView(header);
        header.addView(label((channels.isEmpty()?"0":String.valueOf(page*ROWS+1))+"–"+Math.min((page+1)*ROWS,channels.size())+" of "+channels.size(),13,MIST,false),dp(155),dp(24));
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
            LinearLayout station=new LinearLayout(context);station.setGravity(Gravity.CENTER_VERTICAL);focus(station,TILE);
            ImageView logo=new ImageView(context);logo.setVisibility(View.GONE);logo.setScaleType(ImageView.ScaleType.FIT_CENTER);
            station.addView(logo,dp(40),dp(30));ChannelArt.load(ch.logo,logo);
            TextView stationName=label(ch.display,14,WHITE,true);stationName.setMaxLines(2);station.addView(stationName,new LinearLayout.LayoutParams(0,-1,1));
            station.setContentDescription(ch.display);station.setOnClickListener(v->watch.play(ch));row.addView(station,dp(155),-1);
            if(activity instanceof MainActivity)station.setOnLongClickListener(v->{
                ((MainActivity)activity).channelOptions(ch,()->watch.play(ch));return true;});
            station.setOnFocusChangeListener((v,f)->{if(f){channelFocus=ch.id;detail.setText(ch.display+"   ·   "+guide.nowText(ch));}});
            long cursor=start;List<Models.Programme> shows=guide.forChannel(ch);
            if(shows!=null)for(Models.Programme p:shows){
                if(p.end<=cursor)continue;if(p.start>=end)break;
                long a=Math.max(cursor,p.start),b=Math.min(end,p.end);
                if(a>cursor)cell(row,ch,null,cursor,a);
                if(b>a){View v=cell(row,ch,p,a,b);if(ch.id.equals(channelFocus)&&a<=timeFocus&&timeFocus<b)initial=v;}
                cursor=b;if(cursor>=end)break;
            }
            if(cursor<end){View v=cell(row,ch,null,cursor,end);if(ch.id.equals(channelFocus)&&timeFocus>=cursor)initial=v;}
            if(initial==null&&(i==page*ROWS||ch.id.equals(channelFocus)))initial=station;
        }
        if(initial!=null){View v=initial;root.post(v::requestFocus);}
    }
    View cell(LinearLayout row,Models.Channel ch,Models.Programme p,long a,long b){
        String name=p==null?"No listing":p.title;
        String info=p==null?ch.display+"   ·   No programme listed":time(p.start)+"–"+time(p.end)+"   "+p.title;
        boolean live=p!=null&&p.start<=System.currentTimeMillis()&&p.end>System.currentTimeMillis();
        TextView cell=action(name,()->{
            if(p==null || (p.start<=System.currentTimeMillis()&&p.end>System.currentTimeMillis()))watch.play(ch);
            else new AlertDialog.Builder(activity).setTitle(p.title).setMessage(ch.display+"\n"+time(p.start)+" – "+time(p.end))
                    .setNegativeButton("Close",null).setPositiveButton("Watch channel live",(d,w)->watch.play(ch)).show();
        });
        cell.setTextSize(14);cell.setGravity(Gravity.CENTER_VERTICAL);focus(cell,live?0xff55232a:TILE);
        cell.setOnFocusChangeListener((v,f)->{if(f){channelFocus=ch.id;timeFocus=a;detail.setText(info+(p==null||p.description.isEmpty()?"":"\n"+p.description));}});
        cell.setContentDescription(ch.display+", "+info);
        row.addView(cell,new LinearLayout.LayoutParams(0,-1,(float)(b-a)/SPAN));return cell;
    }
}
