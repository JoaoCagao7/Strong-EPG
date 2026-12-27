package net.streamnova.tv;
public class MediaFieldsTest {
    static void eq(String want,String got){if(!want.equals(got))throw new AssertionError(got);}
    public static void main(String[] args){
        eq("https://image.tmdb.org/t/p/w1280/bg.jpg",MediaFields.image("/bg.jpg",false));
        eq("https://image.tmdb.org/t/p/w300/ep.png",MediaFields.image("/ep.png",true));
        eq("",MediaFields.image("/private/my.jpg",true));
        eq("https://x.org/still",MediaFields.image("https://x.org/still",true));
        eq("7.2",MediaFields.score("7,2",10));eq("73",MediaFields.score("73%",100));
        for(String s:new String[]{"0","-1","NaN","null","100","Infinity","tt123"})eq("",MediaFields.score(s,10));
        eq("Stick",MediaFields.clean("EN - Stick (2025) (US)"));
        eq("Stick",MediaFields.clean("EN | 4K - Stick (2025) [US] [HD]"));
        for(String tag:new String[]{"PT - ","FR | ","[EN] ","[PT-BR] 4K - ","BR ｜ ","ES: ","(DE) ","IT – "})
            eq("Stick",MediaFields.clean(tag+"Stick (2025) (BR)"));
        eq("Stick",MediaFields.clean("Stick (2025)"));
        for(String tag:new String[]{"Osn+ - ","OSN+|","OSN+ ","NF ","NF-","[NF] ","NF : ","(Osn+) ","EN | NF - ","NF ┃ 4K - ","Netflix - ","|NF| "})
            eq("Stick",MediaFields.clean(tag+"Stick (2025) (US)","Series | NF"));
        eq("Stick",MediaFields.clean("Other TV - Stick (2025)","EN | Other TV | Drama"));
        eq("Stick",MediaFields.clean("Other TV: Stick (2025) | 4K","EN | Other TV | Drama"));
        eq("Other TV: Stick",MediaFields.clean("Other TV: Stick (2025)","Other TV2"));
        for(String suffix:new String[]{" | 4K"," - FHD"," 1080p"," [MULTI]"," │ HD"," | US | 4K"})
            eq("Stick",MediaFields.clean("\u200f[ NF ] Stick (2025)"+suffix));
        eq("Law & Order",MediaFields.clean("OSN+ | Law & Order (1990) [ HD ]"));
        if(!MediaFields.searchable("Law & Order"))throw new AssertionError();
        for(String bad:new String[]{"","a=b","abc?x","https://example.invalid","a/b","a@b","a\nb","a\\b"})
            if(MediaFields.searchable(bad))throw new AssertionError(bad);
        eq("tt1234567",MediaFields.imdbId("https://www.imdb.com/title/tt1234567/"));
        eq("tt12345678",MediaFields.imdbId(" TT12345678 "));
        for(String bad:new String[]{"tt0","12345678","https://example.invalid/title/tt1234567","tt1234567?query"})
            eq("",MediaFields.imdbId(bad));
        eq("2",MediaFields.ordinal("Season 02",true));
        eq("0",MediaFields.ordinal("S00",true));
        eq("6",MediaFields.ordinal("Ep. 06",false));
        eq("",MediaFields.ordinal("S2E6",false));
        eq("",MediaFields.ordinal("Specials",true));
        eq("Stick",MediaFields.clean("[XYZ] Stick (2025)","XYZ Series"));
        eq("XYZ - Stick",MediaFields.clean("XYZ - Stick","XYZabc"));
        eq("Stick",MediaFields.clean("|OSN+| Stick (2025)"));
        eq("It: Welcome to Derry",MediaFields.clean("NF - It: Welcome to Derry (2025)"));
        eq("Max Headroom",MediaFields.clean("Max Headroom","Max"));
        eq("NF",MediaFields.clean("NF (2025)"));
        eq("Us",MediaFields.clean("Us (2019)"));
        eq("The Office",MediaFields.clean("The Office (US)"));
        eq("Law & Order: SVU",MediaFields.clean("Law & Order: SVU"));
        eq("The Last of Us",MediaFields.clean("The Last of Us"));
        eq("EN-Route",MediaFields.clean("EN-Route"));
        eq("Northline",MediaFields.clean("EN | Northline (2026) [HD]"));
        if(!MediaFields.generic("Episode 06")||MediaFields.generic("Jung and the Restless"))throw new AssertionError();
    }
}
