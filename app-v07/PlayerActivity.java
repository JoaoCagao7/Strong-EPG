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
            diagnostic.setText("Rebuffering live TV…");
        }
    };

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().getDecorView().setSystemUiVisibility(5894|View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);

        FrameLayout root=new FrameLayout(this);
        root.setBackgroundColor(0xff000000);
        playerView=new PlayerView(this);
        playerView.setUseController(true);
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
        player=new ExoPlayer.Builder(this)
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
                    mainHandler.removeCallbacks(slowBufferNotice);
                    info.setVisibility(View.VISIBLE);
                    label.setText(channelName);
                    diagnostic.setText("The provider ended this stream. Press Back to choose another channel.");
                }
            }
            @Override public void onPlayerError(PlaybackException error) {
                mainHandler.removeCallbacks(slowBufferNotice);
                lastError=error.getErrorCodeName();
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
                    diagnostic.setText("Playback failed: "+lastError+
                        " • Tried "+options.size()+" stream formats. Press Back.");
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
        diagnostic.setText("Connecting to live TV… ("+(optionIndex+1)+"/"+options.size()+")"+
            (lastError.isEmpty()?"":" • Previous: "+lastError));
        MediaItem.Builder builder=new MediaItem.Builder().setUri(url);
        if(isHls(url))builder.setMimeType(MimeTypes.APPLICATION_M3U8);
        player.setMediaItem(builder.build());
        player.prepare();
        player.play();
    }

    @Override protected void onStop(){
        super.onStop();
        mainHandler.removeCallbacks(slowBufferNotice);
        if(player!=null){
            player.release();
            player=null;
        }
    }
}
