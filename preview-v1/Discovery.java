package net.streamnova.tv;

import java.util.*;
import java.util.regex.Pattern;

/** Pure catalogue rules. Always check the original provider group before renames. */
final class Discovery {
    private static final Pattern EXPLICIT=Pattern.compile(
        "(?iu)(?:^|[^\\p{L}\\d])(?:adult(?:s| only)?|xxx+|porn(?:o|ography|ograf[ií]a|hub)?|erotica?|er[oó]tico|hardcore sex|sex movies|nsfw|onlyfans|hentai|brazzers|18\\s*\\+|\\+\\s*18|x[- ]rated)(?=$|[^\\p{L}\\d])");
    static boolean adult(String value){return value!=null&&EXPLICIT.matcher(value).find();}
    static String folded(String value){
        StringBuilder b=new StringBuilder(value.length());boolean gap=false;
        for(int i=0;i<value.length();i++){
            char c=value.charAt(i);
            if(Character.isLetterOrDigit(c)){
                if(gap&&b.length()>0)b.append(' ');
                b.append(Character.toLowerCase(c));gap=false;
            }else gap=true;
        }
        return b.toString();
    }
    // The broadcaster aliases below can introduce new matches as a query grows.
    static boolean refines(String previous,String key){
        return !previous.isEmpty()&&key.startsWith(previous)
                &&!key.startsWith("ctv")&&!key.startsWith("tsn")&&!key.startsWith("bbc");
    }
    static boolean matches(String text,String key){
        if(key.isEmpty())return false;
        // Compare at word starts without allocating a normalized copy of every
        // title and programme on every keystroke. The query is already folded.
        int start=0;
        while(start<text.length()){
            while(start<text.length()&&!Character.isLetterOrDigit(text.charAt(start)))start++;
            int pos=start;
            int matched=0;
            while(pos<text.length()){
                char c=text.charAt(pos++);
                if(Character.isLetterOrDigit(c))c=Character.toLowerCase(c);
                else{
                    c=' ';
                    while(pos<text.length()&&!Character.isLetterOrDigit(text.charAt(pos)))pos++;
                }
                if(c!=key.charAt(matched))break;
                if(++matched==key.length())return true;
            }
            while(start<text.length()&&Character.isLetterOrDigit(text.charAt(start)))start++;
        }
        if(key.startsWith("ctv")||key.startsWith("tsn")||key.startsWith("bbc")){
            String normal=folded(text).replace("ctv two","ctv2").replace("ctv 2","ctv2")
                .replace("tsn ","tsn").replace("bbc ","bbc");
            String q=key.replace("ctv two","ctv2").replace("ctv 2","ctv2")
                .replace("tsn ","tsn").replace("bbc ","bbc");
            return normal.startsWith(q)||normal.contains(" "+q);
        }
        return false;
    }
    private static final Pattern GENRES=Pattern.compile("(?i)\\b(animation|family|kids|children|adventure|action|comedy|horror|thriller|romance|fantasy|drama|crime|documentary|sci-fi|science fiction|mystery|western|history|war|musical)\\b");
    static Set<String> tags(String value){
        Set<String> tags=new LinkedHashSet<>();
        java.util.regex.Matcher m=GENRES.matcher(value.toLowerCase(Locale.ROOT));
        while(m.find()){
            String g=m.group();
            tags.add(g.equals("kids")||g.equals("children")?"family":g.equals("science fiction")?"sci-fi":g);
        }
        return tags;
    }
    static boolean family(Set<String> tags){return tags.contains("family")||tags.contains("animation");}
    static int rank(Set<String> source,Set<String> other,boolean franchise){
        if(family(source)&&(other.contains("horror")||other.contains("thriller")||(!family(other)&&!franchise)))return 0;
        int value=franchise?100:0;
        if(!source.isEmpty()&&other.contains(source.iterator().next()))value+=5;
        for(String tag:source)if(other.contains(tag))value+=3;
        if(family(source)&&family(other))value+=6;
        return value;
    }
}
