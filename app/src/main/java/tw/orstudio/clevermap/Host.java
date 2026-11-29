package tw.orstudio.clevermap;

import android.graphics.Bitmap;

import android.content.Context;
import android.os.Bundle;
import android.util.AttributeSet;
import java.lang.reflect.*;
import java.util.List;

/** Inspected native contracts, resolved before exposing any entry. No version-number gate. */
final class Host {
    final ClassLoader loader;
    final HostSymbols symbols;
    final Class<?> fragment, baseFragment, preference, group, manager, toggle, category, change;
    Class<?> stepModel, layout, model, children, itemPair;
    final Method initializePage, pageTitle, openPage, setArguments, context, createScreen, setScreen;
    final Method setTitle, setSummary, setKey, addPreference, setChecked, setChangeListener;
    Method prepareRoute, buildSteps, routeOff, routeCruise, publishGuided, attachBottom, notifyModel;
    Method selectedRoutes, selectedRoute, getPoints, latitude, longitude, detailBitmap;
    Field routeMode;
    Method routeListMode;
    final Field arguments, pageManager, persistent, menu;
    Field polyline, listItems;
    Method itemModel;
    Field itemLayout, stepIndex, stepVertex, stepCoordinate, rawStep, wrappedStep;
    final Constructor<?> preferenceConstructor, toggleConstructor, categoryConstructor;
    Constructor<?> pairConstructor;
    final Class<?> click;
    final Method setClickListener,setSelectable;

    Host(ClassLoader loader,HostSymbols symbols) throws ReflectiveOperationException {
        this.loader = loader;this.symbols=symbols;
        fragment = cls("awmv");
        baseFragment = cls("bj");
        preference = cls("androidx.preference.Preference");
        group = cls("androidx.preference.PreferenceGroup");
        manager = cls("isz");
        toggle = cls("androidx.preference.SwitchPreferenceCompat");
        category = cls("androidx.preference.PreferenceCategory");
        change = cls("isg");
        initializePage = method(fragment, "g", void.class, Bundle.class, String.class);
        pageTitle = method(fragment, "aW", String.class);
        openPage = method(cls("aurj"), "bJ", void.class, cls("nxh"), baseFragment);
        setArguments = method(baseFragment, "rj", void.class, Bundle.class);
        context = method(baseFragment, "C", Context.class);
        arguments = field(baseFragment, "m", Bundle.class);
        pageManager = field(cls("isr"), "b", manager);
        createScreen = method(manager, "e", cls("androidx.preference.PreferenceScreen"), Context.class);
        setScreen = method(cls("isr"), "rA", void.class, cls("androidx.preference.PreferenceScreen"));
        setTitle = method(preference, "R", void.class, CharSequence.class);
        setSummary = method(preference, "n", void.class, CharSequence.class);
        setKey = method(preference, "J", void.class, String.class);
        persistent = field(preference, "g", boolean.class);
        addPreference = method(group, "ai", void.class, preference);
        setChecked = method(cls("androidx.preference.TwoStatePreference"), "k", void.class, boolean.class);
        setChangeListener = method(preference, "K", void.class, change);
        preferenceConstructor = preference.getConstructor(Context.class);
        toggleConstructor = toggle.getConstructor(Context.class);
        categoryConstructor = category.getConstructor(Context.class, AttributeSet.class);
        click=cls("ish");
        setClickListener=method(preference,"L",void.class,click);
        setSelectable=method(preference,"N",void.class,boolean.class);
        attachBottom = method(cls("buyf"), "onAttachedToWindow", void.class);
        menu = field(cls("buyf"), "a", cls("buxv"));
        if(!cls("awkc").isAssignableFrom(fragment))throw new NoSuchMethodException("Native Maps settings ancestry");
        fragment.getConstructor();
    }

    void resolveGeometry() throws ReflectiveOperationException {
        getPoints = method(cls("bjpp"), "z", List.class);
        latitude = method(cls("bjpk"), "b", double.class);
        longitude = method(cls("bjpk"), "d", double.class);
    }

    void resolveNavigation() throws ReflectiveOperationException {
        prepareRoute = method(cls("bmsm"), "d", void.class, cls("bmgp"), boolean.class);
        routeOff = method(cls("bmck"), "f", void.class);
        routeCruise = method(cls("blrq"), "a", void.class, cls("bmgn"));
        publishGuided = symbols.guidedPublish(cls("blrq"),cls("bmgp"),cls("blux"),cls("bluw"));
        selectedRoutes = method(cls("bmgp"), "d", cls("ycm"));
        selectedRoute = method(cls("ycm"), "f", cls("ycj"));
        routeListMode = method(cls("ycm"), "c", cls("ckbl"));
        polyline = field(cls("ycj"), "k", cls("bjpp"));
        routeMode = field(cls("ycj"), "g", cls("ckbl"));
        field(cls("bmgp"),"g",boolean.class);field(cls("bmgp"),"h",boolean.class);
        method(cls("bmgp"),"e",cls("blvb"));field(cls("blvb"),"l",double.class);field(cls("blvb"),"d",cls("ycx"));
    }

    void resolveDetails() throws ReflectiveOperationException {
        layout = cls("bhgs");model = cls("bhhr");stepModel = cls("bmso");children = cls("bhgr");itemPair = cls("bhgu");
        buildSteps = method(cls("aodw"), "oK", void.class, int.class, model, Context.class, children);
        detailBitmap = method(cls("beyr"), "aK", cls("bhoc"), Bitmap.class);
        listItems = field(children, "a", List.class);
        pairConstructor = itemPair.getConstructor(layout, model, boolean.class);
        itemModel = method(itemPair, "a", model);
        itemLayout = field(itemPair, "a", layout);
        rawStep = field(cls("bmsk"), "a", cls("ycx"));
        wrappedStep = field(cls("zmr"), "c", cls("bmsk"));
        stepIndex = field(cls("ycx"), "h", int.class);
        stepVertex = field(cls("ycx"), "j", int.class);
        stepCoordinate = field(cls("ycx"), "b", cls("bjpk"));
        notifyModel = method(cls("bhfu"), "b", void.class, model);
        cls("bmsi");cls("bmsf");cls("bmsd");
        if(!stepModel.isInterface()||!layout.isAssignableFrom(cls("aodc")))throw new NoSuchMethodException("Native detail model/layout ancestry");
        layout.getConstructor();cls("bhfu").getConstructor();
        for(String role:new String[]{"a","c","g","k","l","m","n","o","p"})
            if(!symbols.hasLogicalMethod("bmso",role))throw new NoSuchMethodException("Native row semantic role "+role);
        for(Class<?> type:new Class<?>[]{cls("aodc"),cls("bmsd")})for(Field f:type.getDeclaredFields())
            if(!Modifier.isStatic(f.getModifiers()))throw new NoSuchFieldException("Special native layout allocation has instance fields");
    }

    Class<?> cls(String name) throws ClassNotFoundException { return symbols.type(name,loader); }

    Method method(Class<?> owner, String name, Class<?> result, Class<?>... parameters)
            throws ReflectiveOperationException {
        return symbols.method(owner,name,result,parameters);
    }

    Field field(Class<?> owner, String name, Class<?> type) throws ReflectiveOperationException {
        return symbols.field(owner,name,type);
    }

    boolean isModulePage(Object page) throws IllegalAccessException {
        Bundle args = (Bundle) arguments.get(page);
        return args != null && args.getBoolean("tw.orstudio.clevermap.settings", false);
    }
}
