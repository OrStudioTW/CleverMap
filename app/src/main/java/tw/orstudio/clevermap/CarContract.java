package tw.orstudio.clevermap;

import java.util.*;

/** Optional installed-code evidence for Maps' projected map; no version or R8-name table. */
final class CarContract {
    record Contract(DexGraph.Ref controller,DexGraph.Ref start,DexGraph.Ref stop,DexGraph.Ref destroy,
                    DexGraph.Ref content,DexGraph.Ref root) {}
    static boolean retain(DexGraph.Ref method,List<DexGraph.Ref> refs) {
        return method.owner().startsWith("Lcom/google/android/apps/gmm/car/") && method.type().equals("()Ljava/lang/Class;")
                || method.type().equals("(Landroid/view/View;)V") && removesAndAdds(refs);
    }
    private static boolean removesAndAdds(List<DexGraph.Ref> refs) {
        return refs.stream().anyMatch(r->r.kind()=='M'&&r.owner().equals("Landroid/view/ViewGroup;")&&r.name().equals("removeAllViews"))
                && refs.stream().anyMatch(r->r.kind()=='M'&&r.owner().equals("Landroid/view/ViewGroup;")&&r.name().equals("addView"));
    }
    static Contract find(DexGraph graph,String controllerType) {
        if(controllerType==null)return null;
        var owners=graph.types.values().stream().filter(t->trace(t,"GmmCarActivityDelegate.onStart() - start coreUi")!=null).collect(java.util.stream.Collectors.toList());
        if(owners.size()!=1)return null;
        var owner=owners.get(0);
        if(!graph.subtype(owner.name(),"Landroid/content/ContextWrapper;")||graph.subtype(owner.name(),"Landroid/app/Activity;"))return null;
        var service=graph.types.get("Lcom/google/android/apps/gmm/car/GmmCarProjectionService;");
        if(service==null||service.methods().stream().flatMap(m->m.refs().stream()).noneMatch(r->r.kind()=='T'&&graph.subtype(r.owner(),owner.name())))return null;
        var getters=owner.methods().stream().filter(m->(m.flags()&8)==0&&m.units()>0&&m.ref().type().equals("()"+controllerType)).collect(java.util.stream.Collectors.toList());
        var start=trace(owner,"GmmCarActivityDelegate.onStart() - start coreUi");
        var stop=trace(owner,"GmmCarActivity.onStop()");var destroy=trace(owner,"GmmCarActivity.onDestroy()");
        if(getters.size()!=1||start==null||stop==null||destroy==null)return null;
        var roots=new LinkedHashMap<DexGraph.Ref,DexGraph.Ref>();
        for(var type:graph.types.values())if(graph.subtype(owner.name(),type.name()))for(var method:type.methods()) {
            if(!method.ref().type().equals("(Landroid/view/View;)V")||!removesAndAdds(method.refs()))continue;
            var fields=method.refs().stream().filter(r->r.kind()=='F'&&r.type().equals("Landroid/view/ViewGroup;")&&graph.subtype(owner.name(),r.owner())).distinct().collect(java.util.stream.Collectors.toList());
            if(fields.size()==1)roots.put(method.ref(),fields.get(0));
        }
        if(roots.size()!=1)return null;
        var root=roots.entrySet().iterator().next();
        return new Contract(getters.get(0).ref(),start,stop,destroy,root.getKey(),root.getValue());
    }
    private static DexGraph.Ref trace(DexGraph.Type type,String text) {
        var values=type.methods().stream().filter(m->(m.flags()&8)==0&&m.ref().type().equals("()V")
                &&m.refs().stream().anyMatch(r->r.kind()=='S'&&r.name().equals(text))).collect(java.util.stream.Collectors.toList());
        return values.size()==1?values.get(0).ref():null;
    }
}
