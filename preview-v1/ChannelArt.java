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
    // Only retain a small decoded thumbnail for titles the viewer actually played.
    // Account-scoped filenames contain neither provider URLs nor title text.
    private static final Object disk=new Object();
    private static volatile int generation;
    private static File thumb(android.content.Context c,String account,String title){
        String id=java.util.UUID.nameUUIDFromBytes((account+"|"+title).getBytes(java.nio.charset.StandardCharsets.UTF_8)).toString();
        return new File(new File(c.getCacheDir(),"watch-images"),id+".jpg");
    }
    static void clear(android.content.Context c){
        cache.evictAll();
        synchronized(disk){
            generation++;
            File[] files=new File(c.getCacheDir(),"watch-images").listFiles();
            if(files!=null)for(File f:files)f.delete();
        }
    }
    interface Recovered {void accept(java.util.Map<String,String> images);}
    static void recover(Catalogue catalogue,java.util.Set<String> ids,View page,Recovered callback){
        jobs.execute(()->{
            java.util.Map<String,String> matches=catalogue.savedArt(ids);
            if(!matches.isEmpty())page.post(()->callback.accept(matches));
        });
    }
    static void remember(android.content.Context c,String account,String title,String url){
        if(url==null||url.isEmpty())return;
        Bitmap art=cache.get("hero/"+url);
        final Bitmap prior=art==null?cache.get(url):art;
        File dest=thumb(c,account,title);
        int epoch=generation;
        jobs.execute(()->{
            try{
                Bitmap source=prior!=null?prior:download(url,false);
                if(source==null)return;
                int w=source.getWidth(),h=source.getHeight();
                float scale=Math.min(1f,384f/Math.max(w,h));
                Bitmap tiny=Bitmap.createScaledBitmap(source,Math.max(1,Math.round(w*scale)),Math.max(1,Math.round(h*scale)),true);
                ByteArrayOutputStream data=new ByteArrayOutputStream();
                if(!tiny.compress(Bitmap.CompressFormat.JPEG,82,data))return;
                synchronized(disk){
                    if(epoch!=generation)return;
                    File dir=dest.getParentFile();dir.mkdirs();
                    try(FileOutputStream out=new FileOutputStream(dest)){data.writeTo(out);}
                    File[] files=dir.listFiles();
                    if(files!=null&&files.length>32){
                        java.util.Arrays.sort(files,(a,b)->Long.compare(a.lastModified(),b.lastModified()));
                        for(int i=0;i<files.length-32;i++)files[i].delete();
                    }
                }
            }catch(IOException|RuntimeException ignored){}
        });
    }
    static void history(String account,String title,String url,ImageView view){
        File path=thumb(view.getContext(),account,title);
        String binding=path.getName();
        view.setTag(binding);
        int epoch=generation;
        jobs.execute(()->{
            Bitmap stored=path.isFile()?BitmapFactory.decodeFile(path.getPath()):null;
            if(stored==null&&url!=null&&!url.isEmpty()&&epoch==generation){
                Bitmap found=cache.get(url);
                if(found==null)found=download(url,false);
                if(found!=null&&epoch==generation){
                    stored=found;cache.put(url,found);remember(view.getContext(),account,title,url);
                }
            }
            final Bitmap picture=stored;
            view.post(()->{
                if(epoch!=generation||!binding.equals(view.getTag()))return;
                if(picture!=null)display(view,picture,false,true);
            });
        });
    }
    static int bytes(){return cache.size();}
    static void load(String url,ImageView view){load(url,view,false,false);}
    static void landscape(String url,ImageView view){load(url,view,false,true);}
    static void backdrop(String url,ImageView view){load(url,view,true,true);}
    private static void load(String url,ImageView view,boolean wide,boolean landscape){
        String key=(wide?"hero/":"")+url;
        String binding=(landscape?"wide/":"standard/")+key;view.setTag(binding);
        if(url==null||!(url.startsWith("https://")||url.startsWith("http://")))return;
        Bitmap previous=cache.get(key);
        if(previous!=null){display(view,previous,wide,landscape);return;}
        jobs.execute(()->{
            Bitmap art=download(url,wide);
            if(art!=null){cache.put(key,art);view.post(()->{if(binding.equals(view.getTag()))display(view,art,wide,landscape);});}
        });
    }
    private static Bitmap download(String url,boolean wide){
        if(url==null||!(url.startsWith("https://")||url.startsWith("http://")))return null;
            HttpURLConnection conn=null;
            try{
                conn=(HttpURLConnection)new URL(url).openConnection();
                conn.setConnectTimeout(2500);conn.setReadTimeout(3000);
                try(InputStream in=conn.getInputStream();ByteArrayOutputStream buf=new ByteArrayOutputStream()){
                    byte[] block=new byte[8192];int n;
                    while((n=in.read(block))!=-1){if(buf.size()+n>LIMIT)return null;buf.write(block,0,n);}
                    byte[] bytes=buf.toByteArray();BitmapFactory.Options opt=new BitmapFactory.Options();
                    opt.inJustDecodeBounds=true;BitmapFactory.decodeByteArray(bytes,0,bytes.length,opt);
                    if(opt.outWidth<=0||opt.outHeight<=0)return null;
                    opt.inSampleSize=1;
                    while(Math.max(opt.outWidth,opt.outHeight)/opt.inSampleSize>(wide?1280:512))opt.inSampleSize*=2;
                    opt.inJustDecodeBounds=false;Bitmap art=BitmapFactory.decodeByteArray(bytes,0,bytes.length,opt);
                    return art;
                }
            }catch(IOException|RuntimeException ignored){}finally{if(conn!=null)conn.disconnect();}
        return null;
    }
    private static void display(ImageView view,Bitmap art,boolean wide,boolean landscape){
        if(landscape)view.setScaleType(art.getWidth()>art.getHeight()*1.28f?ImageView.ScaleType.CENTER_CROP:
                (wide?ImageView.ScaleType.FIT_END:ImageView.ScaleType.CENTER_CROP));
        view.setImageBitmap(art);view.setVisibility(View.VISIBLE);
    }
}
