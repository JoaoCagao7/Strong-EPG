package net.streamnova.tv;
public class DiscoveryTest {
    private static void ok(boolean pass){if(!pass)throw new AssertionError();}
    public static void main(String[] args){
        for(String name:new String[]{"CTV 2 London","CTV Two","CA | CTV2"})ok(Discovery.matches(name,"ctv2"));
        ok(!Discovery.matches("Fatal Attraction","action")&&!Discovery.matches("Chain Reactions","action"));
        ok(Discovery.matches("Last Action Hero","action"));
        ok(Discovery.matches("  São --- Paulo: Live","são paul"));
        ok(Discovery.matches("The The Last Frontier","the last"));
        ok(!Discovery.matches("...","test")&&!Discovery.matches("Other",""));
        for(String tag:new String[]{"XXX","18+ Movies","Adult | US","Porn","NSFW","PT | +18"})ok(Discovery.adult(tag));
        ok(!Discovery.adult("Adventure"));
        java.util.Set<String> family=Discovery.tags("Animation, Family, Adventure");
        ok(Discovery.rank(family,Discovery.tags("Horror Adventure"),false)==0);
        ok(Discovery.rank(family,Discovery.tags("4K UHD"),false)==0);
        ok(Discovery.rank(family,Discovery.tags("Kids"),false)>0);
        System.out.println("Search, family recommendations and adult markers passed.");
    }
}
