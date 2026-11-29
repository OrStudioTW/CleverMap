import com.android.tools.smali.dexlib2.DexFileFactory;
import com.android.tools.smali.dexlib2.Opcodes;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.*;
import java.util.zip.ZipFile;

class VerifyApk {
    static int checks;
    public static void main(String[] args) throws Exception {
        try (var apk = new ZipFile(args[0])) {
            String metadata = read(apk, "META-INF/xposed/module.prop");
            var properties = new Properties();
            properties.load(new java.io.StringReader(metadata));
            require(properties.getProperty("minApiVersion").equals("102"), "Minimum Xposed API 102");
            require(properties.getProperty("targetApiVersion").equals("102"), "Target Xposed API 102");
            require(read(apk, "META-INF/xposed/java_init.list").trim().equals("tw.orstudio.clevermap.ModuleEntry"), "Modern module entry");
            require(read(apk, "META-INF/xposed/scope.list").trim().equals("com.google.android.apps.maps"), "Maps-only static scope");
            require(apk.getEntry("assets/xposed_init") == null, "No legacy module entry");
            byte[] data = apk.getInputStream(apk.getEntry("assets/cameras.tsv")).readAllBytes();
            require(new String(data, StandardCharsets.UTF_8).lines().count() == 1893, "1893 bundled published points");
            String hash = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(data));
            require(hash.equals("cb8d8d9c1fd60b0142ed4aa8cdb343316fd1908c962abf0e227fa78cb56fbb5e"), "Bundled data matches inspected snapshot");
            Path sources = Path.of("app/src/main/assets/enforcement");
            List<Path> assets;
            try (var paths = Files.list(sources)) { assets = paths.filter(p -> p.toString().endsWith(".bin")).toList(); }
            require(assets.size() == 16, "Sixteen reviewed additional enforcement source streams");
            for (Path asset : assets) {
                String name = "assets/enforcement/" + asset.getFileName();
                require(apk.getEntry(name) != null, "Enforcement asset present: " + name);
                require(Arrays.equals(Files.readAllBytes(asset), apk.getInputStream(apk.getEntry(name)).readAllBytes()), "Exact reviewed enforcement payload: " + name);
            }
            require(Arrays.equals(Files.readAllBytes(Path.of("app/src/main/assets/enforcement-sources.json")),
                    apk.getInputStream(apk.getEntry("assets/enforcement-sources.json")).readAllBytes()), "Exact public source attribution manifest");
            for(String name:List.of("aegis-catalog.bin","aegis-source.json"))
                require(Arrays.equals(Files.readAllBytes(Path.of("app/src/main/assets",name)),
                        apk.getInputStream(Objects.requireNonNull(apk.getEntry("assets/"+name))).readAllBytes()),"Exact prototype provider asset: "+name);
        }
        var dex = DexFileFactory.loadDexContainer(new File(args[0]), Opcodes.getDefault());
        boolean modernEntry = false;
        for (String entry : dex.getDexEntryNames()) for (var cls : dex.getEntry(entry).getDexFile().getClasses()) {
            require(!cls.getType().startsWith("Lde/robv/android/xposed/"), "No legacy API definition: " + cls.getType());
            require(!cls.getType().startsWith("Lio/github/libxposed/"), "API dependency is compileOnly: " + cls.getType());
            if (cls.getType().equals("Ltw/orstudio/clevermap/ModuleEntry;"))
                modernEntry = "Lio/github/libxposed/api/XposedModule;".equals(cls.getSuperclass());
        }
        require(modernEntry, "Entry extends modern XposedModule");
        String manifest = Files.readString(Path.of(args[1]));
        for (String node : List.of("activity", "activity-alias", "service", "receiver", "provider", "uses-permission"))
            require(!manifest.contains("E: " + node + " "), "No manifest component/permission: " + node);
        require(!manifest.contains("android.intent.category.LAUNCHER"), "No external launcher");
        require(manifest.contains("tw.orstudio.clevermap"), "Expected module package");
        System.out.println("PASS " + checks + " APK packaging assertions");
    }
    static String read(ZipFile zip, String path) throws Exception {
        return new String(zip.getInputStream(Objects.requireNonNull(zip.getEntry(path))).readAllBytes(), StandardCharsets.UTF_8);
    }
    static void require(boolean result, String name) {
        if (!result) throw new IllegalStateException("FAIL " + name);
        checks++;
        System.out.println("PASS " + name);
    }
}
