package tw.orstudio.clevermap;

import java.nio.file.*;
import java.util.*;
import java.util.zip.*;
import java.io.*;

/** Verify the production provider against each real installed-code sample. */
class VerifyNativeVoice {
    public static void main(String[] args)throws Exception {
        DexGraph template;
        try(var in=new GZIPInputStream(Files.newInputStream(Path.of(args[0],"app/src/main/assets/host-semantics.dat")))){template=DexGraph.read(in);}
        var target=DexReader.read(List.of(new File(args[1])),template.hashes.keySet(),ResourceNames.of(new File(args[1])));
        var resolver=new SymbolResolver(template,target);resolver.resolve();
        var configuration=VoiceContract.find(target,resolver.types.get("Lbmim;"));
        if(configuration==null)throw new IllegalStateException("Voice request Locale provider unresolved");
        var nativeType=target.types.get(resolver.types.get("Lbmim;"));
        if(nativeType.methods().stream().noneMatch(m->(m.flags()&8)!=0 && m.refs().contains(configuration.locale())))
            throw new IllegalStateException("Locale getter is not used in native network request construction");
        var symbols=HostSymbols.from(template,target,resolver);
        var methods=HostSymbols.class.getDeclaredField("methods");methods.setAccessible(true);
        var fields=HostSymbols.class.getDeclaredField("fields");fields.setAccessible(true);
        if(!((Map<?,?>)methods.get(symbols)).containsKey("@nativeVoiceLocale") || !((Map<?,?>)fields.get(symbols)).containsKey("@nativeVoiceConfiguration"))throw new IllegalStateException("Production voice contract not indexed");
        if(resolver.members.get("Lbnay;->a(Lbnax;Lbnat;)V")==null || resolver.members.get("Lbnay;->b(JLbnat;)V")==null)
            throw new IllegalStateException("Native started/finished callback unresolved");
        if(resolver.members.get("Lbnau;->j()J")==null)throw new IllegalStateException("Prepared audio duration unresolved");
        var independent=DexReader.read(List.of(new File(args[1])),null,ResourceNames.of(new File(args[1])));
        boolean milliseconds=independent.types.values().stream().filter(t->independent.subtype(t.name(),resolver.types.get("Lbnau;")))
                .flatMap(t->t.methods().stream()).anyMatch(m->m.ref().type().equals("()J") && m.refs().stream()
                        .anyMatch(r->r.owner().equals("Landroid/media/MediaPlayer;") && r.name().equals("getDuration") && r.type().equals("()I")));
        if(!milliseconds)throw new IllegalStateException("Native duration milliseconds not supported by MediaPlayer contract");
        System.out.println("PASS 6 native voice provider/callback/duration checks "+configuration);
    }
}
