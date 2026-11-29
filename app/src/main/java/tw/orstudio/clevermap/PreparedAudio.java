package tw.orstudio.clevermap;

/** A prepared alert survives a navigation handoff only while it has never been played. */
final class PreparedAudio<T> {
    final T ticket;final Object text;
    volatile Object audio;volatile boolean discarded;
    boolean inUse,attempted;
    PreparedAudio(T ticket,Object text){this.ticket=ticket;this.text=text;}
    boolean claim(){if(discarded || inUse || attempted)return false;inUse=true;return true;}
    boolean holdVoice(AlertPolicy.Notice current,AlertPolicy.Notice next,boolean stillNeeded) {
        return inUse && !discarded && stillNeeded && current.mode()!=AlertPolicy.Mode.CHIME
                && (next==null || next.mode()==AlertPolicy.Mode.CHIME && current.generation()==next.generation() && current.hit().equals(next.hit()));
    }
    boolean release(boolean stillNeeded){inUse=false;if(attempted || !stillNeeded)discarded=true;return !discarded;}
}
