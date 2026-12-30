package net.streamnova.tv;

import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.*;
import android.view.*;
import android.widget.*;

/** One palette per visible channel. Sample the existing icon, never request a second bitmap. */
final class GuideTint extends ImageView {
    private final LinearLayout row;
    private final int gap;
    private int tone=0xff484852;
    GuideTint(Context c,LinearLayout row){
        super(c);this.row=row;gap=Glass.px(c,2);
        setScaleType(ScaleType.FIT_CENTER);
        setPadding(gap*2,gap,gap,gap);
    }
    @Override public void setImageBitmap(Bitmap image){
        super.setImageBitmap(image);
        if(image==null||image.isRecycled())return;
        if(android.os.Build.VERSION.SDK_INT>=26&&image.getConfig()==Bitmap.Config.HARDWARE)return;
        int[] bins=new int[18];float[] hsv=new float[3];int winner=-1;
        for(int y=0;y<image.getHeight();y+=Math.max(1,image.getHeight()/14)){
            for(int x=0;x<image.getWidth();x+=Math.max(1,image.getWidth()/14)){
                int pixel=image.getPixel(x,y);
                if(Color.alpha(pixel)<150)continue;
                Color.colorToHSV(pixel,hsv);
                if(hsv[1]<.32f||hsv[2]<.28f)continue;
                int i=(int)((hsv[0]+10)/20)%18;
                bins[i]++;
                if(winner<0||bins[i]>bins[winner])winner=i;
            }
        }
        if(winner<0)return;
        tone=Color.HSVToColor(new float[]{20*winner,.77f,.64f});
        for(int i=0;i<row.getChildCount();i++)paint(row.getChildAt(i),i==0);
    }
    private int blend(float weight){
        return Color.rgb((int)(15+(Color.red(tone)-15)*weight),(int)(15+(Color.green(tone)-15)*weight),(int)(21+(Color.blue(tone)-21)*weight));
    }
    void paint(View cell,boolean station){
        Context c=getContext();
        StateListDrawable bg=new StateListDrawable();
        bg.addState(new int[]{android.R.attr.state_focused},new InsetDrawable(
            Glass.surface(c,blend(.74f),blend(.41f),Glass.RED,11),gap));
        bg.addState(new int[]{},new InsetDrawable(Glass.surface(c,blend(station?.83f:.32f),blend(station?.64f:.22f),0x22ffffff,11),gap));
        cell.setBackground(bg);cell.setFocusable(true);
        cell.setPadding(station?gap*2:gap*6,0,gap*3,0);
        if(android.os.Build.VERSION.SDK_INT>=26)cell.setDefaultFocusHighlightEnabled(false);
    }
}
