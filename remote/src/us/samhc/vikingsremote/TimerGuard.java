package us.samhc.vikingsremote;

/** Invalidate prepared work on replacement; never report cancellation during dispatch. */
public final class TimerGuard {
    private long revision=0;
    private boolean dispatching=false;
    public synchronized long change(){if(dispatching)throw new IllegalStateException("The timer is already putting the TV to sleep. Wait a moment.");return ++revision;}
    public synchronized long current(){return revision;}
    public synchronized boolean active(long token){return token==revision;}
    public synchronized boolean begin(long token){if(token!=revision||dispatching)return false;dispatching=true;return true;}
    public synchronized void finish(long token){if(token==revision)dispatching=false;}
}
