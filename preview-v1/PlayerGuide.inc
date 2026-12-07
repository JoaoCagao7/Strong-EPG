    private android.app.Dialog banner;
    private boolean vod(){return getIntent().getBooleanExtra("vod",false);}
    private void tune(Models.Channel ch){
        if(ch==null||ch.id.equals(getIntent().getStringExtra("channel_id")))return;
        if(player!=null)player.stop();
        setResult(RESULT_OK,new android.content.Intent().putExtra("tune",ch.id));finish();
    }
    private void guide(MainActivity host){
        android.app.Dialog dialog=new android.app.Dialog(this,android.R.style.Theme_Material_NoActionBar_Fullscreen);
        PreviewGuide grid=host.makeGrid(this,getIntent().getStringExtra("channel_id"),ch->{dialog.dismiss();tune(ch);},dialog::dismiss);
        dialog.setContentView(grid.root);dialog.show();
    }
    private void banner(MainActivity host){
        String id=getIntent().getStringExtra("channel_id");
        TvDesign ui=new TvDesign(this);
        banner=new android.app.Dialog(this);banner.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE);
        LinearLayout box=ui.column();box.setPadding(ui.dp(32),ui.dp(12),ui.dp(32),ui.dp(14));box.setBackgroundColor(0xef131317);
        android.widget.TextClock clock=new android.widget.TextClock(this);
        clock.setFormat12Hour("'LIVE   •   'h:mm a");clock.setFormat24Hour("'LIVE   •   'HH:mm");
        clock.setTextColor(TvDesign.WHITE);box.addView(clock);
        box.addView(ui.label(channelName,22,TvDesign.WHITE,true));
        box.addView(ui.label(host.schedule(id),16,TvDesign.MIST,false));
        LinearLayout row=new LinearLayout(this);box.addView(row);
        TextView open=ui.action("TV guide",()->{banner.dismiss();guide(host);});ui.item(row,open,120,41);
        if(host.broadcasts(id).size()>1)ui.item(row,ui.action("Change broadcast",()->{
            banner.dismiss();java.util.List<Models.Channel> feeds=host.broadcasts(id);
            String[] names=new String[feeds.size()];for(int i=0;i<names.length;i++)names[i]=feeds.get(i).name;
            new android.app.AlertDialog.Builder(this).setTitle("Choose broadcast").setItems(names,(d,i)->tune(feeds.get(i))).show();
        }),180,41);
        banner.setContentView(box);banner.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
        banner.getWindow().setGravity(Gravity.BOTTOM);banner.getWindow().setLayout(-1,-2);banner.show();open.requestFocus();
    }
    @Override public boolean dispatchKeyEvent(android.view.KeyEvent event){
        int key=event.getKeyCode();MainActivity host=MainActivity.playerHost.get();
        if(!vod()&&host!=null){
            boolean up=key==19||key==166,down=key==20||key==167;
            boolean ok=key==23||key==66,guideKey=key==82||key==172;
            if(up||down||ok||guideKey||key==21||key==22){
                if(event.getAction()==android.view.KeyEvent.ACTION_UP){
                    if(up||down)tune(host.adjacent(getIntent().getStringExtra("channel_id"),up?1:-1));
                    else if(guideKey)guide(host);else banner(host);
                }
                return true;
            }
        }
        if(key==android.view.KeyEvent.KEYCODE_BACK && !vod()){
            if(event.getAction()==android.view.KeyEvent.ACTION_UP)finish();
            return true;
        }
        return super.dispatchKeyEvent(event);
    }
    @Override protected void onRestart(){super.onRestart();if(player==null)recreate();}
