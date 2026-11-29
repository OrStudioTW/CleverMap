import com.android.tools.smali.dexlib2.DexFileFactory;
import com.android.tools.smali.dexlib2.Opcodes;
import com.android.tools.smali.dexlib2.iface.*;
import java.io.File;
import java.nio.file.*;
import java.util.*;
import java.util.regex.*;

/** Checks the actual reflection contracts in production source against unmodified DEX. */
class VerifyHost {
    static final Map<String, ClassDef> classes = new HashMap<>();
    static final Map<String, String> aliases = new HashMap<>(Map.of(
            "Context", "Landroid/content/Context;", "Bundle", "Landroid/os/Bundle;",
            "AttributeSet", "Landroid/util/AttributeSet;", "String", "Ljava/lang/String;",
            "CharSequence", "Ljava/lang/CharSequence;", "List", "Ljava/util/List;",
            "View", "Landroid/view/View;", "Executor", "Ljava/util/concurrent/Executor;",
            "Bitmap", "Landroid/graphics/Bitmap;"));
    static int checks;
    public static void main(String[] args) throws Exception {
        var apk = DexFileFactory.loadDexContainer(new File(args[0]), Opcodes.getDefault());
        for (String entry : apk.getDexEntryNames())
            for (var cls : apk.getEntry(entry).getDexFile().getClasses()) classes.put(cls.getType(), cls);
        Path root = Path.of(args[1]);
        Path sources = root.resolve("app/src/main/java/tw/orstudio/clevermap");
        String source = Files.readString(sources.resolve("Host.java"));
        Matcher assignment = Pattern.compile("(\\w+)\\s*=\\s*cls\\(\"([^\"]+)\"\\)").matcher(source);
        while (assignment.find()) aliases.put(assignment.group(1), descriptor(assignment.group(2)));
        for (Path file : Files.list(sources).filter(p -> p.toString().endsWith(".java")).toList()) {
            Matcher names = Pattern.compile("(\\w+)\\s*=\\s*(?:host\\.)?cls\\(\"([^\"]+)\"\\)").matcher(Files.readString(file));
            while (names.find()) aliases.put(names.group(1), descriptor(names.group(2)));
        }
        for (Path file : Files.list(sources).filter(p -> p.toString().endsWith(".java")).toList()) {
            String code = Files.readString(file);
            Matcher localClass = Pattern.compile("Class<\\?>\\s+(\\w+)\\s*=\\s*host\\.cls\\(\"([^\"]+)\"\\)").matcher(code);
            while (localClass.find()) aliases.put(localClass.group(1), descriptor(localClass.group(2)));
            Matcher cls = Pattern.compile("\\bcls\\(\"([^\"]+)\"\\)").matcher(code);
            while (cls.find()) require(classes.containsKey(descriptor(cls.group(1))), "Class " + cls.group(1));
            verifyCalls(code, "method", false);
            verifyCalls(code, "field", true);
        }
        Matcher constructors = Pattern.compile("(\\w+)\\.getConstructor\\(([^)]*)\\)").matcher(source);
        while (constructors.find()) {
            String owner = resolve(constructors.group(1));
            List<String> params = constructors.group(2).isBlank() ? List.of()
                    : split(constructors.group(2)).stream().map(VerifyHost::resolve).toList();
            require(hasMethod(owner, "<init>", params, "V", false), "Constructor " + owner + params);
        }
        for (String name : List.of("awmv", "bhgs", "bhfu"))
            require(hasMethod(descriptor(name), "<init>", List.of(), "V", false), "Public zero-arg " + name);
        require(hasMethod("Lbliz;", "<init>", List.of("Lcnbo;","Lblmt;","Lblja;"), "V", false), "Shared native label builder constructor");
        require(subtype("Laodc;", "Lbhgs;"), "Native route layout constructor ancestry");
        for (String name : List.of("aodc", "bmsd"))
            for (Field field : classes.get(descriptor(name)).getFields())
                require((field.getAccessFlags() & 8) != 0, "Special allocation skips no instance fields: " + field);
        require(subtype("Lawmv;", "Lawkc;"), "Full native Maps settings page ancestry");
        require(subtype("Landroidx/preference/SwitchPreferenceCompat;", "Landroidx/preference/Preference;"), "Native toggle ancestry");
        require((classes.get("Lbmso;").getAccessFlags() & 0x200) != 0, "Native route row is an interface");
        require(hasMethod("Lbmso;", "o", List.of(), "Ljava/lang/CharSequence;", true), "Native route primary text");
        require(hasMethod("Lbmso;", "m", List.of(), "Ljava/lang/CharSequence;", true), "Native route secondary text");
        System.out.println("PASS " + checks + " production reflection/native DEX assertions");
        System.out.println("Static verification only; LSPosed execution, visual rendering and Android Auto remain unverified.");
    }

