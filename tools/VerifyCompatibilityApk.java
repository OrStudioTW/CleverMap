import com.android.tools.smali.dexlib2.*;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;

/** Catch packaging changes (including aapt's automatic .gz asset expansion) before delivery. */
class VerifyCompatibilityApk {
    static int checks;
    static void require(boolean value,String name){if(!value)throw new IllegalStateException("FAIL "+name);checks++;}
    public static void main(String[] args)throws Exception {
        try(ZipFile zip=new ZipFile(args[0])) {
            var entry=zip.getEntry("assets/host-semantics.dat");require(entry!=null,"semantic evidence asset present under runtime name");
            byte[] bytes=zip.getInputStream(entry).readAllBytes();require(Arrays.equals(bytes,Files.readAllBytes(Path.of("app/src/main/assets/host-semantics.dat"))),"evidence not transformed by aapt");
            try(var in=new DataInputStream(new GZIPInputStream(new ByteArrayInputStream(bytes)))) {
                require(in.readInt()==0x434d5331,"valid evidence magic");require(in.readInt()>70,"role and helper evidence readable");
            }
        }
        var container=DexFileFactory.loadDexContainer(new File(args[0]),Opcodes.getDefault());Set<String> classes=new HashSet<>();
        for(String entry:container.getDexEntryNames())for(var cls:container.getEntry(entry).getDexFile().getClasses())classes.add(cls.getType());
        for(String name:List.of("DexReader","DexGraph","CodeDigest","ProtoRegisters","ProtoSchema","SymbolResolver","HostSymbols"))require(classes.contains("Ltw/orstudio/clevermap/"+name+";"),"production compatibility class "+name);
        require(classes.stream().noneMatch(n->n.startsWith("Lorg/luckypray/")||n.startsWith("Lcom/android/tools/smali/")),"no desktop/native scanner dependency bundled");
        System.out.println("PASS "+checks+" compatibility APK assertions");
    }
}
