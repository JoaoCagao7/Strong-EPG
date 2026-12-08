package net.streamnova.tv;

import android.app.*;
import android.graphics.Color;
import android.text.*;
import android.view.*;
import android.widget.*;
import java.util.*;

final class BulkCategories extends TvDesign {
    interface Open {void category(Models.Category category);}
    private enum Mode {BROWSE,SELECT,PLACE}
    private final Activity owner;
    private final CategorySettings prefs;
    private final List<Models.Category> sources,groups,shown=new ArrayList<>();
    private final Set<String> selected=new HashSet<>();
    private final Open open;
    private final Runnable saved;
    private final Dialog dialog;
    private Mode mode=Mode.BROWSE;
    private LinearLayout header,panel;
    private TextView primary,title;
    private boolean hiddenOnly;
    private final int hiddenCount;
    private EditText query;
    private ListView list;
    private final Rows rows=new Rows();
    private int previousRow;
    private String selectionQuery="";

    BulkCategories(Activity owner,CategorySettings prefs,List<Models.Category> groups,Open open,Runnable saved){
        super(owner);this.owner=owner;this.prefs=prefs;this.sources=groups;this.groups=prefs.ordered(groups,true);this.open=open;this.saved=saved;
        int count=0;for(Models.Category c:this.groups)if(prefs.hidden(c.id))count++;
        hiddenCount=count;
        dialog=new Dialog(owner,R.style.StreamNovaFullscreen);
    }
    void show(){
        LinearLayout body=column();body.setBackgroundColor(INK);body.setPadding(dp(32),dp(16),dp(32),dp(12));
        body.addView(wordmark(18));title=label("Manage categories",28,WHITE,true);body.addView(title);
        header=new LinearLayout(context);body.addView(header,-1,dp(44));
        LinearLayout area=new LinearLayout(context);body.addView(area,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout left=column();area.addView(left,new LinearLayout.LayoutParams(0,-1,3));
        query=new EditText(context);query.setTextSize(16);query.setSingleLine();query.setHint("Find a category");left.addView(query,-1,dp(42));
        list=new ListView(context);list.setDividerHeight(dp(3));list.setCacheColorHint(Color.TRANSPARENT);
        list.setSelector(shape(0x99ad0d35,WHITE));list.setDrawSelectorOnTop(false);
        left.addView(list,new LinearLayout.LayoutParams(-1,0,1));list.setAdapter(rows);
        panel=column();panel.setPadding(dp(16),dp(8),0,0);panel.setVisibility(View.GONE);
        area.addView(panel,new LinearLayout.LayoutParams(0,-1,2));
        list.setOnItemClickListener((p,v,i,id)->choose(shown.get(i)));
        list.setOnKeyListener((v,key,event)->{
            if(mode==Mode.SELECT&&key==KeyEvent.KEYCODE_DPAD_RIGHT&&!selected.isEmpty()){
                if(event.getAction()==KeyEvent.ACTION_DOWN&&event.getRepeatCount()==0)actions();return true;
            }
            return key==KeyEvent.KEYCODE_DPAD_DOWN&&list.getSelectedItemPosition()==shown.size()-1;
        });
        query.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            public void afterTextChanged(Editable s){}
            public void onTextChanged(CharSequence s,int start,int before,int count){filter();}
        });
        dialog.setContentView(body);dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);
        dialog.setOnKeyListener((d,key,event)->{
            if(key!=KeyEvent.KEYCODE_BACK)return false;
            if(event.getAction()==KeyEvent.ACTION_UP)back();return true;
        });
        dialog.show();bar();filter();primary.setFocusableInTouchMode(true);primary.requestFocus();
    }
    private void bar(){
        header.removeAllViews();title.setText(hiddenOnly?"Hidden categories":"Manage categories");
        if(mode==Mode.PLACE){
            header.addView(label("Move above a category",18,WHITE,true),new LinearLayout.LayoutParams(0,-1,1));
            primary=action("Move to end",()->place(null));
        }else if(mode==Mode.SELECT){
            primary=action("Actions ("+selected.size()+")",this::actions);primary.setEnabled(!selected.isEmpty());
        }else primary=action("Select multiple",()->{
            mode=Mode.SELECT;bar();rows.notifyDataSetChanged();list.requestFocus();list.setSelection(0);
        });
        item(header,primary,150,40);
        if(mode==Mode.BROWSE&&!hiddenOnly){
            item(header,action("Choose what I see",()->new VisibleCategories(owner,prefs,sources,this::finish).show()),164,40);
            if(prefs.canUndoVisibility())item(header,action("Undo visibility",()->{prefs.undoVisibility();finish();}),134,40);
        }
        if(mode==Mode.BROWSE&&!hiddenOnly&&hiddenCount>0)
            item(header,action("Hidden categories ("+hiddenCount+")",()->scope(true)),195,40);
        if(mode==Mode.BROWSE&&!hiddenOnly)item(header,action("Sort",()->{
            new AlertDialog.Builder(owner).setTitle("Category order")
                .setSingleChoiceItems(new String[]{"Custom","Alphabetical","Playlist order"},prefs.sortMode(),(d,i)->{
                    d.dismiss();prefs.sortMode(i);finish();
                }).setNegativeButton("Back",null).show();
        }),85,40);
    }
    private void scope(boolean hidden){
        hiddenOnly=hidden;selected.clear();query.setText("");bar();filter();list.setSelection(0);primary.requestFocus();
    }
    private void filter(){
        String term=query.getText().toString().trim().toLowerCase(Locale.ROOT);
        shown.clear();
        for(Models.Category c:groups){
            if(prefs.hidden(c.id)!=hiddenOnly||(mode==Mode.PLACE&&selected.contains(c.id)))continue;
            if((prefs.name(c)+" "+c.name).toLowerCase(Locale.ROOT).contains(term))shown.add(c);
        }
        rows.notifyDataSetChanged();
    }
    private final class Rows extends BaseAdapter{
        public int getCount(){return shown.size();}
        public Models.Category getItem(int i){return shown.get(i);}
        public long getItemId(int i){return i;}
        public View getView(int i,View recycled,ViewGroup parent){
            TextView row=recycled==null?label("",18,WHITE,true):(TextView)recycled;
            Models.Category c=getItem(i);String name=(prefs.starred(c.id)?"★ ":"")+prefs.name(c)+(prefs.hidden(c.id)?"  (hidden)":"");
            row.setSingleLine();row.setPadding(dp(14),0,dp(8),0);row.setHeight(dp(44));
            row.setText((mode==Mode.SELECT?(selected.contains(c.id)?"☑   ":"☐   "):"")+name);
            row.setContentDescription(name);
            row.setBackgroundColor(mode==Mode.SELECT&&selected.contains(c.id)?0x663c0014:Color.TRANSPARENT);
            return row;
        }
    }
    private void choose(Models.Category c){
        if(mode==Mode.PLACE){place(c.id);return;}
        if(mode==Mode.BROWSE){dialog.dismiss();open.category(c);return;}
        if(!selected.remove(c.id))selected.add(c.id);
        panel.setVisibility(View.GONE);rows.notifyDataSetChanged();
        primary.setText("Actions ("+selected.size()+")");primary.setEnabled(!selected.isEmpty());
    }
    private void option(String text,Runnable run){panel.addView(action(text,run),-1,dp(44));}
    private void actions(){
        if(selected.isEmpty())return;
        previousRow=Math.max(0,list.getSelectedItemPosition());selectionQuery=query.getText().toString();
        panel.removeAllViews();panel.setVisibility(View.VISIBLE);
        panel.addView(label(selected.size()+" selected",19,WHITE,true));
        if(!hiddenOnly)option("Move together",()->{
            if(prefs.sortMode()==0){destinations();return;}
            new AlertDialog.Builder(owner).setTitle("Switch to custom order?")
                .setMessage("The new order will be saved when you place the selected categories.")
                .setPositiveButton("Continue",(d,w)->destinations()).setNegativeButton("Cancel",null).show();
        });
        boolean hidden=false,visible=false;
        for(String id:selected){if(prefs.hidden(id))hidden=true;else visible=true;}
        if(!hiddenOnly&&selected.size()>=2&&canMerge())
            option("Merge selected",this::nameMerge);
        if(visible)option("Hide selected",()->{prefs.setHidden(selected,true);finish();});
        if(hidden)option("Restore selected",()->{prefs.setHidden(selected,false);finish();});
        option("Cancel",this::closePanel);panel.getChildAt(1).setFocusableInTouchMode(true);panel.getChildAt(1).requestFocus();
    }
    private boolean canMerge(){
        for(String id:selected)if(prefs.isMerged(id))return false;
        return true;
    }
    private void nameMerge(){
        EditText name=new EditText(owner);name.setSingleLine();name.setHint("Category name");
        name.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(48)});
        AlertDialog prompt=new AlertDialog.Builder(owner).setTitle("Name merged category").setView(name)
            .setNegativeButton("Cancel",null).setPositiveButton("Merge",null).create();
        prompt.show();prompt.getButton(-1).setOnClickListener(v->{
            if(name.getText().toString().trim().isEmpty()){name.setError("Enter a name");return;}
            prefs.merge(name.getText().toString(),selected,sources);prompt.dismiss();finish();
        });
    }
    private void closePanel(){panel.setVisibility(View.GONE);list.requestFocus();list.setSelection(previousRow);}
    private void destinations(){
        mode=Mode.PLACE;panel.setVisibility(View.GONE);query.setText("");bar();filter();
        if(shown.isEmpty())primary.requestFocus();else{list.requestFocus();list.setSelection(0);}
    }
    private void place(String before){prefs.moveTogether(selected,before,sources);finish();}
    private void finish(){dialog.dismiss();saved.run();}
    private void back(){
        if(panel.getVisibility()==View.VISIBLE){closePanel();return;}
        if(mode==Mode.PLACE){mode=Mode.SELECT;query.setText(selectionQuery);bar();filter();closePanel();return;}
        if(mode==Mode.BROWSE){if(hiddenOnly)scope(false);else dialog.dismiss();return;}
        Runnable leave=()->{mode=Mode.BROWSE;selected.clear();query.setText("");bar();filter();primary.requestFocus();};
        if(selected.isEmpty()){leave.run();return;}
        new AlertDialog.Builder(owner).setTitle("Discard selected categories?")
            .setNegativeButton("Keep selecting",null).setPositiveButton("Discard",(d,w)->leave.run()).show();
    }
}
