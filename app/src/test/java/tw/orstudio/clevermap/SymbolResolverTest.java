package tw.orstudio.clevermap;

import org.junit.Test;
import java.util.*;
import static org.junit.Assert.*;

public class SymbolResolverTest {
    private static DexGraph.Member method(String owner,String name,String hash,int units,DexGraph.Ref... refs) {
        return new DexGraph.Member(new DexGraph.Ref('M',owner,name,"()V"),0,hash,units,List.of(refs));
    }
    private static DexGraph.Type type(String name,List<DexGraph.Member> fields,DexGraph.Member... methods) {
        return new DexGraph.Type(name,"Ljava/lang/Object;",List.of(),0,fields,List.of(methods));
    }
    private static DexGraph graph(DexGraph.Type... types){DexGraph g=new DexGraph();for(var t:types)g.add(t);return g;}
    private static SymbolResolver resolve(DexGraph a,DexGraph b){var r=new SymbolResolver(a,b);r.resolve();return r;}

    @Test public void arbitraryRenamingIgnoresOldNameDecoys() {
        var a=graph(type("Lold;",List.of(),method("Lold;","initialize","semantics",20)));
        var b=graph(type("Lbrandnew;",List.of(),method("Lbrandnew;","xyz","semantics",20)),type("Lold;",List.of(),method("Lold;","initialize","different",20)));
        var r=resolve(a,b);assertEquals("Lbrandnew;",r.types.get("Lold;"));assertEquals("xyz",r.member("Lold;","initialize","()V").name());
    }
    private DexGraph.Type enumType(String name,String hash) {
        return new DexGraph.Type(name,"Ljava/lang/Enum;",List.of(),0x4000,List.of(),List.of(method(name,"<clinit>",hash,20,new DexGraph.Ref('S',"","KILOMETERS",""),new DexGraph.Ref('S',"","MILES",""))));
    }
    @Test public void exactEnumValuesSurviveChangedBodyAndIgnoreNameDecoy() {
        var r=resolve(graph(enumType("Lold;","before")),graph(enumType("Lnew;","after"),type("Lold;",List.of(),method("Lold;","<clinit>","before",20))));
        assertEquals("Lnew;",r.types.get("Lold;"));
    }
    @Test public void duplicateEnumValueSetsStayUnresolved() {
        assertNull(resolve(graph(enumType("Lold;","before")),graph(enumType("Lone;","one"),enumType("Ltwo;","two"))).types.get("Lold;"));
    }
    @Test public void ambiguousBodiesDoNotUseNamesOrFirstCandidate() {
        var a=graph(type("Lold;",List.of(),method("Lold;","initialize","same",20)));
        var b=graph(type("Lold;",List.of(),method("Lold;","initialize","same",20)),type("Lother;",List.of(),method("Lother;","a","same",20)));
        var r=resolve(a,b);assertNull(r.types.get("Lold;"));assertNull(r.member("Lold;","initialize","()V"));
    }
    @Test public void originalGlobalDuplicateCannotBecomeAccidentalAnchor() {
        var a=graph(type("Lold;",List.of(),method("Lold;","a","same",-20)));
        var b=graph(type("Lnew;",List.of(),method("Lnew;","a","same",20)));
        assertTrue(resolve(a,b).types.isEmpty());
    }
    @Test public void requiredUtilityRoleWinsOverUnrelatedMergedMethods() {
        var required=new DexGraph.Member(new DexGraph.Ref('M',"Lold;","needed","()V"),0x10000000,"required",20,List.of());
        var a=graph(type("Lold;",List.of(),required,method("Lold;","unused","unused",20)));
        var b=graph(type("Lsplitone;",List.of(),method("Lsplitone;","x","required",20)),type("Lsplittwo;",List.of(),method("Lsplittwo;","y","unused",20)));
        assertEquals("Lsplitone;",resolve(a,b).types.get("Lold;"));
    }
    @Test public void missingMapCapabilityDoesNotRemoveSettingsRole() {
        var a=graph(type("Lsettings;",List.of(),method("Lsettings;","a","settings",20)),type("Lmap;",List.of(),method("Lmap;","a","map",20)));
        var b=graph(type("Lnewsettings;",List.of(),method("Lnewsettings;","z","settings",20)));
        var r=resolve(a,b);assertEquals("Lnewsettings;",r.types.get("Lsettings;"));assertNull(r.types.get("Lmap;"));
    }
    @Test public void protobufWireIdentityHandlesInsertedFieldsAndChangedPresence()throws Exception {
        var oldField=new DexGraph.Member(new DexGraph.Ref('F',"Lold;","priority","I"),0,"wire:11:4",7,List.of());
        var unrelated=new DexGraph.Member(new DexGraph.Ref('F',"Lnew;","priority","I"),0,"wire:12:4",7,List.of());
        var correct=new DexGraph.Member(new DexGraph.Ref('F',"Lnew;","renamed","I"),0,"wire:11:4",10,List.of());
        var a=graph(type("Lold;",List.of(oldField),method("Lold;","a","schema-role",20)));
        var b=graph(type("Lnew;",List.of(unrelated,correct),method("Lnew;","z","schema-role",20)));
        var r=resolve(a,b);assertEquals("renamed",r.member("Lold;","priority","I").name());
        assertEquals(1<<10,HostSymbols.from(a,b,r).presence("old","priority"));
    }
    @Test public void sameTypeFieldsStayUnresolvedWithoutEvidence() {
        var a=graph(type("Lold;",List.of(new DexGraph.Member(new DexGraph.Ref('F',"Lold;","a","Z"),0,"",0,List.of())),method("Lold;","a","role",20)));
        var b=graph(type("Lnew;",List.of(new DexGraph.Member(new DexGraph.Ref('F',"Lnew;","a","Z"),0,"",0,List.of()),new DexGraph.Member(new DexGraph.Ref('F',"Lnew;","b","Z"),0,"",0,List.of())),method("Lnew;","z","role",20)));
        assertNull(resolve(a,b).member("Lold;","a","Z"));
    }
    @Test public void conflictingEqualStrengthRolesFailClosed() {
        var a=graph(type("Lold;",List.of(),method("Lold;","a","one",20),method("Lold;","b","two",20)));
        var b=graph(type("Lnewone;",List.of(),method("Lnewone;","a","one",20)),type("Lnewtwo;",List.of(),method("Lnewtwo;","b","two",20)));
        assertNull(resolve(a,b).types.get("Lold;"));
    }
    @Test public void shortInitializerWithUniqueLongTraceIsInformative() {
        var trace=new DexGraph.Ref('S',"","NavDirectionsDividerWithDistanceLayout","");
        var a=graph(type("Lold;",List.of(),method("Lold;","<clinit>","trace",10,trace)));
        var b=graph(type("Lnew;",List.of(),method("Lnew;","<clinit>","trace",10,trace)));
        assertEquals("Lnew;",resolve(a,b).types.get("Lold;"));
    }
    @Test public void resourceNamesRemainStableWhenNumericIdsChange() {
        CodeDigest a=new CodeDigest(id->id==0x7f010001?"layout/route_step":null),b=new CodeDigest(id->id==0x7f050099?"layout/route_step":null);
        a.literal(0x7f010001);b.literal(0x7f050099);assertEquals(a.finish(),b.finish());
    }
}
