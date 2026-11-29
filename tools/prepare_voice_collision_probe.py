"""Test-only replay of the last public-route native prompt during an owned reminder.

Not shipped: it changes neither product source nor real route guidance state.
"""
from pathlib import Path
import shutil
root=Path(__file__).resolve().parents[1]
out=root/'work/voice-collision-probe';out.mkdir(exist_ok=True)
for name in ['settings.gradle','build.gradle','gradle.properties','local.properties']:
    shutil.copy2(root/name,out/name)
shutil.copytree(root/'app/src',out/'app/src',dirs_exist_ok=True)
shutil.copytree(root/'work/maven',out/'work/maven',dirs_exist_ok=True)
shutil.copy2(root/'app/build.gradle',out/'app/build.gradle')
p=out/'app/build.gradle';s=p.read_text(encoding='utf-8').replace('versionCode 12','versionCode 13').replace("versionName '0.7.1-prototype'","versionName '0.7.1-collision-probe'");p.write_text(s,encoding='utf-8')
base=out/'app/src/main/java/tw/orstudio/clevermap'
p=base/'NativeAlertHost.java';s=p.read_text(encoding='utf-8');s=s.replace('Locale locale(Object service)', '''Object observingCallback(Object original,java.util.function.BiConsumer<String,String> listener) {
        return Proxy.newProxyInstance(callbackType.getClassLoader(),new Class<?>[]{callbackType},(proxy,method,args)->{
            if(method.getDeclaringClass()==Object.class)return Settings.objectMethod(proxy,method.getName(),args);
            if(method.equals(callbackStarted))listener.accept("STARTED",((Enum<?>)args[1]).name());
            else if(method.equals(callbackFinished))listener.accept(((Enum<?>)args[0]).name(),((Enum<?>)args[1]).name());
            if(original!=null)try{return method.invoke(original,args);}catch(InvocationTargetException e){throw e.getCause();}
            return null;
        });
    }
    Locale locale(Object service)''');p.write_text(s,encoding='utf-8')
p=base/'AlertEngine.java';s=p.read_text(encoding='utf-8').replace('private float speed() {','synchronized boolean ownsText(Object text){return submitted.containsKey(text);}\n    private float speed() {');s=s.replace('policy.consume(ticket.notice);started.add(ticket);','policy.consume(ticket.notice);started.add(ticket);module.replayNativeOnce();');s=s.replace('Ticket ticket=playback.ticket;Object job=playback.job.get();','Ticket ticket=playback.ticket;Object job=playback.job.get();module.exportOwnVoice(audio);');p.write_text(s,encoding='utf-8')
p=base/'ModuleEntry.java';s=p.read_text(encoding='utf-8').replace('private AlertEngine alerts;', '''private AlertEngine alerts;
    private NativeAlertHost probeHost;private Object probeService,probeText,probeCategory;
    private boolean replayed,voiceExported;private Context probeContext;''');s=s.replace('settings = new Settings(context, resources, host,','probeContext=context;settings = new Settings(context, resources, host,');s=s.replace('NativeAlertHost audio=new NativeAlertHost(host);','NativeAlertHost audio=new NativeAlertHost(host);probeHost=audio;')
s=s.replace('candidate.observeService(chain.getThisObject());return chain.proceed();','''candidate.observeService(chain.getThisObject());
                if(!candidate.ownsText(chain.getArg(0))) {
                    probeService=chain.getThisObject();probeText=chain.getArg(0);probeCategory=chain.getArg(1);
                    Object original=chain.getArg(3);
                    Object[] args=chain.getArgs().toArray();
                    args[3]=audio.observingCallback(original,(event,source)->android.util.Log.i("CleverMapVoiceReplay","NATIVE "+event+" audio="+source));
                    android.util.Log.i("CleverMapVoiceReplay","NATIVE submit");
                    return chain.proceed(args);
                }
                return chain.proceed();''')
s=s.replace('synchronized void mapEvent(String stage) {','''void replayNativeOnce() {
        if(replayed || probeText==null)return;replayed=true;
        Object service=probeService,text=probeText,category=probeCategory;
        new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(()->{
            try {android.util.Log.i("CleverMapVoiceReplay","CONTROLLED_PUBLIC_PROMPT_REPLAY");probeHost.submit.invoke(service,text,category,null,null);}
            catch(Exception e){android.util.Log.w("CleverMapVoiceReplay","Replay failed",e);}
        },1500);
    }
    void exportOwnVoice(Object audio) {
        if(voiceExported)return;
        try {
            java.util.Set<Object> seen=java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
            java.util.List<java.io.File> files=new java.util.ArrayList<>();
            collectVoiceFiles(audio,probeHost.stopAudio.getDeclaringClass(),seen,files,0);
            if(files.size()==1){java.nio.file.Files.copy(files.get(0).toPath(),new java.io.File(probeContext.getExternalFilesDir(null),"clevermap-owned-voice.audio").toPath(),java.nio.file.StandardCopyOption.REPLACE_EXISTING);voiceExported=true;android.util.Log.i("CleverMapVoiceReplay","OWN_PUBLIC_TEST_AUDIO_EXPORTED");}
        }catch(Exception e){android.util.Log.w("CleverMapVoiceReplay","Own audio export unavailable",e);}
    }
    private void collectVoiceFiles(Object audio,Class<?> audioType,java.util.Set<Object> seen,java.util.List<java.io.File> files,int depth)throws Exception {
        if(audio==null || depth>5 || !seen.add(audio))return;
        for(Class<?> c=audio.getClass();c!=null;c=c.getSuperclass())for(var f:c.getDeclaredFields()) {
            if(java.lang.reflect.Modifier.isStatic(f.getModifiers()))continue;
            if(f.getType()==java.io.File.class){f.setAccessible(true);Object value=f.get(audio);if(value instanceof java.io.File file && file.isFile() && !files.contains(file))files.add(file);}
            else if(audioType.isAssignableFrom(f.getType())){f.setAccessible(true);collectVoiceFiles(f.get(audio),audioType,seen,files,depth+1);}
            else if(java.lang.Iterable.class.isAssignableFrom(f.getType())){f.setAccessible(true);Object value=f.get(audio);if(value instanceof java.lang.Iterable<?> list)for(Object item:list)if(audioType.isInstance(item))collectVoiceFiles(item,audioType,seen,files,depth+1);}
        }
    }
    synchronized void mapEvent(String stage) {''')
p.write_text(s,encoding='utf-8')
print('Prepared collision probe: public native prompt replay and owned audio only.')
