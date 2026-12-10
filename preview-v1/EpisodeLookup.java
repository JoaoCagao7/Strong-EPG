package net.streamnova.tv;

import android.net.Uri;
import org.json.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;

/** An explicit title lookup sends only the public series identifier or name. */
final class EpisodeLookup {
    private static String get(String path)throws IOException{
        HttpURLConnection c=(HttpURLConnection)new URL("https://api.tvmaze.com"+path).openConnection();
        c.setConnectTimeout(4000);c.setReadTimeout(4000);c.setRequestProperty("User-Agent","StreamNova TV episode information");
        try(InputStream in=c.getInputStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){
            byte[] b=new byte[8192];int n;
            while((n=in.read(b))!=-1){if(out.size()+n>512*1024)throw new IOException();out.write(b,0,n);}
            return out.toString("UTF-8");
        }finally{c.disconnect();}
    }
    static JSONObject find(String title,String year,String imdb,String season,String number)throws Exception{
        if(!season.matches("[0-9]{1,3}")||!number.matches("[0-9]{1,4}"))return null;
        int id=-1;
        if(imdb.matches("tt[0-9]+"))id=new JSONObject(get("/lookup/shows?imdb="+imdb)).optInt("id",-1);
        else{
            String clean=title.replaceFirst("\\s*\\((?:19|20)[0-9]{2}\\)\\s*$","").trim();
            JSONArray shows=new JSONArray(get("/search/shows?q="+Uri.encode(clean)));
            for(int i=0;i<shows.length();i++){
                JSONObject show=shows.getJSONObject(i).getJSONObject("show");
                if(!clean.equalsIgnoreCase(show.optString("name")))continue;
                if(year.matches("[0-9]{4}")&&!show.optString("premiered").startsWith(year))continue;
                if(id>0)return null;
                id=show.optInt("id",-1);
            }
        }
        if(id<=0)return null;
        JSONObject ep=new JSONObject(get("/shows/"+id+"/episodebynumber?season="+season+"&number="+number));
        if(ep.optInt("season",-1)!=Integer.parseInt(season)||ep.optInt("number",-1)!=Integer.parseInt(number))return null;
        return ep;
    }
}
