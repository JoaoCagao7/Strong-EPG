package net.streamnova.tv;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;

/** Authenticated Xtream client; never logs URLs containing credentials. */
final class XtreamClient {
    private final ProviderRoute route;
    private final String server;
    private final String username;
    private final String password;

    XtreamClient(android.content.Context context, String server, String username, String password) {
        route = DeviceRoute.get(context);
        this.server=server.replaceAll("/+$", "");
        this.username=username;
        this.password=password;
        if (!this.server.matches("https?://[A-Za-z0-9.-]+(?::[0-9]{1,5})?")) {
            throw new IllegalArgumentException("Invalid IPTV server address");
        }
    }

    private static String enc(String value) {
        try { return URLEncoder.encode(value, "UTF-8"); }
        catch (Exception ex) { throw new IllegalArgumentException("Unable to encode credentials"); }
    }

    private String endpoint(String action) {
        return server + "/player_api.php?username=" + enc(username) + "&password=" + enc(password)
                + (action.isEmpty() ? "" : "&action=" + enc(action));
    }

    private HttpURLConnection openApi(String address, int connectTimeout, int readTimeout) throws java.io.IOException {
        return route.open(address, false, url -> {
            HttpURLConnection conn = (HttpURLConnection) new URL(url).openConnection();
            conn.setInstanceFollowRedirects(false);
            conn.setConnectTimeout(connectTimeout);
            conn.setReadTimeout(readTimeout);
            conn.setRequestProperty("Accept", "application/json");
            conn.setRequestProperty("User-Agent", "StreamNovaTV/" + BuildConfig.VERSION_NAME);
            try {
                int status = conn.getResponseCode();
                if (ProviderRoute.gateway(status)) throw new ProviderRoute.GatewayFailure(status);
                if (status != 200) throw new java.io.IOException("The provider returned HTTP " + status);
                return conn;
            } catch (java.io.IOException | RuntimeException ex) {
                conn.disconnect();
                throw ex;
            }
        });
    }

    private String get(String address) throws Exception {
        HttpURLConnection connection = openApi(address, 15000, 45000);
        try {
            try (InputStream in=connection.getInputStream(); ByteArrayOutputStream out=new ByteArrayOutputStream()) {
                byte[] buffer=new byte[16384]; int n; int total=0;
                while ((n=in.read(buffer)) != -1) {
                    total += n;
                    if (total > 64*1024*1024) throw new Exception("Provider channel list is too large");
                    out.write(buffer,0,n);
                }
                return out.toString(StandardCharsets.UTF_8.name());
            }
        } finally { connection.disconnect(); }
    }

    private JSONArray getArray(String action) throws Exception {
        String response=get(endpoint(action));
        try { return new JSONArray(response); }
        catch (JSONException ex) { throw new Exception("Provider returned an invalid channel list"); }
    }

    interface StageListener { void onStage(String message); }

    Models.Lineup load() throws Exception { return load(message -> {}); }

    Models.Lineup load(StageListener stage) throws Exception {
        stage.onStage("Step 1/3: Checking your account…");
        String auth=get(endpoint(""));
        JSONObject profile;
        try { profile=new JSONObject(auth); }
        catch (JSONException ex) { throw new Exception("Server did not return Xtream login data"); }
        JSONObject user=profile.optJSONObject("user_info");
        if (user==null || !"1".equals(String.valueOf(user.opt("auth")))) {
            throw new Exception("Login rejected. Check username, password and server address.");
        }
        String status=user.optString("status", "Active");
        if (!status.isEmpty() && !status.equalsIgnoreCase("Active")) {
            throw new Exception("Subscription status: " + status);
        }

        Models.Lineup result=new Models.Lineup();
        // Some Xtream providers serve API traffic and video from different hosts/ports.
        JSONObject serverInfo=profile.optJSONObject("server_info");
        if(serverInfo!=null){
            String host=serverInfo.optString("url","").trim();
            String protocol=serverInfo.optString("server_protocol","http").toLowerCase(java.util.Locale.US);
            if(!"https".equals(protocol))protocol="http";
            if(host.startsWith("http://")||host.startsWith("https://")){
                try{
                    java.net.URL parsed=new java.net.URL(host);
                    protocol=parsed.getProtocol();
                    host=parsed.getHost();
                }catch(Exception ignored){host="";}
            }
            int port=serverInfo.optInt("port",0);
            if("https".equals(protocol))port=serverInfo.optInt("https_port",port);
            if(host.matches("[a-zA-Z0-9.-]+") && port>=0 && port<=65535)
                result.playbackServer=protocol+"://"+host+
                    (port>0 && port!=80 && port!=443?":"+port:"");
        }
        JSONArray formats=user.optJSONArray("allowed_output_formats");
        if (formats!=null) for (int i=0;i<formats.length();i++) {
            if ("m3u8".equalsIgnoreCase(formats.optString(i))) { result.streamExtension="m3u8"; break; }
        }
        stage.onStage("Step 2/3: Loading channel categories…");
        JSONArray categories=getArray("get_live_categories");
        for (int i=0;i<categories.length();i++) {
            JSONObject c=categories.optJSONObject(i); if (c==null) continue;
            String id=c.optString("category_id", "");
            if (!id.isEmpty()) result.categories.add(new Models.Category(id,c.optString("category_name", "Category " + id)));
        }
        stage.onStage("Step 3/3: Downloading live channels and events…");
        JSONArray channels=getArray("get_live_streams");
        HashSet<String> ids=new HashSet<>();
        HashSet<String> categoryIds=new HashSet<>();
        for (Models.Category category:result.categories) categoryIds.add(category.id);
        for (int i=0;i<channels.length();i++) {
            JSONObject c=channels.optJSONObject(i); if (c==null) continue;
            String id=c.optString("stream_id", "");
            if (id.isEmpty() || !ids.add(id)) continue;
            String categoryId=c.optString("category_id", "");
            result.channels.add(new Models.Channel(id,categoryId,c.optString("name","Channel " + id),
                    c.optString("epg_channel_id",""),c.optString("stream_icon",""),
                    c.optString("direct_source","")));
            if (!categoryId.isEmpty() && categoryIds.add(categoryId))
                result.categories.add(new Models.Category(categoryId,"Other (" + categoryId + ")"));
        }
        if (result.channels.isEmpty()) throw new Exception("Provider returned no Live TV channels");
        return result;
    }

    String liveUrlAt(Models.Channel channel,String format,String playbackServer) {
        String ext="m3u8".equals(format)?"m3u8":"ts";
        if(playbackServer==null || !playbackServer.matches("https?://[a-zA-Z0-9.-]+(?::[0-9]{1,5})?"))
            return liveUrl(channel,format);
        return route.address(playbackServer)+"/live/"+enc(username).replace("+","%20")+"/"+
                enc(password).replace("+","%20")+"/"+enc(channel.id)+"."+ext;
    }

    String liveUrl(Models.Channel channel, String format) {
        // Do not use arbitrary direct_source URLs: they could disclose credentials to other hosts.
        String ext = "m3u8".equals(format) ? "m3u8" : "ts";
        return route.address(server) + "/live/" + enc(username).replace("+", "%20") + "/"
                + enc(password).replace("+", "%20") + "/" + enc(channel.id) + "." + ext;
    }
}
