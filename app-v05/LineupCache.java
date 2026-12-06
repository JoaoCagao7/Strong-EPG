package net.streamnova.tv;

import android.content.Context;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

/** App-private channel snapshot; no credentials or credential-bearing URLs are persisted. */
final class LineupCache {
    static final long REFRESH_MS=4L*60*60*1000;
    private static final String FILE="streamnova-lineup-v1.json.gz";
    private LineupCache(){}

    private static File path(Context context) { return new File(context.getFilesDir(),FILE); }

    static String identity(String server,String username,String password) throws Exception {
        MessageDigest hash=MessageDigest.getInstance("SHA-256");
        byte[] bytes=hash.digest((server+"|"+username+"|"+password).getBytes(StandardCharsets.UTF_8));
        StringBuilder sb=new StringBuilder();
        for(byte b:bytes) sb.append(String.format(java.util.Locale.US,"%02x",b&255));
        return sb.toString();
    }

    static long age(Context context) {
        File f=path(context);
        return f.exists()?Math.max(0,System.currentTimeMillis()-f.lastModified()):Long.MAX_VALUE;
    }

    static boolean fresh(Context context) {return age(context)<REFRESH_MS;}

    static Models.Lineup load(Context context,String identity) {
        File file=path(context);
        if(!file.isFile()) return null;
        try(GZIPInputStream input=new GZIPInputStream(new FileInputStream(file));
            ByteArrayOutputStream output=new ByteArrayOutputStream()) {
            byte[] buffer=new byte[16384];int len;int size=0;
            while((len=input.read(buffer))!=-1) {
                size+=len;if(size>64*1024*1024) return null;
                output.write(buffer,0,len);
            }
            JSONObject json=new JSONObject(output.toString("UTF-8"));
            if(json.optInt("version")!=1 || !identity.equals(json.optString("identity"))) return null;
            Models.Lineup lineup=new Models.Lineup();
            lineup.streamExtension=json.optString("extension","ts");
            lineup.playbackServer=json.optString("playbackServer","");
            JSONArray categories=json.getJSONArray("categories");
            for(int i=0;i<categories.length();i++) {
                JSONObject c=categories.optJSONObject(i);if(c==null)continue;
                lineup.categories.add(new Models.Category(c.optString("id"),c.optString("name")));
            }
            JSONArray channels=json.getJSONArray("channels");
            for(int i=0;i<channels.length();i++) {
                JSONObject c=channels.optJSONObject(i);if(c==null)continue;
                lineup.channels.add(new Models.Channel(c.optString("id"),c.optString("category"),
                    c.optString("name"),c.optString("epg"),c.optString("logo"),""));
            }
            return lineup.channels.isEmpty()?null:lineup;
        }catch(Exception ex){return null;}
    }

    static void save(Context context,String identity,Models.Lineup lineup) throws Exception {
        JSONObject json=new JSONObject();
        json.put("version",1);json.put("identity",identity);
        json.put("extension",lineup.streamExtension);
        json.put("playbackServer",lineup.playbackServer);
        JSONArray categories=new JSONArray();
        for(Models.Category c:lineup.categories){
            JSONObject j=new JSONObject();j.put("id",c.id);j.put("name",c.name);
            categories.put(j);
        }
        JSONArray channels=new JSONArray();
        for(Models.Channel c:lineup.channels){
            JSONObject j=new JSONObject();
            j.put("id",c.id);j.put("category",c.categoryId);j.put("name",c.name);
            j.put("epg",c.epgId);j.put("logo",c.logo);
            channels.put(j);
        }
        json.put("categories",categories);json.put("channels",channels);
        File target=path(context),tmp=new File(context.getFilesDir(),FILE+".tmp");
        try(FileOutputStream base=new FileOutputStream(tmp);
            GZIPOutputStream zip=new GZIPOutputStream(base)){
            zip.write(json.toString().getBytes(StandardCharsets.UTF_8));
            zip.finish();
        }
        if(!tmp.renameTo(target)) throw new Exception("Unable to save channel snapshot");
    }

    static void clear(Context context) {
        path(context).delete();
        new File(context.getFilesDir(),FILE+".tmp").delete();
    }
}