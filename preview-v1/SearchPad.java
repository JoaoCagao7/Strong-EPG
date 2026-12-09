package net.streamnova.tv;

import android.app.Activity;
import android.content.*;
import android.speech.RecognizerIntent;
import android.view.*;
import android.widget.*;
import java.util.*;
import org.json.JSONArray;

/** Remote, voice and physical keyboard all edit the same query. */
final class SearchPad extends TvDesign {
    static final int VOICE=614;
    private final Activity owner;
    private final EditText entry;
    private final SharedPreferences store;
    final LinearLayout root;
    private final LinearLayout recents;
    private final List<String> terms=new ArrayList<>();
    SearchPad(MainActivity host,EditText input){
        super(host);owner=host;entry=input;root=column();root.setPadding(0,0,dp(18),0);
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
    private void listen(){
        try{owner.startActivityForResult(new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_PROMPT,"Search StreamNova"),VOICE);}
        catch(ActivityNotFoundException|SecurityException ex){Toast.makeText(owner,"Voice search unavailable. Use the keyboard.",Toast.LENGTH_SHORT).show();}
    }
    void result(Intent data){
        ArrayList<String> values=data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
        if(values!=null&&!values.isEmpty())use(values.get(0));
    }
    private void use(String value){entry.setText(value);entry.setSelection(entry.length());}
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
        TextView clear=action("Clear all",()->{entry.requestFocus();terms.clear();save();});clear.setTextSize(12);focus(clear,0);
        head.addView(clear,dp(70),-1);recents.addView(head,-1,dp(38));
        for(String query:terms){
            TextView button=action(query,()->use(query));button.setGravity(Gravity.CENTER_VERTICAL);
            button.setSingleLine();button.setTextSize(14);recents.addView(button,-1,dp(30));
        }
    }
}
