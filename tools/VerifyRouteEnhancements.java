package tw.orstudio.clevermap;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;
import com.android.tools.smali.dexlib2.*;
import com.android.tools.smali.dexlib2.iface.Method;
import com.android.tools.smali.dexlib2.iface.instruction.*;
import com.android.tools.smali.dexlib2.iface.reference.FieldReference;

/** Production metadata plus independent DEX checks. Does not replace phone/audio acceptance. */
class VerifyRouteEnhancements {
    private static int checks;
    private static void check(boolean value,String label){if(!value)throw new IllegalStateException("FAIL "+label);checks++;System.out.println("PASS "+label);}
    public static void main(String[] args)throws Exception {
        DexGraph template;
        try(var in=new GZIPInputStream(Files.newInputStream(Path.of(args[0],"app/src/main/assets/host-semantics.dat")))){template=DexGraph.read(in);}
        var target=DexReader.read(List.of(new File(args[1])),template.hashes.keySet(),ResourceNames.of(new File(args[1])));
        var resolver=new SymbolResolver(template,target);resolver.resolve();
        HostSymbols symbols=HostSymbols.from(template,target,resolver);
        var field=HostSymbols.class.getDeclaredField("methods");field.setAccessible(true);
        @SuppressWarnings("unchecked") var indexed=(Map<String,DexGraph.Ref>)field.get(symbols);
        DexGraph.Ref speed=indexed.get("@nativeSpeed");check(speed!=null,"production speed setter structurally resolved");
        String state=resolver.types.get("Laibf;");
        check(SpeedContract.ownerField(target,speed,state)!=null,"unique state owner field referenced by actual setter");
        var dex=DexFileFactory.loadDexContainer(new File(args[1]),Opcodes.getDefault());
        Map<String,Method> methods=new HashMap<>();
        for(String entry:dex.getDexEntryNames())for(var cls:dex.getEntry(entry).getDexFile().getClasses())for(var m:cls.getMethods())
            methods.put(m.getDefiningClass()+"->"+m.getName()+"("+String.join("",m.getParameterTypes())+")"+m.getReturnType(),m);
        Method raw=methods.get(speed.key());Set<Long> literals=new HashSet<>();Set<String> writes=new HashSet<>();
        for(var instruction:raw.getImplementation().getInstructions()) {
            if(instruction instanceof WideLiteralInstruction literal)literals.add(literal.getWideLiteral());
            if(instruction.getOpcode().name().startsWith("IPUT") && instruction instanceof ReferenceInstruction ref && ref.getReference() instanceof FieldReference f)
                writes.add(f.getDefiningClass()+"|"+f.getType());
        }
        check(literals.contains((long)Float.floatToIntBits(3.6f))&&literals.contains((long)Float.floatToIntBits(2.2369363f)),"independent speed unit conversions");
        check(writes.contains(state+"|F")&&writes.contains(state+"|I"),"independent raw/display speed writes");
        String text=resolver.types.get("Lbncc;");
        String signature=resolver.translate("(Lbncb;Lyda;Ljava/lang/String;Ljava/lang/String;Lybl;Lcnaq;ILcboo;Lcjdp;Lbjpd;Z)V",true);
        check(target.types.get(text).methods().stream().anyMatch(m->m.ref().name().equals("<init>")&&m.ref().type().equals(signature)),"actual native speech constructor");
        check(target.types.get("Landroidx/preference/ListPreference;").methods().stream().anyMatch(m->m.ref().name().equals("<init>")&&m.ref().type().equals("(Landroid/content/Context;)V")),"actual native ListPreference constructor");
        String call=resolver.types.get("Lbmxk;");String serial=resolver.types.get("Lbmxs;");
        var admission=target.types.get(call).methods().stream().filter(m->m.ref().name().equals("call")).findFirst().orElseThrow();
        var idle=resolver.members.get("Lbmxs;->C()Z");
        var idleFields=target.declaration(idle).refs().stream().filter(r->r.kind()=='F'&&r.owner().equals(serial)).distinct().toList();
        Set<DexGraph.Ref> admissionFields=new HashSet<>();
        for(var instruction:methods.get(admission.ref().key()).getImplementation().getInstructions())
            if(instruction instanceof ReferenceInstruction ref && ref.getReference() instanceof FieldReference f)
                admissionFields.add(new DexGraph.Ref('F',f.getDefiningClass(),f.getName(),f.getType()));
        check(idleFields.size()==2&&admissionFields.containsAll(idleFields),"independent admission and idle observe same native current/pending slots");
        var cancelled=resolver.members.get("Lbnad;->d()V");check(cancelled!=null,"normal native owned-job cancellation resolved");
        var plays=indexed.entrySet().stream().filter(e->e.getKey().startsWith("@nativePlay:")).map(Map.Entry::getValue).toList();
        check(!plays.isEmpty(),"production native audio play implementations resolved");
        for(var implementation:plays)check(methods.containsKey(implementation.key()) && target.subtype(implementation.owner(),resolver.types.get("Lbnau;")),"independent native audio override "+implementation.key());
        String getter=resolver.translate("()Lbkhy;",true);
        check(target.types.get(resolver.types.get("Lblhv;")).methods().stream().anyMatch(m->m.ref().type().equals(getter)),"labeler renderer native object accessor");
        check(target.subtype(resolver.types.get("Lbkhy;"),resolver.types.get("Lbkgv;")),"label object implements native callback owner");
        var ambiguous=new DexGraph();
        var candidate=target.declaration(speed);
        ambiguous.scalars.put(candidate.ref().key(),target.scalars.get(candidate.ref().key()));
        ambiguous.scalars.put("Lexample;->duplicate(F)V",target.scalars.get(candidate.ref().key()));
        ambiguous.add(new DexGraph.Type("Lexample;","Ljava/lang/Object;",List.of(),0,List.of(),List.of(candidate,
                new DexGraph.Member(new DexGraph.Ref('M',"Lexample;","duplicate","(F)V"),candidate.flags(),candidate.hash(),candidate.units(),candidate.refs()))));
        check(SpeedContract.find(ambiguous,state)==null,"ambiguous speed roles fail closed");
        System.out.println("PASS "+checks+" route enhancement native assertions; static only");
        System.out.println("Native speed "+speed.key());
    }
}
