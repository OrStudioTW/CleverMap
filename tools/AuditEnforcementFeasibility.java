import tw.orstudio.clevermap.*;
import java.nio.file.*;
import java.util.*;

/** Read the shipped public dataset without changing adapters, assets or update state. */
class AuditEnforcementFeasibility {
    public static void main(String[] args) throws Exception {
        Path assets = Path.of(args[0]);
        var all = new ArrayList<>(CameraData.tsv(Files.readAllBytes(assets.resolve("cameras.tsv"))));
        try (var files = Files.list(assets.resolve("enforcement"))) {
            for (Path path : files.filter(p -> p.toString().endsWith(".bin")).sorted().toList())
                all.addAll(CameraData.decodeCache(Files.readAllBytes(path)).cameras());
        }
        Map<String, int[]> bySource = new TreeMap<>();
        Map<String, List<RouteMatcher.Camera>> pairs = new TreeMap<>();
        int techSpeed = 0;
        for (var camera : all) {
            int[] counts = bySource.computeIfAbsent(camera.source(), k -> new int[6]);
            counts[camera.kind().ordinal()]++;
            if (camera.kind() == RouteMatcher.Kind.TECHNOLOGY) {
                if (camera.description().isBlank()) counts[3]++;
                if (camera.limit() > 0) counts[4]++;
                if (camera.description().contains("超速")) { techSpeed++; counts[5]++; }
            }
            if (camera.position() == RouteMatcher.Position.START || camera.position() == RouteMatcher.Position.END)
                pairs.computeIfAbsent(camera.id().substring(0, camera.id().lastIndexOf(':')), k -> new ArrayList<>()).add(camera);
        }
        for (var entry : bySource.entrySet())
            System.out.println("SOURCE " + entry.getKey() + " " + Arrays.toString(entry.getValue()));
        for (var entry : pairs.entrySet()) {
            var cameras = entry.getValue();
            if (cameras.size() != 2 || cameras.stream().map(RouteMatcher.Camera::position).distinct().count() != 2)
                throw new IllegalStateException("Non-pair in published endpoints");
        }
        System.out.println("TOTAL records=" + all.size() + " completeEndpointPairs=" + pairs.size()
                + " technologyRecordsMentioningSpeeding=" + techSpeed);
        System.out.println("Columns: speed,technology,section,technologyEmptyDescription,technologyHasNumericLimit,technologyMentionsSpeeding.");
        System.out.println("Counts are source records, not unique devices or full text-to-speech coverage.");
    }
}
