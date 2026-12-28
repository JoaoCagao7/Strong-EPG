package net.streamnova.tv;

import android.app.AlertDialog;
import android.graphics.Bitmap;
import android.content.SharedPreferences;
import android.os.Build;
import android.view.*;
import android.widget.*;
import com.google.zxing.*;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import java.io.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.ExecutorService;

/** Runs only while the parent keeps the transfer dialog open. */
final class PhoneExport extends TvDesign {
    private final MainActivity host;
    private final String scope;
    private final boolean diagnostics;
    private volatile boolean closed;
    private LocalTransfer server;
    private AlertDialog dialog;
    private TextView count;
    private ImageView image;

    PhoneExport(MainActivity host,boolean diagnostics){
        super(host);this.host=host;scope=host.watchAccount();this.diagnostics=diagnostics;
    }
    static InetAddress lan()throws IOException{
        for(NetworkInterface iface:Collections.list(NetworkInterface.getNetworkInterfaces())){
            if(!iface.isUp()||iface.isLoopback()||iface.isPointToPoint()||
                !iface.getName().matches("(?i)(eth|wlan|en|wifi|usb).*"))continue;
            for(InetAddress a:Collections.list(iface.getInetAddresses()))
                if(a instanceof Inet4Address&&a.isSiteLocalAddress())return a;
        }
        throw new IOException("No LAN");
    }
    static Bitmap qr(String text)throws Exception{
        BitMatrix matrix=new QRCodeWriter().encode(text,BarcodeFormat.QR_CODE,420,420);
        Bitmap code=Bitmap.createBitmap(420,420,Bitmap.Config.RGB_565);
        int[] row=new int[420];
        for(int y=0;y<420;y++){
            for(int x=0;x<420;x++)row[x]=matrix.get(x,y)?0xff000000:0xffffffff;
            code.setPixels(row,0,420,0,y,420,1);
        }
        return code;
    }
    private boolean active(){return !closed&&!host.isDestroyed()&&scope.equals(host.watchAccount());}
    void close(){
        closed=true;
        if(server!=null)server.close();
        if(dialog!=null&&dialog.isShowing())dialog.dismiss();
    }
    void open(ExecutorService worker,XtreamClient api){
        if(diagnostics){start(worker,api,false);return;}
        dialog=new AlertDialog.Builder(host).setTitle("Export movies and series for review")
            .setItems(new String[]{"English, US, Canada, UK and provider groups",
                "All visible categories including international"},(d,i)->{
                if(active())start(worker,api,i==1);
            }).setNegativeButton("Cancel",null).show();
    }
    private void start(ExecutorService worker,XtreamClient api,boolean allVisible){
        LinearLayout card=column();card.setBackgroundColor(INK);card.setPadding(dp(24),dp(18),dp(24),dp(16));
        card.addView(label(diagnostics?"Send diagnostics to phone":"Send catalogue to phone",21,WHITE,true));
        count=label(diagnostics?"Preparing device details…":"Preparing visible movies and series…",15,ICE,true);
        card.addView(count,-1,dp(36));
        LinearLayout body=new LinearLayout(host);body.setGravity(Gravity.CENTER_VERTICAL);
        image=new ImageView(host);body.addView(image,dp(200),dp(200));
        TextView help=label("On your trusted home network, scan with your phone camera and tap Download.\n\nOne download • Five minutes\nKeep this screen open. Local HTTP is unencrypted.",15,MIST,false);
        help.setPadding(dp(18),0,0,0);body.addView(help,new LinearLayout.LayoutParams(0,-2,1));card.addView(body);
        TextView cancel=action("Close",this::close);card.addView(cancel,-1,dp(42));
        dialog=new AlertDialog.Builder(host).setView(card).create();
        dialog.setOnDismissListener(d->close());dialog.show();cancel.requestFocus();
        dialog.getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON|WindowManager.LayoutParams.FLAG_SECURE);
        dialog.getWindow().setLayout(Math.min(dp(646),host.getResources().getDisplayMetrics().widthPixels),-2);
        Catalogue[] lists=diagnostics?null:new Catalogue[]{host.catalogue(true),host.catalogue(false)};
        worker.execute(()->prepare(api,lists,allVisible));
    }
    private void prepare(XtreamClient api,Catalogue[] lists,boolean allVisible){
        File file=null;LocalTransfer transfer=null;
        try{
            if(closed)return;
            InetAddress local=lan();
            File dir=new File(host.getCacheDir(),"phone-export");
            if(!dir.isDirectory()&&!dir.mkdirs())throw new IOException();
            File[] old=dir.listFiles();if(old!=null)for(File stale:old)if(stale.lastModified()<System.currentTimeMillis()-600000)stale.delete();
            file=File.createTempFile("share-",".tmp",dir);
            String summary;
            try(BufferedWriter out=new BufferedWriter(new OutputStreamWriter(new FileOutputStream(file),"UTF-8"))){
                if(diagnostics){
                    SharedPreferences p=host.getSharedPreferences("support",0);
                    out.write("StreamNova TV "+BuildConfig.VERSION_NAME+"\nAndroid SDK "+Build.VERSION.SDK_INT+
                        "\nModel "+Build.MODEL.replaceAll("[^A-Za-z0-9 ._-]","")+"\nPerformance "+TvPerformance.current()+
                        "\nHeap limit MB "+Runtime.getRuntime().maxMemory()/1048576+"\n");
                    for(String k:new String[]{"liveStart","stalls","multiview","player","last"}){
                        String line=p.getString(k,"");
                        out.write(k+" recorded = "+!line.isEmpty()+"\n");
                        if((k.equals("liveStart")||k.equals("stalls"))&&line.matches("[a-zA-Z0-9 •.,%()-]{1,220}"))out.write(line+"\n");
                    }
                    summary="Device and playback summary";
                }else{
                    int[] totals=new int[2];
                    Map<String,Boolean> groups=new HashMap<>();
                    int loaded=0,hidden=0,missing=0;
                    for(int i=0;i<2;i++){
                        if(closed)return;
                        CategorySettings prefs=new CategorySettings(host,scope+(i==0?"/movies":"/series"));
                        Catalogue.Data data=lists[i].load(api);
                        for(LibraryPage.Entry e:data.titles){
                            if(closed)return;
                            loaded++;
                            boolean isHidden=prefs.hidden(e.category);
                            if(isHidden)hidden++;
                            else if(e.unclassified)missing++;
                            if(!KidsRules.exportable(e,isHidden,allVisible,groups))continue;
                            out.write(KidsRules.report(e));out.newLine();totals[i]++;
                        }
                    }
                    if(totals[0]+totals[1]==0){
                        fail(loaded==0?"No titles loaded. Refresh Movies and Series.":
                            loaded==hidden?"All categories are hidden on this profile.":
                            loaded==hidden+missing?"Category names unavailable. Refresh your playlist.":
                            allVisible?"No eligible visible titles found.":"No matching categories. Try All visible categories.");
                        return;
                    }
                    summary=totals[0]+" movies   •   "+totals[1]+" series";
                }
            }
            if(closed)return;
            transfer=new LocalTransfer(local,file,diagnostics?"StreamNova-diagnostics.txt":"StreamNova-catalogue.txt",
                sent->host.runOnUiThread(()->{
                    if(active()){close();Toast.makeText(host,sent?"Sent. Check Downloads on your phone.":"Link expired. Open a new code.",Toast.LENGTH_LONG).show();}
                }));
            Bitmap code=qr(transfer.url);
            LocalTransfer ready=transfer;
            host.runOnUiThread(()->{
                if(!active()){ready.close();return;}
                server=ready;image.setImageBitmap(code);count.setText(summary);server.start(300000);
            });
            transfer=null;file=null;
        }catch(Exception e){fail("Unable to prepare the transfer. Check the TV network and try again.");}
        finally{if(transfer!=null)transfer.close();if(file!=null)file.delete();}
    }
    private void fail(String reason){host.runOnUiThread(()->{if(active()){close();Toast.makeText(host,reason,Toast.LENGTH_LONG).show();}});}
}
