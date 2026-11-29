package tw.orstudio.clevermap;

import org.junit.Test;
import static org.junit.Assert.*;
import java.util.*;

public class OwnedPlacesTest {
    private static OwnedPlaces.Place place(String id,String label) {
        return new OwnedPlaces.Place(id,new RouteMatcher.Point(23,120),label,NavigationHudModel.EnforcementIcon.FIXED);
    }
    private static class Backend implements OwnedPlaces.Backend<Integer> {
        int next;
        final Set<Integer> live=new HashSet<>();
        final List<String> events=new ArrayList<>();
        @Override public Integer create(OwnedPlaces.Place place) {
            events.add("create:"+place.id()+":"+place.label());live.add(++next);return next;
        }
        @Override public void release(Integer handle) {
            assertTrue("Only owned handles may be released",live.remove(handle));events.add("release:"+handle);
        }
    }
    private static void drain(OwnedPlaces<?> set) throws Exception { while(set.pending()) set.drainOne(); }
    @Test public void identicalUpdatesAndMapMovementDoNotRecreateHandles() throws Exception {
        Backend backend=new Backend();var set=new OwnedPlaces<>(backend);
        var points=List.of(place("a","60"),place("b","科技"));set.desired(points);drain(set);
        for(int i=0;i<1000;i++) { set.desired(List.copyOf(points));drain(set); }
        assertEquals(2,backend.next);assertEquals(2,backend.events.size());
    }
    @Test public void replacementsReleaseOnlyChangedHandlesBeforeCreatingNewOnes() throws Exception {
        Backend backend=new Backend();var set=new OwnedPlaces<>(backend);
        set.desired(List.of(place("a","60"),place("b","科技")));drain(set);backend.events.clear();
        set.desired(List.of(place("a","50"),place("b","科技")));drain(set);
        assertEquals(List.of("release:1","create:a:50"),backend.events);assertEquals(2,set.size());
    }
    @Test public void changingRouteDuringBatchesCancelsUncreatedOldPoints() throws Exception {
        Backend backend=new Backend();var set=new OwnedPlaces<>(backend);
        set.desired(List.of(place("old-a","60"),place("old-b","60")));set.drainOne();
        set.desired(List.of(place("new","科技")));drain(set);
        assertEquals(List.of("create:old-a:60","release:1","create:new:科技"),backend.events);
        assertEquals(1,set.size());
    }
    @Test public void detachAndNewControllerHaveIndependentOwnership() throws Exception {
        Backend backend=new Backend();var old=new OwnedPlaces<>(backend);
        old.desired(List.of(place("a","60")));drain(old);old.clear();assertTrue(backend.live.isEmpty());
        var next=new OwnedPlaces<>(backend);next.desired(List.of(place("a","60")));drain(next);
        old.clear();assertEquals(Set.of(2),backend.live);next.clear();assertTrue(backend.live.isEmpty());
    }
    @Test public void disablingDuringBatchesCancelsAllRemainingAdditions() throws Exception {
        Backend backend=new Backend();var set=new OwnedPlaces<>(backend);
        List<OwnedPlaces.Place> many=new ArrayList<>();for(int i=0;i<10000;i++)many.add(place("p"+i,"60"));
        set.desired(many);for(int i=0;i<16;i++)set.drainOne();
        assertEquals(16,set.size());assertTrue(set.pending());set.desired(List.of());drain(set);
        assertEquals(16,backend.next);assertTrue(backend.live.isEmpty());assertFalse(set.pending());
    }
    @Test public void fullRouteIsEventuallyAppliedWithoutAnArbitraryMarkerLimit() throws Exception {
        Backend backend=new Backend();var set=new OwnedPlaces<>(backend);
        List<OwnedPlaces.Place> many=new ArrayList<>();for(int i=0;i<10000;i++)many.add(place("p"+i,"60"));
        set.desired(many);drain(set);assertEquals(10000,set.size());set.clear();assertTrue(backend.live.isEmpty());
    }
    @Test public void failedReleaseRetainsOwnershipAndStillCleansOtherHandles() throws Exception {
        Backend backend=new Backend() {
            boolean fail=true;
            @Override public void release(Integer handle) {
                if(handle==1 && fail) { fail=false;throw new IllegalStateException("test-only failure"); }
                super.release(handle);
            }
        };
        var set=new OwnedPlaces<>(backend);set.desired(List.of(place("a","60"),place("b","科技")));drain(set);
        assertThrows(IllegalStateException.class,set::clear);assertEquals(1,set.size());assertEquals(Set.of(1),backend.live);
        set.clear();assertTrue(backend.live.isEmpty());
    }
    @Test public void passedOccurrenceDoesNotRemoveTheFuturePassOfSameCamera() {
        var a=new RouteMatcher.Camera("a",new RouteMatcher.Point(23,120),"test","",60);
        var b=new RouteMatcher.Camera("b",new RouteMatcher.Point(23,120.01),"test","",50);
        var points=OwnedPlaces.cameras(List.of(new RouteMatcher.Hit(a,10,0),new RouteMatcher.Hit(b,20,0),
                new RouteMatcher.Hit(a,300,0)),h->h.fromStartMeters()<100,c->Integer.toString(c.limit()));
        assertEquals(List.of(place("a","60")),points);
    }
    @Test public void sameTextAcrossTypesHasSeparateStylesAndKeepsTheOriginalText() {
        String text="60；原始執法內容";
        var fixed=new OwnedPlaces.Place("fixed",new RouteMatcher.Point(23,120),text,NavigationHudModel.EnforcementIcon.FIXED);
        var distance=new OwnedPlaces.Place("distance",new RouteMatcher.Point(23,120),text,NavigationHudModel.EnforcementIcon.DISTANCE);
        assertNotEquals(fixed.styleKey(),distance.styleKey());
        assertEquals(text,fixed.label());assertEquals(text,distance.label());
    }
    @Test public void changedTypeReplacesOnlyItsOwnHandleEvenIfTextAndPositionMatch()throws Exception {
        Backend backend=new Backend();var set=new OwnedPlaces<>(backend);
        var old=place("site","60");set.desired(List.of(old,place("other","60")));drain(set);backend.events.clear();
        var changed=new OwnedPlaces.Place(old.id(),old.point(),old.label(),NavigationHudModel.EnforcementIcon.DISTANCE);
        set.desired(List.of(changed,place("other","60")));drain(set);
        assertEquals(List.of("release:1","create:site:60"),backend.events);assertEquals(2,set.size());
    }
    @Test public void mapCamerasReuseSourceClassificationAndRetainLabelAndWorldAnchor() {
        var point=new RouteMatcher.Point(23,120);
        var c=new RouteMatcher.Camera("distance",point,"address","direction",90,RouteMatcher.Kind.SPEED,
                RouteMatcher.Position.POINT,"original description","aegis:1","ADT");
        var places=OwnedPlaces.cameras(List.of(new RouteMatcher.Hit(c,100,0)),h->false,camera->"90；原始執法內容");
        assertEquals(1,places.size());var place=places.get(0);
        assertEquals(NavigationHudModel.EnforcementIcon.DISTANCE,place.icon());assertSame(point,place.point());
        assertEquals("90；原始執法內容",place.label());assertEquals(c.id(),place.id());
    }
    @Test public void intervalStartEndAndReferenceKeepTheirOriginalLabelsAndSeparateStyles() {
        var hits=new ArrayList<RouteMatcher.Hit>();
        for(var position:List.of(RouteMatcher.Position.START,RouteMatcher.Position.END,RouteMatcher.Position.REFERENCE)) {
            var camera=new RouteMatcher.Camera(position.name(),new RouteMatcher.Point(23,120),"","",60,
                    RouteMatcher.Kind.SECTION,position,"original content","public");
            hits.add(new RouteMatcher.Hit(camera,100+hits.size()*100,0));
        }
        var places=OwnedPlaces.cameras(hits,h->false,c->switch(c.position()) {
            case START->"區間公告起點";case END->"區間公告終點";default->"區間參考點";
        });
        assertEquals(List.of("區間公告起點","區間公告終點","區間參考點"),places.stream().map(OwnedPlaces.Place::label).toList());
        assertEquals(3,places.stream().map(OwnedPlaces.Place::styleKey).distinct().count());
        assertTrue(places.stream().allMatch(p->p.icon()==NavigationHudModel.EnforcementIcon.SECTION));
    }
    @Test public void passingIntervalStartKeepsItsFutureEndUntilTheEndIsPassed() {
        var start=new RouteMatcher.Camera("zone",new RouteMatcher.Point(23,120),"","",60,
                RouteMatcher.Kind.SECTION,RouteMatcher.Position.START,"original content","public");
        var end=new RouteMatcher.Camera("zone-end",new RouteMatcher.Point(23,120.01),"","",60,
                RouteMatcher.Kind.SECTION,RouteMatcher.Position.END,"original content","public");
        var hits=List.of(new RouteMatcher.Hit(start,100,0),new RouteMatcher.Hit(end,1000,0));
        var places=OwnedPlaces.cameras(hits,h->h.fromStartMeters()<500-15,c->c.position()==RouteMatcher.Position.END?"區間公告終點":"區間公告起點");
        assertEquals(1,places.size());assertEquals("zone-end",places.get(0).id());
        assertSame(end.point(),places.get(0).point());assertEquals("區間公告終點",places.get(0).label());
        assertTrue(OwnedPlaces.cameras(hits,h->h.fromStartMeters()<1020-15,c->"區間公告終點").isEmpty());
    }
}
