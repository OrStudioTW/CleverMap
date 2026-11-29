import com.android.tools.smali.dexlib2.DexFileFactory;
import com.android.tools.smali.dexlib2.Opcodes;
import com.android.tools.smali.dexlib2.iface.*;
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction;
import com.android.tools.smali.dexlib2.iface.instruction.NarrowLiteralInstruction;
import com.android.tools.smali.dexlib2.iface.reference.*;
import java.io.File;
import java.util.*;
import java.util.regex.Pattern;

/** Targeted, read-only inspection of installed Maps code; never reads user data. */
class InspectMaps {
    public static void main(String[] args) throws Exception {
        var dex = DexFileFactory.loadDexContainer(new File(args[0]), Opcodes.getDefault());
        Pattern query = Pattern.compile(args[2], Pattern.CASE_INSENSITIVE);
        for (String entry : dex.getDexEntryNames()) {
            for (var cls : dex.getEntry(entry).getDexFile().getClasses()) {
                if (args[1].equals("types")) {
                    if (query.matcher(cls.getType() + cls.getInterfaces().toString()).find()) {
                        System.out.println("CLASS " + cls.getType() + " EXTENDS " + cls.getSuperclass()
                                + " IMPLEMENTS " + cls.getInterfaces());
                        for (var field : cls.getFields()) System.out.println(" FIELD " + field);
                        for (var method : cls.getMethods()) System.out.println(" METHOD " + method);
                    }
                    continue;
                }
                if (args[1].equals("class")) {
                    if (!query.matcher(cls.getType()).find()) continue;
                    System.out.println("CLASS " + cls.getType() + " EXTENDS " + cls.getSuperclass());
                    for (var field : cls.getFields()) System.out.println(" FIELD " + field);
                    for (var method : cls.getMethods()) {
                        if (args.length > 3 && !method.getName().equals(args[3])) continue;
                        System.out.println(" METHOD " + method);
                        if (method.getImplementation() == null) continue;
                        for (var instruction : method.getImplementation().getInstructions()) {
                            if (instruction instanceof ReferenceInstruction ref) {
                                var target = ref.getReference();
                                if (target instanceof StringReference || target instanceof MethodReference)
                                    System.out.println("  " + target);
                            }
                        }
                    }
                } else {
                    for (var method : cls.getMethods()) {
                        if (method.getImplementation() == null) continue;
                        for (var instruction : method.getImplementation().getInstructions()) {
                            if (args[1].equals("literal") && instruction instanceof NarrowLiteralInstruction lit
                                    && lit.getNarrowLiteral() == Integer.decode(args[2])) {
                                System.out.println(method + " LITERAL " + args[2]);
                            } else if (args[1].equals("refs") && instruction instanceof ReferenceInstruction ref
                                    && query.matcher(ref.getReference().toString()).find()) {
                                System.out.println(method + " REF " + ref.getReference());
                            } else if (args[1].equals("strings") && instruction instanceof ReferenceInstruction ref
                                    && ref.getReference() instanceof StringReference str
                                    && query.matcher(str.getString()).find()) {
                                System.out.println(method + " STRING " + str.getString());
                            }
                        }
                    }
                }
            }
        }
    }
}
