package net.streamnova.tv;

import android.app.Activity;
import android.content.*;
import android.speech.RecognizerIntent;
import android.speech.RecognitionListener;
import android.speech.SpeechRecognizer;
import android.app.AlertDialog;
import android.os.Bundle;
import android.view.*;
import android.widget.*;
import java.util.*;
import org.json.JSONArray;

/** Remote, voice and physical keyboard all edit the same query. */
final class SearchPad extends TvDesign {
    static final int VOICE=614,MIC=615;
    private SpeechRecognizer speech;
    private AlertDialog prompt;
    private boolean waiting,external;
    private final Runnable timeout=()->failure("No response from the microphone.");
    private final Activity owner;
    private final EditText entry;
    private final SharedPreferences store;
    final LinearLayout root;
    private final LinearLayout recents;
    private final List<String> terms=new ArrayList<>();
    SearchPad(MainActivity host,EditText input){
        super(host);owner=host;entry=input;root=column();root.setPadding(dp(5),dp(5),dp(10),dp(7));root.setBackground(Glass.pane(host));
        store=host.getSharedPreferences("search_"+host.watchAccount(),0);
        try{
            JSONArray array=new JSONArray(store.getString("recent","[]"));
            for(int i=0;i<array.length()&&terms.size()<4;i++)terms.add(array.getString(i));
        }catch(Exception ignored){}
        LinearLayout bar=new LinearLayout(host);root.addView(bar,-1,dp(42));
        input.setShowSoftInputOnFocus(false);input.setTextSize(14);input.setPadding(dp(9),0,dp(8),0);focus(input,TILE);
        input.setSelectAllOnFocus(false);
        bar.addView(input,new LinearLayout.LayoutParams(0,-1,1));
        TextView mic=action("Voice",this::listen);mic.setTextSize(13);bar.addView(mic,dp(54),-1);
        Glass.accent(mic);
        mic.setOnKeyListener((v,k,e)->{
            if(k!=KeyEvent.KEYCODE_DPAD_RIGHT)return false;
            if(e.getAction()==KeyEvent.ACTION_DOWN&&toResults!=null)toResults.run();
            return true;
        });
        input.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);
        input.setOnEditorActionListener((v,action,e)->{
            hideIme();if(toResults!=null)toResults.run();return true;
        });
        input.setOnFocusChangeListener((v,focused)->{if(!focused)hideIme();});
        input.setOnKeyListener((v,k,e)->{
            if(k!=KeyEvent.KEYCODE_DPAD_RIGHT||input.getSelectionEnd()!=input.length())return false;
            if(e.getAction()==KeyEvent.ACTION_DOWN)mic.requestFocus();return true;
        });
        root.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener(){
            public void onViewAttachedToWindow(View v){}
            public void onViewDetachedFromWindow(View v){stop();}
        });
        String alphabet="ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789";
        for(int i=0;i<6;i++){
            LinearLayout row=new LinearLayout(host);root.addView(row,-1,dp(35));
            for(int j=0;j<6;j++){
                String text=alphabet.substring(i*6+j,i*6+j+1);
                add(row,text,()->edit(text));
            }
        }
        LinearLayout commands=new LinearLayout(host);root.addView(commands,-1,dp(37));
        add(commands,"Space",()->edit(" "));add(commands,"Delete",()->edit(""));add(commands,"Clear",()->entry.setText(""));
        recents=column();root.addView(recents);recent();
    }
    private void edit(String value){
        int a=Math.max(0,entry.getSelectionStart()),b=Math.max(a,entry.getSelectionEnd());
        if(value.isEmpty()&&a==b&&a>0)a=Character.offsetByCodePoints(entry.getText(),a,-1);
        entry.getText().replace(a,b,value);entry.setSelection(a+value.length());
    }
    private void add(LinearLayout row,String name,Runnable click){
        TextView button=action(name,click);button.setTextSize(14);
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-1,1);lp.setMargins(0,dp(4),dp(4),0);row.addView(button,lp);
    }
    private Intent request(){
        return new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS,3)
            .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS,true)
            .putExtra(RecognizerIntent.EXTRA_PROMPT,"Search StreamNova");
    }
    // TV keyboards can appear in response to hardware typing even with showSoftInputOnFocus off.
    void hideIme(){
        android.view.inputmethod.InputMethodManager ime=(android.view.inputmethod.InputMethodManager)
            owner.getSystemService(Context.INPUT_METHOD_SERVICE);
        if(ime!=null&&entry.getWindowToken()!=null)ime.hideSoftInputFromWindow(entry.getWindowToken(),0);
    }
    Runnable toResults;
    void focusInput(){entry.requestFocus();entry.setSelection(entry.length());hideIme();}
    boolean clearQuery(){
        if(entry.length()==0)return false;
        entry.setText("");focusInput();return true;
    }
    void listen(){
        if(waiting||speech!=null||external)return;
        if(BuildConfig.DEBUG){
            Intent sample=GuideFixture.voice();
            if(sample!=null){external=true;result(sample);return;}
        }
        // SHIELD remotes can route their microphone through system voice input only.
        if("NVIDIA".equalsIgnoreCase(android.os.Build.MANUFACTURER)
                &&android.os.Build.MODEL.toUpperCase(Locale.ROOT).contains("SHIELD")){
            try{external=true;owner.startActivityForResult(request(),VOICE);return;}
            catch(ActivityNotFoundException|SecurityException unavailable){external=false;}
        }
        try{if(!SpeechRecognizer.isRecognitionAvailable(owner)){systemVoice();return;}}
        catch(RuntimeException unavailable){systemVoice();return;}
        if(android.os.Build.VERSION.SDK_INT>=23&&owner.checkSelfPermission(android.Manifest.permission.RECORD_AUDIO)
                !=android.content.pm.PackageManager.PERMISSION_GRANTED){
            waiting=true;
            try{owner.requestPermissions(new String[]{android.Manifest.permission.RECORD_AUDIO},MIC);}
            catch(RuntimeException ex){waiting=false;systemVoice();}
        }else begin();
    }
    void permission(boolean granted){
        if(!waiting)return;
        waiting=false;
        if(!root.isShown())return;
        if(granted)begin();else keyboard("Microphone access is off. Use the keyboard or allow it in app settings.");
    }
    private void systemVoice(){
        try{external=true;owner.startActivityForResult(request(),VOICE);}
        catch(ActivityNotFoundException|SecurityException ex){external=false;keyboard("Voice search unavailable. Use the keyboard.");}
    }
    void result(Intent data){
        if(!external)return;
        external=false;
        if(!root.isAttachedToWindow()||owner.isFinishing())return;
        String text=data==null?null:first(data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS));
        if(text!=null)use(text);
        else if(data==null)focusInput();
        else keyboard("No speech received. Try again or type a title.");
    }
    static String first(List<String> values){
        if(values!=null)for(String s:values)if(s!=null&&!s.trim().isEmpty())return s.trim();
        return null;
    }
    private void keyboard(String message){
        focusInput();Glass.notice(owner,message);
    }
    void stopListening(){if(speech!=null)stop();}
    void stop(){
        waiting=false;external=false;
        root.removeCallbacks(timeout);
        SpeechRecognizer old=speech;speech=null;
        if(old!=null)old.destroy();
        if(prompt!=null){prompt.dismiss();prompt=null;}
    }
    private void failure(String message){
        stop();
        if(!root.isShown()||owner.isFinishing())return;
        new AlertDialog.Builder(owner).setTitle("Voice search").setMessage(message)
            .setPositiveButton("Try system voice",(d,w)->systemVoice())
            .setNegativeButton("Keyboard",(d,w)->entry.requestFocus()).show();
    }
    private void begin(){
        prompt=new AlertDialog.Builder(owner).setTitle("Voice search").setMessage("Starting microphone…")
            .setNegativeButton("Cancel",(d,w)->stop()).setOnCancelListener(d->stop()).show();
        try{
            final SpeechRecognizer current=SpeechRecognizer.createSpeechRecognizer(owner);
            speech=current;
            current.setRecognitionListener(new RecognitionListener(){
                private void show(String s){if(current==speech&&prompt!=null)prompt.setMessage(s);}
                public void onReadyForSpeech(Bundle b){show("Listening… Say a title.");}
                public void onBeginningOfSpeech(){show("Listening…");}
                public void onEndOfSpeech(){show("Finding your title…");}
                public void onRmsChanged(float rms){}
                public void onBufferReceived(byte[] buffer){}
                public void onEvent(int type,Bundle data){}
                private String read(Bundle b){return b==null?null:first(b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION));}
                public void onPartialResults(Bundle b){String s=read(b);if(s!=null)show(s);}
                public void onResults(Bundle b){
                    if(current!=speech)return;
                    String s=read(b);
                    if(s==null){failure("No speech received.");return;}
                    stop();use(s);
                }
                public void onError(int error){
                    if(current!=speech)return;
                    failure(error==SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS?
                        "Check microphone access in Settings.":"Could not hear a title. Check the remote microphone or try system voice.");
                }
            });
            root.postDelayed(timeout,15000);
            current.startListening(request());
        }catch(RuntimeException unavailable){failure("Voice recognition is unavailable on this device.");}
    }
    private void use(String value){
        if(!root.isAttachedToWindow())return;
        entry.setText(value);focusInput();
    }
    void remember(){
        String value=entry.getText().toString().trim();
        if(value.isEmpty()||value.length()>100||Discovery.adult(value))return;
        for(Iterator<String> it=terms.iterator();it.hasNext();)if(it.next().equalsIgnoreCase(value))it.remove();
        terms.add(0,value);if(terms.size()>4)terms.remove(4);save();
    }
    private void save(){store.edit().putString("recent",new JSONArray(terms).toString()).apply();recent();}
    private void recent(){
        recents.removeAllViews();if(terms.isEmpty())return;
        LinearLayout head=new LinearLayout(context);
        head.addView(label("Recent searches",15,WHITE,true),new LinearLayout.LayoutParams(0,-1,1));
        TextView clear=action("Clear all",()->new AlertDialog.Builder(owner)
            .setTitle("Clear recent searches?").setMessage("Only this profile’s search history will be cleared.")
            .setNegativeButton("Cancel",null).setPositiveButton("Clear",(d,i)->{focusInput();terms.clear();save();}).show());clear.setTextSize(12);focus(clear,0);
        head.addView(clear,dp(70),-1);recents.addView(head,-1,dp(38));
        for(String query:terms){
            TextView button=action(query,()->use(query));button.setGravity(Gravity.CENTER_VERTICAL);
            button.setSingleLine();button.setTextSize(14);recents.addView(button,-1,dp(30));
        }
    }
}
