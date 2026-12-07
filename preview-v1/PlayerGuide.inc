    @Override public boolean onKeyDown(int key,android.view.KeyEvent event){
        if(key==android.view.KeyEvent.KEYCODE_GUIDE || key==android.view.KeyEvent.KEYCODE_MENU ||
           (key==android.view.KeyEvent.KEYCODE_DPAD_UP && !playerView.isControllerFullyVisible())){
            MainActivity host=MainActivity.playerHost.get();
            if(host!=null && event.getRepeatCount()==0){
                String id=getIntent().getStringExtra("channel_id");
                android.app.Dialog dialog=new android.app.Dialog(this,android.R.style.Theme_Material_NoActionBar_Fullscreen);
                PreviewGuide grid=host.makeGrid(this,id,ch->{
                    dialog.dismiss();
                    if(!ch.id.equals(id)){
                        setResult(RESULT_OK,new android.content.Intent().putExtra("tune",ch.id));
                        finish();
                    }
                },dialog::dismiss);
                dialog.setContentView(grid.root);dialog.show();return true;
            }
        }
        return super.onKeyDown(key,event);
    }
