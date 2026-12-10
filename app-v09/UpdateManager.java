package net.streamnova.tv;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import android.widget.TextView;
import androidx.core.content.FileProvider;
import org.json.JSONObject;
import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Checks the signed release feed and installs only a higher-version, same-signer APK. */
final class UpdateManager {
    private static final String FEED =
        "https://raw.githubusercontent.com/JoaoCagao7/Strong-EPG/streamnova-tv-app/updates/stable.json";
    private static final String RELEASE_PREFIX =
        "https://github.com/JoaoCagao7/Strong-EPG/releases/download/";
    private static final long MAX_APK=120L*1024*1024;
    private UpdateManager(){}

    static void check(Activity activity){
        TextView message=new TextView(activity);
        message.setPadding(35,30,35,30);
        message.setTextSize(17);
        message.setText("Checking for a signed StreamNova TV update…");
        AlertDialog dialog=new AlertDialog.Builder(activity)
            .setTitle("StreamNova TV updates")
            .setView(message)
            .setNegativeButton("Cancel",null).create();
        dialog.show();
        ExecutorService worker=Executors.newSingleThreadExecutor();
        worker.execute(()->{
            try {
                JSONObject feed=fetchFeed();
                int latest=feed.getInt("versionCode");
                long installed=currentVersion(activity);
                if(latest<=installed){
                    activity.runOnUiThread(()->{
                        if(!dialog.isShowing() || activity.isFinishing() || activity.isDestroyed())return;
                        dialog.dismiss();
                        new AlertDialog.Builder(activity).setTitle("You're up to date")
                            .setMessage("StreamNova TV is running the latest published release.")
                            .setPositiveButton("OK",null).show();
                    });
                }else{
                    String url=feed.getString("apkUrl");
                    String digest=feed.getString("sha256").toLowerCase(Locale.US);
                    if(!url.startsWith(RELEASE_PREFIX) || !digest.matches("[a-f0-9]{64}"))
                        throw new Exception("The update feed contains an invalid release.");
                    String version=feed.optString("version","new version");
                    String notes=feed.optString("notes","Bug fixes and improvements.");
                    activity.runOnUiThread(()->{
                        if(!dialog.isShowing() || activity.isFinishing() || activity.isDestroyed())return;
                        dialog.dismiss();
                        new AlertDialog.Builder(activity)
                            .setTitle("Update available — "+version)
                            .setMessage(notes+"\n\nYour channels, favourites and saved preferences will be kept.")
                            .setNegativeButton("Later",null)
                            .setPositiveButton("Download & install",(d,which)->download(activity,url,digest,latest))
                            .show();
                    });
                }
            }catch(Exception e){
                String error="Unable to check for updates. "+
                    (e.getMessage()!=null?e.getMessage():"Please try again.");
                activity.runOnUiThread(()->{
                    if(!dialog.isShowing() || activity.isFinishing() || activity.isDestroyed())return;
                        dialog.dismiss();
                    new AlertDialog.Builder(activity).setTitle("Update check failed")
                        .setMessage(error).setPositiveButton("OK",null).show();
                });
            }finally{worker.shutdown();}
        });
    }

    private static JSONObject fetchFeed() throws Exception {
        URL url=new URL(FEED+"?v="+System.currentTimeMillis());
        byte[] bytes=readUrl(url,1024*1024,null);
        JSONObject json=new JSONObject(new String(bytes,java.nio.charset.StandardCharsets.UTF_8));
        if(json.optInt("schema")!=1)throw new Exception("Invalid update feed version.");
        return json;
    }

