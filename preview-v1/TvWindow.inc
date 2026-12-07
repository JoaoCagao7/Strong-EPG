    @Override protected void attachBaseContext(android.content.Context base){
        android.content.res.Configuration source=base.getResources().getConfiguration();
        // Some TV boxes report a desktop-sized workspace at 1080p. Bound the
        // layout width while keeping the user's font scale and larger display settings.
        if(source.screenWidthDp>1040 && source.orientation==android.content.res.Configuration.ORIENTATION_LANDSCAPE){
            android.content.res.Configuration tv=new android.content.res.Configuration(source);
            float factor=source.screenWidthDp/960f;
            tv.densityDpi=Math.round(source.densityDpi*factor);
            tv.screenWidthDp=960;tv.screenHeightDp=Math.round(source.screenHeightDp/factor);
            tv.smallestScreenWidthDp=Math.min(tv.screenWidthDp,tv.screenHeightDp);
            base=base.createConfigurationContext(tv);
        }
        super.attachBaseContext(base);
    }
