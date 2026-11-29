package tw.orstudio.clevermap;

import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class SpeechPlayerContractTest {
    private final DexGraph.Ref play=new DexGraph.Ref('M',"Laudio;","play","(Lcallback;)V"),duration=new DexGraph.Ref('M',"Laudio;","duration","()J");
    private DexGraph graph(boolean forwardDuration,boolean twoChildren,boolean staticChild,boolean array) {
        var g=new DexGraph();g.add(new DexGraph.Type("Laudio;","Ljava/lang/Object;",List.of(),1024,List.of(),List.of()));
        var child=new DexGraph.Ref('F',"Lwrapper;","child",array?"[Laudio;":"Laudio;");var fields=new ArrayList<DexGraph.Member>();
        fields.add(new DexGraph.Member(child,staticChild?8:0,"",0,List.of()));
        if(twoChildren)fields.add(new DexGraph.Member(new DexGraph.Ref('F',"Lwrapper;","other","Laudio;"),0,"",0,List.of()));
        g.add(new DexGraph.Type("Lwrapper;","Ljava/lang/Object;",List.of("Laudio;"),0,fields,List.of(
                new DexGraph.Member(new DexGraph.Ref('M',"Lwrapper;","play",play.type()),0,"play",6,List.of(child,play)),
                new DexGraph.Member(new DexGraph.Ref('M',"Lwrapper;","duration",duration.type()),0,"duration",5,forwardDuration?List.of(child,duration):List.of(child)))));
        return g;
    }
    @Test public void bothNativePlaybackAndDurationMustDelegateThroughTheSameTypedChild() {
        assertEquals(List.of(new DexGraph.Ref('F',"Lwrapper;","child","Laudio;")),SpeechPlayerContract.delegates(graph(true,false,false,false),play,duration));
        assertTrue(SpeechPlayerContract.delegates(graph(false,false,false,false),play,duration).isEmpty());
    }
    @Test public void ambiguousStaticAndCompositeChildrenAreNeverGuessed() {
        assertTrue(SpeechPlayerContract.delegates(graph(true,true,false,false),play,duration).isEmpty());
        assertTrue(SpeechPlayerContract.delegates(graph(true,false,true,false),play,duration).isEmpty());
        assertTrue(SpeechPlayerContract.delegates(graph(true,false,false,true),play,duration).isEmpty());
    }
    @Test public void missingNativeRolesLeaveSpeechAvailableAtOriginalRate() {
        assertTrue(SpeechPlayerContract.delegates(graph(true,false,false,false),null,duration).isEmpty());
        assertTrue(SpeechPlayerContract.delegates(graph(true,false,false,false),play,null).isEmpty());
    }
    @Test public void filteredDexKeepsOnlyBoundedTypedForwarderReferences() {
        var child=new DexGraph.Ref('F',"Lwrapper;","child","Laudio;");var wrapper=new DexGraph.Ref('M',"Lwrapper;",duration.name(),duration.type());
        assertTrue(SpeechPlayerContract.retain(wrapper,12,List.of(child,duration)));
        assertFalse(SpeechPlayerContract.retain(wrapper,257,List.of(child,duration)));
        assertFalse(SpeechPlayerContract.retain(wrapper,12,List.of(duration)));
        assertFalse(SpeechPlayerContract.retain(new DexGraph.Ref('M',"Lwrapper;","duration","()I"),12,List.of(child,duration)));
    }
    private DexGraph leaf(boolean durationUsesPlayer,boolean ambiguous) {
        var g=graph(true,false,false,false);var field=new DexGraph.Ref('F',"Lleaf;","player","Landroid/media/MediaPlayer;");
        var fields=new ArrayList<DexGraph.Member>();fields.add(new DexGraph.Member(field,0,"",0,List.of()));
        if(ambiguous)fields.add(new DexGraph.Member(new DexGraph.Ref('F',"Lleaf;","other",field.type()),0,"",0,List.of()));
        g.add(new DexGraph.Type("Lleaf;","Ljava/lang/Object;",List.of(play.owner()),0,fields,List.of(
            new DexGraph.Member(new DexGraph.Ref('M',"Lleaf;",play.name(),play.type()),0,"",20,List.of(field,new DexGraph.Ref('M',field.type(),"start","()V"))),
            new DexGraph.Member(new DexGraph.Ref('M',"Lleaf;",duration.name(),duration.type()),0,"",15,durationUsesPlayer?List.of(field,new DexGraph.Ref('M',field.type(),"getDuration","()I")):List.of(field)))));
        return g;
    }
    @Test public void leafPlayerRequiresUniqueFieldAndBothRealPlaybackOperations() {
        assertEquals(1,SpeechPlayerContract.players(leaf(true,false),play,duration).size());
        assertTrue(SpeechPlayerContract.players(leaf(false,false),play,duration).isEmpty());
        assertTrue(SpeechPlayerContract.players(leaf(true,true),play,duration).isEmpty());
        assertTrue(SpeechPlayerContract.players(leaf(true,false),null,duration).isEmpty());
    }
    @Test public void filteredDexRetainsRealLeafPlaybackAndDurationReferences() {
        var g=leaf(true,false);for(var method:g.types.get("Lleaf;").methods())assertTrue(SpeechPlayerContract.retain(method.ref(),method.units(),method.refs()));
    }
    @Test public void compositeOnlyFollowsUniqueTypedArrayWithPlaybackAndDurationEvidence() {
        assertEquals(1,SpeechPlayerContract.components(graph(true,false,false,true),play,duration).size());
        assertTrue(SpeechPlayerContract.components(graph(false,false,false,true),play,duration).isEmpty());
        assertTrue(SpeechPlayerContract.components(graph(true,false,true,true),play,duration).isEmpty());
        assertTrue(SpeechPlayerContract.components(graph(true,false,false,false),play,duration).isEmpty());
    }
}
