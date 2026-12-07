    JSONArray catalog(String action)throws Exception{return getArray(action);}
    JSONObject details(boolean movie,String id)throws Exception{
        if(!id.matches("[0-9]+"))throw new IllegalArgumentException("Invalid media identifier");
        return new JSONObject(get(endpoint(movie?"get_vod_info":"get_series_info")+(movie?"&vod_id=":"&series_id=")+id));
    }
    String media(boolean movie,String id,String extension){
        if(!id.matches("[0-9]+"))throw new IllegalArgumentException("Invalid media identifier");
        String ext=extension.matches("[A-Za-z0-9]{1,8}")?extension:"mp4";
        return server+(movie?"/movie/":"/series/")+enc(username).replace("+","%20")+"/"+enc(password).replace("+","%20")+"/"+id+"."+ext;
    }
