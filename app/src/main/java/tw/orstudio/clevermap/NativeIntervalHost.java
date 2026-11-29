package tw.orstudio.clevermap;

import java.lang.reflect.*;
import java.util.*;

/** Own native road-path handles. Does not recolor or mutate Maps' selected route. */
final class NativeIntervalHost {
    private final Method options,finishOptions,feature,flag,variant,encoding,layer,renderer,builder,style,lineStyle,points,line,encode,count,
            copy,finish,show,worldPoint;
    final Method release;
    private final Field defaultLayer,instance,bits,coordinates,pointCount,startCap,endCap,join,offset,order;
    private final Constructor<?> styleConstructor;
    private final Object polyline;
    private final int mask;
    NativeIntervalHost(Host host)throws ReflectiveOperationException {
        Class<?> nativeOptions=host.cls("bjxm"),optionBuilder=host.cls("bjxl"),nativeRenderer=host.cls("buia"),nativeBuilder=host.cls("blhk"),nativeStyle=host.cls("blni"),nativeHandle=host.cls("bjxk");
        options=host.method(nativeOptions,"a",optionBuilder);
        finishOptions=host.method(optionBuilder,"a",nativeOptions);
        feature=host.method(host.cls("bjwk"),"aa",host.cls("bknc"));
        flag=host.method(host.cls("bknc"),"C",boolean.class);
        variant=host.method(host.cls("bknc"),"I",boolean.class);
        encoding=host.method(optionBuilder,"c",void.class,boolean.class);
        layer=host.method(host.cls("akfr"),"hA",void.class,optionBuilder,host.cls("bjwa"));
        defaultLayer=host.field(host.cls("bjwa"),"a",host.cls("bjwa"));
        renderer=host.method(host.cls("bjwk"),"ag",nativeRenderer);
        builder=host.method(nativeRenderer,"g",nativeBuilder,nativeOptions);
        style=host.method(host.cls("ydr"),"d",host.cls("chxf"),int.class,nativeStyle,int[].class,int[].class,int[].class);
        polyline=Arrays.stream(nativeStyle.getEnumConstants()).filter(v->((Enum<?>)v).name().equals("POLYLINE")).findFirst().orElseThrow(()->new NoSuchFieldException("Native polyline style"));
        styleConstructor=host.cls("blgj").getConstructor(host.cls("chxf"));
        lineStyle=host.method(nativeBuilder,"e",host.cls("cnbo"),host.cls("bjwn"));
        worldPoint=host.method(host.cls("bjpk"),"F",host.cls("bjpk"),double.class,double.class);
        line=host.method(host.cls("bjpp"),"r",host.cls("bjpp"),List.class);
        points=host.method(host.cls("bjpp"),"z",List.class);
        encode=host.method(host.cls("akfr"),"hw",host.cls("cnaq"),List.class);
        count=host.method(host.cls("bjpp"),"g",int.class);
        copy=host.method(host.cls("cnbm"),"copyOnWrite",void.class);
        instance=host.field(host.cls("cnbm"),"instance",host.cls("cnbu"));
        Class<?> path=host.cls("chwp");
        bits=host.field(path,"b",int.class);coordinates=host.field(path,"c",host.cls("cnaq"));pointCount=host.field(path,"d",int.class);
        startCap=host.field(path,"h",int.class);endCap=host.field(path,"i",int.class);join=host.field(path,"j",int.class);
        offset=host.field(path,"p",int.class);order=host.field(path,"q",int.class);
        mask=host.symbols.presence("chwp","c")|host.symbols.presence("chwp","d")|host.symbols.presence("chwp","h")
                |host.symbols.presence("chwp","i")|host.symbols.presence("chwp","j")|host.symbols.presence("chwp","p")|host.symbols.presence("chwp","q");
        finish=host.method(nativeBuilder,"h",nativeHandle);
        show=host.method(nativeHandle,"d",void.class);release=host.method(nativeHandle,"c",void.class);
    }
    Object create(Object controller,List<RouteMatcher.Point> corridor,int color)throws ReflectiveOperationException {
        Object setup=options.invoke(null),flags=feature.invoke(controller);encoding.invoke(setup,flag.invoke(flags));
        if(!(boolean)variant.invoke(flags))layer.invoke(null,setup,defaultLayer.get(null));
        Object nativeBuilder=builder.invoke(renderer.invoke(controller),finishOptions.invoke(setup));
        Object paint=styleConstructor.newInstance(style.invoke(null,color,polyline,new int[]{2,2,2,3},new int[]{3,3,3,4},new int[]{0,4,8,16}));
        Object part=lineStyle.invoke(nativeBuilder,paint);List<Object> vertices=new ArrayList<>(corridor.size());
        for(var point:corridor)vertices.add(worldPoint.invoke(null,point.latitude(),point.longitude()));
        Object path=line.invoke(null,vertices);copy.invoke(part);Object value=instance.get(part);
        coordinates.set(value,encode.invoke(null,points.invoke(path)));pointCount.setInt(value,(int)count.invoke(path));
        startCap.setInt(value,1);endCap.setInt(value,1);join.setInt(value,0);offset.setInt(value,0);order.setInt(value,0);
        bits.setInt(value,bits.getInt(value)|mask);
        Object handle=finish.invoke(nativeBuilder);
        try{show.invoke(handle);return handle;}catch(ReflectiveOperationException|RuntimeException error){try{release.invoke(handle);}catch(ReflectiveOperationException|RuntimeException ignored){}throw error;}
    }
}
