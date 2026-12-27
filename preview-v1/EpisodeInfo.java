package net.streamnova.tv;

import org.json.*;
import java.util.*;

/** Normalizes provider-specific episode records before they reach the picker or player. */
final class EpisodeInfo {
    final List<JSONObject> parts=new ArrayList<>();
    final long recapStart,recapEnd;
    EpisodeInfo(JSONObject row){
        collect(row,0);
        long[] range=findRecap();
        recapStart=range[0];recapEnd=range[1];
    }
    static JSONObject object(Object raw){
        if(raw instanceof JSONObject)return (JSONObject)raw;
        if(raw instanceof String&&((String)raw).trim().startsWith("{"))
            try{return new JSONObject((String)raw);}catch(JSONException ignored){}
        return null;
    }
    private void collect(JSONObject root,int depth){
        if(root==null||depth>3)return;
        for(String key:new String[]{"episode_info","info","metadata","episode","tmdb","details","movie_data","series_info","images"})
            collect(object(root.opt(key)),depth+1);
        parts.add(root);
    }
    String field(String... keys){
        for(JSONObject part:parts)for(String key:keys){
            Object raw=part.opt(key);
            if(!(raw instanceof String||raw instanceof Number))continue;
            String value=raw.toString().trim();
            if(!value.isEmpty()&&!value.equalsIgnoreCase("null")&&!value.equals("N/A"))return value;
        }
        return "";
    }
    static String episodeNumber(JSONObject row,String fallback){
        for(String key:new String[]{"episode_num","episode_number","number","episode"}){
            Object raw=row.opt(key);
            if(!(raw instanceof Number||raw instanceof String))continue;
            String value=raw.toString().trim();
            String number=MediaFields.ordinal(value,false);
            if(!number.isEmpty())return number;
            // An explicit special such as 2A must never be matched by list position.
            if(key.equals("episode_num")&&!value.isEmpty()&&!value.equalsIgnoreCase("null")
                    &&!value.equalsIgnoreCase("N/A"))return value;
        }
        return fallback;
    }
    String imdbId(){
        for(JSONObject part:parts)for(String key:new String[]{"imdb_id","imdb","imdbId","imdb_url"}){
            String id=MediaFields.imdbId(part.optString(key,""));
            if(!id.isEmpty())return id;
        }
        return "";
    }
    String backdrop(){
        return artwork(false,"backdrop_path","backdrop","fanart","background","backdrop_url","backdrops");
    }
    String artwork(boolean still,String... keys){
        for(String key:keys)for(JSONObject part:parts){
            String url=imageValue(part.opt(key),still,0);
            if(!url.isEmpty())return url;
        }
        return "";
    }
    static String imageValue(Object raw,boolean still,int depth){
        if(depth>3||raw==null||raw==JSONObject.NULL)return "";
        if(raw instanceof String){
            String s=((String)raw).trim();
            if(!s.startsWith("[")&&!s.startsWith("{"))return MediaFields.image(s,still);
            try{raw=s.startsWith("[")?new JSONArray(s):new JSONObject(s);}
            catch(JSONException bad){return "";}
        }
        if(raw instanceof JSONArray){
            JSONArray list=(JSONArray)raw;
            for(int i=0;i<list.length();i++){
                String url=imageValue(list.opt(i),still,depth+1);
                if(!url.isEmpty())return url;
            }
        }else if(raw instanceof JSONObject){
            JSONObject obj=(JSONObject)raw;
            String[] keys=still?new String[]{"medium","file_path","original","url"}:
                new String[]{"file_path","original","url","medium"};
            for(String key:keys){
                String url=imageValue(obj.opt(key),still,depth+1);
                if(!url.isEmpty())return url;
            }
        }
        return "";
    }
    String rating(){
        for(String key:new String[]{"rating","vote_average","tmdb_rating","imdb_rating"}){
            String value=MediaFields.score(field(key),10);
            if(!value.isEmpty())return value;
        }
        double five=MediaFields.valid(field("rating_5based"),5);
        return five>0?MediaFields.score(String.valueOf(five*2),10):"";
    }
    String ratings(){
        List<String> out=new ArrayList<>();
        for(String[] pair:new String[][]{{"IMDb","imdb_rating","imdb_score"},{"TMDB","tmdb_rating","vote_average"},
            {"Rotten Tomatoes","rotten_tomatoes","tomatometer","rt_score"},{"Audience","audience_score"},
            {"Trakt","trakt_percent"},{"Metacritic","metacritic","metascore"}}){
            int max=pair[0].equals("IMDb")||pair[0].equals("TMDB")?10:100;
            String value=MediaFields.score(field(Arrays.copyOfRange(pair,1,pair.length)),max);
            if(!value.isEmpty())out.add(pair[0]+" "+value+(max==10?"/10":pair[0].equals("Metacritic")?"/100":"%"));
        }
        return android.text.TextUtils.join("    •    ",out);
    }
    String synopsis(){
        for(JSONObject part:parts)for(String key:new String[]{"plot","description","overview","summary","synopsis","episode_description","episode_plot","short_description"}){
            Object raw=part.opt(key);
            if(!(raw instanceof String))continue;
            String v=raw.toString().trim();
            if(!v.isEmpty()&&!v.matches("(?i)null|n/a|none|no (?:description|overview|synopsis)(?: available)?[.]?|[-]+"))return v;
        }
        return "";
    }
    String runtime(){
        String text=field("duration","runtime","run_time");
        if(text.matches("0+(:00){0,2}"))text="";
        if(text.matches("[0-9]+"))return text+" min";
        if(!text.isEmpty())return text;
        try{int n=Integer.parseInt(field("duration_secs","duration_seconds"));return n>0?Math.max(1,Math.round(n/60f))+" min":"";}
        catch(NumberFormatException ignored){return "";}
    }
    static long time(Object raw,boolean millis){
        if(raw==null||raw==JSONObject.NULL)return -1;
        String s=raw.toString().trim();
        if(!s.matches("[0-9]+(:[0-5][0-9]){0,2}([.][0-9]+)?")||(millis&&s.contains(":")))return -1;
        double value=0;for(String part:s.split(":"))value=value*60+Double.parseDouble(part);
        value*=millis?1:1000;return value<=86400000?Math.round(value):-1;
    }
    private static long[] pair(JSONObject obj,String prefix){
        if(obj==null)return null;
        for(String unit:new String[]{"_ms","_seconds","_time",""}){
            long a=time(obj.opt(prefix+"start"+unit),unit.equals("_ms"));
            long b=time(obj.opt(prefix+"end"+unit),unit.equals("_ms"));
            if(a>=0&&b>a)return new long[]{a,b};
        }
        return null;
    }
    private long[] findRecap(){
        for(JSONObject part:parts){
            long[] range=pair(part,"recap_");if(range!=null)return range;
            range=pair(object(part.opt("recap")),"");if(range!=null)return range;
            for(String key:new String[]{"markers","chapters","segments"}){
                JSONObject keyed=object(part.opt(key));
                if(keyed!=null){range=pair(object(keyed.opt("recap")),"");if(range!=null)return range;}
                JSONArray marks=part.optJSONArray(key);
                for(int i=0;marks!=null&&i<marks.length();i++){
                    JSONObject mark=marks.optJSONObject(i);
                    if(mark==null||!mark.optString("type",mark.optString("title")).equalsIgnoreCase("recap"))continue;
                    range=pair(mark,"");if(range!=null)return range;
                }
            }
        }
        return new long[]{-1,-1};
    }
}
