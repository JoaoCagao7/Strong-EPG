package net.streamnova.fixture;

import android.app.Instrumentation;
import android.app.Activity;
import android.os.Bundle;
import org.json.*;
import java.io.*;
import java.util.*;
import java.util.zip.GZIPOutputStream;

/** Local credentials, a previous snapshot and a full XMLTV refresh, isolated to the TV test install. */
public final class SeedGuide extends Instrumentation {
    private boolean expire;
    @Override public void onCreate(Bundle args){super.onCreate(args);expire=args!=null&&"yes".equals(args.getString("expireArt"));start();}
    private void checkProgrammeTimeline(){
        runOnMainSync(()->{
            try{
                ClassLoader loader=getTargetContext().getClassLoader();
                Class<?> barType=loader.loadClass("net.streamnova.tv.ProgrammeBar");
                Class<?> choose=loader.loadClass("net.streamnova.tv.ProgrammeBar$Choose");
                long[] target={-1};
                Object listener=java.lang.reflect.Proxy.newProxyInstance(loader,new Class<?>[]{choose},(proxy,m,args)->{
                    target[0]=(Long)args[0];return null;
                });
                java.lang.reflect.Constructor<?> ctor=barType.getDeclaredConstructor(android.content.Context.class,int.class,choose);
                ctor.setAccessible(true);
                android.widget.SeekBar bar=(android.widget.SeekBar)ctor.newInstance(getTargetContext(),10,listener);
                java.lang.reflect.Method range=barType.getDeclaredMethod("configure",long.class,long.class,long.class,long.class,long.class);
                range.setAccessible(true);
                long start=13L*3600000,finish=start+1800000,viewing=start+900000;
                long earliest=viewing-2000,latest=viewing+3000;
                range.invoke(bar,start,finish,earliest,latest,viewing);
                if(bar.getProgress()!=5000)throw new AssertionError("Programme midpoint");
                for(int key:new int[]{21,22}){
                    bar.onKeyDown(key,new android.view.KeyEvent(0,key));
                    if(target[0]!=(key==21?earliest:latest))throw new AssertionError("Unrecorded seek");
                }
            }catch(Exception e){throw new AssertionError(e);}
        });
    }
    @Override public void onStart(){
        Bundle result=new Bundle();
        try{
            if(expire){
                File[] thumbs=new File(getTargetContext().getCacheDir(),"watch-images").listFiles();
                if(thumbs!=null)for(File f:thumbs)if(!f.delete())throw new IOException();
                result.putString("expired","yes");finish(Activity.RESULT_OK,result);return;
            }
            checkProgrammeTimeline();
            getTargetContext().getSharedPreferences("tv_settings",0).edit().putString("server","http://127.0.0.1:18889").commit();
            // The fixture must stay in its first programme for the whole navigation test,
            // including a run started just before a half-hour boundary.
            long now=System.currentTimeMillis();
            JSONObject shows=new JSONObject();
            String[][] rows={{"one","Hockey Central"},{"two","Live: NBA Basketball"},{"three","Toronto vs Boston"},{"four","Toronto vs Boston"}};
            File file=new File(getTargetContext().getFilesDir(),"streamnova-guide-parsed-v2.json.gz");
            File xml=new File(getTargetContext().getCacheDir(),"streamnova-guide.xml.gz");
            java.text.SimpleDateFormat fmt=new java.text.SimpleDateFormat("yyyyMMddHHmmss Z",Locale.US);
            fmt.setTimeZone(TimeZone.getTimeZone("UTC"));
            try(Writer out=new BufferedWriter(new OutputStreamWriter(new GZIPOutputStream(new FileOutputStream(xml)),"UTF-8"))){
                out.write("<tv>");
                for(String[] row:rows){
                    JSONArray list=new JSONArray();
                    list.put(new JSONArray().put(row[1]).put(now-1800000L).put(now+1800000L).put("two".equals(row[0])?"The Raptors host the Celtics in NBA regular-season play.":"Coverage from the rink."));
                    list.put(new JSONArray().put("Evening highlights").put(now+1800000L).put(now+7200000L).put("Tonight’s games and interviews."));
                    shows.put(row[0],list);
                }
                String[] times=new String[19];
                for(int i=0;i<times.length;i++)times[i]=fmt.format(new Date(now+(i-1)*1800000L));
                for(int n=0;n<15004;n++){
                    String id=n<4?rows[n][0]:"regional"+n;
                    for(int t=0;t<16;t+=2){
                        String title=t==0&&n<4?rows[n][1]:"Evening highlights";
                        if(t==0&&(n==4||n==5))title=n==4?"Liga Portugal - Benfica x Porto (Direto)":"Benfica vs Porto";
                        if(n==6)title="Jornal da Tarde";
                        if(n==7&&t==2)title="Practice at Monza";
                        if(n==8&&t==0)title="Celtics vs Knicks";
                        if(n==8&&t==2)title="NCAA Basketball: Duke vs Kentucky";
                        if(n==8&&t==4)title="WNBA: Fever vs Aces";
                        if(n==13&&t==0)title="UFC 309: Jones vs Miocic";
                        if(n==9&&t==2)title="Roma vs Sporting";
                        if(n==10&&t==0)title="United vs Arsenal (MW14) - Premier League 2026/27";
                        if(n==12&&t==0)title="TATA Indian Premier League: Rajasthan Royals vs Super Kings";
                        if(n==11&&t==2)title="Benfica vs Braga";
                        String extra=n==1&&t==0?"<sub-title>Toronto Raptors vs Boston Celtics</sub-title>":"";
                        out.write("<programme channel=\""+id+"\" start=\""+times[t]+"\" stop=\""+times[t+2]+"\"><title>"+title+"</title>"+extra+"<desc>Coverage from the rink.</desc></programme>");
                    }
                }
                out.write("</tv>");
            }
            try(OutputStream out=new GZIPOutputStream(new FileOutputStream(file))){
                out.write(new JSONObject().put("version",2).put("names",new JSONObject()).put("shows",shows).toString().getBytes("UTF-8"));
            }
            if(!file.setLastModified(now-86400000L))throw new IOException();
            result.putString("fixture","ready");finish(Activity.RESULT_OK,result);
        }catch(Exception ex){result.putString("fixture","failed");finish(Activity.RESULT_CANCELED,result);}
    }
}
