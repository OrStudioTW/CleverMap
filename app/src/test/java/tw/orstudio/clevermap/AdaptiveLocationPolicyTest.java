package tw.orstudio.clevermap;
import org.junit.Test;
import static org.junit.Assert.*;
public class AdaptiveLocationPolicyTest {
    static LocationFixes.Snapshot fix(double interval,int count,LocationFixes.Quality quality){return new LocationFixes.Snapshot(3,0,0,0,0,quality==LocationFixes.Quality.LOW?80:3,interval,interval,count,false,quality);}
    static AdaptiveLocationPolicy.Input input(long gen,boolean active,String target,double remain,double progress,long at,float speed){return new AdaptiveLocationPolicy.Input(gen,active,target,remain,progress,at,speed,at);}
    static AdaptiveLocationPolicy.Decision move(AdaptiveLocationPolicy p,double remain,float speed,LocationFixes.Snapshot f){p.update(input(1,true,"a",remain+10,0,1000,speed),f,1000);return p.update(input(1,true,"a",remain,10,2000,speed),f,2000);}
    @Test public void farApproachAndNearSelectDifferentDemand(){
        var f=fix(1000,2,LocationFixes.Quality.GOOD);
        assertEquals(AdaptiveLocationPolicy.Mode.NORMAL,move(new AdaptiveLocationPolicy(),900,10,f).mode());
        var a=move(new AdaptiveLocationPolicy(),400,10,f);assertEquals(500,a.requestMillis());assertEquals(250,a.reminderMillis());
        var n=move(new AdaptiveLocationPolicy(),140,10,f);assertEquals(250,n.requestMillis());assertEquals(100,n.reminderMillis());
    }
    @Test public void highSpeedUsesTimeToArrivalBeforeDistanceThreshold(){
        var f=fix(1000,2,LocationFixes.Quality.GOOD);
        assertEquals(500,move(new AdaptiveLocationPolicy(),900,33.333f,f).requestMillis());
        assertEquals(250,move(new AdaptiveLocationPolicy(),300,33.333f,f).requestMillis());
    }
    @Test public void stationaryBackwardsJumpAndStaleNativeNeverBoost(){
        var f=fix(1000,2,LocationFixes.Quality.GOOD);assertEquals(0,move(new AdaptiveLocationPolicy(),50,0,f).requestMillis());
        for(double next:new double[]{-10,200}){var p=new AdaptiveLocationPolicy();p.update(input(1,true,"a",100,0,1000,10),f,1000);assertEquals(0,p.update(input(1,true,"a",90,next,2000,10),f,2000).requestMillis());}
        var p=new AdaptiveLocationPolicy();move(p,140,10,f);assertEquals(0,p.update(input(1,true,"a",140,10,2000,10),f,5001).requestMillis());
    }
    @Test public void repeatedPollOfSameProgressNeverInventsClosing(){
        var p=new AdaptiveLocationPolicy();var f=fix(1000,2,LocationFixes.Quality.GOOD);
        for(int now=1000;now<4000;now+=100)assertEquals(0,p.update(input(1,true,"a",100,0,1000,10),f,now).requestMillis());
    }
    @Test public void missingFixOrRateKeepsOriginalDemandAndPolling(){
        var unknown=move(new AdaptiveLocationPolicy(),100,10,fix(-1,0,LocationFixes.Quality.UNKNOWN));assertEquals(0,unknown.requestMillis());assertEquals(250,unknown.reminderMillis());
        assertEquals(0,move(new AdaptiveLocationPolicy(),100,10,fix(1000,1,LocationFixes.Quality.GOOD)).requestMillis());
    }
    @Test public void alreadyFastGoodFixesDoNotAddDemandButPoorAccuracyCan(){
        assertEquals(0,move(new AdaptiveLocationPolicy(),100,10,fix(200,4,LocationFixes.Quality.GOOD)).requestMillis());
        assertEquals(250,move(new AdaptiveLocationPolicy(),100,10,fix(200,4,LocationFixes.Quality.LOW)).requestMillis());
    }
    @Test public void successfulBoostDoesNotOscillateWhenItsOwnDeliveryBecomesFast(){
        var p=new AdaptiveLocationPolicy();move(p,140,10,fix(1000,2,LocationFixes.Quality.GOOD));
        assertEquals(250,p.update(input(1,true,"a",130,20,3000,10),fix(200,4,LocationFixes.Quality.GOOD),3000).requestMillis());
    }
    @Test public void downgradeNeedsWiderExitAndStableTime(){
        var p=new AdaptiveLocationPolicy();var f=fix(1000,2,LocationFixes.Quality.GOOD);move(p,400,50,f);
        assertEquals(AdaptiveLocationPolicy.Mode.NEAR,p.update(input(1,true,"a",390,20,3000,10),f,3000).mode());
        assertEquals(AdaptiveLocationPolicy.Mode.NEAR,p.update(input(1,true,"a",380,30,4000,10),f,4000).mode());
        assertEquals(AdaptiveLocationPolicy.Mode.APPROACH,p.update(input(1,true,"a",370,40,5000,10),f,5000).mode());
    }
    @Test public void targetRouteOffAndStaleFixReleaseDemand(){
        var f=fix(1000,2,LocationFixes.Quality.GOOD);var p=new AdaptiveLocationPolicy();move(p,100,10,f);
        assertEquals(0,p.update(input(1,true,"b",100,20,3000,10),f,3000).requestMillis());
        assertEquals(0,p.update(input(2,true,"b",100,30,4000,10),f,4000).requestMillis());
        move(p,100,10,f);assertEquals(0,p.update(input(1,true,"a",90,20,3000,10),fix(1000,2,LocationFixes.Quality.STALE),3000).requestMillis());
        assertEquals(AdaptiveLocationPolicy.Mode.OFF,p.update(input(1,false,"a",80,30,4000,10),f,4000).mode());
    }
}
