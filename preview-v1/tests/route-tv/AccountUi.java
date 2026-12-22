package net.streamnova.tv;
import android.app.Activity;
import android.app.Instrumentation;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.accessibility.AccessibilityNodeInfo;

/** Interact with exact accessibility nodes even when the old TV keyboard moves the form. */
public final class AccountUi extends Instrumentation {
    private String mode;
    @Override public void onCreate(Bundle args){super.onCreate(args);mode=args==null?"":args.getString("search","");start();}
    private AccessibilityNodeInfo search(AccessibilityNodeInfo node,String label){
        if(node==null)return null;
        if(label.contentEquals(node.getText()==null?"":node.getText())
                ||label.contentEquals(node.getContentDescription()==null?"":node.getContentDescription())
                ||label.contentEquals(node.getHintText()==null?"":node.getHintText()))return node;
        for(int i=0;i<node.getChildCount();i++){
            AccessibilityNodeInfo found=search(node.getChild(i),label);
            if(found!=null)return found;
        }
        return null;
    }
    private AccessibilityNodeInfo find(String label){
        long until=SystemClock.elapsedRealtime()+15000;
        do{
            AccessibilityNodeInfo root=getUiAutomation().getRootInActiveWindow();
            if(root!=null && "net.streamnova.tv".contentEquals(root.getPackageName())){
                AccessibilityNodeInfo found=search(root,label);
                if(found!=null)return found;
            }
            SystemClock.sleep(200);
        }while(SystemClock.elapsedRealtime()<until);
        throw new AssertionError("Missing TV control "+label);
    }
    private void set(String label,String text){
        Bundle value=new Bundle();
        value.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,text);
        if(!find(label).performAction(AccessibilityNodeInfo.ACTION_SET_TEXT,value))
            throw new AssertionError("Unable to fill "+label);
    }
    private void click(String label){
        AccessibilityNodeInfo v=find(label);
        while(v!=null&&!v.isClickable())v=v.getParent();
        if(v==null||!v.performAction(AccessibilityNodeInfo.ACTION_CLICK))throw new AssertionError("Click "+label);
    }
    @Override public void onStart(){
        Bundle result=new Bundle();
        try{
            if(mode.isEmpty()){
                set("http://streamnova.net","http://127.0.0.1:18888");
                set("Username","fixture");
                set("Password","fixture");
                find("http://127.0.0.1:18888");
                click("I understand this HTTP server is unencrypted.");
                click("Sign in");
                click("☆");
                find("★");
            }else{
                long start=SystemClock.elapsedRealtime();
                if(mode.equals("help")){
                    AccessibilityNodeInfo link=find("Help");
                    if(!link.isFocused()&&!link.performAction(AccessibilityNodeInfo.ACTION_FOCUS))
                        throw new AssertionError("Could not focus Help");
                }else if(mode.startsWith("performance/")){
                    String expected=mode.substring("performance/".length());
                    click("Settings");
                    find("Live TV categories");
                    AccessibilityNodeInfo control=find("Performance");
                    if(!control.isFocused()&&!control.performAction(AccessibilityNodeInfo.ACTION_FOCUS))
                        throw new AssertionError("Could not focus Performance");
                    result.putString("expected",expected);
                }else if(mode.equals("posters")){
                    set("Needle","Spider");
                    click("Filter: Movies");
                    find("6 titles");
                    AccessibilityNodeInfo tile=find("Spider Movie 2");
                    while(tile!=null&&!tile.isFocusable())tile=tile.getParent();
                    if(tile==null||(!tile.isFocused()&&!tile.performAction(AccessibilityNodeInfo.ACTION_FOCUS)))
                        throw new AssertionError("Focus middle poster");
                }else if(mode.equals("refine")){
                    set("Needle","Needle M");
                    set("Needle M","Needle Movie");
                    find("1 title");
                    find("Needle Movie");
                }else{
                    click("Search");
                    set("Search channels, programmes, movies and series","Needle");
                    find("Needle Series");
                    if(mode.equals("series")){
                        click("Needle Series");
                        find("Play S1 E1");
                    }else{
                        find("Needle Movie");
                        find("2 titles");
                    }
                }
                result.putString("elapsed",mode+" "+(SystemClock.elapsedRealtime()-start)+" ms");
            }
            result.putString("ui","ok");finish(Activity.RESULT_OK,result);
        }catch(Throwable e){result.putString("failure",e.toString());finish(Activity.RESULT_CANCELED,result);}
    }
}