    private static void download(Activity activity,String url,String expectedDigest,int expectedVersion){
        TextView progress=new TextView(activity);
        progress.setPadding(35,30,35,30);
        progress.setTextSize(17);
        progress.setText("Downloading update…");
        AlertDialog dialog=new AlertDialog.Builder(activity)
            .setTitle("Downloading StreamNova TV")
            .setView(progress)
            .setCancelable(false)
            .create();
        dialog.show();
        ExecutorService worker=Executors.newSingleThreadExecutor();
        worker.execute(()->{
            File dest=null;
            try{
                File dir=new File(activity.getCacheDir(),"updates");
                if(!dir.exists()&&!dir.mkdirs())throw new Exception("Unable to prepare update storage.");
                dest=new File(dir,"streamnova-update.apk");
                if(dest.exists()&&!dest.delete())throw new Exception("Unable to replace previous download.");
                MessageDigest digest=MessageDigest.getInstance("SHA-256");
                URL current=new URL(url);
                int redirects=0;
                HttpURLConnection connection=null;
                try{
                    while(true){
                        if(!allowedHost(current.getHost()))throw new Exception("Untrusted update download host.");
                        if(!"https".equalsIgnoreCase(current.getProtocol()))
                            throw new Exception("Update download must use HTTPS.");
                        connection=(HttpURLConnection)current.openConnection();
                        connection.setConnectTimeout(15000);
                        connection.setReadTimeout(30000);
                        connection.setInstanceFollowRedirects(false);
                        connection.setRequestProperty("User-Agent","StreamNovaTV-Update/1.0");
                        int code=connection.getResponseCode();
                        if(code>=300&&code<400){
                            if(++redirects>6)throw new Exception("Too many download redirects.");
                            String location=connection.getHeaderField("Location");
                            if(location==null)throw new Exception("Incomplete download redirect.");
                            URL next=new URL(current,location);
                            connection.disconnect();connection=null;
                            current=next;
                            continue;
                        }
                        if(code!=200)throw new Exception("Download server returned HTTP "+code+".");
                        long length=connection.getContentLength();
                        if(length>MAX_APK)throw new Exception("Update file is too large.");
                        long count=0;
                        try(InputStream input=new BufferedInputStream(connection.getInputStream());
                            FileOutputStream file=new FileOutputStream(dest);
                            BufferedOutputStream output=new BufferedOutputStream(file)){
                            byte[] buffer=new byte[32768];int n;int lastProgress=-1;
                            while((n=input.read(buffer))!=-1){
                                count+=n;
                                if(count>MAX_APK)throw new Exception("Update exceeds maximum download size.");
                                digest.update(buffer,0,n);output.write(buffer,0,n);
                                if(length>0){
                                    int percentage=(int)(100*count/length);
                                    if(percentage!=lastProgress&&percentage%5==0){
                                        lastProgress=percentage;
                                        final int shown=percentage;
                                        activity.runOnUiThread(()->progress.setText(
                                            "Downloading update… "+shown+"%"));
                                    }
                                }
                            }
                        }
                        if(count<10000)throw new Exception("Downloaded update is incomplete.");
                        break;
                    }
                }finally{if(connection!=null)connection.disconnect();}
                if(!hex(digest.digest()).equals(expectedDigest))
                    throw new Exception("Downloaded update failed its integrity check.");
                if(!sameSignerAndPackage(activity,dest,expectedVersion))
                    throw new Exception("Update package identity or signature does not match this app.");
                File ready=dest;
                activity.runOnUiThread(()->{
                    dialog.dismiss();
                    install(activity,ready);
                });
            }catch(Exception ex){
                if(dest!=null)dest.delete();
                String message=ex.getMessage()==null?"Unable to download this update.":ex.getMessage();
                activity.runOnUiThread(()->{
                    dialog.dismiss();
                    new AlertDialog.Builder(activity)
                        .setTitle("Update not installed").setMessage(message)
                        .setPositiveButton("OK",null).show();
                });
            }finally{worker.shutdown();}
        });
    }

    private static boolean allowedHost(String host){
        return "github.com".equalsIgnoreCase(host)
            || "release-assets.githubusercontent.com".equalsIgnoreCase(host)
            || "objects.githubusercontent.com".equalsIgnoreCase(host)
            || "github-releases.githubusercontent.com".equalsIgnoreCase(host)
            || "raw.githubusercontent.com".equalsIgnoreCase(host);
    }

