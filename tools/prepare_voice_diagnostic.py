"""Build inputs for a temporary public-route diagnostic.

Never edits product sources. Original APK is saved before installation.
"""
from pathlib import Path
import shutil

root = Path(__file__).resolve().parents[1]
out = root / 'work/diagnostic-v071'
out.mkdir(exist_ok=True)
for name in ['settings.gradle', 'build.gradle', 'gradle.properties', 'local.properties']:
    shutil.copy2(root / name, out / name)
shutil.copytree(root / 'app/src', out / 'app/src', dirs_exist_ok=True)
shutil.copy2(root / 'app/build.gradle', out / 'app/build.gradle')
shutil.copytree(root / 'work/maven', out / 'work/maven', dirs_exist_ok=True)

def edit(name, old, new):
    path = out / name
    value = path.read_text(encoding='utf-8')
    assert old in value, (name, old[:80])
    path.write_text(value.replace(old, new), encoding='utf-8')

java = 'app/src/main/java/tw/orstudio/clevermap/'
edit('app/build.gradle', 'versionCode 9', 'versionCode 10')
edit('app/build.gradle', "versionName '0.7.0-prototype'", "versionName '0.7.0-diagnostic'")
edit(java+'AlertEngine.java', 'private boolean scheduled;', '''private boolean scheduled;
    private long diagAt;
    private void diag(String event) { android.util.Log.i("CleverMapDiag",event); }
''')
edit(java+'AlertEngine.java', 'Object target=service.get();', '''Object target=service.get();
        if(now-diagAt>=1000) {
            diagAt=now;
            try {diag("GATE active="+active()+" enabled="+settings.enabled()+" voice="+settings.alerts()
                +" hits="+snapshot.hits().size()+" notice="+(notice!=null)+" service="+(target!=null)
                +" flight="+(inFlight!=null)+" owned="+owned.size()+" idle="+(target!=null && (boolean)host.idle.invoke(target))
                +" progress="+Math.round(route.progress())+" projectedNext="+(route.firstStepDistance()-route.progress())
                +" nativeNext="+route.diagNativeNext+" speed="+speed()
                +" locale="+diagLocale
                +" remain="+(notice==null?-1:Math.round(notice.hit().fromStartMeters()-route.progress())));
            }catch(Exception e){diag("GATE_EXCEPTION "+e);}
        }''')
edit(java+'AlertEngine.java', 'Object text=host.text(message);', 'diag("OWN_SUBMIT stage="+notice.stage()); Object text=host.text(message);')
edit(java+'AlertEngine.java', 'private long diagAt;', 'private long diagAt; private String diagLocale="not-tested";')
edit(java+'AlertEngine.java', 'Locale locale=host.locale(target);', 'Locale locale=host.locale(target);diagLocale=String.valueOf(locale);diag("ACTUAL_LOCALE_GATE result="+diagLocale);')
edit(java+'NativeAlertHost.java', 'if(local==null || !localController.getDeclaringClass().isInstance(local))return null;', 'if(local==null || !localController.getDeclaringClass().isInstance(local)){android.util.Log.i("CleverMapDiag","LOCALE_SOURCE local="+(local==null?"null":local.getClass().getName()));return null;}')
edit(java+'NativeAlertHost.java', 'Object controller=localController.get(local);return controller==null?null:(Locale)language.invoke(controller);', 'Object controller=localController.get(local);Locale result=controller==null?null:(Locale)language.invoke(controller);android.util.Log.i("CleverMapDiag","LOCALE_SOURCE controller="+(controller!=null)+" language="+result);return result;')
edit(java+'AlertEngine.java', 'if(ticket==null) {', 'if(ticket==null) { diag("NATIVE_ADMISSION");')
edit(java+'AlertEngine.java', '|| !(boolean)host.idle.invoke(target))return false;', '|| !(boolean)host.idle.invoke(target)){diag("OWN_ADMISSION_REJECT age="+(now-ticket.createdAt)+" valid="+valid(ticket,now)+" sameMessage="+ticket.message.equals(latest));return false;}')
edit(java+'AlertEngine.java', 'policy.consume(ticket.notice);', 'diag("OWN_ADMISSION_ACCEPT"); policy.consume(ticket.notice);')
edit(java+'AlertEngine.java', 'if(valid)return true;', 'if(valid){diag("OWN_PLAY_ACCEPT age="+(now-ticket.createdAt));return true;} diag("OWN_PLAY_REJECT age="+(now-ticket.createdAt)+" moved="+Math.abs(remaining-ticket.remaining)+" sameMessage="+ticket.message.equals(latest));')
edit(java+'RouteEngine.java', 'private volatile double progress;', '''private volatile double progress;
    volatile double diagNativeNext=Double.NaN;
    private final Context diagContext;''')
