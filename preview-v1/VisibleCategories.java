package net.streamnova.tv;

import android.app.*;
import android.graphics.Color;
import android.text.*;
import android.view.*;
import android.widget.*;
import java.util.*;

/** A draft stays local to the dialog until the viewer confirms the full selection. */
final class VisibleCategories extends TvDesign {
    private final Activity owner;
    private final CategorySettings prefs;
    private final List<Models.Category> groups,filtered=new ArrayList<>();
    private final Map<String,String> country=new HashMap<>();
    private final Set<String> checked=new HashSet<>(),original=new HashSet<>();
    private final List<String> countries=new ArrayList<>();
    private final Runnable saved;
    private final Dialog dialog;
    private EditText query;
    private TextView countryButton,reviewButton,bulkButton;
    private ListView list;
    private final Rows rows=new Rows();
    private String scope="All countries";
    VisibleCategories(Activity owner,CategorySettings prefs,List<Models.Category> sources,Runnable saved){
        super(owner);this.owner=owner;this.prefs=prefs;this.saved=saved;
        groups=prefs.ordered(sources,true);dialog=new Dialog(owner,R.style.StreamNovaFullscreen);
        for(Models.Category c:sources){
            String id=prefs.groupFor(c.id),location=ChannelLabels.country(c.name);
            String previous=country.get(id);
            country.put(id,previous==null||previous.equals(location)?location:"Other");
        }
        Set<String> unique=new TreeSet<>();
        for(Models.Category c:groups){
            unique.add(location(c));if(!prefs.hidden(c.id))checked.add(c.id);
        }
        original.addAll(checked);countries.add(scope);
        boolean other=unique.remove("Other");countries.addAll(unique);if(other)countries.add("Other");
    }
    private String location(Models.Category c){String value=country.get(c.id);return value==null?"Other":value;}
    void show(){
        LinearLayout body=column();body.setPadding(dp(30),dp(16),dp(30),dp(12));body.setBackgroundColor(INK);
        body.addView(label("Choose what I see",28,WHITE,true));
        LinearLayout bar=new LinearLayout(owner);body.addView(bar);
        countryButton=action(scope,this::countries);item(bar,countryButton,160,42);
        bulkButton=action("",this::toggleFiltered);item(bar,bulkButton,164,42);
        item(bar,action("Start empty",()->{checked.clear();refresh();}),120,42);
        reviewButton=action("Review",this::review);item(bar,reviewButton,145,42);
        query=new EditText(owner);query.setSingleLine();query.setHint("Search categories");body.addView(query,-1,dp(42));
        list=new ListView(owner);list.setSelector(shape(FOCUS,WHITE));list.setAdapter(rows);
        body.addView(list,new LinearLayout.LayoutParams(-1,0,1));
        list.setOnItemClickListener((parent,v,index,id)->{
            String group=filtered.get(index).id;if(!checked.add(group))checked.remove(group);refresh();
        });
        list.setOnKeyListener((v,key,e)->{
            if(key!=KeyEvent.KEYCODE_DPAD_RIGHT)return false;
            if(e.getAction()==KeyEvent.ACTION_DOWN&&e.getRepeatCount()==0)review();
            return true;
        });
        query.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int a,int n,int after){}
            public void afterTextChanged(Editable s){}
            public void onTextChanged(CharSequence s,int a,int b,int c){filter();}
        });
        dialog.setContentView(body);
        dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);
        dialog.setOnKeyListener((d,key,e)->{
            if(key!=KeyEvent.KEYCODE_BACK)return false;
            if(e.getAction()==KeyEvent.ACTION_UP){
                if(original.equals(checked))dialog.dismiss();
                else new AlertDialog.Builder(owner).setTitle("Discard visibility changes?")
                    .setNegativeButton("Keep editing",null).setPositiveButton("Discard",(w,i)->dialog.dismiss()).show();
            }return true;
        });
        dialog.show();filter();countryButton.setFocusableInTouchMode(true);countryButton.requestFocus();
    }
    private void countries(){
        new AlertDialog.Builder(owner).setTitle("Country").setSingleChoiceItems(countries.toArray(new String[0]),
            countries.indexOf(scope),(d,i)->{scope=countries.get(i);countryButton.setText(scope);d.dismiss();filter();})
            .setNegativeButton("Back",null).show();
    }
    private void filter(){
        filtered.clear();String term=query.getText().toString().trim().toLowerCase(Locale.ROOT);
        for(Models.Category c:groups)if((scope.equals("All countries")||scope.equals(location(c)))
                &&(prefs.name(c)+" "+c.name).toLowerCase(Locale.ROOT).contains(term))filtered.add(c);
        refresh();list.setSelection(0);
    }
    private boolean allChecked(){
        for(Models.Category c:filtered)if(!checked.contains(c.id))return false;
        return true;
    }
    private void toggleFiltered(){
        boolean clear=allChecked();
        for(Models.Category c:filtered){if(clear)checked.remove(c.id);else checked.add(c.id);}
        refresh();
    }
    private void refresh(){
        rows.notifyDataSetChanged();bulkButton.setEnabled(!filtered.isEmpty());
        bulkButton.setText(allChecked()?"Clear this list":"Select all in list");
        reviewButton.setText("Review ("+checked.size()+")");
    }
    private final class Rows extends BaseAdapter{
        public int getCount(){return filtered.size();}
        public Models.Category getItem(int i){return filtered.get(i);}
        public long getItemId(int i){return i;}
        public View getView(int i,View reuse,ViewGroup parent){
            TextView row=reuse==null?label("",17,WHITE,true):(TextView)reuse;
            Models.Category c=getItem(i);row.setText((checked.contains(c.id)?"☑   ":"☐   ")+prefs.name(c));
            row.setContentDescription(prefs.name(c));row.setSingleLine();row.setHeight(dp(42));row.setPadding(dp(12),0,0,0);
            return row;
        }
    }
    private void review(){
        List<String> names=new ArrayList<>();
        for(Models.Category c:groups)if(checked.contains(c.id))names.add(prefs.name(c));
        AlertDialog.Builder review=new AlertDialog.Builder(owner)
            .setTitle(names.size()+" visible · "+(groups.size()-names.size())+" hidden")
            .setNegativeButton("Keep editing",null)
            .setPositiveButton("Save",(d,i)->{prefs.chooseVisible(groups,checked);dialog.dismiss();saved.run();});
        if(names.isEmpty())review.setMessage("All categories in this library will be hidden.");
        else{
            ListView preview=new ListView(owner);preview.setAdapter(new ArrayAdapter<>(owner,android.R.layout.simple_list_item_1,names));
            review.setView(preview);
        }
        review.show();
    }
}
