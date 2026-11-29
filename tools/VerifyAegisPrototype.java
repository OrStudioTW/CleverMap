package tw.orstudio.clevermap;

import java.nio.file.*;
import java.util.*;
import java.io.*;
import com.google.gson.*;

/** Desktop production-code verification; --live performs one read-only provider request. */
class VerifyAegisPrototype {
    public static void main(String[] args)throws Exception {
        Path root=Path.of(args[0]),out=Path.of(args[1]);Files.createDirectories(out);
        var state=AegisData.decode(Files.readAllBytes(root.resolve("app/src/main/assets/aegis-catalog.bin")));
        var points=AegisData.cameras(state,true);var fixed=AegisData.cameras(state,false);
        List<RouteMatcher.Camera> official=new ArrayList<>(CameraData.tsv(Files.readAllBytes(root.resolve("app/src/main/assets/cameras.tsv"))));
        try(var files=Files.list(root.resolve("app/src/main/assets/enforcement"))) {
            for(Path p:files.filter(p->p.toString().endsWith(".bin")).sorted().toList())official.addAll(CameraData.decodeCache(Files.readAllBytes(p)).cameras());
        }
        long start=System.nanoTime();var audit=AegisAudit.inspect(points,official);long ms=(System.nanoTime()-start)/1000000;
        JsonObject result=new JsonObject();result.addProperty("cursor",state.cursor());result.addProperty("rawRecords",state.rows().size());
        result.addProperty("mappedPoints",points.size());result.addProperty("fixedMappedPoints",fixed.size());result.addProperty("officialRecords",official.size());
        result.addProperty("auditMissingCandidates",audit.missing());result.addProperty("auditLimitCandidates",audit.limitConflicts());result.addProperty("desktopAuditMs",ms);
        result.addProperty("noiseMapped",points.stream().filter(c->c.description().contains("噪音取締")).count());
        result.addProperty("intervalStarts",points.stream().filter(c->c.position()==RouteMatcher.Position.START).count());
        result.addProperty("intervalEnds",points.stream().filter(c->c.position()==RouteMatcher.Position.END).count());
        result.addProperty("intervalReferences",points.stream().filter(c->c.position()==RouteMatcher.Position.REFERENCE).count());
        List<RouteMatcher.Point> route=new ArrayList<>();for(int i=0;i<40001;i++)route.add(new RouteMatcher.Point(23+1.45*i/40000,120.2+.002*Math.sin(i*.002)));
        long routeStart=System.nanoTime();var index=new RouteMatcher.Index(route);var hits=index.match(points,30,true);double minimum=0;
        for(int i=0;i<600;i++){minimum=index.position(route.get((int)((long)i*40000/600)),minimum,75);if(!Double.isFinite(minimum))throw new AssertionError("Lost synthetic step");}
        result.addProperty("syntheticRouteVertices",40001);result.addProperty("syntheticSteps",600);result.addProperty("syntheticMatches",hits.size());
        result.addProperty("desktopSyntheticRouteMs",(System.nanoTime()-routeStart)/1000000);
        if(args.length>2&&args[2].equals("--live")) {
            Path client=out.resolve("prototype-client-id.txt");
            if(!Files.exists(client))Files.writeString(client,UUID.randomUUID().toString().replace("-","").substring(0,16));
            var next=AegisClient.update(state,Files.readString(client));
            if(next.cursor()<state.cursor()||next.checkedAt()<=0)throw new AssertionError("Live check state");
            byte[] bytes=AegisData.encode(next);var restored=AegisData.decode(bytes);
            if(!AegisData.cameras(next,true).equals(AegisData.cameras(restored,true)))throw new AssertionError("Live persistence");
            Files.write(out.resolve("verified-live-cache.bin"),bytes);result.addProperty("liveSuccess",true);
            result.addProperty("liveCursor",next.cursor());result.addProperty("liveCheckedAt",next.checkedAt());result.addProperty("liveRecordCount",next.rows().size());
        }
        Files.writeString(out.resolve("production-proof.json"),new GsonBuilder().setPrettyPrinting().create().toJson(result)+"\n");
        System.out.println(result);System.out.println("PASS production catalog/audit"+(args.length>2?"/live-update/cache":""));
    }
}
