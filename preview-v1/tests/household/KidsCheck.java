package net.streamnova.tv;

import org.json.JSONObject;
import net.streamnova.tv.LibraryPage.Entry;

public final class KidsCheck {
    private static void check(boolean v){if(!v)throw new AssertionError();}
    static Entry sample(String title,String year,String group){
        Entry e=new Entry(title,"100","Movie","https://invalid.example/art","mp4","summary","cat");
        e.groupName=group;e.catalogueYear=year;
        return e;
    }
    public static void main(String[] args)throws Exception{
        check(KidsRules.needsPin(true,true,0,1,3));
        check(KidsRules.needsPin(true,true,3,1,2));
        check(KidsRules.needsPin(true,false,1,1,2));
        check(KidsRules.needsPin(true,false,3,1,0));
        check(KidsRules.needsPin(true,true,0,1,0));
        check(!KidsRules.needsPin(true,true,0,1,1));
        check(!KidsRules.needsPin(true,false,2,1,1));
        check(!KidsRules.needsPin(false,true,0,3,0));
        JSONObject choices=new JSONObject();
        java.util.Map<String,Boolean> groups=new java.util.HashMap<>();
        for(String label:new String[]{"EN - FAMILY","EN - KIDS ⁴ᴷ ³⁸⁴⁰ᴾ","EN - IMDb Top 250","EN - Biblical",
                "ENGLISH KIDS","ENGLISH SERIES Dolby Audio","TOP KIDS BLURAY (MULTI-SUBS)",
                "TOP MOVIES 4K","NETFLIX KIDS","NF | Movies","AMAZON KIDS","DISNEY+ KIDS MOVIES",
                "APPLE+ KIDS 4K Dolby Vision","OSN+ SERIES","HBO MAX DOCU-SERIES","DISCOVERY+ SERIES",
                "VIAPLAY KIDS","SKY","SHOWTIME","PEACOCK","NICKELODEON","MARVEL SERIES (MULTI)",
                "PARAMOUNT PICTURES","UNIVERSAL","DREAMWORKS ANIMATION","JAMES BOND 007","CHRISTIAN MOVIES"}){
            Entry item=sample("Unrated","2026",label);
            check(KidsRules.exportable(item,false,false,groups));
            check(!KidsRules.exportable(item,true,false,groups));
            check(!KidsRules.visible(3,KidsRules.result(item,choices)));
        }
        Entry show=new Entry("Sample","101","Series","","","","s");
        show.groupName="APPLE+ SERIES";
        check(KidsRules.exportable(show,false,false,groups));
        for(String label:new String[]{"NETFLIX ASIA","ASIA MOVIES (MULTI-SUBS)","DISCOVERY+ SERIES MENA",
                "EN - ITALIAN SUB ENG","ENGLISH SERIES (TR)","AU | Kids","Unfamiliar group"}){
            check(!KidsRules.exportGroup(label,false)&&KidsRules.exportGroup(label,true));
        }
        for(String label:new String[]{"FOR ADULTS","HBO MAX (ADULT SWIM)","NETFLIX ADULT-SWIM","EN - XXX",
                "EN | 18+","EN - Porn","NETFLIX password=abc","EN https://invalid.example"}){
            check(!KidsRules.exportGroup(label,false)&&!KidsRules.exportGroup(label,true));
        }
        Entry restricted=sample("Sample","2026","EN - KIDS");
        restricted.adult=true;check(!KidsRules.exportable(restricted,false,true,groups));
        restricted.adult=false;restricted.unclassified=true;
        check(!KidsRules.exportable(restricted,false,true,groups));
        restricted.unclassified=false;restricted.meta.genre="Adult";
        check(!KidsRules.exportable(restricted,false,true,groups));
        restricted.meta.genre="";restricted.name="https://invalid.example/movie";
        check(!KidsRules.exportable(restricted,false,true,groups));
        restricted.name="Sample";restricted.meta.imdb="token=secret";restricted.catalogueYear="password=secret";
        check(!KidsRules.report(restricted).contains("secret"));
        Entry e=sample("Frozen (2013)","2013","CA | Animation");
        check(KidsRules.result(e,choices)==2);
        check(!KidsRules.visible(1,2)&&KidsRules.visible(2,2)&&KidsRules.visible(3,2));
        check(KidsRules.result(sample("Toy Story","1995","US | Family"),choices)==1);
        check(KidsRules.result(sample("Black Panther","2018","UK | Movies"),choices)==3);
        check(KidsRules.result(sample("Cars","2006","CA | Adult"),choices)==4);
        check(KidsRules.result(sample("Cars","2006","AU | Children"),choices)==4);
        check(KidsRules.result(sample("Cars","2006","US | Kids"),choices)==1);
        check(KidsRules.result(sample("Cars","2007","US | Kids"),choices)==5);
        check(KidsRules.result(sample("Frozen (2010)","2013","US | Kids"),choices)==5);
        check(KidsRules.result(sample("Frozen Uncut","2013","US | Kids"),choices)==5);
        check(!KidsRules.visible(3,KidsRules.band("TV-14"))&&!KidsRules.visible(3,KidsRules.band("NR")));
        e.meta.imdb="tt9999999";check(KidsRules.result(e,choices)==5);
        check(!KidsRules.report(e).contains("invalid.example"));
        choices.put(KidsRules.key(e),3);check(KidsRules.result(e,choices)==3);
        choices.put(KidsRules.key(e),4);check(KidsRules.result(e,choices)==4);
        e.name="Replacement";check(KidsRules.result(e,choices)==5);
        e.adult=true;choices.put(KidsRules.key(e),1);check(KidsRules.result(e,choices)==4);
        check(KidsRules.live(1,"Treehouse.ca","CA | Treehouse HD","CA"));
        check(KidsRules.live(1,"PBSKids.us","PBS Kids","US"));
        check(KidsRules.live(1,"CBeebies.uk","UK | CBeebies","UK"));
        check(!KidsRules.live(3,"Unknown.uk","UK | Kids","UK"));
        check(!KidsRules.live(3,"CBeebies.uk","UK | Other","UK"));
        check(!KidsRules.live(3,"CartoonNetwork.us","Cartoon Network","US"));
        System.out.println("PASS kids filters, editions, decisions, countries and channel allowlist");
    }
}
