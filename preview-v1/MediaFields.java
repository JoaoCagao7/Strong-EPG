package net.streamnova.tv;

import java.util.Locale;

/** Only paths with a known TMDB image shape may be resolved against its CDN. */
final class MediaFields {
    static String image(String input,boolean still){
        if(input==null)return "";
        String s=input.trim();
        if(s.startsWith("https://")||s.startsWith("http://"))return s;
        if(s.startsWith("//image.tmdb.org/"))return "https:"+s;
        if(s.matches("/[A-Za-z0-9_-]+\\.(jpg|png|webp)"))
            return "https://image.tmdb.org/t/p/"+(still?"w300":"w1280")+s;
        return "";
    }
    static double valid(String raw,double max){
        try{
            String v=raw.trim().replace(',', '.');
            if(v.isEmpty())return 0;
            double n=Double.parseDouble(v.endsWith("%")?v.substring(0,v.length()-1):v);
            return n>0&&n<=max?n:0;
        }catch(NumberFormatException ex){return 0;}
    }
    static String score(String raw,double max){
        double n=valid(raw,max);
        return n==0?"":String.format(Locale.ROOT,max==100?"%.0f":"%.1f",n);
    }
    static boolean generic(String title){
        return title.trim().matches("(?i)(?:episode|ep\\.?|e)?\\s*\\d+|^$");
    }
    static String clean(String title){
        String value=title.trim().replaceFirst("(?i)^(?:(?:EN|ENG|US|UK|CA|HD|FHD|UHD|4K)\\s*(?:[|:]|[-–—]\\s+)\\s*)+","");
        // Remove stacked provider suffixes, keeping years for separate disambiguation.
        return value.replaceFirst("(?i)(?:\\s*[\\[(](?:(?:19|20)\\d{2}|US|UK|CA|AU|EN|ENG|4K|HD|FHD|UHD|1080P|2160P)[\\])])+$","").trim();
    }
}
