package tw.orstudio.clevermap;

import java.nio.file.*;
import java.util.*;
import java.util.regex.*;

final class ContractRequests {
    final Set<String> types=new TreeSet<>(),members=new TreeSet<>();
    final Map<String,String> aliases=new HashMap<>(Map.of("Context","Landroid/content/Context;","Bundle","Landroid/os/Bundle;",
            "AttributeSet","Landroid/util/AttributeSet;","String","Ljava/lang/String;","CharSequence","Ljava/lang/CharSequence;",
            "List","Ljava/util/List;","View","Landroid/view/View;","Executor","Ljava/util/concurrent/Executor;","Bitmap","Landroid/graphics/Bitmap;"));
    ContractRequests(Path root)throws Exception {
        List<String> sources=new ArrayList<>();try(var files=Files.list(root.resolve("app/src/main/java/tw/orstudio/clevermap"))) {
            for(Path p:files.filter(p->p.toString().endsWith(".java")).toList())sources.add(Files.readString(p));
        }
        for(String source:sources) {
            var names=Pattern.compile("(\\w+)\\s*=\\s*(?:host\\.)?cls\\(\"([^\"]+)\"\\)").matcher(source);
            while(names.find())aliases.put(names.group(1),descriptor(names.group(2)));
            var cls=Pattern.compile("\\bcls\\(\"([^\"]+)\"\\)").matcher(source);while(cls.find())types.add(descriptor(cls.group(1)));
        }
        for(String source:sources)for(String kind:List.of("method","field")) {
            var calls=Pattern.compile("\\b(?:Host\\.)?"+kind+"\\((.*?)\\)(?:\\.get\\(null\\))?[;.]",Pattern.DOTALL).matcher(source);
            while(calls.find()) {
                List<String> p=split(calls.group(1));if(p.size()<3||!p.get(1).startsWith("\""))continue;
                String type=resolve(p.get(2));
                if(kind.equals("method"))type="("+String.join("",p.subList(3,p.size()).stream().map(this::resolve).toList())+")"+type;
                members.add(resolve(p.get(0))+"->"+p.get(1).replace("\"","")+type);
            }
        }
        types.add("Lawkc;");
    }
    String resolve(String expression) {
        String v=expression.trim().replace("host.","");if(v.startsWith("cls(\""))return descriptor(v.substring(5,v.length()-2));
        if(v.endsWith(".class"))v=v.substring(0,v.length()-6);
        if(v.endsWith("[]"))return "["+resolve(v.substring(0,v.length()-2));
        if(v.equals("Locale"))return "Ljava/util/Locale;";
        if(v.equals("HashSet"))return "Ljava/util/HashSet;";
        if(v.equals("MediaPlayer"))return "Landroid/media/MediaPlayer;";
        if(v.equals("android.content.res.Resources"))return "Landroid/content/res/Resources;";
        if(v.equals("java.util.concurrent.atomic.AtomicBoolean"))return "Ljava/util/concurrent/atomic/AtomicBoolean;";
        String primitive=Map.of("void","V","int","I","long","J","boolean","Z","double","D","float","F","Object","Ljava/lang/Object;").get(v);
        if(primitive!=null)return primitive;String result=aliases.get(v);if(result==null)throw new IllegalArgumentException(v);return result;
    }
    static String descriptor(String n){return "L"+n.replace('.','/')+";";}
    static List<String> split(String s) {
        List<String> r=new ArrayList<>();int start=0,depth=0;boolean quote=false;
        for(int i=0;i<s.length();i++){char c=s.charAt(i);if(c=='"')quote=!quote;if(!quote){if(c=='(')depth++;if(c==')')depth--;if(c==','&&depth==0){r.add(s.substring(start,i).trim());start=i+1;}}}
        if(start<s.length())r.add(s.substring(start).trim());return r;
    }
}
