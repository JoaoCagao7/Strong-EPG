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
        for(String key:new String[]{"episode_info","info","metadata","episode","tmdb","details"})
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
    String runtime(){
        String text=field("duration","runtime","run_time");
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
