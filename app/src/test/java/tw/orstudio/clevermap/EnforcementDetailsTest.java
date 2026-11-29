package tw.orstudio.clevermap;

import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;
import static tw.orstudio.clevermap.RouteMatcher.*;

public class EnforcementDetailsTest {
    private Camera camera(String flags) {
        return new Camera("site",new Point(25,121),"public","",60,Kind.TECHNOLOGY,Position.POINT,"","aegis:1",flags);
    }
    @Test public void explicitSingleItemsSelectTheirOwnIconsWithoutDependingOnLimit() {
        var expected=Map.of("ABR",NavigationHudModel.EnforcementIcon.RED_LIGHT,
                "ADL",NavigationHudModel.EnforcementIcon.LEFT_TURN,"ADT",NavigationHudModel.EnforcementIcon.DISTANCE,
                "ANP",NavigationHudModel.EnforcementIcon.PARKING,"ANR",NavigationHudModel.EnforcementIcon.NOISE,
                "ACC",NavigationHudModel.EnforcementIcon.VIDEO);
        expected.forEach((flag,icon)->{
            assertEquals(icon,NavigationHudModel.icon(camera(" AEA ; "+flag+" ;ALF")));
            assertEquals(1,EnforcementDetails.items(camera(flag)).size());
        });
    }
    @Test public void multiItemPointDoesNotMasqueradeAsOnlyRedLightAndRetainsAllItems() {
        var all=camera("ABR;ADL;ADT;ANP;ANR;ACC;AMD");
        assertEquals(6,EnforcementDetails.items(all).size());
        assertEquals(NavigationHudModel.EnforcementIcon.TECHNOLOGY,NavigationHudModel.icon(all));
        assertEquals(NavigationHudModel.EnforcementIcon.TECHNOLOGY,NavigationHudModel.icon(camera("AMD;ABR")));
        assertEquals(NavigationHudModel.EnforcementIcon.TECHNOLOGY,NavigationHudModel.icon(camera("ANR;ABR")));
        assertEquals(NavigationHudModel.EnforcementIcon.SECTION,NavigationHudModel.icon(camera("AVG;ABR")));
    }
    @Test public void roadFlagsUnknownCodesOrNumbersDoNotInventEnforcementItems() {
        for(String flags:List.of("AEA;AEB;AFW;AKF;ALF;ALS","ABRX;XACC","ADS;AW1","")) {
            assertTrue(EnforcementDetails.items(camera(flags)).isEmpty());
            assertEquals(NavigationHudModel.EnforcementIcon.TECHNOLOGY,NavigationHudModel.icon(camera(flags)));
        }
    }
    @Test public void officialFreeTextRequiresAffirmativeSpecificEvidence() {
        for(String phrase:List.of("不含闖紅燈","不取締違規左轉","未啟用噪音取締","請保持安全距離")) {
            var c=new Camera("official",new Point(25,121),"","",0,Kind.TECHNOLOGY,Position.POINT,phrase,"public");
            assertTrue(phrase,EnforcementDetails.items(c).isEmpty());
        }
        var c=new Camera("official",new Point(25,121),"","",0,Kind.TECHNOLOGY,Position.POINT,"闖紅燈及違規停車","public");
        assertEquals(List.of(EnforcementDetails.Item.RED_LIGHT,EnforcementDetails.Item.PARKING),EnforcementDetails.items(c));
        assertEquals(NavigationHudModel.EnforcementIcon.TECHNOLOGY,NavigationHudModel.icon(c));
    }
    @Test public void postedTechnologyLimitIsDisplayedButDoesNotInventAnOverspeedWarning() {
        var speed=NavigationHudModel.nativeSpeed(List.of("90","km/h"));
        for(String flag:List.of("ABR","ADL","ADT","ANP","ANR","ACC","AMD")) {
            assertEquals("60",NavigationHudModel.enforcementLimit(camera(flag),"KILOMETERS"));
            assertFalse(NavigationHudModel.over(camera(flag),speed,"60"));
        }
        var fixed=new Camera("fixed",new Point(25,121),"","",60);
        assertTrue(NavigationHudModel.over(fixed,speed,"60"));
        var official=new Camera("official",new Point(25,121),"","",60,Kind.TECHNOLOGY,Position.POINT,"取締超速","public");
        assertTrue(NavigationHudModel.over(official,speed,"60"));
        assertFalse(NavigationHudModel.over(null,speed,"60"));
    }
}
