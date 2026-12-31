package net.streamnova.tv;

import android.app.Activity;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.KeyEvent;
import android.media.session.MediaSession;
import android.media.session.PlaybackState;
import android.view.View;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.Locale;
import androidx.media3.common.MediaItem;
import androidx.media3.common.MimeTypes;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.Player;
import androidx.media3.datasource.HttpDataSource;
import androidx.media3.exoplayer.DefaultLoadControl;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.ui.PlayerView;

/** TV live playback. Tries live HLS first, falls back to working MPEG-TS. */
public final class PlayerActivity extends Activity {
    private ExoPlayer player;
    private MediaSession mediaSession;
    private void updateSession(){
        if(mediaSession==null||player==null)return;
        boolean play=player.getPlayWhenReady();
        mediaSession.setPlaybackState(new PlaybackState.Builder()
            .setActions(PlaybackState.ACTION_PLAY_PAUSE|PlaybackState.ACTION_PLAY|PlaybackState.ACTION_PAUSE)
            .setState(play?PlaybackState.STATE_PLAYING:PlaybackState.STATE_PAUSED,
                player.getCurrentPosition(),play?player.getPlaybackParameters().speed:0f).build());
    }
    private void transport(int key){
        if(player==null||isFinishing()||ended)return;
        if(multi!=null){multi.transport(key);return;}
        cancelBack();
        if(scrubbing){
            if(key!=KeyEvent.KEYCODE_MEDIA_PAUSE)endScan(true);
            return;
        }
        boolean play=key==KeyEvent.KEYCODE_MEDIA_PLAY||
            (key==KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE&&!player.getPlayWhenReady());
        if(!vod()&&play)resumeLive();else player.setPlayWhenReady(play);
        if(!vod()&&!play&&miniGuide==null&&multi==null&&hasWindowFocus()&&
                (banner==null||!banner.isShowing())){
            MainActivity host=MainActivity.playerHost.get();
            if(host!=null)banner(host);
        }
        if(panel!=null&&panel.getVisibility()==View.VISIBLE){refreshPanel();resetFade();}
    }
    private boolean mediaKey(KeyEvent event){
        int code=event.getKeyCode();
        if((code==KeyEvent.KEYCODE_MEDIA_REWIND||code==KeyEvent.KEYCODE_MEDIA_FAST_FORWARD)&&
                player!=null&&!vod()&&playbackStarted&&multi==null&&miniGuide==null){
            if(event.getAction()==KeyEvent.ACTION_DOWN&&event.getRepeatCount()==0){
                cancelBack();if(banner!=null)banner.dismiss();
                scan(code==KeyEvent.KEYCODE_MEDIA_REWIND?-1:1);
            }
            return true;
        }
        if(player==null||(code!=KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE&&
            code!=KeyEvent.KEYCODE_MEDIA_PLAY&&code!=KeyEvent.KEYCODE_MEDIA_PAUSE))return false;
        if(event.getAction()==KeyEvent.ACTION_DOWN&&event.getRepeatCount()==0)transport(code);
        return true;
    }
    // Some Fire TV remotes deliver media commands to Android's active session
    // instead of the focused activity. Handle each event at its first receiver.
    private void startSession(){
        if(player==null||mediaSession!=null)return;
        mediaSession=new MediaSession(this,"StreamNovaPlayer");
        mediaSession.setCallback(new MediaSession.Callback(){
            @Override public void onPlay(){transport(KeyEvent.KEYCODE_MEDIA_PLAY);}
            @Override public void onPause(){transport(KeyEvent.KEYCODE_MEDIA_PAUSE);}
            @Override public boolean onMediaButtonEvent(android.content.Intent intent){
                KeyEvent key=intent.getParcelableExtra(android.content.Intent.EXTRA_KEY_EVENT);
                if(key!=null&&mediaKey(key))return true;
                return super.onMediaButtonEvent(intent);
            }
        },mainHandler);
        updateSession();
        mediaSession.setActive(true);
    }
    private PlayerView playerView;
    private FrameLayout root;
    private PreviewGuide miniGuide;
    private NavigationRail liveMenu;
    private final Runnable delayedGuide = () -> {
        waitingForBack=false;
        MainActivity host = MainActivity.playerHost.get();
        if (host == null || player == null || !this.playbackStarted) finish();
        else showGuide(host);
    };
    private boolean waitingForBack;
    private void cancelBack() {
        waitingForBack=false;
        mainHandler.removeCallbacks(delayedGuide);
    }
    private LinearLayout info;
    private TextView label;
    private TextView diagnostic,vodQuality,liveQuality;
    private String resolution="";
    private void updateQuality(int width,int height){
        resolution=VideoQuality.label(width,height);
        if(vodQuality!=null)showQuality(vodQuality,true);
        if(liveQuality!=null)showQuality(liveQuality,true);
    }
    private void showQuality(TextView badge,boolean controlsVisible){
        badge.setText(resolution);
        badge.setVisibility(controlsVisible&&!resolution.isEmpty()?View.VISIBLE:View.GONE);
    }
    private TextView qualityBadge(TvDesign ui){
        TextView badge=ui.label("",12,TvDesign.WHITE,true);badge.setSingleLine();
        badge.setPadding(ui.dp(9),ui.dp(3),ui.dp(9),ui.dp(3));badge.setBackground(ui.shape(0xdd252529,0x66777777));
        LinearLayout.LayoutParams space=new LinearLayout.LayoutParams(-2,-2);space.rightMargin=ui.dp(12);badge.setLayoutParams(space);
        badge.setVisibility(View.GONE);return badge;
    }
    private android.widget.Button hdButton;
    private final ArrayList<String> options=new ArrayList<>();
    private int optionIndex=0;
    private String channelName="";
    private String lastError="";
    private final Handler mainHandler=new Handler(Looper.getMainLooper());
    private boolean playbackStarted=false;
    private WatchHistory history;
    private boolean played,ended,scrubbing;
    private int stallCount;
    private long stalledAt,stallMillis,lastSeek;
    private final Runnable finishVod=()->{
        if(player==null||scrubbing||ended||isFinishing()||isDestroyed()
                ||player.getPlaybackState()!=Player.STATE_ENDED||!hasWindowFocus())return;
        ended=true;hidePanel();
        if(history!=null&&played)history.record(getIntent(),0,true);
        offerNext();
    };
    private void completeIfReady(){
        mainHandler.removeCallbacks(finishVod);
        if(!scrubbing&&player!=null&&vod()&&player.getPlaybackState()==Player.STATE_ENDED)
            mainHandler.postDelayed(finishVod,650);
    }
    @Override public void onWindowFocusChanged(boolean focused){
        super.onWindowFocusChanged(focused);
        if(focused&&player!=null&&!ended){
            completeIfReady();if(panel!=null&&panel.getVisibility()==View.VISIBLE)resetFade();
        }
    }
    private void trackStall(int state){
        if(player==null)return;
        if(health!=null){
            long now=elapsed();
            if(state==Player.STATE_BUFFERING&&playbackStarted&&!scrubbing&&!pausedLive&&now-lastSeek>2000)
                health.interrupted(now);
            if(state==Player.STATE_READY&&health.outage>=0){
                health.running(now);saveHealth();
            }
            return;
        }
        long now=android.os.SystemClock.elapsedRealtime();
        if(state==Player.STATE_BUFFERING&&playbackStarted&&(played||!vod())&&!scrubbing&&player.getPlayWhenReady()
                &&now-lastSeek>2000&&stalledAt==0)stalledAt=now;
        if(state!=Player.STATE_BUFFERING&&stalledAt!=0){
            long delay=now-stalledAt;stalledAt=0;
            if(delay<300)return;
            stallCount++;stallMillis+=delay;
            androidx.media3.common.Format f=player.getVideoFormat();
            String quality=f==null||f.height<=0?"":(" • "+f.height+"p");
            getSharedPreferences("support",0).edit().putString("stalls",(vod()?"Last affected video":"Last affected live channel")+quality+" • "+
                stallCount+" stalls • "+stallMillis+" ms total • last "+delay+" ms").apply();
        }
    }
    private final Runnable checkpoint=new Runnable(){public void run(){
        saveProgress();
        if(player!=null&&player.isPlaying()){
            updateNext();
            mainHandler.postDelayed(this,getIntent().hasExtra("next_episode")?2000:5000);
        }
    }};
    private void saveProgress(){
        if(history==null||player==null||!played||ended)return;
        long position=player.getCurrentPosition();
        getIntent().putExtra("watch_length",player.getDuration());
        history.record(getIntent(),position,false);getIntent().putExtra("watch_position",position);
    }
    private LiveHealth health;
    private boolean exhausted,foreground,pausedLive;
    private LiveHealth.Reason pendingLive;
    private static long elapsed(){return android.os.SystemClock.elapsedRealtime();}
    private String transportName(){
        if(recording!=null)return local?"HLS rewind":"Preparing rewind";
        return !options.isEmpty()&&isHls(options.get(optionIndex))?"Direct HLS":"Direct stream";
    }
    private void saveHealth(){
        if(health==null)return;
        getSharedPreferences("support",0).edit().putString("liveHealth",transportName()+"\n"+health.summary()).apply();
    }
    private void newTune(){
        if(vod())return;
        health=new LiveHealth(elapsed());lastError="";pendingLive=null;exhausted=false;pausedLive=false;
        storageFallback=false;
        lastSeek=0;stallCount=0;stallMillis=stalledAt=0;
    }
    private long outputFrames(){
        if(player.getVideoFormat()==null)return -1;
        androidx.media3.exoplayer.DecoderCounters counters=player.getVideoDecoderCounters();
        if(counters==null)return -1;
        counters.ensureUpdated();
        return counters.renderedOutputBufferCount;
    }
    private final Runnable heartbeat=new Runnable(){public void run(){
        if(health==null||!foreground||player==null||isFinishing()||exhausted)return;
        long now=elapsed();
        if(BuildConfig.DEBUG&&local){
            RewindWindow.Range w=window();
            if(w!=null)android.util.Log.i("RewindCheck","session="+session+" paused="+pausedLive+" guide="+(miniGuide!=null)+
                " scan="+scrubbing+" available="+w.available()+" lag="+w.lag(w.position)+" played="+(w.position-w.first));
        }
        if(pausedLive||scrubbing||player.getPlaybackSuppressionReason()!=Player.PLAYBACK_SUPPRESSION_REASON_NONE){
            health.resetProgress(now);
        }else if(pendingLive!=null){
            recoverLive(pendingLive);
        }else{
            boolean moving=player.isPlaying();
            long reserve=player.getTotalBufferedDuration();
            LiveHealth.Reason problem=health.sample(now,playbackStarted,moving,player.getCurrentPosition(),moving?outputFrames():-1,reserve);
            if(problem!=null)recoverLive(problem);
            if(BuildConfig.DEBUG&&moving){
                android.util.Log.i("StreamNovaProbe",transportName()+" pos="+player.getCurrentPosition()+" buffer="+reserve+
                    " frames="+outputFrames()+" stalls="+health.stalls+" retries="+health.attempts);
            }
        }
        mainHandler.removeCallbacks(this);
        if(!exhausted&&foreground)mainHandler.postDelayed(this,1000);
    }};
    private void monitorLive(){
        if(health==null||player==null)return;
        mainHandler.removeCallbacks(heartbeat);
        if(foreground&&!exhausted)mainHandler.postDelayed(heartbeat,1000);
    }
    // Never prepare a new source from inside Media3's error callback. It still has
    // an IDLE transition to deliver. A tune or stop invalidates pending work.
    private void requestRecovery(LiveHealth.Reason reason){
        if(player==null||health==null||exhausted||pendingLive!=null)return;
        pendingLive=reason;
        int token=session;
        mainHandler.post(()->{
            if(player!=null&&session==token&&pendingLive!=null&&foreground&&!pausedLive&&!scrubbing)
                recoverLive(pendingLive);
        });
    }
    private void recoverLive(LiveHealth.Reason reason){
        if(isFinishing()||player==null||health==null||exhausted||stopping)return;
        // Only failure of the original channel ends the grid. Release secondary
        // connections before starting a replacement stream on the same account.
        pendingLive=reason;
        if(multi!=null)multi.close();
        pendingLive=null;
        long now=elapsed();
        health.interrupted(now);
        LiveHealth.Action action=health.recover(reason,recording!=null,playbackStarted,optionIndex+1<options.size());
        health.resetProgress(now);
        lastError=reason==LiveHealth.Reason.SOURCE&&!lastError.isEmpty()?lastError:reason.text;
        android.util.Log.i("StreamNovaTune","live "+reason+" action="+action);
        saveHealth();
        if(reason==LiveHealth.Reason.SPACE){
            storageFallback=true;
            android.widget.Toast.makeText(this,"Low storage. Continuing live without rewind.",0).show();
        }
        if(action==LiveHealth.Action.LIVE_EDGE){
            player.seekToDefaultPosition();player.prepare();player.play();return;
        }
        if(action==LiveHealth.Action.STOP){
            exhausted=true;
            mainHandler.removeCallbacks(heartbeat);mainHandler.removeCallbacks(slowBufferNotice);
            stopRecording();player.stop();playbackStarted=false;
            if(banner!=null)banner.dismiss();
            info.setVisibility(View.VISIBLE);label.setText(channelName);
            diagnostic.setText("Stream unavailable   ·   "+lastError+"\nPress OK for playback options");
            return;
        }
        if(action==LiveHealth.Action.NEXT)optionIndex++;
        playOption(action==LiveHealth.Action.DIRECT||action==LiveHealth.Action.RETRY);
    }
    private void liveChoices(MainActivity host){
        String id=getIntent().getStringExtra("channel_id");
        java.util.List<Models.Channel> feeds=host==null?java.util.Collections.emptyList():host.broadcasts(id);
        ArrayList<String> choices=new ArrayList<>();choices.add("Retry channel");
        if(feeds.size()>1)choices.add("Other broadcasts");
        choices.add("Playback details");
        new android.app.AlertDialog.Builder(this).setTitle("Playback interrupted")
            .setItems(choices.toArray(new String[0]),(dialog,i)->{
                if(i==0){loadOptions();playOption();}
                else if(i==1&&feeds.size()>1)pickBroadcast(host,id);
                else showHealth();
            }).setNegativeButton("Back",null).show();
    }
    private void pickBroadcast(MainActivity host,String id){
        ArrayList<Models.Channel> choices=new ArrayList<>();
        for(Models.Channel ch:host.broadcasts(id))if(!id.equals(ch.id))choices.add(ch);
        if(choices.isEmpty()){
            android.widget.Toast.makeText(this,"No other current broadcasts",android.widget.Toast.LENGTH_SHORT).show();
            return;
        }
        String[] names=new String[choices.size()];
        for(int i=0;i<names.length;i++)names[i]=choices.get(i).display;
        new android.app.AlertDialog.Builder(this).setTitle("Other broadcasts")
            .setItems(names,(d,i)->{Models.Channel choice=choices.get(i);
                if(host.broadcasts(id).contains(choice))tune(choice);
            }).setNegativeButton("Back",null).show();
    }
    private void showHealth(){
        if(health==null||player==null)return;
        saveHealth();
        TvDesign ui=new TvDesign(this);
        android.app.Dialog dialog=new android.app.Dialog(this);
        dialog.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE);
        LinearLayout box=ui.column();box.setPadding(ui.dp(23),ui.dp(17),ui.dp(23),ui.dp(17));
        box.setBackground(Glass.surface(this,0xfa30232b,0xfa0c0b10,Glass.RIM,20));
        box.addView(ui.label("LIVE TV     /     "+transportName(),13,TvDesign.ICE,true));
        box.addView(ui.label("Playback details",25,TvDesign.WHITE,true),-1,ui.dp(42));
        TextView state=ui.label("",16,TvDesign.WHITE,true);box.addView(state,-1,ui.dp(37));
        TextView retained=ui.label("",14,TvDesign.WHITE,true);box.addView(retained,-1,ui.dp(30));
        TextView summary=ui.label("",14,TvDesign.MIST,false);summary.setLineSpacing(ui.dp(5),1);
        box.addView(summary,-1,ui.dp(110));
        TextView close=ui.action("Close",dialog::dismiss);Glass.pill(close,false);box.addView(close,ui.dp(110),ui.dp(35));
        dialog.setContentView(box);dialog.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
        dialog.show();dialog.getWindow().setLayout(ui.dp(505),-2);close.requestFocus();
        if(BuildConfig.DEBUG)GuideFixture.probe(box);
        Runnable sample=new Runnable(){public void run(){
            if(!dialog.isShowing()||player==null||health==null)return;
            String phase=exhausted?"Stopped":pausedLive?"Paused":player.isPlaying()?"Playing":"Loading";
            state.setText(phase+"    •    "+LiveHealth.seconds(player.getTotalBufferedDuration())+" buffered"+
                (resolution.isEmpty()?"":"    •    "+resolution));
            labelIfChanged(retained,rewindInfo());
            summary.setText(health.summary());mainHandler.postDelayed(this,1000);
        }};
        dialog.setOnDismissListener(d->mainHandler.removeCallbacks(sample));sample.run();
    }
    private final Runnable slowBufferNotice=()->{
        if(player!=null && playbackStarted &&
                player.getPlaybackState()==Player.STATE_BUFFERING){
            info.setVisibility(View.VISIBLE);
            label.setText(channelName);
            diagnostic.setText(vod()?"Buffering…":"Restoring live playback…");
        }
    };

    @Override protected void attachBaseContext(android.content.Context base){
        android.content.res.Configuration source=base.getResources().getConfiguration();
        // Some TV boxes report a desktop-sized workspace at 1080p. Bound the
        // layout width while keeping the user's font scale and larger display settings.
        if(source.screenWidthDp>1040 && source.orientation==android.content.res.Configuration.ORIENTATION_LANDSCAPE){
            android.content.res.Configuration tv=new android.content.res.Configuration(source);
            float factor=source.screenWidthDp/960f;
            tv.densityDpi=Math.round(source.densityDpi*factor);
            tv.screenWidthDp=960;tv.screenHeightDp=Math.round(source.screenHeightDp/factor);
            tv.smallestScreenWidthDp=Math.min(tv.screenWidthDp,tv.screenHeightDp);
            base=base.createConfigurationContext(tv);
        }
        super.attachBaseContext(base);
    }

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().getDecorView().setSystemUiVisibility(5894|View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);

        root=new FrameLayout(this);
        root.setBackgroundColor(0xff000000);
        playerView=new PlayerView(this);
        playerView.setUseController(false);
        playerView.setControllerAutoShow(false);
        playerView.setControllerShowTimeoutMs(4500);
        playerView.setShowBuffering(TvPerformance.reduceMotion(this)?PlayerView.SHOW_BUFFERING_NEVER:PlayerView.SHOW_BUFFERING_WHEN_PLAYING);
        View spinner=playerView.findViewById(androidx.media3.ui.R.id.exo_buffering);
        if(spinner instanceof android.widget.ProgressBar)((android.widget.ProgressBar)spinner)
            .setIndeterminateTintList(android.content.res.ColorStateList.valueOf(Glass.RED));
        root.addView(playerView,new FrameLayout.LayoutParams(-1,-1));

        tools=new PlaybackTools(this,playerView);
        info=new LinearLayout(this);
        info.setOrientation(LinearLayout.VERTICAL);
        info.setPadding(24,10,24,10);
        info.setBackground(Glass.pane(this));
        label=new TextView(this);
        label.setTextColor(0xffffffff);label.setTextSize(17);
        info.addView(label,new LinearLayout.LayoutParams(-2,-2));
        diagnostic=new TextView(this);
        diagnostic.setTextColor(0xffddd6db);
        diagnostic.setTextSize(14);
        info.addView(diagnostic,new LinearLayout.LayoutParams(-2,-2));
        hdButton=new android.widget.Button(this);hdButton.setText("Play HD version");
        hdButton.setVisibility(View.GONE);info.addView(hdButton);
        hdButton.setOnClickListener(v->{
            String url=getIntent().getStringExtra("hd_url");
            if(url==null||player==null)return;
            getIntent().removeExtra("hd_url");getIntent().putExtra("url",url);
            getIntent().removeExtra("recap_end");updateRecap();
            player.stop();options.clear();addOption(url);optionIndex=0;lastError="";
            hdButton.setVisibility(View.GONE);playOption();
        });
        FrameLayout.LayoutParams lp=new FrameLayout.LayoutParams(-2,-2,Gravity.TOP|Gravity.LEFT);
        lp.setMargins(28,20,28,0);
        root.addView(info,lp);
        setContentView(root);

        if(vod()&&getIntent().hasExtra("watch_account"))history=new WatchHistory(this,getIntent().getStringExtra("watch_account"));
        channelName=getIntent().getStringExtra("channel");
        if(channelName==null)channelName="Live TV";
        label.setText(channelName);
        // Prioritize HLS when available so the player follows the moving live
        // segment playlist rather than treating a finite TS response as a video.
        loadOptions();
        if(options.isEmpty()){
            diagnostic.setText("No playback URL available");
            return;
        }

        boolean small=TvPerformance.compactBuffer(this);
        DefaultLoadControl.Builder buffers=new DefaultLoadControl.Builder();
        if(vod()){
            // Keep a larger reserve for on-demand playback, bounded on memory-constrained sticks.
            buffers.setBufferDurationsMs(35000,90000,1800,6000)
                .setTargetBufferBytes((small?24:56)*1024*1024)
                .setPrioritizeTimeOverSizeThresholds(false);
        }else buffers.setBufferDurationsMs(24000,60000,LiveHealth.START_BUFFER_MS,LiveHealth.REBUFFER_MS)
                .setTargetBufferBytes((small?24:48)*1024*1024);
        DefaultLoadControl loadControl=buffers.build();
        androidx.media3.exoplayer.DefaultRenderersFactory renderers=new androidx.media3.exoplayer.DefaultRenderersFactory(this);
        renderers.setEnableDecoderFallback(true);
        player=new ExoPlayer.Builder(this,tools.timed(renderers))
            .setMediaSourceFactory(ProviderMedia.sources(this))
            .setLoadControl(loadControl)
            .build();
        playerView.setPlayer(player);tools.bind(player);
        buildPanel();
        player.addListener(new Player.Listener(){
            @Override public void onPlayWhenReadyChanged(boolean ready,int reason){
                if(health!=null&&reason==Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST){
                    pausedLive=!ready;health.resetProgress(elapsed());
                    if(ready)pausedAt=-1;
                    else{
                        RewindWindow.Range w=window();
                        pausedAt=w==null?-1:w.position;
                    }
                    if(!ready)health.running(elapsed());
                }
                updateSession();monitorLive();
            }
            @Override public void onRenderedFirstFrame(){
                if(!vod()&&getIntent().getBooleanExtra("open_grid",false)){
                    getIntent().removeExtra("open_grid");
                    mainHandler.post(()->{
                        MainActivity host=MainActivity.playerHost.get();
                        if(host!=null&&foreground&&!isFinishing()&&player!=null)enterMulti(host);
                    });
                }
                if(health!=null){
                    health.frame(elapsed());saveHealth();
                    android.util.Log.i("StreamNovaTune","first frame ms="+(elapsed()-openingAt));
                }
            }
            @Override public void onVideoSizeChanged(androidx.media3.common.VideoSize size){
                updateQuality(size.width,size.height);
            }
            @Override public void onIsPlayingChanged(boolean playing){
                if(playing)markFirst();
                monitorLive();
                refreshRecap();
                if(history==null)return;
                mainHandler.removeCallbacks(checkpoint);
                if(playing){played=true;checkpoint.run();}
                else{
                    saveProgress();
                    MainActivity previous=MainActivity.playerHost.get();
                    if(previous!=null&&player!=null&&!player.getPlayWhenReady())
                        previous.playbackPaused(getIntent().getStringExtra("watch_account"));
                }
            }
            @Override public void onPositionDiscontinuity(Player.PositionInfo oldPosition,Player.PositionInfo position,int reason){
                if(reason==Player.DISCONTINUITY_REASON_SEEK){
                    lastSeek=elapsed();stalledAt=0;refreshRecap();
                    if(health!=null){health.resetProgress(lastSeek);health.running(lastSeek);}
                    mainHandler.removeCallbacks(finishVod);
                }
            }
            @Override public void onPlaybackStateChanged(int state) {
                trackStall(state);
                if(state!=Player.STATE_READY)monitorLive();
                if(state==Player.STATE_READY){
                    if(health!=null&&!playbackStarted)health.resetProgress(elapsed());
                    if(!vod()&&!playbackStarted){
                        long elapsed=android.os.SystemClock.elapsedRealtime()-openingAt;
                        String type=local?"HLS rewind":isHls(options.get(optionIndex))?"HLS":"TS";
                        getSharedPreferences("support",0).edit().putString("liveStart",type+" ready in "+elapsed+" ms").apply();
                        android.util.Log.i("StreamNovaTune",type+" ready ms="+elapsed);
                    }
                    playbackStarted=true;markFirst();monitorLive();
                    mainHandler.removeCallbacks(slowBufferNotice);
                    info.setVisibility(View.GONE);
                    playerView.hideController();
                }else if(state==Player.STATE_BUFFERING && playbackStarted){
                    mainHandler.removeCallbacks(slowBufferNotice);
                    mainHandler.postDelayed(slowBufferNotice,3000);
                }else if(state==Player.STATE_ENDED){
                    if(vod()){if(playbackStarted)completeIfReady();return;}
                    requestRecovery(LiveHealth.Reason.ENDED);
                }
            }
            @Override public void onPlayerError(PlaybackException error) {
                mainHandler.removeCallbacks(slowBufferNotice);
                lastError=error.getErrorCodeName();
                if(vod() && error instanceof androidx.media3.exoplayer.ExoPlaybackException){
                    androidx.media3.common.Format f=((androidx.media3.exoplayer.ExoPlaybackException)error).rendererFormat;
                    if(f!=null)lastError+=" • "+f.sampleMimeType+(f.width>0?" "+f.width+"×"+f.height:"")+(f.codecs!=null?" "+f.codecs:"");
                    getSharedPreferences("support",0).edit().putString("player",lastError).apply();
                }
                Throwable cause=error.getCause();
                for(int i=0;i<7 && cause!=null;i++,cause=cause.getCause()){
                    if(cause instanceof HttpDataSource.InvalidResponseCodeException){
                        lastError="Server returned HTTP "+
                            ((HttpDataSource.InvalidResponseCodeException)cause).responseCode;
                        break;
                    }
                }
                if(!vod()){
                    requestRecovery(error.errorCode==PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW?
                        LiveHealth.Reason.WINDOW:LiveHealth.Reason.SOURCE);
                    return;
                }
                if(optionIndex+1<options.size()){
                    optionIndex++;
                    playOption();
                }else{
                    info.setVisibility(View.VISIBLE);
                    label.setText("Unable to play "+channelName);
                    diagnostic.setText(vod()?"Playback failed  •  "+lastError+"  •  Press Back":
                        "Playback failed: "+lastError+" • Tried "+options.size()+" stream formats. Press Back.");
                    if(vod()&&getIntent().hasExtra("hd_url")){hdButton.setVisibility(View.VISIBLE);hdButton.requestFocus();}
                }
            }
        });
        playOption();
        if(getIntent().getBooleanExtra("guide_preview",false)&&MainActivity.playerHost.get()!=null)
            showGuide(MainActivity.playerHost.get());
    }
    private void loadOptions(){
        newTune();
        options.clear();optionIndex=0;lastError="";
        String[] keys={"url_hls","url_ts","url_alt_hls","url_alt_ts","url"};
        for(boolean hls:new boolean[]{true,false})for(String key:keys){
            String url=getIntent().getStringExtra(key);
            if(isHls(url)==hls)addOption(url);
        }
    }

    private TextView nextChip,recapChip,recapAction;
    private boolean recapDismissed;
    private boolean insideRecap(){
        if(player==null||!getIntent().hasExtra("recap_end")||ended||scrubbing)return false;
        long start=getIntent().getLongExtra("recap_start",-1),end=getIntent().getLongExtra("recap_end",-1);
        long pos=player.getCurrentPosition();
        return start>=0&&end>start&&end<player.getDuration()&&pos>=start&&pos<end;
    }
    private void skipRecap(){
        if(insideRecap())player.seekTo(getIntent().getLongExtra("recap_end",0));
        updateRecap();
    }
    private void updateRecap(){
        if(recapChip==null)return;
        boolean active=insideRecap();
        if(!active)recapDismissed=false;
        recapAction.setVisibility(active?View.VISIBLE:View.GONE);
        recapChip.setVisibility(active&&!recapDismissed&&panel.getVisibility()!=View.VISIBLE?View.VISIBLE:View.GONE);
    }
    private final Runnable recapTick=new Runnable(){public void run(){
        updateRecap();
        if(player!=null&&player.isPlaying()&&insideOrBeforeRecap())mainHandler.postDelayed(this,300);
    }};
    private boolean insideOrBeforeRecap(){
        return getIntent().hasExtra("recap_end")&&player.getCurrentPosition()<getIntent().getLongExtra("recap_end",0);
    }
    private void refreshRecap(){
        mainHandler.removeCallbacks(recapTick);if(recapChip!=null)recapTick.run();
    }
    private boolean dismissedNext,runCountdown;
    private void nextEpisode(){
        if(isFinishing()||!getIntent().hasExtra("next_episode"))return;
        setResult(RESULT_OK);finish();
    }
    private void updateNext(){
        if(nextChip==null||player==null)return;
        long length=player.getDuration(),left=length-player.getCurrentPosition();
        boolean near=length>0&&left>0&&left<=Math.min(30000L,length/4);
        if(!near)dismissedNext=false;
        boolean show=near&&!ended&&!scrubbing&&!dismissedNext&&panel.getVisibility()!=View.VISIBLE;
        nextChip.setVisibility(show?View.VISIBLE:View.GONE);
    }
    private android.app.Dialog nextPrompt;
    private TextView nextStatus;
    private android.widget.ProgressBar nextProgress;
    private int remainingSeconds,totalSeconds;
    private void stopCountdown(){
        runCountdown=false;mainHandler.removeCallbacks(countdown);
        if(nextStatus!=null)nextStatus.setText("Ready when you are");
        if(nextProgress!=null)nextProgress.setVisibility(View.INVISIBLE);
    }
    private final Runnable countdown=new Runnable(){
        public void run(){
            mainHandler.removeCallbacks(this);
            if(!runCountdown||!foreground||nextPrompt==null||!nextPrompt.isShowing()||isFinishing())return;
            if(nextPrompt.getWindow().getDecorView().hasWindowFocus()){
                if(remainingSeconds<=0){stopCountdown();nextEpisode();return;}
                nextStatus.setText("Playing in "+remainingSeconds+(remainingSeconds==1?" second":" seconds"));
                nextProgress.setProgress(remainingSeconds--);
            }
            mainHandler.postDelayed(this,1000);
        }
    };
    private void offerNext(){
        String next=getIntent().getStringExtra("next_episode");
        if(isFinishing())return;
        if(nextChip!=null)nextChip.setVisibility(View.GONE);
        if(next==null){
            new android.app.AlertDialog.Builder(this).setTitle(channelName)
                .setMessage("Playback complete")
                .setPositiveButton("Back to titles",(d,w)->finish())
                .setNegativeButton("Replay",(d,w)->{ended=false;player.seekTo(0);player.play();})
                .setOnCancelListener(d->finish()).show();
            return;
        }
        boolean automatic=getSharedPreferences("tv_settings",0).getBoolean("autoplay",true);
        TvDesign ui=new TvDesign(this);
        nextPrompt=new android.app.Dialog(this);
        nextPrompt.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE);
        LinearLayout pane=ui.column();
        pane.setPadding(ui.dp(26),ui.dp(23),ui.dp(26),ui.dp(24));
        pane.setBackground(Glass.surface(this,0xff33232d,0xff100e14,0x66ffffff,24));
        TextView tag=ui.label("UP NEXT",13,TvDesign.ICE,true);tag.setLetterSpacing(.18f);
        pane.addView(tag,-1,ui.dp(26));
        TextView title=ui.label(next,25,TvDesign.WHITE,true);title.setMaxLines(2);
        pane.addView(title,-1,-2);
        totalSeconds=getSharedPreferences("tv_settings",0).getInt("next_seconds",10);
        remainingSeconds=Math.max(5,Math.min(30,totalSeconds));
        nextStatus=ui.label(automatic?"Playing in "+remainingSeconds+" seconds":"Auto-play is off",15,TvDesign.MIST,false);
        pane.addView(nextStatus,-1,ui.dp(40));
        nextProgress=new android.widget.ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);
        nextProgress.setProgressTintList(android.content.res.ColorStateList.valueOf(Glass.RED));
        nextProgress.setMax(remainingSeconds);nextProgress.setProgress(remainingSeconds);
        nextProgress.setVisibility(automatic?View.VISIBLE:View.INVISIBLE);
        pane.addView(nextProgress,-1,ui.dp(8));
        LinearLayout options=new LinearLayout(this);options.setPadding(0,ui.dp(17),0,0);pane.addView(options);
        TextView play=ui.action("▶   Play now",()->{stopCountdown();nextEpisode();});
        Glass.pill(play,true);options.addView(play,ui.dp(124),ui.dp(45));
        if(automatic){
            TextView pause=ui.action("Stop countdown",this::stopCountdown);
            pause.setOnClickListener(v->{stopCountdown();play.requestFocus();v.setVisibility(View.GONE);});
            Glass.pill(pause,false);options.addView(pause,ui.dp(159),ui.dp(45));
        }
        TextView back=ui.action("Back to series",()->{stopCountdown();finish();});
        Glass.pill(back,false);options.addView(back,ui.dp(145),ui.dp(45));
        nextPrompt.setContentView(pane);nextPrompt.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
        nextPrompt.setOnCancelListener(d->{stopCountdown();finish();});
        nextPrompt.show();nextPrompt.getWindow().setLayout(ui.dp(486),-2);
        play.setFocusableInTouchMode(true);play.requestFocus();Glass.entrance(pane);
        if(BuildConfig.DEBUG)android.util.Log.i("NovaRender","Up next dialog visible");
        runCountdown=automatic;
        if(automatic)mainHandler.postDelayed(countdown,200);
    }
    private boolean isHls(String url){
        return url!=null && url.toLowerCase(Locale.US).contains(".m3u8");
    }

    private void addOption(String url){
        if(url!=null && (url.startsWith("http://")||url.startsWith("https://")) &&
            !options.contains(url))options.add(url);
    }

    private long openingAt;
    private LiveBuffer recording;
    private MultiView multi;
    private boolean stopping;
    private int session;
    private boolean local;
    private void stopRecording(){
        session++;local=false;rewind.clear();pausedAt=-1;
        if(recording!=null){recording.close();recording=null;}
    }
    private void direct(String url){
        MediaItem.Builder builder=new MediaItem.Builder().setUri(url);
        if(isHls(url)){
            builder.setMimeType(MimeTypes.APPLICATION_M3U8);
            if(!vod())builder.setLiveConfiguration(new MediaItem.LiveConfiguration.Builder()
                .setTargetOffsetMs(LiveBuffer.LIVE_MS).setMaxPlaybackSpeed(1f).build());
        }
        if(history!=null)player.setMediaItem(builder.build(),getIntent().getLongExtra("watch_position",0));
        else player.setMediaItem(builder.build());
        player.prepare();player.play();
    }
    private void playOption(){playOption(false);}
    private void playOption(boolean directOnly){
        if(player==null||options.isEmpty())return;
        if(!vod()){
            openingAt=elapsed();health.resetProgress(openingAt);pendingLive=null;
            stopRecording();player.stop();player.clearMediaItems();
        }
        playbackStarted=false;monitorLive();updateQuality(0,0);
        mainHandler.removeCallbacks(slowBufferNotice);
        String url=options.get(optionIndex);
        info.setVisibility(View.VISIBLE);
        label.setText(channelName);
        diagnostic.setText((vod()?"Opening title…":"Connecting to live TV…")+ " ("+(optionIndex+1)+"/"+options.size()+")"+
            (lastError.isEmpty()?"":" • Previous: "+lastError));
        int minutes=getSharedPreferences("tv_settings",0).getInt("rewind_minutes",30);
        if(vod()||directOnly||storageFallback||minutes<=0||!isHls(url)){direct(url);return;}
        final int token=session;
        java.io.File parent=new java.io.File(getCacheDir(),"live-rewind");
        try{
            recording=new LiveBuffer(new java.io.File(parent,java.util.UUID.randomUUID().toString()),new java.net.URL(url),minutes,DeviceRoute.get(this),
                new LiveBuffer.Listener(){
                    public void ready(java.io.File playlist,long windowStart){runOnUiThread(()->{
                        if(token!=session||player==null)return;
                        local=true;
                        MediaItem item=new MediaItem.Builder().setUri(android.net.Uri.fromFile(playlist)).setMimeType(MimeTypes.APPLICATION_M3U8)
                            .setLiveConfiguration(new MediaItem.LiveConfiguration.Builder().setTargetOffsetMs(LiveBuffer.LIVE_MS).setMaxPlaybackSpeed(1f).build()).build();
                        LiveBuffer sessionBuffer=recording;
                        androidx.media3.datasource.DefaultDataSource.Factory files=new androidx.media3.datasource.DefaultDataSource.Factory(PlayerActivity.this);
                        androidx.media3.exoplayer.hls.HlsMediaSource live=new androidx.media3.exoplayer.hls.HlsMediaSource.Factory(
                            ()->new RewindSource(files.createDataSource(),sessionBuffer)).createMediaSource(item);
                        player.setMediaSource(live);player.prepare();player.play();
                    });}
                    public void unavailable(){runOnUiThread(()->{if(token==session&&player!=null&&recording!=null)
                        requestRecovery(recording.lowSpace()?LiveHealth.Reason.SPACE:LiveHealth.Reason.RECORDER);});}
                });recording.start();
        }catch(Exception ex){stopRecording();direct(url);}
    }
    private void enterMulti(MainActivity host){
        Models.Channel first=host.channelById(getIntent().getStringExtra("channel_id"));
        if(first==null||multi!=null||player==null||scrubbing||exhausted||pendingLive!=null)return;
        if(banner!=null)banner.dismiss();
        playerView.setPlayer(null);
        try{
            multi=new MultiView(this,host,first,player,()->{
                multi=null;
                if(player==null||isFinishing()||stopping)return;
                playerView.setPlayer(player);
                if(health!=null)health.resetProgress(elapsed());
                if(player.getPlaybackState()==Player.STATE_IDLE||player.getPlaybackState()==Player.STATE_ENDED)
                    requestRecovery(LiveHealth.Reason.SOURCE);
                monitorLive();
                if(BuildConfig.DEBUG)android.util.Log.i("NovaGrid","Returned to original player");
            });
        }catch(RuntimeException unavailable){
            playerView.setPlayer(player);monitorLive();Glass.notice(this,"Multiview unavailable on this TV");
        }
    }
    private String clock(long millis){
        return android.text.format.DateFormat.getTimeFormat(this).format(new java.util.Date(millis));
    }
    private void labelIfChanged(TextView view,String text){
        if(!text.contentEquals(view.getText()))view.setText(text);
    }
    private final RewindWindow rewind=new RewindWindow();
    private long pausedAt=-1;
    private boolean storageFallback;
    private TextView scanTitle,scanBadge;
    private long windowStart(long duration){
        long t=player.getCurrentTimeline().getWindow(player.getCurrentMediaItemIndex(),new androidx.media3.common.Timeline.Window()).windowStartTimeMs;
        if(t!=androidx.media3.common.C.TIME_UNSET)return t;
        LiveBuffer.Saved saved=recording==null?null:recording.saved();
        return saved==null?System.currentTimeMillis()-duration:saved.first;
    }
    private void markFirst(){
        if(local&&player!=null&&player.getDuration()>0&&!player.getCurrentTimeline().isEmpty())
            rewind.begin(windowStart(player.getDuration())+player.getCurrentPosition(),elapsed());
    }
    private RewindWindow.Range window(){
        if(!local||recording==null||player==null||player.getCurrentTimeline().isEmpty()||
            !player.isCurrentMediaItemSeekable())return null;
        LiveBuffer.Saved saved=recording.saved();
        if(saved==null)return null;
        long len=player.getDuration();
        return rewind.read(windowStart(len),len,player.getCurrentPosition(),saved.first,saved.end,elapsed());
    }
    private String rewindNote(){
        if(storageFallback)return "Rewind unavailable   •   Low storage";
        if(recording!=null&&pendingLive==null)return "Preparing rewind…";
        return getSharedPreferences("tv_settings",0).getInt("rewind_minutes",30)<=0?"Rewind off":"Live only";
    }
    private String rewindInfo(){
        RewindWindow.Range w=window();
        LiveBuffer.Saved saved=recording==null?null:recording.saved();
        if(w==null||saved==null)return rewindNote();
        return "Rewind   "+RewindWindow.format(w.available())+" available     •     "+(saved.bytes/1048576L)+" MB saved";
    }
    private void seekLive(long time,boolean play){
        RewindWindow.Range w=window();
        if(w==null)return;
        long at=w.clamp(time);
        if(!play&&!player.getPlayWhenReady())pausedAt=at;
        player.seekTo(w.offset(at));
        if(player.getPlaybackState()==Player.STATE_IDLE)player.prepare();
        if(play)player.play();
    }
    private void resumeLive(){
        RewindWindow.Range w=window();
        if(pendingLive!=null&&(pendingLive!=LiveHealth.Reason.WINDOW||w==null)){
            pausedLive=false;recoverLive(pendingLive);return;
        }
        if(w!=null&&pausedAt>=0&&(pausedAt<w.first||pendingLive==LiveHealth.Reason.WINDOW||
                Math.abs(w.position-pausedAt)>1200)){
            if(pausedAt<w.first)android.widget.Toast.makeText(this,"Resuming at the oldest available point",0).show();
            pendingLive=null;seekLive(pausedAt,true);
        }else player.play();
    }
    private void togglePause(){
        if(player.getPlayWhenReady())player.pause();else resumeLive();
    }
    private LinearLayout controls(LinearLayout box,PlaybackDock ui,MainActivity host,String id,TextView listing,TextView followingLabel,LinearLayout line,TextView range,TextView badge){
        TextView stamp=ui.label("",14,TvDesign.WHITE,true);
        stamp.setSingleLine();
        Models.Channel channel=host.channelById(id);
        int step=getSharedPreferences("tv_settings",0).getInt("seek_seconds",10);
        ProgrammeBar seek=new ProgrammeBar(this,step,time->seekLive(time,false));
        seek.setOnKeyListener((v,k,event)->{
            if(k!=21&&k!=22&&k!=23&&k!=66)return false;
            if(event.getAction()==1){banner.dismiss();manualMove(k==21?-1:k==22?1:0,0);}
            return true;
        });
        box.addView(seek,-1,ui.dp(25));
        LinearLayout bottom=new LinearLayout(this);bottom.setGravity(Gravity.CENTER_VERTICAL);
        bottom.addView(stamp);followingLabel.setGravity(Gravity.END|Gravity.CENTER_VERTICAL);
        bottom.addView(followingLabel,new LinearLayout.LayoutParams(0,-1,1));box.addView(bottom,-1,ui.dp(26));
        LinearLayout row=ui.tray(line);
        TextView pause=ui.pill(row,"Pause",this::togglePause);
        TextView live=ui.pill(row,"Go live",()->{
            RewindWindow.Range w=window();
            if(w!=null){pendingLive=null;seekLive(w.live,true);}
            else if(pendingLive!=null)resumeLive();
        });
        android.app.Dialog current=banner;
        Runnable refresh=new Runnable(){public void run(){
            if(player==null||!current.isShowing())return;
            RewindWindow.Range w=window();
            boolean paused=!player.getPlayWhenReady(),expired=paused&&w!=null&&pausedAt>=0&&pausedAt<w.first;
            long now=System.currentTimeMillis(),cursor=w==null?now:paused&&pausedAt>=0?w.clamp(pausedAt):w.position;
            Models.Programme show=host.programmeAt(channel,cursor);
            Models.Programme following=show==null?null:host.programmeAt(channel,show.end);
            labelIfChanged(listing,show==null?channelName:show.title);
            labelIfChanged(range,show==null?"":clock(show.start)+" – "+clock(show.end));
            range.setVisibility(show==null?View.GONE:View.VISIBLE);
            labelIfChanged(followingLabel,following==null?"":("Up next    "+clock(following.start)+"   •   "+following.title));
            followingLabel.setVisibility(following==null?View.GONE:View.VISIBLE);
            seek.setEnabled(w!=null);seek.setVisibility(w!=null||show!=null?View.VISIBLE:View.GONE);
            if(w==null&&!paused&&(pause.hasFocus()||live.hasFocus()||seek.hasFocus()))row.getChildAt(2).requestFocus();
            pause.setVisibility(w!=null||paused?View.VISIBLE:View.GONE);
            live.setVisibility(w!=null?View.VISIBLE:View.GONE);
            labelIfChanged(pause,paused?"Resume":"Pause");
            String mode=paused?"PAUSED":w!=null&&w.lag(cursor)>1250?"REPLAY":"LIVE";
            String tag="   "+mode+"   ";
            if(!tag.contentEquals(badge.getText())){
                badge.setText(tag);
                if(BuildConfig.DEBUG)badge.postDelayed(()->{
                    if(badge.isShown()&&tag.contentEquals(badge.getText())&&badge.getLayout()!=null&&badge.getLineCount()==1&&
                       badge.getLayout().getEllipsisCount(0)==0&&badge.getPaint().measureText(tag)<=badge.getWidth())
                        android.util.Log.i("StreamNovaProbe","Badge fits "+mode);
                },150);
            }
            if(w!=null){
                long selected=seek.configure(w.first,w.live,w.first,w.live,cursor);
                String status=expired?"Oldest point":w.status(selected);
                labelIfChanged(stamp,RewindWindow.format(w.available())+" rewind    •    "+status);
            }else{
                if(show!=null)seek.configure(show.start,show.end,now,now,now);
                labelIfChanged(stamp,paused?"Resume to return to live":rewindNote());
            }
            mainHandler.postDelayed(this,500);
        }};
        current.setOnShowListener(d->{refresh.run();row.getChildAt(2).requestFocus();extendBanner();});
        current.setOnDismissListener(d->{mainHandler.removeCallbacks(refresh);mainHandler.removeCallbacks(closeBanner);liveQuality=null;});return row;
    }
    private android.app.Dialog banner;
    private final Runnable closeBanner=new Runnable(){public void run(){
        if(banner==null||!banner.isShowing()||player==null)return;
        if(player.isPlaying())banner.dismiss();else extendBanner();
    }};
    private void extendBanner(){
        mainHandler.removeCallbacks(closeBanner);mainHandler.postDelayed(closeBanner,10000);
    }
    @Override public boolean dispatchTouchEvent(android.view.MotionEvent event){
        if(panel!=null&&panel.getVisibility()==View.VISIBLE)resetFade();
        return super.dispatchTouchEvent(event);
    }
    private boolean vod(){return getIntent().getBooleanExtra("vod",false);}
    private void tune(Models.Channel ch){
        if(ch==null||ch.id.equals(getIntent().getStringExtra("channel_id")))return;
        MainActivity host=MainActivity.playerHost.get();
        if(host==null||host.isDestroyed()||player==null)return;
        switchInPlace(host,ch,false);
    }
    private void switchInPlace(MainActivity host,Models.Channel ch,boolean preview){
        saveHealth();cancelBack();
        if(banner!=null)banner.dismiss();
        host.selectRecent(ch);host.remember(ch.id);
        stopRecording();player.stop();player.clearMediaItems();
        setIntent(host.liveIntent(ch).putExtra("guide_preview",preview));
        channelName=ch.display;if(scanTitle!=null)scanTitle.setText(channelName);
        playerView.setContentDescription((preview?"Live preview • ":"Live TV • ")+channelName);
        tools.resetLive();
        loadOptions();playOption();
    }
    private void guide(MainActivity host) {
        showGuide(host);
    }

    private void toggleLiveMenu(){
        if(liveMenu!=null){
            NavigationRail menu=liveMenu;
            liveMenu=null;
            menu.exit();
            root.removeView(menu);
            return;
        }
        if(miniGuide==null)return;
        View selected=miniGuide.root.findFocus();
        liveMenu=new NavigationRail(this,miniGuide.root,MainActivity.sections,MainActivity.LIVE_INDEX,index->{
            if(index==MainActivity.LIVE_INDEX){toggleLiveMenu();return;}
            miniGuide.savePosition();
            setResult(RESULT_OK,new android.content.Intent().putExtra("section",index));
            finish();
        });
        liveMenu.track(null,selected);
        Glass.insetRail(root,liveMenu,54);
        liveMenu.active.requestFocusFromTouch();
    }

    private void showGuide(MainActivity host) {
        if (miniGuide!=null || isFinishing()) return;
        getIntent().putExtra("guide_preview",true);
        TvDesign ui=new TvDesign(this);
        String current=getIntent().getStringExtra("channel_id");
        miniGuide=host.makeGrid(this,current,ch->{
            if(ch.id.equals(getIntent().getStringExtra("channel_id"))){fullScreen();return;}
            switchInPlace(host,ch,true);
        },this::fullScreen);
        // Keep the same player, video surface and rewind session while browsing.
        root.addView(miniGuide.root,0,new FrameLayout.LayoutParams(-1,-1));
        FrameLayout.LayoutParams panel=new FrameLayout.LayoutParams(ui.dp(308),ui.dp(173));
        panel.gravity=Gravity.TOP|Gravity.RIGHT;panel.setMargins(0,ui.dp(8),ui.dp(17),0);
        playerView.setLayoutParams(panel);
        playerView.setDescendantFocusability(android.view.ViewGroup.FOCUS_BLOCK_DESCENDANTS);
        playerView.setFocusable(false);
        playerView.setContentDescription("Live preview • "+channelName);
        if(BuildConfig.DEBUG)GuideFixture.probe(miniGuide.root);
    }

    private void fullScreen() {
        if (miniGuide==null) return;
        if(liveMenu!=null)toggleLiveMenu();
        miniGuide.cancelSave();
        getIntent().removeExtra("guide_preview");
        root.removeView(miniGuide.root);
        miniGuide=null;
        playerView.setLayoutParams(new FrameLayout.LayoutParams(-1,-1));
        playerView.setContentDescription(null);
        playerView.setDescendantFocusability(android.view.ViewGroup.FOCUS_AFTER_DESCENDANTS);
        playerView.setFocusable(true);
        playerView.requestFocus();
    }

    private void switchRecent(MainActivity host,Models.Channel channel) {
        tune(channel);
    }

    void recent() {
        MainActivity host=MainActivity.playerHost.get();
        if(host==null)return;
        java.util.List<Models.Channel> list=host.recentChannels(getIntent().getStringExtra("channel_id"));
        if(list.isEmpty()){
            android.widget.Toast.makeText(this,"No previous channels",android.widget.Toast.LENGTH_SHORT).show();
            return;
        }
        android.app.Dialog dialog=new android.app.Dialog(this);
        dialog.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE);
        TvDesign ui=new TvDesign(this);
        LinearLayout column=ui.column();
        column.setPadding(ui.dp(20),ui.dp(14),ui.dp(20),ui.dp(16));
        column.setBackground(Glass.surface(this,0xf32c222b,0xfa0b090e,Glass.RIM,20));
        column.addView(ui.label("Recently watched",20,TvDesign.WHITE,true));
        android.widget.HorizontalScrollView scroll=new android.widget.HorizontalScrollView(this);
        LinearLayout row=new LinearLayout(this);
        scroll.addView(row);
        column.addView(scroll,-1,ui.dp(134));
        for(Models.Channel ch:list){
            LinearLayout card=ui.column();
            ui.focus(card,TvDesign.TILE);
            card.setGravity(Gravity.CENTER);
            android.widget.ImageView logo=new android.widget.ImageView(this);
            card.addView(logo,ui.dp(100),ui.dp(48));
            ChannelArt.load(ch.logo,logo);
            TextView name=ui.label(ch.display,15,TvDesign.WHITE,true);
            name.setMaxLines(2);name.setGravity(Gravity.CENTER);
            card.addView(name);
            card.setOnClickListener(v->{dialog.dismiss();switchRecent(host,ch);});
            Models.Programme current=host.programmeAt(ch,System.currentTimeMillis());
            TextView show=ui.label(current==null?"Live TV":current.title,12,TvDesign.MIST,false);
            show.setSingleLine();show.setGravity(Gravity.CENTER);show.setPadding(ui.dp(9),0,ui.dp(9),0);
            card.addView(show,-1,ui.dp(23));
            ui.item(row,card,175,128);
        }
        dialog.setContentView(column);
        dialog.show();
        dialog.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
        dialog.getWindow().setLayout(getResources().getDisplayMetrics().widthPixels-ui.dp(54),-2);
        dialog.getWindow().setGravity(Gravity.BOTTOM);dialog.getWindow().getAttributes().y=ui.dp(23);
        row.getChildAt(0).requestFocus();
        if(BuildConfig.DEBUG)GuideFixture.probe(column);
    }
    private void banner(MainActivity host){
        String id=getIntent().getStringExtra("channel_id");
        PlaybackDock ui=new PlaybackDock(this);
        banner=new android.app.Dialog(this){
            @Override public boolean dispatchTouchEvent(android.view.MotionEvent event){
                extendBanner();return super.dispatchTouchEvent(event);
            }
            @Override public boolean dispatchKeyEvent(android.view.KeyEvent event){
                extendBanner();return mediaKey(event)||super.dispatchKeyEvent(event);
            }
        };banner.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE);
        LinearLayout box=ui.column();ui.backdrop(box);
        LinearLayout top=ui.flag(box,"LIVE",host.programmeAt(host.channelById(id),System.currentTimeMillis())==null?"":channelName);
        liveQuality=qualityBadge(ui);top.addView(liveQuality,2);showQuality(liveQuality,true);
        LinearLayout copy=ui.column();
        TextView listing=ui.label(channelName,29,TvDesign.WHITE,true);listing.setSingleLine();copy.addView(listing);
        TextView range=ui.label("",14,TvDesign.MIST,false);copy.addView(range);
        LinearLayout line=ui.split(box,copy);
        TextView following=ui.label("",14,TvDesign.MIST,false);following.setSingleLine();
        LinearLayout row=controls(box,ui,host,id,listing,following,line,range,(TextView)top.getChildAt(0));
        TextView open=ui.pill(row,"Guide",()->{banner.dismiss();guide(host);});
        ui.pill(row,"Audio",()->{banner.dismiss();tools.languages();});
        ui.pill(row,"Recent",this::recentFromBanner);
        if(host.broadcasts(id).size()>1)ui.pill(row,"Feeds",()->{banner.dismiss();pickBroadcast(host,id);});
        ui.pill(row,"Stats",()->{banner.dismiss();showHealth();});
        ui.pill(row,"More",()->{
            banner.dismiss();
            Models.Programme programme=host.programmeAt(host.channelById(id),System.currentTimeMillis());
            ArrayList<String> items=new ArrayList<>(java.util.Arrays.asList("Recent channels","Multiview",host.favouriteLabel(id),"Picture size","Audio & subtitles"));
            if(programme!=null&&!android.text.TextUtils.isEmpty(programme.description))items.add("Programme info");
            new android.app.AlertDialog.Builder(this).setTitle(channelName).setItems(items.toArray(new String[0]),(dialog,i)->{
                switch(i){
                    case 0: recent();break;
                    case 1: enterMulti(host);break;
                    case 2: host.toggleFavourite(id);break;
                    case 3: tools.aspect();break;
                    case 4: tools.languages();break;
                    case 5: new android.app.AlertDialog.Builder(this).setTitle(programme.title).setMessage(programme.description).setPositiveButton("Done",null).show();break;
                }
            }).show();
        });
        banner.setContentView(box);banner.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
        banner.getWindow().setGravity(Gravity.BOTTOM);banner.getWindow().setLayout(-1,-2);banner.getWindow().clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        banner.show();banner.getWindow().setLayout(-1,-2);open.requestFocus();Glass.entrance(box);
        if(BuildConfig.DEBUG)GuideFixture.probe(box);
        if(BuildConfig.DEBUG)open.post(()->{if(open.isShown())android.util.Log.i("NovaRender","Live dock visible");});
    }
    private void recentFromBanner(){banner.dismiss();recent();}
    private PlaybackTools tools;
    private LinearLayout panel,actions;
    private TextView positionLabel,pauseAction;
    private android.widget.SeekBar timeline;
    private SeekSession pending;
    private long anchor;
    private boolean resumeOnCancel;
    private final Runnable fade=()->{if(!scrubbing&&hasWindowFocus())hidePanel();};
    private void resetFade(){
        mainHandler.removeCallbacks(fade);
        if(!scrubbing)mainHandler.postDelayed(fade,6500);
    }
    private void buildPanel(){
        PlaybackDock ui=new PlaybackDock(this);
        panel=ui.column();panel.setVisibility(View.GONE);ui.backdrop(panel);
        String episode=getIntent().getStringExtra("watch_episode");
        boolean series=episode!=null&&!episode.isEmpty();
        LinearLayout top=ui.flag(panel,!vod()?"LIVE":series?"SERIES":"MOVIE",series?episode:"");
        TextView title=ui.label(channelName,31,TvDesign.WHITE,true);
        scanTitle=title;scanBadge=(TextView)top.getChildAt(0);
        title.setSingleLine();title.setPadding(0,0,ui.dp(12),0);
        LinearLayout head=ui.split(panel,title);
        vodQuality=qualityBadge(ui);top.addView(vodQuality,2);showQuality(vodQuality,true);
        positionLabel=ui.label("",14,TvDesign.WHITE,true);
        timeline=new android.widget.SeekBar(this);timeline.setMax(10000);
        timeline.setFocusable(true);timeline.setContentDescription("Playback timeline");
        android.content.res.ColorStateList red=android.content.res.ColorStateList.valueOf(0xffff274a);
        timeline.setProgressTintList(red);timeline.setThumbTintList(red);timeline.setPadding(ui.dp(9),0,ui.dp(9),0);
        timeline.setOnSeekBarChangeListener(new android.widget.SeekBar.OnSeekBarChangeListener(){
            public void onStartTrackingTouch(android.widget.SeekBar b){mainHandler.removeCallbacks(fade);}
            public void onStopTrackingTouch(android.widget.SeekBar b){resetFade();}
            public void onProgressChanged(android.widget.SeekBar b,int p,boolean user){
                if(user&&player!=null&&player.getDuration()>0&&!scrubbing&&vod())player.seekTo(player.getDuration()*p/10000);
            }
        });
        timeline.setOnFocusChangeListener((v,on)->{timeline.setThumbTintList(on?android.content.res.ColorStateList.valueOf(0xffffffff):red);
            if(on)ui.hint.setText(scrubbing?"":"Seek");});
        panel.addView(timeline,-1,ui.dp(26));
        LinearLayout footer=new LinearLayout(this);footer.setGravity(Gravity.CENTER_VERTICAL);
        footer.addView(positionLabel,new LinearLayout.LayoutParams(0,-1,1));
        ui.hint=ui.label("",14,TvDesign.MIST,true);footer.addView(ui.hint);panel.addView(footer,-1,ui.dp(26));
        actions=ui.tray(head);
        pauseAction=ui.action("Pause",()->{if(player.getPlayWhenReady())player.pause();else player.play();refreshPanel();});
        ui.item(actions,pauseAction,88,40);
        pauseAction.setOnFocusChangeListener((v,on)->{if(on)ui.hint.setText(pauseAction.getText());});
        pauseAction.addTextChangedListener(new android.text.TextWatcher(){
            public void beforeTextChanged(CharSequence t,int a,int b,int c){}
            public void onTextChanged(CharSequence t,int a,int b,int c){pauseAction.setContentDescription(t);if(pauseAction.hasFocus())ui.hint.setText(t);}
            public void afterTextChanged(android.text.Editable t){}
        });
        ui.item(actions,ui.action("◀◀",()->scan(-1)),55,40);
        ui.item(actions,ui.action("▶▶",()->scan(1)),55,40);
        ui.item(actions,ui.action("Audio & subtitles",tools::languages),151,40);
        MainActivity host=MainActivity.playerHost.get();
        if(episode!=null&&!episode.isEmpty()&&host!=null&&host.library!=null)
            ui.item(actions,ui.action("Episodes",()->{if(host.library!=null)host.library.chooseEpisode(this);}),95,40);
        if(getIntent().hasExtra("recap_end")){
            recapAction=ui.action("Skip recap",this::skipRecap);ui.item(actions,recapAction,121,40);
            recapChip=new TvDesign(this).primary("Skip recap",this::skipRecap);
            FrameLayout.LayoutParams pos=new FrameLayout.LayoutParams(ui.dp(132),ui.dp(44),Gravity.BOTTOM|Gravity.END);
            pos.setMargins(0,0,ui.dp(26),ui.dp(32));root.addView(recapChip,pos);updateRecap();
        }
        if(getIntent().hasExtra("next_episode")){
            ui.item(actions,ui.action("Next episode",this::nextEpisode),122,40);
            nextChip=new TvDesign(this).primary("Next episode   ▶",this::nextEpisode);
            FrameLayout.LayoutParams chip=new FrameLayout.LayoutParams(ui.dp(158),ui.dp(44),Gravity.BOTTOM|Gravity.END);
            chip.setMargins(0,0,ui.dp(26),ui.dp(32));
            nextChip.setVisibility(View.GONE);root.addView(nextChip,chip);
        }
        ui.item(actions,ui.action("Speed",tools::speed),78,40);
        ui.item(actions,ui.action("Picture size",tools::aspect),112,40);
        FrameLayout.LayoutParams dock=new FrameLayout.LayoutParams(-1,-2,Gravity.BOTTOM);
        root.addView(panel,dock);
    }
    private String durationText(long time){
        long sec=Math.max(0,time)/1000;
        return String.format(Locale.ROOT,"%d:%02d:%02d",sec/3600,sec/60%60,sec%60);
    }
    private final Runnable pulse=new Runnable(){public void run(){
        if(player==null||panel.getVisibility()!=View.VISIBLE)return;
        refreshPanel();mainHandler.postDelayed(this,scrubbing?150:500);
    }};
    private void showPanel(){
        if(nextChip!=null)nextChip.setVisibility(View.GONE);
        boolean entering=panel.getVisibility()!=View.VISIBLE;panel.setVisibility(View.VISIBLE);if(entering)Glass.entrance(panel);updateRecap();
        ((View)actions.getParent()).setVisibility(scrubbing?View.GONE:View.VISIBLE);
        if(!scrubbing)pauseAction.requestFocus();else timeline.requestFocus();
        mainHandler.removeCallbacks(pulse);pulse.run();resetFade();
    }
    private void hidePanel(){
        mainHandler.removeCallbacks(pulse);mainHandler.removeCallbacks(fade);
        if(panel!=null)panel.setVisibility(View.GONE);updateRecap();
    }
    private void refreshPanel(){
        long len=Math.max(0,player.getDuration()),pos;
        String time;
        if(vod()){
            pos=scrubbing?pending.at(elapsed()-anchor,0,len):player.getCurrentPosition();
            time=durationText(pos)+"   /   "+durationText(len)+"     −"+durationText(len-pos);
        }else{
            RewindWindow.Range w=window();
            if(w==null){
                labelIfChanged(positionLabel,"Rewind unavailable    •    OK to resume    •    Back to cancel");
                return;
            }
            long selected=scrubbing?pending.at(elapsed()-anchor,w.first,w.live):w.position;
            len=w.available();pos=selected-w.first;
            time=clock(selected)+"    •    "+w.status(selected)+"    •    "+RewindWindow.format(len)+" available";
            labelIfChanged(scanBadge,"   REWIND   ");
        }
        if(!timeline.isPressed())timeline.setProgress(len==0?0:(int)(10000L*pos/len));
        labelIfChanged(positionLabel,scrubbing?(pending.rate==0?(vod()?"Manual   •   ":""):(pending.direction<0?"◀◀  ":"▶▶  ")+pending.speed()+"×     ")+time+"      OK to play   •   Back to cancel":time);
        labelIfChanged(pauseAction,player.getPlayWhenReady()?"Pause":"Play");
    }
    private void manualMove(int sign,int repeats){move(sign,repeats,false);}
    private void scan(int sign){move(sign,0,true);}
    private void move(int sign,int repeats,boolean continuous){
        long len=player.getDuration();
        RewindWindow.Range w=vod()?null:window();
        if(len<=0||player.getCurrentTimeline().isEmpty()||!player.isCurrentMediaItemSeekable()||(!vod()&&w==null)){
            if(repeats==0&&!scrubbing)android.widget.Toast.makeText(this,vod()?"Seeking unavailable or still preparing":rewindNote(),0).show();
            return;
        }
        long low=w==null?0:w.first,high=w==null?len:w.live;
        long current=w==null?player.getCurrentPosition():w.position;
        if(!scrubbing){
            scrubbing=true;pending=new SeekSession();resumeOnCancel=player.getPlayWhenReady();
            mainHandler.removeCallbacks(finishVod);player.pause();pending.target=current;
        }else pending.target=pending.at(elapsed()-anchor,low,high);
        long step=getSharedPreferences("tv_settings",0).getInt("seek_seconds",10)*1000L;
        if(continuous)pending.press(sign,pending.target,pending.rate==0?step:0,low,high);
        else pending.move(sign,repeats,step,low,high);
        anchor=elapsed();showPanel();
        if(BuildConfig.DEBUG&&!vod())android.util.Log.i("RewindCheck","seek lag="+(high-pending.target));
    }
    private void endScan(boolean accept){
        long len=player.getDuration();
        boolean play=accept||resumeOnCancel;
        SeekSession choice=pending;
        scrubbing=false;pending=null;hidePanel();
        if(vod()){
            if(accept&&len>0)player.seekTo(Math.min(choice.at(elapsed()-anchor,0,len),len-1));
            if(play)player.play();
        }else{
            RewindWindow.Range w=window();
            if(accept&&w!=null&&pendingLive==null)seekLive(choice.at(elapsed()-anchor,w.first,w.live),true);
            else if(play)resumeLive();
            if(BuildConfig.DEBUG)android.util.Log.i("RewindCheck",accept?"seek accepted":"seek cancelled");
        }
        completeIfReady();
    }
    private boolean premiumKey(android.view.KeyEvent event){
        int k=event.getKeyCode();
        boolean ok=k==23||k==66||k==160,back=k==4;
        boolean dir=k==21||k==22||k==89||k==90;
        boolean down=event.getAction()==0,first=down&&event.getRepeatCount()==0;
        boolean visible=panel.getVisibility()==View.VISIBLE;
        if(!vod()&&(k==21||k==22)&&(!scrubbing||pending.rate==0)){
            if(down&&event.getRepeatCount()%2==0)manualMove(k==21?-1:1,event.getRepeatCount());
            return true;
        }
        if(dir&&visible&&((scrubbing&&pending.rate==0)||(!scrubbing&&timeline.hasFocus()))){
            if(down&&event.getRepeatCount()%2==0)manualMove(k==21||k==89?-1:1,event.getRepeatCount());
            return true;
        }
        if(scrubbing&&k==19){if(first)manualMove(0,0);return true;}
        if(dir&&(scrubbing||!visible||k==89||k==90)){
            if(first)scan(k==21||k==89?-1:1);return true;
        }
        if(scrubbing){
            if(!down&&(ok||back||k==85||k==126))endScan(!back);
            return true;
        }
        if(!vod())return false;
        if(visible){
            resetFade();
            if(back){if(!down)hidePanel();return true;}
            if(k==20&&!timeline.hasFocus()){if(first)timeline.requestFocus();return true;}
            if(k==19&&timeline.hasFocus()){if(first)pauseAction.requestFocus();return true;}
            if(timeline.hasFocus()&&ok){if(!down)manualMove(0,0);return true;}
        }else if(ok||k==19||k==20){
            if(!down)showPanel();return true;
        }
        return false;
    }

    @Override public boolean dispatchKeyEvent(android.view.KeyEvent event){
        if(mediaKey(event))return true;
        int key=event.getKeyCode();MainActivity host=MainActivity.playerHost.get();
        if(miniGuide!=null){
            if(key==KeyEvent.KEYCODE_BACK||liveMenu!=null&&key==KeyEvent.KEYCODE_DPAD_RIGHT){
                if(event.getAction()==KeyEvent.ACTION_UP)toggleLiveMenu();
                return true;
            }
            return super.dispatchKeyEvent(event);
        }
        if(key!=android.view.KeyEvent.KEYCODE_BACK && waitingForBack)cancelBack();
        if(exhausted&&(key==23||key==66||key==160)){
            if(event.getAction()==KeyEvent.ACTION_UP)liveChoices(host);return true;
        }
        if(recapChip!=null&&recapChip.isShown()&&(key==23||key==66||key==160||key==4)){
            if(event.getAction()==android.view.KeyEvent.ACTION_UP){
                if(key==4){recapDismissed=true;updateRecap();}else skipRecap();
            }
            return true;
        }
        if(nextChip!=null&&nextChip.isShown()&&(key==23||key==66||key==160||key==4)){
            if(event.getAction()==android.view.KeyEvent.ACTION_UP){
                if(key==4){dismissedNext=true;nextChip.setVisibility(View.GONE);}else nextEpisode();
            }
            return true;
        }
        if(player!=null&&(playbackStarted||scrubbing)&&premiumKey(event))return true;
        if(!vod()&&host!=null){
            boolean up=key==19||key==166,down=key==20||key==167;
            boolean ok=key==23||key==66,guideKey=key==82||key==172;
            if(up||down||ok||guideKey){
                if(event.getAction()==android.view.KeyEvent.ACTION_UP){
                    if(up||down)tune(host.adjacent(getIntent().getStringExtra("channel_id"),up?1:-1));
                    else if(guideKey)guide(host);else banner(host);
                }
                return true;
            }
        }
        if(key==android.view.KeyEvent.KEYCODE_BACK && !vod()){
            if(event.getAction()==android.view.KeyEvent.ACTION_UP){
                if(host==null || !playbackStarted || getIntent().getBooleanExtra("sports_hub",false)){finish();return true;}
                if(waitingForBack){
                    cancelBack();
                    java.util.List<Models.Channel> recent=host.recentChannels(getIntent().getStringExtra("channel_id"));
                    if(recent.isEmpty())finish();else switchRecent(host,recent.get(0));
                }else{
                    waitingForBack=true;
                    mainHandler.postDelayed(delayedGuide,android.view.ViewConfiguration.getDoubleTapTimeout());
                }
            }
            return true;
        }
        return super.dispatchKeyEvent(event);
    }
    private TeamAlerts teamAlerts;
    @Override protected void onResume(){
        super.onResume();foreground=true;
        if(health!=null){health.resetProgress(elapsed());monitorLive();}
        if(teamAlerts==null)teamAlerts=new TeamAlerts(this);teamAlerts.start();startSession();
        GuideReminders.resume();
        if(nextPrompt!=null&&runCountdown)mainHandler.postDelayed(countdown,250);
    }
    @Override protected void onPause(){
        foreground=false;mainHandler.removeCallbacks(heartbeat);
        if(teamAlerts!=null)teamAlerts.stop();
        cancelBack();
        if(miniGuide!=null)miniGuide.savePosition();
        mainHandler.removeCallbacks(countdown);
        GuideReminders.pause();
        super.onPause();
    }
    @Override protected void onRestart(){super.onRestart();if(player==null)recreate();}

    @Override protected void onStop(){
        stopping=true;
        if(mediaSession!=null){mediaSession.setActive(false);mediaSession.release();mediaSession=null;}
        mainHandler.removeCallbacks(finishVod);
        if(nextPrompt!=null){
            stopCountdown();nextPrompt.dismiss();nextPrompt=null;
            if(ended&&!isFinishing())finish();
        }
        saveProgress();
        MainActivity previous=MainActivity.playerHost.get();
        if(history!=null&&previous!=null)previous.playbackPaused(getIntent().getStringExtra("watch_account"));
        mainHandler.removeCallbacks(checkpoint);mainHandler.removeCallbacks(recapTick);played=false;
        super.onStop();
        hidePanel();scrubbing=false;
        if(multi!=null)multi.close();
        saveHealth();pendingLive=null;stopRecording();
        mainHandler.removeCallbacks(slowBufferNotice);
        if(player!=null){
            playerView.setPlayer(null);
            player.release();
            player=null;
        }
        if(banner!=null)banner.dismiss();
        mainHandler.removeCallbacksAndMessages(null);
    }
}
