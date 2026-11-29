package tw.orstudio.clevermap;

import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;
import static tw.orstudio.clevermap.RouteMatcher.*;

public class NavigationHudModelTest {
    private Hit hit(String id,Kind kind,double meters,int limit) {
        return new Hit(new Camera(id,new Point(25,121),"","",limit,kind,Position.POINT,"","public"),meters,0);
    }
    @Test public void keepsNearestFutureOfEachKindAndNeverUsesItsLimitAsCurrentRoad() {
        var speed=hit("speed",Kind.SPEED,800,60);var tech=hit("tech",Kind.TECHNOLOGY,700,0);
        var section=hit("section",Kind.SECTION,2000,80);
        assertEquals(List.of(speed,tech,section),NavigationHudModel.upcoming(List.of(hit("passed",Kind.SPEED,400,50),
                hit("later",Kind.SPEED,900,70),section,speed,tech),500));
        assertTrue(Double.isNaN(NavigationHudModel.limitKph(-1,"KILOMETERS")));
        assertTrue(NavigationHudModel.upcoming(List.of(speed),Double.NaN).isEmpty());
    }
    @Test public void onlyNativeExplicitUnitsAreAccepted() {
        assertEquals(60,NavigationHudModel.limitKph(60,"KILOMETERS"),0);
        assertEquals(96.56064,NavigationHudModel.limitKph(60,"MILES"),.00001);
        for(String unit:List.of("MILES_YARDS","REGIONAL","UNKNOWN"))assertTrue(Double.isNaN(NavigationHudModel.limitKph(60,unit)));
        assertTrue(Double.isNaN(NavigationHudModel.limitKph(0,"KILOMETERS")));
    }
    @Test public void rawFreshSpeedControlsRingAndUnknownNeverMarksOver() {
        assertFalse(NavigationHudModel.over(60/3.6f,0,0,60));
        assertTrue(NavigationHudModel.over(60.2f/3.6f,0,0,60));
        assertFalse(NavigationHudModel.over(20,0,3001,60));
        assertFalse(NavigationHudModel.over(20,0,0,Double.NaN));
        assertFalse(NavigationHudModel.over(Float.NaN,0,0,60));
    }
    @Test public void upperCircleChoosesClosestFutureAcrossTypesAndDropsPassedOrInvalidHits() {
        var farther=hit("speed",Kind.SPEED,800,60);var nearest=hit("tech",Kind.TECHNOLOGY,700,0);
        assertSame(nearest,NavigationHudModel.nearest(List.of(farther,hit("passed",Kind.SECTION,650,80),nearest,
                hit("invalid",Kind.SPEED,Double.NaN,50)),650));
        assertSame(farther,NavigationHudModel.nearest(List.of(nearest,farther),700));
        assertNull(NavigationHudModel.nearest(List.of(farther),800));
        assertNull(NavigationHudModel.nearest(List.of(farther),Double.NaN));
    }
    @Test public void upperCircleUsesSamePublishedSiteLimitForEveryEnforcementType() {
        for(Kind kind:Kind.values()) {
            Camera camera=camera(kind,"public","");
            assertEquals("60",NavigationHudModel.enforcementLimit(camera,"KILOMETERS"));
            assertEquals("37",NavigationHudModel.enforcementLimit(camera,"MILES"));
            assertEquals("",NavigationHudModel.enforcementLimit(camera,"UNKNOWN"));
        }
        assertEquals("",NavigationHudModel.enforcementLimit(null,"KILOMETERS"));
        for(int value:new int[]{-1,0,301})assertEquals("",NavigationHudModel.enforcementLimit(hit("invalid",Kind.SPEED,100,value).camera(),"KILOMETERS"));
    }
    private Camera camera(Kind kind,String source,String description) {
        return new Camera("site",new Point(25,121),"","",60,kind,Position.POINT,description,source);
    }
    @Test public void enforcementIconsDistinguishAllFiveRequestedKinds() {
        assertEquals(NavigationHudModel.EnforcementIcon.DISTANCE,NavigationHudModel.icon(camera(Kind.TECHNOLOGY,"public","車距執法")));
        assertEquals(NavigationHudModel.EnforcementIcon.FIXED,NavigationHudModel.icon(camera(Kind.SPEED,"aegis:1","")));
        assertEquals(NavigationHudModel.EnforcementIcon.FREQUENT,NavigationHudModel.icon(camera(Kind.SPEED,"aegis:3","")));
        assertEquals(NavigationHudModel.EnforcementIcon.SECTION,NavigationHudModel.icon(camera(Kind.SECTION,"public","")));
        assertEquals(NavigationHudModel.EnforcementIcon.TECHNOLOGY,NavigationHudModel.icon(camera(Kind.TECHNOLOGY,"aegis:1","闖紅燈")));
        assertEquals(NavigationHudModel.EnforcementIcon.FREQUENT,NavigationHudModel.icon(camera(Kind.SPEED,"aegis:2","移動式")));
        assertNull(NavigationHudModel.icon(null));
    }
    @Test public void distanceIconRequiresAffirmativeEnforcementAndDoesNotGuessFromGenericTechnology() {
        for(String description:List.of("未保持安全距離","未保持行車安全距離","未依規定保持行車安全距離"))
            assertEquals(description,NavigationHudModel.EnforcementIcon.DISTANCE,NavigationHudModel.icon(camera(Kind.TECHNOLOGY,"public",description)));
        for(String description:List.of("科技執法（未詳列項目）","請保持安全距離","不含車距執法","未啟用車距執法","不取締未保持安全距離"))
            assertEquals(description,NavigationHudModel.EnforcementIcon.TECHNOLOGY,NavigationHudModel.icon(camera(Kind.TECHNOLOGY,"public",description)));
        assertEquals(NavigationHudModel.EnforcementIcon.SECTION,NavigationHudModel.icon(camera(Kind.SECTION,"public","車距執法")));
    }
    @Test public void eachSurfaceRetainsItsOwnNativeSpeedRoundingUnitsAndUnknownState() {
        var car=NavigationHudModel.nativeSpeed(List.of("69","km/h"));
        var phone=NavigationHudModel.nativeSpeed(List.of("0","km/h"));
        assertEquals("69",car.speed());assertEquals("0",phone.speed());
        assertEquals("KILOMETERS",car.units());assertEquals("km/h",car.unit());
        var miles=NavigationHudModel.nativeSpeed(List.of("\u200e43\u200f","mph"));
        assertEquals("43",miles.speed());assertEquals("MILES",miles.units());
        assertEquals("60",NavigationHudModel.nativeSpeed(List.of("60","公里/小時")).speed());
        assertEquals("KILOMETERS",NavigationHudModel.nativeSpeed(List.of("60","公里/小時")).units());
        assertEquals("—",NavigationHudModel.nativeSpeed(List.of("--","km/h")).speed());
        assertEquals("—",NavigationHudModel.nativeSpeed(List.of()).speed());
        assertEquals("UNKNOWN",NavigationHudModel.nativeSpeed(List.of("60","unrecognized")).units());
    }
    @Test public void lowerCircleStaysAtOriginalSpeedometerCenterAcrossSurfaceSizes() {
        for(float[] rect:List.of(new float[]{15,700,55,55},new float[]{1100,500,70,70},new float[]{0,100,90,55})) {
            var box=NavigationHudModel.badgeBounds(rect[0],rect[1],rect[2],rect[3]);
            assertEquals(rect[0]+rect[2]/2,box.bottomCenterX(),.0001);
            assertEquals(rect[1]+rect[3]/2,box.bottomCenterY(),.0001);
            assertEquals(Math.min(rect[2],rect[3]),box.diameter(),0);
            assertTrue(box.top()<rect[1]);
            assertTrue(box.left()<box.bottomCenterX()-box.diameter()/2);
            assertTrue(box.right()>box.bottomCenterX()+box.diameter()/2);
            assertTrue(box.bottom()>box.bottomCenterY()+box.diameter()/2);
            assertTrue(box.top()+box.width()*.35f<box.bottomCenterY()-box.width()*.92f-box.width()*.39f);
        }
    }
    @Test public void distanceGateIncludesThresholdButHidesPassedUnknownAndFartherPoints() {
        var point=hit("ahead",Kind.SPEED,1600,60);
        assertFalse(NavigationHudModel.within(point,599,1000));
        assertTrue(NavigationHudModel.within(point,600,1000));
        assertTrue(NavigationHudModel.within(point,1599,1000));
        assertFalse(NavigationHudModel.within(point,1600,1000));
        assertFalse(NavigationHudModel.within(point,1601,1000));
        assertFalse(NavigationHudModel.within(point,Double.NaN,1000));
        assertFalse(NavigationHudModel.within(null,600,1000));
        assertFalse(NavigationHudModel.within(point,600,300));
        assertTrue(NavigationHudModel.within(point,1300,300));
    }
    @Test public void onlySpeedAboveTheDisplayedEnforcementLimitMarksOver() {
        assertFalse(NavigationHudModel.over(NavigationHudModel.nativeSpeed(List.of("60","km/h")),"60"));
        assertTrue(NavigationHudModel.over(NavigationHudModel.nativeSpeed(List.of("61","km/h")),"60"));
        assertFalse(NavigationHudModel.over(NavigationHudModel.nativeSpeed(List.of("0","km/h")),"60"));
        assertFalse(NavigationHudModel.over(NavigationHudModel.nativeSpeed(List.of("--","km/h")),"60"));
        assertFalse(NavigationHudModel.over(NavigationHudModel.nativeSpeed(List.of("70","km/h")),""));
        assertFalse(NavigationHudModel.over(NavigationHudModel.nativeSpeed(List.of("70","km/h")),"0"));
        assertFalse(NavigationHudModel.over(NavigationHudModel.nativeSpeed(List.of("70","unrecognized")),"60"));
        assertTrue(NavigationHudModel.over(NavigationHudModel.nativeSpeed(List.of("38","mph")),"37"));
    }
    @Test public void displaySettingDefaultsSafelyWithoutDependingOnSpeechDistances() {
        assertEquals(1000,NavigationHudModel.displayDistance("nonsense"));
        assertEquals(1000,NavigationHudModel.displayDistance("-100"));
        assertEquals(1000,NavigationHudModel.displayDistance("0"));
        assertEquals(1000,NavigationHudModel.displayDistance("999999"));
        assertEquals(300,NavigationHudModel.displayDistance("300"));
        assertEquals(5000,NavigationHudModel.displayDistance("5000"));
    }
    @Test public void referenceCarCapsuleFitsWithoutMovingTheNativeSpeedometer() {
        var box=NavigationHudModel.badgeBounds(734,331,55,55);
        assertEquals(761.5,box.bottomCenterX(),.0001);
        assertEquals(358.5,box.bottomCenterY(),.0001);
        assertTrue(box.left()>0);assertTrue(box.right()<800);
        assertTrue(box.top()>0);assertTrue(box.bottom()<400);
        assertEquals(55,box.diameter(),0);
    }
    @Test public void enlargedDistanceNumberAndUnitHaveSeparateRowsInsideTheCapsule() {
        var box=NavigationHudModel.badgeBounds(730,330,55,55);float w=box.width();
        assertTrue(box.distanceNumberY()-w*.19f>box.top());
        assertTrue(box.distanceNumberY()+w*.19f<box.distanceUnitY()-w*.10f);
        assertTrue(box.distanceUnitY()+w*.10f<box.upperCenterY()-box.diameter()/2);
        assertTrue(box.upperCenterY()+box.diameter()/2<box.bottomCenterY()-box.diameter()/2);
    }
    @Test public void iconFitsAboveUpperCircleBelowDistanceWithoutMovingEitherCircle() {
        for(float d:new float[]{54,55,122,129}) {
            var box=NavigationHudModel.badgeBounds(30,700,d,d);
            assertTrue(box.distanceUnitY()+box.width()*.10f<box.iconCenterY()-box.iconSize()/2);
            assertTrue(box.iconCenterY()+box.iconSize()/2<box.upperCenterY()-d/2);
            assertEquals(30+d/2,box.bottomCenterX(),.0001);
            assertEquals(700+d/2,box.bottomCenterY(),.0001);
        }
    }
}
