package net.streamnova.tv;

import android.app.Activity;
import android.app.AlertDialog;
import android.text.*;
import android.view.*;
import android.widget.*;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import java.util.*;

/** A pinned shortcut and a recycled horizontal row share the same ordered list. */
final class MediaCategories extends TvDesign {
    interface Selection { void choose(String id); }
    final LinearLayout root;
    private final MainActivity activity;
    private final Runnable enterPosters;
    private final CategorySettings prefs;
    private final Selection selection;
    private final RecyclerView strip;
    private final TextView browseButton;
    private final List<Models.Category> categories=new ArrayList<>();
    private final Chips chips=new Chips();
    private String selected="";
    MediaCategories(MainActivity activity,boolean movies,CategorySettings prefs,Selection callback,Runnable enterPosters){
        super(activity);this.activity=activity;this.prefs=prefs;selection=callback;this.enterPosters=enterPosters;
        categories.add(new Models.Category("",movies?"All movies":"All series"));
        root=new LinearLayout(activity){
            @Override public boolean dispatchKeyEvent(KeyEvent e){
                if(handleRemote(e))return true;
                return super.dispatchKeyEvent(e);
            }
        };
        browseButton=action("Browse all",this::browse);
        browseButton.setId(View.generateViewId());browseButton.setFocusableInTouchMode(true);
        root.addView(browseButton,dp(105),-1);
        strip=new RecyclerView(activity);
        strip.setLayoutManager(new LinearLayoutManager(activity,LinearLayoutManager.HORIZONTAL,false));
        strip.setAdapter(chips);strip.setItemAnimator(null);
        root.addView(strip,new LinearLayout.LayoutParams(0,-1,1));
    }
    // RecyclerView's geometric focus search can escape into the global TV navigation
    // when the adjacent chip has not been laid out. Choose its adapter position first.
    private boolean handleRemote(KeyEvent e){
        int key=e.getKeyCode();
        if(key!=KeyEvent.KEYCODE_DPAD_LEFT&&key!=KeyEvent.KEYCODE_DPAD_RIGHT
                &&key!=KeyEvent.KEYCODE_DPAD_UP&&key!=KeyEvent.KEYCODE_DPAD_DOWN)return false;
        if(e.getAction()!=KeyEvent.ACTION_DOWN)return true;
        if(key==KeyEvent.KEYCODE_DPAD_UP){activity.focusActiveTab();return true;}
        if(key==KeyEvent.KEYCODE_DPAD_DOWN){enterPosters.run();return true;}
        View focused=root.findFocus();
        RecyclerView.ViewHolder current=focused==browseButton||focused==null?null:strip.findContainingViewHolder(focused);
        int pos=current==null?-1:current.getBindingAdapterPosition();
        int dest=Math.min(categories.size()-1,pos+(key==KeyEvent.KEYCODE_DPAD_RIGHT?1:-1));
        if(dest<0){browseButton.requestFocus();return true;}
        focusChip(dest,pos);
        return true;
    }
    private void focusChip(int dest,int from){
        RecyclerView.ViewHolder target=strip.findViewHolderForAdapterPosition(dest);
        if(target==null){
            // Sync scroll lays out/recycles the next screenful before this key returns.
            strip.scrollBy((dest>=from?1:-1)*Math.max(1,strip.getWidth()/2),0);
            target=strip.findViewHolderForAdapterPosition(dest);
        }
        if(target!=null)target.itemView.requestFocus();
        else{
            strip.scrollToPosition(dest);
            strip.postOnAnimation(()->{
                RecyclerView.ViewHolder laidOut=strip.findViewHolderForAdapterPosition(dest);
                if(laidOut!=null&&root.hasFocus())laidOut.itemView.requestFocus();
            });
        }
    }
    void initialFocus(){browseButton.requestFocus();}
    void load(List<Models.Category> source){
        categories.subList(1,categories.size()).clear();
        categories.addAll(prefs.ordered(source,false));chips.notifyDataSetChanged();
    }
    private String name(Models.Category cat){return (prefs.starred(cat.id)?"★  ":"")+prefs.name(cat);}
    private void choose(Models.Category cat){
        String previous=selected;selected=cat.id;
        for(int i=0;i<categories.size();i++){
            String id=categories.get(i).id;
            if(id.equals(previous)||id.equals(selected)){
                RecyclerView.ViewHolder holder=strip.findViewHolderForAdapterPosition(i);
                if(holder instanceof Chip)style(((Chip)holder).text,id);
            }
        }
        selection.choose(selected);
    }
    private void style(TextView text,String id){
        text.setSelected(selected.equals(id));focus(text,selected.equals(id)?0xff862435:TILE);
    }
    private final class Chip extends RecyclerView.ViewHolder{
        final TextView text;
        Chip(TextView view){super(view);text=view;}
    }
    private final class Chips extends RecyclerView.Adapter<Chip>{
        public int getItemCount(){return categories.size();}
        public Chip onCreateViewHolder(ViewGroup parent,int type){
            TextView text=label("",15,WHITE,true);text.setFocusableInTouchMode(true);text.setSingleLine();text.setGravity(Gravity.CENTER);
            text.setPadding(dp(14),0,dp(14),0);text.setMaxWidth(dp(230));
            RecyclerView.LayoutParams lp=new RecyclerView.LayoutParams(-2,-1);lp.leftMargin=dp(5);text.setLayoutParams(lp);
            return new Chip(text);
        }
        public void onBindViewHolder(Chip h,int position){
            Models.Category cat=categories.get(position);h.text.setText(name(cat));
            style(h.text,cat.id);
            h.text.setOnClickListener(v->{h.text.requestFocus();choose(cat);});
        }
    }
    private void browse(){
        LinearLayout panel=column();panel.setPadding(dp(18),0,dp(18),0);
        EditText filter=new EditText(activity);filter.setSingleLine();filter.setHint("Find a category");panel.addView(filter);
        ListView list=new ListView(activity);panel.addView(list,-1,dp(262));
        List<Models.Category> filtered=new ArrayList<>(categories);
        BaseAdapter adapter=new BaseAdapter(){
            public int getCount(){return filtered.size();}
            public Models.Category getItem(int i){return filtered.get(i);}
            public long getItemId(int i){return i;}
            public View getView(int i,View reuse,ViewGroup parent){
                TextView text=reuse==null?label("",17,WHITE,false):(TextView)reuse;
                text.setPadding(dp(12),0,dp(12),0);text.setMinHeight(dp(42));text.setText(name(getItem(i)));return text;
            }
        };
        list.setAdapter(adapter);
        AlertDialog dialog=new AlertDialog.Builder(activity).setTitle("Browse all categories").setView(panel).setNegativeButton("Close",null).create();
        list.setOnItemClickListener((parent,view,pos,id)->{
            Models.Category found=filtered.get(pos);dialog.dismiss();choose(found);int dest=categories.indexOf(found);strip.scrollToPosition(dest);
            strip.post(()->focusChip(dest,dest));
        });
        filter.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int a,int n,int after){}
            public void afterTextChanged(Editable e){}
            public void onTextChanged(CharSequence s,int a,int b,int c){
                String term=s.toString().trim().toLowerCase(Locale.ROOT);filtered.clear();
                for(Models.Category cat:categories)if(name(cat).toLowerCase(Locale.ROOT).contains(term))filtered.add(cat);
                adapter.notifyDataSetChanged();list.setSelection(0);
            }
        });
        dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);
        dialog.show();list.requestFocus();
    }
}
