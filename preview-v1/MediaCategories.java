package net.streamnova.tv;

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
    private final ImageButton search;
    private final int firstProvider;
    private static final String SHELF="@library/";
    private int returnCursor;
    static String shelfName(String id){return id.startsWith(SHELF)?id.substring(SHELF.length()):"";}
    private final View hero;
    private final CategorySettings prefs;
    private final Selection selection;
    private final RecyclerView strip;
    private final TextView browseButton;
    private final List<Models.Category> categories=new ArrayList<>();
    private final Chips chips=new Chips();
    private String selected="";
    private int cursor;
    MediaCategories(MainActivity activity,boolean movies,CategorySettings prefs,Selection callback,Runnable enterPosters,Runnable findTitle,View hero){
        super(activity);this.activity=activity;this.prefs=prefs;selection=callback;this.enterPosters=enterPosters;this.hero=hero;
        categories.add(new Models.Category("",movies?"All movies":"All series"));
        for(String name:new String[]{"Favourites",movies?"Recently Added":"Recently Updated","Continue Watching","Recently watched"})
            categories.add(new Models.Category(SHELF+name,name));
        firstProvider=categories.size();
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
        // TV focus belongs to the permanent row. Individual chip views may be recycled
        // while the remote is held, so their attachment must never own the cursor.
        strip.setFocusableInTouchMode(true);strip.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
        strip.setContentDescription(name(categories.get(0)));
        strip.setOnFocusChangeListener((v,has)->redraw(cursor));
        strip.setOnClickListener(v->choose(categories.get(cursor)));
        root.addView(strip,new LinearLayout.LayoutParams(0,-1,1));
        search=new ImageButton(activity);
        search.setImageResource(android.R.drawable.ic_menu_search);
        search.setColorFilter(WHITE);search.setContentDescription("Find a title");
        focus(search,INK);search.setOnClickListener(v->findTitle.run());
        root.addView(search,dp(42),-1);
    }
    void focusSearch(){
        returnCursor=cursor;
        search.requestFocus();
    }
    void showFavourites(){
        selected=SHELF+"Favourites";chips.notifyDataSetChanged();strip.scrollToPosition(0);
    }
    private boolean handleRemote(KeyEvent e){
        int key=e.getKeyCode();
        boolean onStrip=strip.hasFocus();
        if(onStrip&&(key==KeyEvent.KEYCODE_DPAD_CENTER||key==KeyEvent.KEYCODE_ENTER||key==KeyEvent.KEYCODE_NUMPAD_ENTER)){
            if(e.getAction()==KeyEvent.ACTION_UP&&!e.isCanceled())strip.performClick();
            return true;
        }
        if(key!=KeyEvent.KEYCODE_DPAD_LEFT&&key!=KeyEvent.KEYCODE_DPAD_RIGHT
                &&key!=KeyEvent.KEYCODE_DPAD_UP&&key!=KeyEvent.KEYCODE_DPAD_DOWN)return false;
        if(e.getAction()!=KeyEvent.ACTION_DOWN)return true;
        if(key==KeyEvent.KEYCODE_DPAD_UP){
            if(browseButton.hasFocus()||hero==null||!hero.requestFocus())activity.focusActiveTab();
            return true;
        }
        if(key==KeyEvent.KEYCODE_DPAD_DOWN){
            enterPosters.run();
            return true;
        }
        if(search.hasFocus()){
            if(key==KeyEvent.KEYCODE_DPAD_LEFT)focusChip(returnCursor);
            return true;
        }
        int dest=(onStrip?cursor:-1)+(key==KeyEvent.KEYCODE_DPAD_RIGHT?1:-1);
        if(dest< -1)activity.focusActiveTab();
        else if(dest<0)browseButton.requestFocus();
        else if(dest==categories.size())focusSearch();
        else focusChip(dest);
        return true;
    }
    private void focusChip(int index){
        int previous=cursor;cursor=index;
        strip.setContentDescription(name(categories.get(cursor)));
        strip.requestFocus();redraw(previous);redraw(cursor);strip.scrollToPosition(cursor);
    }
    private void redraw(int index){
        RecyclerView.ViewHolder holder=strip.findViewHolderForAdapterPosition(index);
        if(holder instanceof Chip)style(((Chip)holder).text,index);
    }
    void focusSelected(){
        for(int i=0;i<categories.size();i++)if(categories.get(i).id.equals(selected)){focusChip(i);return;}
        initialFocus();
    }
    void reset(){
        selected="";cursor=0;strip.setContentDescription(name(categories.get(0)));
        chips.notifyDataSetChanged();strip.scrollToPosition(0);
    }
    void initialFocus(){browseButton.requestFocus();}
    void load(List<Models.Category> source){
        categories.subList(firstProvider,categories.size()).clear();
        categories.addAll(prefs.ordered(source,false));
        for(String name:new String[]{"Popular","Trending"})categories.add(new Models.Category(SHELF+name,name));
        chips.notifyDataSetChanged();
    }
    private String name(Models.Category cat){return cat.id.startsWith(SHELF)?shelfName(cat.id):(prefs.starred(cat.id)?"★  ":"")+prefs.name(cat);}
    private void choose(Models.Category cat){
        selected=cat.id;
        for(int i=0;i<strip.getChildCount();i++){
            View child=strip.getChildAt(i);int position=strip.getChildAdapterPosition(child);
            if(position!=RecyclerView.NO_POSITION)style((TextView)child,position);
        }
        selection.choose(selected);
    }
    private void style(TextView text,int index){
        boolean highlighted=strip.hasFocus()&&cursor==index;
        boolean active=selected.equals(categories.get(index).id);
        text.setSelected(active);
        text.setTextColor(active||highlighted?WHITE:MIST);
        android.graphics.drawable.Drawable base=shape(highlighted?FOCUS:0,highlighted?WHITE:0);
        if(active){
            android.graphics.drawable.LayerDrawable bg=new android.graphics.drawable.LayerDrawable(
                new android.graphics.drawable.Drawable[]{base,shape(0xffed173b,0)});
            bg.setLayerInset(1,dp(13),dp(34),dp(13),dp(1));text.setBackground(bg);
        }else text.setBackground(base);
    }
    private final class Chip extends RecyclerView.ViewHolder{
        final TextView text;
        Chip(TextView view){super(view);text=view;}
    }
    private final class Chips extends RecyclerView.Adapter<Chip>{
        public int getItemCount(){return categories.size();}
        public Chip onCreateViewHolder(ViewGroup parent,int type){
            TextView text=label("",14,WHITE,true);text.setFocusable(false);text.setSingleLine();text.setGravity(Gravity.CENTER);
            text.setPadding(dp(10),0,dp(10),0);text.setMaxWidth(dp(230));
            RecyclerView.LayoutParams lp=new RecyclerView.LayoutParams(-2,-1);lp.leftMargin=dp(5);text.setLayoutParams(lp);
            return new Chip(text);
        }
        public void onBindViewHolder(Chip h,int position){
            Models.Category cat=categories.get(position);h.text.setText(name(cat));
            style(h.text,position);
            h.text.setOnClickListener(v->{int index=h.getBindingAdapterPosition();if(index!=RecyclerView.NO_POSITION){focusChip(index);choose(categories.get(index));}});
        }
    }
    private void browse(){
        LinearLayout panel=column();panel.setPadding(dp(18),0,dp(18),0);
        EditText filter=new EditText(activity);filter.setSingleLine();filter.setHint("Find a category");panel.addView(filter);
        ListView list=new ListView(activity);panel.addView(list,-1,dp(262));
        List<Models.Category> groups=new ArrayList<>();groups.add(categories.get(0));
        groups.addAll(categories.subList(firstProvider,categories.size()));
        List<Models.Category> filtered=new ArrayList<>(groups);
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
            Models.Category found=filtered.get(pos);dialog.dismiss();focusChip(categories.indexOf(found));choose(found);
        });
        filter.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int a,int n,int after){}
            public void afterTextChanged(Editable e){}
            public void onTextChanged(CharSequence s,int a,int b,int c){
                String term=s.toString().trim().toLowerCase(Locale.ROOT);filtered.clear();
                for(Models.Category cat:groups)if(name(cat).toLowerCase(Locale.ROOT).contains(term))filtered.add(cat);
                adapter.notifyDataSetChanged();list.setSelection(0);
            }
        });
        dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);
        dialog.show();list.requestFocus();
    }
}
