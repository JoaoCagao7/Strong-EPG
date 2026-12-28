package net.streamnova.tv;

import android.app.Dialog;
import android.app.AlertDialog;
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
            if(host.family!=null)host.family.tick();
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
        GradientDrawable b=new GradientDrawable();b.setCornerRadius(dp(10));b.setColor(fill);
        if(line!=0)b.setStroke(dp(2),line);return b;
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
        ScrollView scroll=new ScrollView(host);scroll.setFillViewport(true);scroll.setBackgroundColor(0xff0c0d11);
        panel=new LinearLayout(host);panel.setOrientation(LinearLayout.VERTICAL);panel.setGravity(Gravity.CENTER_VERTICAL);
        int pad=Math.max(dp(30),(host.getResources().getDisplayMetrics().widthPixels-dp(660))/2);
        panel.setPadding(pad,dp(26),pad,dp(26));scroll.addView(panel);dialog.setContentView(scroll);
        text("STREAMNOVA   /   HOUSEHOLD",14,0xffff5269,true);
        text(title,30,0xffffffff,true);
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
    static final String[] icons={"★","◆","●","▲","♥","☀"};
    static final String[] iconNames={"Star","Diamond","Circle","Peak","Heart","Sun"};
    static final int[] colors={0xffa92a49,0xff3055aa,0xff027366,0xff7243a3,0xffbc412a,0xff966400};
    boolean protectedHome(){return home.meta.contains(home.lockKey());}
    int level(){return home.band(home.selected());}
    private void pin(String first,Runnable ok,Runnable cancel){
        boolean setup=!protectedHome();
        EditText field=new EditText(host);
        field.setInputType(android.text.InputType.TYPE_CLASS_NUMBER|android.text.InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        field.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(4)});
        new AlertDialog.Builder(host).setTitle(!setup?"Parent PIN":first==null?"Create a four-digit parent PIN":"Confirm parent PIN")
            .setView(field).setOnCancelListener(d->cancel.run()).setNegativeButton("Cancel",(d,i)->cancel.run())
            .setPositiveButton("Continue",(d,i)->{
                String code=field.getText().toString();
                if(!code.matches("[0-9]{4}")||(first!=null&&!first.equals(code))){
                    toast("Check the four digits and try again.");cancel.run();return;
                }
                if(setup&&first==null){pin(code,ok,cancel);return;}
                if(home.meta.getLong("retry",0)>System.currentTimeMillis()){
                    toast("Please wait before trying again.");cancel.run();return;
                }
                String key=home.lockKey(),stored=home.meta.getString(key,"");
                io.execute(()->{
                    try{
                        String salt=setup?UUID.randomUUID().toString():stored.split(":")[0];
                        javax.crypto.spec.PBEKeySpec spec=new javax.crypto.spec.PBEKeySpec(code.toCharArray(),
                            salt.getBytes(java.nio.charset.StandardCharsets.UTF_8),150000,256);
                        byte[] hash=javax.crypto.SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();
                        spec.clearPassword();
                        String proof=salt+":"+android.util.Base64.encodeToString(hash,android.util.Base64.NO_WRAP);
                        host.runOnUiThread(()->{
                            if(closed||host.isFinishing())return;
                            if(!key.equals(home.lockKey())||!stored.equals(home.meta.getString(key,""))){cancel.run();return;}
                            if(setup||java.security.MessageDigest.isEqual(stored.getBytes(java.nio.charset.StandardCharsets.UTF_8),proof.getBytes(java.nio.charset.StandardCharsets.UTF_8))){
                                if(home.meta.edit().putString(key,proof).remove("attempts").remove("retry").commit())ok.run();
                                else cancel.run();
                            }else{
                                int n=home.meta.getInt("attempts",0)+1;
                                home.meta.edit().putInt("attempts",n).putLong("retry",n<5?0:System.currentTimeMillis()+60000).apply();
                                toast("Incorrect PIN");cancel.run();
                            }
                        });
                    }catch(Exception e){host.runOnUiThread(()->{if(!closed){toast("PIN unavailable");cancel.run();}});}
                });
            }).show();
    }
    void kids(){
        note("Create an adult profile first. Add Kids profiles and a parent PIN in Settings under Account.");
    }
    void addKid(){
        Runnable choose=()->{
            page("Choose a Kids profile",this::show);
            note("Each age group includes the younger groups. Unknown titles stay hidden.");
            TextView first=action("Little Kids   •   G",()->edit(null,false,false,1));
            action("Kids   •   PG",()->edit(null,false,false,2));
            action("Older Kids   •   PG-13",()->edit(null,false,false,3));
            present(first);
        };
        pin(null,choose,()->{});
    }
    void start(Runnable ready){
        opening=true;onStart=ready;
        if(!home.ready()){memo();return;}
        try{if(protectedHome()||home.profiles().length()>1)picker();else enter();}
        catch(Exception e){failed("Could not open profiles. Restart StreamNova.");}
    }
    void enter(){
        if(!home.ready()) {memo();return;}
        dismiss();
        if(host.family!=null)host.family.tick();
        if(opening){opening=false;Runnable next=onStart;onStart=null;next.run();}
        else host.houseChanged(true);
        if(!home.role().equals("off"))timer.postDelayed(()->{if(!closed&&dialog==null)sync("auto");},1000);
    }
    void memo(){
        page("Set up your TVs",null);
        note("Using more than one TV? Set up one Primary TV first. Sign in with the same StreamNova account on each other TV and choose Secondary TV.");
        note("The primary controls profiles, categories, favourites and shared settings. Watch history and resume points sync both ways. Single TV keeps everything on this device.");
        kids();
        present(action("I understand",()->{home.meta.edit().putBoolean("read191",true).apply();roles();}));
    }
    void roles(){
        page("Choose this TV’s role",opening?this::memo:this::show);
        note("Use Primary TV first if you have more than one device. You can change setup in Settings under Account.");
        TextView first=action("Single TV",()->local(false));
        action("Primary TV",()->local(true));
        action("Secondary TV",()->{
            page("Connect to your primary TV",this::roles);
            note("This TV will use the primary TV’s profiles and settings. Its current local setup and history stay in a backup. Choose the matching adult profile after connecting.");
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
    void edit(String id,boolean primary,boolean initial){edit(id,primary,initial,0);}
    void edit(String id,boolean primary,boolean initial,int age){
        page(age>0?KidsRules.NAMES[age]:initial?"Create your adult profile":id==null?"Add an adult profile":"Edit your profile",initial?this::roles:this::show);
        if(age==0)kids();else note("Choose a name and avatar. The parent PIN protects access to older profiles.");
        EditText name=new EditText(host);name.setSingleLine(true);name.setHint("Profile name");name.setContentDescription("Profile name");
        name.setTextColor(0xffffffff);name.setHintTextColor(0xffc5c6cd);name.setTextSize(19);
        name.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(24)});
        name.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_DONE);
        panel.addView(name,new LinearLayout.LayoutParams(-1,dp(54)));
        int[] choice={-1};
        if(!initial&&id!=null)try{name.setText(home.profiles().getString(id));choice[0]=home.avatars().optInt(id,0);}catch(Exception ignored){}
        TextView hint=text("Choose an avatar",16,0xffe2e3ee,true);
        LinearLayout row=new LinearLayout(host);panel.addView(row,new LinearLayout.LayoutParams(-1,dp(58)));
        TextView[] marks=new TextView[icons.length];
        Runnable paint=()->{
            for(int i=0;i<marks.length;i++){
                TextView mark=marks[i];mark.setBackground(tile(colors[i],mark.hasFocus()?0xffffffff:i==choice[0]?0xffffc974:0));
                mark.setSelected(i==choice[0]);mark.setAlpha(mark.hasFocus()||i==choice[0]?1f:.73f);
            }
            hint.setText(choice[0]<0?"Choose an avatar":"Avatar   •   "+iconNames[choice[0]]);
        };
        for(int i=0;i<marks.length;i++){
            TextView mark=marks[i]=new TextView(host);mark.setText(icons[i]);mark.setTextSize(27);mark.setGravity(Gravity.CENTER);
            mark.setId(View.generateViewId());mark.setTextColor(0xffffffff);mark.setFocusable(true);mark.setContentDescription(iconNames[i]);
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-1,1);lp.setMargins(dp(3),dp(3),dp(3),dp(3));row.addView(mark,lp);
        }
        TextView save=action("Save profile",()->{
            if(name.getText().toString().trim().isEmpty()){toast("Enter a profile name.");name.requestFocus();return;}
            if(choice[0]<0){toast("Choose an avatar first.");marks[0].requestFocus();return;}
            try{home.saveProfile(id,name.getText().toString(),choice[0],age);}
            catch(Exception e){toast("Use a unique name of up to 24 characters.");return;}
            if(initial)finishLocal(primary);else enter();
        });save.setId(View.generateViewId());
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
                    case KeyEvent.KEYCODE_DPAD_UP: target=name;break;
                    case KeyEvent.KEYCODE_DPAD_DOWN: target=save;break;
                    default: return false;
                }
                if(move)target.requestFocus();
                return true;
            }
            return false;
        };
        name.setOnKeyListener(arrows);save.setOnKeyListener(arrows);
        for(TextView mark:marks)mark.setOnKeyListener(arrows);
        paint.run();present(name);
    }
    boolean isPicking(){return opening;}
    void picker(){
        try{
            boolean child=level()!=0;
            page("Who’s watching?",opening?null:child?this::dismiss:this::show);
            JSONObject profiles=home.profiles(),avatars=home.avatars();
            List<String> ids=Household.keys(profiles);ids.remove("main");ids.add(0,"main");
            int min=4;
            for(String id:ids)if(KidsRules.valid(home.band(id)))min=Math.min(min,home.band(id));
            final int youngest=min==4?0:min;
            TextView first=null;
            for(String id:ids){
                int icon=avatars.optInt(id,0),target=home.band(id);
                boolean gate=KidsRules.needsPin(protectedHome(),opening,level(),youngest,target);
                String label=icons[icon]+"     "+profiles.getString(id)+(target==0?"":"   •   "+KidsRules.NAMES[target])+(gate?"   •   PIN":"");
                TextView b=action(label,()->{
                    Runnable choose=()->{
                        try{home.confirm(id);enter();}catch(Exception e){toast("Could not select profile.");}
                    };
                    if(gate)pin(null,choose,()->{});else choose.run();
                });
                if(first==null||id.equals(home.selected()))first=b;
            }
            if(!home.mirror()&&ids.size()<TvHouse.MAX&&!protectedHome())action("+ Add adult profile",()->edit(null,false,false));
            present(first);
        }catch(Exception e){failed("Could not read profiles.");}
    }
    void show(){
        if(opening||level()!=0){picker();return;}
        try{
            page("Profiles and TV sync",null);
            note((home.mirror()?"Secondary TV":home.role().equals("primary")?"Primary TV":"Single TV")+"   •   "+home.profiles().getString(home.selected()));
            TextView first=action("Switch profile",this::picker);
            if(!home.mirror()){
                if(home.profiles().length()<TvHouse.MAX)action("Add adult profile",()->edit(null,false,false));
                if(home.profiles().length()<TvHouse.MAX)action("Add Kids profile",this::addKid);
                action("Edit current profile",()->edit(home.selected(),false,false));
            }else note("Add or edit profiles on the primary TV.");
            if(home.role().equals("off"))action("Set up TV sync",()->{if(protectedHome())pin(null,this::memo,()->{});else memo();});
            else action("Sync now",()->sync("now"));
            if(home.mirror())action("Disconnect secondary TV",()->{
                page("Restore this TV?",this::show);
                note("Your original local setup and history will return. This does not change the primary TV.");
                present(action("Disconnect and restore",()->{
                    try{home.restore();if(home.ready()){opening=true;onStart=()->host.houseChanged(true);picker();}else{opening=true;onStart=()->host.houseChanged(true);memo();}}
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
                            boolean hadPin=protectedHome();
                            home.apply(result,link);
                            if(!link&&!hadPin&&protectedHome()){
                                opening=true;onStart=()->host.houseChanged(true);picker();return;
                            }
                            if(create){
                                TvHouse.commit(home.meta.edit().putString("role","primary").putBoolean("set191",true));
                                enter();return;
                            }
                            if(link){opening=true;onStart=()->host.houseChanged(true);picker();return;}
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
