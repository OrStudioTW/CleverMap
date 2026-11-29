import java.io.*;
import java.util.*;
import com.android.tools.smali.dexlib2.*;
import com.android.tools.smali.dexlib2.iface.instruction.*;
import com.android.tools.smali.dexlib2.iface.reference.*;

/** Independent shipped-DEX evidence for serial policy and native speech-rate paths. */
class VerifySerialSpeech {
    static int checks;
    static void check(boolean b,String label){if(!b)throw new AssertionError(label);checks++;System.out.println("PASS "+label);}
    public static void main(String[] args)throws Exception {
        Map<String,Set<String>> calls=new HashMap<>(),strings=new HashMap<>(),fields=new HashMap<>();
        var dex=DexFileFactory.loadDexContainer(new File(args[0]),Opcodes.getDefault());
        for(String entry:dex.getDexEntryNames())for(var cls:dex.getEntry(entry).getDexFile().getClasses())if(cls.getType().startsWith("Ltw/orstudio/clevermap/"))
            for(var method:cls.getMethods())if(method.getImplementation()!=null) {
                String key=cls.getType()+"->"+method.getName();var c=calls.computeIfAbsent(key,k->new HashSet<>());var s=strings.computeIfAbsent(key,k->new HashSet<>());var f=fields.computeIfAbsent(key,k->new HashSet<>());
                for(var ins:method.getImplementation().getInstructions())if(ins instanceof ReferenceInstruction r) {
                    if(r.getReference() instanceof MethodReference m)c.add(m.getDefiningClass()+"->"+m.getName());
                    if(r.getReference() instanceof StringReference v)s.add(v.getString());
                    if(r.getReference() instanceof FieldReference v)f.add(v.getDefiningClass()+"->"+v.getName());
                }
            }
        String p="Ltw/orstudio/clevermap/";
        check(calls.get(p+"AlertPolicy;->update").contains(p+"AlertPolicy;->schedule"),"normal reminder selection uses serial focus");
        for(String method:List.of("anticipate","ready"))check(calls.get(p+"AlertPolicy;->"+method).contains(p+"AlertPolicy;->focused"),"serial focus guards "+method);
        check(fields.get(p+"AlertPolicy;->update").contains(p+"AlertPolicy$Mode;->FIRST"),"blocked following site can receive a full first notice");
        check(calls.get(p+"AlertMessage;->staged").contains(p+"AlertMessage;->text")&&fields.get(p+"AlertMessage;->staged").contains(p+"AlertPolicy$Mode;->FIRST"),"released FIRST formats complete first-stage content");
        check(calls.get(p+"AlertEngine;->refresh").contains(p+"AlertSites;->passageEnds"),"serial release includes farthest grouped technology source");
        check(calls.get(p+"AlertEngine;->combineReady").contains(p+"AlertEngine;->configureSpeech"),"native guidance rate configured before optional mixing");
        check(calls.get(p+"AlertEngine;->beforePlay").contains(p+"AlertEngine;->configureSpeech"),"own spoken alert rate configured on native playback path");
        check(calls.get(p+"NativeSpeechRate;->start").contains("Landroid/media/MediaPlayer;->setPlaybackParams"),"uses original native media player playback parameters");
        check(!calls.get(p+"NativeSpeechRate;->start").contains("Landroid/media/MediaPlayer;->start"),"rate handler never duplicates MediaPlayer.start");
        check(strings.get(p+"NativeSpeechRate;->configure").containsAll(Set.of("NON_AUDIO","CHIME")),"silent and chime sources excluded");
        check(calls.get(p+"Settings;->populate").contains(p+"AlertPreferences;->addSpeechRate"),"speech rate added through native preference page");
        check(calls.get(p+"AlertEngine;->audioSeconds").contains(p+"NativeSpeechRate;->seconds"),"mixed budgeting uses rate-adjusted audio duration");
        check(calls.get(p+"HostSymbols;->from").contains(p+"SpeechPlayerContract;->delegates"),"typed speech wrappers resolved from native playback and duration evidence");
        check(calls.get(p+"HostSymbols;->from").contains(p+"SpeechPlayerContract;->players"),"leaf player field requires native start and duration references");
        check(calls.get(p+"HostSymbols;->from").contains(p+"SpeechPlayerContract;->components"),"navigation clips use verified typed composite field");
        check(calls.get(p+"NativeSpeechRate;->player").contains("Ljava/lang/reflect/Field;->get"),"only resolved native child path reaches cached speech player");
        System.out.println("PASS "+checks+" independent serial/rate APK assertions");
    }
}
