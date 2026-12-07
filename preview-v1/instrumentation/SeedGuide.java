package net.streamnova.fixture;

import android.app.Instrumentation;
import android.app.Activity;
import android.os.Bundle;
import org.json.*;
import java.io.*;
import java.util.zip.GZIPOutputStream;

/** Runs only under the isolated CI test signer; seeds a normal cached TV schedule. */
public final class SeedGuide extends Instrumentation {
    @Override public void onCreate(Bundle args){super.onCreate(args);start();}
    @Override public void onStart(){
        Bundle result=new Bundle();
        try{
            long now=System.currentTimeMillis()/1800000L*1800000L;
            JSONObject shows=new JSONObject();
            String[][] entries={{"one","Hockey Central"},{"two","Sports Desk"},{"three","Toronto vs Boston"},{"four","Toronto vs Boston"}};
            for(String[] row:entries){
                JSONArray list=new JSONArray();
                list.put(new JSONArray().put(row[1]).put(now-1800000L).put(now+1800000L).put("Coverage from the rink."));
                list.put(new JSONArray().put("Evening highlights").put(now+1800000L).put(now+7200000L).put("Tonight’s games and interviews."));
                shows.put(row[0],list);
            }
            File file=new File(getTargetContext().getFilesDir(),"streamnova-guide-parsed-v2.json.gz");
            try(OutputStream out=new GZIPOutputStream(new FileOutputStream(file))){
                out.write(new JSONObject().put("version",2).put("names",new JSONObject()).put("shows",shows).toString().getBytes("UTF-8"));
            }
            result.putString("fixture","ready");finish(Activity.RESULT_OK,result);
        }catch(Exception ex){result.putString("fixture","failed");finish(Activity.RESULT_CANCELED,result);}
    }
}
