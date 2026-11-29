package tw.orstudio.clevermap;

import java.nio.file.*;
import java.util.*;
import java.util.zip.*;
import java.io.*;

/** Independent native state, units and measured cue-column prerequisites on real APKs. */
class VerifyNavigationHud {
    static int checks;
    static void check(boolean ok,String label){if(!ok)throw new IllegalStateException(label);checks++;}
    public static void main(String[] args)throws Exception {
        DexGraph template;
        try(var in=new GZIPInputStream(Files.newInputStream(Path.of(args[0],"app/src/main/assets/host-semantics.dat")))){template=DexGraph.read(in);}
        File apk=new File(args[1]);var target=DexReader.read(List.of(apk),null,ResourceNames.of(apk));
        var resolver=new SymbolResolver(template,target);resolver.resolve();
        DexGraph.Ref limit=resolver.members.get("Laibf;->lI"),unit=resolver.members.get("Laibf;->jLcizm;"),raw=resolver.members.get("Laibf;->nF");
        check(limit!=null && unit!=null && raw!=null,"current-road limit/units/raw fields");
        check(!limit.equals(raw),"road limit is independent of current speed");
        String state=resolver.types.get("Laibf;");
        var setters=target.types.values().stream().flatMap(t->t.methods().stream())
                .filter(m->m.ref().type().equals("(I"+unit.type()+")V"))
                .filter(m->m.refs().contains(limit) && m.refs().contains(unit)).toList();
        check(setters.size()==1,"unique road-limit and explicit-unit setter");
        var dex=com.android.tools.smali.dexlib2.DexFileFactory.loadDexContainer(apk,com.android.tools.smali.dexlib2.Opcodes.getDefault());
        Set<String> writes=new HashSet<>();
        for(String entry:dex.getDexEntryNames())for(var type:dex.getEntry(entry).getDexFile().getClasses())for(var method:type.getMethods()) {
            String key=method.getDefiningClass()+"->"+method.getName()+"("+String.join("",method.getParameterTypes())+")"+method.getReturnType();
            if(key.equals(setters.get(0).ref().key()))for(var instruction:method.getImplementation().getInstructions())
                if(instruction.getOpcode().name().startsWith("IPUT") && instruction instanceof com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction r)
                    writes.add(r.getReference().toString());
        }
        check(writes.contains(limit.owner()+"->"+limit.name()+":"+limit.type())
                && writes.contains(unit.owner()+"->"+unit.name()+":"+unit.type()),"independent road-limit and unit writes");
        var speed=SpeedContract.find(target,state);check(speed!=null,"raw speed setter");
        check(target.declaration(speed).refs().contains(unit),"raw/display speed uses same native units");
        var enumType=target.types.get(unit.type());
        check(enumType.methods().stream().flatMap(m->m.refs().stream()).anyMatch(r->r.kind()=='S' && r.name().equals("KILOMETERS")),"native kilometers enum");
        check(enumType.methods().stream().flatMap(m->m.refs().stream()).anyMatch(r->r.kind()=='S' && r.name().equals("MILES")),"native miles enum");
        String prefix="Lcom/google/android/libraries/geo/navcore/turncard/views/";
        check(target.subtype(prefix+"TurnCardStepCueTextView;","Landroid/widget/TextView;"),"native text ancestry");
        check(target.declaration(new DexGraph.Ref('M',prefix+"TurnCardStepCueTextView;","<init>","(Landroid/content/Context;)V"))!=null,"native text constructor");
        check(target.subtype(prefix+"TurnCardStepCueContainerLayout;","Landroid/widget/LinearLayout;"),"measured native column");
        var column=target.types.get(prefix+"TurnCardStepCueContainerLayout;");
        check(column.methods().stream().anyMatch(m->m.ref().name().equals("onMeasure")),"native measure override");
        check(target.types.get(prefix+"TurnCardStepContainerLayout;").methods().stream().anyMatch(m->m.ref().name().equals("getApparentHeight")),"native apparent height ownership");
        String names=Files.readString(apk.toPath().resolveSibling("resources-names.tsv"));
        for(String name:List.of("id/current_step_container","id/top_cue_text","id/speedometer"))check(names.contains("\t"+name+"\n")||names.contains("\t"+name+"\r\n"),"native resource "+name);
        System.out.println("PASS "+checks+" native HUD state/units/column/constructor/resource checks; limitSetter="+setters.get(0).ref().key());
    }
}