    private static byte[] readUrl(URL url,int max,MessageDigest digest) throws Exception {
        if(!"https".equalsIgnoreCase(url.getProtocol()) || !"raw.githubusercontent.com".equalsIgnoreCase(url.getHost()))
            throw new Exception("Invalid update feed location.");
        HttpURLConnection conn=(HttpURLConnection)url.openConnection();
        conn.setConnectTimeout(12000);conn.setReadTimeout(15000);
        conn.setRequestProperty("Accept","application/json");
        conn.setRequestProperty("Cache-Control","no-cache");
        conn.setInstanceFollowRedirects(false);
        try{
            int status=conn.getResponseCode();
            if(status!=200)throw new Exception(
                status==404?"No signed update has been published yet.":"Update feed returned HTTP "+status+".");
            try(InputStream in=conn.getInputStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){
                byte[] buf=new byte[8192];int n;
                while((n=in.read(buf))!=-1){
                    if(out.size()+n>max)throw new Exception("Update feed exceeds size limit.");
                    out.write(buf,0,n);
                    if(digest!=null)digest.update(buf,0,n);
                }
                return out.toByteArray();
            }
        }finally{conn.disconnect();}
    }

    private static long currentVersion(Activity activity) throws Exception {
        PackageInfo info=activity.getPackageManager().getPackageInfo(activity.getPackageName(),0);
        return Build.VERSION.SDK_INT>=28?info.getLongVersionCode():info.versionCode;
    }

    private static Signature[] signatureFor(PackageInfo info){
        if(info==null)return null;
        if(Build.VERSION.SDK_INT>=28){
            return info.signingInfo==null?null:info.signingInfo.getApkContentsSigners();
        }
        return info.signatures;
    }

    private static boolean sameSignerAndPackage(Activity activity,File apk,int expectedVersion) throws Exception {
        PackageManager pm=activity.getPackageManager();
        int flags=Build.VERSION.SDK_INT>=28?
            PackageManager.GET_SIGNING_CERTIFICATES:PackageManager.GET_SIGNATURES;
        PackageInfo installed=pm.getPackageInfo(activity.getPackageName(),flags);
        // Android 9 only collects archive certificates when GET_SIGNATURES is set.
        // Keep requesting modern signingInfo as well to compare the actual current signers.
        int archiveFlags=flags | PackageManager.GET_SIGNATURES;
        PackageInfo candidate=pm.getPackageArchiveInfo(apk.getAbsolutePath(),archiveFlags);
        if(candidate==null || !activity.getPackageName().equals(candidate.packageName))return false;
        long newVersion=Build.VERSION.SDK_INT>=28?candidate.getLongVersionCode():candidate.versionCode;
        long oldVersion=Build.VERSION.SDK_INT>=28?installed.getLongVersionCode():installed.versionCode;
        if(newVersion!=expectedVersion || newVersion<=oldVersion)return false;
        Signature[] original=signatureFor(installed);
        Signature[] replacement=signatureFor(candidate);
        if(original==null||replacement==null||original.length==0||original.length!=replacement.length)return false;
        // Sideloaded releases must be signed by the same StreamNova private key.
        return Arrays.equals(original,replacement);
    }

    private static String hex(byte[] bytes){
        StringBuilder sb=new StringBuilder(bytes.length*2);
        for(byte b:bytes)sb.append(String.format(Locale.US,"%02x",b&255));
        return sb.toString();
    }

    private static void install(Activity activity,File file){
        if(Build.VERSION.SDK_INT>=26 && !activity.getPackageManager().canRequestPackageInstalls()){
            new AlertDialog.Builder(activity).setTitle("Allow app updates")
                .setMessage("Android needs permission for StreamNova TV to install updates. Enable 'Allow from this source' in the next screen, then select Check for updates again.")
                .setNegativeButton("Later",null)
                .setPositiveButton("Open settings",(dialog,which)->{
                    Intent intent=new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:"+activity.getPackageName()));
                    try{
                        activity.startActivity(intent);
                    }catch(android.content.ActivityNotFoundException unavailable){
                        new AlertDialog.Builder(activity).setTitle("Allow StreamNova TV updates")
                            .setMessage("Open your TV settings, find Install unknown apps, and allow StreamNova TV. Then check for updates again.")
                            .setPositiveButton("OK",null).show();
                    }
                }).show();
            return;
        }
        try{
            Uri uri=FileProvider.getUriForFile(activity,activity.getPackageName()+".updates",file);
            Intent install=new Intent(Intent.ACTION_VIEW);
            install.setDataAndType(uri,"application/vnd.android.package-archive");
            install.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            activity.startActivity(install);
        }catch(Exception e){
            new AlertDialog.Builder(activity).setTitle("Unable to open Android installer")
                .setMessage("The update was downloaded, but Android could not open the installer.")
                .setPositiveButton("OK",null).show();
        }
    }
}
