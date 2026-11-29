package tw.orstudio.clevermap;
import java.util.*;import org.junit.Test;import static org.junit.Assert.*;
public class CarRouteContractTest {
    private DexGraph.Member method(String owner,String name,String type,String...text){return new DexGraph.Member(new DexGraph.Ref('M',owner,name,type),0,name,8,Arrays.stream(text).map(s->new DexGraph.Ref('S',"",s,"")).collect(java.util.stream.Collectors.toList()));}
    private DexGraph graph(boolean duplicate,boolean header,boolean unrelated) {
        var g=new DexGraph();String car="Lcar;",wrapper="Lguided;";
        g.add(new DexGraph.Type(wrapper,"Ljava/lang/Object;",List.of(),0,List.of(new DexGraph.Member(new DexGraph.Ref('F',wrapper,"state",unrelated?"Lother;":"Lnav;"),0,"",0,List.of())),List.of(method(wrapper,"toString","()Ljava/lang/String;","navState",header?"headerStep":"preview"))));
        g.add(new DexGraph.Type(car,"Ljava/lang/Object;",List.of(),0,List.of(),List.of(method(car,"dump","()V","CarNavigationControllerContainer:"),method(car,"route","(Lguided;)V"),method(car,"step","(Lguided;)V"))));
        if(duplicate)g.add(new DexGraph.Type("LotherCar;","Ljava/lang/Object;",List.of(),0,List.of(),List.of(method("LotherCar;","dump","()V","CarNavigationControllerContainer:"))));return g;
    }
    @Test public void currentCarGuidanceIncludesRouteAndStepCallbacks(){var found=CarRouteContract.find(graph(false,true,false),"Lnav;");assertNotNull(found);assertEquals(2,found.updates().size());assertEquals("Lguided;",found.state().owner());}
    @Test public void previewOrUnrelatedPayloadCannotStartGuidance(){assertNull(CarRouteContract.find(graph(false,false,false),"Lnav;"));assertNull(CarRouteContract.find(graph(false,true,true),"Lnav;"));}
    @Test public void ambiguousCarOwnerFailsClosed(){assertNull(CarRouteContract.find(graph(true,true,false),"Lnav;"));}
    @Test public void missingStateRoleFailsClosed(){assertNull(CarRouteContract.find(graph(false,true,false),null));}
}
