package us.samhc.vikingsremote;
import android.app.Activity;
import android.os.*;
import android.view.WindowManager;
/** A transparent, separate task resumes the underlying app without opening a different app. */
public final class BackgroundRefreshActivity extends Activity {
    private final Handler main=new Handler();private final Runnable close=()->{finish();overridePendingTransition(0,0);};
    @Override public void onCreate(Bundle state){super.onCreate(state);overridePendingTransition(0,0);getWindow().addFlags(WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE);main.postDelayed(close,120);}
    @Override public void onDestroy(){main.removeCallbacks(close);super.onDestroy();}
}
