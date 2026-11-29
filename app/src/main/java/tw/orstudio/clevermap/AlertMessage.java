package tw.orstudio.clevermap;

import java.util.*;

final class AlertMessage {
    static String timingText(RouteMatcher.Camera camera,double remaining,float speed,long sampled,long now,
                             Locale locale,boolean saySpeed,boolean sayState,int stage,AlertPolicy.Mode mode) {
        return timingText(camera,remaining,speed,sampled,now,locale,saySpeed,sayState,stage,mode,false);
    }
    static String timingText(RouteMatcher.Camera camera,double remaining,float speed,long sampled,long now,
                             Locale locale,boolean saySpeed,boolean sayState,int stage,AlertPolicy.Mode mode,boolean junction) {
        if((stage>0 || camera.kind()==RouteMatcher.Kind.SPEED) && (mode==AlertPolicy.Mode.APPROACH || mode==AlertPolicy.Mode.FIRST) && EnforcementSpeech.measuresSpeed(camera) && camera.limit()>0)
            return staged(camera,remaining,Math.max(speed,camera.limit()/3.6f+1),now,now,locale,saySpeed,sayState,stage,mode,junction);
        return staged(camera,remaining,speed,sampled,now,locale,saySpeed,sayState,stage,mode,junction);
    }
    static String staged(RouteMatcher.Camera camera,double remaining,float speed,long sampled,long now,
                         Locale locale,boolean saySpeed,boolean sayState,int stage,AlertPolicy.Mode mode) {
        return staged(camera,remaining,speed,sampled,now,locale,saySpeed,sayState,stage,mode,false);
    }
    static String staged(RouteMatcher.Camera camera,double remaining,float speed,long sampled,long now,
                         Locale locale,boolean saySpeed,boolean sayState,int stage,AlertPolicy.Mode mode,boolean junction) {
        if(mode==AlertPolicy.Mode.RECOVERY)return recovery(camera,speed,sampled,now,locale,false,junction,stage>0);
        if((mode==AlertPolicy.Mode.APPROACH || mode==AlertPolicy.Mode.FIRST) && stage==0)return text(camera,remaining,speed,sampled,now,locale,saySpeed,sayState,junction);
        boolean zh=SpeechTiming.chinese(locale);
        if(!zh && !Set.of("en","eng").contains(locale.getLanguage()))return null;
        if(mode==AlertPolicy.Mode.PASSED)return zh?"通過":"Passed";
        String result=distance(remaining,locale,zh);
        if(stage>0 && (mode==AlertPolicy.Mode.APPROACH || mode==AlertPolicy.Mode.FIRST))
            result=zh?result+stageLabel(camera,true):stageLabel(camera,false)+" in "+result;
        if(mode!=AlertPolicy.Mode.COUNTDOWN && EnforcementSpeech.measuresSpeed(camera)
                && AlertPolicy.speed(speed,sampled,now,camera.limit())==AlertPolicy.SpeedState.OVER)
            result+=zh?"，超速":". Over the limit";
        return result;
    }
    static String recovery(RouteMatcher.Camera camera,float speed,long sampled,long now,Locale locale,boolean brief) {
        return recovery(camera,speed,sampled,now,locale,brief,false);
    }
    static String recovery(RouteMatcher.Camera camera,float speed,long sampled,long now,Locale locale,boolean brief,boolean junction) {
        return recovery(camera,speed,sampled,now,locale,brief,junction,false);
    }
    private static String recovery(RouteMatcher.Camera camera,float speed,long sampled,long now,Locale locale,boolean brief,boolean junction,boolean later) {
        boolean zh=SpeechTiming.chinese(locale);
        if(!zh && !Set.of("en","eng").contains(locale.getLanguage()))return null;
        String name=later?stageLabel(camera,zh):label(camera,zh);
        String result=junction&&JunctionSpeech.supports(camera)?(zh?"前方路口有"+name:name+" at the intersection ahead"):(zh?"前方":"")+name;
        if(!brief && EnforcementSpeech.measuresSpeed(camera) && camera.limit()>0)
            result+=zh?"，速限"+camera.limit():", limit "+camera.limit();
        if(EnforcementSpeech.measuresSpeed(camera) && AlertPolicy.speed(speed,sampled,now,camera.limit())==AlertPolicy.SpeedState.OVER)
            result+=zh?"，超速":". Over the limit";
        return result;
    }
    static String mixed(RouteMatcher.Camera camera,int stage,AlertPolicy.Mode mode,double target,float speed,long sampled,long now,
                        Locale locale,boolean saySpeed,boolean sayState,boolean brief,boolean junction) {
        // Use the same stage content in native guidance and independent gaps. A retry
        // deliberately retains the camera's compact recovery, never an old distance.
        if(mode==AlertPolicy.Mode.RECOVERY)return recovery(camera,speed,sampled,now,locale,brief,junction,stage>0);
        if(stage>0 && (mode==AlertPolicy.Mode.APPROACH || mode==AlertPolicy.Mode.FIRST)
                || (camera.kind()==RouteMatcher.Kind.SPEED || camera.kind()==RouteMatcher.Kind.TECHNOLOGY)
                && (mode==AlertPolicy.Mode.APPROACH || mode==AlertPolicy.Mode.FIRST || mode==AlertPolicy.Mode.COUNTDOWN))
            return staged(camera,target,speed,sampled,now,locale,saySpeed,sayState,stage,mode,junction);
        return recovery(camera,speed,sampled,now,locale,brief,junction);
    }
    private static String junctionLabel(RouteMatcher.Camera camera,boolean zh) {
        return zh?"前方路口有"+label(camera,true):label(camera,false)+" at the intersection ahead";
    }
    private static String distance(double remaining,Locale locale,boolean zh) {
        var quantity=DistanceFormat.quantity(remaining,locale);
        return quantity.number()+(zh?(quantity.kilometers()?"公里":"公尺"):(quantity.kilometers()?" kilometers":" meters"));
    }
    private static String label(RouteMatcher.Camera camera,boolean zh) {
        int moving=AegisData.movingType(camera);
        if(camera.kind()==RouteMatcher.Kind.SPEED && moving>0)return zh?(moving==2?"移動式測速提醒":"測速出沒點"):(moving==2?"Mobile speed enforcement reminder":"Frequent speed enforcement location");
        return switch(camera.kind()) {
            case SPEED -> zh?"測速照相":"Speed camera";
            case TECHNOLOGY -> zh?"科技執法":"Traffic enforcement";
            case SECTION -> switch(camera.position()) {
                case START -> zh?"區間測速起點":"Average speed zone start";
                case END -> zh?"區間測速終點":"Average speed zone end";
                default -> zh?"區間測速參考點":"Average speed enforcement reference";
            };
        };
    }
    private static String stageLabel(RouteMatcher.Camera camera,boolean zh) {
        if(camera.kind()!=RouteMatcher.Kind.SPEED)return label(camera,zh);
        return switch(AegisData.movingType(camera)) {
            case 2 -> zh?"移動式測速提醒":"Mobile speed enforcement reminder";
            case 3 -> zh?"經常出沒點":"Frequent speed enforcement location";
            default -> zh?"固定式":"Fixed speed camera";
        };
    }
    static String text(RouteMatcher.Camera camera,double remaining,float speed,long sampled,long now,
                       Locale locale,boolean saySpeed,boolean sayState) {
        return text(camera,remaining,speed,sampled,now,locale,saySpeed,sayState,false);
    }
    static String text(RouteMatcher.Camera camera,double remaining,float speed,long sampled,long now,
                       Locale locale,boolean saySpeed,boolean sayState,boolean junction) {
        String language=locale.getLanguage();
        boolean zh=Set.of("zh","zho","chi","cmn").contains(language);
        if(!zh && !Set.of("en","eng").contains(language))return null;
        String label=label(camera,zh);
        String distance=distance(remaining,locale,zh);
        String result=junction&&JunctionSpeech.supports(camera)?junctionLabel(camera,zh):zh?"前方"+distance+label:label+" in "+distance;
        if(camera.kind()==RouteMatcher.Kind.TECHNOLOGY) {
            List<String> items=EnforcementSpeech.items(camera.description());
            if(zh && !items.isEmpty())result+="，取締"+String.join("、",items);
            else if(!zh && !items.isEmpty()) {
                var translations=Map.ofEntries(Map.entry("闖紅燈","red light violations"),Map.entry("超速","speeding"),
                        Map.entry("未停讓行人","failure to yield to pedestrians"),Map.entry("不禮讓行人","failure to yield to pedestrians"),
                        Map.entry("違規停車","illegal parking"),Map.entry("違規臨停","illegal stopping"),
                        Map.entry("跨越雙白線","crossing double white lines"),Map.entry("跨越雙黃線","crossing double yellow lines"),
                        Map.entry("未依規定兩段左轉","illegal left turns"),Map.entry("未依規定二段左轉","illegal left turns"),
                        Map.entry("違規迴轉","illegal U turns"),Map.entry("未依規定車道行駛","lane violations"),Map.entry("違規變換車道","illegal lane changes"),
                        Map.entry("噪音","noise violations"),Map.entry("違規左轉","illegal left turns"),
                        Map.entry("車距蒐證","following-distance violations"),Map.entry("攝影蒐證","photographic evidence"));
                result+=", "+String.join(", ",items.stream().map(translations::get).collect(java.util.stream.Collectors.toList()));
            }
        }
        if(camera.kind()==RouteMatcher.Kind.SPEED) {
            // This is the target camera's published limit, never a current-road limit or rounded current speed.
            if(camera.limit()>0)result+=zh?"，速限"+camera.limit()+"公里":", speed limit "+camera.limit()+" kilometers per hour";
            if(AlertPolicy.speed(speed,sampled,now,camera.limit())==AlertPolicy.SpeedState.OVER)
                result+=zh?"，超速":". Over the posted speed limit";
            return result;
        }
        if(EnforcementSpeech.measuresSpeed(camera)) {
            var state=AlertPolicy.speed(speed,sampled,now,camera.limit());
            if(sayState)result+=switch(state) {
                case OVER -> zh?"，超速":". Over the posted speed limit";
                case WITHIN -> zh?"，未超速":". Within the posted speed limit";
                case UNKNOWN -> zh?"，速度狀態無法判斷":". Speed status unavailable";
            };
        }
        return result;
    }
}
