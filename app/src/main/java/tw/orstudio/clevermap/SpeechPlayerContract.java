package tw.orstudio.clevermap;

import java.util.*;

/** A prepared speech wrapper must forward both playback and duration through one typed child. */
final class SpeechPlayerContract {
    static boolean retain(DexGraph.Ref method,int units,List<DexGraph.Ref> refs) {
        String signature=method.type();
        if(units<=0 || units>256 || !(signature.equals("()J") || signature.startsWith("(L")&&signature.endsWith(";)V")&&signature.indexOf(';')==signature.length()-3))return false;
        return refs.stream().anyMatch(f->f.kind()=='F'&&f.owner().equals(method.owner())&&(f.type().startsWith("L")||f.type().startsWith("[L"))
                && refs.stream().anyMatch(r->r.kind()=='M'&&(r.owner().equals(f.type())||f.type().startsWith("[L"))&&(r.name().equals(method.name())&&r.type().equals(signature)
                    || f.type().startsWith("[L")&&r.type().equals(signature)
                    || f.type().equals("Landroid/media/MediaPlayer;")&&(signature.equals("()J")&&r.name().equals("getDuration")&&r.type().equals("()I")
                        || !signature.equals("()J")&&r.name().equals("start")&&r.type().equals("()V")))));
    }
    static List<DexGraph.Ref> components(DexGraph graph,DexGraph.Ref play,DexGraph.Ref duration) {
        if(play==null||duration==null)return List.of();
        List<DexGraph.Ref> result=new ArrayList<>();
        for(var type:graph.types.values()) {
            if(!graph.subtype(type.name(),play.owner()))continue;
            var fields=type.fields().stream().filter(f->(f.flags()&8)==0&&f.ref().type().startsWith("[L")&&graph.subtype(f.ref().type().substring(1),play.owner())).collect(java.util.stream.Collectors.toList());
            if(fields.size()!=1)continue;
            var field=fields.get(0).ref();
            boolean starts=type.methods().stream().anyMatch(m->m.ref().name().equals(play.name())&&m.ref().type().equals(play.type())&&m.refs().contains(field)
                &&m.refs().stream().anyMatch(r->r.kind()=='M'&&r.type().equals(play.type())&&graph.subtype(r.owner(),play.owner())));
            boolean times=type.methods().stream().anyMatch(m->m.ref().name().equals(duration.name())&&m.ref().type().equals(duration.type())&&m.refs().contains(field)
                &&m.refs().stream().anyMatch(r->r.kind()=='M'&&r.name().equals(duration.name())&&r.type().equals(duration.type())&&graph.subtype(r.owner(),play.owner())));
            if(starts&&times)result.add(field);
        }
        return List.copyOf(result);
    }
    static List<DexGraph.Ref> players(DexGraph graph,DexGraph.Ref play,DexGraph.Ref duration) {
        if(play==null || duration==null)return List.of();
        List<DexGraph.Ref> result=new ArrayList<>();
        for(var type:graph.types.values()) {
            if(!graph.subtype(type.name(),play.owner()))continue;
            var fields=type.fields().stream().filter(f->(f.flags()&8)==0&&f.ref().type().equals("Landroid/media/MediaPlayer;")).collect(java.util.stream.Collectors.toList());
            if(fields.size()!=1)continue;
            var field=fields.get(0).ref();
            if(usesPlayer(type,field,play,"start","()V")&&usesPlayer(type,field,duration,"getDuration","()I"))result.add(field);
        }
        return List.copyOf(result);
    }
    private static boolean usesPlayer(DexGraph.Type type,DexGraph.Ref field,DexGraph.Ref method,String operation,String signature) {
        return type.methods().stream().anyMatch(m->m.ref().name().equals(method.name())&&m.ref().type().equals(method.type())&&m.refs().contains(field)
            &&m.refs().contains(new DexGraph.Ref('M',"Landroid/media/MediaPlayer;",operation,signature)));
    }
    static List<DexGraph.Ref> delegates(DexGraph graph,DexGraph.Ref play,DexGraph.Ref duration) {
        if(play==null || duration==null)return List.of();
        List<DexGraph.Ref> result=new ArrayList<>();
        for(var type:graph.types.values()) {
            if(!graph.subtype(type.name(),play.owner()))continue;
            var children=type.fields().stream().filter(f->(f.flags()&8)==0 && graph.subtype(f.ref().type(),play.owner())).collect(java.util.stream.Collectors.toList());
            if(children.size()!=1)continue;
            DexGraph.Ref child=children.get(0).ref();
            if(forwards(graph,type,child,play) && forwards(graph,type,child,duration))result.add(child);
        }
        return List.copyOf(result);
    }
    private static boolean forwards(DexGraph graph,DexGraph.Type type,DexGraph.Ref child,DexGraph.Ref method) {
        return type.methods().stream().anyMatch(m->m.ref().name().equals(method.name()) && m.ref().type().equals(method.type())
                && m.refs().contains(child) && m.refs().stream().anyMatch(r->r.kind()=='M' && r.name().equals(method.name())
                && r.type().equals(method.type()) && graph.subtype(r.owner(),method.owner())));
    }
}
