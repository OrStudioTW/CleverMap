package tw.orstudio.clevermap;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.function.IntFunction;

/** Desktop names exported by SDK aapt2 dump resources --no-values; runtime uses host Resources. */
final class ResourceNames {
    static IntFunction<String> of(File apk)throws IOException {
        Map<Integer,String> names=new HashMap<>();Path path=apk.toPath().resolveSibling("resources-names.tsv");
        for(String line:Files.readAllLines(path)){String[] pair=line.split("\t",2);if(pair.length==2)names.put((int)Long.decode(pair[0]).longValue(),pair[1]);}
        return names::get;
    }
}
