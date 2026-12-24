package net.streamnova.tv;

import android.net.Uri;
import org.json.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;

/** Only public series identifiers or clean titles are sent to TVmaze. */
final class EpisodeLookup {
    private static String get(String path)throws IOException{
        HttpURLConnection c=(HttpURLConnection)new URL("https://api.tvmaze.com"+path).openConnection();
        c.setConnectTimeout(4000);c.setReadTimeout(4000);c.setRequestProperty("User-Agent","StreamNova TV episode information");
        try(InputStream in=c.getInputStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){
            byte[] b=new byte[8192];int n;
            while((n=in.read(b))!=-1){if(out.size()+n>2*1024*1024)throw new IOException();out.write(b,0,n);}
            return out.toString("UTF-8");
        }finally{c.disconnect();}
    }
    private static int resolve(String title,String year,String imdb,String category)throws Exception{
        int id=-1;
        if(imdb.matches("tt[0-9]+")){
            try{id=new JSONObject(get("/lookup/shows?imdb="+imdb)).optInt("id",-1);}
            catch(FileNotFoundException staleId){/* Retry using the public title. */}
        }
        if(id<=0){
            String clean=MediaFields.clean(title,category);
            if(clean.isEmpty()||clean.length()>150||clean.matches(".*[/?@=&].*"))return -1;
            java.util.regex.Matcher date=java.util.regex.Pattern.compile("[\\[(]((?:19|20)[0-9]{2})[\\])]").matcher(title);
            if(date.find())year=date.group(1);
            JSONArray shows=new JSONArray(get("/search/shows?q="+Uri.encode(clean)));
            for(int i=0;i<shows.length();i++){
                JSONObject show=shows.getJSONObject(i).getJSONObject("show");
                if(!clean.equalsIgnoreCase(show.optString("name"))&&!title.trim().equalsIgnoreCase(show.optString("name")))continue;
                if(year.matches("[0-9]{4}")&&!show.optString("premiered").startsWith(year))continue;
                if(id>0)return -1;
                id=show.optInt("id",-1);
            }
        }

        return id;
    }
    // Confined to LibraryPage's single metadata worker. Keep only the last season.
    private String lastKey="";
    private long expires;
    private JSONArray cached;
    JSONArray season(String title,String year,String imdb,String category,String season)throws Exception{
        if(!season.matches("[0-9]{1,3}"))return null;
        String key=category+"\n"+title+"\n"+year+"\n"+imdb+"\n"+season;
        if(key.equals(lastKey)&&System.currentTimeMillis()<expires)return cached;
        int id=resolve(title,year,imdb,category);
        if(id<=0)return null;
        JSONArray list=new JSONArray(get("/shows/"+id+"/seasons"));
        for(int i=0;i<list.length();i++){
            JSONObject entry=list.getJSONObject(i);
            int sid=entry.optInt("id",-1);
            if(sid<=0||entry.optInt("number",-1)!=Integer.parseInt(season))continue;
            cached=new JSONArray(get("/seasons/"+sid+"/episodes"));
            lastKey=key;expires=System.currentTimeMillis()+900000L;
            return cached;
        }
        return null;
    }
    static JSONObject find(String title,String year,String imdb,String category,String season,String number)throws Exception{
        if(!season.matches("[0-9]{1,3}")||!number.matches("[0-9]{1,4}"))return null;
        int id=resolve(title,year,imdb,category);
        if(id<=0)return null;
        JSONObject ep=new JSONObject(get("/shows/"+id+"/episodebynumber?season="+season+"&number="+number));
        if(ep.optInt("season",-1)!=Integer.parseInt(season)||ep.optInt("number",-1)!=Integer.parseInt(number))return null;
        return ep;
    }
}
