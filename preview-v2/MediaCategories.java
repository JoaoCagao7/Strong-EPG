package net.streamnova.tv;

import android.app.Dialog;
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
    private final int firstProvider;
    private final String trendLabel;
    private static final String SHELF="@library/";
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
    MediaCategories(MainActivity activity,boolean movies,CategorySettings prefs,Selection callback,Runnable enterPosters,View hero){
        super(activity);trendLabel=movies?"Trending movies":"Trending series";this.activity=activity;this.prefs=prefs;selection=callback;this.enterPosters=enterPosters;this.hero=hero;
        selected=SHELF+"Discover";categories.add(new Models.Category(selected,"Discover"));
        categories.add(new Models.Category("",movies?"All movies":"All series"));
        for(String name:new String[]{"Favourites",movies?"Recently Added":"Recently Updated","Continue Watching","Recently watched"})
            categories.add(new Models.Category(SHELF+name,name));
        if(!movies)categories.add(new Models.Category(SHELF+"Collections","Collections"));
        firstProvider=categories.size();
        root=new LinearLayout(activity){
            @Override public boolean dispatchKeyEvent(KeyEvent e){
                if(handleRemote(e))return true;
                return super.dispatchKeyEvent(e);
            }
        };
        browseButton=action("Browse all",this::browse);
        root.setBackground(Glass.surface(context,0x902d2c35,0x880c0a11,0x40ffffff,28));
        root.setPadding(dp(4),dp(4),dp(4),dp(4));Glass.pill(browseButton,false);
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
        int dest=(onStrip?cursor:-1)+(key==KeyEvent.KEYCODE_DPAD_RIGHT?1:-1);
        if(dest< -1)activity.focusActiveTab();
        else if(dest<0)browseButton.requestFocus();
        else if(dest<categories.size())focusChip(dest);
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
    void load(List<Models.Category> source,boolean popular,boolean trending){
        categories.removeIf(c->c.id.equals(SHELF+"Trending"));
        categories.subList(firstProvider,categories.size()).clear();
        if(trending)categories.add(1,new Models.Category(SHELF+"Trending",trendLabel));
        categories.addAll(prefs.ordered(source,false));
        if(popular)categories.add(new Models.Category(SHELF+"Popular","Popular"));

        chips.notifyDataSetChanged();
    }
    private String named="";
    void selectNamed(String name){
        named=name;selected=SHELF+(name.isEmpty()?"Discover":"Collections");
        chips.notifyDataSetChanged();focusSelected();
    }
    private String name(Models.Category cat){
        if(cat.id.equals(SHELF+"Collections")&&cat.id.equals(selected)&&!named.isEmpty())return "Collections   ·   "+named;
        return cat.id.equals(SHELF+"Trending")?trendLabel:cat.id.startsWith(SHELF)?shelfName(cat.id):(prefs.starred(cat.id)?"★  ":"")+prefs.name(cat);}
    private void choose(Models.Category cat){
        if(cat.id.equals(SHELF+"Collections")){selection.choose(cat.id);return;}
        if(selected.equals(SHELF+"Collections"))chips.notifyDataSetChanged();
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
        text.setTextColor(highlighted?INK:active?WHITE:MIST);
        text.setBackground(highlighted?Glass.surface(context,WHITE,0xffe7e6e8,WHITE,24):
            active?Glass.surface(context,0xc59b1a38,0x9d521424,Glass.RED,24):null);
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
        Dialog dialog=new Dialog(activity,android.R.style.Theme_Material_NoActionBar);
        Window window=dialog.getWindow();
        window.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(0x00000000));
        window.clearFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);
        window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        window.setDimAmount(.65f);window.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);
        window.setWindowAnimations(0);
        LinearLayout panel=column();panel.setPadding(dp(22),dp(16),dp(22),dp(12));
        panel.setBackgroundColor(0xff101016);
        TextView brand=label("STREAMNOVA",12,ICE,true);brand.setLetterSpacing(.18f);
        panel.addView(brand,-1,dp(23));
        panel.addView(label("Browse all categories",24,WHITE,true),-1,dp(46));
        EditText filter=new EditText(activity);
        filter.setSingleLine();filter.setTextSize(16);filter.setTextColor(WHITE);filter.setHintTextColor(MIST);
        filter.setHint("Find a category");focus(filter,TILE);filter.setPadding(dp(14),0,dp(12),0);
        filter.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);
        panel.addView(filter,-1,dp(42));
        ListView list=new ListView(activity);list.setDivider(null);list.setDividerHeight(dp(4));
        list.setSelector(shape(0xffa81231,WHITE));list.setPadding(dp(3),dp(10),dp(3),dp(8));
        list.setClipToPadding(false);list.setVerticalScrollBarEnabled(true);
        panel.addView(list,new LinearLayout.LayoutParams(-1,0,1));
        TextView empty=label("No matching categories",16,MIST,false);
        panel.addView(empty,new LinearLayout.LayoutParams(-1,0,1));list.setEmptyView(empty);
        panel.addView(action("Close",dialog::dismiss),dp(100),dp(36));
        dialog.setContentView(panel);
        dialog.setCanceledOnTouchOutside(true);
        filter.setOnEditorActionListener((v,k,e)->{
            if(list.getCount()>0)list.requestFocus();
            android.view.inputmethod.InputMethodManager keyboard=(android.view.inputmethod.InputMethodManager)activity.getSystemService(android.content.Context.INPUT_METHOD_SERVICE);
            if(keyboard!=null)keyboard.hideSoftInputFromWindow(filter.getWindowToken(),0);
            return true;
        });
        List<Models.Category> groups=new ArrayList<>();groups.add(categories.get(0));
        if(categories.get(1).id.equals(SHELF+"Trending"))groups.add(categories.get(1));
        for(boolean pinned:new boolean[]{true,false})
            for(Models.Category c:categories.subList(firstProvider,categories.size()))
                if(!c.id.startsWith(SHELF)&&prefs.starred(c.id)==pinned)groups.add(c);
        List<Models.Category> filtered=new ArrayList<>(groups);
        BaseAdapter adapter=new BaseAdapter(){
            public int getCount(){return filtered.size();}
            public Models.Category getItem(int i){return filtered.get(i);}
            public long getItemId(int i){return i;}
            public View getView(int i,View reuse,ViewGroup parent){
                TextView text=reuse==null?label("",17,WHITE,false):(TextView)reuse;
                Models.Category cat=getItem(i);
                text.setPadding(dp(13),0,dp(13),0);text.setMinHeight(dp(41));
                text.setMaxLines(2);text.setText(name(cat));text.setTextSize(15);
                text.setCompoundDrawablesWithIntrinsicBounds(0,0,selected.equals(cat.id)?android.R.drawable.checkbox_on_background:0,0);
                return text;
            }
        };
        list.setAdapter(adapter);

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
        dialog.show();
        window.setLayout(dp(Math.min(420,activity.getResources().getConfiguration().screenWidthDp*47/100)),-1);
        if(!TvPerformance.reduceMotion(activity)){
            panel.setTranslationX(-dp(130));panel.setAlpha(.35f);panel.animate().translationX(0).alpha(1f).setDuration(165).start();
        }
        list.requestFocus();
        for(int i=0;i<groups.size();i++)if(selected.equals(groups.get(i).id)){list.setSelection(i);break;}
    }
}
