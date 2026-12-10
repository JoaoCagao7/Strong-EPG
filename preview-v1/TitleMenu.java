package net.streamnova.tv;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.view.KeyEvent;
import java.util.List;

final class TitleMenu {
    static void show(Activity owner,String title,List<String> choices,boolean keepFavouriteOpen,DialogInterface.OnClickListener select){
        AlertDialog dialog=new AlertDialog.Builder(owner).setTitle(title)
                .setItems(choices.toArray(new String[0]),select).create();
        // A held remote key may be released after the dialog receives window focus.
        dialog.setOnKeyListener(new DialogInterface.OnKeyListener(){
            boolean opening=true;
            public boolean onKey(DialogInterface d,int key,KeyEvent event){
                if(!opening||(key!=KeyEvent.KEYCODE_DPAD_CENTER&&key!=KeyEvent.KEYCODE_ENTER))return false;
                if(event.getAction()==KeyEvent.ACTION_UP){opening=false;return true;}
                if(event.getRepeatCount()>0)return true;
                opening=false;return false;
            }
        });
        dialog.show();
        if(keepFavouriteOpen){
            dialog.getListView().setOnItemClickListener((list,view,index,id)->{
                String label=choices.get(index);
                if(label.equals("Add to favourites")||label.equals("Remove from favourites")){
                    select.onClick(dialog,index);
                    choices.set(index,label.startsWith("Add")?"Remove from favourites":"Add to favourites");
                    android.widget.ArrayAdapter<String> adapter=new android.widget.ArrayAdapter<>(owner,
                        android.R.layout.simple_list_item_1,choices);
                    dialog.getListView().setAdapter(adapter);dialog.getListView().setSelection(index);
                }else{dialog.dismiss();select.onClick(dialog,index);}
            });
        }
    }
}
