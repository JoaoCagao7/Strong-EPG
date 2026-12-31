package net.streamnova.tv;

import android.app.Dialog;
import android.content.SharedPreferences;
import android.view.*;
import android.widget.*;
import java.util.*;
import java.util.function.Consumer;

/** A profile owns its local layout and named shelves. Only title IDs are stored. */
final class LibraryTools extends TvDesign {
    private final MainActivity host;
    private final WatchHistory history;
    private final String account;
    LibraryTools(MainActivity host,WatchHistory history){
        super(host);this.host=host;this.history=history;account=host.watchAccount();
    }
    private boolean active(){
        return !host.isFinishing()&&!host.isDestroyed()&&account.equals(host.watchAccount());
    }
    void personalize(){
        String[] keys={"resumeFirst","shortcutsFirst","homeResume","homeStars","homeRecent"};
        String[] names={"Spotlight","First row","Continue Watching","My favourites","Recently watched"};
        boolean[] state=new boolean[keys.length];
        for(int i=0;i<keys.length;i++){
            state[i]=history.settings.getBoolean(keys[i]+"/"+account,i>=2);
            String value=i==0?(state[i]?"Continue Watching":"Sports priority"):
                i==1?(state[i]?"Shortcuts":"Continue Watching"):state[i]?"Shown":"Hidden";
            names[i]+="    ·    "+value;
        }
        List<String> available=history.unfinished();
        List<String> rows=new ArrayList<>(Arrays.asList(names));
        if(!available.isEmpty())rows.add("Clear Continue Watching  ("+available.size()+")");
        SettingsPanel.choose(host,"Personalize Home",rows.toArray(new String[0]),-1,i->{
            if(!active())return;
            if(i==keys.length){confirmClear(host::refreshHome);return;}
            SharedPreferences.Editor edit=history.settings.edit().putBoolean(keys[i]+"/"+account,!state[i]);
            if((i==0&&!state[i])||(i==1&&state[i]))edit.putBoolean("homeResume/"+account,true);
            edit.apply();host.refreshHome();
        });
    }
    void confirmClear(Runnable refresh){
        List<String> keys=history.unfinished();
        if(keys.isEmpty())return;
        SettingsPanel.choose(host,"Clear Continue Watching?",new String[]{"Cancel","Clear this profile  ("+keys.size()+")  ·  Keep progress"},-1,i->{
            if(i!=1||!active())return;
            history.dismiss(keys);refresh.run();Glass.notice(host,"Row cleared. Your saved progress is still available.");
        });
    }
    void homeTitle(String key,String name,boolean resume){
        boolean movie=key.startsWith("Movie/");
        String save=movie?(history.favourite(key)?"Remove from favourites":"Add to favourites"):"Save to collection";
        List<String> actions=new ArrayList<>(Arrays.asList("View details",save));
        if(resume){
            actions.add("Remove from Continue Watching");
            actions.add("Clear Continue Watching…");
        }else actions.add("Remove from recently watched");
        TitleMenu.show(host,name,actions,false,(d,i)->{
            if(!active())return;
            if(i==0)host.openMedia(key,false);
            else if(i==1&&movie){
                if(host.mirrored())return;
                history.toggle(key);
                Glass.notice(host,history.favourite(key)?"Added to movie favourites":"Removed from movie favourites");
            }else if(i==1)membership(key,()->{});
            else if(i==3)confirmClear(host::refreshHome);
            else{
                if(resume)history.dismiss(Collections.singletonList(key));else history.forget(key);
                host.refreshHome();
            }
        });
    }
    private String prefix(String type){return "collection/"+type+"/";}
    private List<String> names(String type){
        List<String> names=new ArrayList<>();
        String prefix=prefix(type);
        for(String k:history.store.getAll().keySet())if(k.startsWith(prefix))names.add(k.substring(prefix.length()));
        Collections.sort(names,String.CASE_INSENSITIVE_ORDER);
        return names;
    }
    Set<String> members(String type,String name){
        return new HashSet<>(history.store.getStringSet(prefix(type)+name,Collections.emptySet()));
    }
    void membership(String key,Runnable refresh){
        if(!key.startsWith("Series/"))return;
        String type="Series";
        List<String> names=names(type);
        List<String> rows=new ArrayList<>();
        rows.add("＋   New collection");
        for(String name:names)rows.add((members(type,name).contains(key)?"✓   ":"＋   ")+name);
        SettingsPanel.choose(host,"Save to collection",rows.toArray(new String[0]),-1,i->{
            if(!active())return;
            if(i==0){
                rename(type,"",Collections.singleton(key),n->{refresh.run();Glass.notice(host,"Saved to "+n);});
                return;
            }
            String name=names.get(i-1);
            Set<String> items=members(type,name);
            boolean adding=items.add(key);
            if(!adding)items.remove(key);
            history.store.edit().putStringSet(prefix(type)+name,items).apply();
            refresh.run();Glass.notice(host,(adding?"Saved to ":"Removed from ")+name);
        });
    }
    void browse(String type,Consumer<String> choose){
        List<String> names=names(type);
        List<String> rows=new ArrayList<>(names);
        rows.add("＋   New collection");
        if(!names.isEmpty())rows.add("Manage collections");
        SettingsPanel.choose(host,"Series collections",rows.toArray(new String[0]),-1,i->{
            if(!active())return;
            if(i<names.size())choose.accept(names.get(i));
            else if(i==names.size())rename(type,"",Collections.emptySet(),choose);
            else SettingsPanel.choose(host,"Manage collections",names.toArray(new String[0]),-1,j->{
                String name=names.get(j);
                SettingsPanel.choose(host,name,new String[]{"Rename","Delete collection…"},-1,k->{
                    if(!active())return;
                    if(k==0)rename(type,name,members(type,name),choose);
                    else SettingsPanel.choose(host,"Delete "+name+"?",new String[]{"Cancel","Delete collection  ·  Keep titles"},-1,x->{
                        if(x!=1||!active())return;
                        history.store.edit().remove(prefix(type)+name).apply();choose.accept("");
                    });
                });
            });
        });
    }
    private void rename(String type,String old,Set<String> items,Consumer<String> done){
        Dialog d=new Dialog(host);d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout pane=column();pane.setPadding(dp(21),dp(18),dp(21),dp(20));
        pane.setBackground(Glass.surface(host,0xff32242c,0xff100e14,0x66ffffff,22));
        pane.addView(label(old.isEmpty()?"New collection":"Rename collection",22,WHITE,true),-1,dp(40));
        EditText input=new EditText(host);input.setSingleLine();input.setTextColor(WHITE);input.setHintTextColor(MIST);
        input.setHint("Collection name");input.setText(old);input.setSelectAllOnFocus(true);
        input.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(28)});
        input.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_DONE);
        pane.addView(input,-1,dp(54));
        TextView hint=label("Saved on this TV for this profile",14,MIST,false);pane.addView(hint,-1,dp(37));
        Runnable save=()->{
            if(!active()||!d.isShowing())return;
            String name=input.getText().toString().trim();
            if(name.isEmpty()){hint.setText("Enter a collection name");return;}
            for(String n:names(type))if(!n.equals(old)&&n.equalsIgnoreCase(name)){
                hint.setText("That name is already in use");return;
            }
            SharedPreferences.Editor edit=history.store.edit();
            if(!old.isEmpty())edit.remove(prefix(type)+old);
            edit.putStringSet(prefix(type)+name,items).apply();
            d.dismiss();done.accept(name);
        };
        TextView button=action("Save collection",save);Glass.pill(button,true);pane.addView(button,-1,dp(44));
        input.setOnEditorActionListener((v,id,event)->{
            if(id!=android.view.inputmethod.EditorInfo.IME_ACTION_DONE)return false;
            save.run();return true;
        });
        d.setContentView(pane);d.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
        d.show();d.getWindow().setLayout(dp(410),-2);input.requestFocus();
    }
}
