package net.streamnova.tv;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Enrich only recognisable sports broadcasts, using evidence from this XMLTV record. */
final class SportsListing {
    private static final Pattern BROADCAST=Pattern.compile("(?i)^(?:live\\s*[:–-]\\s*)?"
        +"(nba(?: basketball)?|wnba(?: basketball)?|nfl(?: football)?|nhl(?: hockey)?|pwhl(?: hockey)?|mlb(?: baseball)?"
        +"|formula (?:1|one)(?: racing)?|f1|ufc(?: fight night)?|mma|motogp|nascar"
        +"|(?:uefa )?(?:champions league|europa league|conference league)|premier league(?: soccer)?|liga portugal|la liga|serie a"
        +"|(?:women's |men's )?college (?:basketball|football|hockey)|soccer|football|basketball|hockey|baseball"
        +"|tennis|cricket|rugby|golf|boxing|curling|volleyball|lacrosse)"
        +"(?:\\s*[:|–—]\\s*|\\s+-\\s+|$)(.*)$");
    private static final Pattern LIVE_MARK=Pattern.compile("\\s*(?:ᴸᶦᵛᵉ|\\((?i:live|direto)\\))\\s*$");
    private static final Pattern VERSUS=Pattern.compile("(?i)\\s+(?:vs?\\.?|versus|at|@|x)\\s+");
    private static final Pattern SESSION=Pattern.compile("(?i)\\b(?:grand prix|qualifying|sprint|practice|prelims?|main card|fight night|round [1-9]|open championship|finals?)\\b");
    private static final Pattern PLACEHOLDER=Pattern.compile("(?i)\\b(?:tba|tbd|to be (?:announced|determined))\\b");
    // Capitalised participant names, including multiword cities and accented surnames.
    private static final String TEAM="[\\p{Lu}\\d][\\p{L}\\p{M}\\d'’.-]*(?:\\s+(?:(?:de|da|dos|of|and)\\s+)?[\\p{Lu}\\d][\\p{L}\\p{M}\\d'’.-]*){0,6}";
    private static final Pattern PAIR=Pattern.compile("^(?:The |the )?("+TEAM+")\\s+(?i:host(?:s)?|face(?:s)?|play(?:s)?|take(?:s)? on|visit(?:s)?|meet(?:s)?|vs?\\.?|versus|at|@)\\s+(?:the )?("+TEAM+")(?=\\s|[,;.!?]|$)");
    private static final Pattern VENUE=Pattern.compile("(?i)^(?:from|live from|coverage|tonight|action|game|match|practice|qualifying|race)\\b");
    static String label(String title,String subtitle,String description){
        String clean=LIVE_MARK.matcher(title.trim()).replaceFirst("");
        Matcher broadcast=BROADCAST.matcher(clean);
        if(!broadcast.matches())return title;
        String sport=broadcast.group(1),detail=broadcast.group(2).trim();
        String league=sport.split(" ")[0].toUpperCase(Locale.ROOT);
        if(sport.toLowerCase(Locale.ROOT).startsWith("formula "))league="F1";
        else if(!league.matches("NBA|WNBA|NFL|NHL|PWHL|MLB|UFC|F1"))league=sport;
        boolean motorsport=league.equals("F1")||league.equalsIgnoreCase("MotoGP")||league.equalsIgnoreCase("NASCAR");
        for(String raw:new String[]{detail,subtitle}){
            String candidate=raw.trim();
            if(candidate.isEmpty()||candidate.length()>140||PLACEHOLDER.matcher(candidate).find())continue;
            if(SESSION.matcher(candidate).find())return league+" · "+candidate;
            if(!motorsport&&VERSUS.matcher(candidate).find()&&!VENUE.matcher(candidate).lookingAt())
                return league+" · "+VERSUS.matcher(candidate).replaceFirst(" vs ");
            // A subtitle is the guide's explicit event label, including individual sports
            // such as golf where the tournament has no pair of opposing teams.
            if(raw==subtitle&&!candidate.equalsIgnoreCase(sport)&&!candidate.equalsIgnoreCase(title)
                    &&!candidate.matches("(?i)^(?:live|sports?|episode \\d+|coverage|new)$")
                    &&!candidate.toLowerCase(Locale.ROOT).startsWith("from "))return league+" · "+candidate;
        }
        if(!detail.isEmpty()&&!PLACEHOLDER.matcher(detail).find())return title;
        String desc=description.trim();
        if((motorsport||league.equals("UFC"))&&!desc.isEmpty()){
            String event=desc.split("[.!?]\\s+|\\s+from\\s+",2)[0].replaceFirst("[.!?]$","").trim();
            if(event.length()<=85&&SESSION.matcher(event).find()&&!event.toLowerCase(Locale.ROOT).startsWith("from "))
                return league+" · "+event;
        }
        if(!motorsport&&!VENUE.matcher(desc).lookingAt()){
            String sentence=desc.split("[.!?]\\s+",2)[0];
            Matcher pair=PAIR.matcher(sentence);
            if(pair.find()){
                String second=pair.group(2).replaceFirst("[.]+$","");
                // Avoid turning an ordinary sentence about a venue into a fixture.
                if(!PLACEHOLDER.matcher(pair.group()).find())return league+" · "+pair.group(1)+" vs "+second;
            }
        }
        return title;
    }
}
