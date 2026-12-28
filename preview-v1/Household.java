package net.streamnova.tv;

import org.json.JSONObject;
import java.util.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.security.*;
import javax.crypto.*;
import javax.crypto.spec.*;

/** Optimistic sync. Only encrypted layout and history cross the network. */
final class Household {
    static final String MAIN="main";
    static final String[] TITLE={"recent","last","label","queued","name","category","art","removed"};
    static final String[] MEDIA={"position","done","length","changed"};
    static List<String> keys(JSONObject obj){
        List<String> list=new ArrayList<>();
        for(Iterator<String> it=obj.keys();it.hasNext();)list.add(it.next());
        Collections.sort(list);return list;
    }
    static JSONObject copy(JSONObject obj)throws Exception{return new JSONObject(obj.toString());}
    static long time(JSONObject a,String key){
        return Math.max(a.optLong("recent/"+key),a.optLong("removed/"+key));
    }
    // Older releases only stamped the parent title and the most recently played episode.
    static JSONObject normalized(JSONObject raw)throws Exception{
        JSONObject a=copy(raw);
        for(String k:keys(a))if(k.startsWith("recent/")){
            String title=k.substring(7),media=a.optString("last/"+title,title);
            if(!a.has("changed/"+media))a.put("changed/"+media,a.getLong(k));
        }
        return a;
    }
    static void replace(JSONObject to,JSONObject from,String id,String[] fields)throws Exception{
        for(String field:fields){
            String k=field+"/"+id;
            if(from.has(k))to.put(k,from.get(k));else to.remove(k);
        }
    }
    /** Ties favour the committed version. A later restart at minute one beats yesterday's minute 50. */
    static JSONObject merge(JSONObject cloud,JSONObject local)throws Exception{
        JSONObject out=normalized(cloud),src=normalized(local);
        for(String k:keys(src)){
            int i=k.indexOf('/');if(i<0)continue;
            String id=k.substring(i+1);
            if(k.startsWith("recent/")||k.startsWith("removed/")){
                if(time(src,id)>time(out,id))replace(out,src,id,TITLE);
            }else if(k.startsWith("changed/")||k.startsWith("done/")||k.startsWith("position/")){
                String stamp="changed/"+id;
                if(src.optLong(stamp)>out.optLong(stamp)||
                    (!out.has(stamp)&&!out.has("done/"+id)&&!out.has("position/"+id)))replace(out,src,id,MEDIA);
            }else if(k.startsWith("live/")&&src.optLong(k)>out.optLong(k))out.put(k,src.getLong(k));
        }
        return out;
    }
    static JSONObject combine(JSONObject remote,JSONObject local,JSONObject profiles)throws Exception{
        JSONObject out=new JSONObject();
        for(String p:keys(profiles)){
            JSONObject a=remote.optJSONObject(p),b=local.optJSONObject(p);
            out.put(p,merge(a==null?new JSONObject():a,b==null?new JSONObject():b));
        }
        return out;
    }
    interface Transport{JSONObject send(JSONObject request)throws Exception;}
    static final class Conflict extends IOException{}
    static final class Remote implements Transport{
        final URL url;
        Remote(String origin)throws Exception{
            url=new URL(origin+"/v2/home");
            if(!url.getProtocol().equals("https")&&!url.getHost().equals("127.0.0.1"))throw new IOException();
        }
        public JSONObject send(JSONObject request)throws Exception{
            HttpURLConnection h=(HttpURLConnection)url.openConnection();
            try{
                h.setInstanceFollowRedirects(false);h.setUseCaches(false);
                h.setConnectTimeout(6000);h.setReadTimeout(9000);
                h.setRequestMethod("POST");h.setDoOutput(true);h.setRequestProperty("Content-Type","application/json");
                byte[] bytes=request.toString().getBytes(StandardCharsets.UTF_8);
                if(bytes.length>1250000)throw new IOException("Capacity");
                h.setFixedLengthStreamingMode(bytes.length);
                try(OutputStream out=h.getOutputStream()){out.write(bytes);}
                int code=h.getResponseCode();
                if(code==409)throw new Conflict();
                if(code==404&&!request.has("rev"))return null;
                if(code!=200)throw new IOException("Unavailable");
                ByteArrayOutputStream raw=new ByteArrayOutputStream();
                try(InputStream in=h.getInputStream()){
                    byte[] buf=new byte[8192];int n;
                    while((n=in.read(buf))!=-1){if(raw.size()+n>1250000)throw new IOException();raw.write(buf,0,n);}
                }
                return new JSONObject(raw.toString("UTF-8"));
            }finally{h.disconnect();}
        }
    }
    static final SecureRandom rng=new SecureRandom();
    static String encode(byte[] b){return Base64.getUrlEncoder().withoutPadding().encodeToString(b);}
    static String secret(){byte[] b=new byte[32];rng.nextBytes(b);return encode(b);}
    final String access;
    final SecretKeySpec key;
    final Transport api;
    Household(String user,String password,Transport api)throws Exception{
        this.api=api;
        PBEKeySpec spec=new PBEKeySpec(password.toCharArray(),("StreamNova isolated family preview v2/"+user).getBytes(StandardCharsets.UTF_8),600000,256);
        byte[] root;
        try{root=SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();}
        finally{spec.clearPassword();}
        Mac mac=Mac.getInstance("HmacSHA256");mac.init(new SecretKeySpec(root,"HmacSHA256"));
        Arrays.fill(root,(byte)0);
        access=encode(mac.doFinal(new byte[]{1}));key=new SecretKeySpec(mac.doFinal(new byte[]{2}),"AES");
    }
    String seal(String kind,JSONObject data)throws Exception{
        Cipher c=Cipher.getInstance("AES/GCM/NoPadding");c.init(Cipher.ENCRYPT_MODE,key,rng);
        c.updateAAD(kind.getBytes(StandardCharsets.UTF_8));
        byte[] nonce=c.getIV();if(nonce.length!=12)throw new IOException();
        return encode(nonce)+encode(c.doFinal(data.toString().getBytes(StandardCharsets.UTF_8)));
    }
    JSONObject open(String kind,String box)throws Exception{
        Cipher c=Cipher.getInstance("AES/GCM/NoPadding");
        c.init(Cipher.DECRYPT_MODE,key,new GCMParameterSpec(128,Base64.getUrlDecoder().decode(box.substring(0,16))));
        c.updateAAD(kind.getBytes(StandardCharsets.UTF_8));
        return new JSONObject(new String(c.doFinal(Base64.getUrlDecoder().decode(box.substring(16))),StandardCharsets.UTF_8));
    }
    static class Snapshot{
        final JSONObject layout,history;
        final long rev;
        Snapshot(JSONObject l,JSONObject h,long r){layout=l;history=h;rev=r;}
    }
    Snapshot sync(Snapshot local,String owner,boolean create)throws Exception{
        return sync(local,owner,create,false);
    }
    Snapshot sync(Snapshot local,String owner,boolean create,boolean singleHome)throws Exception{
        if(singleHome && (local.layout.length()!=1 || !local.layout.has(MAIN)))throw new IOException("Multiple profiles");
        for(int attempt=0;attempt<3;attempt++){
            JSONObject req=new JSONObject().put("access",access);
            JSONObject remote=api.send(req);
            if(remote==null&&!create)throw new IOException("No primary");
            long rev=remote==null?0:remote.getLong("rev");
            if(rev<local.rev)throw new IOException("Stale remote");
            if(create&&remote!=null)throw new Conflict();
            JSONObject previous=remote==null?new JSONObject():open("progress",remote.getString("progress"));
            JSONObject setup=remote==null?null:open("layout",remote.getString("layout"));
            // A sync-only client must not remove profiles from a newer household.
            if(singleHome && setup!=null && (setup.length()!=1 || !setup.has(MAIN)))throw new IOException("Multiple profiles");
            if(setup!=null&&setup.getJSONObject(MAIN).has("parent"))throw new IOException("Update required for Kids profiles");
            JSONObject layout=owner==null?setup:local.layout;
            if(layout==null||!layout.has(MAIN))throw new IOException("No default");
            JSONObject merged=combine(previous,local.history,layout);
            boolean edit=owner!=null&&(setup==null||!setup.toString().equals(layout.toString()));
            if(!edit&&previous.toString().equals(merged.toString()))return new Snapshot(layout,merged,rev);
            if(edit)req.put("owner",owner).put("layout",seal("layout",layout));
            req.put("rev",rev).put("progress",seal("progress",merged));
            try{return new Snapshot(layout,merged,api.send(req).getLong("rev"));}
            catch(Conflict race){if(create)throw race;}
        }
        throw new Conflict();
    }
}
