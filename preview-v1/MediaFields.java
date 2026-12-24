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
            double n=Double.parseDouble(raw.trim().replace(',','.').replaceFirst("%$",""));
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
        return title.replaceFirst("(?i)^\\s*(?:EN|ENG|US|UK|CA|HD|FHD|4K)\\s*[|:]\\s*","")
            .replaceFirst("(?i)\\s*(?:\\[(?:4K|HD|FHD|UHD|1080P|2160P)\\]|\\((?:HD|4K)\\))\\s*$","")
            .replaceFirst("\\s*\\((?:19|20)[0-9]{2}\\)\\s*$","").trim();
    }
}
