"""Apply the private preview after the v0.9 source has been assembled."""
import shutil
import sys
from pathlib import Path

production=len(sys.argv)==3 and sys.argv[2]=="--production"
if len(sys.argv) not in (2,3) or (len(sys.argv)==3 and not production):
    raise SystemExit("apply.py PROJECT [--production]")

overlay=Path(__file__).resolve().parent
app=Path(sys.argv[1]).resolve()/"app"
src=app/"src/main/java/net/streamnova/tv"

def change(path, old, new):
    text=path.read_text()
    if text.count(old)!=1:
        raise RuntimeError(f"Unexpected source at {path.name}: {old[:65]}")
    path.write_text(text.replace(old,new))

for filename in ("ChannelArt.java","TvDesign.java","PreviewHome.java","PreviewGuide.java"):
    shutil.copy(overlay/filename,src/filename)
resources=app/"src/main/res/drawable-nodpi"
resources.mkdir(exist_ok=True)
shutil.copy(overlay/"stadium.webp",resources/"stadium.webp")
gradle=app/"build.gradle"
if not production:
    change(gradle,"applicationId 'net.streamnova.tv'","applicationId 'net.streamnova.tv.preview'")
change(gradle,"versionCode 9","versionCode 14")
change(gradle,"versionName '0.9.0'","versionName '1.0.0'" if production else "versionName '1.0.0-rc.4'")
if not production:
    change(app/"src/main/AndroidManifest.xml",'android:label="StreamNova TV"','android:label="StreamNova Preview"')
change(src/"GuideRepository.java","private List<Models.Programme> forChannel","List<Models.Programme> forChannel")
main=src/"MainActivity.java"
change(main,"    private void showHome() {",(overlay/"HomeNavigation.inc").read_text()+"\n    private void showLive() {\n        screen=Screen.LIVE; grid=null;")
change(main,"                    showHome();\n                    setStatus(updated", "                    repaintScreen();\n                    setStatus(updated")
change(main,"if(lineup!=null)renderChannels();","if(lineup!=null){\n                        if(screen==Screen.LIVE)renderChannels();\n                        else if(grid!=null)grid.render();\n                    }")
change(main,"    private void play(Models.Channel channel) {","    private void play(Models.Channel channel) {\n        remember(channel.id);\n        playerHost=new java.lang.ref.WeakReference<>(this);")
change(main,'intent.putExtra("channel",channel.name);startActivity(intent);','intent.putExtra("channel",channel.name);intent.putExtra("channel_id",channel.id);startActivityForResult(intent,PREVIEW_PLAYER);')
# The official updater points to a different package. Keep it out of this standalone preview.
if not production:
    change(main,'        actions.addView(update,new LinearLayout.LayoutParams(0,-1,1));','')
    change(main,'        sidebar.addView(updates,margins(-1,50,6));','        sidebar.addView(button("TV guide",this::showGrid),margins(-1,50,6));')
player=src/"PlayerActivity.java"
change(player,'    @Override protected void onStop(){',(overlay/"PlayerGuide.inc").read_text()+'\n    @Override protected void onStop(){')
for filename in ("LibraryPage.java","SportPage.java","DetailSheet.java"):
    shutil.copy(overlay/filename,src/filename)
