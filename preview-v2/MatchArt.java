package net.streamnova.tv;

import android.graphics.*;
import android.graphics.drawable.Drawable;

/** Resolution-independent matchup graphic. Drawn once per fixture without fetching images. */
final class MatchArt extends Drawable {
    final Paint brush=new Paint(Paint.ANTI_ALIAS_FLAG);
    final String left,right;
    final boolean center;
    MatchArt(SportPage.Event e){this(e,false);}
    MatchArt(SportPage.Event e,boolean center){
        this.center=center;
        left=e==null?"":e.clubs.isEmpty()?e.primary().title:shortName(e.clubs.get(0));
        right=e!=null&&e.clubs.size()>1?shortName(e.clubs.get(1)):"";
    }
    private String shortName(String name){
        if(name.equals("Manchester United"))return "MUN";
        if(name.equals("Manchester City"))return "MCI";
        String[] words=name.split(" ");
        String code=words.length==1?name.substring(0,Math.min(3,name.length())):words[0].substring(0,1)+words[words.length-1].substring(0,1);
        return code.toUpperCase(java.util.Locale.ROOT);
    }
    public void draw(Canvas c){
        Rect b=getBounds();float w=b.width(),h=b.height(),r=Math.min(w*.074f,h*.31f),y=h*.53f;
        float x=w*.80f;
        if(center){x=w*.5f;y=h*.5f;r=Math.min(w*.19f,h*.32f);}
        brush.setShader(new RadialGradient(x,y,r*4,0xff831128,0xff09080d,Shader.TileMode.CLAMP));
        c.drawRect(b,brush);brush.setShader(null);
        if(right.isEmpty()){if(!left.isEmpty()&&left.length()<=5)badge(c,x,y,r,left,0xffc61631);return;}
        badge(c,x-r*1.15f,y,r,left,0xffd61b33);
        badge(c,x+r*1.15f,y,r,right,0xff2454a6);
        brush.setTextSize(r*.28f);c.drawText("v",x,y+r*.08f,brush);
    }
    void badge(Canvas c,float x,float y,float r,String text,int tone){
        brush.setShader(new LinearGradient(x-r,y-r,x+r,y+r,tone,0xff110e19,Shader.TileMode.CLAMP));
        c.drawCircle(x,y,r,brush);brush.setShader(null);
        brush.setStyle(Paint.Style.STROKE);brush.setStrokeWidth(r*.025f);brush.setColor(0x88ffffff);c.drawCircle(x,y,r,brush);
        brush.setStrokeWidth(r*.012f);brush.setColor(0x55ffffff);c.drawCircle(x,y,r*.86f,brush);
        brush.setStyle(Paint.Style.FILL);brush.setColor(Color.WHITE);brush.setTextAlign(Paint.Align.CENTER);
        brush.setTypeface(Typeface.DEFAULT_BOLD);brush.setTextSize(r*(text.length()>3?.42f:.64f));
        c.drawText(text,x,y-(brush.ascent()+brush.descent())*.5f,brush);
    }
    public void setAlpha(int a){}
    public void setColorFilter(ColorFilter f){}
    public int getOpacity(){return PixelFormat.OPAQUE;}
}
