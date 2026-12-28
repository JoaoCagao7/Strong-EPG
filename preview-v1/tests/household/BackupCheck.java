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
                KidsCheck.main(new String[0]);
                TwoTvs.main(new String[]{"http://127.0.0.1:17291"});
                TvHouse basement=new TvHouse(this,"basement"), kitchen=new TvHouse(this,"kitchen");
                basement.tv.edit().putStringSet("favourites/basement",Collections.singleton("B")).putStringSet("favourites/kitchen",Collections.singleton("K"))
                        .putInt("picture_mode",2).putBoolean("autoplay",true).commit();
                basement.prefs("watch_basement").edit().putLong("recent/Movie/1",40).putLong("position/Movie/1",30).commit();
                kitchen.prefs("watch_kitchen").edit().putLong("recent/Movie/1",20).putLong("position/Movie/1",80).commit();
                SharedPreferences cats=kitchen.prefs("category_customizations");
                cats.edit().putString("account_kitchen","{\"order\":[\"CA\",\"US\"]}").putString("account_basement","{\"hidden\":[\"CA\"]}").commit();
                kitchen.meta.edit().putString(kitchen.lockKey(),"test").commit();kitchen.add("Test",2);String other=kitchen.selected();
                Household.Snapshot a=kitchen.snapshot(),b=basement.snapshot();
                a.layout.getJSONObject("main").getJSONObject("options").put("autoplay",false);
                String pw=Household.secret(),primaryKey=Household.secret();
                Household kitchenApi=new Household("account",pw,new Household.Remote("http://127.0.0.1:17291"));
                Household secondaryApi=new Household("account",pw,new Household.Remote("http://127.0.0.1:17291"));
                a=kitchenApi.sync(a,primaryKey,true);
                basement.apply(secondaryApi.sync(b,null,false),true);
                TwoTvs.check(kitchenApi.sync(a,primaryKey,false).history.getJSONObject("main").getLong("position/Movie/1")==30);
                TwoTvs.check(basement.band(other)==2);
                String target=basement.scope("main");
                TwoTvs.check(!target.equals("basement")&&basement.mirror());
                TwoTvs.check(basement.tv.getStringSet("favourites/"+target,null).contains("K"));
                TwoTvs.check(cats.getString("account_"+target,"").equals(cats.getString("account_kitchen","")));
                TwoTvs.check(!basement.tv.getBoolean("autoplay",true)&&basement.tv.getInt("picture_mode",0)==2);
                TwoTvs.check(basement.prefs("watch_"+target).getLong("position/Movie/1",0)==30);
                TwoTvs.check(!basement.prefs("watch_"+basement.scope(other)).contains("position/Movie/1"));
                basement.restore();
                TwoTvs.check(basement.scope("main").equals("basement")&&basement.tv.getBoolean("autoplay",false));
                TwoTvs.check(basement.tv.getStringSet("favourites/basement",null).contains("B"));
                TwoTvs.check(cats.getString("account_basement","").contains("hidden"));
                TwoTvs.check(basement.prefs("watch_basement").getLong("position/Movie/1",0)==30);
                android.util.Log.i("HouseCheck","PASS mirror, profiles, kids, merge, local tuning, restore");
            }catch(Throwable e){android.util.Log.e("HouseCheck","FAIL",e);}
            finish();
        }).start();
    }
}
