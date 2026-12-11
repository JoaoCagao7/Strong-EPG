package net.streamnova.tv;
import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.os.SystemClock;

public final class RouteProbe extends Instrumentation {
    @Override public void onCreate(Bundle state){super.onCreate(state);start();}
    private void expect(ProviderRoute route,String host,String phase) {
        long until=SystemClock.elapsedRealtime()+12000;
        do {
            if(route.address("http://streamnova.net").equals("http://"+host)){
                Bundle observed=new Bundle();
                observed.putString("phase",phase+" selected "+host);
                sendStatus(1,observed);
                return;
            }
            SystemClock.sleep(100);
        } while(SystemClock.elapsedRealtime()<until);
        throw new AssertionError(phase+" expected "+host);
    }
    @Override public void onStart() {
        Context context=getTargetContext();
        Intent tunnel=new Intent(context,TestTunnel.class);
        Bundle result=new Bundle();
        try {
            ProviderRoute route=DeviceRoute.get(context);
            expect(route,ProviderRoute.NORMAL,"before VPN");
            if(android.net.VpnService.prepare(context)!=null)throw new AssertionError("Test VPN approval missing");
            context.startService(tunnel);
            expect(route,ProviderRoute.VPN,"connected VPN");
            // Android keeps a VPN service bound until its tunnel descriptor is closed.
            context.startService(tunnel.setAction("disconnect"));
            expect(route,ProviderRoute.NORMAL,"disconnected VPN");
            result.putString("routing","passed");
            finish(Activity.RESULT_OK,result);
        } catch(Throwable error) {
            context.stopService(tunnel);
            result.putString("failure",error.toString());
            finish(Activity.RESULT_CANCELED,result);
        }
    }
}
