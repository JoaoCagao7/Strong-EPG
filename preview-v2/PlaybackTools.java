package net.streamnova.tv;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.view.*;
import android.widget.*;
import androidx.media3.common.*;
import androidx.media3.exoplayer.*;
import androidx.media3.ui.*;
import java.util.ArrayList;
import java.util.Locale;

/** Controls shared by live and on-demand playback. Track IDs are scoped to the current stream. */
final class PlaybackTools extends TvDesign {
    private final Activity owner;
    private final PlayerView view;
    private final SharedPreferences prefs;
    private ExoPlayer player;
    private volatile int delayMs;
    PlaybackTools(Activity owner,PlayerView view){
        super(owner);this.owner=owner;this.view=view;
        prefs=owner.getSharedPreferences("tv_settings",0);
        int size=prefs.getInt("picture_mode",0);
        view.setResizeMode(size==1?AspectRatioFrameLayout.RESIZE_MODE_ZOOM:size==2?AspectRatioFrameLayout.RESIZE_MODE_FILL:AspectRatioFrameLayout.RESIZE_MODE_FIT);
        style();
    }
    static final String AUDIO="vod_audio_language",TEXT="vod_subtitle_language",REMEMBER="vod_remember_audio";
    static final String[] AUDIO_LABELS={"English","Stream default","Portuguese","French","Spanish"};
    static final String[] TEXT_LABELS={"Off","English","Portuguese","French","Spanish"};
    private static final String[] AUDIO_CODES={"en",null,"pt","fr","es"};
    private static final String[] TEXT_CODES={null,"en","pt","fr","es"};
    private SharedPreferences history;
    private String mediaKey;
    private boolean vod;
    private int index(String key,int count,int fallback){
        int n=prefs.getInt(key,fallback);return n<0||n>=count?fallback:n;
    }
    void resetLive(){
        delayMs=0;
        player.setTrackSelectionParameters(player.getTrackSelectionParameters().buildUpon()
            .clearOverridesOfType(C.TRACK_TYPE_AUDIO).clearOverridesOfType(C.TRACK_TYPE_TEXT)
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT,prefs.getBoolean("live_subtitles_off",true)).build());
    }
    private String preferredAudio(){
        String lang=AUDIO_CODES[index(AUDIO,AUDIO_CODES.length,0)];
        if(history!=null&&prefs.getBoolean(REMEMBER,true))
            lang=history.getString(mediaKey,lang);
        return lang;
    }
    void bind(ExoPlayer player){
        this.player=player;
        Intent intent=owner.getIntent();
        vod=intent.getBooleanExtra("vod",false);
        if(!vod){
            resetLive();
            return;
        }
        String account=intent.getStringExtra("watch_account"),media=intent.getStringExtra("watch_media");
        if(account!=null&&media!=null&&!media.isEmpty()){
            history=owner.getSharedPreferences("watch_"+account,0);
            mediaKey="audio/"+media;
        }
        // Use language preferences rather than track indices. Sources can reorder tracks
        // between episodes or have no English track at all.
        String subtitles=TEXT_CODES[index(TEXT,TEXT_CODES.length,0)];
        player.setTrackSelectionParameters(player.getTrackSelectionParameters().buildUpon()
            .setPreferredAudioLanguage(preferredAudio())
            .setPreferredTextLanguage(subtitles)
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT,subtitles==null).build());
    }
    RenderersFactory timed(DefaultRenderersFactory factory){
        return (handler,video,audio,text,metadata)->{
            Renderer[] renderers=factory.createRenderers(handler,video,audio,text,metadata);
            for(int i=0;i<renderers.length;i++){
                Renderer delegate=renderers[i];
                if(delegate.getTrackType()!=C.TRACK_TYPE_TEXT)continue;
                // Offset only subtitle presentation. Video, audio and media timestamps stay untouched.
                renderers[i]=(Renderer)java.lang.reflect.Proxy.newProxyInstance(Renderer.class.getClassLoader(),
                    new Class<?>[]{Renderer.class},(proxy,method,args)->{
                        if(method.getName().equals("render")&&args!=null&&args.length>=2&&delayMs!=0)
                            args[0]=(Long)args[0]-delayMs*1000L;
                        try{return method.invoke(delegate,args);}
                        catch(java.lang.reflect.InvocationTargetException error){throw error.getCause();}
                    });
            }
            return renderers;
        };
    }
    private void style(){
        SubtitleView sv=view.getSubtitleView();if(sv==null)return;
        int size=index("caption_size",4,1),theme=index("caption_theme",3,0);
        sv.setApplyEmbeddedStyles(false);
        sv.setFractionalTextSize(new float[]{.038f,.053f,.068f,.083f}[size]);
        sv.setStyle(new CaptionStyleCompat(theme==2?Color.YELLOW:Color.WHITE,
            theme==1?0xd9000000:Color.TRANSPARENT,Color.TRANSPARENT,
            CaptionStyleCompat.EDGE_TYPE_OUTLINE,Color.BLACK,Typeface.DEFAULT_BOLD));
    }
    private void list(String title,String[] options,int checked,java.util.function.IntConsumer choice){
        new AlertDialog.Builder(owner).setTitle(title).setSingleChoiceItems(options,checked,(d,n)->{
            d.dismiss();choice.accept(n);
        }).setNegativeButton("Back",null).show();
    }
    void languages(){
        list("Audio & subtitles",new String[]{"Audio track","Subtitles","Subtitle size","Subtitle appearance",
            "Subtitle timing   •   "+(delayMs>0?"+":"")+delayMs+" ms"},-1,i->{
            if(i<2){tracks(i==0?C.TRACK_TYPE_AUDIO:C.TRACK_TYPE_TEXT);return;}
            if(i==4){
                String[] choices=new String[41];
                for(int n=0;n<41;n++)choices[n]=n==20?"In sync":Math.abs(n-20)*250+" ms "+(n<20?"earlier":"later");
                list("Subtitle timing",choices,20+delayMs/250,n->delayMs=(n-20)*250);return;
            }
            String key=i==2?"caption_size":"caption_theme";
            list(i==2?"Subtitle size":"Subtitle appearance",i==2?new String[]{"Small","Medium","Large","Extra large"}:
                new String[]{"White outline","White on black","Yellow outline"},prefs.getInt(key,i==2?1:0),
                n->{prefs.edit().putInt(key,n).apply();style();});
        });
    }
    private void tracks(int type){
        boolean captions=type==C.TRACK_TYPE_TEXT;
        ArrayList<String> labels=new ArrayList<>();ArrayList<TrackSelectionOverride> overrides=new ArrayList<>();
        ArrayList<String> languages=new ArrayList<>();
        labels.add(captions?"Off":vod?"Use preferred audio":"Automatic");int selected=0;
        for(Tracks.Group g:player.getCurrentTracks().getGroups()){
            if(g.getType()!=type)continue;
            for(int j=0;j<g.length;j++){
                if(!g.isTrackSupported(j))continue;
                Format f=g.getTrackFormat(j);
                String name=f.language==null||"und".equals(f.language)?"":Locale.forLanguageTag(f.language).getDisplayLanguage();
                if(f.label!=null&&!f.label.equalsIgnoreCase(name))name+=(name.isEmpty()?"":" • ")+f.label;
                if(name.isEmpty())name="Track "+labels.size();
                if(!captions&&f.channelCount>0)name+="  ·  "+f.channelCount+" ch";
                if(g.isTrackSelected(j))selected=labels.size();
                languages.add(f.language);
                labels.add(name);overrides.add(new TrackSelectionOverride(g.getMediaTrackGroup(),j));
            }
        }
        if(overrides.isEmpty()){
            new AlertDialog.Builder(owner).setTitle(captions?"No subtitles available":"No audio tracks available")
                .setMessage("This stream has no supported "+(captions?"subtitle":"audio")+" tracks.").setPositiveButton("Close",null).show();return;
        }
        list(captions?"Subtitles":"Audio track",labels.toArray(new String[0]),selected,n->{
            TrackSelectionParameters.Builder b=player.getTrackSelectionParameters().buildUpon()
                .clearOverridesOfType(type).setTrackTypeDisabled(type,captions&&n==0);
            if(n>0)b.setOverrideForType(overrides.get(n-1));
            // Turning a track on for one programme must never enable it on the next.
            if(!vod&&captions&&n==0)prefs.edit().putBoolean("live_subtitles_off",true).apply();
            if(vod&&captions&&n==0)prefs.edit().putInt(TEXT,0).apply();
            if(vod&&!captions){
                String chosen=n==0?null:languages.get(n-1);
                if(history!=null){
                    SharedPreferences.Editor edit=history.edit();
                    if(chosen==null||"und".equals(chosen)||!prefs.getBoolean(REMEMBER,true))
                        edit.remove(mediaKey);
                    else edit.putString(mediaKey,chosen);
                    edit.apply();
                }
                b.setPreferredAudioLanguage(n==0?preferredAudio():chosen);
            }
            player.setTrackSelectionParameters(b.build());
        });
    }
    void aspect(){
        int[] modes={AspectRatioFrameLayout.RESIZE_MODE_FIT,AspectRatioFrameLayout.RESIZE_MODE_ZOOM,AspectRatioFrameLayout.RESIZE_MODE_FILL};
        int current=view.getResizeMode();
        list("Picture size",new String[]{"Fit • original proportions","Zoom • crop edges","Stretch to fill"},current==modes[1]?1:current==modes[2]?2:0,
            n->view.setResizeMode(modes[n]));
    }
    void speed(){
        float[] rates={.5f,.75f,1f,1.25f,1.5f,1.75f,2f};
        int selected=2;for(int i=0;i<rates.length;i++)if(player.getPlaybackParameters().speed==rates[i])selected=i;
        list("Playback speed",new String[]{"0.5×","0.75×","Normal • 1×","1.25×","1.5×","1.75×","2×"},selected,
            n->player.setPlaybackSpeed(rates[n]));
    }
}
