package net.streamnova.tv;

import java.io.IOException;
import java.net.ConnectException;
import java.net.SocketTimeoutException;
import java.util.ArrayList;
import java.util.List;
import javax.net.ssl.SSLException;

public final class ProviderRouteTest {
    static void check(boolean pass) { if (!pass) throw new AssertionError(); }
    public static void main(String[] args) throws Exception {
        ProviderRoute.Network[] network = {new ProviderRoute.Network(1, false)};
        ProviderRoute route = new ProviderRoute(() -> network[0]);
        String direct = "http://streamnova.net:8080/player_api.php?x=a%2Bb%40c";
        String vpn = direct.replace("streamnova.net", "apps.streamnova.net");
        check(route.address(vpn).equals(direct));
        network[0] = new ProviderRoute.Network(2, true);
        check(route.address(direct).equals(vpn));
        List<String> seen = new ArrayList<>();
        String result = route.open(direct, false, url -> {
            seen.add(url);
            if (url.equals(vpn)) throw new SocketTimeoutException();
            return "ok";
        });
        check(result.equals("ok") && seen.equals(java.util.Arrays.asList(vpn, direct)));
        check(route.address(vpn).equals(direct));
        network[0] = new ProviderRoute.Network(3, true);
        check(route.address(direct).equals(vpn));
        // A previously tuned URL stays pinned when another network becomes active.
        check(route.open(direct,true,url->url).equals(direct));
        for (String custom : new String[]{"https://other.invalid/media", "http://streamnova.net.evil.invalid/live/a/b/1.ts",
                "http://name@streamnova.net/live/u/p/1.ts", "file:///streamnova.net"}) {
            check(route.address(custom).equals(custom));
            seen.clear();
            try { route.open(custom,false,url->{seen.add(url);throw new ConnectException();}); }
            catch(ConnectException expected) {}
            check(seen.size()==1);
            check(!ProviderRoute.mediaEntry(custom));
        }
        for (String path : new String[]{"live","movie","series"})
            check(ProviderRoute.mediaEntry("http://streamnova.net/"+path+"/user/p%2Fw/12.m3u8"));
        check(!ProviderRoute.mediaEntry("http://streamnova.net/segment/12.ts"));
        for (IOException error : new IOException[]{new IOException("401"),new IOException("403"),new SSLException("TLS")}) {
            seen.clear();
            try { route.open(direct,false,url->{seen.add(url);throw error;}); }
            catch(IOException expected) { check(expected==error); }
            check(seen.size()==1 && seen.get(0).equals(vpn));
        }
        seen.clear();
        try { route.open(direct,false,url->{seen.add(url);throw new ProviderRoute.GatewayFailure(503);}); }
        catch (ProviderRoute.GatewayFailure expected) {}
        check(seen.size()==2 && route.address(direct).equals(vpn));
        // A late fallback from the old network must never change the new network's choice.
        route.open(direct,false,url->{
            if (url.equals(vpn)) throw new ConnectException();
            network[0]=new ProviderRoute.Network(4,true);
            return url;
        });
        check(route.address(direct).equals(vpn));
        System.out.println("Passed route selection, failover, fixed stream URLs and network changes.");
    }
}
