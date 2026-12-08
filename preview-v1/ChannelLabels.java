package net.streamnova.tv;

import java.util.*;
import java.util.regex.*;

/** Recognise only bounded provider prefixes. Keep the original name for guide matching. */
final class ChannelLabels {
    private static final Set<String> COUNTRIES=new HashSet<>(Arrays.asList(Locale.getISOCountries()));
    private static final Pattern PREFIX=Pattern.compile("^\\s*([A-Za-z]{2,3})(?:\\s+(?:EN|FR|ES|PT|DE|IT|AR|NL))?\\s*[:|]\\s*(?=\\S)",Pattern.CASE_INSENSITIVE);
    private static String countryCode(Matcher prefix){
        String code=prefix.group(1).toUpperCase(Locale.ROOT);
        switch(code){
            case "USA":return "US";case "UK":return "GB";case "CAN":return "CA";case "POR":return "PT";
            default:return COUNTRIES.contains(code)?code:"";
        }
    }
    static String display(String name){
        Matcher m=PREFIX.matcher(name);
        return m.find()&&!countryCode(m).isEmpty()?name.substring(m.end()):name;
    }
    static String country(String name){
        Matcher m=PREFIX.matcher(name);
        if(m.find()){
            String code=countryCode(m);
            if(!code.isEmpty())return new Locale("",code).getDisplayCountry(Locale.ENGLISH);
        }
        return "Other";
    }
}
