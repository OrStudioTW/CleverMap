import tw.orstudio.clevermap.*;
import java.nio.file.*;
import java.util.*;

/** Synthetic public-geography workload only; never a live navigation acceptance claim. */
class RoutePerformance {
    public static void main(String[] args) throws Exception {
        boolean indexed = args.length > 0 && args[0].equals("indexed");
        java.lang.reflect.Method baselineMatch = null, baselinePosition = null;
        if (!indexed) {
            // Compile the frozen, test-only 0.3 oracle alongside this tool. Never benchmark
            // today's compatibility wrapper and mislabel its index rebuilding as the old code.
            Class<?> baseline = Class.forName("tw.orstudio.clevermap.BruteForceRoute");
            baselineMatch = baseline.getDeclaredMethod("match",List.class,List.class,double.class,boolean.class);
            baselinePosition = baseline.getDeclaredMethod("position",List.class,RouteMatcher.Point.class,double.class,double.class);
            baselineMatch.setAccessible(true); baselinePosition.setAccessible(true);
        }
        int count = 40001, steps = 600;
        List<RouteMatcher.Point> route = new ArrayList<>(count);
        for (int i = 0; i < count; i++) route.add(new RouteMatcher.Point(23 + 1.45 * i / (count - 1), 120.2 + .002 * Math.sin(i * .002)));
        List<RouteMatcher.Camera> cameras = new ArrayList<>(CameraData.tsv(Files.readAllBytes(Path.of("app/src/main/assets/cameras.tsv"))));
        try (var files = Files.list(Path.of("app/src/main/assets/enforcement"))) {
            for (Path file : files.filter(p -> p.toString().endsWith(".bin")).toList()) cameras.addAll(CameraData.decodeCache(Files.readAllBytes(file)).cameras());
        }
        for (int i=0;i<8;i++) {
            if (indexed) RouteMatcher.match(route.subList(0,1001),cameras,30,true);
            else baselineMatch.invoke(null,route.subList(0,1001),cameras,30.0,true);
        }
        Object index = null;
        java.lang.reflect.Method query = null;
        long buildStart=System.nanoTime();
        if (indexed) {
            index=Class.forName("tw.orstudio.clevermap.RouteMatcher$Index").getConstructor(List.class).newInstance(route);
            query=index.getClass().getMethod("position",RouteMatcher.Point.class,double.class,double.class);
        }
        long buildNanos=System.nanoTime()-buildStart;
        long matchStart=System.nanoTime();
        var hits = index == null ? (List<?>) baselineMatch.invoke(null,route,cameras,30.0,true)
                : (List<?>) index.getClass().getMethod("match",List.class,double.class,boolean.class).invoke(index,cameras,30.0,true);
        long matchNanos=System.nanoTime()-matchStart;
        long start=System.nanoTime(); double minimum=0, checksum=0;
        for(int i=0;i<steps;i++) {
            var p=route.get((int)((long)i*(count-1)/steps));
            double distance=index==null?(double)baselinePosition.invoke(null,route,p,minimum,75.0):(double)query.invoke(index,p,minimum,75.0);
            if(!Double.isFinite(distance))throw new AssertionError("Lost step anchor");
            minimum=distance;checksum+=distance;
        }
        System.out.printf(Locale.ROOT,"{\"mode\":\"%s\",\"synthetic\":true,\"vertices\":%d,\"steps\":%d,\"cameras\":%d,\"routeMeters\":%.1f,\"indexMs\":%.3f,\"matchingMs\":%.3f,\"stepFallbackMs\":%.3f,\"hits\":%d,\"stepChecksum\":%.3f}%n",
                index==null?"baseline":"indexed",count,steps,cameras.size(),RouteMatcher.cumulative(route)[count-1],buildNanos/1e6,matchNanos/1e6,(System.nanoTime()-start)/1e6,hits.size(),checksum);
    }
}
