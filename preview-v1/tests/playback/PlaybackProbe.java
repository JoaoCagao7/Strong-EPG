package net.streamnova.tv;

import android.app.*;
import android.content.*;
import android.media.session.MediaSession;
import android.os.*;
import android.view.KeyEvent;
import androidx.media3.common.*;
import androidx.media3.exoplayer.ExoPlayer;
import java.util.Arrays;
import java.util.concurrent.atomic.AtomicReference;

/** Synthetic MP4 has Danish audio first/default, English second and default Arabic text. */
public final class PlaybackProbe extends Instrumentation {
    private PlayerActivity activity;
    private ExoPlayer player;
    @Override public void onCreate(Bundle args){super.onCreate(args);start();}
    private void check(boolean pass,String reason){if(!pass)throw new AssertionError(reason);}
    private void ui(Runnable action){
        AtomicReference<Throwable> error=new AtomicReference<>();
        runOnMainSync(()->{try{action.run();}catch(Throwable t){error.set(t);}});
        if(error.get()!=null)throw new AssertionError(error.get());
    }
    private Object field(String name){
        try{
            java.lang.reflect.Field f=PlayerActivity.class.getDeclaredField(name);
            f.setAccessible(true);
            return f.get(activity);
        }catch(Exception ex){throw new AssertionError(ex);}
    }
    private void open(boolean vod,String media){
        Intent intent=new Intent(getTargetContext(),PlayerActivity.class)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            .putExtra("vod",vod).putExtra("channel","Test movie")
            .putExtra("url","http://127.0.0.1:18889/sample.mp4");
        if(vod)intent.putExtra("watch_account","test").putExtra("watch_media",media);
        activity=(PlayerActivity)startActivitySync(intent);
        boolean[] ready={false};
        for(int i=0;i<120&&!ready[0];i++){
            SystemClock.sleep(100);
            ui(()->{
                player=(ExoPlayer)field("player");
                if(player.getPlayerError()!=null)throw new AssertionError(player.getPlayerError());
                ready[0]=player.getPlaybackState()==Player.STATE_READY;
            });
        }
        check(ready[0],"Timed out preparing test movie");
    }
    private void closePlayer(){
        ui(()->activity.finish());
        waitForIdleSync();
        SystemClock.sleep(400);
    }
    private void verifyLanguages(String wanted,boolean captions){
        ui(()->{
            boolean audio=false,text=false;
            for(Tracks.Group g:player.getCurrentTracks().getGroups()){
                for(int i=0;i<g.length;i++)if(g.isTrackSelected(i)){
                    String language=g.getTrackFormat(i).language;
                    if(g.getType()==C.TRACK_TYPE_AUDIO){
                        check(language!=null&&language.startsWith(wanted),"Audio "+language+" expected "+wanted);
                        audio=true;
                    }
                    if(g.getType()==C.TRACK_TYPE_TEXT)text=true;
                }
            }
            check(audio&&text==captions,"Track selection audio="+audio+" captions="+text);
        });
    }
    private void remote(){
        ui(()->{
            check(player.getPlayWhenReady(),"Initial play");
            activity.dispatchKeyEvent(new KeyEvent(0,85));
            activity.dispatchKeyEvent(new KeyEvent(1,2,0,85,1));
            activity.dispatchKeyEvent(new KeyEvent(1,85));
            check(!player.getPlayWhenReady(),"Toggle or key repeat");
            activity.dispatchKeyEvent(new KeyEvent(0,126));
            check(player.getPlayWhenReady(),"Explicit Play");
            ((MediaSession)field("mediaSession")).getController().getTransportControls().pause();
        });
        SystemClock.sleep(450);
        ui(()->{
            check(!player.getPlayWhenReady(),"MediaSession pause");
            activity.dispatchKeyEvent(new KeyEvent(0,85));
            check(player.getPlayWhenReady(),"Toggle resume");
        });
    }
    @Override public void onStart(){
        Bundle result=new Bundle();
        try{
            check("Example".equals(SearchPad.first(Arrays.asList(null," "," Example "))),"Voice alternatives");
            check(SearchPad.first(null)==null,"Empty voice result");
            open(true,"movie");verifyLanguages("en",false);remote();closePlayer();
            open(true,"movie");verifyLanguages("en",false);closePlayer();
            getTargetContext().getSharedPreferences("watch_test",0).edit().putString("audio/movie","da").apply();
            open(true,"movie");verifyLanguages("da",false);closePlayer();
            open(true,"episode");verifyLanguages("en",false);closePlayer();
            open(false,"live");remote();closePlayer();
            result.putString("playback","passed");
            finish(Activity.RESULT_OK,result);
        }catch(Throwable t){
            android.util.Log.e("PlaybackProbe","Regression",t);
            result.putString("error",t.toString());finish(Activity.RESULT_CANCELED,result);
        }
    }
}
