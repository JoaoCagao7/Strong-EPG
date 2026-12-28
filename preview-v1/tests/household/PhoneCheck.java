package net.streamnova.tv;
import java.io.*;
import java.util.*;
import java.net.*;
import java.util.concurrent.*;

public class PhoneCheck{
    static void check(boolean ok){if(!ok)throw new AssertionError("phone export");}
    static String request(String url,String method)throws Exception{
        HttpURLConnection c=(HttpURLConnection)new URL(url).openConnection();
        c.setRequestMethod(method);c.setReadTimeout(5000);c.setConnectTimeout(5000);
        if(method.equals("POST")){c.setDoOutput(true);c.setFixedLengthStreamingMode(0);c.getOutputStream().close();}
        try{
            if(c.getResponseCode()==404)return "missing";
            check(c.getResponseCode()==200);
            if(method.equals("POST"))check(c.getHeaderField("Content-Disposition").contains("StreamNova-catalogue.txt"));
            ByteArrayOutputStream bytes=new ByteArrayOutputStream();
            try(InputStream s=c.getInputStream()){
                byte[] b=new byte[4096];int n;
                while((n=s.read(b))!=-1)bytes.write(b,0,n);
            }
            return bytes.toString("UTF-8");
        }finally{c.disconnect();}
    }
    public static void main(String[] args)throws Exception{
        File data=new File(args[0],"qr-test.txt");
        String title="Série • Canada";
        try(FileOutputStream out=new FileOutputStream(data)){out.write(title.getBytes("UTF-8"));}
        CountDownLatch done=new CountDownLatch(1);
        InetAddress loop=InetAddress.getByName("127.0.0.1");
        LocalTransfer t=new LocalTransfer(loop,data,"StreamNova-catalogue.txt",sent->{if(sent)done.countDown();});
        try{
            t.start(12000);
            check(request(t.url+"wrong","GET").equals("missing"));
            check(request(t.url,"HEAD").isEmpty());
            check(request(t.url,"GET").contains("Download catalogue"));
            check(request(t.url,"POST").equals(title));
            check(done.await(2,TimeUnit.SECONDS)&&!data.exists());
            try{request(t.url,"POST");throw new AssertionError("reused link");}catch(IOException expected){}
        }finally{t.close();}
        data.createNewFile();
        CountDownLatch expired=new CountDownLatch(1);
        LocalTransfer next=new LocalTransfer(loop,data,"StreamNova-diagnostics.txt",sent->{if(!sent)expired.countDown();});
        next.start(60);check(expired.await(3,TimeUnit.SECONDS)&&!data.exists());
        System.out.println("PASS download, scanner previews, wrong link, expiry, cleanup");
    }
}
