package tw.orstudio.clevermap;

import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class VoiceContractTest {
    private DexGraph graph(boolean ambiguous,boolean staticGetter,boolean referenced) {
        var graph=new DexGraph();
        var getter=new DexGraph.Ref('M',"LvoiceConfig;","language","()Ljava/util/Locale;");
        graph.add(new DexGraph.Type("LvoiceConfig;","Ljava/lang/Object;",List.of(),0,List.of(),
                List.of(new DexGraph.Member(getter,staticGetter?8:0,"getter",2,List.of()))));
        var fields=new ArrayList<DexGraph.Member>();
        fields.add(new DexGraph.Member(new DexGraph.Ref('F',"Lnetwork;","config","LvoiceConfig;"),0,"",0,List.of()));
        if(ambiguous)fields.add(new DexGraph.Member(new DexGraph.Ref('F',"Lnetwork;","other","LvoiceConfig;"),0,"",0,List.of()));
        graph.add(new DexGraph.Type("Lnetwork;","Ljava/lang/Object;",List.of(),0,fields,
                List.of(new DexGraph.Member(new DexGraph.Ref('M',"Lnetwork;","request","()V"),8,"request",4,referenced?List.of(getter):List.of()))));
        return graph;
    }
    @Test public void networkRequestLocaleDoesNotRequireLocalTts() {
        var found=VoiceContract.find(graph(false,false,true),"Lnetwork;");
        assertNotNull(found);assertEquals("config",found.field().name());
        assertEquals("LvoiceConfig;",found.locale().owner());
    }
    @Test public void ambiguousConfigurationsFailClosed() {assertNull(VoiceContract.find(graph(true,false,true),"Lnetwork;"));}
    @Test public void unrelatedOrStaticLocaleGettersAreNotAccepted() {
        assertNull(VoiceContract.find(graph(false,false,false),"Lnetwork;"));
        assertNull(VoiceContract.find(graph(false,true,true),"Lnetwork;"));
        assertNull(VoiceContract.find(graph(false,false,true),"Lmissing;"));
    }
}
