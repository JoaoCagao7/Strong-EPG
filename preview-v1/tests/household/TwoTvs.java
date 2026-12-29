package net.streamnova.tv;
import org.json.JSONObject;
import java.io.IOException;
public class TwoTvs {
 static void check(boolean ok){if(!ok)throw new AssertionError();}
 static JSONObject data(String name,Object v)throws Exception{return new JSONObject().put(name,v);}
 static JSONObject movie(long t,long position)throws Exception{
    return data("recent/Movie/77",t).put("position/Movie/77",position);
 }
 static Household.Snapshot local(String name,JSONObject watch)throws Exception{
    return new Household.Snapshot(data("main",data("name",name)).put("second",data("name","Second")),data("main",watch),0);
 }
 public static void main(String[] args)throws Exception{
    Household.Transport service=new Household.Remote(args[0]);
    String user="sample"+Household.secret(),pw=Household.secret(),owner=Household.secret();
    Household.Transport inspect=req->{check(!req.toString().contains(pw)&&!req.toString().contains(user)&&!req.toString().contains("Movie/"));return service.send(req);};
    Household kitchen=new Household(user,pw,inspect),basement=new Household(user,pw,inspect);
    Household.Snapshot a=local("Kitchen",movie(1,900)),b=local("Basement",movie(2,12));
    a=kitchen.sync(a,owner,true);
    try{basement.sync(b,Household.secret(),true);throw new AssertionError();}catch(Household.Conflict expected){}
    Household.Snapshot single=new Household.Snapshot(data("main",data("name","Home")),b.history,0);
    try{kitchen.sync(single,owner,false,true);throw new AssertionError("Sync-only build replaced a multi-profile household");}
    catch(IOException expected){}
    b=basement.sync(b,null,false);
    check(b.layout.getJSONObject("main").getString("name").equals("Kitchen"));
    a=kitchen.sync(a,owner,false);
    check(a.history.getJSONObject("main").getLong("position/Movie/77")==12);
    check(!a.history.getJSONObject("second").has("position/Movie/77"));
    JSONObject recent=a.history.getJSONObject("main");
    recent.put("changed/Movie/77",3).put("done/Movie/77",true).remove("position/Movie/77");
    kitchen.sync(a,owner,false);
    b=basement.sync(b,null,false);
    check(!b.history.getJSONObject("main").has("position/Movie/77"));
    try{new Household(user+"2",pw,inspect).sync(b,null,false);throw new AssertionError();}catch(IOException expected){}
    JSONObject first=data("recent/Series/1",21).put("last/Series/1","Episode/3").put("position/Episode/3",700);
    JSONObject second=data("recent/Series/1",22).put("last/Series/1","Episode/4").put("position/Episode/4",300);
    JSONObject both=Household.merge(first,second);
    check(both.getString("last/Series/1").equals("Episode/4")&&both.getLong("position/Episode/3")==700);
    JSONObject forgotten=Household.merge(both,data("removed/Series/1",23));
    check(!Household.merge(forgotten,first).has("recent/Series/1"));
    String box=kitchen.seal("layout",a.layout);
    try{basement.open("progress",box);throw new AssertionError();}catch(java.security.GeneralSecurityException expected){}
    System.out.println("Two TVs passed: encrypted setup, primary lock, newer shorter resume, completion, profile and account isolation");
 }
}
