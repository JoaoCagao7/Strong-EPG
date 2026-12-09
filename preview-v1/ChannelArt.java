package net.streamnova.tv;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.util.LruCache;
import android.view.View;
import android.widget.ImageView;
import java.io.*;
import java.net.*;
import java.util.concurrent.*;

final class ChannelArt {
    private static final int LIMIT=2*1024*1024;
    private static final ThreadPoolExecutor jobs=new ThreadPoolExecutor(2,2,15,TimeUnit.SECONDS,
            new ArrayBlockingQueue<Runnable>(80),new ThreadPoolExecutor.DiscardOldestPolicy());
    private static final LruCache<String,Bitmap> cache=new LruCache<String,Bitmap>((int)Math.min(14*1024*1024,Runtime.getRuntime().maxMemory()/12)){
        protected int sizeOf(String key,Bitmap value){return value.getByteCount();}
    };
    static void clear(){cache.evictAll();}
    static int bytes(){return cache.size();}
    static void load(String url,ImageView view){load(url,view,false);}
    static void backdrop(String url,ImageView view){load(url,view,true);}
    private static void load(String url,ImageView view,boolean wide){
        String key=(wide?"hero/":"")+url;
        view.setTag(key);
        if(url==null||!(url.startsWith("https://")||url.startsWith("http://")))return;
        Bitmap previous=cache.get(key);
        if(previous!=null){display(view,previous,wide);return;}
        jobs.execute(()->{
            HttpURLConnection conn=null;
            try{
                conn=(HttpURLConnection)new URL(url).openConnection();
                conn.setConnectTimeout(2500);conn.setReadTimeout(3000);
                try(InputStream in=conn.getInputStream();ByteArrayOutputStream buf=new ByteArrayOutputStream()){
                    byte[] block=new byte[8192];int n;
                    while((n=in.read(block))!=-1){if(buf.size()+n>LIMIT)return;buf.write(block,0,n);}
                    byte[] bytes=buf.toByteArray();BitmapFactory.Options opt=new BitmapFactory.Options();
                    opt.inJustDecodeBounds=true;BitmapFactory.decodeByteArray(bytes,0,bytes.length,opt);
                    if(opt.outWidth<=0||opt.outHeight<=0)return;
                    opt.inSampleSize=1;
                    while(Math.max(opt.outWidth,opt.outHeight)/opt.inSampleSize>(wide?1280:512))opt.inSampleSize*=2;
                    opt.inJustDecodeBounds=false;Bitmap art=BitmapFactory.decodeByteArray(bytes,0,bytes.length,opt);
                    if(art!=null){cache.put(key,art);view.post(()->{if(key.equals(view.getTag()))display(view,art,wide);});}
                }
            }catch(IOException|RuntimeException ignored){}finally{if(conn!=null)conn.disconnect();}
        });
    }
    private static void display(ImageView view,Bitmap art,boolean wide){
        if(wide)view.setScaleType(art.getWidth()>art.getHeight()*1.28f?ImageView.ScaleType.CENTER_CROP:ImageView.ScaleType.FIT_END);
        view.setImageBitmap(art);view.setVisibility(View.VISIBLE);
    }
}
