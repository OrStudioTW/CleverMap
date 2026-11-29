import jadx.api.*;
import java.io.File;
import java.nio.file.*;
import java.util.*;

class DecompileSelected {
    public static void main(String[] args) throws Exception {
        var options = new JadxArgs();
        options.setInputFiles(List.of(new File(args[0])));
        options.setSkipResources(true);
        options.setThreadsCount(2);
        options.setInlineMethods(false);
        options.setInlineAnonymousClasses(false);
        options.setMoveInnerClasses(false);
        options.setShowInconsistentCode(true);
        var wanted = new HashSet<>(Arrays.asList(args[2].split(",")));
        Path output = Path.of(args[1]);
        Files.createDirectories(output);
        try (var jadx = new JadxDecompiler(options)) {
            jadx.load();
            for (var cls : jadx.getClasses()) {
                if (!wanted.remove(cls.getRawName())) continue;
                Files.writeString(output.resolve(cls.getRawName().replace('.', '_') + ".java"), cls.getCode());
                System.out.println("Saved " + cls.getRawName());
            }
        }
        if (!wanted.isEmpty()) throw new IllegalStateException("Missing classes: " + wanted);
    }
}
