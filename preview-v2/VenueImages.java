package net.streamnova.tv;

import android.content.Context;
import android.graphics.*;
import android.widget.ImageView;
import java.io.*;
import java.lang.ref.WeakReference;
import java.net.*;
import java.security.MessageDigest;
import java.util.*;
import java.util.concurrent.*;

/** The only remote inputs are fixed asset paths from the build-time catalogue. */
final class VenueImages {
    static final String ROOT="https://raw.githubusercontent.com/JoaoCagao7/Strong-EPG/streamnova-tv-app/preview-v2/art/";
    private static final ExecutorService IO=Executors.newSingleThreadExecutor();
    private static File directory(Context c){return new File(c.getCacheDir(),"venues-v2");}
    static void clear(Context c){
        File dir=directory(c);
        IO.execute(()->trim(dir,0));
    }
    private static void trim(File dir,long ceiling){
        File[] files=dir.listFiles();
        if(files==null)return;
        long total=0;
        for(File f:files)total+=f.length();
        if(total<=ceiling)return;
        Arrays.sort(files,(a,b)->Long.compare(a.lastModified(),b.lastModified()));
        for(File f:files){
            long n=f.length();
            if(f.delete())total-=n;
            if(total<=ceiling)break;
        }
    }
    static void bind(ImageView view,VenueMap.Art art){
        view.setTag(art);
        if(art==null)return;
        WeakReference<ImageView> slot=new WeakReference<>(view);
        File dir=directory(view.getContext());
        boolean small=TvPerformance.current()==PerformancePolicy.LIGHT;
        IO.execute(()->{
            if(slot.get()==null)return;
            try{
                File f=new File(dir,art.hash+".webp");
                if(!f.isFile()){
                    if(!dir.isDirectory()&&!dir.mkdirs())return;
                    fetch(f,art);
                    trim(dir,20L*1024*1024);
                }else f.setLastModified(System.currentTimeMillis());
                BitmapFactory.Options opts=new BitmapFactory.Options();
                opts.inSampleSize=small?2:1;
                Bitmap image=BitmapFactory.decodeFile(f.getPath(),opts);
                if(image==null){f.delete();return;}
                ImageView target=slot.get();
                if(target!=null)new android.os.Handler(android.os.Looper.getMainLooper()).post(()->{
                    if(target.getTag()!=art||!target.isAttachedToWindow())return;
                    target.setImageBitmap(image);
                    target.setScaleType(ImageView.ScaleType.CENTER_CROP);
                    target.setContentDescription(art.credit);
                });
            }catch(Exception unavailable){/* The local sport scene stays visible. */}
        });
    }
    private static void fetch(File f,VenueMap.Art art)throws Exception{
        String base=BuildConfig.DEBUG?"http://127.0.0.1:18888/art/":ROOT;
        HttpURLConnection http=(HttpURLConnection)new URL(base+art.path).openConnection();
        http.setInstanceFollowRedirects(false);http.setUseCaches(false);
        http.setConnectTimeout(3500);http.setReadTimeout(4500);
        File part=new File(f.getPath()+".part");
        try{
            if(http.getResponseCode()!=200)throw new IOException();
            MessageDigest digest=MessageDigest.getInstance("SHA-256");
            try(InputStream in=http.getInputStream();OutputStream out=new FileOutputStream(part)){
                byte[] buf=new byte[16384];int count=0,n;
                while((n=in.read(buf))!=-1){
                    if((count+=n)>524288)throw new IOException();
                    out.write(buf,0,n);digest.update(buf,0,n);
                }
            }
            String hash=new java.math.BigInteger(1,digest.digest()).toString(16);
            while(hash.length()<64)hash="0"+hash;
            if(!art.hash.equals(hash)||!part.renameTo(f))throw new IOException();
        }finally{http.disconnect();part.delete();}
    }
}
