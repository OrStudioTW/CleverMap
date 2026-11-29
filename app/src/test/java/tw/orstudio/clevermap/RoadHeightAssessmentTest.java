package tw.orstudio.clevermap;

import org.junit.Test;
import static org.junit.Assert.*;
import java.util.*;

public class RoadHeightAssessmentTest {
    private final List<RoadHeightAssessment.Surface> decks=List.of(new RoadHeightAssessment.Surface("lower",4,5,.5),new RoadHeightAssessment.Surface("upper",12,13,.5));
    // All small uncertainty bounds and calibration in this fixture are synthetic, not device acceptance.
    private RoadHeightAssessment.Proof proof(boolean datum,boolean quality,boolean coverage,boolean horizontal,boolean calibration,String version,long expires,double envelope) {
        return new RoadHeightAssessment.Proof(version,datum,quality,coverage,horizontal,calibration,version,expires,19,.1,1.2,.1,envelope);
    }
    private RoadHeightAssessment.Proof good(){return proof(true,true,true,true,true,"synthetic-v1",100000,.5);}
    private RoadHeightAssessment.Input input(long sequence,long stamp,long now,RoadHeightAssessment.Proof p) {
        return new RoadHeightAssessment.Input(1,sequence,stamp,now,false,32.7,.3,true,Set.of("upper"),decks,p);
    }
    private RoadHeightAssessment.Result stable(RoadHeightAssessment a) {a.evaluate(input(1,1000,1000,good()));return a.evaluate(input(2,3000,3000,good()));}
    @Test public void syntheticFullyBoundedEvidenceStillRequiresCameraTruth() {
        var r=stable(new RoadHeightAssessment());assertEquals(RoadHeightAssessment.Reason.CAMERA_UNVERIFIED,r.reason());assertEquals("upper",r.surface());assertTrue(r.keepReminder());
    }
    @Test public void realResearchFlagsCannotBePromotedBySmallReportedAccuracy() {
        var r=new RoadHeightAssessment().evaluate(input(1,1000,1000,proof(false,false,false,false,false,"actual",-1,.01)));
        assertEquals(RoadHeightAssessment.Reason.DATUM_UNVERIFIED,r.reason());assertTrue(r.keepReminder());
    }
    @Test public void eachEvidenceGateFailsClosed() {
        for(var p:List.of(proof(true,false,true,true,true,"v",100000,.5),proof(true,true,false,true,true,"v",100000,.5),proof(true,true,true,false,true,"v",100000,.5),proof(true,true,true,true,false,"v",100000,.5))) {
            var r=new RoadHeightAssessment().evaluate(input(1,1000,1000,p));assertTrue(r.keepReminder());assertTrue(r.surface().isEmpty());
        }
    }
    @Test public void accuracy68IsNotAValidatedErrorEnvelope() {
        var r=new RoadHeightAssessment().evaluate(input(1,1000,1000,proof(true,true,true,true,true,"v",100000,Double.NaN)));
        assertEquals(RoadHeightAssessment.Reason.QUALITY_UNVERIFIED,r.reason());assertTrue(r.keepReminder());
    }
    @Test public void qualityDegradationVetoesEvenRepeatedObservation() {
        var a=new RoadHeightAssessment();stable(a);var i=input(2,3000,3001,good());
        var r=a.evaluate(new RoadHeightAssessment.Input(i.generation(),i.fixSequence(),i.sampledAtMillis(),i.nowMillis(),false,i.height(),31,true,i.routeSurfaces(),decks,good()));
        assertEquals(RoadHeightAssessment.Reason.QUALITY_UNVERIFIED,r.reason());assertTrue(r.keepReminder());
    }
    @Test public void expiredCalibrationIsCheckedBeforeDuplicateReuse() {
        var a=new RoadHeightAssessment();stable(a);var p=proof(true,true,true,true,true,"synthetic-v1",3000,.5);
        assertEquals(RoadHeightAssessment.Reason.CALIBRATION_UNVERIFIED,a.evaluate(input(2,3000,3001,p)).reason());
    }
    @Test public void duplicatesCannotAdvanceTemporalHold() {
        var a=new RoadHeightAssessment();a.evaluate(input(1,1000,1000,good()));
        assertEquals(RoadHeightAssessment.Reason.TEMPORAL_HOLD,a.evaluate(input(1,1000,3000,good())).reason());
    }
    @Test public void generationAndModelVersionResetTheHold() {
        var a=new RoadHeightAssessment();stable(a);var i=input(3,4000,4000,good());
        var reroute=new RoadHeightAssessment.Input(2,3,4000,4000,false,i.height(),.3,true,Set.of("upper"),decks,good());
        assertEquals(RoadHeightAssessment.Reason.TEMPORAL_HOLD,a.evaluate(reroute).reason());
        assertEquals(RoadHeightAssessment.Reason.TEMPORAL_HOLD,a.evaluate(input(4,5000,5000,proof(true,true,true,true,true,"changed",100000,.5))).reason());
    }
    @Test public void calibrationCannotBeBorrowedAcrossModelVersions() {
        var p=new RoadHeightAssessment.Proof("new",true,true,true,true,true,"old",100000,19,.1,1.2,.1,.5);
        assertEquals(RoadHeightAssessment.Reason.CALIBRATION_UNVERIFIED,new RoadHeightAssessment().evaluate(input(1,1000,1000,p)).reason());
    }
    @Test public void mockStaleAndFutureTimestampsNeverIdentifyADeck() {
        var i=input(1,1000,1000,good());
        assertEquals(RoadHeightAssessment.Reason.MOCK,new RoadHeightAssessment().evaluate(new RoadHeightAssessment.Input(1,1,1000,1000,true,i.height(),.3,true,Set.of("upper"),decks,good())).reason());
        for(var p:List.of(input(1,1000,4001,good()),input(1,1001,1000,good())))assertEquals(RoadHeightAssessment.Reason.STALE,new RoadHeightAssessment().evaluate(p).reason());
    }
    @Test public void staleRouteCannotBeReplacedByFreshGps() {
        var i=input(1,1000,1000,good());var r=new RoadHeightAssessment().evaluate(new RoadHeightAssessment.Input(1,1,1000,1000,false,i.height(),.3,false,Set.of("upper"),decks,good()));assertEquals(RoadHeightAssessment.Reason.STALE,r.reason());
    }
    @Test public void plannedRouteCannotOverridePhysicalHeight() {
        var i=input(1,1000,1000,good());var r=new RoadHeightAssessment().evaluate(new RoadHeightAssessment.Input(1,1,1000,1000,false,i.height(),.3,true,Set.of("lower"),decks,good()));assertEquals(RoadHeightAssessment.Reason.ROUTE_CONFLICT,r.reason());
    }
    @Test public void twoFittingDecksAndNoFittingDeckRemainUnknown() {
        for(double h:new double[]{28,100}) {
            var p=proof(true,true,true,true,true,"v",100000,h==28?8:.5);
            var r=new RoadHeightAssessment().evaluate(new RoadHeightAssessment.Input(1,1,1000,1000,false,h,.3,true,Set.of("upper"),decks,p));assertEquals(RoadHeightAssessment.Reason.MULTIPLE_OR_NO_FIT,r.reason());assertTrue(r.keepReminder());
        }
    }
    @Test public void unknownOrDuplicateSurfaceUncertaintyCannotPass() {
        var bad=List.of(new RoadHeightAssessment.Surface("upper",12,13,Double.NaN),decks.get(0));
        var r=new RoadHeightAssessment().evaluate(new RoadHeightAssessment.Input(1,1,1000,1000,false,32.7,.3,true,Set.of("upper"),bad,good()));assertEquals(RoadHeightAssessment.Reason.QUALITY_UNVERIFIED,r.reason());
        bad=List.of(decks.get(0),decks.get(0));r=new RoadHeightAssessment().evaluate(new RoadHeightAssessment.Input(1,1,1000,1000,false,32.7,.3,true,Set.of("upper"),bad,good()));assertEquals(RoadHeightAssessment.Reason.NO_SURFACES,r.reason());
    }
    @Test public void syntheticExclusionRequiresAllFutureIdentityProofs() {
        var level=stable(new RoadHeightAssessment());
        assertTrue(RoadHeightAssessment.camera(level,"lower",false,true,Set.of("upper"),false).keepReminder());
        assertTrue(RoadHeightAssessment.camera(level,"lower",true,false,Set.of("upper"),false).keepReminder());
        assertTrue(RoadHeightAssessment.camera(level,"lower",true,true,Set.of(),false).keepReminder());
        assertFalse(RoadHeightAssessment.camera(level,"lower",true,true,Set.of("upper"),false).keepReminder());
    }
    @Test public void futureRampAndReachableCameraAlwaysRemain() {
        var level=stable(new RoadHeightAssessment());
        assertTrue(RoadHeightAssessment.camera(level,"lower",true,true,Set.of("upper"),true).keepReminder());
        assertTrue(RoadHeightAssessment.camera(level,"lower",true,true,Set.of("lower"),false).keepReminder());
    }
    @Test public void diagnosticsDoNotExposeSurfaceNamesOrAbsoluteHeights() {
        var r=stable(new RoadHeightAssessment());assertFalse(r.toString().contains("upper"));assertFalse(r.toString().contains("32.7"));
    }
}
