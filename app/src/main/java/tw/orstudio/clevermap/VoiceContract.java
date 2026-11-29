package tw.orstudio.clevermap;

import java.util.*;

/** Resolve the Locale provider actually consumed by the host network speech request. */
final class VoiceContract {
    record Configuration(DexGraph.Ref field,DexGraph.Ref locale) {}
    static Configuration find(DexGraph graph,String networkType) {
        var network=graph.types.get(networkType);
        if(network==null)return null;
        Set<Configuration> candidates=new HashSet<>();
        for(var method:network.methods())for(var ref:method.refs()) {
            if(ref.kind()!='M' || !ref.type().equals("()Ljava/util/Locale;"))continue;
            var getter=graph.declaration(ref);
            if(getter==null || (getter.flags()&(8|1024))!=0)continue;
            for(var field:network.fields())
                if((field.flags()&8)==0 && field.ref().type().equals(ref.owner()))
                    candidates.add(new Configuration(field.ref(),ref));
        }
        return candidates.size()==1?candidates.iterator().next():null;
    }
}
