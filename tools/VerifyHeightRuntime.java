import com.android.tools.smali.dexlib2.*;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;

/** Inspect the packaged asset and real DEX entry points, including aapt gzip handling. */
class VerifyHeightRuntime {
    static int checks;
    static void check(boolean value,String message){if(!value)throw new IllegalStateException(message);checks++;}
    public static void main(String[] args)throws Exception {
        try(var zip=new ZipFile(args[0])) {
            var entry=zip.getEntry("assets/road-height-model.dat");check(entry!=null,"Original packed height asset present");
            byte[] packed=zip.getInputStream(entry).readAllBytes();check(Arrays.equals(packed,Files.readAllBytes(Path.of("app/src/main/assets/road-height-model.dat"))),"Height asset byte identity");
            check(zip.getEntry("assets/road-height-model.json")==null&&zip.getEntry("assets/road-height-model.json.gz")==null,"No aapt-expanded alternate name");
            try(var gzip=new GZIPInputStream(new ByteArrayInputStream(packed))){check(gzip.readAllBytes().length>4000000,"Original geometry payload readable");}
        }
        var dex=DexFileFactory.loadDexContainer(new File(args[0]),Opcodes.getDefault());Set<String> classes=new HashSet<>();
        for(String name:dex.getDexEntryNames())for(var cls:dex.getEntry(name).getDexFile().getClasses())classes.add(cls.getType());
        for(String name:List.of("RoadHeightAssessment","RoadHeightModel","RoadHeightSession","HeightEvidence$Position"))check(classes.contains("Ltw/orstudio/clevermap/"+name+";"),"Production height class "+name);
        check(classes.stream().noneMatch(s->s.contains("RoadHeightModelTest")||s.contains("RoadHeightAssessmentTest")||s.contains("HeightMetadataInstrumentation")),"No synthetic road-level fixture shipped in production DEX");
        System.out.println("PASS "+checks+" height-runtime APK assertions");
    }
}
