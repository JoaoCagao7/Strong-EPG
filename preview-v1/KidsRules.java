package net.streamnova.tv;

import java.util.*;
import java.util.regex.*;
import org.json.JSONObject;
import net.streamnova.tv.LibraryPage.Entry;

/** Age bands are inclusive. Unknown is never a playable band. */
final class KidsRules {
    static final int ADULT=0,LITTLE=1,KIDS=2,OLDER=3,BLOCK=4,REVIEW=5;
    static final String[] NAMES={"Standard","Little Kids • G","Kids • PG","Older Kids • PG-13"};
    static final String[] ACTIONS={"Red light • Hide","Green • Little Kids and up","Green • Kids and up","Green • Older Kids only","Return to review"};
    private static final Pattern REGION=Pattern.compile("^(?:us|usa|ca|can|canada|uk|gb|gbr|united states|united kingdom)(?: |$)");
    private static final Pattern PREFIX=Pattern.compile("(?i)^\\s*(?:US|USA|CA|CAN|GB|UK|EN|FHD|HD|4K)\\s*[:|]\\s*");
    private static final Pattern DATE=Pattern.compile("\\s*[\\[(]((?:19|20)\\d\\d)[\\])]\\s*$");
    private static final Pattern PRIVATE=Pattern.compile("(?i)(://|www\\.|@|(?:pass(?:word)?|token|username|key)\\s*=|[\\r\\n\\t])");
    static boolean region(String category){
        String label=Discovery.folded(category);
        return REGION.matcher(label).find();
    }
    static boolean valid(int level){return level>=LITTLE&&level<=OLDER;}
    static boolean visible(int level,int required){return valid(level)&&valid(required)&&required<=level;}
    // Starting the app must never grant more access than the youngest profile.
    static boolean needsPin(boolean locked,boolean startup,int current,int youngest,int target){
        if(!locked)return false;
        if(!valid(target))return true;
        int ceiling=startup?youngest:current;
        return valid(ceiling)&&target>ceiling;
    }
    static int band(String rating){
        switch(rating){
            case "G":case "TV-G":case "TV-Y":return LITTLE;
            case "PG":case "TV-Y7":case "TV-Y7-FV":return KIDS;
            case "PG-13":case "TV-PG":return OLDER;
            case "R":case "NC-17":case "TV-14":case "TV-MA":return BLOCK;
            default:return REVIEW;
        }
    }
    static final class Rating{
        final String imdb,source,certificate;
        Rating(String imdb,String certificate,String source){
            this.imdb=imdb;this.certificate=certificate;this.source=source;
        }
    }
    private static final Map<String,Rating> checked=new HashMap<>();
    static void verified(String kind,String title,String year,String imdb,String cert,String source){
        checked.put(kind+"/"+title.toLowerCase(Locale.ROOT)+"/"+year,new Rating(imdb,cert,source));
    }
    static {
        verified("Movie","Toy Story","1995","tt0114709","G","https://movies.disney.com/toy-story");
        verified("Movie","Cars","2006","tt0317219","G","https://movies.disney.com/cars");
        verified("Movie","Frozen","2013","tt2294629","PG","https://movies.disney.com/frozen/");
        verified("Movie","Inside Out","2015","tt2096673","PG","https://movies.disney.com/inside-out");
        verified("Movie","Black Panther","2018","tt1825683","PG-13","https://movies.disney.com/black-panther");
        verified("Series","Bluey","2018","tt7678620","TV-G","https://tv.apple.com/us/show/bluey/umc.cmc.3ez94w3cvm4oeo9rugqsu6dx1");
    }
    // Provider labels are only a scope for the parent's catalogue download.
    // They do not prove the title's country or age rating.
    private static final Pattern PROVIDER=Pattern.compile(
        "^(?:en|english|top (?:movies|kids)|netflix|nf|disney|apple|amazon|prime video|hbo max|max|"+
        "discovery|viaplay|osn|crunchyroll|nickelodeon|sky|showtime|peacock|paramount|marvel|"+
        "universal|dreamworks animation|james bond 007|christian movies)(?: |$)");
    private static final Pattern INTERNATIONAL=Pattern.compile("(?:^| )(?:asia|mena|italian|tr)(?: |$)");
    static boolean exportGroup(String group,boolean allVisible){
        if(group==null||group.trim().isEmpty()||PRIVATE.matcher(group).find()||Discovery.adult(group))return false;
        String normalized=java.text.Normalizer.normalize(group,java.text.Normalizer.Form.NFKC);
        if(Discovery.adult(normalized)||PRIVATE.matcher(normalized).find())return false;
        String label=Discovery.folded(normalized);
        return allVisible||(!INTERNATIONAL.matcher(label).find()
            &&(REGION.matcher(label).find()||PROVIDER.matcher(label).find()));
    }
    private static boolean permittedTitle(Entry e){
        return e.safe()&&!e.meta.adult&&(e.type.equals("Movie")||e.type.equals("Series"))
            &&!PRIVATE.matcher(e.name).find()&&!PRIVATE.matcher(e.groupName).find()
            &&!Discovery.adult(e.name)&&!Discovery.adult(e.groupName)&&!Discovery.adult(e.meta.genre);
    }
    static boolean exportable(Entry e,boolean hidden,boolean allVisible,Map<String,Boolean> groups){
        if(hidden||!permittedTitle(e))return false;
        // One cache per export scope, shared by movies and series.
        Boolean include=groups.get(e.groupName);
        if(include==null){
            include=exportGroup(e.groupName,allVisible);
            groups.put(e.groupName,include);
        }
        return include;
    }
    static boolean eligible(Entry e){
        return permittedTitle(e)&&region(e.groupName);
    }
    static String year(Entry e){
        Matcher m=DATE.matcher(e.name);
        return e.catalogueYear.isEmpty()&&m.find()?m.group(1):e.catalogueYear;
    }
    static Rating match(Entry e){
        String name=PREFIX.matcher(e.name).replaceFirst("");
        Matcher m=DATE.matcher(name);
        String y=year(e);
        if(m.find()){
            if(!m.group(1).equals(y))return null;
            name=name.substring(0,m.start());
        }
        Rating r=checked.get(e.type+"/"+name.trim().toLowerCase(Locale.ROOT)+"/"+y);
        return r!=null&&(e.meta.imdb.isEmpty()||r.imdb.equals(e.meta.imdb))?r:null;
    }
    // Bind manual decisions to the exact edition, including a reused provider ID.
    static String key(Entry e){
        return new org.json.JSONArray(Arrays.asList(e.type,e.id,e.name,e.catalogueYear,e.meta.imdb,e.groupName)).toString();
    }
    static int result(Entry e,JSONObject decisions){
        if(!eligible(e))return BLOCK;
        int decision=decisions.length()==0?0:decisions.optInt(key(e),0);
        if(decision==BLOCK)return BLOCK;
        Rating r=match(e);
        if(r!=null)return band(r.certificate);
        return valid(decision)?decision:REVIEW;
    }
    private static final Pattern YEAR_FIELD=Pattern.compile("(?:19|20)[0-9]{2}");
    private static final Pattern IMDB_FIELD=Pattern.compile("tt[0-9]{7,10}");
    static String report(Entry e)throws Exception{
        String y=year(e),imdb=e.meta.imdb;
        return new JSONObject().put("type",e.type).put("title",e.name).put("year",YEAR_FIELD.matcher(y).matches()?y:"")
                .put("category",e.groupName).put("imdb",IMDB_FIELD.matcher(imdb).matches()?imdb:"").toString();
    }
    // Use dedicated services only. General networks may switch to adult programming at night.
    static final Set<String> EARLY=new HashSet<>(Arrays.asList(
        "treehouse.ca","disneyjunior.ca","disneyjunior.us","pbskids.us","cbeebies.uk","babytv.uk",
        "nickjunior.uk","nickjrplus1.uk","cartoonito.uk"));
    static final Set<String> FAMILY=new HashSet<>(Arrays.asList(
        "cbbc.uk","skykids.uk","disneychannel.ca","disneyxd.ca","disneyxd.us","nicktoons.uk","nicktoons.us",
        "boomerang.uk","boomerang.us","nickelodeon.uk","nickelodeon.ca","cartoonnetwork.uk"));
    static boolean live(int level,String epg,String name,String category){
        if(!valid(level)||epg==null||Discovery.adult(name)||Discovery.adult(category))return false;
        String id=epg.trim().toLowerCase(Locale.ROOT);
        if(!EARLY.contains(id)&&!(level>=KIDS&&FAMILY.contains(id)))return false;
        String station=id.substring(0,id.lastIndexOf('.')).replace("plus1","");
        String label=Discovery.folded(name).replace(" ","").replace("jr","junior");
        return label.contains(station);
    }
}
