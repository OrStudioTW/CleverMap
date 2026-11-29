package tw.orstudio.clevermap;
import java.io.*;
import java.util.*;
import com.android.tools.smali.dexlib2.*;
import com.android.tools.smali.dexlib2.iface.*;
import com.android.tools.smali.dexlib2.iface.instruction.*;
import com.android.tools.smali.dexlib2.iface.reference.*;

/** Independent DEX evidence, deliberately separate from decompiler text. */
class VerifyAegisEnforcement {
    static int checks;
    static void check(boolean value,String name){if(!value)throw new AssertionError(name);checks++;System.out.println("PASS "+name);}
    public static void main(String[] args)throws Exception {
        var dex=DexFileFactory.loadDexContainer(new File(args[0]),Opcodes.getDefault());Map<String,ClassDef> classes=new HashMap<>();
        for(String entry:dex.getDexEntryNames())for(var cls:dex.getEntry(entry).getDexFile().getClasses())classes.put(cls.getType(),cls);
        check(classes.get("Lkp4;")!=null,"provider record DEX");
        Set<String> annotation=new HashSet<>();
        for(var field:classes.get("Lkp4;").getFields())for(var note:field.getAnnotations())for(var element:note.getElements())annotation.add(field.getName()+":"+element.getValue());
        check(annotation.stream().anyMatch(v->v.startsWith("v:")&&v.contains("j")),"provider road polyline raw field j");
        var path=refs(classes,"Lhp4;","c");check(path.contains("Lcom/google/maps/android/PolyUtil;->isLocationOnPath"),"endpoint road-path validation");
        check(literals(classes,"Lhp4;","c").contains(Double.doubleToLongBits(20)),"20m endpoint path tolerance");
        var interval=refs(classes,"Lwl4;","r1");
        check(interval.contains("Lcom/google/maps/android/PolyUtil;->isLocationOnPath"),"interval runtime corridor validation");
        check(interval.contains("Ljava/lang/System;->currentTimeMillis"),"source interval uses wall-clock time (not adopted)");
        check(interval.contains("Lwl4;->O"),"periodic average voice dispatch");
        for(long millis:new long[]{30000,45000,60000})check(literals(classes,"Lwl4;","r1").contains(millis),"source average reminder period "+millis);
        var queue=refs(classes,"Lxi4;","f");check(queue.contains("Ljava/util/List;->clear")&&queue.contains("Ljava/util/List;->addAll"),"source starts replacement playback batch");
        var done=refs(classes,"Lxi4;","onCompletion");check(done.contains("Landroid/media/MediaPlayer;->release")&&done.contains("Lxi4;->a"),"completion releases current clip and advances batch");
        var tts=refs(classes,"Lmn4;","p");check(tts.contains("Landroid/speech/tts/TextToSpeech;->speak"),"source separate TTS path");
        check(refs(classes,"Lmn4;","h").contains("Landroid/speech/tts/TextToSpeech;->stop"),"source TTS cancellation path");
        check(refs(classes,"Lrm4;","k").contains("Ljava/lang/System;->currentTimeMillis"),"distance/overspeed reminder wall-clock throttle");
        System.out.println("PASS "+checks+" Aegis enforcement/interval/audio independent DEX checks");
    }
    static Set<String> refs(Map<String,ClassDef> classes,String type,String name) {
        Set<String> result=new HashSet<>();for(var method:classes.get(type).getMethods())if(method.getName().equals(name)&&method.getImplementation()!=null)
            for(var ins:method.getImplementation().getInstructions())if(ins instanceof ReferenceInstruction r&&r.getReference() instanceof MethodReference m)result.add(m.getDefiningClass()+"->"+m.getName());return result;
    }
    static Set<Long> literals(Map<String,ClassDef> classes,String type,String name) {
        Set<Long> result=new HashSet<>();for(var method:classes.get(type).getMethods())if(method.getName().equals(name)&&method.getImplementation()!=null)
            for(var ins:method.getImplementation().getInstructions())if(ins instanceof WideLiteralInstruction l)result.add(l.getWideLiteral());return result;
    }
}
