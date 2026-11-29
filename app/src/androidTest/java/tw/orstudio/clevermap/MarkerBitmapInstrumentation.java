package tw.orstudio.clevermap;

import android.app.Instrumentation;
import android.os.Bundle;
import android.content.res.*;
import android.graphics.*;
import java.io.*;
import java.util.*;
import org.json.*;

/** Uses the installed production renderer. No UI, location or network fixtures enter the APK. */
public final class MarkerBitmapInstrumentation extends Instrumentation {
    private boolean heightOnly;
    @Override public void onCreate(Bundle args){super.onCreate(args);heightOnly=args!=null&&"true".equals(args.getString("heightOnly"));start();}
    @Override public void onStart() {
        if(heightOnly){Bundle result=HeightMetadataInstrumentation.verify(getTargetContext());finish("PASS".equals(result.getString("result"))?0:1,result);return;}
        Bundle result=new Bundle();
        try {
            File out=new File(getTargetContext().getFilesDir(),"marker-render-proof");if(!out.mkdirs()&&!out.isDirectory())throw new IOException("Output unavailable");
            JSONArray entries=new JSONArray();int checks=0;
            for(boolean night:new boolean[]{false,true}) {
                Resources original=getTargetContext().getResources();Configuration config=new Configuration(original.getConfiguration());
                config.uiMode=(config.uiMode&~Configuration.UI_MODE_NIGHT_MASK)|(night?Configuration.UI_MODE_NIGHT_YES:Configuration.UI_MODE_NIGHT_NO);
                Resources resources=new Resources(original.getAssets(),original.getDisplayMetrics(),config);
                for(var kind:NavigationHudModel.EnforcementIcon.values())for(var state:AlertPolicy.SpeedState.values()) {
                    int id=switch(kind) {
                        case FIXED,TECHNOLOGY->R.drawable.map_festerblitzer;case FREQUENT->R.drawable.map_mobilerblitzer;
                        case SECTION->R.drawable.map_sectioncontrol;case DISTANCE->R.drawable.map_enforcement_distance;
                        case RED_LIGHT->R.drawable.map_enforcement_red_light;case LEFT_TURN->R.drawable.map_enforcement_left_turn;
                        case PARKING->R.drawable.map_enforcement_parking;case NOISE->R.drawable.map_enforcement_noise;case VIDEO->R.drawable.map_enforcement_video;
                    };
                    var place=new OwnedPlaces.Place("fixture",new RouteMatcher.Point(25,121),kind==NavigationHudModel.EnforcementIcon.FIXED?"50\n慢車道":"科技執法",kind,state);
                    Bitmap bitmap=NativeMarkerBitmap.draw(resources,place,resources.getDrawable(id,null));
                    var palette=MarkerAppearance.palette(night,state);float d=resources.getDisplayMetrics().density;int cx=bitmap.getWidth()/2,cy=bitmap.getHeight()/2;
                    require(bitmap.getPixel(0,0)==Color.TRANSPARENT,"Corners must remain transparent");checks++;
                    require(bitmap.getPixel(cx+Math.round(15*d),cy)==palette.background(),"Opaque circle padding");checks++;
                    require(bitmap.getPixel(cx+Math.round(17*d),cy)==palette.outline(),"Circle border");checks++;
                    // A solid outline must exist above the circle as well, in the text panel.
                    int textOutline=0,glyph=0,red=0;
                    for(int y=0;y<bitmap.getHeight();y++)for(int x=0;x<bitmap.getWidth();x++) {
                        int pixel=bitmap.getPixel(x,y);
                        if(y<cy-Math.ceil(20*d)&&pixel==palette.outline())textOutline++;
                        if(Math.abs(x-cx)<14*d&&Math.abs(y-cy)<14*d&&pixel==palette.foreground())glyph++;
                        if(Math.abs(x-cx)<14*d&&Math.abs(y-cy)<14*d&&Color.red(pixel)>150&&Color.green(pixel)<110&&Color.blue(pixel)<130&&Color.alpha(pixel)>200)red++;
                    }
                    require(textOutline>10*d,"Text panel outline");checks++;
                    require(glyph>0,"Theme foreground glyph remains visible");checks++;
                    if(kind==NavigationHudModel.EnforcementIcon.RED_LIGHT||kind==NavigationHudModel.EnforcementIcon.DISTANCE||kind==NavigationHudModel.EnforcementIcon.VIDEO){require(red>0,"Original red detail retained");checks++;}
                    String name=(night?"night":"day")+"-"+kind.name().toLowerCase(Locale.ROOT)+"-"+state.name().toLowerCase(Locale.ROOT)+".png";
                    try(OutputStream stream=new FileOutputStream(new File(out,name))){require(bitmap.compress(Bitmap.CompressFormat.PNG,100,stream),"PNG write");}
                    entries.put(new JSONObject().put("file",name).put("width",bitmap.getWidth()).put("height",bitmap.getHeight()).put("circleCenterX",bitmap.getWidth()/2.0).put("circleCenterY",bitmap.getHeight()/2.0).put("density",d).put("night",night).put("state",state.name()).put("icon",kind.name()).put("outline",String.format("%08x",palette.outline())).put("background",String.format("%08x",palette.background())));
                    bitmap.recycle();
                }
            }
            JSONObject parking=new JSONObject();
            for(boolean night:new boolean[]{false,true}) {
                Resources original=getTargetContext().getResources();Configuration config=new Configuration(original.getConfiguration());
                config.uiMode=(config.uiMode&~Configuration.UI_MODE_NIGHT_MASK)|(night?Configuration.UI_MODE_NIGHT_YES:Configuration.UI_MODE_NIGHT_NO);
                Resources resources=new Resources(original.getAssets(),original.getDisplayMetrics(),config);
                Bitmap glyph=Bitmap.createBitmap(200,200,Bitmap.Config.ARGB_8888);Canvas canvas=new Canvas(glyph);
                var icon=resources.getDrawable(R.drawable.map_enforcement_parking,null);icon.setBounds(0,0,200,200);icon.draw(canvas);
                int outside=outsideRed(glyph);require(outside==0,"Parking slash must remain inside the prohibition circle");checks++;
                String name="parking-containment-"+(night?"night":"day")+".png";
                try(OutputStream stream=new FileOutputStream(new File(out,name))){glyph.compress(Bitmap.CompressFormat.PNG,100,stream);}
                parking.put(night?"night":"day",outside);glyph.recycle();
            }
            Bitmap rejected=Bitmap.createBitmap(200,200,Bitmap.Config.ARGB_8888);Canvas bad=new Canvas(rejected);Paint red=new Paint(Paint.ANTI_ALIAS_FLAG);red.setColor(Color.RED);
            Path oldSlash=new Path();oldSlash.moveTo(52,24);oldSlash.lineTo(161,135);oldSlash.lineTo(152,144);oldSlash.lineTo(43,33);oldSlash.close();bad.drawPath(oldSlash,red);
            int oldOutside=outsideRed(rejected);require(oldOutside>0,"Original slash regression fixture must fail containment");checks++;rejected.recycle();
            for(long interval:new long[]{500,250}) {
                var request=LocationSampling.request(interval,15000);
                require(request.getIntervalMillis()==interval,"Actual Android request interval");checks++;
                require(request.getQuality()==android.location.LocationRequest.QUALITY_HIGH_ACCURACY,"Actual Android high accuracy request");checks++;
                require(request.getMinUpdateIntervalMillis()==250,"Min delivery interval");checks++;
                require(request.getMinUpdateDistanceMeters()==0,"No movement filter");checks++;
                require(request.getMaxUpdateDelayMillis()==0,"No batching request");checks++;
                require(request.getDurationMillis()==15000,"Bounded platform lease");checks++;
            }
            var source=new android.location.Location("gps");source.setElapsedRealtimeNanos(1000000000);source.setAccuracy(3);
            var metadata=LocationSampling.metadata(source,1001000000);require(metadata!=null&&metadata.stampNanos()==1000000000&&metadata.accuracyMeters()==3,"Original fix time and accuracy");checks++;
            source.setProvider("network");require(LocationSampling.metadata(source,1001000000)==null,"Network callback cannot inflate GPS cadence");checks++;
            JSONObject audit=new JSONObject().put("entries",entries).put("checks",checks).put("productionRenderer",true).put("actualAndroidCanvas",true).put("mapScreenshot",false)
                    .put("parkingOutsidePixels",parking).put("rejectedOldSlashOutsidePixels",oldOutside).put("platformRequestsChecked",true);
            try(Writer writer=new OutputStreamWriter(new FileOutputStream(new File(out,"audit.json")),java.nio.charset.StandardCharsets.UTF_8)){writer.write(audit.toString(2));}
            result.putString("result","PASS");result.putInt("renders",entries.length());result.putInt("checks",checks);finish(0,result);
        } catch(Throwable error){result.putString("error",error.toString());finish(1,result);}
    }
    private static void require(boolean condition,String reason){if(!condition)throw new AssertionError(reason);}
    private static int outsideRed(Bitmap image) {
        int count=0;
        for(int y=0;y<200;y++)for(int x=0;x<200;x++) {
            int c=image.getPixel(x,y);
            if(Color.alpha(c)>=128&&Color.red(c)>180&&Color.green(c)<90&&Color.blue(c)<90&&Math.hypot(x+.5-102,y+.5-83)>74.75)count++;
        }
        return count;
    }
}
