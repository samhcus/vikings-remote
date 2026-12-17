package us.samhc.vikingsremote;
import android.content.*;
import android.os.*;

/** Alarm callback is private to this app; work stays off the receiver main thread. */
public final class SleepReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context context,Intent intent){
        if(!"us.samhc.vikingsremote.SLEEP_DUE".equals(intent.getAction()))return;
        final long generation=SleepTimer.takeDue(context);if(generation<0)return;
        final PendingResult pending=goAsync();
        new Thread(()->{
            PowerManager.WakeLock lock=((PowerManager)context.getSystemService(Context.POWER_SERVICE)).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK,"VikingsRemote:sleep-timer");lock.acquire(15000);
            try{
                FireTV tv=new FireTV(context.getSharedPreferences("fire_tv",Context.MODE_PRIVATE),context.getPackageManager().getLeanbackLaunchIntentForPackage("tv.dumbtv.home")!=null);
                if(!tv.paired()||!SleepTimer.active(generation))return;
                try{tv.control("/api/media","{\"action\":\"pause\"}");}catch(Exception ignored){}
                SleepTimer.dispatch(context,generation,()->tv.control("/api/key","{\"key\":\"sleep\"}"));
            }catch(Exception e){android.util.Log.w("VikingsRemote","Sleep timer failed: "+e.getClass().getSimpleName());}
            finally{if(lock.isHeld())lock.release();pending.finish();}
        },"sleep-timer").start();
    }
}
