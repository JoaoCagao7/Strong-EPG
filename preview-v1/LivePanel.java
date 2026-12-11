package net.streamnova.tv;

import android.content.Intent;
import android.view.*;
import android.widget.*;
import androidx.media3.common.*;
import androidx.media3.exoplayer.*;
import androidx.media3.ui.PlayerView;

/** A single user-tuned preview. Browsing and binding rows never open a stream. */
final class LivePanel extends TvDesign {
    private final MainActivity host;
    private final GuideRepository guide;
    final LinearLayout root;
    private final TextView title,station,following,note,full,multi,onAir;
    private final ImageView art;
    private final ProgressBar progress;
    private final PlayerView surface;
    private Models.Channel shown,tuned;
    private ExoPlayer player;
    private MultiView grid;
    private final Runnable tick=new Runnable(){
        public void run(){
            if(root.isAttachedToWindow()&&host.inForeground()){refresh();root.postDelayed(this,30000);}
        }
    };
    LivePanel(MainActivity host,GuideRepository guide,int width){
        super(host);this.host=host;this.guide=guide;
        root=column();root.setPadding(dp(16),dp(8),0,0);
        root.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener(){
            public void onViewAttachedToWindow(View v){v.post(tick);}
            public void onViewDetachedFromWindow(View v){close();}
        });
        FrameLayout frame=new FrameLayout(host);
        root.addView(frame,-1,dp(Math.max(145,(width-16)*9/16)));frame.setBackgroundColor(TILE);
        art=new ImageView(host);art.setScaleType(ImageView.ScaleType.FIT_CENTER);art.setPadding(dp(20),dp(20),dp(20),dp(38));
        frame.addView(art,-1,-1);
        surface=new PlayerView(host);surface.setUseController(false);surface.setFocusable(false);
        surface.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
        surface.setVisibility(View.GONE);frame.addView(surface,-1,-1);
        note=label("Select a channel to preview",14,WHITE,true);note.setGravity(Gravity.CENTER);
        note.setBackgroundColor(0xbb08080a);frame.addView(note,new FrameLayout.LayoutParams(-1,dp(32),Gravity.BOTTOM));
        onAir=label("LIVE",12,WHITE,true);onAir.setGravity(Gravity.CENTER);
        onAir.setBackground(shape(0xffdf1632,0));onAir.setVisibility(View.GONE);
        FrameLayout.LayoutParams badge=new FrameLayout.LayoutParams(dp(48),dp(22),Gravity.TOP|Gravity.START);
        badge.setMargins(dp(10),dp(10),0,0);frame.addView(onAir,badge);
        title=label("",22,WHITE,true);title.setSingleLine();root.addView(title,-1,dp(39));
        station=label("",14,MIST,false);station.setSingleLine();root.addView(station,-1,dp(25));
        progress=(ProgressBar)meter(0);root.addView(progress,-1,dp(6));
        following=label("",14,MIST,false);following.setSingleLine();root.addView(following,-1,dp(37));
        LinearLayout buttons=new LinearLayout(host);buttons.setGravity(Gravity.CENTER);root.addView(buttons,-1,dp(42));
        full=action("Full screen",()->{if(shown!=null)host.openLive(shown);});
        multi=action("Multiview",()->{
            if(shown==null||grid!=null)return;
            release();grid=new MultiView(host,host,shown,()->{grid=null;if(host.hasWindowFocus())resume();else root.post(this::resume);});
        });
        item(buttons,full,130,36);item(buttons,multi,130,36);highlight(null);
    }
    void highlight(Models.Channel channel){
        if(tuned!=null)return;
        shown=channel;art.setImageDrawable(null);ChannelArt.load(channel==null?null:channel.logo,art);
        full.setEnabled(channel!=null);multi.setEnabled(channel!=null);
        describe();
    }
    void refresh(){host.updateVisibleChannels();describe();}
    // Follow full-screen channel changes only when the viewer already opened a preview.
    void followPlayback(String id){
        if(tuned==null||id.equals(tuned.id))return;
        Models.Channel latest=host.channelById(id);
        if(latest==null)return;
        tuned=null;highlight(latest);tuned=latest;
    }
    private void describe(){
        if(shown==null){title.setText("Choose a channel");station.setText("");following.setText("");progress.setProgress(0);return;}
        long now=System.currentTimeMillis();Models.Programme p=host.programmeAt(shown,now);
        title.setText(p==null?shown.display:p.title);
        java.text.DateFormat fmt=android.text.format.DateFormat.getTimeFormat(host);
        station.setText(p==null?guide.nowText(shown):shown.display+"    •    "+fmt.format(new java.util.Date(p.start))+" – "+fmt.format(new java.util.Date(p.end)));
        progress.setProgress(p==null?0:(int)(100*(now-p.start)/Math.max(1,p.end-p.start)));
        String next=guide.nextText(shown);following.setText(next.isEmpty()?"":("Up next    "+next));
    }
    void select(Models.Channel channel){
        if(tuned!=null&&tuned.id.equals(channel.id)&&player!=null){host.openLive(channel);return;}
        tuned=null;highlight(channel);tuned=channel;
        if(player!=null){
            if(listener!=null)player.removeListener(listener);
            player.stop();onAir.setVisibility(View.GONE);surface.setContentDescription(null);
            startPreview(player);
        }else resume();
    }
    void resume(){
        if(!root.isAttachedToWindow()||!host.inForeground())return;
        refresh();root.removeCallbacks(tick);root.postDelayed(tick,30000);
        if(tuned==null||player!=null||grid!=null)return;
        ExoPlayer current=new ExoPlayer.Builder(host,new DefaultRenderersFactory(host).setEnableDecoderFallback(true))
            .setMediaSourceFactory(ProviderMedia.sources(host))
            .setLoadControl(new DefaultLoadControl.Builder().setBufferDurationsMs(6000,18000,550,2400).setTargetBufferBytes(16*1024*1024).build()).build();
        player=current;surface.setPlayer(player);surface.setVisibility(View.VISIBLE);
        startPreview(current);
    }
    private Player.Listener listener;
    private void startPreview(ExoPlayer current){
        Intent source=host.liveIntent(tuned);
        String[] urls={source.getStringExtra("url_ts"),source.getStringExtra("url_hls"),source.getStringExtra("url_alt_ts"),source.getStringExtra("url_alt_hls")};
        note.setText("Opening preview…");note.setVisibility(View.VISIBLE);
        listener=new Player.Listener(){
            int index;
            public void onPlaybackStateChanged(int state){
                if(player!=current)return;
                if(state==Player.STATE_READY){
                    note.setVisibility(View.GONE);onAir.setVisibility(View.VISIBLE);
                    surface.setContentDescription("Live preview • "+tuned.display);
                }
                if(state==Player.STATE_ENDED)retry();
            }
            public void onPlayerError(PlaybackException error){if(player==current)retry();}
            private void retry(){
                onAir.setVisibility(View.GONE);note.setVisibility(View.VISIBLE);
                note.setText("Retrying preview…");
                if(++index<urls.length&&urls[index]!=null){
                    current.setMediaItem(MediaItem.fromUri(urls[index]));current.prepare();current.play();
                }else{release();tuned=null;note.setText("Preview unavailable  •  Press OK to retry");note.setVisibility(View.VISIBLE);}
            }
        };
        current.addListener(listener);
        current.setMediaItem(MediaItem.fromUri(urls[0]));current.prepare();current.play();
    }
    private void release(){
        ExoPlayer old=player;player=null;listener=null;
        surface.setPlayer(null);surface.setVisibility(View.GONE);surface.setContentDescription(null);
        onAir.setVisibility(View.GONE);if(old!=null)old.release();
    }
    void pause(){root.removeCallbacks(tick);if(grid!=null)grid.close();release();}
    void close(){tuned=null;pause();}
}
