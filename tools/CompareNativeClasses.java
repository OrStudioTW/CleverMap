import com.android.tools.smali.dexlib2.*;
import com.android.tools.smali.dexlib2.iface.*;
import com.android.tools.smali.dexlib2.iface.instruction.*;
import java.io.File;
import java.util.*;

/** Compare the unchanged native UI, updater and selection implementation after public-data classification changes. CameraData is intentionally excluded and verified separately. */
class CompareNativeClasses {
    static List<String> OWNERS = List.of("Settings", "CameraRepository", "RouteEngine", "NativeUi", "MapMarkers", "ModuleEntry", "Host", "MapHost", "EnforcementData", "RouteMatcher");
    public static void main(String[] args) throws Exception {
        if(args.length>2)OWNERS=List.of(args[2].split(","));
        var before = read(args[0]); var after = read(args[1]);
        for (String name : OWNERS) {
            String key = "Ltw/orstudio/clevermap/" + name + ";";
            if (!Objects.equals(before.get(key), after.get(key)) || !before.containsKey(key))
                throw new IllegalStateException("Changed tested data/settings class: " + name);
            System.out.println("PASS identical updater/settings bytecode: " + name);
        }
    }
    static Map<String,String> read(String path) throws Exception {
        var result = new TreeMap<String,String>();
        var dex = DexFileFactory.loadDexContainer(new File(path), Opcodes.getDefault());
        for (String entry : dex.getDexEntryNames()) for (ClassDef cls : dex.getEntry(entry).getDexFile().getClasses()) {
            if (OWNERS.stream().noneMatch(name -> cls.getType().equals("Ltw/orstudio/clevermap/" + name + ";"))) continue;
            StringBuilder text = new StringBuilder(cls.getType() + cls.getSuperclass() + cls.getInterfaces());
            for (Field f : cls.getFields()) text.append(f.toString()).append(f.getAccessFlags()).append(f.getInitialValue());
            for (Method m : cls.getMethods()) {
                text.append(m.toString()).append(m.getAccessFlags());
                if (m.getImplementation() == null) continue;
                text.append(m.getImplementation().getRegisterCount());
                for (Instruction i : m.getImplementation().getInstructions()) {
                    text.append(i.getOpcode().name());
                    if (i instanceof ReferenceInstruction ref) text.append(ref.getReference().toString());
                    for (String attribute : List.of("getRegisterA","getRegisterB","getRegisterC","getRegisterD","getRegisterE",
                            "getRegisterF","getRegisterG","getRegisterCount","getStartRegister","getCodeOffset","getNarrowLiteral","getWideLiteral")) {
                        try { text.append(attribute).append(i.getClass().getMethod(attribute).invoke(i)); }
                        catch (NoSuchMethodException ignored) { }
                    }
                }
                for (TryBlock<? extends ExceptionHandler> block : m.getImplementation().getTryBlocks()) {
                    text.append(block.getStartCodeAddress()).append(block.getCodeUnitCount());
                    for (ExceptionHandler h : block.getExceptionHandlers()) text.append(h.getExceptionType()).append(h.getHandlerCodeAddress());
                }
            }
            result.put(cls.getType(), text.toString());
        }
        return result;
    }
}
