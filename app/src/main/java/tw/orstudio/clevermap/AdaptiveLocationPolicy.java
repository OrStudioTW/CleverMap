package tw.orstudio.clevermap;

/** Native route progress selects the target. Raw fixes only qualify timing and extra demand. */
final class AdaptiveLocationPolicy {
    enum Mode { OFF, NORMAL, APPROACH, NEAR }
    record Input(long generation,boolean active,String target,double remaining,double progress,long progressAt,
                 float speed,long speedAt) {}
    record Decision(Mode mode,long requestMillis,int reminderMillis,String reason) {}
    private long generation=Long.MIN_VALUE,lastProgressAt=-1,lastMoveAt=-1,downgradeAt=-1;
    private String target="";
    private double lastProgress=Double.NaN,anchor=Double.NaN;
    private Mode mode=Mode.OFF;
    private boolean demand;
    Decision update(Input input,LocationFixes.Snapshot fix,long now) {
        if(input.generation()!=generation || !input.target().equals(target) || !input.active()) {
            generation=input.generation();target=input.target();lastProgressAt=lastMoveAt=downgradeAt=-1;
            lastProgress=anchor=Double.NaN;mode=input.active()?Mode.NORMAL:Mode.OFF;demand=false;
        }
        if(!input.active())return new Decision(Mode.OFF,0,250,"OFF");
        boolean valid=Double.isFinite(input.progress()) && input.progressAt()>=0 && now>=input.progressAt() && now-input.progressAt()<=3000
                && NavigationHudModel.fresh(input.speed(),input.speedAt(),now);
        boolean jump=false;
        if(valid && input.progressAt()!=lastProgressAt) {
            double delta=input.progress()-lastProgress;
            jump=Double.isFinite(lastProgress) && (delta<-.5 || delta>100 || input.progressAt()<lastProgressAt);
            if(jump || !Double.isFinite(anchor)){anchor=input.progress();lastMoveAt=-1;}
            else if(input.progress()-anchor>=1){lastMoveAt=input.progressAt();anchor=input.progress();}
            lastProgress=input.progress();lastProgressAt=input.progressAt();
        }
        boolean moving=valid && !jump && input.speed()>=.5 && lastMoveAt>=0 && now>=lastMoveAt && now-lastMoveAt<=3000;
        if(!moving || input.target().isEmpty() || !Double.isFinite(input.remaining()) || input.remaining()<=0) {
            mode=Mode.NORMAL;demand=false;downgradeAt=-1;
            if(!valid || input.speed()<.5 || jump)lastMoveAt=-1;
            return new Decision(mode,0,250,!valid?"NATIVE_STALE":jump?"PROGRESS_JUMP":"NOT_APPROACHING");
        }
        double ttc=input.remaining()/input.speed();
        Mode candidate=ttc<=10||input.remaining()<=150?Mode.NEAR:ttc<=30||input.remaining()<=500?Mode.APPROACH:Mode.NORMAL;
        if(candidate.ordinal()>mode.ordinal()){mode=candidate;downgradeAt=-1;}
        else {
            boolean exit=mode==Mode.NEAR?ttc>15&&input.remaining()>200:mode==Mode.APPROACH&&ttc>45&&input.remaining()>650;
            if(exit){if(downgradeAt<0)downgradeAt=now;if(now-downgradeAt>=2000){mode=candidate;downgradeAt=-1;}}
            else downgradeAt=-1;
        }
        if(mode==Mode.NORMAL){demand=false;return new Decision(mode,0,250,"FAR");}
        if(!fix.fresh()){demand=false;return new Decision(mode,0,250,"WAITING_FIX");}
        long period=mode==Mode.NEAR?250:500;
        // Measure at least two actual fix intervals first. Keep a successful request until leaving
        // this approach, rather than disabling it because its own updates became faster.
        if(fix.intervals()>=2 && (fix.meanFixMillis()>period*1.1 || fix.quality()==LocationFixes.Quality.LOW))demand=true;
        return new Decision(mode,demand?period:0,mode==Mode.NEAR?100:250,demand?"BOOST":fix.intervals()<2?"OBSERVING":"ALREADY_FAST");
    }
}
