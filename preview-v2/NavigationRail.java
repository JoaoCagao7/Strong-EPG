package net.streamnova.tv;

import android.content.Context;
import android.graphics.*;
import android.view.*;
import android.widget.*;

/** Overlay keeps the content width constant while labels are visible. */
final class NavigationRail extends LinearLayout {
    interface Select {void section(int index);}
    private final TvDesign ui;
    private final View body;
    private View remembered;
    private boolean expanded;
    View active;
    NavigationRail(Context c,View content,String[] names,int selected,Select select){
        super(c);body=content;ui=new TvDesign(c);setOrientation(VERTICAL);setBackground(Glass.pane(c));setElevation(ui.dp(8));setPadding(0,ui.dp(6),0,ui.dp(6));
        ImageView logo=new ImageView(c);logo.setImageResource(R.drawable.tv_icon);
        addView(logo,ui.dp(54),ui.dp(54));
        for(int index:new int[]{5,0,1,2,3,4,7,6}){
            if(index==6)addView(new View(c),new LayoutParams(-1,0,.72f));
            Link item=new Link(c,index,index==selected,index==7?"Favourites":names[index]);
            item.setOnClickListener(v->select.section(index));
            item.setOnFocusChangeListener((v,on)->{
                if(on)expand(true);
                else post(()->{if(!hasFocus())expand(false);});
            });
            if(index==selected)active=item;
            addView(item,new LayoutParams(-1,0,1));
        }
        setPadding(0,ui.dp(6),0,ui.dp(9));
    }
    void track(View old,View next){
        if(next!=null&&!hasFocus()&&inside(next))remembered=next;
    }
    private boolean inside(View view){
        for(View v=view;v!=null;v=v.getParent() instanceof View?(View)v.getParent():null)if(v==body)return true;
        return false;
    }
    private void expand(boolean yes){
        if(expanded==yes)return;expanded=yes;
        ViewGroup.LayoutParams lp=getLayoutParams();lp.width=ui.dp(yes?196:54);setLayoutParams(lp);
        setBackground(yes?Glass.surface(getContext(),0xfc282329,0xfc0b0b0f,0x44ffffff,20):Glass.pane(getContext()));
        for(int i=0;i<getChildCount();i++)getChildAt(i).invalidate();
    }
    boolean exit(){
        if(!hasFocus())return false;
        if(remembered==null||!inside(remembered)||!remembered.requestFocus())body.requestFocus();
        return true;
    }
    @Override public boolean dispatchKeyEvent(KeyEvent e){
        int key=e.getKeyCode();
        if((key==KeyEvent.KEYCODE_DPAD_DOWN || key==KeyEvent.KEYCODE_DPAD_UP) && getFocusedChild() instanceof Link){
            if(e.getAction()==KeyEvent.ACTION_DOWN){
                int step=key==KeyEvent.KEYCODE_DPAD_DOWN?1:-1;
                for(int i=indexOfChild(getFocusedChild())+step; i>=0 && i<getChildCount(); i+=step){
                    View next=getChildAt(i);
                    if(next instanceof Link && next.requestFocus())break;
                }
            }
            return true;
        }
        if(key==KeyEvent.KEYCODE_DPAD_RIGHT){
            if(e.getAction()==KeyEvent.ACTION_DOWN)exit();return true;
        }
        return super.dispatchKeyEvent(e);
    }
    private final class Link extends View {
        final int kind;final boolean current;final String name;
        final Paint pen=new Paint(Paint.ANTI_ALIAS_FLAG);
        final Path path=new Path();
        Link(Context c,int index,boolean active,String title){
            super(c);kind=index;current=active;name=title;setFocusable(true);setContentDescription(title);
            pen.setStrokeCap(Paint.Cap.ROUND);pen.setStrokeJoin(Paint.Join.ROUND);
            pen.setTypeface(Typeface.create("sans-serif-medium",0));pen.setTextSize(15);
            if(android.os.Build.VERSION.SDK_INT>=26)setDefaultFocusHighlightEnabled(false);
        }
        @Override protected void onDraw(Canvas c){
            float d=getResources().getDisplayMetrics().density;
            c.save();c.translate(0,getHeight()/2f);c.scale(d,d);
            pen.setStyle(Paint.Style.FILL);
            if(hasFocus()){pen.setColor(0xffcd1232);c.drawRoundRect(8,-18,getWidth()/d-8,18,18,18,pen);}
            if(current&&!expanded&&!hasFocus()){pen.setColor(0xfffafafd);c.drawRoundRect(8,-18,getWidth()/d-8,18,18,18,pen);}
            pen.setColor(hasFocus()?Color.WHITE:current&&!expanded?0xff09090c:0xffd1ced6);
            if(expanded)c.drawText(name,51,5,pen);
            c.translate(27,0);pen.setStyle(Paint.Style.STROKE);pen.setStrokeWidth(current?2f:1.5f);path.reset();
            switch(kind){
                case 0:path.moveTo(-8,-1);path.lineTo(0,-8);path.lineTo(8,-1);path.lineTo(8,7);path.lineTo(2,7);path.lineTo(2,2);path.lineTo(-2,2);path.lineTo(-2,7);path.lineTo(-8,7);path.close();break;
                case 1:c.drawRoundRect(-9,-5,9,7,2,2,pen);c.drawLine(0,-5,-4,-9,pen);c.drawLine(0,-5,4,-9,pen);break;
                case 2:c.drawCircle(0,0,8,pen);for(int i=0;i<5;i++){c.drawLine(0,-3,0,-8,pen);c.drawLine(0,-3,2.85f,-.93f,pen);c.rotate(72);}break;
                case 3:c.drawRoundRect(-8,-3,8,7,1,1,pen);c.rotate(-13,-8,-3);c.drawRect(-8,-7,8,-3,pen);for(int x=-6;x<6;x+=5)c.drawLine(x,-7,x+3,-3,pen);break;
                case 4:c.drawRoundRect(-9,-4,9,7,2,2,pen);c.drawLine(-6,-7,6,-7,pen);c.drawLine(-3,-10,3,-10,pen);break;
                case 5:c.drawCircle(-2,-2,6,pen);c.drawLine(3,3,8,8,pen);break;
                case 6:c.drawCircle(0,0,6,pen);c.drawCircle(0,0,2,pen);for(int i=0;i<8;i++){c.drawLine(0,-6,0,-8,pen);c.rotate(45);}break;
                case 7:path.moveTo(0,7);path.cubicTo(-18,-4,-5,-12,0,-5);path.cubicTo(5,-12,18,-4,0,7);path.close();break;
            }
            c.drawPath(path,pen);c.restore();
        }
    }
}
