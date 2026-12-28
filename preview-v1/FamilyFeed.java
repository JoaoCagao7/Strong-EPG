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
    static final String SERVICE="https://streamnova-family-pairing.caringheron65.chatgpt.site/preview";
    private volatile boolean polling;
    private JSONObject post(JSONObject request)throws Exception{
        java.net.HttpURLConnection c=(java.net.HttpURLConnection)new java.net.URL(SERVICE).openConnection();
        try{
            c.setRequestMethod("POST");c.setDoOutput(true);c.setInstanceFollowRedirects(false);
            c.setConnectTimeout(10000);c.setReadTimeout(25000);c.setUseCaches(false);
            c.setRequestProperty("Content-Type","application/json");
            byte[] bytes=request.toString().getBytes(StandardCharsets.UTF_8);
            if(bytes.length>1550000)throw new IOException();
            c.setFixedLengthStreamingMode(bytes.length);
            try(OutputStream out=c.getOutputStream()){out.write(bytes);}
            int code=c.getResponseCode();
            if(code==403)throw new SecurityException();
            if(code!=200)throw new IOException();
            try(InputStream in=c.getInputStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){
                byte[] buffer=new byte[8192];int n;
                while((n=in.read(buffer))!=-1){
                    if(n+out.size()>1550000)throw new IOException();
                    out.write(buffer,0,n);
                }
                return new JSONObject(out.toString("UTF-8"));
            }
        }finally{c.disconnect();}
    }
    void pair(){
        if(home.mirror()||closed||working||polling){inform("Try again after the current check.");return;}
        android.widget.EditText input=new android.widget.EditText(host);
        input.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        input.setHint("12-digit pairing code");
        input.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(12)});
        new AlertDialog.Builder(host).setTitle("Pair with Parent Review")
            .setMessage("Choose Pair TV on your private dashboard. This TV will send family title names, years, categories and types every six hours while the app is active. It will receive your published approvals. No login or watch history is sent.")
            .setView(input).setNegativeButton("Cancel",null).setPositiveButton("Pair",(d,n)->{
                String code=input.getText().toString().trim();
                if(!code.matches("[0-9]{12}")){inform("Enter all 12 digits.");return;}
                polling=true;
                io.execute(()->{
                    try{
                        byte[] bytes=new byte[32];new java.security.SecureRandom().nextBytes(bytes);
                        String key=android.util.Base64.encodeToString(bytes,android.util.Base64.URL_SAFE|android.util.Base64.NO_PADDING|android.util.Base64.NO_WRAP);
                        if(!post(new JSONObject().put("action","claim").put("token",key).put("code",code)).getBoolean("paired"))throw new IOException();
                        if(closed)return;
                        TvHouse.commit(home.meta.edit().putString("scanner192",key).putBoolean("scan192",true).remove("last192"));
                        inform("Paired. Checking for titles…");
                    }catch(Exception ex){inform("Pairing failed. Check your connection and request a fresh code.");}
                    finally{polling=false;host.runOnUiThread(this::tick);}
                });
            }).show();
    }
    void tick(){
        if(closed||working||polling||!home.ready()||home.mirror())return;
        String token=home.meta.getString("scanner192","");
        boolean enabled=home.meta.getBoolean("scan192",false);
        boolean dueNow=due(home.meta.getLong("last192",0),System.currentTimeMillis());
        if(token.isEmpty()){if(enabled&&dueNow)scan(false,0);return;}
        polling=true;
        io.execute(()->{
            try{
                long rev=home.meta.getLong("revision193/"+home.scope("main"),0);
                JSONObject update=post(new JSONObject().put("action","poll").put("token",token).put("after",rev));
                if(closed||home.mirror())return;
                if(update.optJSONObject("release")!=null)install(update.getJSONObject("release"));
                long asked=update.optLong("asked",0);
                if(enabled&&(dueNow||asked>0))host.runOnUiThread(()->scan(false,asked));
            }catch(SecurityException revoked){
                home.meta.edit().remove("scanner192").putBoolean("scan192",false).apply();
                inform("Parent Review disconnected.");
            }catch(Exception offline){/* Retain previous approvals and retry next cycle. */}
            finally{polling=false;}
        });
    }
    void show(){
        if(home.mirror()||closed)return;
        boolean enabled=home.meta.getBoolean("scan192",false);
        long last=home.meta.getLong("last192",0);
        String when=last==0?"No completed scan":java.text.DateFormat.getDateTimeInstance().format(new Date(last));
        new AlertDialog.Builder(host).setTitle("Family catalogue • Preview")
            .setItems(new String[]{(home.meta.contains("scanner192")?"Replace pairing":"Pair with Parent Review"),(enabled?"Disable":"Enable")+" six-hour scans on this TV","Scan now   •   "+when,
                "Save title list for Parent Review","Load approved list from Parent Review"},(d,n)->{
                if(n==0){pair();return;}
                n--;
                if(n==0){
                    if(enabled){home.meta.edit().putBoolean("scan192",false).apply();return;}
                    new AlertDialog.Builder(host).setTitle("Enable catalogue scans?")
                        .setMessage("This TV checks family titles every six hours while StreamNova is active and catches up on reopen. A paired TV sends only family title metadata to Parent Review. Use Parent Review to approve new titles.")
                        .setNegativeButton("Cancel",null).setPositiveButton("Enable",(a,i)->{home.meta.edit().putBoolean("scan192",true).apply();tick();}).show();
                }else if(n==1)scan(true,0);
                else try{
                    if(n==2&&!cache.exists()){menu.toast("Run a scan first.");return;}
                    Intent pick=new Intent(n==2?Intent.ACTION_CREATE_DOCUMENT:Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("application/json");
                    if(n==2)pick.putExtra(Intent.EXTRA_TITLE,"StreamNova-titles.json");
                    host.startActivityForResult(pick,n==2?SAVE:OPEN);
                }catch(Exception e){menu.toast("A system file picker is required.");}
            }).show();
    }
    void scan(boolean manual,long asked){
        if(working||closed||home.mirror())return;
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
                        if(e.groupName==null||!FAMILY.matcher(e.groupName).find()||settings.hidden(e.category)||!KidsRules.allowed(e))continue;
                        JSONObject listing=new JSONObject(KidsRules.report(e));listing.remove("imdb");
                        if(e.name.length()<=300&&e.groupName.length()<=300)entries.put(listing);
                    }
                    if(entries.length()==start)throw new IOException();
                }
                if(closed)return;
                try(FileOutputStream out=new FileOutputStream(tmp)){out.write(entries.toString().getBytes(StandardCharsets.UTF_8));out.getFD().sync();}
                if(!tmp.renameTo(cache))throw new IOException();
                String token=home.meta.getString("scanner192","");
                if(!token.isEmpty()&&!home.mirror()&&!closed){
                    if(!post(new JSONObject().put("action","upload").put("asked",asked).put("token",token).put("listings",entries)).getBoolean("ok"))throw new IOException();
                }
                home.meta.edit().putLong("last192",System.currentTimeMillis()).apply();
                if(manual||asked>0)inform(entries.length()+(token.isEmpty()?" listings ready to export.":" listings sent to Parent Review."));
            }catch(Exception e){if(manual||asked>0)inform("Scan or upload failed. Retrying on the next check.");}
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
