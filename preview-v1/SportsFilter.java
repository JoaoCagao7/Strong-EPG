package net.streamnova.tv;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Curate the Sports index only. The guide, search and channel list stay intact. */
final class SportsFilter {
    private static Pattern words(String s){return Pattern.compile("(?i)\\b(?:"+s+")\\b");}
    private static final Pattern FIGHT=words("ufc\\d*|ultimate fighting championship|fight night|mma|the ultimate fighter");
    private static final Pattern ALTERNATE=words("w\\s*nba|nba\\s*g[ -]?league|g[ -]?league|ncaa\\w*|nca[aw]*b|ncaam|ncaaw|cbb|college|university|women['’]?s?|wnit|euroleague|fiba|basketball champions league|summer league|high school|march madness");
    private static final Pattern PRO=words("nba|national basketball association");
    private static final Pattern TEAM=words("hawks|celtics|nets|hornets|bulls|cavaliers|cavs|mavericks|mavs|nuggets|pistons|warriors|rockets|pacers|clippers|lakers|grizzlies|heat|bucks|timberwolves|wolves|pelicans|knicks|thunder|magic|76ers|sixers|suns|trail blazers|blazers|kings|spurs|raptors|jazz|wizards");
    private static final Pattern PPV=words("pay per view|ppv\\d*|expired|placeholder|off air|tba|tbd|test feed");
    private static final Pattern DATE=Pattern.compile("\\b\\d{1,2}[/.\\-]\\d{1,2}(?:[/.\\-]\\d{2,4})?\\b");
    static boolean fight(String text){return FIGHT.matcher(text).find();}
    static boolean unverified(String source){return fight(source)||PPV.matcher(source).find()||DATE.matcher(source).find();}
    static boolean nba(String title,String source){
        if(ALTERNATE.matcher(title).find()||ALTERNATE.matcher(source).find())return false;
        if(PRO.matcher(title).find())return true;
        Matcher teams=TEAM.matcher(title);
        return teams.find()&&teams.find();
    }
}
