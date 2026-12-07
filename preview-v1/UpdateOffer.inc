    static boolean offer(Activity activity,JSONObject feed){
        int latest=feed.optInt("versionCode");
        String url=feed.optString("apkUrl"),digest=feed.optString("sha256").toLowerCase(Locale.US);
        if(latest<=BuildConfig.VERSION_CODE||!url.startsWith(RELEASE_PREFIX)||!digest.matches("[a-f0-9]{64}"))return false;
        new AlertDialog.Builder(activity).setTitle("Update available — "+feed.optString("version","new version"))
            .setMessage(feed.optString("notes","A new version of StreamNova TV is available."))
            .setNegativeButton("Later",null)
            .setPositiveButton("Download & install",(d,w)->download(activity,url,digest,latest)).show();
        return true;
    }
