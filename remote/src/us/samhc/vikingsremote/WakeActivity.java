package us.samhc.vikingsremote;

import android.app.Activity;
import android.os.Bundle;
import android.os.Handler;
import android.view.WindowManager;

/** A visible, private window wakes API 25 TVs without privileged power APIs. */
public final class WakeActivity extends Activity {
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
