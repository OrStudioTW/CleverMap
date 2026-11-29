package tw.orstudio.clevermap;

import android.content.Context;
import java.lang.reflect.*;

/** ListPreference is edited by Maps' own PreferenceFragment dialog and lifecycle. */
final class AlertPreferences {
    private final Host host;
    private final Settings settings;
    private final Runnable changed;
    private final java.util.function.BiConsumer<Context,ProximityTone> preview;
    private final Constructor<?> constructor;
    private final Field entries,values;
    private final Method value;
    static final int[] CHOICES={0,100,150,200,300,400,500,800,1000,1500,2000};
    AlertPreferences(Host host,Settings settings,Runnable changed,java.util.function.BiConsumer<Context,ProximityTone> preview)throws ReflectiveOperationException {
        this.host=host;this.settings=settings;this.changed=changed;
        this.preview=preview;
        Class<?> list=host.cls("androidx.preference.ListPreference");constructor=list.getConstructor(Context.class);
        entries=host.field(list,"g",CharSequence[].class);values=host.field(list,"h",CharSequence[].class);
        value=host.method(list,"o",void.class,String.class);
    }
    void add(Context context,Object parent,RouteMatcher.Kind kind,int stage)throws ReflectiveOperationException {
        Object preference=constructor.newInstance(context);String key=Settings.distanceKey(kind,stage);
        host.persistent.setBoolean(preference,false);host.setKey.invoke(preference,"clevermap."+key);
        host.setTitle.invoke(preference,settings.text(R.string.alert_stage,stage+1));
        CharSequence[] labels=new CharSequence[CHOICES.length],codes=new CharSequence[CHOICES.length];
        for(int i=0;i<CHOICES.length;i++){labels[i]=CHOICES[i]==0?settings.text(R.string.alert_off):settings.distance(CHOICES[i]);codes[i]=Integer.toString(CHOICES[i]);}
        entries.set(preference,labels);values.set(preference,codes);
        String current=settings.values.getString(key,Integer.toString(Settings.DEFAULT_DISTANCES[stage]));
        value.invoke(preference,current);host.setSummary.invoke(preference,summary(current));
        Object listener=Proxy.newProxyInstance(host.loader,new Class<?>[]{host.change},(proxy,method,args)->{
            if(method.getDeclaringClass()==Object.class)return Settings.objectMethod(proxy,method.getName(),args);
            if(args==null || args.length!=2 || !(args[1] instanceof String selected))return false;
            if(java.util.Arrays.stream(CHOICES).noneMatch(n->Integer.toString(n).equals(selected)))return false;
            if(!settings.values.edit().putString(key,selected).commit())return false;
            settings.preferenceChanged(key,selected,DebugFeature.VOICE);
            host.setSummary.invoke(preference,summary(selected));changed.run();return true;
        });
        host.setChangeListener.invoke(preference,listener);host.addPreference.invoke(parent,preference);
    }
    private String summary(String code){int n;try{n=Integer.parseInt(code);}catch(NumberFormatException ignored){n=0;}return n==0?settings.text(R.string.alert_off):settings.distance(n);}
    void addHudDistance(Context context,Object parent)throws ReflectiveOperationException {
        Object preference=constructor.newInstance(context);host.persistent.setBoolean(preference,false);
        host.setKey.invoke(preference,"clevermap.hud_display_distance");host.setTitle.invoke(preference,settings.text(R.string.hud_distance));
        int[] choices=NavigationHudModel.DISPLAY_DISTANCES;CharSequence[] labels=new CharSequence[choices.length],codes=new CharSequence[choices.length];
        for(int i=0;i<choices.length;i++){labels[i]=settings.distance(choices[i]);codes[i]=Integer.toString(choices[i]);}
        entries.set(preference,labels);values.set(preference,codes);value.invoke(preference,Integer.toString(settings.hudDisplayDistance()));
        host.setSummary.invoke(preference,settings.text(R.string.hud_distance_summary,settings.distance(settings.hudDisplayDistance())));
        Object listener=Proxy.newProxyInstance(host.loader,new Class<?>[]{host.change},(proxy,method,args)->{
            if(method.getDeclaringClass()==Object.class)return Settings.objectMethod(proxy,method.getName(),args);
            if(args==null || args.length!=2 || !(args[1] instanceof String selected)
                    || java.util.Arrays.stream(choices).noneMatch(n->Integer.toString(n).equals(selected)))return false;
            if(!settings.values.edit().putString("hud_display_distance",selected).commit())return false;
            settings.preferenceChanged("hud_display_distance",selected,DebugFeature.HUD);
            host.setSummary.invoke(preference,settings.text(R.string.hud_distance_summary,settings.distance(settings.hudDisplayDistance())));
            changed.run();return true;
        });
        host.setChangeListener.invoke(preference,listener);host.addPreference.invoke(parent,preference);
    }
    void addSpeechRate(Context context,Object parent)throws ReflectiveOperationException {
        Object preference=constructor.newInstance(context);host.persistent.setBoolean(preference,false);
        host.setKey.invoke(preference,"clevermap.voice_rate");host.setTitle.invoke(preference,settings.text(R.string.voice_rate));
        var options=SpeechRate.values();CharSequence[] labels=new CharSequence[options.length],codes=new CharSequence[options.length];
        for(int i=0;i<options.length;i++){labels[i]=settings.text(R.string.voice_rate_label,options[i].code);codes[i]=options[i].code;}
        entries.set(preference,labels);values.set(preference,codes);value.invoke(preference,settings.speechRate().code);
        host.setSummary.invoke(preference,settings.text(R.string.voice_rate_summary,settings.speechRate().code));
        Object listener=Proxy.newProxyInstance(host.loader,new Class<?>[]{host.change},(proxy,method,args)->{
            if(method.getDeclaringClass()==Object.class)return Settings.objectMethod(proxy,method.getName(),args);
            if(args==null || args.length!=2 || !(args[1] instanceof String selected)
                    || java.util.Arrays.stream(options).noneMatch(v->v.code.equals(selected)))return false;
            if(!settings.values.edit().putString("voice_rate",selected).commit())return false;
            settings.preferenceChanged("voice_rate",selected,DebugFeature.SPEECH_RATE);
            host.setSummary.invoke(preference,settings.text(R.string.voice_rate_summary,selected));changed.run();return true;
        });
        host.setChangeListener.invoke(preference,listener);host.addPreference.invoke(parent,preference);
    }
    void addTone(Context context,Object parent,RouteMatcher.Kind kind)throws ReflectiveOperationException {
        Object preference=constructor.newInstance(context);
        host.persistent.setBoolean(preference,false);host.setKey.invoke(preference,"clevermap."+Settings.toneKey(kind));
        int title=switch(kind){case SPEED->R.string.alert_chime_title;case TECHNOLOGY->R.string.alert_tone_technology;case SECTION->R.string.alert_tone_section;};
        host.setTitle.invoke(preference,settings.text(title));
        CharSequence[] labels=new CharSequence[ProximityTone.values().length],codes=new CharSequence[labels.length];
        for(var tone:ProximityTone.values()){labels[tone.ordinal()]=toneLabel(tone);codes[tone.ordinal()]=tone.code();}
        entries.set(preference,labels);values.set(preference,codes);
        value.invoke(preference,settings.tone(kind).code());host.setSummary.invoke(preference,toneLabel(settings.tone(kind)));
        Object listener=Proxy.newProxyInstance(host.loader,new Class<?>[]{host.change},(proxy,method,args)->{
            if(method.getDeclaringClass()==Object.class)return Settings.objectMethod(proxy,method.getName(),args);
            if(args==null || args.length!=2 || !(args[1] instanceof String selected)
                    || java.util.Arrays.stream(ProximityTone.values()).noneMatch(t->t.code().equals(selected)))return false;
            if(!settings.values.edit().putString(Settings.toneKey(kind),selected).commit())return false;
            settings.preferenceChanged(Settings.toneKey(kind),selected,DebugFeature.CHIMES);
            host.setSummary.invoke(preference,toneLabel(settings.tone(kind)));changed.run();preview.accept(context,settings.tone(kind));return true;
        });
        host.setChangeListener.invoke(preference,listener);host.addPreference.invoke(parent,preference);
    }
    private String toneLabel(ProximityTone tone){return settings.text(R.string.alert_chime_label,tone.ordinal()+1);}
}
