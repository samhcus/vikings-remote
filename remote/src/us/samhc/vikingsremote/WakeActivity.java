package us.samhc.vikingsremote;

import android.app.Activity;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.os.Build;
import android.content.Context;
import android.content.Intent;
import android.view.WindowManager;

/** A visible, private window wakes API 25 TVs without privileged power APIs. */
public final class WakeActivity extends Activity {
    static void wake(Context context){
        // API25 Fire OS can ignore a background activity's screen-on flag after
        // extended standby. This screen lock exists only for the paired wake action.
        if(Build.VERSION.SDK_INT<27){
            PowerManager power=(PowerManager)context.getSystemService(Context.POWER_SERVICE);
            PowerManager.WakeLock screen=power.newWakeLock(PowerManager.SCREEN_BRIGHT_WAKE_LOCK|PowerManager.ACQUIRE_CAUSES_WAKEUP|PowerManager.ON_AFTER_RELEASE,"NorseRemote:UserWake");
            screen.setReferenceCounted(false);screen.acquire(3000);
            new Handler(Looper.getMainLooper()).postDelayed(()->{if(screen.isHeld())screen.release();},900);
        }
        context.startActivity(new Intent(context,WakeActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
    }
    private final Handler main=new Handler();
    private final Runnable returnHome=()->{if(!isFinishing()){AmbientActivity.closeToHome(this);finish();}};
    @Override public void onCreate(Bundle saved){
        super.onCreate(saved);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON|WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    }
    @Override public void onResume(){super.onResume();main.postDelayed(returnHome,450);}
    @Override public void onPause(){main.removeCallbacks(returnHome);super.onPause();finish();}
    @Override public void onDestroy(){main.removeCallbacks(returnHome);super.onDestroy();}
}
