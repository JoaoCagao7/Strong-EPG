package net.streamnova.tv;

import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.content.Context;

/** A faceted orb and profile glyph. Avatar IDs stay compatible with profile sync. */
final class Avatar extends Drawable {
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RadialGradient gradient;
    private final String symbol;
    Avatar(Context c,int index,int colour,String symbol){
        this.symbol=symbol;
        int side=Glass.px(c,Math.min(69,(c.getResources().getConfiguration().screenWidthDp-145)/6));
        setBounds(0,0,side,side);
        gradient=new RadialGradient(28,18,89,new int[]{0xffffe2e7,colour,0xff150911},new float[]{0,.46f,1},Shader.TileMode.CLAMP);
    }
    public void draw(Canvas canvas){
        Rect r=getBounds();canvas.save();canvas.translate(r.left,r.top);canvas.scale(r.width()/100f,r.height()/100f);
        paint.setShader(gradient);canvas.drawCircle(50,50,48,paint);paint.setShader(null);
        paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(1.6f);paint.setColor(0x88ffffff);
        canvas.drawCircle(50,50,48,paint);paint.setStyle(Paint.Style.FILL);
        paint.setColor(Color.WHITE);paint.setTextAlign(Paint.Align.CENTER);paint.setTextSize(46);
        canvas.drawText(symbol,50,50-(paint.ascent()+paint.descent())/2,paint);canvas.restore();
    }
    public void setAlpha(int a){paint.setAlpha(a);}
    public void setColorFilter(ColorFilter f){paint.setColorFilter(f);}
    public int getOpacity(){return PixelFormat.TRANSLUCENT;}
}
