package tw.orstudio.clevermap;

import java.util.*;

/** R8 may move this setter to another owner. Resolve its state relations, never that owner's name. */
final class SpeedContract {
    static DexGraph.Ref find(DexGraph target,String state) {
        if(state==null)return null;
        var candidates=target.types.values().stream().flatMap(t->t.methods().stream())
                .filter(m->m.ref().type().equals("(F)V") && !m.hash().isEmpty())
                .filter(m->m.refs().stream().anyMatch(r->r.kind()=='F'&&r.owner().equals(state)&&r.type().equals("F")))
                .filter(m->m.refs().stream().anyMatch(r->r.kind()=='F'&&r.owner().equals(state)&&r.type().equals("I")))
                .filter(m->m.refs().stream().anyMatch(r->r.kind()=='M'&&(r.owner().equals(state)
                        || r.type().equals("()Ljava/lang/Boolean;") || r.type().equals("()Z"))))
                .filter(m->{var facts=target.scalars.get(m.ref().key());return facts!=null
                        && facts.literals().contains((long)Float.floatToIntBits(3.6f))
                        && facts.literals().contains((long)Float.floatToIntBits(2.2369363f))
                        && facts.writes().stream().anyMatch(r->r.owner().equals(state)&&r.type().equals("F"))
                        && facts.writes().stream().anyMatch(r->r.owner().equals(state)&&r.type().equals("I"));})
                .collect(java.util.stream.Collectors.toList());
        return candidates.size()==1?candidates.get(0).ref():null;
    }
    static DexGraph.Ref ownerField(DexGraph target,DexGraph.Ref setter,String state) {
        if(setter==null)return null;
        var candidates=target.declaration(setter).refs().stream().filter(r->r.kind()=='F' && r.owner().equals(setter.owner())
                && (r.type().equals(state)||r.type().equals("Ljava/lang/Object;"))).distinct().collect(java.util.stream.Collectors.toList());
        return candidates.size()==1?candidates.get(0):null;
    }
}
