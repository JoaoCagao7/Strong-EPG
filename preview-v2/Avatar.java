package net.streamnova.tv;

import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.content.Context;

/** A single shared atlas. Only the selected 200 px cell is painted. */
final class Avatar extends Drawable {
    static final String[] names={"Leo","Aria","Miles","Ruby","Fox","Snow leopard","Red panda","Panther",
        "Orbit","Vega","Pixel","Shadow","Red Devil","Polar Bear","Eagle","Gorilla"};
    private static java.lang.ref.WeakReference<Bitmap> sheet=new java.lang.ref.WeakReference<>(null);
    private final Bitmap bitmap;
    private final Rect src=new Rect();
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
    private final Path mask=new Path();
    private final RectF circle=new RectF();
    Avatar(Context context,int index,int size){
        Bitmap atlas=sheet.get();
        if(atlas==null){
            atlas=BitmapFactory.decodeResource(context.getResources(),R.drawable.portraits);
            sheet=new java.lang.ref.WeakReference<>(atlas);
        }
        bitmap=atlas;
        int k=Math.max(0,Math.min(15,index)),x=k%4*200,y=k/4*200;
        src.set(x+2,y+2,x+198,y+198);
        int d=Glass.px(context,size);setBounds(0,0,d,d);
    }
    @Override protected void onBoundsChange(Rect bounds){
        float r=Math.min(bounds.width(),bounds.height())*.5f;
        float x=bounds.exactCenterX(),y=bounds.exactCenterY();
        circle.set(x-r,y-r,x+r,y+r);
        mask.reset();mask.addOval(circle,Path.Direction.CW);
    }
    public void draw(Canvas c){
        c.save();c.clipPath(mask);c.drawBitmap(bitmap,src,circle,paint);c.restore();
        paint.setStyle(Paint.Style.STROKE);paint.setColor(0x65ffffff);
        paint.setStrokeWidth(Math.max(1,circle.width()*.012f));c.drawOval(circle,paint);
        paint.setStyle(Paint.Style.FILL);paint.setColor(Color.WHITE);
    }
    public void setAlpha(int a){paint.setAlpha(a);}
    public void setColorFilter(ColorFilter f){paint.setColorFilter(f);}
    public int getOpacity(){return PixelFormat.TRANSLUCENT;}
}
