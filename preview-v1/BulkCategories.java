package net.streamnova.tv;

import android.app.Activity;
import android.app.AlertDialog;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.*;
import java.util.*;

final class BulkCategories {
    static void show(Activity owner, CategorySettings prefs, List<Models.Category> groups,
                     boolean restore, Runnable saved, Runnable back){
        TvDesign ui=new TvDesign(owner);
        LinearLayout body=ui.column();
        body.setPadding(ui.dp(18),0,ui.dp(18),0);
        EditText query=new EditText(owner);
        query.setSingleLine(true);
        query.setHint("Find a category");
        body.addView(query);
        ListView list=new ListView(owner);
        body.addView(list,-1,ui.dp(Math.min(220,owner.getResources().getConfiguration().screenHeightDp/3)));
        Set<String> checked=new HashSet<>();
        List<Models.Category> eligible=new ArrayList<>(),shown=new ArrayList<>();
        for(Models.Category group:prefs.ordered(groups,true))
            if(prefs.hidden(group.id)==restore)eligible.add(group);
        shown.addAll(eligible);
        BaseAdapter adapter=new BaseAdapter(){
            public int getCount(){return shown.size();}
            public Models.Category getItem(int pos){return shown.get(pos);}
            public long getItemId(int pos){return pos;}
            public View getView(int pos,View recycled,ViewGroup parent){
                CheckedTextView row=recycled==null?(CheckedTextView)owner.getLayoutInflater()
                        .inflate(android.R.layout.simple_list_item_multiple_choice,parent,false):(CheckedTextView)recycled;
                Models.Category category=getItem(pos);
                row.setText(prefs.name(category));row.setChecked(checked.contains(category.id));
                return row;
            }
        };
        list.setAdapter(adapter);
        String verb=restore?"Restore":"Hide";
        AlertDialog dialog=new AlertDialog.Builder(owner).setTitle(verb+" categories").setView(body)
                .setPositiveButton(verb,(d,w)->{prefs.setHidden(checked,!restore);saved.run();})
                .setNegativeButton("Back",(d,w)->back.run()).create();
        dialog.setOnCancelListener(d->back.run());
        dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);
        dialog.show();
        Button apply=dialog.getButton(AlertDialog.BUTTON_POSITIVE);
        apply.setEnabled(false);
        TextView empty=ui.label(restore?"No hidden categories":"No categories to hide",16,TvDesign.MIST,false);
        body.addView(empty);list.setEmptyView(empty);
        list.setOnItemClickListener((parent,row,pos,id)->{
            String key=shown.get(pos).id;
            if(!checked.remove(key))checked.add(key);
            ((CheckedTextView)row).setChecked(checked.contains(key));
            apply.setText(verb+" ("+checked.size()+")");apply.setEnabled(!checked.isEmpty());
        });
        query.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence t,int start,int count,int after){}
            public void afterTextChanged(Editable t){}
            public void onTextChanged(CharSequence t,int start,int before,int count){
                String needle=t.toString().toLowerCase(Locale.ROOT).trim();
                shown.clear();
                for(Models.Category group:eligible)
                    if((prefs.name(group)+" "+group.name).toLowerCase(Locale.ROOT).contains(needle))shown.add(group);
                empty.setText(needle.isEmpty()?(restore?"No hidden categories":"No categories to hide"):"No matching categories");
                adapter.notifyDataSetChanged();
            }
        });
        if(!shown.isEmpty())list.requestFocus();
    }
}
