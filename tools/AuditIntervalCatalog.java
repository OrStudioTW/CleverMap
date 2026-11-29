package tw.orstudio.clevermap;
import java.nio.file.*;
import java.util.*;

/** Runs the actual production parser/matcher on preserved provider bytes, without a device. */
class AuditIntervalCatalog {
    public static void main(String[] args)throws Exception {
        var state=AegisData.decode(Files.readAllBytes(Path.of(args[0])));var zones=IntervalData.read(state);
        int matches=0,reverse=0;List<String> rows=new ArrayList<>();
        for(var zone:zones){
            var actual=IntervalData.match(new RouteMatcher.Index(zone.corridor()),List.of(zone),false,()->false);
            if(actual.size()!=1)throw new AssertionError("Source corridor match "+zone.id());matches++;
            var backwards=new ArrayList<>(zone.corridor());Collections.reverse(backwards);
            if(!IntervalData.match(new RouteMatcher.Index(backwards),List.of(zone),false,()->false).isEmpty())throw new AssertionError("Reverse accepted "+zone.id());reverse++;
            rows.add(zone.id()+"\t"+zone.address()+"\t"+zone.limit()+"\t"+zone.declaredMeters()+"\t"+zone.corridor().size());
        }
        Files.write(Path.of(args[1]),rows);System.out.println("PASS production catalog: zones="+zones.size()+" forward="+matches+" reverseRejected="+reverse);
    }
}
