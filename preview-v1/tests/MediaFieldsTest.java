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
        eq("The Last of Us",MediaFields.clean("The Last of Us"));
        eq("EN-Route",MediaFields.clean("EN-Route"));
        eq("Northline",MediaFields.clean("EN | Northline (2026) [HD]"));
        if(!MediaFields.generic("Episode 06")||MediaFields.generic("Jung and the Restless"))throw new AssertionError();
    }
}
