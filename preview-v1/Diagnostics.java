package net.streamnova.tv;

import android.content.Context;
import android.content.SharedPreferences;

/** Record code locations only. Exception messages and stream URLs may contain credentials. */
final class Diagnostics {
    static void record(Context context,String area,Throwable error){
        StringBuilder text=new StringBuilder(area).append(" • ").append(error.getClass().getSimpleName());
        for(StackTraceElement frame:error.getStackTrace()){
            if(frame.getClassName().startsWith("net.streamnova.tv.")&&text.length()<550){
                text.append("\n").append(frame.getClassName().substring("net.streamnova.tv.".length())).append(".").append(frame.getMethodName()).append(":").append(frame.getLineNumber());
            }
        }
        context.getSharedPreferences("support",0).edit().putString("last",text.toString()).commit();
    }
    static void install(Context context){
        Context app=context.getApplicationContext();
        Thread.UncaughtExceptionHandler original=Thread.getDefaultUncaughtExceptionHandler();
        if(original instanceof Handler)return;
        Thread.setDefaultUncaughtExceptionHandler(new Handler(app,original));
    }
    private static final class Handler implements Thread.UncaughtExceptionHandler{
        final Context app; final Thread.UncaughtExceptionHandler original;
        Handler(Context app,Thread.UncaughtExceptionHandler original){this.app=app;this.original=original;}
        public void uncaughtException(Thread thread,Throwable ex){
            try{record(app,"Application",ex);}finally{if(original!=null)original.uncaughtException(thread,ex);}
        }
    }
}
