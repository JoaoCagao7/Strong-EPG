package net.streamnova.tv;

import android.util.JsonReader;
import org.json.*;
import java.io.StringReader;

/** Provider and search responses are synthetic. This test makes no external requests. */
public final class CatalogueMetadataTest {
    private static void eq(Object expected,Object actual){
        if(!expected.equals(actual))throw new AssertionError(expected+" != "+actual);
    }
    private static JSONObject show(int id,String name,String year)throws Exception{
        return new JSONObject().put("show",new JSONObject().put("id",id).put("name",name)
            .put("premiered",year+"-10-12"));
    }
    public static void main(String[] args)throws Exception{
        JSONArray hits=new JSONArray().put(JSONObject.NULL).put(show(42,"Law and Order","1990"))
            .put(show(99,"Law and Order: Special Victims Unit","1999"));
        String title=MediaFields.clean("[ OSN+ ] Law & Order (1990) | FHD");
        eq(42,EpisodeLookup.match(hits,title,"1990"));
        eq(-1,EpisodeLookup.match(hits,title,"1999"));
        hits.put(show(43,"Law & Order","2010"));
        eq(-1,EpisodeLookup.match(hits,title,""));
        eq(43,EpisodeLookup.match(hits,title,"2010"));
        hits.put(show(44,"Law & Order","2010"));
        eq(-1,EpisodeLookup.match(hits,title,"2010"));
        eq(19,EpisodeLookup.match(new JSONArray().put(show(19,"Someone’s Story","2010")),"Someone's Story",""));
        JSONArray images=new JSONArray()
            .put(new JSONArray().put(JSONObject.NULL).put(new JSONObject().put("file_path","/wide.jpg")).put("unused"))
            .put(new JSONObject().put("medium","https://example.invalid/thumb").put("original","/wide.jpg"))
            .put("[null,{\"url\":\"/wide.jpg\"}]")
            .put(new JSONArray().put(new JSONArray().put(new JSONArray().put(new JSONArray().put("/deep.jpg")))))
            .put(JSONObject.NULL).put("end");
        try(JsonReader in=new JsonReader(new StringReader(images.toString()))){
            in.beginArray();
            for(int i=0;i<3;i++)eq("https://image.tmdb.org/t/p/w1280/wide.jpg",XtreamClient.readBackdrop(in,0));
            eq("",XtreamClient.readBackdrop(in,0));
            eq("",XtreamClient.readBackdrop(in,0));
            eq("end",in.nextString());
            in.endArray();
        }
        System.out.println("Show disambiguation and streaming backdrop parsing passed.");
    }
}
