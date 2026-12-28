package net.streamnova.tv;

import android.app.*;
import android.content.*;
import android.net.Uri;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;
import org.json.*;
import net.streamnova.tv.LibraryPage.Entry;

/** Private preview. Nothing is scanned until the administrator enables it. */
final class FamilyFeed {
    static final long SIX_HOURS=21600000L;
    static final int SAVE=8761,OPEN=8762;
    static final java.util.regex.Pattern FAMILY=java.util.regex.Pattern.compile("(?i)\\b(kids|family|nickelodeon|dreamworks)\\b");
    final MainActivity host;
    final HouseMenu menu;
    final TvHouse home;
    final XtreamClient api;
    final ExecutorService io;
    final File cache;
    volatile boolean closed,working;
    private volatile JSONObject rules;
    private String rulesKey;
    private long revision=-1;
    FamilyFeed(MainActivity h,HouseMenu m,XtreamClient client,ExecutorService worker){
        host=h;menu=m;home=m.home;api=client;io=worker;
        cache=new File(h.getFilesDir(),"family-"+home.account+".json");
    }
    static boolean due(long last,long now){return last<=0||last>now||now-last>=SIX_HOURS;}
    static String key(Entry e)throws Exception{
        String s=e.type+"\u001f"+e.name.trim()+"\u001f"+e.groupName.trim();
        byte[] b=java.security.MessageDigest.getInstance("SHA-256").digest(s.getBytes(StandardCharsets.UTF_8));
        StringBuilder out=new StringBuilder();
        for(byte v:b)out.append(Integer.toHexString((v&255)+256).substring(1));
        return out.toString();
    }
    static int level(Entry e,JSONObject rules){
        try{
            if(!KidsRules.allowed(e))return 4;
            JSONArray rule=rules.optJSONArray(key(e));
            if(rule==null)return 5;
            int band=rule.getInt(0);String y=rule.getString(1);
            String actual=KidsRules.year(e);
            if(!actual.isEmpty()&&!actual.equals(y))return 5;
            return KidsRules.valid(band)?band:5;
        }catch(Exception bad){return 5;}
    }
    synchronized JSONObject approvals()throws Exception{
        String k=home.scope("main");long at=home.meta.getLong("revision193/"+k,0);
        if(rules==null||!k.equals(rulesKey)||revision!=at){
            rules=new JSONObject(home.meta.getString("approved193/"+k,"{}"));rulesKey=k;revision=at;
        }
        return rules;
    }
    synchronized void install(JSONObject release)throws Exception{
        JSONObject next=release.getJSONObject("rules");
        String k=home.scope("main");long at=release.getLong("at");
        if(release.getInt("version")!=1||next.length()!=release.getInt("count")||home.mirror()||at<=home.meta.getLong("revision193/"+k,0)||at>System.currentTimeMillis()+86400000L)throw new IOException();
        for(String id:Household.keys(next)){
            JSONArray rule=next.getJSONArray(id);
            if(!id.matches("[a-f0-9]{64}")||!KidsRules.valid(rule.getInt(0))||!rule.getString(1).matches("([0-9]{4})?"))throw new IOException();
        }
        TvHouse.commit(home.meta.edit().putString("approved193/"+k,next.toString()).putLong("revision193/"+k,at));rules=next;rulesKey=k;revision=at;
    }
    void inform(String s){host.runOnUiThread(()->{if(!closed)menu.toast(s);});}
    void tick(){
        if(closed||working||!home.ready()||home.mirror()||!home.meta.getBoolean("scan192",false))return;
        if(due(home.meta.getLong("last192",0),System.currentTimeMillis()))scan(false);
    }
    void show(){
        if(home.mirror()||closed)return;
        boolean enabled=home.meta.getBoolean("scan192",false);
        long last=home.meta.getLong("last192",0);
        String when=last==0?"No completed scan":java.text.DateFormat.getDateTimeInstance().format(new Date(last));
        new AlertDialog.Builder(host).setTitle("Family catalogue • Preview")
            .setItems(new String[]{(enabled?"Disable":"Enable")+" six-hour scans on this TV","Scan now   •   "+when,
                "Save title list for Parent Review","Load approved list from Parent Review"},(d,n)->{
                if(n==0){
                    if(enabled){home.meta.edit().putBoolean("scan192",false).apply();return;}
                    new AlertDialog.Builder(host).setTitle("Enable catalogue scans?")
                        .setMessage("This TV checks family titles every six hours while StreamNova is active and catches up on reopen. Only title metadata is saved. Use Parent Review to approve new titles.")
                        .setNegativeButton("Cancel",null).setPositiveButton("Enable",(a,i)->{home.meta.edit().putBoolean("scan192",true).apply();tick();}).show();
                }else if(n==1)scan(true);
                else try{
                    if(n==2&&!cache.exists()){menu.toast("Run a scan first.");return;}
                    Intent pick=new Intent(n==2?Intent.ACTION_CREATE_DOCUMENT:Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("application/json");
                    if(n==2)pick.putExtra(Intent.EXTRA_TITLE,"StreamNova-titles.json");
                    host.startActivityForResult(pick,n==2?SAVE:OPEN);
                }catch(Exception e){menu.toast("A system file picker is required.");}
            }).show();
    }
    void scan(boolean manual){
        if(working||closed)return;
        working=true;if(manual)menu.toast("Checking movies and series…");
        io.execute(()->{
            File tmp=new File(cache+".new");
            try{
                JSONArray entries=new JSONArray();
                for(boolean movies:new boolean[]{true,false}){
                    if(closed)return;
                    CategorySettings settings=new CategorySettings(host,home.scope("main")+(movies?"/movies":"/series"));
                    List<Models.Category> groups=api.mediaGroups(movies);
                    if(groups.isEmpty())throw new IOException();
                    Catalogue.Data data=new Catalogue.Data(api.catalog(movies),groups,System.currentTimeMillis());
                    int start=entries.length();
                    for(Entry e:data.titles){
                        if(!FAMILY.matcher(e.groupName).find()||settings.hidden(e.category)||!KidsRules.allowed(e))continue;
                        entries.put(new JSONObject(KidsRules.report(e)));
                    }
                    if(entries.length()==start)throw new IOException();
                }
                if(closed)return;
                try(FileOutputStream out=new FileOutputStream(tmp)){out.write(entries.toString().getBytes(StandardCharsets.UTF_8));out.getFD().sync();}
                if(!tmp.renameTo(cache))throw new IOException();
                home.meta.edit().putLong("last192",System.currentTimeMillis()).apply();
                if(manual)inform(entries.length()+" listings ready to export.");
            }catch(Exception e){if(manual)inform("Scan failed. Previous list kept.");}
            finally{tmp.delete();working=false;}
        });
    }
    void file(int request,Uri uri){
        if(closed||uri==null||!"content".equals(uri.getScheme()))return;
        io.execute(()->{
            try(InputStream in=request==SAVE?new FileInputStream(cache):host.getContentResolver().openInputStream(uri);
                OutputStream out=request==SAVE?host.getContentResolver().openOutputStream(uri,"wt"):new ByteArrayOutputStream()){
                int size=0,n;byte[] b=new byte[8192];
                while((n=in.read(b))!=-1){size+=n;if(size>10000000)throw new IOException();out.write(b,0,n);}
                if(request==OPEN&&!closed)install(new JSONObject(out.toString()));
                inform(request==SAVE?"Title list saved":"Approved list loaded");
            }catch(Exception e){inform("Could not transfer this file.");}
        });
    }
}
