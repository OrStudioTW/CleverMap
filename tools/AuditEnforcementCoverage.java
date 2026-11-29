import tw.orstudio.clevermap.*;
import java.nio.file.*;
import java.util.*;

/** Lossless export of public bundled records for source coverage comparison. */
class AuditEnforcementCoverage {
    static String safe(String s) { return s.replace('\t',' ').replace('\n',' '); }
    public static void main(String[] args) throws Exception {
        Path assets=Path.of(args[0]);
        var all=new ArrayList<>(CameraData.tsv(Files.readAllBytes(assets.resolve("cameras.tsv"))));
        try(var paths=Files.list(assets.resolve("enforcement"))){
            for(var p:paths.filter(p->p.toString().endsWith(".bin")).sorted().toList())
                all.addAll(CameraData.decodeCache(Files.readAllBytes(p)).cameras());
        }
        System.out.println("id\tkind\tsource\tlat\tlon\taddress\tdescription");
        for(var c:all)System.out.println(c.id()+"\t"+c.kind()+"\t"+c.source()+"\t"+c.point().latitude()+"\t"+c.point().longitude()+"\t"+safe(c.address())+"\t"+safe(c.description()));
    }
}
