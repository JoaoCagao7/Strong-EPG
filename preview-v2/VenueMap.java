package net.streamnova.tv;

import java.text.Normalizer;
import java.util.*;
import java.util.regex.*;

/** Match only catalogue entries. Never send guide text or channel identifiers to the image host. */
final class VenueMap {
    static final class Art {
        String team; final String path,hash,credit;
        Art(String path,String hash,String credit){this.path=path;this.hash=hash;this.credit=credit;}
    }
    static final Map<String,Map<String,Art>> teams=new LinkedHashMap<>();
    static final List<Art> all=new ArrayList<>();
    private static final Pattern MARKS=Pattern.compile("\\p{M}+"),OTHER=Pattern.compile("[^a-z0-9]+");
    private static final Pattern VS=Pattern.compile("(?i)\\s+(vs?\\.?|versus|x|at|[-–—])\\s+|\\s*(@)\\s*");
    static String norm(String s){
        return OTHER.matcher(MARKS.matcher(Normalizer.normalize(s,Normalizer.Form.NFD)).replaceAll("")
            .toLowerCase(Locale.ROOT)).replaceAll(" ").trim();
    }
    static void add(String league,String path,String hash,String credit,String... names){
        Art a=new Art(path,hash,credit);
        a.team=names[0];all.add(a);
        if(!teams.containsKey(league))teams.put(league,new HashMap<>());
        for(String name:names)teams.get(league).put(norm(name),a);
    }
    static {VenueList.install();}
    private static Art side(Map<String,Art> map,String part){
        String[] words=norm(part).split(" ");
        for(int n=Math.min(5,words.length);n>0;n--)for(int i=0;i+n<=words.length;i++){
            String key=words[i];
            for(int j=1;j<n;j++)key+=" "+words[i+j];
            Art a=map.get(key);
            if(a!=null)return a;
        }
        return null;
    }
    static List<String> clubs(String title,String league){
        if(title==null||title.length()>240||"F1".equals(league))return Collections.emptyList();
        boolean soccer=Arrays.asList("Soccer","Champions League","UEFA","Portuguese Sports","Europa League","Conference League").contains(league);
        boolean known=teams.containsKey(league)&&!soccer;
        if(!known&&!soccer&&!Arrays.asList("Sports","All sports").contains(league))return Collections.emptyList();
        Matcher vs=VS.matcher(title);
        List<String> result=new ArrayList<>(2);
        while(vs.find()){
            String one=title.substring(0,vs.start()),two=title.substring(vs.end());
            Set<String> first=new HashSet<>(),second=new HashSet<>();
            for(String key:teams.keySet()){
                if(known&&!league.equals(key)||teams.get(key).containsKey("shared"))continue;
                if(soccer&&Arrays.asList("NFL","NHL","NBA").contains(key))continue;
                Art a=side(teams.get(key),one),b=side(teams.get(key),two);
                if(!soccer&&!known&&(a==null||b==null))continue;
                if(a!=null)first.add(a.team);
                if(b!=null)second.add(b.team);
            }
            if(first.size()==1&&second.size()==1&&!first.equals(second))return Arrays.asList(first.iterator().next(),second.iterator().next());
            if(known&&result.isEmpty()&&first.size()+second.size()==1){result.addAll(first);result.addAll(second);}
        }
        return result;
    }
    static Art find(String title,String league){
        if("Champions League".equals(league)||"F1".equals(league))return teams.get(league).get("shared");
        if(title==null||title.length()>240)return null;
        Matcher vs=VS.matcher(title);
        boolean known=teams.containsKey(league);
        if(!known&&!Arrays.asList("Soccer","All sports","Sports","Portuguese Sports","UEFA").contains(league))return null;
        while(vs.find()){
            boolean away=vs.group(2)!=null||"at".equalsIgnoreCase(vs.group(1));
            String home=away?title.substring(vs.end()):title.substring(0,vs.start());
            String guest=away?title.substring(0,vs.start()):title.substring(vs.end());
            if(known){
                Art a=side(teams.get(league),home);
                if(a!=null)return a;
            }else for(Map.Entry<String,Map<String,Art>> e:teams.entrySet()){
                if(e.getKey().equals("F1")||e.getKey().equals("Champions League"))continue;
                Art a=side(e.getValue(),home),b=side(e.getValue(),guest);
                if(a!=null&&b!=null&&a!=b)return a;
            }
        }
        return null;
    }
}
