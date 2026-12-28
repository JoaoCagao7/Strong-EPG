package net.streamnova.tv;

import android.app.Activity;
import android.os.Bundle;
import android.content.SharedPreferences;
import java.util.Collections;
import org.json.JSONObject;

// Injected into the disposable test APK only.
public final class BackupCheck extends Activity {
    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        new Thread(()->{
            try{
                TwoTvs.check(FamilyFeed.due(1,21600001)&&!FamilyFeed.due(1,21600000)&&FamilyFeed.due(0,1));
                LibraryPage.Entry test=new LibraryPage.Entry("Sample","12","Movie","","mp4","","3");
                test.catalogueYear="2020";test.groupName="EN - KIDS";
                JSONObject rules=new JSONObject().put(FamilyFeed.key(test),new org.json.JSONArray("[2,\"2020\"]"));
                TwoTvs.check(FamilyFeed.level(test,rules)==2);
                test.catalogueYear="2021";TwoTvs.check(FamilyFeed.level(test,rules)==5);
                test.adult=true;TwoTvs.check(FamilyFeed.level(test,rules)==4);
                android.util.Log.i("HouseCheck","PASS schedule, approval and edition guards");
                KidsCheck.main(new String[0]);
                TvHouse primaryTest=new TvHouse(this,"parentTest"),mirrorTest=new TvHouse(this,"childTest");
                primaryTest.saveProfile("main","Test",0);
                try{primaryTest.saveProfile(null,"Child",2,1);throw new AssertionError();}catch(java.io.IOException expected){}
                primaryTest.meta.edit().putString(primaryTest.lockKey(),java.util.UUID.randomUUID()+":"+android.util.Base64.encodeToString(new byte[32],2)).commit();
                primaryTest.saveProfile(null,"Child",2,1);
                primaryTest.meta.edit().putString("approved193/parentTest",rules.toString()).putLong("revision193/parentTest",9).commit();
                String child=primaryTest.selected();Household.Snapshot family=primaryTest.snapshot();
                mirrorTest.apply(family,true);
                TwoTvs.check(mirrorTest.band(child)==1&&mirrorTest.meta.contains(mirrorTest.lockKey()));
                TwoTvs.check(mirrorTest.meta.getString("approved193/"+mirrorTest.scope("main"),"").equals(rules.toString()));
                mirrorTest.confirm(child);
                primaryTest.confirm("main");mirrorTest.apply(primaryTest.snapshot(),false);
                TwoTvs.check(mirrorTest.selected().equals(child)&&mirrorTest.band(child)==1);
                family.layout.getJSONObject(child).put("band",0);
                try{mirrorTest.apply(family,false);throw new AssertionError();}catch(java.io.IOException expected){}
                android.util.Log.i("HouseCheck","PASS PIN required, independent selection and no child promotion");
                TwoTvs.main(new String[]{"http://127.0.0.1:17291"});
                TvHouse basement=new TvHouse(this,"basement"), kitchen=new TvHouse(this,"kitchen");
                basement.tv.edit().putStringSet("favourites/basement",Collections.singleton("B")).putStringSet("favourites/kitchen",Collections.singleton("K"))
                        .putInt("picture_mode",2).putBoolean("autoplay",true).commit();
                basement.prefs("watch_basement").edit().putLong("recent/Movie/1",40).putLong("position/Movie/1",30).commit();
                kitchen.prefs("watch_kitchen").edit().putLong("recent/Movie/1",20).putLong("position/Movie/1",80).commit();
                SharedPreferences cats=kitchen.prefs("category_customizations");
                cats.edit().putString("account_kitchen","{\"order\":[\"CA\",\"US\"]}").putString("account_basement","{\"hidden\":[\"CA\"]}").commit();
                TwoTvs.check(kitchen.profiles().length()==1&&basement.profiles().length()==1);
                cats.edit().putString("account_kitchen/movies","{\"hidden\":[\"123\"]}")
                    .putString("account_kitchen/series","{\"order\":[\"X\",\"Y\"]}").commit();
                kitchen.prefs("watch_kitchen").edit().putBoolean("fav/Movie/1",true).commit();
                TwoTvs.check(!kitchen.ready());
                kitchen.saveProfile("main","Chris",3);
                kitchen.meta.edit().putBoolean("read191",true).commit();kitchen.confirm("main");
                TwoTvs.check(kitchen.ready()&&kitchen.scope("main").equals("kitchen"));
                try{kitchen.saveProfile(null," chris ",1);throw new AssertionError();}catch(java.io.IOException expected){}
                try{kitchen.saveProfile(null,"   ",2);throw new AssertionError();}catch(java.io.IOException expected){}
                kitchen.saveProfile(null,"Alex",2);
                String adult=kitchen.selected();
                TwoTvs.check(!adult.equals("main"));
                TwoTvs.check(!kitchen.prefs("watch_"+kitchen.scope(adult)).contains("position/Movie/1"));
                Household.Snapshot a=kitchen.snapshot(),b=basement.snapshot();
                a.layout.getJSONObject("main").getJSONObject("options").put("autoplay",false);
                String pw=Household.secret(),primaryKey=Household.secret();
                Household kitchenApi=new Household("account",pw,new Household.Remote("http://127.0.0.1:17291"));
                Household secondaryApi=new Household("account",pw,new Household.Remote("http://127.0.0.1:17291"));
                a=kitchenApi.sync(a,primaryKey,true);
                basement.apply(secondaryApi.sync(b,null,false),true);
                TwoTvs.check(kitchenApi.sync(a,primaryKey,false).history.getJSONObject("main").getLong("position/Movie/1")==30);
                String target=basement.scope("main");
                TwoTvs.check(!target.equals("basement")&&basement.mirror());
                TwoTvs.check(basement.tv.getStringSet("favourites/"+target,null).contains("K"));
                TwoTvs.check(cats.getString("account_"+target,"").equals(cats.getString("account_kitchen","")));
                TwoTvs.check(!basement.tv.getBoolean("autoplay",true)&&basement.tv.getInt("picture_mode",0)==2);
                TwoTvs.check(basement.prefs("watch_"+target).getLong("position/Movie/1",0)==30);
                TwoTvs.check(basement.prefs("watch_"+target).getBoolean("fav/Movie/1",false));
                for (String part:TvHouse.PARTS)
                    TwoTvs.check(cats.getString("account_"+target+part,"").equals(cats.getString("account_kitchen"+part,"")));
                basement.prefs("watch_"+target).edit().putLong("changed/Movie/1",90).putLong("position/Movie/1",12).commit();
                Household.Snapshot sent=secondaryApi.sync(basement.snapshot(),null,false);
                kitchen.apply(kitchenApi.sync(a,primaryKey,false),false);
                TwoTvs.check(kitchen.prefs("watch_kitchen").getLong("position/Movie/1",0)==12);
                TwoTvs.check(sent.layout.length()==2);
                TwoTvs.check(basement.profiles().getString(adult).equals("Alex")&&basement.avatars().getInt(adult)==2);
                TwoTvs.check(!basement.prefs("watch_"+basement.scope(adult)).contains("position/Movie/1"));
                try{basement.saveProfile(null,"Extra",1);throw new AssertionError();}catch(java.io.IOException expected){}
                basement.restore();
                TwoTvs.check(basement.scope("main").equals("basement")&&basement.tv.getBoolean("autoplay",false));
                TwoTvs.check(basement.tv.getStringSet("favourites/basement",null).contains("B"));
                TwoTvs.check(cats.getString("account_basement","").contains("hidden"));
                TwoTvs.check(basement.prefs("watch_basement").getLong("position/Movie/1",0)==30);
                for(int attempt=0;attempt<5;attempt++)try{
                    java.net.HttpURLConnection pairing=(java.net.HttpURLConnection)new java.net.URL(FamilyFeed.SERVICE).openConnection();
                    pairing.setRequestMethod("POST");pairing.setInstanceFollowRedirects(false);pairing.setDoOutput(true);pairing.setRequestProperty("Content-Type","application/json");
                    pairing.setConnectTimeout(10000);pairing.setReadTimeout(15000);pairing.setFixedLengthStreamingMode(2);
                    try(java.io.OutputStream os=pairing.getOutputStream()){os.write("{}".getBytes("UTF-8"));}
                    int status=pairing.getResponseCode();pairing.disconnect();
                    android.util.Log.i("HouseCheck","Preview API unauthenticated HTTP "+status);
                    if(status>=500)throw new java.io.IOException();
                    TwoTvs.check(status==401);break;
                }catch(java.io.IOException e){
                    android.util.Log.i("HouseCheck","Waiting for network: "+e.getClass().getSimpleName());
                    if(attempt==4)throw e;
                    Thread.sleep(2500);
                }
                Household.Remote live=new Household.Remote(HouseMenu.SERVICE);
                String synthetic=Household.secret(),pw2=Household.secret(),proof=Household.secret();
                Household primary=new Household(synthetic,pw2,live);
                Household secondary=new Household(synthetic,pw2,live);
                Household.Snapshot sample=kitchen.snapshot();
                // The live synthetic account has no connection to the local test server's revision.
                Household.Snapshot seeded=primary.sync(new Household.Snapshot(sample.layout,sample.history,0),proof,true);
                try {
                    Household.Snapshot linked=secondary.sync(new Household.Snapshot(b.layout,new JSONObject(),0),null,false);
                    TwoTvs.check(linked.layout.getJSONObject(adult).getInt("avatar")==2);
                    linked.history.getJSONObject(adult).put("changed/Movie/22",123).put("position/Movie/22",456);
                    secondary.sync(linked,null,false);
                    Household.Snapshot received=primary.sync(seeded,proof,false);
                    TwoTvs.check(received.history.getJSONObject(adult).getLong("position/Movie/22")==456);
                    TwoTvs.check(!received.history.getJSONObject("main").has("position/Movie/22"));
                }finally{
                    JSONObject req=new JSONObject().put("access",primary.access);
                    long rev=live.send(req).getLong("rev");
                    TwoTvs.check(live.send(req.put("rev",rev).put("owner",proof).put("remove",true)).getBoolean("deleted"));
                }
                android.util.Log.i("HouseCheck","Verified remote sync, two adult profiles, encrypted round trip and cleanup");
                android.util.Log.i("HouseCheck","PASS mirror, media categories, favourites, two-way progress, local tuning, restore");
            }catch(Throwable e){android.util.Log.e("HouseCheck","FAIL "+e.getClass().getSimpleName()+" at "+e.getStackTrace()[0],e);}
            finish();
        }).start();
    }
}