    static void verifyCalls(String source, String kind, boolean field) {
        Matcher match = Pattern.compile("\\b(?:Host\\.)?" + kind + "\\((.*?)\\)(?:\\.get\\(null\\))?[;.]", Pattern.DOTALL).matcher(source);
        while (match.find()) {
            List<String> parts = split(match.group(1));
            if (parts.size() < 3 || !parts.get(1).startsWith("\"")) continue;
            String owner = resolve(parts.get(0));
            String name = parts.get(1).replace("\"", "");
            String result = resolve(parts.get(2));
            if (field) {
                ClassDef cls = classes.get(owner);
                boolean found = false;
                for (Field candidate : cls.getFields())
                    if (candidate.getName().equals(name) && candidate.getType().equals(result)) found = true;
                require(found, "Field " + owner + "->" + name + ":" + result);
            } else {
                List<String> params = parts.subList(3, parts.size()).stream().map(VerifyHost::resolve).toList();
                require(hasMethod(owner, name, params, result, true), "Method " + owner + "->" + name + params + result);
            }
        }
    }

    static String resolve(String expression) {
        String value = expression.trim().replace("host.", "");
        if (value.startsWith("cls(\"")) return descriptor(value.substring(5, value.length() - 2));
        if (value.endsWith(".class")) value = value.substring(0, value.length() - 6);
        String primitive = Map.of("void", "V", "int", "I", "boolean", "Z", "double", "D", "float", "F").get(value);
        if (value.equals("Object")) return "Ljava/lang/Object;";
        if (primitive != null) return primitive;
        String resolved = aliases.get(value);
        if (resolved == null) throw new IllegalArgumentException("Unknown production expression: " + expression);
        return resolved;
    }

    static List<String> split(String text) {
        List<String> result = new ArrayList<>();
        int start = 0, depth = 0;
        boolean quoted = false;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '"') quoted = !quoted;
            if (!quoted) {
                if (c == '(') depth++;
                if (c == ')') depth--;
                if (c == ',' && depth == 0) { result.add(text.substring(start, i).trim()); start = i + 1; }
            }
        }
        if (start < text.length()) result.add(text.substring(start).trim());
        return result;
    }

    static boolean hasMethod(String owner, String name, List<String> params, String result, boolean inherited) {
        ClassDef cls = classes.get(owner);
        if (cls == null) return false;
        for (Method method : cls.getMethods())
            if (method.getName().equals(name) && method.getReturnType().equals(result)
                    && method.getParameterTypes().stream().map(Object::toString).toList().equals(params)) return true;
        if (inherited) {
            if (hasMethod(cls.getSuperclass(), name, params, result, true)) return true;
            for (String parent : cls.getInterfaces()) if (hasMethod(parent, name, params, result, true)) return true;
        }
        return false;
    }

    static boolean subtype(String type, String expected) {
        if (type.equals(expected)) return true;
        ClassDef cls = classes.get(type);
        return cls != null && cls.getSuperclass() != null && subtype(cls.getSuperclass(), expected);
    }
    static String descriptor(String name) { return "L" + name.replace('.', '/') + ";"; }
    static void require(boolean condition, String message) {
        if (!condition) throw new IllegalStateException("FAIL " + message);
        checks++;
        System.out.println("PASS " + message);
    }
}
