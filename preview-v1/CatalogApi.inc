    java.util.List<Models.Category> mediaGroups(boolean movie)throws Exception{
        JSONArray reply=getArray(movie?"get_vod_categories":"get_series_categories");
        java.util.List<Models.Category> groups=new java.util.ArrayList<>();
        java.util.Set<String> ids=new java.util.HashSet<>();
        for(int i=0;i<reply.length();i++){
            JSONObject item=reply.optJSONObject(i);
            if(item==null)continue;
            String id=item.optString("category_id","");
            if(!id.isEmpty()&&ids.add(id))groups.add(new Models.Category(id,item.optString("category_name","Category "+id)));
        }
        return groups;
    }
    java.util.List<LibraryPage.Entry> catalog(boolean movie)throws Exception{
        String path=endpoint(movie?"get_vod_streams":"get_series");
        HttpURLConnection conn=openApi(path,12000,25000);
        try{
            return readTitles(movie,conn);
        }catch(java.net.ProtocolException | java.io.EOFException | java.net.SocketException | java.util.zip.ZipException interrupted){
            // A truncated response is never published or cached. Retry the body once
            // after a successful HTTP status, using a fresh list and connection.
            if(Thread.currentThread().isInterrupted())throw interrupted;
            return readTitles(movie,openApi(path,12000,25000));
        }
    }
    // Read one image at a time even for very large catalogues. Skip unused
    // resolutions and consume the rest of each container before returning.
    static String readBackdrop(android.util.JsonReader json,int depth)throws java.io.IOException{
        String result="";
        if(depth>3){json.skipValue();return result;}
        switch(json.peek()){
            case STRING:return EpisodeInfo.imageValue(json.nextString(),false,depth);
            case BEGIN_ARRAY:
                json.beginArray();
                while(json.hasNext()){
                    if(result.isEmpty())result=readBackdrop(json,depth+1);
                    else json.skipValue();
                }
                json.endArray();
                break;
            case BEGIN_OBJECT:
                int best=0;
                json.beginObject();
                while(json.hasNext()){
                    String key=json.nextName();
                    int priority=key.equals("file_path")?4:key.equals("original")?3:key.equals("url")?2:key.equals("medium")?1:0;
                    if(priority<=best){json.skipValue();continue;}
                    String url=readBackdrop(json,depth+1);
                    if(!url.isEmpty()){best=priority;result=url;}
                }
                json.endObject();
                break;
            default:json.skipValue();
        }
        return result;
    }
    private java.util.List<LibraryPage.Entry> readTitles(boolean movie,HttpURLConnection conn)throws java.io.IOException{
        java.util.List<LibraryPage.Entry> titles=new java.util.ArrayList<>();
        try{
            try(android.util.JsonReader json=new android.util.JsonReader(new java.io.InputStreamReader(conn.getInputStream(),StandardCharsets.UTF_8))){
                json.beginArray();
                while(json.hasNext()){
                    if(Thread.currentThread().isInterrupted())throw new java.io.InterruptedIOException();
                    if(json.peek()!=android.util.JsonToken.BEGIN_OBJECT){json.skipValue();continue;}
                    String name="",id="",art="",ext="mp4",summary="",category="";
                    LibraryPage.Metadata meta=new LibraryPage.Metadata();
                    json.beginObject();
                    while(json.hasNext()){
                        String field=json.nextName();android.util.JsonToken token=json.peek();
                        switch(field){
                            case "backdrop":case "fanart":case "backdrop_path":case "background":case "backdrop_url":case "backdrops":
                                String wide=readBackdrop(json,0);
                                if(!wide.isEmpty()&&(meta.backdrop.isEmpty()||field.equals("backdrop_path")))meta.backdrop=wide;
                                continue;
                        }
                        if(field.equals("is_adult")||field.equals("adult")||field.equals("isAdult")){
                            if(token==android.util.JsonToken.BOOLEAN)meta.adult|=json.nextBoolean();
                            else if(token==android.util.JsonToken.STRING||token==android.util.JsonToken.NUMBER)
                                meta.adult|=json.nextString().matches("(?i)1|true|yes");
                            else json.skipValue();
                            continue;
                        }
                        if(token!=android.util.JsonToken.STRING&&token!=android.util.JsonToken.NUMBER){json.skipValue();continue;}
                        switch(field){
                            case "category_id":category=json.nextString();break;
                            case "name":name=json.nextString();break;
                            case "series_id":case "stream_id":id=json.nextString();break;
                            case "cover":case "stream_icon":art=json.nextString();break;
                            case "container_extension":ext=json.nextString();break;
                            case "overview":case "description":case "plot":String raw=json.nextString();if(!raw.isEmpty()&&!raw.equals("null"))summary=raw.substring(0,Math.min(raw.length(),420));break;
                            case "imdb_id":case "imdb":case "imdbId":case "imdb_url":
                                String idValue=MediaFields.imdbId(json.nextString());
                                if(!idValue.isEmpty())meta.imdb=idValue;
                                break;
                            case "year":case "releaseDate":case "release_date":case "first_air_date":meta.setYear(json.nextString());break;
                            case "genre":meta.genre=json.nextString();break;
                            case "cast":case "actors":meta.cast=json.nextString();break;
                            case "director":meta.director=json.nextString();break;
                            case "rating":case "vote_average":String stars=json.nextString().trim().replace(',','.');if(MediaFields.valid(stars,10)>0)meta.rating=stars;break;
                            case "rating_5based":double five=MediaFields.valid(json.nextString(),5);if(five>0&&meta.rating.isEmpty())meta.rating=String.valueOf(five*2);break;
                            case "duration":meta.duration=json.nextString();break;
                            case "added":case "last_modified":meta.added=Math.max(meta.added,LibraryPage.Metadata.timestamp(json.nextString()));break;
                            case "popularity":meta.popularity=LibraryPage.Metadata.score(json.nextString());break;
                            case "trending_rank":meta.rank=LibraryPage.Metadata.score(json.nextString());break;
                            case "youtube_trailer":meta.trailer=json.nextString();break;
                            default:json.skipValue();
                        }
                    }
                    json.endObject();
                    if(!id.isEmpty()&&android.text.TextUtils.isDigitsOnly(id)&&!name.isEmpty()){
                        titles.add(new LibraryPage.Entry(name,id,movie?"Movie":"Series",art,ext,summary,category,meta,null));
                    }
                }
                json.endArray();
            }
        }finally{conn.disconnect();}
        return titles;
    }
    JSONObject details(boolean movie,String id)throws Exception{
        if(!id.matches("[0-9]+"))throw new IllegalArgumentException("Invalid media identifier");
        return new JSONObject(get(endpoint(movie?"get_vod_info":"get_series_info")+(movie?"&vod_id=":"&series_id=")+id));
    }
    String media(boolean movie,String id,String extension){
        if(!id.matches("[0-9]+"))throw new IllegalArgumentException("Invalid media identifier");
        String ext=extension.matches("[A-Za-z0-9]{1,8}")?extension:"mp4";
        return route.address(server)+(movie?"/movie/":"/series/")+enc(username).replace("+","%20")+"/"+enc(password).replace("+","%20")+"/"+id+"."+ext;
    }
