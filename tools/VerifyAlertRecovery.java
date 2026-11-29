package tw.orstudio.clevermap;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;

/** Inspect the shipped DEX and resource payloads using the current production DEX reader. */
class VerifyAlertRecovery {
    static int checks;
    static void check(boolean value,String label){if(!value)throw new IllegalStateException(label);checks++;}
    public static void main(String[] args)throws Exception {
        File apk=new File(args[0]);DexGraph graph=DexReader.read(List.of(apk),null,id->null);
        for(var type:graph.types.values()) {
            check(!type.name().startsWith("Lde/robv/android/xposed/"),"no legacy API definition");
            check(!type.name().startsWith("Lio/github/libxposed/"),"API is compileOnly");
            check(!type.name().contains("MockDrive"),"no simulation helper");
            check(type.methods().stream().noneMatch(m->m.ref().name().startsWith("testInterrupt") || m.ref().name().equals("testOwns")),"no collision probe");
        }
        var module=graph.types.get("Ltw/orstudio/clevermap/ModuleEntry;");
        check(module!=null && module.parent().equals("Lio/github/libxposed/api/XposedModule;"),"API102 module entry");
        var logger=module.methods().stream().filter(m->m.ref().name().equals("voiceDebug")).findFirst().orElseThrow();
        check(logger.refs().stream().anyMatch(r->r.name().equals("log")),"detailed events use framework logger");
        check(logger.refs().stream().anyMatch(r->r.name().equals("voiceDebug") && r.owner().contains("Settings")),"framework logger gated by saved switch");
        var mode=graph.types.get("Ltw/orstudio/clevermap/AlertPolicy$Mode;");
        check(mode.fields().stream().anyMatch(m->m.ref().name().equals("RECOVERY")),"recovery mode shipped");
        try(var z=new ZipFile(apk);var old=new ZipFile(args[1])) {
            var p=new Properties();p.load(z.getInputStream(z.getEntry("META-INF/xposed/module.prop")));
            check(p.getProperty("minApiVersion").equals("102") && p.getProperty("targetApiVersion").equals("102"),"API102 metadata");
            check(new String(z.getInputStream(z.getEntry("META-INF/xposed/scope.list")).readAllBytes()).trim().equals("com.google.android.apps.maps"),"Maps only scope");
            for(var e:Collections.list(old.entries()))if(e.getName().startsWith("assets/")) {
                byte[] previous=old.getInputStream(e).readAllBytes(),current=z.getInputStream(z.getEntry(e.getName())).readAllBytes();
                if(e.getName().equals("assets/host-semantics.dat") && args.length>3 && args[3].equals("--updated-semantics")) {
                    check(!Arrays.equals(previous,current),"new native contracts regenerate semantic evidence");
                    try(var stream=new java.util.zip.GZIPInputStream(new ByteArrayInputStream(current))) {
                        var template=DexGraph.read(stream);check(template.types.containsKey("Lbmzi;") && template.types.containsKey("Lbnbf;"),"native sound-mode semantic roles present");
                    }
                } else check(Arrays.equals(previous,current),"original data and semantic asset preserved");
            }
            check(z.stream().noneMatch(e->e.getName().endsWith(".ogg") || e.getName().endsWith(".wav")),"no duplicated alert audio");
        }
        String manifest=Files.readString(Path.of(args[2]));
        for(String node:List.of("activity","activity-alias","service","receiver","provider","uses-permission"))check(!manifest.contains("E: "+node+" "),"no extra component or permission");
        System.out.println("PASS "+checks+" repair APK assertions");
    }
}
