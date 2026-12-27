package net.streamnova.tv;
import org.json.*;
public class EpisodeFieldsTest {
    static void eq(String expected,String got){if(!expected.equals(got))throw new AssertionError(got);}
    public static void main(String[] args)throws Exception{
        JSONObject row=new JSONObject().put("episode_num",6).put("season",2)
                .put("info",new JSONObject().put("still_path","/still6.jpg")
                .put("name","Jung and the Restless").put("duration_secs",1740)
                .put("overview","Episode test").put("air_date","2026-11-30").toString());
        EpisodeInfo episode=new EpisodeInfo(row);
        eq("Jung and the Restless",episode.field("title","name"));
        eq("Episode test",episode.field("plot","overview"));
        eq("29 min",episode.runtime());
        eq("2026-11-30",episode.field("air_date"));
        eq("https://image.tmdb.org/t/p/w300/still6.jpg",episode.artwork(true,"still_path"));
        EpisodeInfo movie=new EpisodeInfo(new JSONObject().put("info",new JSONObject()
            .put("backdrop_path",new JSONArray().put(JSONObject.NULL).put("/film.jpg"))
            .put("imdb_id","tt1234567").put("rating_5based","4.1").put("imdb_rating","7.2")
            .put("metacritic",62).put("tomatometer","89%")));
        eq("https://image.tmdb.org/t/p/w1280/film.jpg",movie.artwork(false,"backdrop_path"));
        eq("IMDb 7.2/10    •    Rotten Tomatoes 89%    •    Metacritic 62/100",movie.ratings());
        eq("8.2",new EpisodeInfo(new JSONObject().put("rating_5based",4.1)).rating());
        eq("",new EpisodeInfo(new JSONObject().put("imdb_id","tt123")).ratings());
        eq("https://sample.invalid/s.jpg",new EpisodeInfo(new JSONObject().put("image",new JSONObject()
                .put("medium","https://sample.invalid/s.jpg"))).artwork(true,"image"));
        eq("6",EpisodeInfo.episodeNumber(new JSONObject().put("episode_num",JSONObject.NULL)
                .put("episode_number","E06"),"1"));
        eq("2A",EpisodeInfo.episodeNumber(new JSONObject().put("episode_num","2A"),"2"));
        eq("2",EpisodeInfo.episodeNumber(new JSONObject().put("number",2),""));
        eq("29 min",new EpisodeInfo(row.put("duration","00:00:00")).runtime());
        EpisodeInfo nested=new EpisodeInfo(new JSONObject().put("movie_data",new JSONObject()
                .put("imdb","https://www.imdb.com/title/tt1234567/")
                .put("images",new JSONObject().put("backdrops","[null,{\"file_path\":\"/wide.jpg\"}]"))));
        eq("tt1234567",nested.imdbId());
        eq("https://image.tmdb.org/t/p/w1280/wide.jpg",nested.backdrop());
        eq("https://example.invalid/wide",new EpisodeInfo(new JSONObject().put("backdrop",new JSONObject()
                .put("medium","https://example.invalid/small").put("original","https://example.invalid/wide"))).backdrop());
        System.out.println("Episode fields, provider artwork, ratings and IMDb identifiers passed.");
    }
}
