package tw.orstudio.clevermap;

import java.lang.reflect.*;
import java.util.Arrays;

/** Optional map contracts; failure must not disable the working native settings page. */
final class MapHost {
    final Method attach, detach, buildState, controller, optionalValue, surfaceContains;
    final Field surface, route, selectedLine, routeVisible;
    final Method travelMode;
    final Object directions, navigation;

    MapHost(Host host) throws ReflectiveOperationException {
        Class<?> container = host.cls("com.google.android.apps.gmm.base.views.map.MapViewContainer");
        attach = host.method(container, "onAttachedToWindow", void.class);
        detach = host.method(container, "onDetachedFromWindow", void.class);
        controller = host.method(container, "g", host.cls("bjwk"));
        // MapState (ampm) is the shared source consumed by the native mobility map observer.
        // Its builder is independent of the optional experimental MobilityMapState feature flag.
        buildState = host.method(host.cls("apnt"), "g", host.cls("ampm"));
        surface = host.field(host.cls("ampm"), "a", host.cls("bwgj"));
        route = host.field(host.cls("ampm"), "b", host.cls("bwgj"));
        selectedLine = host.field(host.cls("ampl"), "a", host.cls("bjpp"));
        routeVisible = host.field(host.cls("ampl"), "b", boolean.class);
        travelMode = host.method(host.cls("ampl"), "a", host.cls("ckbl"));
        optionalValue = host.method(host.cls("bwgj"), "g", Object.class);
        Class<?> surfaces = host.cls("amqg");
        surfaceContains = host.method(surfaces, "a", boolean.class, surfaces);
        directions = Arrays.stream(surfaces.getEnumConstants()).filter(v -> ((Enum<?>) v).name().equals("DIRECTIONS"))
                .findFirst().orElseThrow(() -> new NoSuchFieldException("Directions surface"));
        navigation = Arrays.stream(surfaces.getEnumConstants()).filter(v -> ((Enum<?>) v).name().equals("NAVIGATION"))
                .findFirst().orElseThrow(() -> new NoSuchFieldException("Navigation surface"));
    }
}
