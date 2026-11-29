"""Temporary fixed-phrase native Maps playback proof, isolated from route-alert policy."""
from pathlib import Path
import shutil,re
root=Path(__file__).resolve().parents[1]
out=root/'work/native-voice-probe'
out.mkdir(exist_ok=True)
for name in ['settings.gradle','build.gradle','gradle.properties','local.properties']:
    shutil.copy2(root/name,out/name)
shutil.copytree(root/'app/src',out/'app/src',dirs_exist_ok=True)
shutil.copy2(root/'app/build.gradle',out/'app/build.gradle')
shutil.copytree(root/'work/maven',out/'work/maven',dirs_exist_ok=True)
p=out/'app/build.gradle'
s=p.read_text(encoding='utf-8').replace('versionCode 9','versionCode 11').replace("versionName '0.7.0-prototype'","versionName '0.7.1-native-voice-probe'")
p.write_text(s,encoding='utf-8')
p=out/'app/src/main/java/tw/orstudio/clevermap/AlertEngine.java'
s=p.read_text(encoding='utf-8')
s=s.replace('private boolean scheduled;', 'private boolean scheduled; private Object probeText,probeCallback; private boolean probeRequested;')
s=s.replace('Object target=service.get();','''Object target=service.get();
        android.util.Log.i("CleverMapVoiceProbe","STATE active="+active()+" voice="+settings.alerts()+" hits="+snapshot.hits().size()+" service="+(target!=null));
        try {
            if(active() && target!=null && !probeRequested && (boolean)host.idle.invoke(target)) {
                Locale locale=host.locale(target);
                if(locale!=null) {
                    probeRequested=true;
                    String phrase=locale.getLanguage().equals("zh")?"這是 Google 地圖內建語音播報測試":"This is a Google Maps native voice test";
                    probeText=host.text(phrase);
                    android.util.Log.i("CleverMapVoiceProbe","SUBMIT locale="+locale.toLanguageTag());
                    host.submit(target,probeText,host.callback((event,audio)->android.util.Log.i("CleverMapVoiceProbe",event+" audio="+audio)));
                }
            }
        }catch(Exception e){android.util.Log.e("CleverMapVoiceProbe","FAILED",e);}
        // The probe deliberately does not run the camera policy or coordination changes.
        if(active()){main.postDelayed(tick,1000);scheduled=true;}
        if(target!=null)return;
''')
# Preserve serial admission, including a final native idle check.
s=s.replace('observeService(target);','''observeService(target);
        if(text==probeText) {
            probeText=null;
            probeCallback=host.jobCallback.get(job);
            boolean idle=(boolean)host.idle.invoke(target);
            android.util.Log.i("CleverMapVoiceProbe","ADMISSION idle="+idle);
            return idle;
        }''')
p.write_text(s,encoding='utf-8')
s=p.read_text(encoding='utf-8').replace('Playback playback=callbacks.get(callback);','if(callback==probeCallback){module.exportVoiceProbe(audio);probeCallback=null;} Playback playback=callbacks.get(callback);')
p.write_text(s,encoding='utf-8')
p=out/'app/src/main/java/tw/orstudio/clevermap/ModuleEntry.java'
s=p.read_text(encoding='utf-8').replace('settings.enableAlerts();alerts=candidate;','''handles.add(hook(android.media.MediaPlayer.class.getDeclaredMethod("start")).intercept(chain->{android.util.Log.i("CleverMapVoiceProbe","MEDIA_PLAYER_START");return chain.proceed();}));
            settings.enableAlerts();alerts=candidate;''')
s=s.replace('candidate.observeService(chain.getThisObject());return chain.proceed();','android.util.Log.i("CleverMapVoiceProbe","NATIVE_SUBMIT");candidate.observeService(chain.getThisObject());return chain.proceed();')
p.write_text(s,encoding='utf-8')
s=p.read_text(encoding='utf-8').replace('private AlertEngine alerts;','private AlertEngine alerts; private Context probeContext;')
s=s.replace('settings = new Settings(context, resources, host,', 'probeContext=context; settings = new Settings(context, resources, host,')
s=s.replace('synchronized void mapEvent(String stage) {','''void exportVoiceProbe(Object audio) {
        try {
            java.util.List<java.io.File> files=new java.util.ArrayList<>();
            for(Class<?> c=audio.getClass();c!=null;c=c.getSuperclass())for(var f:c.getDeclaredFields())
                if(f.getType()==java.io.File.class && !java.lang.reflect.Modifier.isStatic(f.getModifiers())) {f.setAccessible(true);Object v=f.get(audio);if(v instanceof java.io.File file && file.isFile())files.add(file);}
            if(files.size()==1){java.nio.file.Files.copy(files.get(0).toPath(),new java.io.File(probeContext.getExternalFilesDir(null),"clevermap-native-voice-test.audio").toPath(),java.nio.file.StandardCopyOption.REPLACE_EXISTING);android.util.Log.i("CleverMapVoiceProbe","OWN_TEST_AUDIO_EXPORTED");}
        }catch(Exception e){android.util.Log.w("CleverMapVoiceProbe","Own test audio export unavailable",e);}
    }
    synchronized void mapEvent(String stage) {''')
p.write_text(s,encoding='utf-8')
s=p.read_text(encoding='utf-8')
s=re.sub(r'\blog\(Log\.INFO,\s*"CleverMap",', 'android.util.Log.i("CleverMap",',s)
s=re.sub(r'\blog\(Log\.WARN,\s*"CleverMap",', 'android.util.Log.w("CleverMap",',s)
p.write_text(s,encoding='utf-8')
print('Prepared native fixed-phrase probe only; not a distributable product APK.')