edit(java+'RouteEngine.java', 'this.host = host; this.settings = settings; this.module = module;', 'this.host = host; this.settings = settings; this.module = module; this.diagContext=context;')
edit(java+'RouteEngine.java', 'double before = progress;', '''try { var f=guidance.getClass().getDeclaredField("i"); f.setAccessible(true);diagNativeNext=f.getDouble(guidance); }catch(Exception ignored){}
        double before = progress;''')
edit(java+'RouteEngine.java', 'geometry = index;', '''geometry = index;
                    // Export only the explicitly controlled, bounded public fixture near the published camera.
                    if(index.size()>1 && java.util.stream.IntStream.range(0,index.size()).allMatch(i -> {
                        var p=index.point(i);return p.latitude()>23.01 && p.latitude()<23.03 && p.longitude()>120.17 && p.longitude()<120.23;
                    })) try(var w=new java.io.PrintWriter(new java.io.File(diagContext.getExternalFilesDir(null),"clevermap-public-test-route.csv"))) {
                        for(int i=0;i<index.size();i++)w.println(index.point(i).latitude()+","+index.point(i).longitude());
                        android.util.Log.i("CleverMapDiag","PUBLIC_FIXTURE_EXPORTED vertices="+index.size()+" hits="+hits.size());
                    } catch(Exception e){android.util.Log.i("CleverMapDiag","EXPORT_FAILED "+e);}
''')
edit(java+'ModuleEntry.java', 'settings.enableAlerts();alerts=candidate;', '''handles.add(hook(android.media.MediaPlayer.class.getDeclaredMethod("start")).intercept(chain->{android.util.Log.i("CleverMapDiag","MEDIA_PLAYER_START");return chain.proceed();}));
            handles.add(hook(android.media.AudioTrack.class.getDeclaredMethod("play")).intercept(chain->{android.util.Log.i("CleverMapDiag","AUDIO_TRACK_PLAY");return chain.proceed();}));
            settings.enableAlerts();alerts=candidate;''')

