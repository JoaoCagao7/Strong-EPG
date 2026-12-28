package net.streamnova.tv;
import java.io.*;
import java.net.*;
class Send{
 public static void main(String[] args)throws Exception{
 File f=File.createTempFile("qrtest",".tmp");
 try(FileOutputStream w=new FileOutputStream(f)){for(int i=0;i<20000;i++)w.write("catalogue record\n".getBytes("UTF-8"));}
 LocalTransfer s=new LocalTransfer(InetAddress.getByName("127.0.0.1"),f,"StreamNova-catalogue.txt",sent->System.out.println("sent="+sent));
 System.out.println(s.url);s.start(30000);
 }
}
