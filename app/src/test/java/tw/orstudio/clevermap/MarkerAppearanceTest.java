package tw.orstudio.clevermap;

import org.junit.Test;
import static org.junit.Assert.*;
import java.util.*;

public class MarkerAppearanceTest {
    @Test public void actualNativeMonochromeTextOverridesStaleContainerTheme() {
        assertEquals(Boolean.FALSE,MarkerAppearance.nativeTextNight(0xff000000));
        assertEquals(Boolean.FALSE,MarkerAppearance.nativeTextNight(0xff3c4043));
        assertEquals(Boolean.TRUE,MarkerAppearance.nativeTextNight(0xffffffff));
        assertEquals(Boolean.TRUE,MarkerAppearance.nativeTextNight(0xffe8eaed));
        assertNull(MarkerAppearance.nativeTextNight(0xfff51828));
        assertNull(MarkerAppearance.nativeTextNight(0xff16883e));
        assertNull(MarkerAppearance.nativeTextNight(0x00ffffff));
        assertNull(MarkerAppearance.nativeTextNight(0xff808080));
    }
    private RouteMatcher.Camera camera(int limit,RouteMatcher.Kind kind,String description,String source) {
        return new RouteMatcher.Camera("a",new RouteMatcher.Point(25,121),"","",limit,kind,RouteMatcher.Position.POINT,description,source);
    }
    @Test public void belowAndEqualAreGreenOnlyAboveIsRed() {
        var camera=camera(60,RouteMatcher.Kind.SPEED,"","public");
        assertEquals(AlertPolicy.SpeedState.WITHIN,MarkerAppearance.state(camera,new MarkerAppearance.Motion(0,100,2),100));
        assertEquals(AlertPolicy.SpeedState.WITHIN,MarkerAppearance.state(camera,new MarkerAppearance.Motion(60/3.6f,100,2),100));
        assertEquals(AlertPolicy.SpeedState.OVER,MarkerAppearance.state(camera,new MarkerAppearance.Motion(61/3.6f,100,2),100));
    }
    @Test public void missingInvalidOrStaleSamplesDoNotPretendWithin() {
        var camera=camera(60,RouteMatcher.Kind.SPEED,"","public");
        for(float speed:new float[]{-1,Float.NaN,Float.POSITIVE_INFINITY})
            assertEquals(AlertPolicy.SpeedState.UNKNOWN,MarkerAppearance.state(camera,new MarkerAppearance.Motion(speed,100,2),100));
        assertEquals(AlertPolicy.SpeedState.UNKNOWN,MarkerAppearance.state(camera,new MarkerAppearance.Motion(0,100,2),3101));
        assertEquals(AlertPolicy.SpeedState.UNKNOWN,MarkerAppearance.state(camera,new MarkerAppearance.Motion(0,100,2),99));
        for(int limit:new int[]{-1,0,301})assertEquals(AlertPolicy.SpeedState.UNKNOWN,MarkerAppearance.state(camera(limit,RouteMatcher.Kind.SPEED,"","public"),new MarkerAppearance.Motion(30,100,2),100));
    }
    @Test public void samplesExpireAndNeverCrossRouteGenerationOrPreview() {
        var sample=new MarkerAppearance.Motion(10,100,2);
        assertSame(sample,MarkerAppearance.eligible(sample,2,true,3100));
        assertSame(MarkerAppearance.Motion.UNKNOWN,MarkerAppearance.eligible(sample,2,true,3101));
        assertSame(MarkerAppearance.Motion.UNKNOWN,MarkerAppearance.eligible(sample,3,true,101));
        assertSame(MarkerAppearance.Motion.UNKNOWN,MarkerAppearance.eligible(sample,2,false,101));
    }
    @Test public void postedTechNumberAloneDoesNotCreateSpeedStatus() {
        var sample=new MarkerAppearance.Motion(30,100,2);
        assertEquals(AlertPolicy.SpeedState.UNKNOWN,MarkerAppearance.state(camera(50,RouteMatcher.Kind.TECHNOLOGY,"闖紅燈","aegis:1"),sample,100));
        assertEquals(AlertPolicy.SpeedState.UNKNOWN,MarkerAppearance.state(camera(50,RouteMatcher.Kind.TECHNOLOGY,"不取締超速","public"),sample,100));
        assertEquals(AlertPolicy.SpeedState.OVER,MarkerAppearance.state(camera(50,RouteMatcher.Kind.TECHNOLOGY,"超速、闖紅燈","public"),sample,100));
        assertEquals(AlertPolicy.SpeedState.OVER,MarkerAppearance.state(camera(50,RouteMatcher.Kind.SECTION,"","public"),sample,100));
    }
    @Test public void eachPointUsesItsOwnLimitWithoutChangingTheCamera() {
        var sample=new MarkerAppearance.Motion(60/3.6f,100,2);
        assertEquals(AlertPolicy.SpeedState.OVER,MarkerAppearance.state(camera(50,RouteMatcher.Kind.SPEED,"","public"),sample,100));
        assertEquals(AlertPolicy.SpeedState.WITHIN,MarkerAppearance.state(camera(70,RouteMatcher.Kind.SPEED,"","public"),sample,100));
    }
    @Test public void dayNightFillsAndUnknownOutlineInvertWhileStatusRemainsVisible() {
        for(var state:AlertPolicy.SpeedState.values()) {
            var day=MarkerAppearance.palette(false,state);var night=MarkerAppearance.palette(true,state);
            assertEquals(0xff000000,day.foreground());assertEquals(0xffffffff,day.background());
            assertEquals(day.foreground(),night.background());assertEquals(day.background(),night.foreground());
            assertNotEquals(day.background(),day.outline());assertNotEquals(night.background(),night.outline());
        }
        assertEquals(0xff000000,MarkerAppearance.palette(false,AlertPolicy.SpeedState.UNKNOWN).outline());
        assertEquals(0xffffffff,MarkerAppearance.palette(true,AlertPolicy.SpeedState.UNKNOWN).outline());
    }
    @Test public void speedValuesShareOnlyThreeStylesAndKeepWorldPointAndLabel() {
        var point=new RouteMatcher.Point(25,121);Set<String> styles=new HashSet<>();
        for(int speed=0;speed<250;speed++) {
            var state=MarkerAppearance.state(camera(50,RouteMatcher.Kind.SPEED,"","public"),new MarkerAppearance.Motion(speed,100,2),100);
            var place=new OwnedPlaces.Place("a",point,"50\n慢車道",NavigationHudModel.EnforcementIcon.FIXED,state);
            styles.add(place.styleKey());assertSame(point,place.point());assertEquals("50\n慢車道",place.label());
        }
        styles.add(new OwnedPlaces.Place("a",point,"50\n慢車道",NavigationHudModel.EnforcementIcon.FIXED).styleKey());
        assertEquals(3,styles.size());
    }
    @Test public void statusChangeReplacesOnlyItsOwnHandleAndLatestStatusWinsMidBatch()throws Exception {
        List<String> events=new ArrayList<>();
        var owner=new OwnedPlaces<String>(new OwnedPlaces.Backend<>() {
            public String create(OwnedPlaces.Place place){String s=place.id()+place.state();events.add("+"+s);return s;}
            public void release(String handle){events.add("-"+handle);}
        });
        var point=new RouteMatcher.Point(25,121);
        var fixed=new OwnedPlaces.Place("fixed",point,"50",NavigationHudModel.EnforcementIcon.FIXED);
        var other=new OwnedPlaces.Place("other",point,"科技執法",NavigationHudModel.EnforcementIcon.TECHNOLOGY);
        owner.desired(List.of(fixed,other));while(owner.pending())owner.drainOne();events.clear();
        var over=new OwnedPlaces.Place(fixed.id(),point,fixed.label(),fixed.icon(),AlertPolicy.SpeedState.OVER);
        var within=new OwnedPlaces.Place(fixed.id(),point,fixed.label(),fixed.icon(),AlertPolicy.SpeedState.WITHIN);
        owner.desired(List.of(over,other));owner.drainOne();owner.desired(List.of(within,other));while(owner.pending())owner.drainOne();
        assertEquals(List.of("-fixedUNKNOWN","+fixedWITHIN"),events);assertEquals(2,owner.size());
    }
}
