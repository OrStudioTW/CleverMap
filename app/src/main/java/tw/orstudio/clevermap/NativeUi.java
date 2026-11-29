package tw.orstudio.clevermap;

import android.app.Activity;
import android.content.Context;
import android.content.ContextWrapper;
import android.os.Bundle;
import android.view.*;
import java.lang.reflect.Proxy;
import java.util.List;
import java.util.ArrayList;
import java.util.WeakHashMap;

final class NativeUi {
    private static final int CAMERA_ITEM_ID = 0x00c1ea01;
    private final Host host;
    private final Settings settings;
    private final RouteEngine engine;
    private final ModuleEntry module;
    private final WeakHashMap<View, Boolean> observed = new WeakHashMap<>();
    private final WeakHashMap<View, Integer> menuModes = new WeakHashMap<>();
    private final java.util.Map<NavigationHudModel.EnforcementIcon,Object> detailIcons=new java.util.EnumMap<>(NavigationHudModel.EnforcementIcon.class);
    private android.content.res.Configuration detailConfiguration;
    private int detailDensity;
    static final String DETAIL_ID="tw.orstudio.clevermap.point";
    static final String SETTINGS_PAGE="tw.orstudio.clevermap.page";

    static void openSettings(Context context,Host host,String destination) throws ReflectiveOperationException {
        Activity activity=activity(context);
        if(activity==null || activity.isFinishing() || !host.openPage.getParameterTypes()[0].isInstance(activity))return;
        Object page=host.fragment.getConstructor().newInstance();Bundle arguments=new Bundle();
        arguments.putBoolean("tw.orstudio.clevermap.settings",true);
        if(destination!=null)arguments.putString(SETTINGS_PAGE,destination);
        host.setArguments.invoke(page,arguments);host.openPage.invoke(null,activity,page);
    }

    NativeUi(Host host, Settings settings, RouteEngine engine, ModuleEntry module) {
        this.host = host;
        this.settings = settings;
        this.engine = engine;
        this.module = module;
    }
    void openDetails(Context context,RouteMatcher.Camera camera) {
        module.debug(DebugFeature.POINT_DETAILS,()->"open site="+camera.id()+" kind="+camera.kind()+" position="+camera.position());
        Activity activity=activity(context);
        if(activity==null || activity.isFinishing() || !host.openPage.getParameterTypes()[0].isInstance(activity))return;
        try {
            Object page=host.fragment.getConstructor().newInstance();Bundle arguments=new Bundle();
            arguments.putBoolean("tw.orstudio.clevermap.settings",true);arguments.putString(DETAIL_ID,camera.id());
            host.setArguments.invoke(page,arguments);host.openPage.invoke(null,activity,page);
        }catch(ReflectiveOperationException error){module.report(DebugFeature.SETTINGS,"Native announcement page unavailable",error);}
    }

