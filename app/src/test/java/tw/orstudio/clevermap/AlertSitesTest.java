package tw.orstudio.clevermap;

import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;
import static tw.orstudio.clevermap.RouteMatcher.*;

public class AlertSitesTest {
    private Hit hit(String id,double latitude,double longitude,double along,String address,String description,Kind kind,int limit) {
        return new Hit(new Camera(id,new Point(latitude,longitude),address,"",limit,kind,Position.POINT,description,"public"),along,0);
    }
    private List<Hit> recorded() {
        return List.of(hit("aegis-A21130054737",23.01819,120.19309,992.4549597302794,"中華北路與文賢路口","科技執法（未詳列項目）",Kind.TECHNOLOGY,0),
                hit("aegis-A21130054547",23.01796,120.19308,1016.4716270898755,"中華北路與文賢路口","科技執法（未詳列項目）",Kind.TECHNOLOGY,0),
                hit("aegis-A21130054823",23.01792,120.19324,1022.0979793076818,"中華北路與文賢路口","科技執法（未詳列項目）",Kind.TECHNOLOGY,0));
    }
    @Test public void threeRecordedIntersectionCandidatesShareOneAnnouncementWithoutEditingData() {
        var raw=recorded();var grouped=AlertSites.announcements(raw);
        assertEquals(3,raw.size());assertEquals(List.of(raw.get(0)),grouped);
        assertEquals(raw.get(2).fromStartMeters(),AlertSites.passageEnds(raw,grouped).get(grouped.get(0)),.001);
    }
    @Test public void completedStageCannotRepeatForOtherCamerasButNextConfiguredStageStillRuns() {
        var grouped=AlertSites.announcements(recorded());var p=new AlertPolicy();
        var first=p.update(1,true,200,grouped,k->new int[]{800,400,150},0);p.started(first,200);p.finished(first,240,2000);
        assertNull(p.update(1,true,250,grouped,k->new int[]{800,400,150},3000));
        var next=p.update(1,true,600,grouped,k->new int[]{800,400,150},20000);assertEquals(1,next.stage());
    }
    @Test public void serialFocusPreventsAnImmediateRawCandidateBurstWhileGroupingRetainsOneSite() {
        for(boolean group:new boolean[]{false,true}) {
            var p=new AlertPolicy();var hits=group?AlertSites.announcements(recorded()):recorded();int count=0;
            for(int i=0;i<3;i++) {
                var notice=p.update(1,true,250+i*10,hits,k->new int[]{800,400,150},i*3000);
                if(notice!=null){count++;p.started(notice,250+i*10);p.finished(notice,260+i*10,i*3000+2000);}
            }
            assertEquals(group?1:3,hits.size());
            assertEquals(1,count);
        }
    }
    @Test public void interruptedGroupedAlarmStillRetriesAndStopsOnlyAfterCompletion() {
        var grouped=AlertSites.announcements(recorded());var p=new AlertPolicy();
        var first=p.update(1,true,200,grouped,k->new int[]{800,400,150},0);p.started(first,200);assertTrue(p.retry(first,2000));
        var retry=p.update(1,true,270,grouped,k->new int[]{800,400,150},3500);assertEquals(first.hit(),retry.hit());
        assertEquals(AlertPolicy.Mode.RECOVERY,retry.mode());p.finished(retry,300,5000);
        assertNull(p.update(1,true,310,grouped,k->new int[]{800,400,150},6000));
    }
    @Test public void differentLocationsItemsLimitsAndEnforcementKindsRemainIndependent() {
        var a=recorded().get(0);var c=a.camera();
        for(var other:List.of(hit("differentAddress",23.01819,120.19309,1000,"另一個路口",c.description(),Kind.TECHNOLOGY,0),
                hit("differentItems",23.01819,120.19309,1000,c.address(),"取締闖紅燈",Kind.TECHNOLOGY,0),
                hit("differentLimit",23.01819,120.19309,1000,c.address(),c.description(),Kind.TECHNOLOGY,60),
                hit("speed",23.01819,120.19309,1000,c.address(),c.description(),Kind.SPEED,0),
                hit("section",23.01819,120.19309,1000,c.address(),c.description(),Kind.SECTION,0),
                hit("physicallyFar",23.01919,120.19309,1000,c.address(),c.description(),Kind.TECHNOLOGY,0),
                hit("laterPass",23.01819,120.19309,1400,c.address(),c.description(),Kind.TECHNOLOGY,0)))
            assertEquals(2,AlertSites.announcements(List.of(a,other)).size());
    }
    @Test public void anonymousOrChainedSitesDoNotCollapseUnboundedAreas() {
        var hits=new ArrayList<Hit>();
        for(int i=0;i<3;i++)hits.add(hit("p"+i,23,120+i*.0003,1000+i*30,"路口","科技執法",Kind.TECHNOLOGY,0));
        assertEquals(2,AlertSites.announcements(hits).size());
        assertEquals(2,AlertSites.announcements(List.of(hit("a",23,120,1000,"","",Kind.TECHNOLOGY,0),hit("b",23,120,1001,"","",Kind.TECHNOLOGY,0))).size());
    }
    @Test public void nearbySpeedCamerasAreNotGrouped() {
        assertEquals(2,AlertSites.announcements(List.of(hit("a",23,120,1000,"路口","",Kind.SPEED,60),hit("b",23,120,1001,"路口","",Kind.SPEED,60))).size());
    }
}
