import com.android.tools.smali.dexlib2.*;
import com.android.tools.smali.dexlib2.iface.*;
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction;
import java.io.File;
import java.util.*;

/** Verifies the delivered renderer has no old overlay/projection/frame-polling path. */
class VerifyNativePlaces {
    static int checks;
    static void require(boolean condition,String label) {
        if(!condition) throw new AssertionError(label);
        checks++;System.out.println("PASS "+label);
    }
    public static void main(String[] args) throws Exception {
        var container=DexFileFactory.loadDexContainer(new File(args[0]),Opcodes.getDefault());
        Map<String,ClassDef> classes=new HashMap<>();
        for(String entry:container.getDexEntryNames()) for(var cls:container.getEntry(entry).getDexFile().getClasses()) classes.put(cls.getType(),cls);
        require(!classes.containsKey("Ltw/orstudio/clevermap/MapMarkers;"),"Old overlay renderer absent");
        for(String name:List.of("NativePlaceHost","NativePlaceLayer","OwnedPlaces"))
            require(classes.containsKey("Ltw/orstudio/clevermap/"+name+";"),"Native place class "+name);
        List<String> refs=new ArrayList<>();
        for(var cls:classes.values()) if(cls.getType().startsWith("Ltw/orstudio/clevermap/NativePlace"))
            for(var method:cls.getMethods()) if(method.getImplementation()!=null)
                for(var insn:method.getImplementation().getInstructions()) if(insn instanceof ReferenceInstruction ref) refs.add(ref.getReference().toString());
        for(String forbidden:List.of("Landroid/view/ViewOverlay;","getOverlay()","Landroid/view/Choreographer;","postDelayed(","invalidateSelf()","Lbjwz;"))
            require(refs.stream().noneMatch(r->r.contains(forbidden)),"No renderer dependency on "+forbidden);
        require(refs.stream().anyMatch(r->r.contains("postOnAnimation(")),"Mutation batches yield through host View");
        System.out.println("PASS "+checks+" native renderer APK assertions");
        System.out.println("Static only; actual labels and cleanup need authorized phone verification.");
    }
}
