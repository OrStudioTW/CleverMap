package tw.orstudio.clevermap;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.regex.*;
import java.util.zip.*;

class GenerateHostSymbols {
    public static void main(String[] args)throws Exception {
        DexGraph source=DexReader.read(List.of(new File(args[0])),null,ResourceNames.of(new File(args[0])));ContractRequests requests=new ContractRequests(Path.of(args[1]));Set<String> names=requests.types;
        try(var files=Files.list(Path.of(args[1],"app/src/main/java/tw/orstudio/clevermap"))) {
            for(Path p:files.filter(p->p.toString().endsWith(".java")).toList()) {
                var matcher=Pattern.compile("\\bcls\\(\"([^\"]+)\"\\)").matcher(Files.readString(p));
                while(matcher.find())names.add("L"+matcher.group(1).replace('.','/')+";");
            }
        }
        names.add("Lawkc;"); // host-native settings ancestry, also verified after reflection resolution
        // Semantic support for an R8-movable speed setter, not a required owner role.
        names.add("Lred;");
        // Native road-line creation supplies connected evidence for tiny style/flag methods.
        names.addAll(List.of("Lblgl;","Lblhn;"));
        DexGraph template=new DexGraph();
        for(String name:names) {
            var t=source.types.get(name);if(t==null)throw new IllegalStateException("Missing source role "+name);
            List<DexGraph.Member> methods=t.methods().stream().map(m->new DexGraph.Member(m.ref(),
                    m.flags()|(requests.members.contains(m.ref().key())?0x10000000:0),m.hash(),
                    source.hashes.getOrDefault(m.hash(),List.of()).size()==1?m.units():-m.units(),m.refs())).toList();
            template.add(new DexGraph.Type(t.name(),t.parent(),t.interfaces(),t.flags(),t.fields(),methods));
        }
        var roadFactory=source.types.get("Ladsq;");
        var roadMethods=roadFactory.methods().stream().filter(m->m.ref().name().equals("u")&&m.ref().type().equals("(Lbjpp;I)Lbjxk;"))
                .map(m->new DexGraph.Member(m.ref(),m.flags()|0x10000000,m.hash(),source.hashes.getOrDefault(m.hash(),List.of()).size()==1?m.units():-m.units(),m.refs())).toList();
        if(roadMethods.size()!=1)throw new IllegalStateException("Native road factory evidence");
        template.add(new DexGraph.Type(roadFactory.name(),roadFactory.parent(),roadFactory.interfaces(),roadFactory.flags(),List.of(),roadMethods));
        Map<String,List<DexGraph.Member>> support=new HashMap<>();
        for(var t:List.copyOf(template.types.values()))for(var m:t.methods())if(requests.members.contains(m.ref().key()))for(var ref:m.refs()) {
            var owner=source.types.get(ref.owner());if(ref.kind()!='M'||owner==null||names.contains(ref.owner()))continue;
            for(var dependency:owner.methods())if(dependency.ref().equals(ref))support.computeIfAbsent(ref.owner(),k->new ArrayList<>()).add(dependency);
        }
        for(var entry:support.entrySet()) {
            var t=source.types.get(entry.getKey());var methods=entry.getValue().stream().distinct().map(m->new DexGraph.Member(m.ref(),m.flags(),m.hash(),
                    source.hashes.getOrDefault(m.hash(),List.of()).size()==1?m.units():-m.units(),m.refs())).toList();
            template.add(new DexGraph.Type(t.name(),t.parent(),t.interfaces(),t.flags(),t.fields(),methods));
        }
        Set<String> overrides=new HashSet<>();
        for(var t:List.copyOf(template.types.values()))for(var m:t.methods())if(requests.members.contains(m.ref().key())&&m.units()<0
                &&t.methods().stream().filter(v->v.hash().equals(m.hash())).count()>1)for(var ref:m.refs()) {
            if(ref.kind()!='M'||!ref.type().equals("()V"))continue;var declaration=source.declaration(ref);
            if(declaration==null||!declaration.hash().isEmpty()||DexGraph.stable(ref.owner()))continue;
            overrides.add(ref.owner());overrides.add(declaration.ref().owner());
            for(var candidate:source.types.values())if(source.subtype(candidate.name(),ref.owner()))for(var implementation:candidate.methods())
                if(implementation.ref().name().equals(ref.name())&&implementation.ref().type().equals(ref.type())&&!implementation.hash().isEmpty())overrides.add(candidate.name());
        }
        for(String name:overrides)if(!names.contains(name)) {
            var t=source.types.get(name);if(t==null)continue;
            var methods=t.methods().stream().map(m->new DexGraph.Member(m.ref(),m.flags(),m.hash(),source.hashes.getOrDefault(m.hash(),List.of()).size()==1?m.units():-m.units(),m.refs())).toList();
            template.add(new DexGraph.Type(t.name(),t.parent(),t.interfaces(),t.flags(),t.fields(),methods));
        }
        Path out=Path.of(args[2]);Files.createDirectories(out.getParent());
        try(var stream=new GZIPOutputStream(Files.newOutputStream(out))){DexGraph.write(template,stream);}
        System.out.println("Semantic roles "+template.types.size()+"; evidence bytes "+Files.size(out));
        if(args.length>3) {
            var target=DexReader.read(List.of(new File(args[3])),template.hashes.keySet(),ResourceNames.of(new File(args[3])));var resolver=new SymbolResolver(template,target);resolver.resolve();
            for(String name:names)System.out.println(name+" => "+resolver.types.get(name));
            for(String key:requests.members)if(!resolver.members.containsKey(key)) {
                System.out.println("MISSING "+key);
                var original=template.types.values().stream().flatMap(t->t.methods().stream()).filter(m->m.ref().key().equals(key)).findFirst().orElse(null);
                if(original!=null) {
                    System.out.println(" ORIGINAL "+original);
                    var actual=target.types.get(resolver.types.get(original.ref().owner()));
                    if(actual!=null)for(var m:actual.methods())if(DexGraph.shape(m.ref().type()).equals(DexGraph.shape(original.ref().type())))
                        System.out.println(" CANDIDATE "+m);
                    for(var r:original.refs())if(r.kind()=='M')System.out.println(" REF "+r+" => "+resolver.members.get(r.key()));
                }
            }
            for(String name:List.of("Lchsi;","Lchvz;")) {
                System.out.println("SCHEMA "+name);for(var f:template.types.get(name).fields())if(!f.hash().isEmpty())System.out.println(f.ref()+" "+f.hash()+" presence "+f.units());
                var t=target.types.get(resolver.types.get(name));if(t!=null)for(var f:t.fields())if(!f.hash().isEmpty())System.out.println(f.ref()+" "+f.hash()+" presence "+f.units());
            }
            System.out.println("Members "+resolver.members.size()+"; conflicts "+resolver.conflicts());
        }
    }
}
