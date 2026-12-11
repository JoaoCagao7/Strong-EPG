package net.streamnova.tv;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;

final class DeviceRoute {
    private static ProviderRoute instance;
    static synchronized ProviderRoute get(Context context) {
        if (instance == null) {
            ConnectivityManager manager = (ConnectivityManager) context.getApplicationContext()
                    .getSystemService(Context.CONNECTIVITY_SERVICE);
            instance = new ProviderRoute(() -> {
                try {
                    Network network = manager.getActiveNetwork();
                    NetworkCapabilities caps = network == null ? null : manager.getNetworkCapabilities(network);
                    return new ProviderRoute.Network(network == null ? 0 : network.getNetworkHandle(),
                            caps != null && caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN));
                } catch (SecurityException ignored) {
                    return new ProviderRoute.Network(0, false);
                }
            });
        }
        return instance;
    }
}
