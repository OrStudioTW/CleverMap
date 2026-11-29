package tw.orstudio.clevermap;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class CarContractTest {
    private DexGraph.Member method(String owner,String name,String type,DexGraph.Ref...refs){return new DexGraph.Member(new DexGraph.Ref('M',owner,name,type),0,name,8,List.of(refs));}
    private DexGraph.Ref text(String value){return new DexGraph.Ref('S',"",value,"");}
    private DexGraph graph(boolean duplicateRoot,boolean connected,boolean activity) {
        var g=new DexGraph();String owner="Lcar;",base="Lwindow;";
        var root=new DexGraph.Ref('F',base,"root","Landroid/view/ViewGroup;");
        var remove=new DexGraph.Ref('M',"Landroid/view/ViewGroup;","removeAllViews","()V");
        var add=new DexGraph.Ref('M',"Landroid/view/ViewGroup;","addView","(Landroid/view/View;)V");
        var methods=new ArrayList<DexGraph.Member>();methods.add(method(base,"set","(Landroid/view/View;)V",root,remove,add));
        if(duplicateRoot)methods.add(method(base,"other","(Landroid/view/View;)V",new DexGraph.Ref('F',base,"otherRoot",root.type()),remove,add));
        g.add(new DexGraph.Type(base,activity?"Landroid/app/Activity;":"Landroid/content/ContextWrapper;",List.of(),0,List.of(),methods));
        g.add(new DexGraph.Type(owner,base,List.of(),0,List.of(),List.of(method(owner,"get","()Lcontroller;"),
                method(owner,"start","()V",text("GmmCarActivityDelegate.onStart() - start coreUi")),
                method(owner,"stop","()V",text("GmmCarActivity.onStop()")),method(owner,"destroy","()V",text("GmmCarActivity.onDestroy()")))));
        String service="Lcom/google/android/apps/gmm/car/GmmCarProjectionService;";
        g.add(new DexGraph.Type(service,"Landroid/app/Service;",List.of(),0,List.of(),List.of(method(service,"provider","()Ljava/lang/Class;",new DexGraph.Ref('T',connected?owner:"Lunrelated;","","")))));
        return g;
    }
    @Test public void rootsComeFromCarContentOwnershipNotPhoneActivity(){var c=CarContract.find(graph(false,true,false),"Lcontroller;");assertNotNull(c);assertEquals("Lwindow;",c.root().owner());assertEquals("get",c.controller().name());}
    @Test public void ambiguousRootFailsWithoutTouchingOriginalMap(){assertNull(CarContract.find(graph(true,true,false),"Lcontroller;"));}
    @Test public void unrelatedServiceOrControllerCannotGrantCarCapability(){assertNull(CarContract.find(graph(false,false,false),"Lcontroller;"));assertNull(CarContract.find(graph(false,true,false),"Lwrong;"));}
    @Test public void phoneActivityCannotBeMisidentifiedAsCarDelegate(){assertNull(CarContract.find(graph(false,true,true),"Lcontroller;"));}
}
