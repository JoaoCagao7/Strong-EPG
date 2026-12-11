package net.streamnova.tv;
import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.os.SystemClock;

public final class RouteProbe extends Instrumentation {
    @Override public void onCreate(Bundle state){super.onCreate(state);start();}
    private void expect(ProviderRoute route,String host) {
        long until=SystemClock.elapsedRealtime()+12000;
        do {
            if(route.address("http://streamnova.net").equals("http://"+host)) return;
            SystemClock.sleep(100);
        } while(SystemClock.elapsedRealtime()<until);
        throw new AssertionError("Expected "+host);
    }
    @Override public void onStart() {
        Context context=getTargetContext();
        Intent tunnel=new Intent(context,TestTunnel.class);
        Bundle result=new Bundle();
        try {
            ProviderRoute route=DeviceRoute.get(context);
            expect(route,ProviderRoute.NORMAL);
            if(android.net.VpnService.prepare(context)!=null)throw new AssertionError("Test VPN approval missing");
            context.startService(tunnel);
            expect(route,ProviderRoute.VPN);
            context.stopService(tunnel);
            expect(route,ProviderRoute.NORMAL);
            result.putString("routing","passed");
            finish(Activity.RESULT_OK,result);
        } catch(Throwable error) {
            context.stopService(tunnel);
            result.putString("failure",error.toString());
            finish(Activity.RESULT_CANCELED,result);
        }
    }
}
