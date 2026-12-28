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
