package tw.orstudio.clevermap;

import java.util.*;

/** Selected-route distances and native current-road limit are deliberately independent. */
final class NavigationHudModel {
    static final int[] DISPLAY_DISTANCES={100,150,200,300,400,500,800,1000,1500,2000,3000,5000};
    static int displayDistance(String value) {
        try{int meters=Integer.parseInt(value);for(int choice:DISPLAY_DISTANCES)if(meters==choice)return meters;}
        catch(NumberFormatException ignored){}
        return 1000;
    }
    static boolean within(RouteMatcher.Hit hit,double progress,int meters) {
        double remaining=hit==null?Double.NaN:hit.fromStartMeters()-progress;
        return Double.isFinite(remaining) && remaining>0 && remaining<=meters;
    }
    static RouteMatcher.Hit nearest(List<RouteMatcher.Hit> hits,double progress) {
        if(!Double.isFinite(progress))return null;
        return hits.stream().filter(h->Double.isFinite(h.fromStartMeters()) && h.fromStartMeters()>progress)
                .min(Comparator.comparingDouble(RouteMatcher.Hit::fromStartMeters)).orElse(null);
    }
    static boolean fresh(float speed,long sampled,long now) {
        return Float.isFinite(speed) && speed>=0 && sampled>=0 && now>=sampled && now-sampled<=3000;
    }
    record SpeedText(String speed,String unit,String units) {}
    static boolean over(SpeedText current,String limit) {
        if(current.units().equals("UNKNOWN") || limit.isEmpty())return false;
        try{return Integer.parseInt(limit)>0 && Integer.parseInt(current.speed())>Integer.parseInt(limit);}
        catch(NumberFormatException ignored){return false;}
    }
    static boolean over(RouteMatcher.Camera camera,SpeedText current,String limit) {
        return camera!=null && (camera.kind()!=RouteMatcher.Kind.TECHNOLOGY || EnforcementSpeech.measuresSpeed(camera))
                && over(current,limit);
    }
    static SpeedText nativeSpeed(List<String> text) {
        String speed="—",unit="",units="UNKNOWN";
        for(String raw:text) {
            String value=raw.replaceAll("[\\u200e\\u200f\\u202a-\\u202e\\u2066-\\u2069]","").trim();
            if(!value.isEmpty() && value.codePointCount(0,value.length())<=3 && value.codePoints().allMatch(Character::isDigit))speed=value;
            String compact=value.toLowerCase(Locale.ROOT).replace(" ","");
            if(Set.of("km/h","kmh","kph").contains(compact) || value.contains("公里") || value.contains("千米")) {
                unit=value;units="KILOMETERS";
            } else if(Set.of("mph","mi/h").contains(compact) || value.contains("英里")) {
                unit=value;units="MILES";
            }
        }
        return new SpeedText(speed,unit,units);
    }
    static String enforcementLimit(RouteMatcher.Camera camera,String units) {
        if(camera==null || camera.limit()<=0 || camera.limit()>300)return "";
        return switch(units) {
            case "KILOMETERS"->Integer.toString(camera.limit());
            case "MILES"->Long.toString(Math.round(camera.limit()/1.609344));
            default->"";
        };
    }
    enum EnforcementIcon { DISTANCE,FIXED,FREQUENT,SECTION,TECHNOLOGY,RED_LIGHT,LEFT_TURN,PARKING,NOISE,VIDEO }
    static EnforcementIcon icon(RouteMatcher.Camera camera) {
        if(camera==null)return null;
        if(camera.kind()==RouteMatcher.Kind.SECTION)return EnforcementIcon.SECTION;
        if(EnforcementDetails.flags(camera).contains("AVG"))return EnforcementIcon.SECTION;
        var items=EnforcementDetails.items(camera);
        if(EnforcementDetails.multiple(camera))return EnforcementIcon.TECHNOLOGY;
        if(items.size()==1)return switch(items.get(0)) {
            case RED_LIGHT->EnforcementIcon.RED_LIGHT;
            case LEFT_TURN->EnforcementIcon.LEFT_TURN;
            case DISTANCE->EnforcementIcon.DISTANCE;
            case PARKING->EnforcementIcon.PARKING;
            case NOISE->EnforcementIcon.NOISE;
            case VIDEO->EnforcementIcon.VIDEO;
        };
        if(camera.kind()==RouteMatcher.Kind.TECHNOLOGY)return EnforcementIcon.TECHNOLOGY;
        return AegisData.movingType(camera)>0?EnforcementIcon.FREQUENT:EnforcementIcon.FIXED;
    }
    record BadgeBounds(float left,float top,float diameter,float bottomCenterX,float bottomCenterY) {
        float width(){return diameter*1.24f;}
        float right(){return left+width();}
        float bottom(){return bottomCenterY+width()/2;}
        float upperCenterY(){return bottomCenterY-width()*.92f;}
        float distanceNumberY(){return upperCenterY()-width()*.94f-diameter*1.10f;}
        float distanceUnitY(){return upperCenterY()-width()*.59f-diameter*1.10f;}
        float iconCenterY(){return upperCenterY()-diameter*1.08f;}
        float iconSize(){return diameter;}
    }
    static BadgeBounds badgeBounds(float left,float top,float width,float height) {
        float diameter=Math.min(width,height),cx=left+width/2,cy=top+height/2;
        float capsuleWidth=diameter*1.24f;
        return new BadgeBounds(cx-capsuleWidth/2,cy-capsuleWidth*2.22f-diameter*1.10f,diameter,cx,cy);
    }
    static List<RouteMatcher.Hit> upcoming(List<RouteMatcher.Hit> hits,double progress) {
        if(!Double.isFinite(progress))return List.of();
        var nearest=new EnumMap<RouteMatcher.Kind,RouteMatcher.Hit>(RouteMatcher.Kind.class);
        for(var hit:hits)if(hit.fromStartMeters()>progress && Double.isFinite(hit.fromStartMeters()))
            nearest.merge(hit.camera().kind(),hit,(a,b)->a.fromStartMeters()<=b.fromStartMeters()?a:b);
        return Arrays.stream(RouteMatcher.Kind.values()).map(nearest::get).filter(Objects::nonNull).collect(java.util.stream.Collectors.toList());
    }
    static double limitKph(int value,String units) {
        if(value<=0 || value>300)return Double.NaN;
        return switch(units) {case "KILOMETERS"->value;case "MILES"->value*1.609344;default->Double.NaN;};
    }
    static boolean over(float speed,long sampled,long now,double limit) {
        return Double.isFinite(limit) && limit>0 && Float.isFinite(speed) && speed>=0
                && sampled>=0 && now>=sampled && now-sampled<=3000 && speed*3.6>limit+.001;
    }
}
