package net.streamnova.tv;

import android.app.*;
import android.view.*;
import android.widget.*;
import androidx.media3.common.*;
import androidx.media3.exoplayer.*;
import androidx.media3.ui.PlayerView;
import java.util.*;

final class MultiView extends TvDesign {
    private final Activity owner;
    private final MainActivity host;
    private final Dialog dialog;
    private final LinearLayout canvas,toolbar;
    private final List<Tile> tiles=new ArrayList<>();
    private Tile selected;
    private boolean expanded;
    private final int mode;
    private final boolean small,fast;
    MultiView(Activity owner,MainActivity host,Models.Channel first,Runnable closed){
        super(owner);this.owner=owner;this.host=host;
        mode=owner.getSharedPreferences("tv_settings",0).getInt("multiview_quality",0);
        android.app.ActivityManager am=(android.app.ActivityManager)owner.getSystemService(Activity.ACTIVITY_SERVICE);
        android.app.ActivityManager.MemoryInfo ram=new android.app.ActivityManager.MemoryInfo();
        am.getMemoryInfo(ram);
        small=am.isLowRamDevice()||ram.totalMem<1800L*1024*1024;
        fast=!small&&(android.os.Build.MODEL.toLowerCase(Locale.ROOT).contains("shield")||
            (ram.totalMem>=2600L*1024*1024&&Runtime.getRuntime().availableProcessors()>=4));
        dialog=new Dialog(owner,R.style.StreamNovaFullscreen);
        LinearLayout page=column();page.setBackgroundColor(INK);
        canvas=column();page.addView(canvas,new LinearLayout.LayoutParams(-1,0,1));
        toolbar=new LinearLayout(owner);toolbar.setGravity(Gravity.CENTER);page.addView(toolbar,-1,dp(48));
        item(toolbar,action("Add channel",this::pick),145,40);
        item(toolbar,action("Remove channel",this::remove),155,40);
        item(toolbar,action("Exit Multiview",dialog::dismiss),150,40);
        dialog.setContentView(page);dialog.setOnKeyListener((d,k,event)->{
            if(k!=KeyEvent.KEYCODE_BACK||!expanded)return false;
            if(event.getAction()==KeyEvent.ACTION_UP){expanded=false;layout();}return true;
        });
        dialog.setOnDismissListener(d->{for(Tile t:tiles)t.player.release();tiles.clear();closed.run();});
        dialog.show();add(first);
    }
    void close(){dialog.dismiss();}
    private final class Tile {
        final Models.Channel ch;final ExoPlayer player;final FrameLayout frame;
        final TextView title;
        Tile(Models.Channel channel){
            ch=channel;frame=new FrameLayout(owner);frame.setPadding(dp(4),dp(4),dp(4),dp(4));
            player=new ExoPlayer.Builder(owner,new DefaultRenderersFactory(owner).setEnableDecoderFallback(true))
                .setMediaSourceFactory(ProviderMedia.sources(owner)).setLoadControl(new DefaultLoadControl.Builder()
                .setBufferDurationsMs(4000,12000,800,1500).setTargetBufferBytes(8*1024*1024).build()).build();
            player.setVolume(0);
            PlayerView view=new PlayerView(owner);view.setUseController(false);view.setFocusable(false);
            view.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);view.setPlayer(player);frame.addView(view,-1,-1);
            title=label(channel.display,14,WHITE,true);title.setBackgroundColor(0xbf101017);
            frame.addView(title,new FrameLayout.LayoutParams(-1,dp(27),Gravity.BOTTOM));
            frame.setFocusableInTouchMode(true);frame.setFocusable(true);frame.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
            frame.setOnFocusChangeListener((v,on)->{if(on)select(this);});
            frame.setOnKeyListener((v,key,event)->{
                if(expanded||event.getAction()!=KeyEvent.ACTION_DOWN)return false;
                int i=tiles.indexOf(this),n=tiles.size(),target=-1;
                if(key==KeyEvent.KEYCODE_DPAD_LEFT&&i%2==1)target=i-1;
                if(key==KeyEvent.KEYCODE_DPAD_RIGHT&&i%2==0&&i+1<n)target=i+1;
                if(key==KeyEvent.KEYCODE_DPAD_UP&&i>=2)target=i-2;
                if(key==KeyEvent.KEYCODE_DPAD_DOWN&&i+2<n)target=i+2;
                if(target<0)return false;
                tiles.get(target).frame.requestFocus();return true;
            });
            frame.setOnClickListener(v->{select(this);expanded=!expanded;layout();});
            player.addAnalyticsListener(new androidx.media3.exoplayer.analytics.AnalyticsListener(){
                @Override public void onDroppedVideoFrames(EventTime t,int count,long elapsed){
                    if(count>=15&&elapsed<=5000)stress();
                }
            });
            player.addListener(new Player.Listener(){
                boolean retry=true;
                @Override public void onPlaybackStateChanged(int state){
                    if(state==Player.STATE_READY)started=true;
                    if(started&&state==Player.STATE_BUFFERING)stress();
                    describe();
                }

                @Override public void onPlayerError(PlaybackException error){
                    if(retry){retry=false;start("ts");}
                    else{
                        String code=error.getErrorCodeName();
                        Throwable cause=error;
                        for(int i=0;i<8&&cause!=null;i++,cause=cause.getCause()){
                            if(cause instanceof androidx.media3.datasource.HttpDataSource.InvalidResponseCodeException){
                                code="HTTP "+((androidx.media3.datasource.HttpDataSource.InvalidResponseCodeException)cause).responseCode;break;
                            }
                        }
                        String reason=code.contains("DECOD")?"Decoder unavailable":code.contains("NETWORK")?"Network error":code;
                        String format="";
                        if(error instanceof ExoPlaybackException){
                            androidx.media3.common.Format f=((ExoPlaybackException)error).rendererFormat;
                            if(f!=null)format=" • "+f.sampleMimeType+" "+f.width+"×"+f.height;
                        }
                        title.setText(ch.display+"  •  "+reason);
                        owner.getSharedPreferences("support",0).edit().putString("multiview",
                            "Multiview • "+tiles.size()+" feeds • "+code+format).apply();
                        player.stop();
                    }
                }
            });start("m3u8");
        }
        boolean started;
        int pressure,incidents;
        long lastChange,lastIncident;
        void stress(){
            long now=android.os.SystemClock.elapsedRealtime();
            if(mode!=0||expanded||tiles.size()<2||!tiles.contains(this)||pressure>=2||now-lastChange<10000)return;
            if(now-lastIncident>45000)incidents=0;
            lastIncident=now;
            if(++incidents>=2){pressure++;lastChange=now;incidents=0;constrain();}
        }
        void constrain(){
            int height=GridPolicy.height(mode,tiles.size(),expanded&&this==selected,small,fast,pressure);
            int width=height==480?854:height==720?1280:height==1080?1920:Integer.MAX_VALUE;
            int bitrate=height==480?1600000:height==720?4000000:height==1080?10000000:Integer.MAX_VALUE;
            player.setTrackSelectionParameters(player.getTrackSelectionParameters().buildUpon()
                .setMaxVideoSize(width,height).setMaxVideoBitrate(bitrate).build());
        }
        void describe(){
            String state=player.getPlaybackState()==Player.STATE_READY?"playing":"loading";
            frame.setContentDescription(ch.display+", "+state+", "+(player.getVolume()>0?"sound on":"muted"));
        }
        void start(String ext){
            MediaItem.Builder item=new MediaItem.Builder().setUri(host.stream(ch,ext));
            if(ext.equals("m3u8"))item.setMimeType(MimeTypes.APPLICATION_M3U8);
            player.setMediaItem(item.build());player.prepare();player.play();
        }
    }
    private void select(Tile t){
        selected=t;
        for(Tile x:tiles){x.player.setVolume(x==t?1f:0f);x.describe();x.frame.setBackgroundColor(x==t?0xffed304b:INK);}
    }
    private void layout(){
        for(Tile tile:tiles)tile.constrain();
        Tile target=selected;canvas.removeAllViews();toolbar.setVisibility(expanded?View.GONE:View.VISIBLE);
        LinearLayout row=null;
        for(int i=0;i<tiles.size();i++){
            Tile t=tiles.get(i);ViewGroup parent=(ViewGroup)t.frame.getParent();if(parent!=null)parent.removeView(t.frame);
            if(expanded&&t!=target)continue;
            if(row==null||(!expanded&&i==2)){row=new LinearLayout(owner);canvas.addView(row,new LinearLayout.LayoutParams(-1,0,1));}
            row.addView(t.frame,new LinearLayout.LayoutParams(0,-1,1));
        }
        if(!expanded&&tiles.size()==3)row.addView(new View(owner),new LinearLayout.LayoutParams(0,-1,1));
        select(target);target.frame.requestFocus();target.frame.post(()->{if(selected==target&&dialog.isShowing())target.frame.requestFocus();});
    }
    private void add(Models.Channel ch){Tile t=new Tile(ch);tiles.add(t);selected=t;layout();}
    private void remove(){
        if(tiles.size()<2){close();return;}
        Tile old=selected;tiles.remove(old);old.player.release();selected=tiles.get(0);layout();
    }
    private void pick(){
        if(tiles.size()>=4){Toast.makeText(owner,"Remove a channel to add another.",Toast.LENGTH_SHORT).show();return;}
        LinearLayout body=column();EditText query=new EditText(owner);query.setSingleLine(true);query.setHint("Search channels");body.addView(query);
        LinearLayout split=new LinearLayout(owner);body.addView(split,-1,dp(210));
        ListView groupsView=new ListView(owner),list=new ListView(owner);
        split.addView(groupsView,new LinearLayout.LayoutParams(0,-1,1));split.addView(list,new LinearLayout.LayoutParams(0,-1,1.65f));
        List<Models.Category> groups=host.liveGroups();List<String> groupNames=new ArrayList<>();
        for(Models.Category g:groups)groupNames.add(g.name);
        groupsView.setChoiceMode(ListView.CHOICE_MODE_SINGLE);
        groupsView.setAdapter(new ArrayAdapter<>(owner,android.R.layout.simple_list_item_single_choice,groupNames));
        groupsView.setItemChecked(0,true);
        AlertDialog picker=new AlertDialog.Builder(owner).setTitle("Add a channel").setView(body).setNegativeButton("Back",null).create();
        List<Models.Channel> pool=new ArrayList<>(),shown=new ArrayList<>();ArrayAdapter<String> names=new ArrayAdapter<>(owner,android.R.layout.simple_list_item_1);
        list.setAdapter(names);
        Runnable filter=()->{
            String q=query.getText().toString().trim().toLowerCase(Locale.ROOT);
            shown.clear();names.setNotifyOnChange(false);names.clear();
            for(Models.Channel ch:pool){
                boolean used=false;for(Tile t:tiles)if(t.ch.id.equals(ch.id))used=true;
                if(!used&&(ch.display.toLowerCase(Locale.ROOT).contains(q)||ch.name.toLowerCase(Locale.ROOT).contains(q))){shown.add(ch);names.add(ch.display);}
            }
            names.notifyDataSetChanged();
        };
        groupsView.setOnItemClickListener((parent,view,i,id)->{
            pool.clear();pool.addAll(host.multiChannels(groups.get(i).id));filter.run();list.setSelection(0);
            if(!shown.isEmpty())list.requestFocus();
        });
        pool.addAll(host.multiChannels("ALL"));filter.run();
        query.addTextChangedListener(new android.text.TextWatcher(){
            public void beforeTextChanged(CharSequence s,int a,int c,int f){}
            public void onTextChanged(CharSequence s,int a,int b,int c){filter.run();}
            public void afterTextChanged(android.text.Editable e){}
        });
        list.setOnItemClickListener((p,v,pos,id)->{Models.Channel ch=shown.get(pos);picker.dismiss();add(ch);});
        picker.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);
        picker.show();picker.getWindow().setLayout((int)(owner.getResources().getDisplayMetrics().widthPixels*.88),-2);groupsView.requestFocus();
    }
}