    void attachBottom(View view) {
        settings.useConfiguration(view.getContext());
        if (observed.put(view, true) == null) {
            view.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> installMenu(v));
        }
        view.post(() -> installMenu(view));
    }

    private void installMenu(View view) {
        try {
            if (!view.isAttachedToWindow()) return;
            int bottom = resource(view.getContext(), "id", "bottom_nav");
            if (bottom == 0 || view.getId() != bottom) return;
            Menu menu = (Menu) host.menu.get(view);
            settings.useConfiguration(view.getContext());
            MenuItem existing=menu.findItem(CAMERA_ITEM_ID);
            if(existing!=null){updateMenu(view,existing);return;}
            int contribute = resource(view.getContext(), "id", "contribute_tab_strip_button");
            MenuItem anchor = menu.findItem(contribute);
            if (anchor == null || menu.size() >= 5) return;
            Activity activity = activity(view.getContext());
            if (activity == null || !host.openPage.getParameterTypes()[0].isInstance(activity)) return;
            MenuItem camera = menu.add(Menu.NONE, CAMERA_ITEM_ID, anchor.getOrder() + 1,
                    settings.text(R.string.camera_title));
            updateMenu(view,camera);
            camera.setCheckable(false);
            camera.setOnMenuItemClickListener(item -> {
                try {
                    openSettings(view.getContext(),host,null);
                } catch (ReflectiveOperationException error) { module.report(DebugFeature.SETTINGS,"Native settings navigation unavailable", error); }
                return true;
            });
        } catch (Exception error) { module.report(DebugFeature.SETTINGS,"Native bottom navigation unavailable", error); }
    }

    private void updateMenu(View view,MenuItem item) {
        String title=settings.text(R.string.camera_title);
        if(!title.contentEquals(item.getTitle()))item.setTitle(title);
        int mode=view.getResources().getConfiguration().uiMode;
        if(!java.util.Objects.equals(menuModes.get(view),mode) || item.getIcon()==null) {
            item.setIcon(settings.enforcementIcon());
            menuModes.put(view,mode);
        }
    }

    @SuppressWarnings("unchecked")
    void addRouteDetails(Object model, Context context, Object builder) throws ReflectiveOperationException {
        settings.useConfiguration(context);
        engine.rememberViewModel(model);
        module.debug(DebugFeature.ROUTE_DETAILS,()->"populate enabled="+settings.details()+" active="+engine.snapshot().active()+" hits="+engine.snapshot().hits().size());
        if (!settings.enabled() || !settings.details() || !engine.snapshot().active() || !engine.detailsMode()) return;
        List<Object> rows = (List<Object>) host.listItems.get(builder);
        RouteEngine.Snapshot state = engine.snapshot();
        if (state.pending() || state.failed() || state.hits().isEmpty()) {
            rows.add(0, cameraRow(context, settings.text(R.string.route_camera_title), engine.detailsText(), NavigationHudModel.EnforcementIcon.FIXED));
            return;
        }
        List<StepPlacement.Boundary> boundaries = new ArrayList<>();
        double minimum = engine.progress() - 15;
        for (int i = 0; i < rows.size(); i++) {
            Object pair = rows.get(i);
            String layout = host.itemLayout.get(pair).getClass().getName();
            double distance = Double.NaN;
            if (layout.equals(host.cls("bmsi").getName())) distance = engine.firstStepDistance();
            else if (layout.equals(host.cls("aodc").getName())) {
                Object nativeModel = host.itemModel.invoke(pair);
                Object raw = null;
                if (host.rawStep.getDeclaringClass().isInstance(nativeModel)) raw = host.rawStep.get(nativeModel);
                else if (host.wrappedStep.getDeclaringClass().isInstance(nativeModel)) {
                    Object wrapped = host.wrappedStep.get(nativeModel);
                    if (wrapped != null) raw = host.rawStep.get(wrapped);
                }
                distance = engine.stepDistance(raw, minimum);
            }
            if (Double.isFinite(distance) && distance >= minimum - 1) {
                int insert = i > 0 && host.itemLayout.get(rows.get(i - 1)).getClass().getName().equals(host.cls("bmsf").getName()) ? i - 1 : i;
                boundaries.add(new StepPlacement.Boundary(insert, distance));
                minimum = distance;
            }
        }
        List<StepPlacement.Placement> placements = StepPlacement.place(boundaries, state.hits(), engine.progress());
        module.debug(DebugFeature.ROUTE_DETAILS,()->"placements boundaries="+boundaries.size()+" points="+placements.size());
        List<Object> merged = new ArrayList<>(rows.size() + placements.size());
        int row = 0;
        for (StepPlacement.Placement placement : placements) {
            while (row < placement.row()) merged.add(rows.get(row++));
            RouteMatcher.Camera camera = placement.hit().camera();
            String title = settings.label(camera);
            if (camera.kind() == RouteMatcher.Kind.SPEED) title += " · " + settings.text(R.string.published_limit,
                    camera.limit() > 0 ? Integer.toString(camera.limit()) : settings.text(R.string.limit_unknown));
            if (!placement.anchored()) title += " · " + settings.text(R.string.step_unconfirmed);
            String detail = settings.text(R.string.camera_step_detail,
                    settings.distance(placement.hit().fromStartMeters() - engine.progress()), camera.address(),
                    camera.direction().isBlank() ? settings.text(R.string.direction_unknown) : camera.direction());
            if (!camera.description().isBlank()) detail += " · " + camera.description();
            String road=settings.roadContext(camera);if(!road.isEmpty())detail+=" · "+road;
            String interval=engine.intervalFor(camera);if(!interval.isBlank())detail+=" · "+interval;
            detail += " · "+(camera.source().startsWith("aegis:")?settings.text(R.string.aegis_source):"data.gov.tw/"+camera.source());
            merged.add(cameraRow(context, title, detail, NavigationHudModel.icon(camera)));
        }
        while (row < rows.size()) merged.add(rows.get(row++));
        rows.clear(); rows.addAll(merged);
    }

    private Object detailIcon(Context context,NavigationHudModel.EnforcementIcon kind) throws ReflectiveOperationException {
        var resources=context.getResources();var configuration=new android.content.res.Configuration(resources.getConfiguration());
        Activity owner=activity(context);
        Boolean night=owner==null?null:detailNight(owner.findViewById(resource(context,"id","nav_sheet_content")),0);
        if(night!=null)configuration.uiMode=(configuration.uiMode&~android.content.res.Configuration.UI_MODE_NIGHT_MASK)
                |(night?android.content.res.Configuration.UI_MODE_NIGHT_YES:android.content.res.Configuration.UI_MODE_NIGHT_NO);
        int density=resources.getDisplayMetrics().densityDpi;
        if(detailConfiguration==null || !configuration.equals(detailConfiguration) || density!=detailDensity) {
            detailIcons.clear();detailConfiguration=new android.content.res.Configuration(configuration);detailDensity=density;
        }
        Object icon=detailIcons.get(kind);
        if(icon==null) {
            var themed=new android.content.res.Resources(resources.getAssets(),resources.getDisplayMetrics(),configuration);
            icon=host.detailBitmap.invoke(null,settings.routeIcon(kind,themed));detailIcons.put(kind,icon);
        }
        return icon;
    }

    private static Boolean detailNight(View view,int depth) {
        if(view==null || depth>12 || !view.isShown() || view.getAlpha()<=0)return null;
        if(view instanceof android.widget.TextView text)return MarkerAppearance.nativeTextNight(text.getCurrentTextColor());
        if(view instanceof ViewGroup group)for(int i=0;i<group.getChildCount();i++) {
            Boolean night=detailNight(group.getChildAt(i),depth+1);if(night!=null)return night;
        }
        return null;
    }

    private Object cameraRow(Context context, String title, String detail,NavigationHudModel.EnforcementIcon kind) throws ReflectiveOperationException {
        Object icon=detailIcon(context,kind);
        Object inertAction = host.field(host.cls("bcvx"), "b", host.cls("bcvx")).get(null);
        Object cameraModel = Proxy.newProxyInstance(host.loader, new Class<?>[]{host.stepModel}, (proxy, method, args) -> {
            if (method.getDeclaringClass() == Object.class) return Settings.objectMethod(proxy, method.getName(), args);
            return switch (host.symbols.logicalMethod("bmso", method)) {
                case "g" -> icon;
                case "o", "n" -> title;
                case "m" -> detail;
                case "k", "l" -> "";
                case "p" -> List.of();
                case "c" -> inertAction;
                case "a" -> -1;
                default -> method.getReturnType() == boolean.class || method.getReturnType() == Boolean.class ? false : null;
            };
        });
        // R8 removed aodc/bmsd constructors. Maps invokes bhgs.<init> on aodc;
        // API 102 reproduces that exact allocation without an Unsafe fallback.
        Object layout = module.getInvoker(host.layout.getConstructor()).newInstanceSpecial(host.cls("aodc"));
        return host.pairConstructor.newInstance(layout, cameraModel, true);
    }

    private static Activity activity(Context context) {
        for (int i = 0; i < 12 && context != null; i++) {
            if (context instanceof Activity activity) return activity;
            if (!(context instanceof ContextWrapper wrapper)) return null;
            Context next = wrapper.getBaseContext();
            if (next == context) return null;
            context = next;
        }
        return null;
    }

    @SuppressWarnings("DiscouragedApi")
    static int resource(Context context, String type, String name) {
        return context.getResources().getIdentifier(name, type, "com.google.android.apps.maps");
    }
}
