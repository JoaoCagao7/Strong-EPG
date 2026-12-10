package net.streamnova.tv;

import android.content.Context;
import android.view.KeyEvent;
import android.view.View;
import androidx.recyclerview.widget.RecyclerView;

/** Keep a pending row in adapter coordinates while a repeated key outruns layout. */
final class RemoteGrid extends RecyclerView {
    private final int first,columns;
    private final Runnable above;
    private int pending=NO_POSITION;
    RemoteGrid(Context context,int first,int columns,Runnable above){
        super(context);this.first=first;this.columns=columns;this.above=above;
        setFocusable(true);setItemAnimator(null);
    }
    void cancelMove(){pending=NO_POSITION;}
    private boolean focusAt(int index){
        ViewHolder h=findViewHolderForAdapterPosition(index);
        if(h==null||!h.itemView.requestFocus())return false;
        pending=NO_POSITION;
        return true;
    }
    void go(int dest){
        if(getAdapter()==null||dest<first||dest>=getAdapter().getItemCount())return;
        if(focusAt(dest))return;
        pending=dest;
        // Hold focus here until the requested cell has been attached. Otherwise
        // the framework may hand it to Browse all as the old row is recycled.
        int saved=getDescendantFocusability();
        setDescendantFocusability(FOCUS_BEFORE_DESCENDANTS);requestFocus();setDescendantFocusability(saved);
        scrollToPosition(dest);
    }
    @Override protected void onLayout(boolean changed,int l,int t,int r,int b){
        super.onLayout(changed,l,t,r,b);
        if(pending!=NO_POSITION){
            if(!hasFocus()||getAdapter()==null||pending>=getAdapter().getItemCount())cancelMove();
            else if(!focusAt(pending))postOnAnimation(()->{
                if(pending!=NO_POSITION&&hasFocus())focusAt(pending);
            });
        }
    }
    @Override public boolean dispatchKeyEvent(KeyEvent e){
        int k=e.getKeyCode();
        if(k!=KeyEvent.KEYCODE_DPAD_UP&&k!=KeyEvent.KEYCODE_DPAD_DOWN){
            if(pending!=NO_POSITION&&(k==KeyEvent.KEYCODE_DPAD_CENTER||k==KeyEvent.KEYCODE_ENTER))return true;
            return super.dispatchKeyEvent(e);
        }
        if(e.getAction()!=KeyEvent.ACTION_DOWN)return true;
        View child=getFocusedChild();
        int at=pending!=NO_POSITION?pending:child==null?NO_POSITION:getChildAdapterPosition(child);
        int end=getAdapter()==null?0:getAdapter().getItemCount();
        if(at<first){go(first);return true;}
        if(k==KeyEvent.KEYCODE_DPAD_UP){
            if(at-first<columns){cancelMove();above.run();}
            else go(at-columns);
        }else if(first+((at-first)/columns+1)*columns<end){
            go(Math.min(at+columns,end-1));
        }else if(first==0&&pending==NO_POSITION){
            // Only leave an episode list if the next control really is below it.
            View next=child==null?null:child.focusSearch(FOCUS_DOWN);
            if(next!=null&&findContainingItemView(next)==null)next.requestFocus();
        }
        return true;
    }
}
