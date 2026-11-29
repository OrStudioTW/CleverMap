package tw.orstudio.clevermap;

import java.io.File;
import java.util.*;

/** Read-only investigation. Resolved symbols do not establish safe runtime integration. */
class InspectRouteEnhancements {
    public static void main(String[] args) throws Exception {
        DexGraph source = DexReader.read(List.of(new File(args[0])), null, ResourceNames.of(new File(args[0])));
        DexGraph template = new DexGraph();
        for (String role : List.of("red", "aibf", "arvf", "bmxs", "bmxk", "bmxr", "bncc", "bnbc", "bncb",
                "bnad", "bkmt", "bjxj", "bjwk", "bjwf", "bjwj", "blie", "blhv", "bpap", "bliz", "cags", "bkjl")) {
            DexGraph.Type type = source.types.get("L" + role + ";");
            if (type == null) throw new IllegalStateException("Missing source role " + role);
            List<DexGraph.Member> methods = type.methods().stream().map(m -> new DexGraph.Member(m.ref(), m.flags(), m.hash(),
                    source.hashes.getOrDefault(m.hash(), List.of()).size() == 1 ? m.units() : -m.units(), m.refs())).toList();
            template.add(new DexGraph.Type(type.name(), type.parent(), type.interfaces(), type.flags(), type.fields(), methods));
        }
        DexGraph target = DexReader.read(List.of(new File(args[1])), template.hashes.keySet(), ResourceNames.of(new File(args[1])));
        SymbolResolver resolver = new SymbolResolver(template, target);
        resolver.resolve();
        for (String role : template.types.keySet())
            System.out.println("ROLE " + role + " => " + resolver.types.getOrDefault(role, "UNRESOLVED"));
        for (String request : List.of("Larvf;->v(F)V", "Lbmxs;->C()Z", "Lbmxs;->k(Lbncc;Lbnbc;Lbnau;Lbnay;)Lcom/google/common/util/concurrent/ListenableFuture;",
                "Lbmxk;->call()Ljava/lang/Object;", "Lbmxs;->v(Ljava/lang/String;Lbnbc;Lbnay;)V",
                "Lbkmt;->ad(FFLbjwf;Ljava/util/concurrent/Executor;)V", "Lbliz;->d()Ljava/lang/Object;")) {
            DexGraph.Member original = source.types.values().stream().flatMap(t -> t.methods().stream())
                    .filter(m -> m.ref().key().equals(request)).findFirst().orElseThrow();
            DexGraph.Ref mapped = resolver.members.get(request);
            if (mapped == null) { System.out.println("UNRESOLVED " + request); continue; }
            DexGraph.Member actual = target.declaration(mapped);
            if (actual == null || !mapped.type().equals(resolver.translate(original.ref().type(), true)))
                throw new IllegalStateException("Invalid target signature " + request);
            System.out.println("METHOD " + request + " => " + mapped.key());
            for (DexGraph.Ref ref : actual.refs())
                if ((ref.kind() == 'S' && (ref.name().contains("not supported") || ref.name().contains("URI")))
                        || ref.kind() == 'F' || ref.kind() == 'M') System.out.println(" REF " + ref.key());
        }
        System.out.println("STATIC ONLY. No hooks, device, audio, clicks, interval or route mutation performed.");
    }
}
