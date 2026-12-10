package net.streamnova.fixture;

import android.app.Activity;
import android.app.Instrumentation;
import android.app.UiAutomation;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.KeyEvent;
import android.view.accessibility.AccessibilityNodeInfo;

/** Observe a transient overlay without UIAutomator's wait-for-idle on a playing video. */
public final class QualityProbe extends Instrumentation {
    private String probe;
    @Override public void onCreate(Bundle args){super.onCreate(args);probe=args.getString("probe");start();}
    private void inspect(UiAutomation ui){
        String text=probe.equals("forward")?"▶▶  60×":probe.equals("reverse")?"◀◀  10×":probe.equals("manual")?"Manual":
            probe.equals("audio")?"Audio & subtitles":probe.equals("episodes")?"Episodes":probe;
        boolean overlay=probe.equals("nextOverlay");
        boolean next=probe.equals("nextControl");
        if(overlay||next)text="Next episode";
        if(probe.equals("skipRecap"))text="Skip recap";
        long end=SystemClock.uptimeMillis()+(overlay?19000:4000);
        do{
            AccessibilityNodeInfo root=ui.getRootInActiveWindow();
            if(root!=null)for(AccessibilityNodeInfo n:root.findAccessibilityNodeInfosByText(text)){
                if(!n.isVisibleToUser()||n.getText()==null||!n.getText().toString().contains(text))continue;
                if(overlay||next){
                    if(n.isClickable()&&n.getText().toString().contains("▶")==overlay)return;
                    continue;
                }
                if(probe.equals("forward")||probe.equals("reverse")||probe.equals("manual"))return;
                if(n.performAction(AccessibilityNodeInfo.ACTION_CLICK))return;
            }
            SystemClock.sleep(100);
        }while(SystemClock.uptimeMillis()<end);
        throw new AssertionError("Player control missing: "+text);
    }
    private boolean visible(UiAutomation ui){
        AccessibilityNodeInfo root=ui.getRootInActiveWindow();
        if(root==null)return false;
        for(AccessibilityNodeInfo n:root.findAccessibilityNodeInfosByText("1280×720 · HD"))
            if(n.isVisibleToUser()&&"1280×720 · HD".contentEquals(n.getText()==null?"":n.getText()))return true;
        return false;
    }
    private void expect(UiAutomation ui,boolean desired,long timeout){
        long until=SystemClock.uptimeMillis()+timeout;
        do{
            if(visible(ui)==desired)return;
            SystemClock.sleep(100);
        }while(SystemClock.uptimeMillis()<until);
        throw new AssertionError(desired?"720p badge did not appear after OK":"720p badge remained visible");
    }
    @Override public void onStart(){
        Bundle report=new Bundle();int result=Activity.RESULT_CANCELED;
        try{
            UiAutomation ui=getUiAutomation();
            if(probe!=null)inspect(ui);else{
            expect(ui,false,6000);
            long t=SystemClock.uptimeMillis();
            for(int action:new int[]{KeyEvent.ACTION_DOWN,KeyEvent.ACTION_UP}){
                KeyEvent event=new KeyEvent(t,SystemClock.uptimeMillis(),action,KeyEvent.KEYCODE_DPAD_CENTER,0);
                event.setSource(android.view.InputDevice.SOURCE_DPAD);
                if(!ui.injectInputEvent(event,true))throw new AssertionError("Remote key injection failed");
            }
            expect(ui,true,3500);expect(ui,false,10000);}
            report.putString("quality","passed");result=Activity.RESULT_OK;
        }catch(Throwable e){report.putString("quality",e.toString());}
        finish(result,report);
    }
}
