package tw.orstudio.clevermap;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;

/** Bind earlier interval/control tests to unchanged production DEX bodies and references. */
class VerifySpeechRefactorDelta {
    public static void main(String[] args)throws Exception {
        var before=DexReader.read(List.of(new File(args[0])),null);var after=DexReader.read(List.of(new File(args[1])),null);
        Set<String> required=new HashSet<>(Set.of("SpeechMode","Settings","AlertPreferences","IntervalData","IntervalSession","NativeIntervalHost","NativeChimeAudio","NativeMergedAudio","NativeAlertHost","ProximityTone","ShortChime","AlertPolicy","AlertSites","RouteMatcher","EnforcementData","CameraRepository","AegisData","ModuleEntry","NativeUi","NativePlaceHost","NativePlaceLayer","NativePointDetails","Host","HostSymbols","MapHost","NativeNavigationHud"));
        if(args.length>3 && args[3].equals("--voice")){required.remove("IntervalSession");required.addAll(Set.of("AlertEngine","PreparedAudio","SpeechTiming","GuidancePolicy","EnforcementSpeech","ApproachMotion","DistanceFormat"));}
        if(args.length>3 && args[3].equals("--junction"))required.addAll(Set.of("PreparedAudio","SpeechTiming","GuidancePolicy","EnforcementSpeech","ApproachMotion","DistanceFormat"));
        List<String> equal=new ArrayList<>();int methods=0;
        for(var entry:before.types.entrySet()) {
            String simple=entry.getKey().replace("Ltw/orstudio/clevermap/","").replace(";","").split("\\$",2)[0];
            if(!entry.getKey().startsWith("Ltw/orstudio/clevermap/")||!required.contains(simple))continue;
            var a=entry.getValue();var b=after.types.get(entry.getKey());if(b==null)throw new AssertionError("Missing "+entry.getKey());
            if(!Objects.equals(a.parent(),b.parent())||!a.interfaces().equals(b.interfaces())||a.flags()!=b.flags()||!a.fields().equals(b.fields()))throw new AssertionError("Type changed "+entry.getKey());
            for(var m:a.methods()) {
                var other=after.declaration(m.ref());if(other==null||!m.hash().equals(other.hash())||!m.refs().equals(other.refs()))throw new AssertionError("Body/ref changed "+m.ref());methods++;
            }
            if(a.methods().size()!=b.methods().size()){
                var additions=b.methods().stream().filter(m->before.declaration(m.ref())==null).toList();
                if(!simple.equals("AlertPolicy")||additions.size()!=1||!additions.get(0).ref().name().equals("anticipate"))throw new AssertionError("Methods changed "+entry.getKey());
            }
            equal.add(entry.getKey());
        }
        try(var a=new ZipFile(args[0]);var b=new ZipFile(args[1])){
            for(String name:List.of("resources.arsc","assets/host-semantics.dat","assets/aegis-catalog.bin"))if(!Arrays.equals(a.getInputStream(a.getEntry(name)).readAllBytes(),b.getInputStream(b.getEntry(name)).readAllBytes()))throw new AssertionError("Resource changed "+name);
        }
        Files.write(Path.of(args[2]),equal);System.out.println("PASS unchanged existing production bodies/references: classes="+equal.size()+" methods="+methods+"; only optional added anticipate method; exact resources/host-semantic/provider assets");
    }
}
