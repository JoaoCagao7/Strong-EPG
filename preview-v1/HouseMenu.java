package net.streamnova.tv;

import android.app.AlertDialog;
import android.os.Handler;
import android.os.Looper;
import android.widget.*;
import java.util.*;
import java.util.concurrent.*;
import org.json.JSONObject;

final class HouseMenu {
    private static final String SERVICE="https://streamnova-household-test.caringheron65.chatgpt.site";
    private final MainActivity host;
    final TvHouse home;
    private Household client;
    private static final ExecutorService io=Executors.newSingleThreadExecutor();
    private boolean syncing;
    private volatile boolean closed;
    private final Handler timer=new Handler(Looper.getMainLooper());
    private final Runnable cycle=new Runnable(){
        public void run(){
            if(closed)return;
            if(!home.role().equals("off"))sync("auto");
            timer.postDelayed(this,120000);
        }
    };
    HouseMenu(MainActivity host,String account){this.host=host;home=new TvHouse(host,account);}
    void resume(){timer.removeCallbacks(cycle);timer.postDelayed(cycle,1500);}
    void pause(){timer.removeCallbacks(cycle);}
    void close(){closed=true;pause();client=null;}
    String scope(){return home.scope(home.selected());}
    void toast(String message){Toast.makeText(host,message,Toast.LENGTH_LONG).show();}
    boolean locked(){
        if(!home.mirror())return false;
        toast("Change this on your primary TV.");return true;
    }
    void picker(boolean startup){
        try{
            JSONObject list=home.profiles();
            if(startup&&list.length()==1)return;
            List<String> ids=Household.keys(list);ids.remove("main");ids.add(0,"main");
            List<String> labels=new ArrayList<>();
            for(String id:ids)labels.add(list.getString(id));
            if(!home.mirror()&&ids.size()<6)labels.add("+ Add profile");
            new AlertDialog.Builder(host).setTitle("Who’s watching?").setCancelable(!startup)
                .setItems(labels.toArray(new String[0]),(dialog,index)->{
                    if(index<ids.size()){home.select(ids.get(index));host.houseChanged(true);return;}
                    EditText name=new EditText(host);name.setHint("Profile name");name.setSingleLine();
                    new AlertDialog.Builder(host).setTitle("Add profile").setView(name)
                        .setNegativeButton("Cancel",(d,i)->picker(startup))
                        .setOnCancelListener(d->picker(startup))
                        .setPositiveButton("Create",(d,i)->{
                            try{home.add(name.getText().toString());host.houseChanged(true);}
                            catch(Exception e){toast("Choose a unique name up to 24 characters.");picker(startup);}
                        }).show();
                }).show();
        }catch(Exception e){toast("Profiles unavailable");}
    }
    void show(){
        List<String> choices=new ArrayList<>();choices.add("Switch or add profile");
        if(home.role().equals("off")){
            choices.add("Make this the primary TV");choices.add("Mirror the primary TV");
        }else{
            choices.add("Sync now");
            if(home.mirror())choices.add("Disconnect and restore local setup");
        }
        String state=home.mirror()?"Mirrored TV":home.role().equals("primary")?"Primary TV":"Sync off";
        new AlertDialog.Builder(host).setTitle("Household  •  "+state)
            .setItems(choices.toArray(new String[0]),(d,i)->{
                if(syncing){toast("Sync in progress");return;}
                if(i==0){picker(false);return;}
                if(!home.role().equals("off")&&i==1){sync("now");return;}
                boolean restore=home.mirror();
                String message=restore?"Restore the original setup and history on this TV? Other TVs will keep their current data.":
                    i==1?"Use this TV’s categories, favourites and shared settings for this household? Watch history syncs both ways.":
                    "Keep the original setup as a backup, copy the primary TV’s setup, and merge the latest watch progress for Home? Other local profiles stay in the backup.";
                new AlertDialog.Builder(host).setTitle(choices.get(i)).setMessage(message)
                    .setNegativeButton("Cancel",null).setPositiveButton("Continue",(x,y)->{
                        if(restore){
                            try{home.restore();host.houseChanged(true);}catch(Exception e){toast("Unable to restore backup");}
                        }else sync(i==1?"create":"link");
                    }).show();
            }).show();
    }
    void playbackPaused(String account){
        if(!closed&&!home.role().equals("off")&&scope().equals(account))sync("playback");
    }
    private void sync(String mode){
        boolean playback=mode.equals("playback"),auto=mode.equals("auto")||playback,create=mode.equals("create"),link=mode.equals("link");
        if(syncing||closed)return;
        if(android.os.Build.VERSION.SDK_INT<26){if(!auto)toast("This preview needs Android 8 or newer for sync.");return;}
        CredentialVault.Credentials login=new CredentialVault(host).load();
        if(login==null)return;
        if(!auto)toast("Connecting to the sync preview…");
        syncing=true;
        io.execute(()->{
            try{
                if(closed)return;
                Household.Snapshot local=home.snapshot();
                if(client==null)client=new Household(login.user,login.password,new Household.Remote(SERVICE));
                String owner=home.meta.getString("primaryKey",null);
                if(create&&owner==null){owner=Household.secret();TvHouse.commit(home.meta.edit().putString("primaryKey",owner));}
                if(!create&&!home.role().equals("primary"))owner=null;

                if(closed)return;
                Household.Snapshot result=client.sync(local,owner,create);
                host.runOnUiThread(()->{
                    syncing=false;if(closed||playback)return;
                    try{
                        if(create)TvHouse.commit(home.meta.edit().putString("role","primary"));
                        Household.Snapshot now=home.snapshot();
                        if(!now.history.toString().equals(local.history.toString())||!now.layout.toString().equals(local.layout.toString())){
                            if(!auto)toast("Local changes kept. Sync again.");return;
                        }
                        if(link||create||result.rev>local.rev||!result.history.toString().equals(local.history.toString())||
                                !result.layout.toString().equals(local.layout.toString())){
                            home.apply(result,link);host.houseChanged(link||create);
                        }
                        if(!auto)toast("Sync complete");
                    }catch(Exception error){toast("Could not apply sync. Check your local backup.");}
                });
            }catch(Exception error){
                host.runOnUiThread(()->{
                    syncing=false;
                    if(!closed&&!auto)toast(error instanceof Household.Conflict?"Primary already set or another TV updated first.":"Sync preview unavailable. Local setup retained.");
                });
            }
        });
    }
}
