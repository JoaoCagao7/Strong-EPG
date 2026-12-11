package net.streamnova.tv;

import android.content.Context;
import android.net.Uri;
import androidx.media3.datasource.*;
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory;
import java.io.IOException;
import java.util.List;
import java.util.Map;

/** Only provider entry URLs participate in routing. HLS segments and CDNs keep their URLs. */
final class ProviderMedia implements DataSource {
    private final ProviderRoute route;
    private final HttpDataSource http;

    private ProviderMedia(ProviderRoute route, HttpDataSource http) {
        this.route = route;
        this.http = http;
    }
    static DefaultMediaSourceFactory sources(Context context) {
        ProviderRoute route = DeviceRoute.get(context);
        DefaultHttpDataSource.Factory http = new DefaultHttpDataSource.Factory();
        return new DefaultMediaSourceFactory(new DefaultDataSource.Factory(context,
                () -> new ProviderMedia(route, http.createDataSource())));
    }
    @Override public long open(DataSpec spec) throws IOException {
        String address = spec.uri.toString();
        if (!ProviderRoute.mediaEntry(address)) return http.open(spec);
        return route.open(address, true, url -> {
            try {
                return http.open(spec.withUri(Uri.parse(url)));
            } catch (IOException error) {
                try { http.close(); } catch (IOException ignored) {}
                if (error instanceof HttpDataSource.InvalidResponseCodeException) {
                    int code = ((HttpDataSource.InvalidResponseCodeException) error).responseCode;
                    if (ProviderRoute.gateway(code)) throw new ProviderRoute.GatewayFailure(code);
                }
                throw error;
            }
        });
    }
    @Override public void addTransferListener(TransferListener listener) { http.addTransferListener(listener); }
    @Override public int read(byte[] bytes, int offset, int length) throws IOException { return http.read(bytes, offset, length); }
    @Override public Uri getUri() { return http.getUri(); }
    @Override public Map<String, List<String>> getResponseHeaders() { return http.getResponseHeaders(); }
    @Override public void close() throws IOException { http.close(); }
}
