import tw.orstudio.clevermap.*;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Runs the production adapters over exact public downloads before bundling them. */
class PrepareEnforcement {
    public static void main(String[] args) throws Exception {
        Path input = Path.of(args[0]), output = Path.of(args[1]);
        Files.createDirectories(output);
        List<String> report = new ArrayList<>();
        for (String line : Files.readAllLines(input.resolve("selected.tsv"))) {
            String[] f = line.split("\t", -1);
            var source = EnforcementData.source(f[0]);
            byte[] raw = Files.readAllBytes(input.resolve(f[1]));
            try {
                var cameras = EnforcementData.parse(source, raw);
                byte[] cache = CameraData.encode(new CameraData.Dataset(0, CameraData.hash(raw), f[2], f[3], cameras));
                if (!CameraData.decodeCache(cache).cameras().equals(cameras)) throw new AssertionError("Cache round-trip");
                Files.write(output.resolve(source.key() + ".bin"), cache);
                report.add(source.key() + "\t" + cameras.size() + "\t" + cameras.stream().filter(c -> c.kind() == RouteMatcher.Kind.SECTION).count() + "\t" + CameraData.hash(raw));
                System.out.println(report.get(report.size()-1));
            } catch (Exception error) { throw new IllegalStateException("Source " + source.key(), error); }
        }
        Files.write(input.resolve("adapters.tsv"), report, StandardCharsets.UTF_8);
    }
}
