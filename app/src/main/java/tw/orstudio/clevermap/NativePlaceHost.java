package tw.orstudio.clevermap;

import android.graphics.Bitmap;
import java.lang.reflect.*;
import java.util.Arrays;

/** Optional, inspected point-label API. Never injects a native traffic-report/event model. */
final class NativePlaceHost {
    final Method factory, builder, bitmapStyle, worldPoint, coordinate, createBuilder, build, copyOnWrite, part, addPart, finish, show, release;
    final Field options, proto, instance, sharedStyles, sharedFactory, anchorDefault, contentDefault, pointDefault;
    final Field anchorCoordinate, anchorPosition, anchorBits, pointAnchor, pointContent, pointBits, pointPriority;
    final Constructor<?> labelBuilder;
    final int center;
    final int anchorMask,pointMask;

    NativePlaceHost(Host host) throws ReflectiveOperationException {
        factory = host.method(host.cls("bjwk"), "ai", host.cls("cags"));
        builder = host.method(host.cls("cags"), "w", host.cls("bliz"), host.cls("bjyi"));
        bitmapStyle = host.method(host.cls("cagw"), "cb", host.cls("bjwn"), Bitmap.class);
        worldPoint = host.method(host.cls("bjpk"), "F", host.cls("bjpk"), double.class, double.class);
        coordinate = host.method(host.cls("d"), "y", host.cls("chsj"), host.cls("bjpk"));
        createBuilder = host.method(host.cls("cnbu"), "createBuilder", host.cls("cnbm"));
        build = host.method(host.cls("cnbm"), "build", host.cls("cnbu"));
        copyOnWrite = host.method(host.cls("cnbm"), "copyOnWrite", void.class);
        instance = host.field(host.cls("cnbm"), "instance", host.cls("cnbu"));
        options = host.field(host.cls("bjyi"), "a", host.cls("bjyi"));
        proto = host.field(host.cls("bliz"), "b", host.cls("cnbo"));
        sharedStyles = host.field(host.cls("bliz"), "c", host.cls("blmt"));
        sharedFactory = host.field(host.cls("bliz"), "a", host.cls("blja"));
        labelBuilder = host.cls("bliz").getConstructor(host.cls("cnbo"), host.cls("blmt"), host.cls("blja"));
        anchorDefault = host.field(host.cls("chsi"), "a", host.cls("chsi"));
        contentDefault = host.field(host.cls("chvu"), "a", host.cls("chvu"));
        pointDefault = host.field(host.cls("chvz"), "a", host.cls("chvz"));
        anchorCoordinate = host.field(host.cls("chsi"), "c", host.cls("chsj"));
        anchorPosition = host.field(host.cls("chsi"), "d", int.class);
        anchorBits = host.field(host.cls("chsi"), "b", int.class);
        pointAnchor = host.field(host.cls("chvz"), "h", host.cls("chsi"));
        pointContent = host.field(host.cls("chvz"), "e", host.cls("chvu"));
        pointBits = host.field(host.cls("chvz"), "b", int.class);
        pointPriority = host.field(host.cls("chvz"), "l", int.class);
        Object anchor = Arrays.stream(host.cls("chsh").getEnumConstants())
                .filter(v -> ((Enum<?>) v).name().equals("CENTER")).findFirst()
                .orElseThrow(() -> new NoSuchFieldException("Native label center anchor"));
        center = host.field(host.cls("chsh"), "j", int.class).getInt(anchor);
        part = host.method(host.cls("bliz"), "b", host.cls("cnbo"), host.cls("bjwn"));
        addPart = host.method(host.cls("cnbo"), "ai", void.class, host.cls("cnbo"));
        finish = host.method(host.cls("bliz"), "d", Object.class);
        show = host.method(host.cls("bpap"), "j", void.class);
        release = host.method(host.cls("bpap"), "i", void.class);
        anchorMask=host.symbols.presence("chsi","c")|host.symbols.presence("chsi","d");
        pointMask=host.symbols.presence("chvz","e")|host.symbols.presence("chvz","h")|host.symbols.presence("chvz","l");
    }

    Object session(Object controller) throws ReflectiveOperationException {
        // All labels in this session share blmt/blke style resources and the native renderer dispatch.
        return builder.invoke(factory.invoke(controller),options.get(null));
    }
    Object style(Bitmap bitmap) throws ReflectiveOperationException { return bitmapStyle.invoke(null,bitmap); }
    Object create(Object seed, Object style, OwnedPlaces.Place place) throws ReflectiveOperationException {
        Object pointBuilder = createBuilder.invoke(pointDefault.get(null));
        Object label = labelBuilder.newInstance(pointBuilder,sharedStyles.get(seed),sharedFactory.get(seed));
        Object content = createBuilder.invoke(contentDefault.get(null));
        addPart.invoke(content,part.invoke(label,style));
        Object anchor = createBuilder.invoke(anchorDefault.get(null));
        copyOnWrite.invoke(anchor);
        Object anchorValue = instance.get(anchor);
        Object point = worldPoint.invoke(null,place.point().latitude(),place.point().longitude());
        anchorCoordinate.set(anchorValue,coordinate.invoke(null,point));
        anchorPosition.setInt(anchorValue,center);
        anchorBits.setInt(anchorValue,anchorBits.getInt(anchorValue) | anchorMask);
        copyOnWrite.invoke(pointBuilder);
        Object value = instance.get(pointBuilder);
        pointContent.set(value,build.invoke(content));
        pointAnchor.set(value,build.invoke(anchor));
        // Native ajpv uses 32766/32767 for normal/selected place pins. Keep those above
        // enforcement labels, while giving reminders precedence over ordinary map text.
        pointPriority.setInt(value,32765);
        pointBits.setInt(value,pointBits.getInt(value) | pointMask);
        Object handle = finish.invoke(label);
        try { show.invoke(handle); return handle; }
        catch (ReflectiveOperationException error) {
            try { release.invoke(handle); } catch (ReflectiveOperationException cleanup) { error.addSuppressed(cleanup); }
            throw error;
        }
    }
}
