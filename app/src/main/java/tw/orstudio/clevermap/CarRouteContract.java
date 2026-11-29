package tw.orstudio.clevermap;
import java.util.*;

/** Guided state actually consumed by the car navigation UI, independent of phone presentation. */
final class CarRouteContract {
    record Contract(DexGraph.Ref state,List<DexGraph.Ref> updates){}
    static Contract find(DexGraph graph,String stateType) {
        if(stateType==null)return null;
        var owners=graph.types.values().stream().filter(t->t.methods().stream().flatMap(m->m.refs().stream())
                .anyMatch(r->r.kind()=='S'&&r.name().equals("CarNavigationControllerContainer:"))).collect(java.util.stream.Collectors.toList());
        if(owners.size()!=1)return null;
        Map<DexGraph.Ref,List<DexGraph.Ref>> candidates=new LinkedHashMap<>();
        for(var method:owners.get(0).methods()) {
            String signature=method.ref().type();
            if((method.flags()&8)!=0||!signature.startsWith("(L")||!signature.endsWith(";)V")||signature.indexOf(';')!=signature.length()-3)continue;
            String wrapper=signature.substring(1,signature.length()-2);var type=graph.types.get(wrapper);if(type==null)continue;
            Set<String> strings=new HashSet<>();for(var m:type.methods())for(var r:m.refs())if(r.kind()=='S')strings.add(r.name());
            if(!strings.contains("navState")||!strings.contains("headerStep"))continue;
            var fields=type.fields().stream().filter(f->(f.flags()&8)==0&&f.ref().type().equals(stateType)).collect(java.util.stream.Collectors.toList());
            if(fields.size()!=1)continue;
            candidates.computeIfAbsent(fields.get(0).ref(),key->new ArrayList<>()).add(method.ref());
        }
        if(candidates.size()!=1)return null;
        var value=candidates.entrySet().iterator().next();
        return value.getValue().size()>4?null:new Contract(value.getKey(),List.copyOf(value.getValue()));
    }
}
