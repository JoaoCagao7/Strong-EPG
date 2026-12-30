package net.streamnova.tv;

import android.app.Dialog;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.view.*;
import android.widget.*;
import java.util.*;
import java.util.concurrent.*;
import org.json.JSONObject;

final class HouseMenu {
    static final String SERVICE="https://streamnova-household-test.caringheron65.chatgpt.site";
    private final MainActivity host;
    final TvHouse home;
    private Household client;
    private static final ExecutorService io=Executors.newSingleThreadExecutor();
    private boolean syncing,opening;
    private volatile boolean closed;
    private Dialog dialog;
    private LinearLayout panel;
    private Runnable onStart;
    private final Handler timer=new Handler(Looper.getMainLooper());
    private final Runnable cycle=new Runnable(){
        public void run(){
            if(closed)return;
            if(home.ready()&&!home.role().equals("off")&&dialog==null)sync("auto");
            timer.postDelayed(this,120000);
        }
    };
    HouseMenu(MainActivity host,String account){this.host=host;home=new TvHouse(host,account);}
    void resume(){timer.removeCallbacks(cycle);timer.postDelayed(cycle,1500);}
    void pause(){timer.removeCallbacks(cycle);}
    void dismiss(){if(dialog!=null){dialog.dismiss();dialog=null;}}
    void close(){closed=true;pause();dismiss();client=null;}
    String scope(){return home.scope(home.selected());}
    void toast(String message){Toast.makeText(host,message,Toast.LENGTH_LONG).show();}
    boolean locked(){
        if(!home.mirror())return false;
        toast("Change this on your primary TV.");return true;
    }
    int dp(int n){return Math.round(n*host.getResources().getDisplayMetrics().density);}
    GradientDrawable tile(int fill,int line){
        return Glass.surface(host,fill,android.graphics.Color.rgb(android.graphics.Color.red(fill)/2,android.graphics.Color.green(fill)/2,android.graphics.Color.blue(fill)/2),line==0?0x38ffffff:line,15);
    }
    TextView text(String title,int size,int color,boolean bold){
        TextView t=new TextView(host);t.setText(title);t.setTextSize(size);t.setTextColor(color);
        if(bold)t.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        t.setPadding(0,dp(4),0,dp(5));panel.addView(t,new LinearLayout.LayoutParams(-1,-2));return t;
    }
    void page(String title,Runnable back){
        dismiss();
        dialog=new Dialog(host,android.R.style.Theme_Material_NoActionBar_Fullscreen);
        dialog.setCancelable(false);
        dialog.setOnKeyListener((d,k,e)->{
            if(k!=KeyEvent.KEYCODE_BACK)return false;
            if(e.getAction()==KeyEvent.ACTION_UP&&!syncing){
                if(back!=null)back.run();else if(opening)host.finish();else dismiss();
            }
            return true;
        });
        ScrollView scroll=new ScrollView(host);scroll.setFillViewport(true);scroll.setBackgroundColor(0x57000000);
        panel=new LinearLayout(host);panel.setOrientation(LinearLayout.VERTICAL);panel.setGravity(Gravity.CENTER_VERTICAL);
        int pad=Math.max(dp(30),(host.getResources().getDisplayMetrics().widthPixels-dp(660))/2);
        panel.setPadding(pad,dp(26),pad,dp(26));scroll.addView(panel);
        FrameLayout backplate=new FrameLayout(host);backplate.setBackground(Glass.ambient(host));
        scroll.setBackgroundColor(0);backplate.addView(scroll,-1,-1);
        dialog.setContentView(backplate);Glass.entrance(panel);
        boolean portraits=title.startsWith("Who")||title.contains("profile")&& !title.startsWith("Profiles");
        LinearLayout brand=new TvDesign(host).wordmark(18);
        LinearLayout.LayoutParams place=new LinearLayout.LayoutParams(-2,dp(42));
        if(portraits)place.gravity=Gravity.CENTER_HORIZONTAL;
        panel.addView(brand,place);
        TextView heading=text(title,title.startsWith("Who")?43:32,0xffffffff,true);
        heading.setLetterSpacing(-.03f);if(portraits)heading.setGravity(Gravity.CENTER);
    }
    void note(String s){text(s,17,0xffd3d6df,false);}
    void present(View first){dialog.show();first.requestFocus();}
    TextView action(String s,Runnable click){
        TextView b=text(s,17,0xffffffff,true);b.setGravity(Gravity.CENTER_VERTICAL);
        b.setPadding(dp(18),dp(10),dp(18),dp(10));b.setMinHeight(dp(48));
        ((LinearLayout.LayoutParams)b.getLayoutParams()).topMargin=dp(8);
        b.setFocusable(true);b.setBackground(tile(0xff24262e,0));
        b.setOnFocusChangeListener((v,f)->v.setBackground(tile(f?0xffb61330:0xff24262e,f?0xffffa6b4:0)));
        b.setOnClickListener(v->{if(!syncing)click.run();else toast("Sync in progress");});return b;
    }
    void start(Runnable ready){
        opening=true;onStart=ready;
        if(!home.ready()){memo();return;}
        try{if(home.profiles().length()>1)picker();else enter();}
        catch(Exception e){failed("Could not open profiles. Restart StreamNova.");}
    }
    void enter(){
        if(!home.ready()) {memo();return;}
        dismiss();
        if(opening){opening=false;Runnable next=onStart;onStart=null;next.run();}
        else host.houseChanged(true);
        if(!home.role().equals("off"))timer.postDelayed(()->{if(!closed&&dialog==null)sync("auto");},1000);
    }
    void memo(){
        page("Set up your TVs",null);
        note("Using more than one TV? Set up one Primary TV first. Sign in with the same StreamNova account on each other TV and choose Secondary TV.");
        note("The primary controls profiles, categories, favourites and shared settings. Watch history and resume points sync both ways. Single TV keeps everything on this device.");
        present(action("I understand",()->{home.meta.edit().putBoolean("read191",true).apply();roles();}));
    }
    void roles(){
        page("Choose this TV’s role",opening?this::memo:this::show);
        note("Use Primary TV first if you have more than one device. You can change setup in Settings under Account.");
        TextView first=action("Single TV",()->local(false));
        action("Primary TV",()->local(true));
        action("Secondary TV",()->{
            page("Connect to your primary TV",this::roles);
            note("This TV will use the primary TV’s profiles and settings. Its current local setup and history stay in a backup. Choose the matching profile after connecting.");
            present(action("Connect and choose profile",()->sync("link")));
        });
        present(first);
    }
    void local(boolean primary){
        if(home.meta.getBoolean("named191",false)){finishLocal(primary);return;}
        edit("main",primary,true);
    }
    void finishLocal(boolean primary){
        if(primary){sync("create");return;}
        try{home.confirm(home.selected());enter();}catch(Exception e){failed("Could not save setup.");}
    }
    private boolean saveFocus(View[] marks){for(View v:marks)if(v.hasFocus())return false;return true;}
    void edit(String id,boolean primary,boolean initial){
        edit(id,primary,initial,this::show);
    }
    void edit(String id,boolean primary,boolean initial,Runnable cancel){
        if(!initial&&(syncing||home.mirror())){toast(syncing?"Sync in progress":"Edit profiles on your primary TV.");return;}
        page(initial?"Create your profile":id==null?"Add a profile":"Edit your profile",initial?this::roles:cancel);
        EditText name=new EditText(host);name.setSingleLine(true);name.setHint("Profile name");name.setContentDescription("Profile name");
        name.setTextColor(0xffffffff);name.setHintTextColor(0xffc5c6cd);name.setTextSize(19);
        name.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(24)});
        name.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_DONE);
        panel.addView(name,new LinearLayout.LayoutParams(-1,dp(54)));
        int[] choice={-1};
        if(!initial&&id!=null)try{name.setText(home.profiles().getString(id));name.setSelection(name.length());choice[0]=Math.max(0,Math.min(Avatar.names.length-1,home.avatars().optInt(id,0)));}catch(Exception ignored){}
        name.setBackground(Glass.surface(host,0xb52e2b37,0xba15151a,0x5dffffff,18));
        name.setPadding(dp(18),0,dp(18),0);
        TextView hint=text("Choose a portrait",15,0xffefedf2,true);
        hint.setGravity(Gravity.CENTER);
        ImageView[] marks=new ImageView[Avatar.names.length];
        Runnable paint=()->{
            for(int i=0;i<marks.length;i++){
                ImageView mark=marks[i];boolean selected=i==choice[0];
                mark.setBackground(Glass.surface(host,selected?Glass.RED:0x12000000,selected?0xff97021a:0x15000000,
                    mark.hasFocus()?0xffffffff:selected?Glass.RED:0x30ffffff,55));
                mark.setSelected(selected);mark.setAlpha(mark.hasFocus()||selected?1f:.87f);
                if(mark.hasFocus())hint.setText(Avatar.names[i]);
            }
            if(choice[0]>=0&&saveFocus(marks))hint.setText(Avatar.names[choice[0]]+"   ✓");
        };
        int size=Math.min(78,(host.getResources().getConfiguration().screenWidthDp-84)/8);
        for(int r=0;r<2;r++){
            LinearLayout row=new LinearLayout(host);row.setGravity(Gravity.CENTER);
            panel.addView(row,-1,dp(size+7));
            for(int j=0;j<8;j++){
                int i=r*8+j;
                ImageView mark=marks[i]=new ImageView(host);mark.setImageDrawable(new Avatar(host,i,size-8));
                mark.setPadding(dp(4),dp(4),dp(4),dp(4));mark.setScaleType(ImageView.ScaleType.FIT_XY);
                mark.setId(View.generateViewId());mark.setFocusable(true);mark.setContentDescription(Avatar.names[i]);
                if(android.os.Build.VERSION.SDK_INT>=26)mark.setDefaultFocusHighlightEnabled(false);
                LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(dp(size),dp(size));
                lp.setMargins(dp(2),0,dp(2),0);row.addView(mark,lp);
            }
        }
        TextView save=action("Save profile",()->{
            if(name.getText().toString().trim().isEmpty()){name.setError("Enter a profile name");name.requestFocus();return;}
            if(choice[0]<0){toast("Choose an avatar first.");marks[0].requestFocus();return;}
            try{home.saveProfile(id,name.getText().toString(),choice[0]);}
            catch(Exception e){name.setError("Choose a unique name up to 24 characters");name.requestFocus();return;}
            if(initial)finishLocal(primary);else enter();
        });save.setId(View.generateViewId());
        save.setGravity(Gravity.CENTER);save.setOnFocusChangeListener((v,on)->{v.setBackground(Glass.surface(host,on?0xffff425b:0xc12a2630,on?0xffbf0022:0xcf11131b,0x4fffffff,28));paint.run();});
        name.setNextFocusDownId(marks[Math.max(0,choice[0])].getId());
        for(int i=0;i<marks.length;i++){
            final int n=i;marks[i].setOnFocusChangeListener((b,f)->paint.run());
            marks[i].setOnClickListener(b->{choice[0]=n;paint.run();save.requestFocus();});
            marks[i].setNextFocusDownId(save.getId());
        }
        // A single-line EditText can consume the D-pad before focus search runs.
        // Keep the keyboard closed on entry. Select the field to start typing.
        dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN
                |WindowManager.LayoutParams.SOFT_INPUT_ADJUST_PAN);
        Runnable toAvatar=()->{
            android.view.inputmethod.InputMethodManager ime=(android.view.inputmethod.InputMethodManager)
                    host.getSystemService(android.content.Context.INPUT_METHOD_SERVICE);
            if(ime!=null)ime.hideSoftInputFromWindow(name.getWindowToken(),0);
            marks[Math.max(0,choice[0])].requestFocusFromTouch();
        };
        name.setOnEditorActionListener((view,action,event)->{
            if(action!=android.view.inputmethod.EditorInfo.IME_ACTION_DONE)return false;
            toAvatar.run();return true;
        });
        View.OnKeyListener arrows=(view,key,event)->{
            boolean move=event.getAction()==KeyEvent.ACTION_DOWN && event.getRepeatCount()==0;
            if(view==name&&key==KeyEvent.KEYCODE_DPAD_DOWN){
                if(move)toAvatar.run();
                return true;
            }
            if(view==save&&key==KeyEvent.KEYCODE_DPAD_UP){
                if(move)toAvatar.run();
                return true;
            }
            for(int i=0;i<marks.length;i++){
                if(view!=marks[i])continue;
                View target;
                switch(key){
                    case KeyEvent.KEYCODE_DPAD_LEFT: target=marks[Math.max(0,i-1)];break;
                    case KeyEvent.KEYCODE_DPAD_RIGHT: target=marks[Math.min(marks.length-1,i+1)];break;
                    case KeyEvent.KEYCODE_DPAD_UP: target=i>=8?marks[i-8]:name;break;
                    case KeyEvent.KEYCODE_DPAD_DOWN: target=i<8?marks[i+8]:save;break;
                    default: return false;
                }
                if(move)target.requestFocus();
                return true;
            }
            return false;
        };
        name.setOnKeyListener(arrows);save.setOnKeyListener(arrows);
        for(ImageView mark:marks)mark.setOnKeyListener(arrows);
        paint.run();present(name);
    }
    void picker(){picker(this::show);}
    void picker(Runnable cancel){
        try{
            page("Who’s watching?",opening?null:cancel);
            JSONObject profiles=home.profiles(),avatars=home.avatars();
            List<String> ids=Household.keys(profiles);ids.remove("main");ids.add(0,"main");
            TextView first=null;
            LinearLayout people=new LinearLayout(host);people.setGravity(Gravity.CENTER);
            panel.addView(people,-1,dp(196));
            int side=Math.min(113,(Math.min(660,host.getResources().getConfiguration().screenWidthDp-60)/ids.size())-17);
            TvDesign ui=new TvDesign(host);
            for(String id:ids){
                int icon=avatars.optInt(id,0);
                TextView b=ui.action(profiles.getString(id),()->{
                    try{home.confirm(id);enter();if(BuildConfig.DEBUG)android.util.Log.i("NovaRender","Profile confirmed");}catch(Exception e){toast("Could not select profile.");}
                });
                b.setGravity(Gravity.CENTER);b.setMaxLines(1);b.setTextSize(18);b.setPadding(0,dp(6),0,dp(6));
                Avatar face=new Avatar(host,icon,side);b.setCompoundDrawables(null,face,null,null);
                b.setCompoundDrawablePadding(dp(11));b.setBackground(null);
                b.setTextColor(0xffcbc8cd);b.setOnFocusChangeListener((v,f)->{
                    b.setTextColor(f?0xffffffff:0xffcbc8cd);
                    face.highlight(f);b.invalidate();
                });ui.spotlight(b);
                LinearLayout.LayoutParams cell=new LinearLayout.LayoutParams(dp(side+9),dp(side+58));
                cell.setMargins(dp(4),0,dp(4),0);people.addView(b,cell);
                if(first==null||id.equals(home.selected()))first=b;
            }
            LinearLayout manage=new LinearLayout(host);
            if(!home.mirror()){
                manage.setGravity(Gravity.CENTER);panel.addView(manage,-1,dp(52));
                if(ids.size()<TvHouse.MAX)ui.item(manage,ui.action("+   Add profile",()->edit(null,false,false)),161,39);
                ui.item(manage,ui.action("Edit my profile",()->edit(home.selected(),false,false)),161,39);
                for(int i=0;i<manage.getChildCount();i++)Glass.pill((TextView)manage.getChildAt(i),false);
            }
            // Route keys at the window boundary so the enclosing ScrollView
            // cannot consume OK or move focus away from a profile.
            final View initial=first;
            dialog.setOnKeyListener((d,key,e)->{
                if(BuildConfig.DEBUG)android.util.Log.i("NovaRender","Picker input "+key+" "+e.getAction());
                if(key==KeyEvent.KEYCODE_BACK){
                    if(e.getAction()==KeyEvent.ACTION_UP){if(opening)host.finish();else cancel.run();}
                    return true;
                }
                View current=panel.findFocus();
                if(current==null||current.getParent()!=people&&current.getParent()!=manage)current=initial;
                if(key==KeyEvent.KEYCODE_DPAD_CENTER||key==KeyEvent.KEYCODE_ENTER||key==KeyEvent.KEYCODE_NUMPAD_ENTER){
                    if(e.getAction()==KeyEvent.ACTION_UP&&!e.isCanceled())current.performClick();
                    return true;
                }
                if(key!=KeyEvent.KEYCODE_DPAD_LEFT&&key!=KeyEvent.KEYCODE_DPAD_RIGHT&&
                        key!=KeyEvent.KEYCODE_DPAD_UP&&key!=KeyEvent.KEYCODE_DPAD_DOWN)return false;
                if(e.getAction()!=KeyEvent.ACTION_DOWN)return true;
                LinearLayout row=current.getParent()==people?people:manage;
                int index=row.indexOfChild(current);
                if(key==KeyEvent.KEYCODE_DPAD_RIGHT)index++;
                if(key==KeyEvent.KEYCODE_DPAD_LEFT)index--;
                if(key==KeyEvent.KEYCODE_DPAD_DOWN&&manage.getChildCount()>0)row=manage;
                if(key==KeyEvent.KEYCODE_DPAD_UP)row=people;
                row.getChildAt(Math.min(row.getChildCount()-1,Math.max(0,index))).requestFocusFromTouch();
                return true;
            });
            present(first);
        }catch(Exception e){failed("Could not read profiles.");}
    }
    void show(){
        if(opening){picker();return;}
        try{
            page("Profiles and TV sync",null);
            note((home.mirror()?"Secondary TV":home.role().equals("primary")?"Primary TV":"Single TV")+"   •   "+home.profiles().getString(home.selected()));
            TextView first=action("Switch profile",this::picker);
            if(!home.mirror()){
                if(home.profiles().length()<TvHouse.MAX)action("Add profile",()->edit(null,false,false));
                action("Edit current profile",()->edit(home.selected(),false,false));
            }else note("Add or edit profiles on the primary TV.");
            if(home.role().equals("off"))action("Set up TV sync",this::memo);
            else action("Sync now",()->sync("now"));
            if(home.mirror())action("Disconnect secondary TV",()->{
                page("Restore this TV?",this::show);
                note("Your original local setup and history will return. This does not change the primary TV.");
                present(action("Disconnect and restore",()->{
                    try{home.restore();if(home.ready())enter();else{opening=true;onStart=()->host.houseChanged(true);memo();}}
                    catch(Exception e){failed("Cannot restore the original setup.");}
                }));
            });
            present(first);
        }catch(Exception e){toast("Could not open profiles.");}
    }
    void failed(String reason){
        if(closed)return;
        page("TV setup",null);note(reason);
        present(action("Continue",()->{if(!home.ready())roles();else if(opening)picker();else show();}));
    }
    void playbackPaused(String account){
        if(!closed&&!home.role().equals("off")&&scope().equals(account))sync("playback");
    }
    private void sync(String mode){
        boolean playback=mode.equals("playback"),auto=mode.equals("auto")||playback,create=mode.equals("create"),link=mode.equals("link");
        if(syncing||closed)return;
        if(auto&&(opening||dialog!=null))return;
        if(android.os.Build.VERSION.SDK_INT<26){if(!auto)failed("TV sync needs Android 8 or newer. Choose Single TV to continue.");return;}
        CredentialVault.Credentials login=new CredentialVault(host).load();
        if(login==null){if(!auto)failed("Sign in before syncing TVs.");return;}
        if(!auto){
            page("Connecting your TV…",null);note("Checking your household settings. Please wait.");
            dialog.show();
        }
        syncing=true;
        io.execute(()->{
            try{
                if(closed)return;
                Household.Snapshot local=home.snapshot();
                if(link)local=new Household.Snapshot(local.layout,new JSONObject(),0);
                final Household.Snapshot before=local;
                if(client==null)client=new Household(login.user,login.password,new Household.Remote(SERVICE));
                String owner=home.meta.getString("primaryKey",null);
                if(create&&owner==null){owner=Household.secret();TvHouse.commit(home.meta.edit().putString("primaryKey",owner));}
                if(!create&&!home.role().equals("primary"))owner=null;

                if(closed)return;
                Household.Snapshot result=client.sync(local,owner,create);
                host.runOnUiThread(()->{
                    syncing=false;if(closed||playback)return;
                    try{

                        Household.Snapshot now=home.snapshot();
                        if(!create&&!link&&(!now.history.toString().equals(before.history.toString())||!now.layout.toString().equals(before.layout.toString()))){
                            if(!auto)failed("Local changes kept. Sync again.");return;
                        }
                        if(link||create||result.rev>before.rev||!result.history.toString().equals(before.history.toString())||
                                !result.layout.toString().equals(before.layout.toString())){
                            home.apply(result,link);
                            if(create){
                                TvHouse.commit(home.meta.edit().putString("role","primary").putBoolean("set191",true));
                                enter();return;
                            }
                            if(link){picker();return;}
                            host.houseChanged(false);
                        }
                        if(!auto){dismiss();toast("Sync complete");}
                    }catch(Exception error){if(!auto)failed("Could not apply sync. Check your local backup.");}
                });
            }catch(Exception error){
                host.runOnUiThread(()->{
                    syncing=false;
                    if(!closed&&!auto)failed(error instanceof Household.Conflict?"A primary TV already exists or another TV just synced. Choose Secondary TV or try again.":link?"Could not connect. Set up the primary TV first and use the same account. Your local setup is unchanged.":"Sync unavailable. Retry or use Single TV for now.");
                });
            }
        });
    }
}
