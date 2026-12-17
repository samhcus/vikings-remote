package us.samhc.vikingsremote;

import android.app.*;
import android.content.*;
import android.content.pm.*;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.view.*;
import android.widget.*;
import java.util.*;

/** TV-owned app library. Package removal always uses Android's confirmation screen. */
public final class LibraryActivity extends Activity {
    private final Map<String,String> names=new HashMap<>();
    private LinearLayout root;
    private String lastPackage=null;
    private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private TextView text(String value,int size,int color){TextView t=new TextView(this);t.setText(value);t.setTextSize(size);t.setTextColor(color);return t;}
    @Override public void onCreate(Bundle state){super.onCreate(state);RemoteService.start(this);names.put("app.smarttube.fdroid","YouTube");names.put("io.github.jqssun.airplay","AirPlay");names.put("com.ionitech.airscreen","Windows Cast");names.put("app.flicky","App Store");}
    @Override public void onResume(){super.onResume();render();}
    private void open(String pkg){Intent launch=getPackageManager().getLeanbackLaunchIntentForPackage(pkg);if(launch==null)launch=getPackageManager().getLaunchIntentForPackage(pkg);try{if(launch!=null)startActivity(launch);else Toast.makeText(this,"App is unavailable",Toast.LENGTH_SHORT).show();}catch(ActivityNotFoundException e){Toast.makeText(this,"App is unavailable",Toast.LENGTH_SHORT).show();}}
    private Button action(String label,Runnable run){Button b=new Button(this);b.setText(label);b.setTextColor(Color.rgb(236,241,246));b.setTextSize(16);b.setAllCaps(false);b.setMinHeight(dp(58));b.setPadding(dp(18),dp(12),dp(18),dp(12));
        b.setOnFocusChangeListener((v,on)->{if(on&&v.getTag() instanceof String)lastPackage=(String)v.getTag();GradientDrawable bg=new GradientDrawable();bg.setColor(on?Color.rgb(49,66,85):Color.rgb(25,35,48));bg.setCornerRadius(dp(12));if(on)bg.setStroke(dp(2),Color.rgb(221,231,240));v.setBackground(bg);});
        GradientDrawable bg=new GradientDrawable();bg.setColor(Color.rgb(25,35,48));bg.setCornerRadius(dp(12));b.setBackground(bg);b.setOnClickListener(v->run.run());return b;}
    private void render(){
        root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);root.setPadding(dp(46),dp(32),dp(46),dp(24));root.setBackground(new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{0xff182736,0xff080f18}));setContentView(root);
        LinearLayout header=new LinearLayout(this);header.setGravity(Gravity.CENTER_VERTICAL);TextView title=text("Apps",36,Color.WHITE);title.setTypeface(Typeface.create("sans-serif-light",Typeface.NORMAL));header.addView(title,new LinearLayout.LayoutParams(0,-2,1));
        Button store=action("Get apps",()->open("app.flicky"));header.addView(store,new LinearLayout.LayoutParams(dp(145),dp(58)));
        Button remote=action("Remote settings",()->startActivity(new Intent(this,SetupActivity.class)));LinearLayout.LayoutParams remoteSize=new LinearLayout.LayoutParams(dp(180),dp(58));remoteSize.leftMargin=dp(14);header.addView(remote,remoteSize);root.addView(header);
        TextView hint=text("Open an app. Hold OK or press Menu for app details or uninstall.",14,0xffaebdcb);hint.setPadding(0,dp(14),0,dp(22));root.addView(hint);
        ScrollView scroll=new ScrollView(this);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));GridLayout grid=new GridLayout(this);grid.setColumnCount(4);scroll.addView(grid);
        PackageManager pm=getPackageManager();Map<String,ResolveInfo> apps=new TreeMap<>();
        for(String category:new String[]{Intent.CATEGORY_LEANBACK_LAUNCHER,Intent.CATEGORY_LAUNCHER})for(ResolveInfo info:pm.queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(category),0)){
            String pkg=info.activityInfo.packageName;if(pkg.equals(getPackageName())||pkg.equals("tv.dumbtv.home")||(info.activityInfo.applicationInfo.flags&ApplicationInfo.FLAG_SYSTEM)!=0)continue;
            if(!apps.containsKey(pkg))apps.put(pkg,info);
        }
        List<String> packages=new ArrayList<>(apps.keySet());Collections.sort(packages,(a,b)->label(a,apps.get(a)).compareToIgnoreCase(label(b,apps.get(b))));
        int width=Math.max(dp(160),(getResources().getDisplayMetrics().widthPixels-dp(92+3*16))/4);
        Button selected=null;
        for(String pkg:packages){ResolveInfo info=apps.get(pkg);String label=label(pkg,info);Button tile=action(label,()->open(pkg));tile.setTag(pkg);if(selected==null||pkg.equals(lastPackage))selected=tile;tile.setGravity(Gravity.CENTER);tile.setMinHeight(dp(112));
            String art=pkg.equals("app.smarttube.fdroid")?"tv_youtube":pkg.equals("com.stremio.one")?"tv_stremio":pkg.equals("io.github.jqssun.airplay")?"tv_airplay":pkg.equals("com.ionitech.airscreen")?"tv_cast":"";int res=art.isEmpty()?0:getResources().getIdentifier(art,"drawable",getPackageName());
            android.graphics.drawable.Drawable icon=res!=0?getDrawable(res):info.loadIcon(pm);if(icon!=null){int iw=Math.max(1,icon.getIntrinsicWidth()),ih=Math.max(1,icon.getIntrinsicHeight());float scale=Math.min(dp(120)/(float)iw,dp(68)/(float)ih);icon.setBounds(0,0,Math.round(iw*scale),Math.round(ih*scale));tile.setCompoundDrawables(null,icon,null,null);tile.setCompoundDrawablePadding(dp(12));}
            tile.setOnLongClickListener(v->{manage(pkg,label);return true;});tile.setOnKeyListener((v,key,event)->{if(key==KeyEvent.KEYCODE_MENU&&event.getAction()==KeyEvent.ACTION_UP){manage(pkg,label);return true;}return false;});
            GridLayout.LayoutParams size=new GridLayout.LayoutParams();size.width=width;size.height=dp(128);size.setMargins(0,0,grid.getChildCount()%4==3?0:dp(16),dp(16));grid.addView(tile,size);
        }
        if(packages.isEmpty())root.addView(text("No installed apps to show.",18,Color.WHITE));
        if(selected!=null)selected.requestFocus();else store.requestFocus();
    }
    private String label(String pkg,ResolveInfo info){return names.containsKey(pkg)?names.get(pkg):info.loadLabel(getPackageManager()).toString();}
    private void manage(String pkg,String label){
        new AlertDialog.Builder(this).setTitle(label).setItems(new String[]{"Open","App details","Uninstall"},(dialog,which)->{
            if(which==0){open(pkg);return;}Intent intent=which==1?new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:"+pkg)):new Intent(Intent.ACTION_DELETE,Uri.parse("package:"+pkg));
            try{startActivity(intent);}catch(ActivityNotFoundException e){Toast.makeText(this,"Use Fire TV Settings to manage this app",Toast.LENGTH_LONG).show();}
        }).setNegativeButton("Cancel",null).show();
    }
    @Override public void onBackPressed(){AmbientActivity.closeToHome(this);finish();}
}
