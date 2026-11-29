package tw.orstudio.clevermap;

import android.content.res.Configuration;
import android.content.res.Resources;
import android.graphics.*;
import android.graphics.drawable.Drawable;

/** Shared by native map labels and Android renderer verification. World anchor stays at bitmap center. */
final class NativeMarkerBitmap {
    static Bitmap draw(Resources resources,OwnedPlaces.Place place,Drawable icon) {
        String label=place.label();String[] lines=label.isEmpty()?new String[0]:label.split("\n");
        float density=resources.getDisplayMetrics().density;
        boolean night=(resources.getConfiguration().uiMode&Configuration.UI_MODE_NIGHT_MASK)==Configuration.UI_MODE_NIGHT_YES;
        var colors=MarkerAppearance.palette(night,place.state());
        Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setTypeface(Typeface.DEFAULT_BOLD);paint.setTextSize(11*density*resources.getConfiguration().fontScale);
        paint.setTextAlign(Paint.Align.CENTER);Paint.FontMetrics font=paint.getFontMetrics();
        float radius=18*density,glyph=14*density,gap=2*density,stroke=2*density;
        float lineHeight=font.descent-font.ascent,badge=lines.length==0?0:lineHeight*lines.length+6*density;
        float textWidth=0;for(String line:lines)textWidth=Math.max(textWidth,paint.measureText(line));
        int width=(int)Math.ceil(Math.max(2*radius,textWidth+10*density)+4*density);
        int height=(int)Math.ceil(2*(radius+gap+badge+2*density));
        Bitmap bitmap=Bitmap.createBitmap(width,height,Bitmap.Config.ARGB_8888);
        bitmap.setDensity(resources.getDisplayMetrics().densityDpi);
        Canvas canvas=new Canvas(bitmap);float x=width/2f,y=height/2f;
        paint.setColor(colors.background());canvas.drawCircle(x,y,radius,paint);
        paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(stroke);paint.setColor(colors.outline());
        canvas.drawCircle(x,y,radius-stroke/2,paint);paint.setStyle(Paint.Style.FILL);
        icon.setBounds((int)(x-glyph),(int)(y-glyph),(int)(x+glyph),(int)(y+glyph));icon.draw(canvas);
        if(!label.isEmpty()) {
            // Keep the text above the icon and the original native world-center anchor.
            float half=textWidth/2+5*density,top=y-radius-gap-badge;
            paint.setColor(colors.background());canvas.drawRoundRect(x-half,top,x+half,top+badge,4*density,4*density,paint);
            paint.setStyle(Paint.Style.STROKE);paint.setColor(colors.outline());
            canvas.drawRoundRect(x-half+stroke/2,top+stroke/2,x+half-stroke/2,top+badge-stroke/2,3*density,3*density,paint);
            paint.setStyle(Paint.Style.FILL);paint.setColor(colors.foreground());
            for(int i=0;i<lines.length;i++)canvas.drawText(lines[i],x,top+3*density-font.ascent+i*lineHeight,paint);
        }
        return bitmap;
    }
}
