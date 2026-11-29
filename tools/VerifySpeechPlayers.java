package tw.orstudio.clevermap;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.GZIPInputStream;

/** Validate the new speech-wrapper field paths against each real APK and independent decoding. */
class VerifySpeechPlayers {
    static int checks;
    static void check(boolean value,String name){if(!value)throw new AssertionError(name);checks++;}
    public static void main(String[] args)throws Exception {
        DexGraph template;try(var in=new GZIPInputStream(Files.newInputStream(Path.of(args[0],"app/src/main/assets/host-semantics.dat")))){template=DexGraph.read(in);}
        var graph=DexReader.read(List.of(new File(args[1])),template.hashes.keySet(),ResourceNames.of(new File(args[1])));
        var resolver=new SymbolResolver(template,graph);resolver.resolve();var independent=DexlibGraph.read(new File(args[1]));
        var play=resolver.members.get("Lbnau;->d(Lbnas;)V");var duration=resolver.members.get("Lbnau;->j()J");
        var fields=new ArrayList<>(SpeechPlayerContract.delegates(graph,play,duration));check(!fields.isEmpty()&&fields.size()<=8,"bounded real typed-wrapper paths");
        var players=SpeechPlayerContract.players(graph,play,duration);check(!players.isEmpty()&&players.size()<=8,"bounded native leaf player paths");fields.addAll(players);
        var parts=SpeechPlayerContract.components(graph,play,duration);check(!parts.isEmpty()&&parts.size()<=8,"bounded typed composite paths");fields.addAll(parts);
        for(var field:fields) {
            var owner=graph.types.get(field.owner());var actual=independent.declaration(field);
            check(actual!=null&&actual.ref().type().equals(field.type())&&(actual.flags()&8)==0,"independent instance child field");
            check(graph.subtype(field.type().startsWith("[L")?field.type().substring(1):field.type(),play.owner())||field.type().equals("Landroid/media/MediaPlayer;"),"typed prepared child or verified native leaf player");
            for(var method:owner.methods())if(method.ref().name().equals(play.name())&&method.ref().type().equals(play.type()) || method.ref().name().equals(duration.name())&&method.ref().type().equals(duration.type())) {
                var other=independent.declaration(method.ref());check(other!=null&&other.hash().equals(method.hash())&&other.refs().equals(method.refs()),"independent forwarding body and references");
            }
            System.out.println("Verified typed native speech child "+field.key());
        }
        System.out.println("PASS "+checks+" independent speech-wrapper APK assertions; paths="+fields.size());
    }
}
