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
        HttpURLConnection conn=(HttpURLConnection)new URL(path).openConnection();
        conn.setInstanceFollowRedirects(false);conn.setConnectTimeout(12000);conn.setReadTimeout(25000);
        java.util.List<LibraryPage.Entry> titles=new java.util.ArrayList<>();
        try{
            if(conn.getResponseCode()!=200)throw new java.io.IOException("Catalogue unavailable");
            try(android.util.JsonReader json=new android.util.JsonReader(new java.io.InputStreamReader(conn.getInputStream(),StandardCharsets.UTF_8))){
                json.beginArray();
                while(json.hasNext()){
                    if(Thread.currentThread().isInterrupted())throw new java.io.InterruptedIOException();
                    if(json.peek()!=android.util.JsonToken.BEGIN_OBJECT){json.skipValue();continue;}
                    String name="",id="",art="",ext="mp4",summary="",category="";
                    json.beginObject();
                    while(json.hasNext()){
                        String field=json.nextName();android.util.JsonToken token=json.peek();
                        if(token!=android.util.JsonToken.STRING&&token!=android.util.JsonToken.NUMBER){json.skipValue();continue;}
                        switch(field){
                            case "category_id":category=json.nextString();break;
                            case "name":name=json.nextString();break;
                            case "series_id":case "stream_id":id=json.nextString();break;
                            case "cover":case "stream_icon":art=json.nextString();break;
                            case "container_extension":ext=json.nextString();break;
                            case "plot":String raw=json.nextString();summary=raw.substring(0,Math.min(raw.length(),420));break;
                            default:json.skipValue();
                        }
                    }
                    json.endObject();
                    if(!id.isEmpty()&&android.text.TextUtils.isDigitsOnly(id)&&!name.isEmpty())
                        titles.add(new LibraryPage.Entry(name,id,movie?"Movie":"Series",art,ext,summary,category));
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
        return server+(movie?"/movie/":"/series/")+enc(username).replace("+","%20")+"/"+enc(password).replace("+","%20")+"/"+id+"."+ext;
    }
