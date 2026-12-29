package net.streamnova.tv;

public final class MaintenanceTest {
    static void check(boolean ok){if(!ok)throw new AssertionError();}
    public static void main(String[] args){
        Maintenance.Recovery r=new Maintenance.Recovery();
        for(int i=0;i<6;i++){
            check(!r.claim(i!=0,i!=1,i!=2,i!=3,i!=4,i==5));
        }
        check(r.claim(true,true,true,true,true,false));
        check(!r.claim(true,true,true,true,true,false));
        r.reset();
        check(r.claim(true,true,true,true,true,false));
        for(String unsafe:new String[]{null,"http://example.invalid/live/user/secret","Provider returned HTTP 403?password=x","Subscription status: secret"})
            check("retry".equals(Maintenance.message(new Exception(unsafe),"retry")));
        check("Provider returned HTTP 403".equals(Maintenance.message(new Exception("Provider returned HTTP 403"),"retry")));
        check(!Maintenance.message(new java.net.SocketTimeoutException("secret"),"retry").contains("secret"));
        System.out.println("Live recovery and safe error tests passed");
    }
}
