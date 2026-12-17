package us.samhc.vikingsremote;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.media.MediaMetadataRetriever;
import android.os.*;
import android.text.format.DateFormat;
import android.view.*;
import android.widget.FrameLayout;
import android.widget.VideoView;
import java.io.*;
import java.text.SimpleDateFormat;
import java.util.*;

/** Local silent artwork video behind a clock. No network or WebView. */
public final class AmbientActivity extends Activity {
    static volatile boolean active=false;
    private static volatile AmbientActivity current;
    private ArtClockView scene;
    private VideoView video;
    private boolean resumed=false,prepared=false,motion=true;
    private int position=0,mediaGeneration=0;
    private final Handler main=new Handler(Looper.getMainLooper());

    static void closeToHome(Context context){new Handler(Looper.getMainLooper()).post(()->{
        AmbientActivity activity=current;if(activity!=null)activity.finish();
        Intent home=context.getPackageManager().getLeanbackLaunchIntentForPackage("tv.dumbtv.home");
        if(home==null)home=new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME);
        home.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);context.startActivity(home);
    });}
    @Override public void onCreate(Bundle saved){
        super.onCreate(saved);current=this;
        motion=getIntent().getBooleanExtra("motion",true);
        if(saved!=null)position=saved.getInt("art_position",0);
        getWindow().setFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN,WindowManager.LayoutParams.FLAG_FULLSCREEN);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN|View.SYSTEM_UI_FLAG_HIDE_NAVIGATION|View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
        FrameLayout layers=new FrameLayout(this);layers.setBackgroundColor(Color.BLACK);
        video=new VideoView(this);video.setFocusable(false);video.setFocusableInTouchMode(false);video.setZOrderOnTop(false);
        if(Build.VERSION.SDK_INT>=26)video.setAudioFocusRequest(0);
        layers.addView(video,new FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT,FrameLayout.LayoutParams.MATCH_PARENT,Gravity.CENTER));
        scene=new ArtClockView(this);layers.addView(scene,new FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT,FrameLayout.LayoutParams.MATCH_PARENT));
        setContentView(layers);
    }
    @Override protected void onNewIntent(Intent intent){
        super.onNewIntent(intent);setIntent(intent);motion=intent.getBooleanExtra("motion",true);
        if(resumed)startMedia();
    }
    @Override public void onResume(){super.onResume();current=this;active=true;resumed=true;scene.start();startMedia();scene.requestFocus();}
    @Override public void onPause(){active=false;resumed=false;if(scene!=null)scene.stop();stopMedia();super.onPause();}
    @Override public void onSaveInstanceState(Bundle out){rememberPosition();out.putInt("art_position",position);super.onSaveInstanceState(out);}
    @Override public void onDestroy(){stopMedia();if(current==this)current=null;if(scene!=null)scene.release();super.onDestroy();}
    @Override public void onBackPressed(){closeToHome(this);}
    @Override public boolean onKeyDown(int key,KeyEvent event){
        if(key==KeyEvent.KEYCODE_DPAD_CENTER||key==KeyEvent.KEYCODE_ENTER||key==KeyEvent.KEYCODE_DPAD_LEFT||key==KeyEvent.KEYCODE_DPAD_RIGHT||key==KeyEvent.KEYCODE_DPAD_UP||key==KeyEvent.KEYCODE_DPAD_DOWN){closeToHome(this);return true;}
        return super.onKeyDown(key,event);
    }
    private File artworkFile(){File directory=getExternalFilesDir(null);return directory==null?null:new File(directory,"background.mp4");}
    private void rememberPosition(){if(video!=null&&prepared)try{position=Math.max(0,video.getCurrentPosition());}catch(RuntimeException ignored){}}
    private void stopMedia(){
        mediaGeneration++;rememberPosition();prepared=false;
        if(video!=null){try{video.stopPlayback();}catch(RuntimeException ignored){}video.setVisibility(View.GONE);}
    }
    private void startMedia(){
        stopMedia();final int generation=mediaGeneration;final File file=artworkFile();
        final boolean local=file!=null&&file.isFile()&&file.length()>0;
        scene.useLocalArtwork(local);
        if(!local){scene.loadFallback();return;}
        if(!motion){loadPoster(file,generation);return;}
        video.setOnPreparedListener(player->{
            if(generation!=mediaGeneration||!resumed||!motion){player.release();return;}
            prepared=true;player.setVolume(0f,0f);player.setLooping(true);
            int duration=player.getDuration();if(position>0)video.seekTo(duration>0?position%duration:position);
            video.start();
        });
        video.setOnErrorListener((player,what,extra)->{
            if(generation==mediaGeneration&&resumed){
                prepared=false;try{video.stopPlayback();}catch(RuntimeException ignored){}
                video.setVisibility(View.GONE);loadPoster(file,generation);
                android.util.Log.w("VikingsRemote","Artwork video unavailable: "+what+"/"+extra);
            }
            return true;
        });
        try{video.setVideoPath(file.getAbsolutePath());video.setVisibility(View.VISIBLE);}
        catch(RuntimeException error){video.setVisibility(View.GONE);loadPoster(file,generation);}
    }
    /** Reduced-motion mode needs one frame, not a paused decoder kept alive. */
    private void loadPoster(final File file,final int generation){
        final int at=position;
        new Thread(()->{
            MediaMetadataRetriever reader=new MediaMetadataRetriever();Bitmap frame=null;
            try{
                reader.setDataSource(file.getAbsolutePath());
                frame=reader.getFrameAtTime(at*1000L,MediaMetadataRetriever.OPTION_CLOSEST_SYNC);
                if(frame!=null){
                    int width=getResources().getDisplayMetrics().widthPixels,height=getResources().getDisplayMetrics().heightPixels;
                    if(width>0&&height>0&&(frame.getWidth()>width||frame.getHeight()>height)){
                        float scale=Math.min((float)width/frame.getWidth(),(float)height/frame.getHeight());
                        Bitmap smaller=Bitmap.createScaledBitmap(frame,Math.max(1,Math.round(frame.getWidth()*scale)),Math.max(1,Math.round(frame.getHeight()*scale)),true);
                        if(smaller!=frame)frame.recycle();frame=smaller;
                    }
                }
            }catch(RuntimeException|OutOfMemoryError ignored){}
            finally{try{reader.release();}catch(RuntimeException ignored){}}
            final Bitmap poster=frame;
            main.post(()->{
                if(poster==null)return;
                if(generation==mediaGeneration&&resumed&&scene!=null)scene.setPoster(poster);
                else poster.recycle();
            });
        },"artwork-poster").start();
    }
    final class ArtClockView extends View {
        private Bitmap image;
        private boolean localArtwork=false,drawing=false;
        private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF crop=new RectF();
        private final long began=SystemClock.uptimeMillis();
        private long lastSecond=-1;
        private String clock="",date="",timer="";
        private final Runnable frame=new Runnable(){public void run(){if(drawing){invalidate();main.postDelayed(this,1000);}}};
        ArtClockView(Context context){super(context);setBackgroundColor(Color.TRANSPARENT);setContentDescription("Artwork and clock. Press Back or OK to return home.");setFocusable(true);}
        void useLocalArtwork(boolean local){localArtwork=local;clearImage();invalidate();}
        void setPoster(Bitmap poster){clearImage();image=poster;invalidate();}
        void loadFallback(){
            if(image!=null)return;
            try(InputStream in=getAssets().open("fjord.png")){BitmapFactory.Options options=new BitmapFactory.Options();options.inPreferredConfig=Bitmap.Config.RGB_565;image=BitmapFactory.decodeStream(in,null,options);}catch(IOException ignored){}
            invalidate();
        }
        private void clearImage(){if(image!=null){image.recycle();image=null;}}
        void start(){if(drawing)return;drawing=true;main.post(frame);}
        void stop(){drawing=false;main.removeCallbacks(frame);}
        void release(){stop();clearImage();}
        @Override public boolean onTouchEvent(MotionEvent event){if(event.getAction()==MotionEvent.ACTION_UP)closeToHome(AmbientActivity.this);return true;}
        @Override protected void onDraw(Canvas canvas){
            super.onDraw(canvas);float w=getWidth(),h=getHeight();if(w<=0||h<=0)return;
            paint.reset();paint.setAntiAlias(true);paint.setFilterBitmap(true);
            // Transparent over a valid video; static fallback is only for other installs.
            if(!localArtwork)canvas.drawColor(Color.rgb(8,20,29));
            if(image!=null){float scale=Math.max(w/image.getWidth(),h/image.getHeight());float iw=image.getWidth()*scale,ih=image.getHeight()*scale;crop.set((w-iw)/2,(h-ih)/2,(w+iw)/2,(h+ih)/2);canvas.drawBitmap(image,null,crop,paint);}
            paint.setShader(new LinearGradient(0,h*.44f,0,h,Color.TRANSPARENT,Color.argb(190,4,8,12),Shader.TileMode.CLAMP));canvas.drawRect(0,0,w,h,paint);paint.setShader(null);
            long now=System.currentTimeMillis(),second=now/1000;
            if(second!=lastSecond){lastSecond=second;Date currentDate=new Date(now);clock=DateFormat.getTimeFormat(AmbientActivity.this).format(currentDate);date=new SimpleDateFormat("EEEE, MMMM d",Locale.getDefault()).format(currentDate);long deadline=SleepTimer.deadline(AmbientActivity.this);long left=Math.max(0,(deadline-now+999)/1000);timer=deadline>now?String.format(Locale.US,"Sleep in %d:%02d",left/60,left%60):"";}
            float drift=motion?(float)Math.sin(now/600000.0)*h*.007f:0,x=w*.075f,y=h*.76f+drift;
            paint.setTypeface(Typeface.create("sans-serif-light",Typeface.NORMAL));paint.setTextSize(h*.145f);paint.setColor(Color.rgb(245,241,226));canvas.drawText(clock,x,y,paint);
            paint.setTypeface(Typeface.create("sans-serif",Typeface.NORMAL));paint.setTextSize(h*.029f);paint.setColor(Color.rgb(210,217,211));canvas.drawText(date,x,y+h*.063f,paint);
            if(!timer.isEmpty()){paint.setTextAlign(Paint.Align.RIGHT);paint.setTextSize(h*.021f);paint.setColor(Color.rgb(219,199,148));canvas.drawText(timer,w*.925f,h*.86f,paint);paint.setTextAlign(Paint.Align.LEFT);}
            long elapsed=SystemClock.uptimeMillis()-began;
            if(elapsed<14000){float fade=motion?Math.min(1,(14000-elapsed)/3000f):1;paint.setTextSize(h*.018f);paint.setColor(Color.argb((int)(180*fade),226,230,225));canvas.drawText("Back or OK to exit",x,h*.925f,paint);}
        }
    }
}
