package tw.orstudio.clevermap;

import java.nio.file.*;
import java.util.*;
import java.io.*;

/** Offline export through the same parsers used by the app; no phone/cache access. */
class ExportLocationAuditBaseline {
    public static void main(String[] args) throws Exception {
        Path assets=Path.of(args[0]), destination=Path.of(args[1]);
        List<RouteMatcher.Camera> all=new ArrayList<>(CameraData.tsv(Files.readAllBytes(assets.resolve("cameras.tsv"))));
        try(var files=Files.list(assets.resolve("enforcement"))) {
            for(Path file:files.filter(p->p.toString().endsWith(".bin")).sorted().toList())
                all.addAll(CameraData.decodeCache(Files.readAllBytes(file)).cameras());
        }
        try(var out=Files.newBufferedWriter(destination)) {
            out.write("id,latitude,longitude,address,direction,limit,kind,position,description,source\n");
            for(var r:all) {
                String[] cells={r.id(),Double.toString(r.point().latitude()),Double.toString(r.point().longitude()),
                    r.address(),r.direction(),Integer.toString(r.limit()),r.kind().name(),r.position().name(),r.description(),r.source()};
                out.write(String.join(",",Arrays.stream(cells).map(s->"\""+s.replace("\"","\"\"")+"\"").toList())+"\n");
            }
        }
        System.out.println("Exported "+all.size()+" records through production CameraData parsers.");
        for(var k:RouteMatcher.Kind.values())System.out.println(k+"="+all.stream().filter(c->c.kind()==k).count());
    }
}
