package net.streamnova.tv;

import java.io.IOException;
import java.net.ConnectException;
import java.net.NoRouteToHostException;
import java.net.SocketException;
import java.net.SocketTimeoutException;
import java.net.URI;
import java.net.UnknownHostException;
import javax.net.ssl.SSLException;

/** Chooses a transport endpoint without changing the saved provider address. */
final class ProviderRoute {
    static final String NORMAL = "streamnova.net", VPN = "apps.streamnova.net";
    static final class Network {
        final long handle;
        final boolean vpn;
        Network(long handle, boolean vpn) { this.handle = handle; this.vpn = vpn; }
    }
    interface Monitor { Network read(); }
    interface Request<T> { T open(String address) throws IOException; }
    static final class GatewayFailure extends IOException {
        GatewayFailure(int status) { super("Provider returned HTTP " + status); }
    }
    static boolean gateway(int status) { return status == 502 || status == 503 || status == 504; }

    private final Monitor monitor;
    private Network last;
    private long generation;
    private String working;

    ProviderRoute(Monitor monitor) { this.monitor = monitor; }

    private synchronized void refresh() {
        Network network = monitor.read();
        if (last == null || network.handle != last.handle || network.vpn != last.vpn) {
            last = network;
            working = network.vpn ? VPN : NORMAL;
            generation++;
        }
    }

    private static URI provider(String address) {
        try {
            URI uri = URI.create(address);
            if (("http".equalsIgnoreCase(uri.getScheme()) || "https".equalsIgnoreCase(uri.getScheme()))
                    && uri.getRawUserInfo() == null
                    && (NORMAL.equalsIgnoreCase(uri.getHost()) || VPN.equalsIgnoreCase(uri.getHost()))) return uri;
        } catch (IllegalArgumentException ignored) {}
        return null;
    }

    static boolean mediaEntry(String address) {
        URI uri = provider(address);
        return uri != null && uri.getRawPath().matches("/(live|movie|series)/[^/]+/[^/]+/[^/]+");
    }

    private static String at(String address, URI uri, String host) {
        int start = uri.getScheme().length() + 3;
        return address.substring(0, start) + host + address.substring(start + uri.getHost().length());
    }

    synchronized String address(String original) {
        URI uri = provider(original);
        if (uri == null) return original;
        refresh();
        return at(original, uri, working);
    }

    // Media URLs already name the endpoint selected at tune time. Keep that endpoint
    // throughout a healthy stream, even when another request observes a network change.
    <T> T open(String original, boolean pinned, Request<T> request) throws IOException {
        URI uri = provider(original);
        if (uri == null) return request.open(original);
        long token;
        String first;
        synchronized (this) {
            refresh();
            token = generation;
            first = pinned ? uri.getHost() : working;
        }
        try {
            return request.open(at(original, uri, first));
        } catch (IOException failure) {
            if (Thread.currentThread().isInterrupted() || !unreachable(failure)) throw failure;
        }
        String alternate = NORMAL.equalsIgnoreCase(first) ? VPN : NORMAL;
        T result = request.open(at(original, uri, alternate));
        synchronized (this) {
            refresh();
            if (generation == token) working = alternate;
        }
        return result;
    }

    private static boolean unreachable(IOException error) {
        for (Throwable cause = error; cause != null; cause = cause.getCause()) {
            if (cause instanceof SSLException) return false;
            if (cause instanceof UnknownHostException || cause instanceof ConnectException
                    || cause instanceof NoRouteToHostException || cause instanceof SocketTimeoutException
                    || cause instanceof SocketException || cause instanceof GatewayFailure) return true;
        }
        return false;
    }
}
