package tw.orstudio.clevermap;

import org.junit.Test;
import org.junit.Rule;
import org.junit.rules.TemporaryFolder;
import java.io.*;
import java.util.*;
import java.util.zip.*;
import static org.junit.Assert.*;

public class HostSymbolsTest {
    @Rule public TemporaryFolder temp=new TemporaryFolder();
    private void zip(File file,String name,byte[] bytes)throws Exception {try(var out=new ZipOutputStream(new FileOutputStream(file))){out.putNextEntry(new ZipEntry(name));out.write(bytes);out.closeEntry();}}
    private File module()throws Exception {
        ByteArrayOutputStream bytes=new ByteArrayOutputStream();try(var out=new GZIPOutputStream(bytes)){DexGraph.write(new DexGraph(),out);}
        File file=temp.newFile("module.apk");zip(file,"assets/host-semantics.dat",bytes.toByteArray());return file;
    }
    @Test public void cacheHitDoesNotRequireKnownVersionOrHash()throws Exception {
        File apk=temp.newFile("arbitrary-future.apk"),module=module(),cache=temp.newFolder();zip(apk,"resource",new byte[]{1});
        assertFalse(HostSymbols.discover(List.of(apk),module,cache).fromCache);
        assertTrue(HostSymbols.discover(List.of(apk),module,cache).fromCache);
    }
    @Test public void installedCodeIdentityChangeInvalidatesCache()throws Exception {
        File apk=temp.newFile("host.apk"),module=module(),cache=temp.newFolder();zip(apk,"resource",new byte[]{1});
        HostSymbols.discover(List.of(apk),module,cache);long modified=apk.lastModified();
        zip(apk,"resource",new byte[]{2,3});assertTrue(apk.setLastModified(modified));
        assertFalse(HostSymbols.discover(List.of(apk),module,cache).fromCache);
        assertTrue(HostSymbols.discover(List.of(apk),module,cache).fromCache);
    }
    @Test public void corruptCacheFallsBackAndReplacesIt()throws Exception {
        File apk=temp.newFile("host.apk"),module=module(),cache=temp.newFolder();zip(apk,"resource",new byte[]{1});
        HostSymbols.discover(List.of(apk),module,cache);
        try(var out=new FileOutputStream(new File(cache,"clevermap-symbols-v1.bin"))){out.write(new byte[]{1,2,3});}
        assertFalse(HostSymbols.discover(List.of(apk),module,cache).fromCache);
        assertTrue(HostSymbols.discover(List.of(apk),module,cache).fromCache);
    }
    @Test public void malformedInstalledDexIsRejected()throws Exception {
        File apk=temp.newFile("broken.apk");zip(apk,"classes.dex",new byte[]{'d','e','x','\n'});
        try{DexReader.read(List.of(apk),Set.of());fail("Malformed DEX accepted");}catch(IOException expected){assertTrue(expected.getMessage().contains("DEX"));}
    }
    @Test public void semanticEvidenceRoundTripPreservesModifiedUtfAndReferences()throws Exception {
        DexGraph g=new DexGraph();var ref=new DexGraph.Ref('S',"","\u0000\ud83d\udcf7","");
        g.add(new DexGraph.Type("Lrole;","Ljava/lang/Object;",List.of(),0,List.of(),List.of(new DexGraph.Member(new DexGraph.Ref('M',"Lrole;","a","()V"),0,"body",-20,List.of(ref)))));
        ByteArrayOutputStream bytes=new ByteArrayOutputStream();DexGraph.write(g,bytes);DexGraph result=DexGraph.read(new ByteArrayInputStream(bytes.toByteArray()));
        assertEquals(g.types,result.types);
    }
}
