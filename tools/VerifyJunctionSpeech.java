import java.io.*;
import java.util.*;
import com.android.tools.smali.dexlib2.*;
import com.android.tools.smali.dexlib2.iface.instruction.*;
import com.android.tools.smali.dexlib2.iface.reference.*;

/** Independently decode the shipped APK: classifier and shared stage formatter must be on runtime paths. */
class VerifyJunctionSpeech {
    static int checks;
    static void check(boolean ok,String name){if(!ok)throw new AssertionError(name);checks++;System.out.println("PASS "+name);}
    public static void main(String[] args)throws Exception {
        Map<String,Set<String>> calls=new HashMap<>(),strings=new HashMap<>();
        var dex=DexFileFactory.loadDexContainer(new File(args[0]),Opcodes.getDefault());
        for(String entry:dex.getDexEntryNames())for(var cls:dex.getEntry(entry).getDexFile().getClasses()) {
            if(!cls.getType().startsWith("Ltw/orstudio/clevermap/"))continue;
            for(var m:cls.getMethods())if(m.getImplementation()!=null) {
                String key=cls.getType()+"->"+m.getName();Set<String> c=calls.computeIfAbsent(key,k->new HashSet<>()),s=strings.computeIfAbsent(key,k->new HashSet<>());
                for(var ins:m.getImplementation().getInstructions())if(ins instanceof ReferenceInstruction r) {
                    if(r.getReference() instanceof MethodReference ref)c.add(ref.getDefiningClass()+"->"+ref.getName());
                    if(r.getReference() instanceof StringReference ref)s.add(ref.getString());
                }
            }
        }
        String p="Ltw/orstudio/clevermap/";
        check(calls.entrySet().stream().anyMatch(e->e.getKey().startsWith(p+"RouteEngine;")&&e.getValue().contains(p+"JunctionSpeech;->confirmed")),"native selected route invokes production junction classifier");
        check(calls.get(p+"AlertEngine;->prepareMixed").contains(p+"AlertMessage;->mixed"),"mixed preparation uses shared stage wording");
        check(calls.get(p+"AlertMessage;->mixed").contains(p+"AlertMessage;->staged"),"native mixed approach retains normal staged message");
        check(calls.get(p+"AlertMessage;->mixed").contains(p+"AlertMessage;->recovery"),"interrupted recovery remains compact");
        check(calls.get(p+"JunctionSpeech;->confirmed").contains(p+"RouteMatcher$Index;->match"),"classifier rechecks selected route and direction");
        check(strings.get(p+"AlertMessage;->junctionLabel").stream().anyMatch(s->s.contains("前方路口有")),"Chinese junction wording exists in shipped DEX");
        check(calls.get(p+"AlertEngine;->mixedValid").contains(p+"SpeechTiming;->fits"),"mixed distance rechecked after native guidance prefix");
        check(calls.get(p+"AlertMessage;->staged").contains(p+"AlertMessage;->stageLabel"),"second and third stages include their enforcement subtype");
        check(strings.get(p+"AlertMessage;->stageLabel").containsAll(Set.of("固定式","移動式測速提醒","經常出沒點")),"shipped stage subtype wording is explicit");
        System.out.println("PASS "+checks+" independent junction APK assertions");
    }
}
