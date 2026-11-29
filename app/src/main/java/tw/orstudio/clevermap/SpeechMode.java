package tw.orstudio.clevermap;

enum SpeechMode {
    OFF, MIXED, SINGLE;
    static SpeechMode active(boolean mixed,boolean single,String sound) {
        if("UNMUTED".equals(sound))return mixed?MIXED:OFF;
        if("MINIMAL".equals(sound))return single?SINGLE:OFF;
        return OFF;
    }
    static boolean migratedMixed(String legacy){return !"single".equals(legacy);}
    static SpeechMode selected(String code){return "single".equals(code)?SINGLE:MIXED;}
    String code(){return this==SINGLE?"single":"mixed";}
    boolean allows(String sound){return this==SINGLE?"MINIMAL".equals(sound):this==MIXED && "UNMUTED".equals(sound);}
    boolean combines(String sound,String source){return this==MIXED && "UNMUTED".equals(sound) && source!=null && !source.equals("NON_AUDIO") && !source.equals("UNKNOWN");}
    boolean routeSpeechMuted(String sound){return this==SINGLE && "MINIMAL".equals(sound);}
}
