"""Apply the private preview after the v0.9 source has been assembled."""
import shutil
import sys
from pathlib import Path

overlay=Path(__file__).resolve().parent
app=Path(sys.argv[1]).resolve()/"app"
src=app/"src/main/java/net/streamnova/tv"

def change(path, old, new):
    text=path.read_text()
    if text.count(old)!=1:
        raise RuntimeError(f"Unexpected source at {path.name}: {old[:65]}")
    path.write_text(text.replace(old,new))

for filename in ("TvDesign.java","PreviewHome.java","PreviewGuide.java"):
    shutil.copy(overlay/filename,src/filename)
resources=app/"src/main/res/drawable-nodpi"
resources.mkdir(exist_ok=True)
shutil.copy(overlay/"aurora.webp",resources/"aurora.webp")
gradle=app/"build.gradle"
change(gradle,"applicationId 'net.streamnova.tv'","applicationId 'net.streamnova.tv.preview'")
change(gradle,"versionCode 9","versionCode 10")
change(gradle,"versionName '0.9.0'","versionName '1.0.0-preview.1'")
change(app/"src/main/AndroidManifest.xml",'android:label="StreamNova TV"','android:label="StreamNova Preview"')
change(src/"GuideRepository.java","private List<Models.Programme> forChannel","List<Models.Programme> forChannel")
main=src/"MainActivity.java"
change(main,"    private void showHome() {",(overlay/"HomeNavigation.inc").read_text()+"\n    private void showLive() {\n        screen=Screen.LIVE; grid=null;")
change(main,"                    showHome();\n                    setStatus(updated", "                    repaintScreen();\n                    setStatus(updated")
change(main,"if(lineup!=null)renderChannels();","if(lineup!=null){\n                        if(screen==Screen.LIVE)renderChannels();\n                        else if(grid!=null)grid.render();\n                    }")
change(main,"    private void play(Models.Channel channel) {","    private void play(Models.Channel channel) {\n        remember(channel.id);\n        playerHost=new java.lang.ref.WeakReference<>(this);")
change(main,'intent.putExtra("channel",channel.name);startActivity(intent);','intent.putExtra("channel",channel.name);intent.putExtra("channel_id",channel.id);startActivityForResult(intent,PREVIEW_PLAYER);')
# The official updater points to a different package. Keep it out of this standalone preview.
change(main,'        actions.addView(update,new LinearLayout.LayoutParams(0,-1,1));','')
change(main,'        sidebar.addView(updates,margins(-1,50,6));','        sidebar.addView(button("TV guide",this::showGrid),margins(-1,50,6));')
player=src/"PlayerActivity.java"
change(player,'    @Override protected void onStop(){',(overlay/"PlayerGuide.inc").read_text()+'\n    @Override protected void onStop(){')
change(player,'label.setText(channelName);\n        //','label.setText(channelName+"   ·   ↑ TV guide");\n        //')
