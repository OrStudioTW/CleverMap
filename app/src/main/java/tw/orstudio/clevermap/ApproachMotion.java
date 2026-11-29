package tw.orstudio.clevermap;

import java.util.ArrayDeque;

/** Short route-progress window corrects lagging speed samples; never used as spoken speed. */
final class ApproachMotion {
    private record Sample(long time,double progress) {}
    private final ArrayDeque<Sample> samples=new ArrayDeque<>();
    private long generation=Long.MIN_VALUE;
    private long observedAt=-1;
    private double velocity;
    void update(long token,boolean active,double progress,long now) {
        update(token,active,progress,now,now);
    }
    void update(long token,boolean active,double progress,long sampled,long now) {
        if(token!=generation || !active || sampled<0 || now<sampled || now-sampled>3000) {
            samples.clear();velocity=0;generation=token;observedAt=-1;
        }
        if(!active || sampled<0 || now<sampled || now-sampled>3000 || sampled==observedAt || sampled<observedAt)return;
        observedAt=sampled;
        Sample last=samples.peekLast();
        if(token!=generation || !active || !Double.isFinite(progress) || last!=null &&
                (now<last.time || now-last.time>4000 || progress<last.progress-10 || progress>last.progress+100)) {
            samples.clear();velocity=0;generation=token;
        }
        if(!active || !Double.isFinite(progress))return;
        samples.addLast(new Sample(now,progress));
        while(samples.size()>1 && now-samples.peekFirst().time>3000)samples.removeFirst();
        Sample first=samples.peekFirst();long elapsed=now-first.time;
        if(elapsed>=1500){double measured=(progress-first.progress)*1000/elapsed;velocity=measured>=0 && measured<=60?measured:0;}
    }
    double velocity(double nativeSpeed){return Math.max(Math.max(0,nativeSpeed),velocity);}
}
