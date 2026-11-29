package tw.orstudio.clevermap;

import java.io.*;
import java.lang.reflect.Field;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;

/** Verifies the production resolver/index against real, unmodified APKs and independent smali decoding. */
class VerifyCrossVersion {
    static int checks;
    static void require(boolean value,String label){if(!value)throw new IllegalStateException("FAIL "+label);checks++;}
    public static void main(String[] args)throws Exception {
        Path root=Path.of(args[0]);DexGraph template;
        try(var in=new GZIPInputStream(Files.newInputStream(root.resolve("app/src/main/assets/host-semantics.dat")))){template=DexGraph.read(in);}
        ContractRequests requests=new ContractRequests(root);long start=System.nanoTime();
        DexGraph target=DexReader.read(List.of(new File(args[1])),template.hashes.keySet(),ResourceNames.of(new File(args[1])));long parsed=System.nanoTime();
        SymbolResolver resolver=new SymbolResolver(template,target);resolver.resolve();long resolved=System.nanoTime();
        HostSymbols symbols=HostSymbols.from(template,target,resolver);
        Map<String,DexGraph.Ref> methodIndex=index(symbols,"methods"),fieldIndex=index(symbols,"fields");
        for(String type:requests.types){require(resolver.types.containsKey(type),"role "+type);require(target.types.containsKey(resolver.types.get(type)),"target role "+type);}
        List<String> mapping=new ArrayList<>();
        for(String key:requests.members) {
            DexGraph.Member original=template.types.values().stream().flatMap(t->java.util.stream.Stream.concat(t.methods().stream(),t.fields().stream())).filter(m->m.ref().key().equals(key)).findFirst().orElseThrow(()->new IllegalStateException("Missing source request "+key));
            var ref=resolver.members.get(key);require(ref!=null,"resolved "+key);
            var actual=target.declaration(ref);require(actual!=null,"actual declaration "+key);
            require(actual.ref().type().equals(resolver.translate(original.ref().type(),true)),"exact translated signature "+key);
            require(((original.flags()^actual.flags())&8)==0,"static/instance "+key);
            String lookup=resolver.types.get(original.ref().owner())+"|"+original.ref().name()+resolver.translate(original.ref().type(),false);
            var indexed=(ref.kind()=='M'?methodIndex:fieldIndex).get(lookup);
            require(ref.equals(indexed),"production lookup "+key);mapping.add(key+" => "+ref.key());
        }
        String guidedKey="Lblrq;->b(Lbmgp;Lblux;Lbluw;Z)Z";
        DexGraph.Ref guided=resolver.members.get(guidedKey);
        if(guided==null) {
            guided=GuidedContract.find(target,resolver.types.get("Lblrq;"),resolver.types.get("Lbmgp;"),
                    resolver.types.get("Lblux;"),resolver.types.get("Lbluw;"));
            require(guided!=null&&guided.equals(methodIndex.get("@guidedPublish")),"guided publication extension");
        } else require(guided.equals(methodIndex.get(resolver.types.get("Lblrq;")+"|b"+resolver.translate("(Lbmgp;Lblux;Lbluw;Z)Z",false))),"guided publication original");
        mapping.add(guidedKey+" => "+guided.key());
        var proxy=template.types.get("Lbmso;");
        for(String name:List.of("a","c","g","k","l","m","n","o","p")) {
            var method=proxy.methods().stream().filter(m->m.ref().name().equals(name)).findFirst().orElseThrow();
            require(resolver.members.containsKey(method.ref().key()),"native row proxy role "+name);
        }
        require(symbols.presence("chsi","c")==1&&symbols.presence("chsi","d")==2,"actual anchor presence");
        require(symbols.presence("chvz","e")==1&&symbols.presence("chvz","h")==8&&symbols.presence("chvz","l")==128,"actual point presence");
        String nativeSettings=resolver.types.get("Lawmv;");
        require(target.subtype(nativeSettings,resolver.types.get("Lawkc;")),"complete host settings ancestry");
        for(String role:List.of("Lawmv;","Lbhgs;","Lbhfu;"))constructor(target,resolver.types.get(role),"()V");
        for(String role:List.of("Landroidx/preference/Preference;","Landroidx/preference/SwitchPreferenceCompat;"))constructor(target,resolver.types.get(role),"(Landroid/content/Context;)V");
        constructor(target,resolver.types.get("Landroidx/preference/PreferenceCategory;"),"(Landroid/content/Context;Landroid/util/AttributeSet;)V");
        constructor(target,resolver.types.get("Lbhgu;"),resolver.translate("(Lbhgs;Lbhhr;Z)V",true));
        for(String name:List.of("Laodc;","Lbmsd;")) {
            var t=target.types.get(resolver.types.get(name));require(t.fields().stream().allMatch(f->(f.flags()&8)!=0),"special layout no skipped instance fields "+name);
            require(target.subtype(t.name(),resolver.types.get("Lbhgs;")),"special layout ancestry "+name);
        }
        if(args.length>2&&args[2].equals("--parity")) {
            DexGraph independent=DexlibGraph.read(new File(args[1]));
            for(String role:requests.types) {
                var actual=target.types.get(resolver.types.get(role));var decoded=independent.types.get(actual.name());
                require(actual.parent().equals(decoded.parent())&&new HashSet<>(actual.interfaces()).equals(new HashSet<>(decoded.interfaces())),"DEX hierarchy parity "+role);
                for(var method:actual.methods()) {
                    var other=independent.declaration(method.ref());require(other!=null&&method.hash().equals(other.hash()),"DEX body parity "+method.ref().key());
                    if(!method.refs().isEmpty()&&template.hashes.containsKey(method.hash()))require(method.refs().equals(other.refs()),"DEX reference parity "+method.ref().key());
                }
            }
        }
        System.out.println("PASS "+checks+" cross-version production/DEX assertions");
        System.out.println("Requested roles="+requests.types.size()+" members="+requests.members.size()+"; parseMs="+(parsed-start)/1000000+" resolveMs="+(resolved-parsed)/1000000);
        for(String line:mapping)System.out.println(line);
    }
    static void constructor(DexGraph graph,String owner,String signature) {
        var value=graph.declaration(new DexGraph.Ref('M',owner,"<init>",signature));
        require(value!=null&&(value.flags()&1)!=0,"public native constructor "+owner+signature);
    }
    @SuppressWarnings("unchecked") static Map<String,DexGraph.Ref> index(HostSymbols symbols,String name)throws Exception {Field f=HostSymbols.class.getDeclaredField(name);f.setAccessible(true);return (Map<String,DexGraph.Ref>)f.get(symbols);}
}
