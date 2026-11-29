package tw.orstudio.clevermap;

import java.util.*;

/** Independent evidence gates. A declared datum or estimated accuracy never certifies a road level. */
final class RoadHeightAssessment {
    enum Reason { INACTIVE, LOADING, NO_MODEL, NO_FIX, STALE, MOCK, POSITION_UNCERTAIN, NO_SURFACES,
        DATUM_UNVERIFIED, QUALITY_UNVERIFIED, COVERAGE_UNVERIFIED, CALIBRATION_UNVERIFIED,
        MULTIPLE_OR_NO_FIT, ROUTE_CONFLICT, TEMPORAL_HOLD, CAMERA_UNVERIFIED, REACHABLE, DIFFERENT_VERIFIED_ROAD }
    record Surface(String id,double low,double high,double error) {
        boolean valid(){return id!=null&&!id.isEmpty()&&Double.isFinite(low)&&Double.isFinite(high)&&low<=high;}
    }
    record Proof(String modelVersion,boolean datumVerified,boolean qualityVerified,boolean coverageComplete,
                 boolean horizontalEnvelopeVerified,boolean independentCalibration,String calibrationVersion,long expiresAtMillis,
                 double offset,double offsetError,double mount,double mountError,double deviceEnvelope) {}
    record Input(long generation,long fixSequence,long sampledAtMillis,long nowMillis,boolean mocked,double height,
                 double vertical68,boolean routeFresh,Set<String> routeSurfaces,List<Surface> surfaces,Proof proof) {
        Input {routeSurfaces=Set.copyOf(routeSurfaces);surfaces=List.copyOf(surfaces);}
    }
    record Result(Reason reason,String surface,int candidates,boolean keepReminder) {
        static Result unknown(Reason reason,int candidates){return new Result(reason,"",candidates,true);}
        @Override public String toString(){return "RoadHeight[reason="+reason+", candidates="+candidates+", keepReminder="+keepReminder+"]";}
    }
    private long generation=Long.MIN_VALUE,lastSequence=-1,since=-1,lastStamp=-1;
    private String version="",stable="";
    private Result last=Result.unknown(Reason.INACTIVE,0);
    void reset(){generation=Long.MIN_VALUE;version="";lastSequence=-1;lastStamp=-1;since=-1;stable="";last=Result.unknown(Reason.INACTIVE,0);}
    private Result unknown(Reason reason,int count){stable="";since=-1;return last=Result.unknown(reason,count);}
    Result evaluate(Input input) {
        var p=input.proof();int count=input.surfaces().size();
        if(p==null)return unknown(Reason.NO_MODEL,count);
        if(input.generation()!=generation||!Objects.equals(version,p.modelVersion())) {
            reset();generation=input.generation();version=p.modelVersion();
        }
        // Expiry and quality are checked even if the same observation is inspected again.
        if(input.sampledAtMillis()<0||input.nowMillis()<input.sampledAtMillis()||input.nowMillis()-input.sampledAtMillis()>3000||!input.routeFresh())return unknown(Reason.STALE,count);
        if(input.mocked())return unknown(Reason.MOCK,count);
        if(count<2||input.surfaces().stream().anyMatch(s->!s.valid())||input.surfaces().stream().map(Surface::id).distinct().count()!=count)return unknown(Reason.NO_SURFACES,count);
        if(!p.datumVerified())return unknown(Reason.DATUM_UNVERIFIED,count);
        if(!p.qualityVerified())return unknown(Reason.QUALITY_UNVERIFIED,count);
        if(!p.coverageComplete()||!p.horizontalEnvelopeVerified())return unknown(Reason.COVERAGE_UNVERIFIED,count);
        if(!p.independentCalibration()||!Objects.equals(p.calibrationVersion(),p.modelVersion())||input.nowMillis()>p.expiresAtMillis())return unknown(Reason.CALIBRATION_UNVERIFIED,count);
        double[] errors={p.deviceEnvelope(),p.offsetError(),p.mountError()};
        for(double error:errors)if(!Double.isFinite(error)||error<0)return unknown(Reason.QUALITY_UNVERIFIED,count);
        if(!Double.isFinite(input.vertical68())||input.vertical68()<0||input.vertical68()>p.deviceEnvelope()
                ||input.surfaces().stream().anyMatch(s->!Double.isFinite(s.error())||s.error()<0))return unknown(Reason.QUALITY_UNVERIFIED,count);
        if(!Double.isFinite(input.height())||!Double.isFinite(p.offset())||!Double.isFinite(p.mount()))return unknown(Reason.CALIBRATION_UNVERIFIED,count);
        double road=input.height()-p.offset()-p.mount(),radius=p.deviceEnvelope()+p.offsetError()+p.mountError();
        var fits=input.surfaces().stream().filter(s->road+radius>=s.low()-s.error()&&road-radius<=s.high()+s.error()).collect(java.util.stream.Collectors.toList());
        if(fits.size()!=1)return unknown(Reason.MULTIPLE_OR_NO_FIT,count);
        String found=fits.get(0).id();
        if(!input.routeSurfaces().equals(Set.of(found)))return unknown(Reason.ROUTE_CONFLICT,count);
        if(input.fixSequence()<lastSequence||input.sampledAtMillis()<lastStamp)return unknown(Reason.STALE,count);
        if(input.fixSequence()==lastSequence)return last;
        lastSequence=input.fixSequence();lastStamp=input.sampledAtMillis();
        if(!stable.equals(found)){stable=found;since=input.sampledAtMillis();}
        // A consistency hold is only an extra veto, never an accuracy multiplier.
        return last=new Result(input.sampledAtMillis()-since<2000?Reason.TEMPORAL_HOLD:Reason.CAMERA_UNVERIFIED,found,count,true);
    }
    static Result camera(Result level,String cameraSurface,boolean physicalBindingVerified,boolean futureCoverageVerified,
                         Set<String> futureRouteSurfaces,boolean transition) {
        if(level.reason()!=Reason.CAMERA_UNVERIFIED||!physicalBindingVerified||cameraSurface==null||cameraSurface.isEmpty())return level;
        if(transition||!futureCoverageVerified||futureRouteSurfaces.contains(cameraSurface)||futureRouteSurfaces.size()!=1)
            return new Result(Reason.REACHABLE,level.surface(),level.candidates(),true);
        return new Result(Reason.DIFFERENT_VERIFIED_ROAD,level.surface(),level.candidates(),false);
    }
}
