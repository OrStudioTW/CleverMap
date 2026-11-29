package tw.orstudio.clevermap;

/** Saved, bounded choices. Never changes a tone or the system TTS setting. */
enum SpeechRate {
    SLOW("0.75",.75f),NORMAL("1",1f),FAST("1.25",1.25f),FASTER("1.5",1.5f),QUICK("1.75",1.75f),DOUBLE("2",2f);
    final String code;final float rate;
    SpeechRate(String code,float rate){this.code=code;this.rate=rate;}
    static SpeechRate selected(String code){for(var value:values())if(value.code.equals(code))return value;return NORMAL;}
    static double seconds(double rawSeconds,float rate){return rawSeconds>0?rawSeconds/(Float.isFinite(rate)&&rate>=.75f&&rate<=2?rate:1):rawSeconds;}
}
