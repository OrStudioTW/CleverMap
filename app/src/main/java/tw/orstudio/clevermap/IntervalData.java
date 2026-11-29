package tw.orstudio.clevermap;

import java.util.*;
import java.util.function.BooleanSupplier;
import static tw.orstudio.clevermap.RouteMatcher.*;

/** Explicit provider endpoints and road geometry only. Reference points never become zones. */
final class IntervalData {
    record Zone(String id,String address,Point start,Point end,double bearing,double endBearing,int limit,
                double declaredMeters,double declaredSeconds,List<Point> corridor,Index index) {}
    record Match(Zone zone,double start,double end) {}
    static List<Zone> select(List<Zone> zones,List<Camera> cameras) {
        Set<String> ids=new HashSet<>();for(var camera:cameras)if(camera.kind()==Kind.SECTION&&camera.position()==Position.START)ids.add(camera.id());
        return zones.stream().filter(z->ids.contains(z.id())).collect(java.util.stream.Collectors.toList());
    }
    static List<Zone> read(AegisData.State state) {
        List<Zone> result=new ArrayList<>();
        for(var entry:state.rows().values()) {
            if(entry.type()<1 || entry.type()>3 || !Arrays.asList(entry.flags().split(";")).contains("AVG"))continue;
            try {
                Map<String,String> parameters=new HashMap<>();for(String part:entry.details().split("\\|")){int split=part.indexOf('=');if(split>0)parameters.put(part.substring(0,split),part.substring(split+1));}
                String[] finish=parameters.getOrDefault("avg_end","").split("@");if(finish.length!=2)continue;
                Point start=new Point(entry.latitude(),entry.longitude()),end=CameraData.point(finish[0],finish[1]);
                double meters=Double.parseDouble(parameters.getOrDefault("avg_len","0"));
                if(!Double.isFinite(meters)||meters<50||meters>100000)continue;
                String path=AegisData.json(entry.wire()).getAsJsonObject().get("j").getAsString();
                String[] raw=path.split("@");if(raw.length<2||raw.length>20000)continue;
                List<Point> points=new ArrayList<>();for(String pair:raw){String[] p=pair.split(",");if(p.length!=2)throw new IllegalArgumentException();points.add(CameraData.point(p[0],p[1]));}
                Index full=new Index(points);double from=full.position(start,0,20),to=full.position(end,from+50,20);
                if(!Double.isFinite(from)||!Double.isFinite(to)||to-from<50||Math.abs(to-from-meters)>Math.max(100,meters*.15))continue;
                List<Point> corridor=full.slice(from,to);Index index=new Index(corridor);
                double seconds=Double.parseDouble(parameters.getOrDefault("avg_sec","0"));
                double endBearing=Double.parseDouble(parameters.getOrDefault("end_angle",Double.toString(entry.bearing())));
                if(!Double.isFinite(seconds)||seconds<0||seconds>86400||!Double.isFinite(endBearing)||endBearing<0||endBearing>360)continue;
                result.add(new Zone("aegis-"+entry.id(),entry.address(),start,end,entry.bearing(),endBearing,entry.limit(),meters,seconds,corridor,index));
            }catch(java.io.IOException|RuntimeException ignored){/* Unsupported raw rows remain in the original catalog. */}
        }
        return List.copyOf(result);
    }
    static List<Match> match(Index route,List<Zone> zones,boolean direction,BooleanSupplier cancelled) {
        List<Match> result=new ArrayList<>();
        for(Zone zone:zones) {
            if(cancelled.getAsBoolean())throw new java.util.concurrent.CancellationException();
            Camera first=new Camera(zone.id,zone.start,zone.address,"方位角"+zone.bearing,zone.limit,Kind.SECTION,Position.START,"","aegis:1");
            Camera last=new Camera(zone.id+"-end",zone.end,zone.address,"方位角"+zone.endBearing,zone.limit,Kind.SECTION,Position.END,"","aegis:1");
            var starts=route.match(List.of(first),20,direction,cancelled);var ends=route.match(List.of(last),20,direction,cancelled);
            for(Hit start:starts)for(Hit end:ends) {
                double length=end.fromStartMeters()-start.fromStartMeters();
                if(length<50||Math.abs(length-zone.declaredMeters)>Math.max(100,zone.declaredMeters*.15))continue;
                Index selected=new Index(route.slice(start.fromStartMeters(),end.fromStartMeters()));
                if(covers(selected,zone.index,cancelled)&&covers(zone.index,selected,cancelled))result.add(new Match(zone,start.fromStartMeters(),end.fromStartMeters()));
            }
            // A route created inside the zone has no original start in its geometry.
            // Verify the actual remaining source road, but use a negative start so the
            // session can only report incomplete entry, never invent a start time.
            if(starts.isEmpty() && !ends.isEmpty()) {
                double entered=zone.index.position(route.point(0),0,20),total=zone.index.meters(zone.index.size()-1);
                if(Double.isFinite(entered) && entered>=50 && entered<=total-50)for(Hit end:ends) {
                    double length=end.fromStartMeters(),remaining=total-entered;
                    if(length<50 || Math.abs(length-remaining)>Math.max(100,remaining*.15))continue;
                    Index selected=new Index(route.slice(0,length)),source=new Index(zone.index.slice(entered,total));
                    if(covers(selected,source,cancelled)&&covers(source,selected,cancelled))result.add(new Match(zone,-entered,length));
                }
            }
        }
        result.sort(Comparator.comparingDouble(Match::start));return List.copyOf(result);
    }
    private static boolean covers(Index a,Index b,BooleanSupplier cancelled) {
        double previous=0,total=a.meters(a.size()-1);
        for(double at=0;at<total+25;at+=25) {
            if(cancelled.getAsBoolean())throw new java.util.concurrent.CancellationException();
            double projected=b.position(a.at(Math.min(at,total)),Math.max(0,previous-20),25);
            if(!Double.isFinite(projected)||projected<previous-20)return false;previous=projected;
        }
        return true;
    }
}