(out/'settings.gradle').write_text((out/'settings.gradle').read_text(encoding='utf-8')+"\ninclude ':mock'\n",encoding='utf-8')
mock=out/'mock'
(mock/'src/main/java/tw/orstudio/clevermap/mock').mkdir(parents=True,exist_ok=True)
(mock/'build.gradle').write_text('''plugins { id 'com.android.application' }
android { namespace 'tw.orstudio.clevermap.mock'; compileSdk 36
defaultConfig { applicationId 'tw.orstudio.clevermap.mock'; minSdk 32; targetSdk 36; versionCode 1; versionName 'test-only' }
compileOptions { sourceCompatibility JavaVersion.VERSION_17; targetCompatibility JavaVersion.VERSION_17 }
}
''',encoding='utf-8')
(mock/'src/main/AndroidManifest.xml').write_text('''<manifest xmlns:android="http://schemas.android.com/apk/res/android">
<uses-permission android:name="android.permission.ACCESS_FINE_LOCATION"/>
<uses-permission android:name="android.permission.ACCESS_COARSE_LOCATION"/>
<application android:label="CleverMap temporary simulation" android:allowBackup="false"/>
<instrumentation android:name=".MockDrive" android:targetPackage="tw.orstudio.clevermap.mock" android:label="Public route simulation"/>
</manifest>''',encoding='utf-8')
(mock/'src/main/java/tw/orstudio/clevermap/mock/MockDrive.java').write_text('''package tw.orstudio.clevermap.mock;
import android.app.Instrumentation;
import android.os.*;
import android.location.*;
import android.content.Context;
import java.io.*;
import java.util.*;

/** Temporary test-only instrumentation; no launcher, no product feature. */
public final class MockDrive extends Instrumentation {
 private Bundle args;
 @Override public void onCreate(Bundle b){args=b;start();}
 @Override public void onStart(){
  LocationManager lm=(LocationManager)getTargetContext().getSystemService(Context.LOCATION_SERVICE);
  List<String> added=new ArrayList<>();Bundle result=new Bundle();
  try {
   for(String p:List.of("gps","network")) {
    lm.addTestProvider(p,false,false,false,false,true,true,true,1,1);
    added.add(p);lm.setTestProviderEnabled(p,true);
   }
   double lat=Double.parseDouble(args.getString("lat","23.01915"));
   double lon=Double.parseDouble(args.getString("lon","120.1875"));
   int duration=Integer.parseInt(args.getString("seconds","240"));
   float velocity=Float.parseFloat(args.getString("speed","0"));
   List<double[]> points=new ArrayList<>();
   String file=args.getString("file");
   if(file!=null)try(var r=new BufferedReader(new FileReader(file))){String line;while((line=r.readLine())!=null){String[] s=line.split(",");points.add(new double[]{Double.parseDouble(s[0]),Double.parseDouble(s[1])});}}
   double[] distances=new double[points.size()];
   for(int i=1;i<points.size();i++){float[] d=new float[1];Location.distanceBetween(points.get(i-1)[0],points.get(i-1)[1],points.get(i)[0],points.get(i)[1],d);distances[i]=distances[i-1]+d[0];}
   int segment=1;
   double offset=Double.parseDouble(args.getString("offset","0"));
   for(int i=0;i<duration;i++){
    float bearing=90;
    if(points.size()>1){double at=Math.min(distances[distances.length-1],offset+i*velocity);while(segment<points.size()-1 && distances[segment]<at)segment++;
      double f=(at-distances[segment-1])/Math.max(.01,distances[segment]-distances[segment-1]);
      var a=points.get(segment-1);var b=points.get(segment);lat=a[0]+f*(b[0]-a[0]);lon=a[1]+f*(b[1]-a[1]);
      Location la=new Location("gps");la.setLatitude(a[0]);la.setLongitude(a[1]);Location lb=new Location("gps");lb.setLatitude(b[0]);lb.setLongitude(b[1]);bearing=la.bearingTo(lb);
    }
    for(String p:added){Location l=new Location(p);l.setLatitude(lat);l.setLongitude(lon);l.setTime(System.currentTimeMillis());l.setElapsedRealtimeNanos(SystemClock.elapsedRealtimeNanos());l.setAccuracy(3);l.setSpeed(velocity);l.setSpeedAccuracyMetersPerSecond(.1f);l.setBearing(bearing);l.setBearingAccuracyDegrees(2);lm.setTestProviderLocation(p,l);}
    if(i%10==0)android.util.Log.i("CleverMapMock","tick="+i+" speed="+velocity+" route="+(points.size()>1));
    Thread.sleep(1000);
   }
   result.putString("result","completed");
  }catch(Throwable e){result.putString("error",e.toString());}
  finally {for(String p:added)try{lm.removeTestProvider(p);}catch(Exception ignored){}}
  finish(0,result);
 }
}
''',encoding='utf-8')
print('Temporary diagnostic and simulation inputs prepared:',out)
