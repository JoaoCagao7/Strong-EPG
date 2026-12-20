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
        java.util.Random r=new java.util.Random(18);
        String[] words={"BBC","CTV","two","TSN","2","Café","Ação","St.","Racing","series","Needle","1","x","TV"};
        for(int n=0;n<5000;n++){
            String title=words[r.nextInt(words.length)]+" - "+words[r.nextInt(words.length)]+" "+words[r.nextInt(words.length)];
            String key=Discovery.folded(title);
            for(int end=2;end<=key.length();end++){
                String q=key.substring(0,end).trim(), old=key.substring(0,end-1).trim();
                if(Discovery.refines(old,q)&&Discovery.matches(title,q))ok(Discovery.matches(title,old));
            }
        }
        ok(!Discovery.refines("ctv","ctv2")&&!Discovery.refines("tsn","tsn2")&&!Discovery.refines("bbc","bbc1"));
        ok(!Discovery.refines("show","sho")&&Discovery.refines("nee","needle"));
        System.out.println("Search,  family recommendations and adult markers passed.");
    }
}
