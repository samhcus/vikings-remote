package us.samhc.vikingsremote;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.os.*;
import android.text.format.DateFormat;
import android.view.*;
import java.io.*;
import java.text.SimpleDateFormat;
import java.util.*;

/** Offline Norse art, a quiet aurora and a clock; no WebView or network polling. */
public final class AmbientActivity extends Activity {
    static volatile boolean active=false;
    private static volatile AmbientActivity current;
    private FjordView scene;
    private final Handler main=new Handler(Looper.getMainLooper());
    static void closeToHome(Context context){new Handler(Looper.getMainLooper()).post(()->{
        AmbientActivity activity=current;if(activity!=null)activity.finish();
        Intent home=context.getPackageManager().getLeanbackLaunchIntentForPackage("tv.dumbtv.home");
        if(home==null)home=new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME);
        home.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);context.startActivity(home);
    });}
    @Override public void onCreate(Bundle saved){
        super.onCreate(saved);current=this;
        getWindow().setFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN,WindowManager.LayoutParams.FLAG_FULLSCREEN);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN|View.SYSTEM_UI_FLAG_HIDE_NAVIGATION|View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
        scene=new FjordView(this,getIntent().getBooleanExtra("motion",true));setContentView(scene);
    }
    @Override protected void onNewIntent(Intent intent){super.onNewIntent(intent);setIntent(intent);if(scene!=null)scene.motion=intent.getBooleanExtra("motion",true);}
    @Override public void onResume(){super.onResume();current=this;active=true;if(scene!=null)scene.start();}
    @Override public void onPause(){active=false;if(scene!=null)scene.stop();super.onPause();}
    @Override public void onDestroy(){if(current==this)current=null;if(scene!=null)scene.release();super.onDestroy();}
    @Override public void onBackPressed(){closeToHome(this);}
    @Override public boolean onKeyDown(int key,KeyEvent event){
        if(key==KeyEvent.KEYCODE_DPAD_CENTER||key==KeyEvent.KEYCODE_ENTER||key==KeyEvent.KEYCODE_DPAD_LEFT||key==KeyEvent.KEYCODE_DPAD_RIGHT||key==KeyEvent.KEYCODE_DPAD_UP||key==KeyEvent.KEYCODE_DPAD_DOWN){closeToHome(this);return true;}
        return super.onKeyDown(key,event);
    }
    final class FjordView extends View {
        private Bitmap image;
        private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path ribbon=new Path();
        private final RectF crop=new RectF();
        private final Random stars=new Random(47);
        private boolean drawing=false;
        boolean motion;
        private final long began=SystemClock.uptimeMillis();
        private long lastSecond=-1;
        private String clock="",date="",timer="";
        private final Runnable frame=new Runnable(){public void run(){if(drawing){invalidate();main.postDelayed(this,motion?125:1000);}}};
        FjordView(Context context,boolean motion){super(context);this.motion=motion;setContentDescription("Norse fjord ambience and clock. Press Back or OK to return home.");setFocusable(true);
            try(InputStream in=getAssets().open("fjord.png")){BitmapFactory.Options options=new BitmapFactory.Options();options.inPreferredConfig=Bitmap.Config.RGB_565;image=BitmapFactory.decodeStream(in,null,options);}catch(IOException ignored){}
        }
        void start(){if(drawing)return;drawing=true;main.post(frame);}
        void stop(){drawing=false;main.removeCallbacks(frame);}
        void release(){stop();if(image!=null){image.recycle();image=null;}}
        @Override public boolean onTouchEvent(android.view.MotionEvent event){if(event.getAction()==android.view.MotionEvent.ACTION_UP){closeToHome(AmbientActivity.this);return true;}return true;}
        @Override protected void onDraw(Canvas canvas){
            super.onDraw(canvas);float w=getWidth(),h=getHeight();if(w<=0||h<=0)return;
            canvas.drawColor(Color.rgb(8,20,29));paint.reset();paint.setAntiAlias(true);paint.setFilterBitmap(true);
            if(image!=null){float scale=Math.max(w/image.getWidth(),h/image.getHeight());float iw=image.getWidth()*scale,ih=image.getHeight()*scale;crop.set((w-iw)/2,(h-ih)/2,(w+iw)/2,(h+ih)/2);canvas.drawBitmap(image,null,crop,paint);}
            paint.setColor(Color.argb(110,3,13,21));canvas.drawRect(0,0,w,h,paint);
            double phase=motion?SystemClock.uptimeMillis()/85000.0:0;
            // Wide, low-contrast ribbons. Eight frames/second; no animation when paused.
            for(int band=0;band<3;band++){
                float y=h*(.15f+band*.075f),shift=(float)Math.sin(phase+band)*h*.025f;
                float depth=h*(.12f-band*.015f);
                ribbon.reset();ribbon.moveTo(-w*.1f,y+shift);
                ribbon.cubicTo(w*.18f,y-h*.12f+shift,w*.43f,y+h*.12f,w*.65f,y-h*.03f);
                ribbon.cubicTo(w*.82f,y-h*.15f,w*.96f,y+h*.06f+shift,w*1.12f,y-h*.02f);
                ribbon.lineTo(w*1.12f,y+depth);
                ribbon.cubicTo(w*.91f,y+depth*.25f,w*.78f,y+depth*.8f,w*.65f,y+depth*.55f);
                ribbon.cubicTo(w*.43f,y+depth*1.4f,w*.18f,y+depth*.2f,-w*.1f,y+depth);ribbon.close();
                paint.setStyle(Paint.Style.FILL);
                paint.setShader(new LinearGradient(0,y-h*.14f,0,y+depth*1.5f,new int[]{Color.TRANSPARENT,Color.argb(31-band*5,127,225,191),Color.TRANSPARENT},new float[]{0,.48f,1},Shader.TileMode.CLAMP));
                canvas.drawPath(ribbon,paint);paint.setShader(null);
            }
            paint.setStyle(Paint.Style.FILL);stars.setSeed(47);for(int i=0;i<35;i++){paint.setColor(Color.argb(30+stars.nextInt(35),230,240,232));canvas.drawCircle(stars.nextFloat()*w,stars.nextFloat()*h*.36f,Math.max(1,h*.0012f),paint);}
            paint.setShader(new LinearGradient(0,h*.4f,0,h,Color.TRANSPARENT,Color.argb(230,5,13,20),Shader.TileMode.CLAMP));canvas.drawRect(0,0,w,h,paint);paint.setShader(null);
            long now=System.currentTimeMillis(),second=now/1000;
            if(second!=lastSecond){lastSecond=second;Date currentDate=new Date(now);clock=DateFormat.getTimeFormat(AmbientActivity.this).format(currentDate);date=new SimpleDateFormat("EEEE  ·  MMMM d",Locale.getDefault()).format(currentDate);long deadline=SleepTimer.deadline(AmbientActivity.this);long left=Math.max(0,(deadline-now+999)/1000);timer=deadline>now?String.format(Locale.US,"SLEEP IN %d:%02d",left/60,left%60):"";}
            float drift=(float)Math.sin(now/600000.0)*h*.007f,x=w*.075f,y=h*.76f+drift;
            paint.setTypeface(Typeface.create("sans-serif-light",Typeface.NORMAL));paint.setTextSize(h*.145f);paint.setColor(Color.rgb(245,241,226));canvas.drawText(clock,x,y,paint);
            paint.setTypeface(Typeface.create("sans-serif",Typeface.NORMAL));paint.setTextSize(h*.029f);paint.setColor(Color.rgb(210,217,211));canvas.drawText(date,x,y+h*.063f,paint);
            paint.setTextSize(h*.018f);paint.setColor(Color.rgb(219,199,148));canvas.drawText("THE FJORD",x,h*.135f,paint);
            if(!timer.isEmpty()){paint.setTextAlign(Paint.Align.RIGHT);paint.setTextSize(h*.021f);canvas.drawText(timer,w*.925f,h*.86f,paint);paint.setTextAlign(Paint.Align.LEFT);}
            long elapsed=SystemClock.uptimeMillis()-began;
            if(elapsed<14000){paint.setTextSize(h*.018f);paint.setColor(Color.argb((int)(180*Math.min(1,(14000-elapsed)/3000f)),226,230,225));canvas.drawText("PRESS BACK OR OK TO RETURN HOME",x,h*.925f,paint);}
        }
    }
}
