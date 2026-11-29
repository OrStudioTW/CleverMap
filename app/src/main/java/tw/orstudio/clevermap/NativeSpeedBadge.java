package tw.orstudio.clevermap;

import android.graphics.*;
import android.graphics.drawable.Drawable;

/** Paint only: the host speedometer's layout, visibility and touch target stay owned by Maps. */
final class NativeSpeedBadge extends Drawable {
    private static final int BLACK=Color.rgb(38,39,39),RED=Color.rgb(245,24,40);
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    private NavigationHudModel.BadgeBounds box;
    private String distance="",distanceUnit="",upper="—";
    private boolean over;
    private Drawable icon;
    private int alpha=255;

    void update(NavigationHudModel.BadgeBounds bounds,String distance,String distanceUnit,String upper,Drawable icon,boolean over) {
        if(bounds.equals(box) && this.distance.equals(distance) && this.distanceUnit.equals(distanceUnit)
                && this.upper.equals(upper) && this.icon==icon && this.over==over)return;
        box=bounds;this.distance=distance;this.distanceUnit=distanceUnit;this.upper=upper;this.icon=icon;this.over=over;
        setBounds((int)Math.floor(box.left()),(int)Math.floor(box.top()),(int)Math.ceil(box.right()),(int)Math.ceil(box.bottom()));
        invalidateSelf();
    }
    @Override public void draw(Canvas canvas) {
        if(box==null)return;
        int save=canvas.save();
        if(alpha<255)canvas.saveLayerAlpha(getBounds().left,getBounds().top,getBounds().right,getBounds().bottom,alpha);
        float d=box.diameter(),w=box.width(),cx=box.bottomCenterX(),cy=box.bottomCenterY(),upperY=box.upperCenterY();
        // Leave the entire native lower circle visible, including Maps' original text and unit.
        Path capsule=new Path();capsule.setFillType(Path.FillType.EVEN_ODD);
        capsule.addRoundRect(box.left(),box.top(),box.right(),box.bottom(),w/2,w/2,Path.Direction.CW);
        capsule.addCircle(cx,cy,d/2,Path.Direction.CW);
        paint.setStyle(Paint.Style.FILL);paint.setColor(BLACK);
        canvas.drawPath(capsule,paint);
        paint.setTypeface(Typeface.create("sans-serif",Typeface.BOLD));paint.setColor(Color.WHITE);
        text(canvas,distance,cx,box.distanceNumberY(),w*.38f,w*.76f);
        text(canvas,distanceUnit,cx,box.distanceUnitY(),w*.20f,w*.76f);
        if(icon!=null) {
            float half=box.iconSize()/2,iconY=box.iconCenterY();
            icon.setBounds(Math.round(cx-half),Math.round(iconY-half),Math.round(cx+half),Math.round(iconY+half));
            icon.draw(canvas);
        }
        // Both circles use the native diameter and the same warning-ring geometry.
        paint.setColor(Color.WHITE);canvas.drawCircle(cx,upperY,d/2,paint);
        paint.setStyle(Paint.Style.STROKE);paint.setColor(RED);paint.setStrokeWidth(d*.065f);
        canvas.drawCircle(cx,upperY,d*.46f,paint);paint.setStyle(Paint.Style.FILL);
        paint.setColor(BLACK);paint.setTypeface(Typeface.create("sans-serif",Typeface.BOLD));
        text(canvas,upper,cx,upperY,w*.30f,w*.60f);
        if(over) {
            paint.setStyle(Paint.Style.STROKE);paint.setColor(RED);paint.setStrokeWidth(d*.065f);
            canvas.drawCircle(cx,cy,d*.46f,paint);paint.setStyle(Paint.Style.FILL);
        }
        canvas.restoreToCount(save);
    }
    private void text(Canvas canvas,String value,float x,float y,float size,float width) {
        paint.setTextSize(size);float measured=paint.measureText(value);
        if(measured>width)paint.setTextSize(size*width/measured);
        paint.setTextAlign(Paint.Align.CENTER);var font=paint.getFontMetrics();
        canvas.drawText(value,x,y-(font.ascent+font.descent)/2,paint);
    }
    @Override public void setAlpha(int alpha){if(this.alpha!=alpha){this.alpha=alpha;invalidateSelf();}}
    @Override public void setColorFilter(ColorFilter filter){paint.setColorFilter(filter);invalidateSelf();}
    @Override public int getOpacity(){return PixelFormat.TRANSLUCENT;}
}
