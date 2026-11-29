package tw.orstudio.clevermap;

import java.util.*;

/** Synchronous worker-owned evaluation; no network, persistence, or new location requests. */
final class RoadHeightSession {
    enum CameraContext { NO_TARGET, UNVERIFIED, OUTSIDE_MODEL, MULTIPLE_SURFACES, GEOMETRY_MATCH, DIFFERENT_SURFACE }
    record Status(RoadHeightAssessment.Result assessment,CameraContext cameraContext) {
        static Status unknown(RoadHeightAssessment.Reason reason) {
            return new Status(RoadHeightAssessment.Result.unknown(reason,0),CameraContext.NO_TARGET);
        }
    }
    private final RoadHeightAssessment assessment=new RoadHeightAssessment();
    Status evaluateStatus(RoadHeightModel model,LocationFixes.Snapshot fix,RouteMatcher.Index route,
                          long generation,double progress,long progressAt,long now,RouteMatcher.Hit target,AegisData.Entry source) {
        var result=evaluate(model,fix,route,generation,progress,progressAt,now);
        var context=switch(result.reason()) {
            case STALE,MOCK,NO_FIX,NO_MODEL->CameraContext.NO_TARGET;
            default->cameraContext(model,route,target,source);
        };
        return new Status(result,context);
    }
    RoadHeightAssessment.Result evaluate(RoadHeightModel model,LocationFixes.Snapshot fix,RouteMatcher.Index route,
                                         long generation,double progress,long progressAt,long now) {
        var status=HeightEvidence.status(fix);
        if(status==HeightEvidence.Status.NO_FIX)return unknown(RoadHeightAssessment.Reason.NO_FIX);
        if(status==HeightEvidence.Status.STALE||progressAt<0||now<progressAt||now-progressAt>3000)return unknown(RoadHeightAssessment.Reason.STALE);
        if(status==HeightEvidence.Status.MOCK)return unknown(RoadHeightAssessment.Reason.MOCK);
        if(!model.available())return unknown(RoadHeightAssessment.Reason.NO_MODEL);
        if(!fix.height().position().valid()||!Float.isFinite(fix.accuracyMeters())||fix.accuracyMeters()<0||fix.accuracyMeters()>100)
            return unknown(RoadHeightAssessment.Reason.POSITION_UNCERTAIN);
        // Android horizontal accuracy is a candidate search radius, not a certified envelope.
        var surfaces=model.query(fix.height().position(),fix.accuracyMeters());
        if(surfaces.surfaces().isEmpty())return unknown(RoadHeightAssessment.Reason.NO_SURFACES);
        Set<String> planned=Set.of();
        if(route!=null&&Double.isFinite(progress)&&progress>=0&&progress<=route.meters(route.size()-1)) {
            var point=route.at(progress);planned=model.query(new HeightEvidence.Position(point.latitude(),point.longitude()),0).identities();
        }
        // No verified transformation, error envelope, independent calibration or full-coverage certificate
        // exists for the present extract. These values cannot be manufactured from a route or 68% accuracy.
        var proof=new RoadHeightAssessment.Proof(model.version,model.actualDatumVerified,model.qualityVerified,model.coverageComplete,
                false,false,"",-1,Double.NaN,Double.NaN,Double.NaN,Double.NaN,Double.NaN);
        var h=fix.height();
        var input=new RoadHeightAssessment.Input(generation,fix.unique(),now-fix.ageMillis(),now,fix.mocked(),h.altitudeMeters(),
                h.verticalAccuracyMeters(),true,planned,surfaces.surfaces(),proof);
        return assessment.evaluate(input);
    }
    private static CameraContext cameraContext(RoadHeightModel model,RouteMatcher.Index route,RouteMatcher.Hit hit,AegisData.Entry source) {
        if(hit==null||route==null||!model.available())return CameraContext.NO_TARGET;
        var hint=model.geometryHint(hit.camera(),source);
        if(hint==null)return CameraContext.UNVERIFIED;
        double along=hit.fromStartMeters();
        if(!Double.isFinite(along)||along<0||along>route.meters(route.size()-1))return CameraContext.OUTSIDE_MODEL;
        var point=route.at(along);
        var ids=model.query(new HeightEvidence.Position(point.latitude(),point.longitude()),0).identities();
        if(ids.isEmpty())return CameraContext.OUTSIDE_MODEL;
        if(ids.size()>1)return CameraContext.MULTIPLE_SURFACES;
        return ids.contains(hint.areaId())?CameraContext.GEOMETRY_MATCH:CameraContext.DIFFERENT_SURFACE;
    }
    private RoadHeightAssessment.Result unknown(RoadHeightAssessment.Reason reason){assessment.reset();return RoadHeightAssessment.Result.unknown(reason,0);}
}
