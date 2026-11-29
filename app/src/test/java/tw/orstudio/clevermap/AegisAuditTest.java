package tw.orstudio.clevermap;

import org.junit.Test;
import static org.junit.Assert.*;
import java.util.*;
import static tw.orstudio.clevermap.RouteMatcher.*;

public class AegisAuditTest {
    private Camera point(String id,double lat,Kind kind,int limit){return new Camera(id,new Point(lat,120),"road","",limit,kind,Position.POINT,"","test");}
    @Test public void nearbyDifferentKindsRemainCandidatesForReview() {
        var primary=List.of(point("provider",23,Kind.SPEED,50));var official=List.of(point("official",23,Kind.TECHNOLOGY,50));
        var r=AegisAudit.inspect(primary,official);assertEquals(1,r.missing());assertEquals(0,r.limitConflicts());assertEquals(1,primary.size());
    }
    @Test public void limitsAreComparedOnlyWhenBothKnownAndVeryClose() {
        var p=List.of(point("p",23,Kind.SPEED,50));
        var r=AegisAudit.inspect(p,List.of(point("near",23.00001,Kind.SPEED,60),point("unknown",23,Kind.SPEED,0),point("far",24,Kind.SPEED,60)));
        assertEquals(1,r.limitConflicts());assertEquals(1,r.missing());
    }
    @Test public void gapsDoNotCreateRepeatedRefreshesForTheSameVersion() {
        assertTrue(AegisAudit.mayRefresh(true,false,true,"new","old"));
        assertFalse(AegisAudit.mayRefresh(true,false,true,"same","same"));
        assertFalse(AegisAudit.mayRefresh(true,true,true,"new","old"));
        assertFalse(AegisAudit.mayRefresh(true,false,false,"new","old"));
        assertFalse(AegisAudit.mayRefresh(false,false,true,"new","old"));
    }
}
