package net.streamnova.tv;

import android.app.Activity;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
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
    private PlayerView playerView;
    private LinearLayout info;
    private TextView label;
    private TextView diagnostic;
    private android.widget.Button hdButton;
    private final ArrayList<String> options=new ArrayList<>();
    private int optionIndex=0;
    private String channelName="";
    private String lastError="";
    private final Handler mainHandler=new Handler(Looper.getMainLooper());
    private boolean playbackStarted=false;
    private final Runnable slowBufferNotice=()->{
        if(player!=null && playbackStarted &&
                player.getPlaybackState()==Player.STATE_BUFFERING){
            info.setVisibility(View.VISIBLE);
            label.setText(channelName);
            diagnostic.setText(vod()?"Buffering…":"Rebuffering live TV…");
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

        FrameLayout root=new FrameLayout(this);
        root.setBackgroundColor(0xff000000);
        playerView=new PlayerView(this);
        playerView.setUseController(vod());
        playerView.setControllerAutoShow(false);
        playerView.setControllerShowTimeoutMs(2500);
        playerView.setShowBuffering(PlayerView.SHOW_BUFFERING_WHEN_PLAYING);
        root.addView(playerView,new FrameLayout.LayoutParams(-1,-1));

        info=new LinearLayout(this);
        info.setOrientation(LinearLayout.VERTICAL);
        info.setPadding(24,10,24,10);
        info.setBackgroundColor(0xdd14253c);
        label=new TextView(this);
        label.setTextColor(0xffffffff);label.setTextSize(17);
        info.addView(label,new LinearLayout.LayoutParams(-2,-2));
        diagnostic=new TextView(this);
        diagnostic.setTextColor(0xffbdcee2);
        diagnostic.setTextSize(14);
        info.addView(diagnostic,new LinearLayout.LayoutParams(-2,-2));
        hdButton=new android.widget.Button(this);hdButton.setText("Play HD version");
        hdButton.setVisibility(View.GONE);info.addView(hdButton);
        hdButton.setOnClickListener(v->{
            String url=getIntent().getStringExtra("hd_url");
            if(url==null||player==null)return;
            getIntent().removeExtra("hd_url");getIntent().putExtra("url",url);
            player.stop();options.clear();addOption(url);optionIndex=0;lastError="";
            hdButton.setVisibility(View.GONE);playOption();
        });
        FrameLayout.LayoutParams lp=new FrameLayout.LayoutParams(-2,-2,Gravity.TOP|Gravity.LEFT);
        lp.setMargins(28,20,28,0);
        root.addView(info,lp);
        setContentView(root);

        channelName=getIntent().getStringExtra("channel");
        if(channelName==null)channelName="Live TV";
        label.setText(channelName);
        // Prioritize HLS when available so the player follows the moving live
        // segment playlist rather than treating a finite TS response as a video.
        String[] candidates={
            getIntent().getStringExtra("url_hls"),
            getIntent().getStringExtra("url_ts"),
            getIntent().getStringExtra("url_alt_hls"),
            getIntent().getStringExtra("url_alt_ts"),
            getIntent().getStringExtra("url")
        };
        for(String url:candidates)if(isHls(url))addOption(url);
        for(String url:candidates)if(!isHls(url))addOption(url);
        if(options.isEmpty()){
            diagnostic.setText("No playback URL available");
            return;
        }

        DefaultLoadControl loadControl=new DefaultLoadControl.Builder()
            .setBufferDurationsMs(15000,60000,1000,2500)
            .build();
        androidx.media3.exoplayer.DefaultRenderersFactory renderers=new androidx.media3.exoplayer.DefaultRenderersFactory(this);
        renderers.setEnableDecoderFallback(vod());
        player=new ExoPlayer.Builder(this,renderers)
            .setLoadControl(loadControl)
            .build();
        playerView.setPlayer(player);
        player.addListener(new Player.Listener(){
            @Override public void onPlaybackStateChanged(int state) {
                if(state==Player.STATE_READY){
                    playbackStarted=true;
                    mainHandler.removeCallbacks(slowBufferNotice);
                    info.setVisibility(View.GONE);
                    playerView.hideController();
                }else if(state==Player.STATE_BUFFERING && playbackStarted){
                    mainHandler.removeCallbacks(slowBufferNotice);
                    mainHandler.postDelayed(slowBufferNotice,3000);
                }else if(state==Player.STATE_ENDED && playbackStarted){
                    if(vod()){finish();return;}
                    mainHandler.removeCallbacks(slowBufferNotice);
                    info.setVisibility(View.VISIBLE);
                    label.setText(channelName);
                    diagnostic.setText("The provider ended this stream. Press Back to choose another channel.");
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
    }

    private boolean isHls(String url){
        return url!=null && url.toLowerCase(Locale.US).contains(".m3u8");
    }

    private void addOption(String url){
        if(url!=null && (url.startsWith("http://")||url.startsWith("https://")) &&
            !options.contains(url))options.add(url);
    }

    private void playOption(){
        if(player==null)return;
        playbackStarted=false;
        mainHandler.removeCallbacks(slowBufferNotice);
        String url=options.get(optionIndex);
        info.setVisibility(View.VISIBLE);
        label.setText(channelName);
        diagnostic.setText((vod()?"Opening title…":"Connecting to live TV…")+ " ("+(optionIndex+1)+"/"+options.size()+")"+
            (lastError.isEmpty()?"":" • Previous: "+lastError));
        MediaItem.Builder builder=new MediaItem.Builder().setUri(url);
        if(isHls(url))builder.setMimeType(MimeTypes.APPLICATION_M3U8);
        player.setMediaItem(builder.build());
        player.prepare();
        player.play();
    }

    private android.app.Dialog banner;
    private boolean vod(){return getIntent().getBooleanExtra("vod",false);}
    private void tune(Models.Channel ch){
        if(ch==null||ch.id.equals(getIntent().getStringExtra("channel_id")))return;
        if(player!=null)player.stop();
        setResult(RESULT_OK,new android.content.Intent().putExtra("tune",ch.id));finish();
    }
    private void guide(MainActivity host){
        android.app.Dialog dialog=new android.app.Dialog(this,android.R.style.Theme_Material_NoActionBar_Fullscreen);
        PreviewGuide grid=host.makeGrid(this,getIntent().getStringExtra("channel_id"),ch->{dialog.dismiss();tune(ch);},dialog::dismiss);
        dialog.setContentView(grid.root);dialog.show();
    }
    private void banner(MainActivity host){
        String id=getIntent().getStringExtra("channel_id");
        TvDesign ui=new TvDesign(this);
        banner=new android.app.Dialog(this);banner.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE);
        LinearLayout box=ui.column();box.setPadding(ui.dp(32),ui.dp(12),ui.dp(32),ui.dp(14));box.setBackgroundColor(0xef131317);
        android.widget.TextClock clock=new android.widget.TextClock(this);
        clock.setFormat12Hour("'LIVE   •   'h:mm a");clock.setFormat24Hour("'LIVE   •   'HH:mm");
        clock.setTextColor(TvDesign.WHITE);box.addView(clock);
        box.addView(ui.label(channelName,22,TvDesign.WHITE,true));
        box.addView(ui.label(host.schedule(id),16,TvDesign.MIST,false));
        LinearLayout row=new LinearLayout(this);box.addView(row);
        TextView open=ui.action("TV guide",()->{banner.dismiss();guide(host);});ui.item(row,open,120,41);
        if(host.broadcasts(id).size()>1)ui.item(row,ui.action("Change broadcast",()->{
            banner.dismiss();java.util.List<Models.Channel> feeds=host.broadcasts(id);
            String[] names=new String[feeds.size()];for(int i=0;i<names.length;i++)names[i]=feeds.get(i).name;
            new android.app.AlertDialog.Builder(this).setTitle("Choose broadcast").setItems(names,(d,i)->tune(feeds.get(i))).show();
        }),180,41);
        banner.setContentView(box);banner.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
        banner.getWindow().setGravity(Gravity.BOTTOM);banner.getWindow().setLayout(-1,-2);banner.show();open.requestFocus();
    }
    @Override public boolean dispatchKeyEvent(android.view.KeyEvent event){
        int key=event.getKeyCode();MainActivity host=MainActivity.playerHost.get();
        if(!vod()&&host!=null){
            boolean up=key==19||key==166,down=key==20||key==167;
            boolean ok=key==23||key==66,guideKey=key==82||key==172;
            if(up||down||ok||guideKey||key==21||key==22){
                if(event.getAction()==android.view.KeyEvent.ACTION_UP){
                    if(up||down)tune(host.adjacent(getIntent().getStringExtra("channel_id"),up?1:-1));
                    else if(guideKey)guide(host);else banner(host);
                }
                return true;
            }
        }
        if(key==android.view.KeyEvent.KEYCODE_BACK && !vod()){
            if(event.getAction()==android.view.KeyEvent.ACTION_UP)finish();
            return true;
        }
        return super.dispatchKeyEvent(event);
    }
    @Override protected void onRestart(){super.onRestart();if(player==null)recreate();}

    @Override protected void onStop(){
        super.onStop();
        mainHandler.removeCallbacks(slowBufferNotice);
        if(player!=null){
            player.release();
            player=null;
        }
    }
}
