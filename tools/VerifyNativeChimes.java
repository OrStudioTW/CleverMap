package tw.orstudio.clevermap;

import java.nio.file.*;
import java.io.*;
import java.util.*;
import java.util.zip.*;
import com.android.tools.smali.dexlib2.*;
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction;
import com.android.tools.smali.dexlib2.iface.reference.*;

/** Real-APK raw-audio path, separate from TTS and independent of version-specific R8 names. */
class VerifyNativeChimes {
    static int checks;
    static void check(boolean ok,String label){if(!ok)throw new IllegalStateException(label);checks++;}
    public static void main(String[] args)throws Exception {
        DexGraph template;
        try(var in=new GZIPInputStream(Files.newInputStream(Path.of(args[0],"app/src/main/assets/host-semantics.dat")))){template=DexGraph.read(in);}
        File apk=new File(args[1]);var target=DexReader.read(List.of(apk),null,ResourceNames.of(apk));
        var resolver=new SymbolResolver(template,target);resolver.resolve();
        String text=resolver.types.get("Lbncc;"),prepared=resolver.types.get("Lbnau;"),kind=resolver.types.get("Lbncb;");
        var raw=resolver.members.get("Lbncc;->iI");var promptKind=resolver.members.get("Lbncc;->dLbncb;");
        check(raw!=null && promptKind!=null,"production raw-id and kind lookups");
        var dex=DexFileFactory.loadDexContainer(apk,Opcodes.getDefault());String enumField=null;
        for(String entry:dex.getDexEntryNames())for(var type:dex.getEntry(entry).getDexFile().getClasses())if(type.getType().equals(kind))
            for(var method:type.getMethods())if(method.getName().equals("<clinit>")) {
                boolean seen=false;
                for(var ins:method.getImplementation().getInstructions())if(ins instanceof ReferenceInstruction ref) {
                    if(ref.getReference() instanceof StringReference s)seen=s.getString().equals("PREROLL_SOUND_ONLY");
                    else if(seen && ins.getOpcode().name().equals("SPUT_OBJECT") && ref.getReference() instanceof FieldReference f) {
                        enumField=f.getDefiningClass()+"->"+f.getName()+f.getType();break;
                    }
                }
            }
        check(enumField!=null,"independent PREROLL_SOUND_ONLY enum field");
        var providers=target.types.values().stream().flatMap(t->t.methods().stream())
                .filter(m->m.ref().type().equals("("+text+")"+prepared) && m.refs().contains(raw)).toList();
        check(providers.size()==1,"unique native raw-resource audio provider");
        var provider=target.types.get(providers.get(0).ref().owner());
        check(provider.interfaces().size()==1,"native audio provider interface");
        String providerInterface=provider.interfaces().get(0);
        String directEnum=enumField;
        var dispatchers=target.types.values().stream().flatMap(t->t.methods().stream())
                .filter(m->m.refs().stream().anyMatch(r->r.kind()=='F' && r.key().equals(directEnum)))
                .filter(m->m.refs().stream().anyMatch(r->r.kind()=='M' && r.owner().equals(providerInterface) && r.type().equals("("+text+")"+prepared))).toList();
        check(!dispatchers.isEmpty(),"sound-only dispatcher calls native raw provider");
        check(providers.get(0).refs().stream().anyMatch(r->r.kind()=='M' && r.type().startsWith("(Landroid/content/res/Resources;I") && r.type().endsWith(prepared)),"raw provider delegates to native resource audio factory");
        List<String> names=Files.readAllLines(apk.toPath().resolveSibling("resources-names.tsv"));
        String[] sounds={"da_navigation_chimes_pah_dee","da_navigation_chimes_pah_dum","da_traffic_report_ding_dong","da_traffic_report_too_loo","test_sound"};
        for(String sound:sounds)check(names.stream().anyMatch(n->n.endsWith("\traw/"+sound)),"native selectable resource "+sound);
        check(target.types.get(text).methods().stream().anyMatch(m->m.ref().name().equals("<init>") && m.refs().contains(raw) && m.refs().contains(promptKind)),"native constructor initializes both raw and kind fields");
        var accessors=target.types.values().stream().filter(t->target.subtype(t.name(),prepared))
                .flatMap(t->t.methods().stream()).filter(m->m.ref().type().equals("()Landroid/media/MediaPlayer;") && m.units()>0 && (m.flags()&(8|1024))==0).toList();
        check(accessors.size()==2,"semantic native MediaPlayer accessors");
        String factory=resolver.types.get("Lbmzh;");
        check(factory!=null && target.types.get(factory).methods().stream().anyMatch(m->m.ref().name().equals("<init>") && m.ref().type().equals("(Ljava/util/concurrent/Executor;)V")),"native resource factory executor constructor");
        check(resolver.members.containsKey("Lbnau;->f()Z"),"native synchronous prepare interface");
        var wrappers=target.types.values().stream().filter(t->target.subtype(t.name(),prepared))
                .filter(t->t.methods().stream().anyMatch(m->m.refs().stream().anyMatch(r->r.owner().equals("Landroid/media/MediaPlayer;") && r.name().equals("start")))).toList();
        check(!wrappers.isEmpty(),"native media play calls MediaPlayer.start");
        check(wrappers.stream().anyMatch(t->t.methods().stream().anyMatch(m->m.refs().stream().anyMatch(r->r.owner().equals("Landroid/media/MediaPlayer;") && r.name().equals("prepare")))),"native raw media lifecycle prepares its player");
        System.out.println("PASS "+checks+" native sound-only/resource/provider checks; provider="+providers.get(0).ref().key()+" dispatcher="+dispatchers.get(0).ref().key());
    }
}
