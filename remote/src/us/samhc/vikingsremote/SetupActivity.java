package us.samhc.vikingsremote;

import android.app.*;
import android.os.*;
import android.content.*;
import android.graphics.Color;
import android.widget.*;
import java.net.*;
import java.util.*;

public final class SetupActivity extends Activity {
    private TextView address,status;
    private final Handler handler=new Handler();
    private final Runnable refresh=new Runnable(){public void run(){address.setText(addresses());status.setText(RemoteService.state);handler.postDelayed(this,2500);}};
    private String addresses(){
        List<String> urls=new ArrayList<>();try{for(NetworkInterface net:Collections.list(NetworkInterface.getNetworkInterfaces()))if(net.isUp()&&!net.isLoopback())for(InetAddress ip:Collections.list(net.getInetAddresses()))if(ip instanceof Inet4Address&&ip.isSiteLocalAddress())urls.add("http://"+ip.getHostAddress()+":8765");}catch(Exception ignored){}
        return urls.isEmpty()?"Connect the TV to your home Wi-Fi":android.text.TextUtils.join("\n",urls);
    }
    private TextView label(String text,int size,int color){TextView v=new TextView(this);v.setText(text);v.setTextSize(size);v.setTextColor(color);v.setPadding(0,12,0,12);return v;}
    @Override public void onCreate(Bundle saved){
        super.onCreate(saved);RemoteService.start(this);
        LinearLayout column=new LinearLayout(this);column.setOrientation(LinearLayout.VERTICAL);column.setPadding(64,32,64,32);column.setBackgroundColor(Color.rgb(16,25,30));
        column.addView(label("TV REMOTE",30,Color.rgb(219,199,148)));
        column.addView(label("On your iPhone, open Safari and visit:",21,Color.WHITE));
        address=label(addresses(),32,Color.WHITE);column.addView(address);
        column.addView(label("Tap Show TV code, then enter the four digits displayed on this TV.\nIn Safari: Share → Add to Home Screen.",20,Color.LTGRAY));
        status=label(RemoteService.state,17,Color.LTGRAY);column.addView(status);
        Button ambience=new Button(this);ambience.setText("Show screensaver");ambience.setOnClickListener(v->eveningAction("/api/ambient","{\"enabled\":true}"));column.addView(ambience);
        Button photos=new Button(this);photos.setText("Allow photo backgrounds");photos.setOnClickListener(v->{if(Build.VERSION.SDK_INT<=28)requestPermissions(new String[]{android.Manifest.permission.READ_EXTERNAL_STORAGE,android.Manifest.permission.WRITE_EXTERNAL_STORAGE},41);else status.setText("Photo backgrounds require the supported Fire OS launcher setup.");});column.addView(photos);
        Button volume=new Button(this);volume.setText("Restore normal volume");volume.setOnClickListener(v->eveningAction("/api/night","{\"enabled\":false}"));column.addView(volume);
        Button timer=new Button(this);timer.setText("Cancel sleep timer");timer.setOnClickListener(v->eveningAction("/api/timer","{\"minutes\":0}"));column.addView(timer);
        Button reset=new Button(this);reset.setText("Forget all paired phones");reset.setOnClickListener(v->new AlertDialog.Builder(this).setTitle("Forget all phones?").setMessage("Every phone will need to pair again. This also resets trust in the TV’s local certificate.").setNegativeButton("Cancel",null).setPositiveButton("Forget phones",(d,w)->{
            status.setText("Forgetting paired phones…");
            new Thread(()->{RemoteService.forgetPhones();runOnUiThread(()->status.setText("All phones forgotten. Pair again from Safari."));},"reset-pairing").start();
        }).show());column.addView(reset);
        ScrollView scroll=new ScrollView(this);scroll.addView(column);setContentView(scroll);
    }
    private void eveningAction(String route,String body){
        new Thread(()->{try{TVFeatures features=RemoteService.evening();if(features==null)throw new IllegalStateException();features.control(route,body);runOnUiThread(()->status.setText("Done"));}catch(Exception e){runOnUiThread(()->status.setText("Could not complete that action. Try again."));}},"evening-action").start();
    }
    @Override public void onResume(){super.onResume();handler.post(refresh);}
    @Override public void onPause(){handler.removeCallbacks(refresh);super.onPause();}
}
