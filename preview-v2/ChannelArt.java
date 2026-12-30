package net.streamnova.tv;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.util.LruCache;
import android.view.View;
import android.widget.ImageView;
import java.io.*;
import java.lang.ref.WeakReference;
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
    private static final Object[] stripes=new Object[32];
    private static final android.os.Handler ui=new android.os.Handler(android.os.Looper.getMainLooper());
    static {
        for(int i=0;i<stripes.length;i++)stripes[i]=new Object();
        jobs.allowCoreThreadTimeOut(true);
    }
    static void configure(PerformancePolicy tier){
        if(tier.workers>jobs.getMaximumPoolSize())jobs.setMaximumPoolSize(tier.workers);
        jobs.setCorePoolSize(tier.workers);
        jobs.setMaximumPoolSize(tier.workers);
        cache.resize(tier.artBytes(Runtime.getRuntime().maxMemory()));
    }
    static void trim(){cache.evictAll();}
    static int capacity(){return cache.maxSize();}
    private static String key(String url,boolean wide){
        PerformancePolicy policy=TvPerformance.current();
        return (wide?policy.hero:policy.poster)+"/"+url;
    }
    // Serialize duplicate requests without retaining a registry of provider URLs.
    private static Bitmap fetch(String url,boolean wide,int epoch){
        String k=key(url,wide);
        synchronized(stripes[k.hashCode()&31]){
            if(epoch!=generation)return null;
            Bitmap art=cache.get(k);
            if(art==null){
                art=download(url,wide);
                synchronized(cache){
                    if(epoch!=generation)return null;
                    if(art!=null)cache.put(k,art);
                }
            }
            return art;
        }
    }
    // Queued work must not pin a whole detached screen or overwrite recycled cards.
    private static final class Binding {
        final WeakReference<ImageView> target;
        volatile boolean stale;
        Binding(ImageView view){
            if(view.getAlpha()<1f){view.animate().cancel();view.setAlpha(1f);}
            Object old=view.getTag();
            if(old instanceof Binding)((Binding)old).stale=true;
            target=new WeakReference<>(view);
            view.setTag(this);
        }
        boolean valid(){return !stale&&target.get()!=null;}
        void deliver(Bitmap art,int epoch,boolean wide,boolean landscape){
            if(art==null||!valid())return;
            ui.post(()->{
                ImageView view=target.get();
                if(epoch==generation&&view!=null&&view.getTag()==this){
                    display(view,art,wide,landscape);
                    if(wide&&view.isShown()&&!TvPerformance.reduceMotion(view.getContext())){
                        view.setAlpha(.68f);view.animate().alpha(1f).setDuration(160).start();
                    }
                }
            });
        }
    }
    private static volatile int generation;
    private static File thumb(android.content.Context c,String account,String title){
        String id=java.util.UUID.nameUUIDFromBytes((account+"|"+title).getBytes(java.nio.charset.StandardCharsets.UTF_8)).toString();
        return new File(new File(c.getCacheDir(),"watch-images"),id+".jpg");
    }
    static void clear(android.content.Context c){
        synchronized(disk){
            synchronized(cache){generation++;cache.evictAll();}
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
        Bitmap art=cache.get(key(url,true));
        final Bitmap prior=art==null?cache.get(key(url,false)):art;
        File dest=thumb(c,account,title);
        int epoch=generation;
        jobs.execute(()->{
            try{
                Bitmap source=prior!=null?prior:fetch(url,false,epoch);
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
                    int limit=TvPerformance.current().thumbnailCount;
                    if(files!=null&&files.length>limit){
                        java.util.Arrays.sort(files,(a,b)->Long.compare(a.lastModified(),b.lastModified()));
                        for(int i=0;i<files.length-limit;i++)files[i].delete();
                    }
                }
            }catch(IOException|RuntimeException ignored){}
        });
    }
    static void history(String account,String title,String url,ImageView view){
        File path=thumb(view.getContext(),account,title);
        Binding binding=new Binding(view);
        android.content.Context app=view.getContext().getApplicationContext();
        int epoch=generation;
        jobs.execute(()->{
            if(epoch!=generation||!binding.valid())return;
            Bitmap stored=path.isFile()?BitmapFactory.decodeFile(path.getPath()):null;
            if(stored==null&&url!=null&&!url.isEmpty()&&binding.valid()){
                stored=fetch(url,false,epoch);
                if(stored!=null&&epoch==generation)remember(app,account,title,url);
            }
            binding.deliver(stored,epoch,false,true);
        });
    }
    static int bytes(){return cache.size();}
    static void load(String url,ImageView view){load(url,view,false,false);}
    static void landscape(String url,ImageView view){load(url,view,false,true);}
    // One latest-only slot keeps large banners out of the poster queue on slow sticks.
    private static final ThreadPoolExecutor banners=new ThreadPoolExecutor(0,1,15,TimeUnit.SECONDS,
        new ArrayBlockingQueue<Runnable>(1),new ThreadPoolExecutor.DiscardOldestPolicy());
    static void cinematic(String preferred,String fallback,ImageView view){
        Binding binding=new Binding(view);
        int epoch=generation;
        view.setScaleType(ImageView.ScaleType.FIT_END);
        if(preferred==null||preferred.isEmpty())return;
        Bitmap hit=cache.get(key(preferred,true));
        if(hit!=null){display(view,hit,true,true);return;}
        banners.execute(()->{
            if(!binding.valid())return;
            Bitmap art=fetch(preferred,true,epoch);
            if(art==null&&binding.valid()&&fallback!=null&&!fallback.equals(preferred))
                art=fetch(fallback,true,epoch);
            binding.deliver(art,epoch,true,true);
        });
    }
    static void backdrop(String url,ImageView view){load(url,view,true,true);}
    private static void load(String url,ImageView view,boolean wide,boolean landscape){
        Binding binding=new Binding(view);
        if(url==null||!(url.startsWith("https://")||url.startsWith("http://")))return;
        Bitmap previous=cache.get(key(url,wide));
        if(previous!=null){display(view,previous,wide,landscape);return;}
        int epoch=generation;
        jobs.execute(()->{
            if(binding.valid())binding.deliver(fetch(url,wide,epoch),epoch,wide,landscape);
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
                    PerformancePolicy policy=TvPerformance.current();
                    int limit=wide?policy.hero:policy.poster;
                    while(Math.max(opt.outWidth,opt.outHeight)/opt.inSampleSize>limit)opt.inSampleSize*=2;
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
