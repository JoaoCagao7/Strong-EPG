package net.streamnova.tv;

import android.app.Activity;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.ArrayList;
import androidx.media3.common.MediaItem;
import androidx.media3.common.MimeTypes;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.Player;
import androidx.media3.datasource.HttpDataSource;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.ui.PlayerView;

/** Full-screen TV player with format/server fallbacks and credential-free diagnostics. */
public final class PlayerActivity extends Activity {
    private ExoPlayer player;
    private PlayerView playerView;
    private TextView label;
    private TextView diagnostic;
    private final ArrayList<String> options=new ArrayList<>();
    private int optionIndex=0;
    private String channelName="";
    private String lastError="";

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().getDecorView().setSystemUiVisibility(5894|View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN);
        FrameLayout root=new FrameLayout(this);
        root.setBackgroundColor(0xff000000);
        playerView=new PlayerView(this);
        playerView.setUseController(true);
        playerView.setControllerAutoShow(true);
        root.addView(playerView,new FrameLayout.LayoutParams(-1,-1));

        LinearLayout info=new LinearLayout(this);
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
        addOption(getIntent().getStringExtra("url_ts"));
        addOption(getIntent().getStringExtra("url_hls"));
        addOption(getIntent().getStringExtra("url_alt_ts"));
        addOption(getIntent().getStringExtra("url_alt_hls"));
        if(options.isEmpty()) addOption(getIntent().getStringExtra("url"));
        if(options.isEmpty()){
            diagnostic.setText("No playback URL available");
            return;
        }
        player=new ExoPlayer.Builder(this).build();
        playerView.setPlayer(player);
        player.addListener(new Player.Listener(){
            @Override public void onPlaybackStateChanged(int state) {
                if(state==Player.STATE_READY)
                    diagnostic.setText("Playing • "+(optionIndex+1)+"/"+options.size()+" formats tested");
            }
            @Override public void onPlayerError(PlaybackException error) {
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
                    label.setText("Unable to play "+channelName);
                    diagnostic.setText("Playback failed: "+lastError+
                        " • Tried "+options.size()+" stream formats. Press Back.");
                }
            }
        });
        playOption();
    }

    private void addOption(String url){
        if(url!=null && (url.startsWith("http://")||url.startsWith("https://")) &&
            !options.contains(url))options.add(url);
    }

    private void playOption(){
        if(player==null)return;
        String url=options.get(optionIndex);
        label.setText(channelName);
        diagnostic.setText("Connecting • stream format "+(optionIndex+1)+" of "+options.size()+
                (lastError.isEmpty()?"":" • Previous: "+lastError));
        MediaItem.Builder builder=new MediaItem.Builder().setUri(url);
        if(url.contains(".m3u8"))builder.setMimeType(MimeTypes.APPLICATION_M3U8);
        player.setMediaItem(builder.build());
        player.prepare();
        player.play();
    }

    @Override protected void onStop(){
        super.onStop();
        if(player!=null){player.release();player=null;}
    }
}
