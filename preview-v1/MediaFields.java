package net.streamnova.tv;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.text.Normalizer;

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
    // Keep title text intact for display. Only remove delimited provider tags for lookup.
    private static final String SERVICE="(?:OSN\\s*\\+?|NF|NETFLIX|HBO(?: MAX)?|MAX|AMZN|AMAZON PRIME|PRIME VIDEO|ATV\\+|APPLE TV\\+?|D\\+|DSNP|DISNEY\\+?|HULU|PARAMOUNT\\+?|PEACOCK|SHAHID|CRAVE|STARZ)";
    private static final String TAG="(?:"+SERVICE+"|EN|ENG|US|USA|UK|GB|CA|AU|NZ|IE|FR|FRA|DE|DEU|GER|IT|ITA|ES|ESP|SPA|PT|POR|BR|BRA|PT-BR|PT-PT|MX|LAT|LATINO|NL|PL|TR|AR|ARA|IN|HI|HIN|KR|KO|JP|JA|CN|ZH|SE|NO|DK|FI|RU|GR|RO|HD|FHD|UHD|4K|720P|1080P|2160P)";
    private static final String WRAPPED="(?:\\|\\s*"+TAG+"\\s*\\||\\[\\s*"+TAG+"\\s*\\]|\\(\\s*"+TAG+"\\s*\\))";
    private static final Pattern PREFIX=Pattern.compile(
        "(?i)^(?:"+WRAPPED+"\\s*(?:[|:–—-]\\s*)?|"+TAG+"\\s*(?:[|:]|[-–—]\\s+)\\s*)");
    private static final String FORMAT="(?:HD|FHD|UHD|4K|720P|1080P|2160P|MULTI)";
    private static final Pattern SUFFIX=Pattern.compile(
        "(?i)(?:\\s*(?:"+WRAPPED+"|\\((?:19|20)\\d{2}\\)|\\[(?:19|20)\\d{2}\\]|\\[MULTI\\]|\\(MULTI\\))"
        +"|\\s*\\|\\s*"+TAG+"|\\s+(?:[-–—]\\s*)?"+FORMAT+")$");
    private static final Pattern BRAND=Pattern.compile(
        "(?i)^(?:OSN\\s*\\+|NF|NETFLIX|AMZN|DSNP|ATV\\+|D\\+)(?:\\s*[-–—|:]\\s*|\\s+)");
    // For unfamiliar providers require the same label in the playlist category.
    private static final Pattern LABEL=Pattern.compile(
        "(?i)^(?:[\\[(|]([^\\]()|]{2,30})[\\])|]\\s*[-:|]?\\s*|([\\p{L}0-9+ .&]{2,30}?)\\s*(?:[|:]|\\s[-–—]\\s)\\s*)");
    private static final Pattern IMDB=Pattern.compile(
        "(?i)^(?:https?://(?:www\\.|m\\.)?imdb\\.com/title/)?(tt[0-9]{7,10})/?$");
    static String imdbId(String value){
        Matcher m=IMDB.matcher(value.trim());
        return m.matches()?m.group(1).toLowerCase(Locale.ROOT):"";
    }
    // Use the encoded query parameter for literal ampersands in titles. Never
    // submit a provider URL, credentials, or multi-line text as a search term.
    private static final Pattern UNSAFE=Pattern.compile("[/?@=\\\\\\p{Cntrl}]");
    static boolean searchable(String value){
        return !value.isEmpty()&&value.length()<=150&&!UNSAFE.matcher(value).find();
    }
    static String matchName(String title){
        return Normalizer.normalize(title,Normalizer.Form.NFKC).toLowerCase(Locale.ROOT)
            .replace('’','\'').replace('–','-').replace('—','-')
            .replaceAll("\\s*&\\s*"," and ").replaceAll("\\s+"," ").trim();
    }
    private static final Pattern SEASON=Pattern.compile("(?i)^(?:s(?:eason)?\\s*)?([0-9]{1,3})$");
    private static final Pattern EPISODE=Pattern.compile("(?i)^(?:e(?:p(?:isode)?)?\\.?\\s*)?([0-9]{1,4})$");
    static String ordinal(String raw,boolean season){
        Matcher m=(season?SEASON:EPISODE).matcher(raw.trim());
        return m.matches()?String.valueOf(Integer.parseInt(m.group(1))):"";
    }
    static String clean(String title){return clean(title,"");}
    static String clean(String title,String category){
        String value=title.replace('\u00a0',' ').replace('｜','|').replace('│','|').replace('┃','|').replace('＋','+').replaceAll("[\\u200B\\u200E\\u200F\\uFEFF]","").trim();
        for(int i=0;i<8;i++){
            String next=SUFFIX.matcher(value).replaceFirst("").trim();
            if(next.isEmpty()||next.equals(value))break;
            value=next;
        }
        for(int i=0;i<8;i++){
            if(value.regionMatches(true,0,"It:",0,3))break;
            String next=PREFIX.matcher(value).replaceFirst("").trim();
            if(next.equals(value))next=BRAND.matcher(value).replaceFirst("").trim();
            if(next.equals(value)&&!category.isEmpty()){
                Matcher m=LABEL.matcher(value);
                if(m.find()){
                    String label=(m.group(1)==null?m.group(2):m.group(1)).trim();
                    if(label.length()>=2&&Pattern.compile("(?i)(?<![\\p{L}0-9])"
                            +Pattern.quote(label)+"(?![\\p{L}0-9])").matcher(category).find())
                        next=value.substring(m.end()).trim();
                }
            }
            if(next.isEmpty()||next.equals(value))break;
            value=next;
        }
        return value;
    }
}
