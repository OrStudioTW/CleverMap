package tw.orstudio.clevermap;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;
import com.android.tools.smali.dexlib2.*;
import com.android.tools.smali.dexlib2.iface.instruction.*;
import com.android.tools.smali.dexlib2.iface.reference.*;

/** Independent installed-APK checks for native mode gating and Aegis timing evidence. */
class VerifySpeechModes {
    static int checks;
    static void check(boolean b,String message){if(!b)throw new IllegalStateException(message);checks++;}
    public static void main(String[] args)throws Exception {
        var dex=DexFileFactory.loadDexContainer(new File(args[0]),Opcodes.getDefault());
        if(args.length==1) {
            Map<String,Set<Long>> values=new HashMap<>();Set<String> speedMethods=new TreeSet<>();
            for(String entry:dex.getDexEntryNames())for(var cls:dex.getEntry(entry).getDexFile().getClasses()) {
                if(!Set.of("Lhm4;","Lwl4;").contains(cls.getType()))continue;
                for(var method:cls.getMethods())if(method.getImplementation()!=null) {
                    Set<Long> literals=new HashSet<>();Set<String> calls=new HashSet<>();
                    for(var ins:method.getImplementation().getInstructions()) {
                        if(ins instanceof WideLiteralInstruction l)literals.add(l.getWideLiteral());
                        if(ins instanceof ReferenceInstruction r && r.getReference() instanceof MethodReference m)calls.add(m.getDefiningClass()+"->"+m.getName());
                    }
                    if(cls.getType().equals("Lhm4;"))values.put(method.getName(),literals);
                    if(calls.contains("Landroid/location/Location;->getSpeed") && literals.contains((long)Float.floatToIntBits(3.6f)))speedMethods.add(method.getName());
                    if(cls.getType().equals("Lwl4;") && method.getName().equals("T"))check(literals.contains(Double.doubleToLongBits(6)),"Aegis time-to-point six-second short voice branch");
                }
            }
            check(!speedMethods.isEmpty(),"Aegis raw Location speed conversion actual DEX");
            for(float value:new float[]{20,70,150,9,10})check(values.get("h").contains((long)Float.floatToIntBits(value)),"Aegis adaptive lead literal "+value);
            check(values.get("h").contains(Double.doubleToLongBits(200)),"Aegis low speed floor200m");
            check(values.get("h").contains(Double.doubleToLongBits(1350)),"Aegis high speed cap1350m");
            check(values.get("i").contains((long)Float.floatToIntBits(3.2f)),"Aegis pass-distance speed divisor3.2");
            System.out.println("PASS "+checks+" Aegis actual DEX speed/timing checks; speedMethods="+speedMethods);return;
        }
        DexGraph template;
        try(var in=new GZIPInputStream(Files.newInputStream(Path.of(args[1],"app/src/main/assets/host-semantics.dat")))){template=DexGraph.read(in);}
        var graph=DexReader.read(List.of(new File(args[0])),null,ResourceNames.of(new File(args[0])));
        var resolver=new SymbolResolver(template,graph);resolver.resolve();var symbols=HostSymbols.from(template,graph,resolver);
        var requests=new ContractRequests(Path.of(args[1]));for(String ref:requests.members)check(resolver.members.containsKey(ref),"production reference "+ref);
        String mode=resolver.types.get("Lbnbf;");Set<String> strings=new HashSet<>();
        for(String entry:dex.getDexEntryNames())for(var cls:dex.getEntry(entry).getDexFile().getClasses())if(cls.getType().equals(mode))for(var m:cls.getMethods())if(m.getImplementation()!=null)for(var ins:m.getImplementation().getInstructions())
            if(ins instanceof ReferenceInstruction r && r.getReference() instanceof StringReference s)strings.add(s.getString());
        for(String value:List.of("UNMUTED","MINIMAL","MUTED"))check(strings.contains(value),"native sound state "+value);
        for(String key:List.of("Lbmzi;->c()Lbnbf;","Lbmzi;->n()V","Lbnao;->a(Lbncc;)Lbnau;","Lbnao;->d(Lbncc;Lbnaf;Lbmiy;Lbnbc;)V"))check(resolver.members.containsKey(key),"mode/prefetch native contract "+key);
        var suppression=graph.declaration(resolver.members.get("Lbmzi;->l(Lbnbc;)Z"));
        check(suppression!=null && suppression.refs().contains(resolver.members.get("Lbmzi;->c()Lbnbf;")),"actual native suppression uses effective sound mode, not stored choice");
        System.out.println("PASS "+checks+" speech mode native production/independent DEX checks");
    }
}
