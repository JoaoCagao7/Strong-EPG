package net.streamnova.tv;
import android.app.Activity;
import android.app.Instrumentation;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.accessibility.AccessibilityNodeInfo;

/** Interact with exact accessibility nodes even when the old TV keyboard moves the form. */
public final class AccountUi extends Instrumentation {
    private Bundle args;
    @Override public void onCreate(Bundle args){super.onCreate(args);this.args=args;start();}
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
            String label=args.getString("label");
            if(label!=null)click(label);
            else{
                set("http://streamnova.net","http://127.0.0.1:18888");
                set("Username","fixture");
                set("Password","fixture");
                find("http://127.0.0.1:18888");
                click("I understand this HTTP server is unencrypted.");
                click("Sign in");
            }
            result.putString("ui","ok");finish(Activity.RESULT_OK,result);
        }catch(Throwable e){result.putString("failure",e.toString());finish(Activity.RESULT_CANCELED,result);}
    }
}
