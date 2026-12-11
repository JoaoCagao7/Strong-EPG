package net.streamnova.tv;
import android.net.VpnService;
import android.content.Intent;
import android.os.ParcelFileDescriptor;

public final class TestTunnel extends VpnService {
    private ParcelFileDescriptor tunnel;
    @Override public int onStartCommand(Intent intent,int flags,int id) {
        if(tunnel==null) tunnel=new Builder().setSession("Route test")
                .addAddress("192.0.2.1",32).addRoute("192.0.2.2",32).establish();
        return START_NOT_STICKY;
    }
    @Override public void onDestroy() {
        try { if(tunnel!=null)tunnel.close(); } catch(java.io.IOException ignored) {}
        super.onDestroy();
    }
}
