"""Isolated public-navigation collision probe. Never included in production delivery."""
from pathlib import Path
import shutil
root=Path(__file__).resolve().parents[1];out=root/'work/alert-recovery/collision-probe'
assert not out.exists(),'preserve existing probe'
out.mkdir(parents=True)
for name in ['settings.gradle','build.gradle','gradle.properties','local.properties']:shutil.copy2(root/name,out/name)
shutil.copytree(root/'app/src',out/'app/src');shutil.copytree(root/'work/maven',out/'work/maven')
shutil.copy2(root/'app/build.gradle',out/'app/build.gradle')
p=out/'app/build.gradle';s=p.read_text(encoding='utf-8').replace('versionCode 26','versionCode 27').replace("'0.7.6-prototype'","'0.7.6-collision-probe'");p.write_text(s,encoding='utf-8')
base=out/'app/src/main/java/tw/orstudio/clevermap'
p=base/'AlertEngine.java';s=p.read_text(encoding='utf-8')
s=s.replace('synchronized void observeService(Object value)', 'synchronized boolean testOwns(Object text){return submitted.containsKey(text);}\n    synchronized void observeService(Object value)')
s=s.replace('policy.started(ticket.notice,route.progress());started.add(ticket);','policy.started(ticket.notice,route.progress());started.add(ticket);if(ticket.notice.hit().camera().kind()==RouteMatcher.Kind.SPEED && (ticket.notice.mode()==AlertPolicy.Mode.APPROACH || ticket.notice.mode()==AlertPolicy.Mode.RECOVERY))module.testInterrupt(ticket.notice.stage());')
p.write_text(s,encoding='utf-8')
p=base/'ModuleEntry.java';s=p.read_text(encoding='utf-8')
s=s.replace('private AlertEngine alerts;', '''private AlertEngine alerts;
    private NativeAlertHost testAudio;private Object testService,testText,testCategory;
    private final java.util.Set<Integer> testStages=new java.util.HashSet<>();''')
s=s.replace('NativeAlertHost audio=new NativeAlertHost(host);','NativeAlertHost audio=new NativeAlertHost(host);testAudio=audio;')
s=s.replace('candidate.observeService(chain.getThisObject());','''candidate.observeService(chain.getThisObject());
                if(!candidate.testOwns(chain.getArg(0))){testService=chain.getThisObject();testText=chain.getArg(0);testCategory=chain.getArg(1);}''')
s=s.replace('void voiceDebug(String event) {','''void testInterrupt(int stage) {
        if((stage!=0 && stage!=2) || testText==null || !testStages.add(stage))return;
        Object service=testService,text=testText,category=testCategory;
        new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(()->{
            try{voiceDebug("CONTROLLED_PUBLIC_PROMPT_REPLAY stage="+stage);testAudio.submit.invoke(service,text,category,null,null);}
            catch(Exception failure){report("Controlled public replay failed",failure);}
        },1000);
    }
    void voiceDebug(String event) {''')
p.write_text(s,encoding='utf-8')
print(out)