shutil.copy(overlay/"ice.webp",resources/"ice.webp")
change(src/"XtreamClient.java","    interface StageListener", (overlay/"CatalogApi.inc").read_text()+"\n    interface StageListener")
change(main,"0xff0c1422, PANEL=0xff142238, BLUE=0xff2563eb","0xff0c0c0f, PANEL=0xff1d1d22, BLUE=0xff922534")
change(main,'0xff244879','0xff722734')
change(main,'TextView logo=text("STREAMNOVA  |  LIVE TV",26','TextView logo=text("Live TV",26')
change(main,'main.setPadding(dp(22),dp(15),dp(22),dp(12))','main.setPadding(dp(18),dp(2),dp(18),dp(4))')
change(main,'new LinearLayout.LayoutParams(dp(275),-1)','new LinearLayout.LayoutParams(dp(176),-1)')
change(main,'setContentView(main);renderCategories();renderChannels();','mount(main);renderCategories();renderChannels();')
change(main,'    private void showLive() {','    private TextView liveName,liveProgramme,liveNext;\n    private android.widget.ImageView liveLogo;\n    private void showLive() {')
change(main,'        main.addView(content,new LinearLayout.LayoutParams(-1,0,1));','''        TvDesign ui=new TvDesign(this);
        LinearLayout detail=vertical();detail.setGravity(Gravity.CENTER_VERTICAL);
        detail.setPadding(dp(18),dp(8),dp(10),dp(8));detail.setBackgroundColor(PANEL);
        liveLogo=new android.widget.ImageView(this);liveLogo.setScaleType(android.widget.ImageView.ScaleType.FIT_CENTER);
        detail.addView(liveLogo,-1,dp(72));
        liveName=ui.label("",20,WHITE,true);detail.addView(liveName);
        liveProgramme=ui.label("",24,WHITE,true);liveProgramme.setMaxLines(3);detail.addView(liveProgramme);
        liveNext=ui.label("",15,MUTED,false);liveNext.setMaxLines(3);detail.addView(liveNext);
        content.addView(detail,new LinearLayout.LayoutParams(dp(getResources().getConfiguration().screenWidthDp/4),-1));
        main.addView(content,new LinearLayout.LayoutParams(-1,0,1));''')
change(main,'        String heading=("ALL"','        liveSelection=selected;\n        if(!selected.isEmpty())liveDetail(selected.get(0));\n        String heading=("ALL"')
change(main,'        info.setOnClickListener(v->play(channel));','''        info.setOnFocusChangeListener((v,f)->{v.setBackground(background(f?BLUE:PANEL,8));if(f)liveDetail(channel);});
        info.setOnClickListener(v->playFrom(channel,liveSelection));''')
change(main,'    private void addChannel(','''    private void liveDetail(Models.Channel ch){
        liveName.setText(ch.name);liveProgramme.setText(guide.nowText(ch));
        String next=guide.nextText(ch);liveNext.setText(next.isEmpty()?"":"Next  •  "+next);
        liveLogo.setImageDrawable(null);ChannelArt.load(ch.logo,liveLogo);
    }
    private void addChannel(''')
change(player,'playerView.setUseController(true);','playerView.setUseController(vod());')
change(player,'diagnostic.setText("Connecting to live TV…','diagnostic.setText((vod()?"Opening title…":"Connecting to live TV…")+ "')
change(player,'}else if(state==Player.STATE_ENDED && playbackStarted){','}else if(state==Player.STATE_ENDED && playbackStarted){\n                    if(vod()){finish();return;}')
change(main,'else if(grid!=null)grid.render();','else if(grid!=null)grid.render();\n                        else if(screen==Screen.HOME)showHome();else if(screen==Screen.SPORTS)showSports();')
models=src/"Models.java"
change(models,'final String title;','final String title;\n        final String description;')
change(models,'Programme(String title, long start, long end) {','Programme(String title,long start,long end){this(title,start,end,"");}\n        Programme(String title, long start, long end,String description) {\n            this.description=description;')
repo=src/"GuideRepository.java"
change(repo,'String title="";','String title="",description="";')
change(repo,'title=xml.nextText();','title=xml.nextText();\n                        }else if(inWindow && xml.getEventType()==XmlPullParser.START_TAG&&"desc".equals(xml.getName())){\n                            String value=xml.nextText();description=value.substring(0,Math.min(420,value.length()));')
change(repo,'new Models.Programme(title.trim(),start,end)','new Models.Programme(title.trim(),start,end,description)')
change(repo,'p.optLong(1),p.optLong(2))','p.optLong(1),p.optLong(2),p.optString(3,""))')
change(repo,'item.put(p.end);','item.put(p.end);item.put(p.description);')

change(main,'io.shutdownNow();super.onDestroy();','if(library!=null)library.close();io.shutdownNow();super.onDestroy();')

for activity in (main,player):
    change(activity,'    @Override public void onCreate(', (overlay/'TvWindow.inc').read_text()+'\n    @Override public void onCreate(')

shutil.copy(overlay/"tv_icon.xml",app/"src/main/res/drawable/tv_icon.xml")
shutil.copy(overlay/("official-banner.webp" if production else "banner.webp"),resources/"streamnova_banner.webp")
change(app/"src/main/AndroidManifest.xml",'android:banner="@drawable/tv_banner"','android:banner="@drawable/streamnova_banner"')
