package net.streamnova.tv;
import android.net.VpnService;
import android.content.Intent;
import android.os.ParcelFileDescriptor;

public final class TestTunnel extends VpnService {
    private ParcelFileDescriptor tunnel;
    @Override public int onStartCommand(Intent intent,int flags,int id) {
        if(intent!=null && "disconnect".equals(intent.getAction())){
            disconnect();
            stopSelf();
            return START_NOT_STICKY;
        }
        if(tunnel==null) tunnel=new Builder().setSession("Route test")
                .addAddress("192.0.2.1",32).addRoute("192.0.2.2",32).establish();
        return START_NOT_STICKY;
    }
    private void disconnect() {
        try { if(tunnel!=null)tunnel.close(); } catch(java.io.IOException ignored) {}
        tunnel=null;
    }
    @Override public void onDestroy() {
        disconnect();
        super.onDestroy();
    }
}
