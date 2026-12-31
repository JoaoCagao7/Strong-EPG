package net.streamnova.tv;

import android.app.Activity;
import android.app.Dialog;
import android.view.*;
import android.widget.*;
import androidx.media3.common.*;
import androidx.media3.exoplayer.*;
import androidx.media3.ui.PlayerView;
import java.util.*;
import java.util.concurrent.*;

/** The original player is borrowed. Only the additional feeds belong to this dialog. */
final class MultiView extends TvDesign {
    private final Activity owner;
    private final MainActivity host;
    private final Dialog dialog;
    private Dialog picker;
    private final ExecutorService checks=Executors.newSingleThreadExecutor();
    private final List<Tile> tiles=new ArrayList<>();
    private final LinearLayout bar,top;
    private final FrameLayout canvas;
    private final TextView summary,add,replace,remove;
    private final int limit,mode;
    private final PerformancePolicy tier;
    private final Runnable returned;
    private final float volume;
    private Tile selected;
    private boolean expanded,closed,checking;
    private int generation;
    private final android.os.Handler timer=new android.os.Handler(android.os.Looper.getMainLooper());

    MultiView(Activity owner,MainActivity host,Models.Channel first,ExoPlayer primary,Runnable returned){
        super(owner);this.owner=owner;this.host=host;this.returned=returned;volume=primary.getVolume();
        tier=TvPerformance.ensure(owner);limit=BuildConfig.DEBUG?4:GridBudget.limit(tier);
        mode=owner.getSharedPreferences("tv_settings",0).getInt("multiview_quality",0);
        dialog=new Dialog(owner,R.style.StreamNovaFullscreen);
        LinearLayout page=column();page.setBackground(Glass.ambient(owner));
        top=new LinearLayout(owner);top.setGravity(Gravity.CENTER_VERTICAL);top.setPadding(dp(20),0,dp(20),0);
        page.addView(top,-1,dp(43));
        top.addView(label("Multiview",22,WHITE,true));
        summary=label("",14,MIST,false);summary.setGravity(Gravity.END|Gravity.CENTER_VERTICAL);summary.setSingleLine();
        top.addView(summary,new LinearLayout.LayoutParams(0,-1,1));
        canvas=new FrameLayout(owner);page.addView(canvas,new LinearLayout.LayoutParams(-1,0,1));
        canvas.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->{
            if(r-l!=or-ol||b-t!=ob-ot)position();
        });
        bar=new LinearLayout(owner);bar.setGravity(Gravity.CENTER);
        page.addView(bar,-1,dp(55));
        add=button("＋  Add channel",this::addChannel);
        replace=button("Replace",()->pick(selected));
        remove=button("Remove",this::remove);
        button("Exit Multiview",this::close);
        dialog.setContentView(page);
        dialog.setOnKeyListener((d,key,event)->{
            if(key==KeyEvent.KEYCODE_BACK){
                if(event.getAction()==KeyEvent.ACTION_UP&&!event.isCanceled()){
                    if(expanded){expanded=false;layout();}else close();
                }
                return true;
            }
            if(key==KeyEvent.KEYCODE_DPAD_UP&&bar.hasFocus()){
                if(event.getAction()==KeyEvent.ACTION_DOWN)selected.box.requestFocus();
                return true;
            }
            if(key==85||key==126||key==127){
                if(event.getAction()==KeyEvent.ACTION_DOWN&&event.getRepeatCount()==0)transport(key);
                return true;
            }
            return false;
        });
        dialog.setOnDismissListener(d->close());
        try{
            Tile original=new Tile(first,primary);tiles.add(original);selected=original;
            dialog.show();dialog.getWindow().setLayout(-1,-1);
            layout();
        }catch(RuntimeException unavailable){
            closed=true;checks.shutdownNow();
            for(Tile tile:tiles)tile.release();
            dialog.dismiss();throw unavailable;
        }
    }
    private TextView button(String name,Runnable run){
        TextView b=action(name,run);Glass.pill(b,false);
        item(bar,b,name.length()>9?148:111,39);
        return b;
    }
    void transport(int key){
        if(!closed&&selected!=null)selected.player.setPlayWhenReady(key==126||key==85&&!selected.player.getPlayWhenReady());
    }
    void close(){
        if(closed)return;
        closed=true;generation++;checks.shutdownNow();timer.removeCallbacksAndMessages(null);
        if(picker!=null)picker.dismiss();
        for(Tile t:tiles)t.release();
        tiles.clear();dialog.dismiss();returned.run();
    }
    private void trace(String message){
        if(BuildConfig.DEBUG)android.util.Log.i("NovaGrid",message);
    }
    private void status(){
        if(closed)return;
        summary.setText(checking?"Checking available connections…":
            tiles.size()+" / "+limit+" on this TV      •      Move for audio      OK to expand      Back to return");
    }
    private void notice(String message){
        if(closed)return;
        summary.setText(message);trace(message);
        int token=++generation;
        timer.postDelayed(()->{if(!closed&&generation==token)status();},5000);
    }
    private final class Tile implements Player.Listener {
        final Models.Channel channel;
        final boolean original;
        final ExoPlayer player;
        final FrameLayout box;
        final PlayerView surface;
        final LinearLayout strip;
        final TextView title,sound;
        boolean released,shown,retried;
        int pressure,incidents;
        long lastIncident;
        final Runnable timeout=()->failure("Channel timed out");
        Tile(Models.Channel ch,ExoPlayer main){
            channel=ch;original=main!=null;
            box=new FrameLayout(owner);box.setFocusableInTouchMode(true);
            box.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
            box.setOnFocusChangeListener((v,on)->{if(on&&!closed&&tiles.contains(this))select(this);});
            box.setOnClickListener(v->{select(this);expanded=!expanded;layout();});
            box.setOnKeyListener((v,key,event)->{
                if(key<19||key>22)return false;
                if(!expanded&&event.getAction()==KeyEvent.ACTION_DOWN)move(this,key);
                return true;
            });
            surface=new PlayerView(owner);surface.setBackgroundColor(INK);surface.setUseController(false);surface.setFocusable(false);
            box.addView(surface,-1,-1);
            strip=new LinearLayout(owner);strip.setGravity(Gravity.CENTER_VERTICAL);
            strip.setPadding(dp(11),0,dp(11),0);strip.setBackgroundColor(0xd409090f);
            title=label(ch.display,14,WHITE,true);title.setSingleLine();
            strip.addView(title,new LinearLayout.LayoutParams(0,-1,1));
            sound=label("",12,ICE,true);strip.addView(sound);
            box.addView(strip,new FrameLayout.LayoutParams(-1,dp(27),Gravity.BOTTOM));
            player=original?main:new ExoPlayer.Builder(owner,new DefaultRenderersFactory(owner).setEnableDecoderFallback(true))
                .setMediaSourceFactory(ProviderMedia.sources(owner)).setLoadControl(new DefaultLoadControl.Builder()
                .setBufferDurationsMs(4000,12000,800,1500).setTargetBufferBytes(8*1024*1024).build()).build();
            try{
                if(!original){
                    player.setVolume(0);
                    player.setTrackSelectionParameters(player.getTrackSelectionParameters().buildUpon()
                        .setTrackTypeDisabled(C.TRACK_TYPE_TEXT,owner.getSharedPreferences("tv_settings",0).getBoolean("live_subtitles_off",true)).build());
                    player.addAnalyticsListener(new androidx.media3.exoplayer.analytics.AnalyticsListener(){
                        @Override public void onDroppedVideoFrames(EventTime t,int count,long elapsed){
                            if(count>=15&&elapsed<=5000)stress();
                        }
                    });
                }
                player.addListener(this);surface.setPlayer(player);canvas.addView(box);
            }catch(RuntimeException problem){release();throw problem;}
        }
        void constrain(){
            if(original||released)return;
            int h=GridPolicy.height(mode,tiles.size(),expanded&&this==selected,tier==PerformancePolicy.LIGHT,tier==PerformancePolicy.PREMIUM,pressure);
            int w=h==480?854:h==720?1280:h==1080?1920:Integer.MAX_VALUE;
            int rate=h==480?1600000:h==720?4000000:h==1080?10000000:Integer.MAX_VALUE;
            player.setTrackSelectionParameters(player.getTrackSelectionParameters().buildUpon()
                .setMaxVideoSize(w,h).setMaxVideoBitrate(rate).build());
        }
        void stress(){
            long now=android.os.SystemClock.elapsedRealtime();
            if(original||released||mode!=0||expanded||pressure>=2)return;
            if(now-lastIncident>45000)incidents=0;
            lastIncident=now;
            if(++incidents>=2){pressure++;incidents=0;constrain();}
        }
        void start(){
            if(released||closed)return;
            try{
                String url=host.stream(channel,retried?"ts":"m3u8");
                if(BuildConfig.DEBUG)url="http://127.0.0.1:18888/grid/"+channel.id+".mp4";
                MediaItem.Builder item=new MediaItem.Builder().setUri(url);
                if(!retried&&!BuildConfig.DEBUG)item.setMimeType(MimeTypes.APPLICATION_M3U8);
                shown=false;title.setText(channel.display+"   ·   Connecting…");
                timer.removeCallbacks(timeout);timer.postDelayed(timeout,18000);
                player.setMediaItem(item.build());player.prepare();player.play();
            }catch(RuntimeException error){failure("Could not open channel");}
        }
        @Override public void onPlayerError(PlaybackException error){
            if(closed||released)return;
            if(!original&&!retried&&error.errorCode!=PlaybackException.ERROR_CODE_DECODER_INIT_FAILED){
                retried=true;timer.post(this::start);
            }else failure("Channel unavailable");
        }
        @Override public void onPlaybackStateChanged(int state){
            if(released||closed)return;
            if(state==Player.STATE_ENDED)failure("Broadcast ended");
            if(!original&&shown&&state==Player.STATE_BUFFERING){
                stress();timer.removeCallbacks(timeout);timer.postDelayed(timeout,18000);
            }
            if(shown&&state==Player.STATE_READY)timer.removeCallbacks(timeout);
        }
        @Override public void onRenderedFirstFrame(){
            if(closed||released)return;
            shown=true;timer.removeCallbacks(timeout);title.setText(channel.display);
            trace("Frame "+channel.id+" count="+tiles.size());
        }
        void failure(String reason){
            timer.post(()->{
                if(closed||released||!tiles.contains(this))return;
                if(original){close();return;}
                discard(this);
                notice(reason+"   ·   Original channel kept playing");
                owner.getSharedPreferences("support",0).edit().putString("multiview","Multiview • "+reason).apply();
            });
        }
        void release(){
            if(released)return;
            released=true;timer.removeCallbacks(timeout);
            player.removeListener(this);surface.setPlayer(null);canvas.removeView(box);
            if(original)player.setVolume(volume);else player.release();
        }
    }
    private void move(Tile t,int key){
        int i=tiles.indexOf(t),n=tiles.size(),next=i;
        if(n==3){
            if(key==22&&i==0)next=1;
            if(key==21&&i!=0)next=0;
            if(key==19&&i==2)next=1;
            if(key==20&&i==1)next=2;
        }else{
            if(key==21&&i%2==1)next--;
            if(key==22&&i%2==0&&i+1<n)next++;
            if(key==19&&i>=2)next-=2;
            if(key==20&&i+2<n)next+=2;
        }
        if(next!=i)tiles.get(next).box.requestFocus();
        else if(key==20)(tiles.size()>=limit&&!t.original?replace:add).requestFocus();
    }
    private void select(Tile t){
        if(closed||!tiles.contains(t))return;
        selected=t;
        for(Tile x:tiles)if(x!=t)x.player.setVolume(0);
        t.player.setVolume(volume);
        for(Tile x:tiles){
            boolean on=x==t;
            x.sound.setText(on?"●  AUDIO":x.original?"PRIMARY":"");
            x.box.setContentDescription(x.channel.display+(on?", sound on":", muted"));
            x.box.setBackgroundColor(expanded?INK:on?Glass.RED:0xff322e36);
        }
        replace.setVisibility(t.original?View.GONE:View.VISIBLE);
        remove.setVisibility(t.original?View.GONE:View.VISIBLE);
        if(BuildConfig.DEBUG){
            int audible=0;
            for(Tile x:tiles)if(x.player.getVolume()>0)audible++;
            trace("Selected "+t.channel.id+" audible="+audible+" count="+tiles.size()+" expanded="+expanded);
        }
    }
    private void position(){
        int w=canvas.getWidth(),h=canvas.getHeight();
        if(closed||w==0||h==0)return;
        int gap=expanded?0:dp(4);
        for(int i=0;i<tiles.size();i++){
            Tile t=tiles.get(i);
            // A video SurfaceView can outlive its parent visibility on a TV compositor.
            // Detach hidden outputs, keeping their players and live sessions intact.
            boolean visible=!expanded||selected==t;
            if(!visible&&t.surface.getParent()!=null){
                t.surface.setPlayer(null);
                t.box.removeView(t.surface);
            }else if(visible&&t.surface.getParent()==null){
                t.box.addView(t.surface,0,new FrameLayout.LayoutParams(-1,-1));
                t.surface.setPlayer(t.player);
            }
            t.box.setVisibility(visible?View.VISIBLE:View.GONE);
            t.strip.setVisibility(expanded?View.GONE:View.VISIBLE);
            int x=0,y=0,width=w,height=h;
            if(!expanded&&tiles.size()>1){
                if(tiles.size()==3){
                    width=i==0?w*2/3:w/3;
                    if(i>0){x=w*2/3;height=h/2;y=(i-1)*height;}
                }else{
                    width=w/2;x=i%2*width;
                    height=tiles.size()==2?Math.min(h,width*9/16+dp(27)):h/2;
                    y=tiles.size()==2?(h-height)/2:i/2*height;
                }
            }
            FrameLayout.LayoutParams lp=new FrameLayout.LayoutParams(width-2*gap,height-2*gap);
            lp.leftMargin=x+gap;lp.topMargin=y+gap;
            t.box.setLayoutParams(lp);
            int rim=expanded?0:dp(2);t.box.setPadding(rim,rim,rim,rim);
        }
    }
    private void layout(){
        if(closed)return;
        top.setVisibility(expanded?View.GONE:View.VISIBLE);bar.setVisibility(expanded?View.GONE:View.VISIBLE);
        for(Tile t:tiles)t.constrain();
        Tile target=selected;
        position();select(target);target.box.requestFocus();status();
    }
    private void discard(Tile old){
        if(old.original||closed)return;
        if(picker!=null)picker.dismiss();
        if(old==selected){selected=tiles.get(0);expanded=false;}
        tiles.remove(old);old.release();layout();
    }
    private void remove(){discard(selected);}
    private void addChannel(){
        if(tiles.size()>=limit){notice("TV limit reached   ·   Select an extra feed to replace it");return;}
        pick(null);
    }
    private void tune(Models.Channel ch,Tile old){
        if(closed||checking||old!=null&&(old.original||old.released))return;
        for(Tile t:tiles)if(t.channel.id.equals(ch.id))return;
        if(old==null&&tiles.size()>=limit)return;
        checking=true;status();
        XtreamClient api=host.gridClient();
        int count=tiles.size();
        checks.execute(()->{
            int result;
            try{result=api.gridBudget(count,old!=null);}catch(Exception unavailable){result=-1;}
            int free=result;
            owner.runOnUiThread(()->{
                checking=false;
                if(closed||owner.isFinishing()||owner.isDestroyed()||host.gridClient()!=api||count!=tiles.size()||old!=null&&old.released)return;
                if(free<1){
                    notice(free<0?"Could not verify the account limit. Try again.":"Account connection limit reached");
                    selected.box.requestFocus();return;
                }
                int slot=old==null?tiles.size():tiles.indexOf(old);
                if(old!=null){tiles.remove(old);old.release();selected=tiles.get(0);}
                try{
                    Tile tile=new Tile(ch,null);tiles.add(slot,tile);selected=tile;
                    expanded=false;layout();tile.start();
                }catch(RuntimeException unavailable){
                    if(tiles.size()>slot&&tiles.get(slot).channel==ch)tiles.remove(slot).release();
                    selected=tiles.get(0);layout();notice("No spare video decoder on this TV");
                }
            });
        });
    }
    private void pick(Tile old){
        if(closed||checking||picker!=null||old!=null&&old.original)return;
        Dialog d=new Dialog(owner);picker=d;d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout pane=column();pane.setPadding(dp(21),dp(14),dp(21),dp(18));
        pane.setBackground(Glass.surface(owner,0xff30272f,0xff0e0c11,Glass.RIM,22));
        pane.addView(label(old==null?"Add channel":"Replace "+old.channel.display,22,WHITE,true),-1,dp(43));
        LinearLayout tools=new LinearLayout(owner);pane.addView(tools,-1,dp(46));
        List<Models.Category> groups=host.liveGroups();
        TextView group=action("All channels   ›",()->{});group.setSingleLine();Glass.pill(group,false);item(tools,group,192,41);
        EditText query=new EditText(owner);query.setHint("Search channels");query.setHintTextColor(MIST);
        query.setTextColor(WHITE);query.setSingleLine();query.setTextSize(16);
        tools.addView(query,new LinearLayout.LayoutParams(0,-1,1));
        ListView list=new ListView(owner);list.setDivider(null);list.setDividerHeight(0);list.setFocusableInTouchMode(true);
        pane.addView(list,-1,dp(235));
        TextView empty=label("No other channels in this group",15,MIST,false);pane.addView(empty,-1,dp(60));list.setEmptyView(empty);
        List<Models.Channel> pool=new ArrayList<>(host.multiChannels("ALL")),shown=new ArrayList<>();
        ArrayAdapter<String> names=new ArrayAdapter<String>(owner,android.R.layout.simple_list_item_1){
            @Override public View getView(int i,View reuse,ViewGroup parent){
                TextView v=reuse instanceof TextView?(TextView)reuse:label("",16,WHITE,true);
                v.setSingleLine();v.setText(getItem(i));v.setPadding(dp(14),0,dp(14),0);v.setHeight(dp(46));return v;
            }
        };
        list.setSelector(Glass.surface(owner,0xff85243c,0xff491520,Glass.RED,16));
        list.setAdapter(names);
        Runnable filter=()->{
            String q=query.getText().toString().trim().toLowerCase(Locale.ROOT);
            Set<String> used=new HashSet<>();for(Tile t:tiles)used.add(t.channel.id);
            shown.clear();names.setNotifyOnChange(false);names.clear();
            for(Models.Channel ch:pool){
                if(!used.add(ch.id))continue;
                if(q.isEmpty()||ch.display.toLowerCase(Locale.ROOT).contains(q)||ch.name.toLowerCase(Locale.ROOT).contains(q)){
                    shown.add(ch);names.add(ch.display);
                }
            }
            names.notifyDataSetChanged();list.setSelection(0);
        };
        int[] selectedGroup={0};
        group.setOnClickListener(v->{
            String[] labels=new String[groups.size()];
            for(int i=0;i<labels.length;i++)labels[i]=groups.get(i).name;
            SettingsPanel.choose(owner,"Channel group",labels,selectedGroup[0],i->{
                if(closed||picker!=d)return;
                selectedGroup[0]=i;group.setText(labels[i]+"   ›");
                pool.clear();pool.addAll(host.multiChannels(groups.get(i).id));filter.run();
                if(!shown.isEmpty())list.requestFocus();
            });
        });
        query.addTextChangedListener(new android.text.TextWatcher(){
            public void beforeTextChanged(CharSequence s,int a,int b,int c){}
            public void onTextChanged(CharSequence s,int a,int b,int c){filter.run();}
            public void afterTextChanged(android.text.Editable e){}
        });
        list.setOnItemClickListener((p,v,i,id)->{
            if(i<0||i>=shown.size())return;
            Models.Channel ch=shown.get(i);d.dismiss();tune(ch,old);
        });
        d.setOnDismissListener(x->{if(picker==d)picker=null;});
        d.setContentView(pane);d.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
        d.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);
        filter.run();d.show();d.getWindow().setLayout(dp(548),-2);
        if(shown.isEmpty())group.requestFocus();else{list.requestFocus();list.setSelection(0);}
    }
}
