package com.roomlens.guard;

import android.Manifest;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Base64;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.Surface;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.ComponentActivity;
import androidx.camera.core.Camera;
import androidx.camera.core.CameraSelector;
import androidx.camera.core.FocusMeteringAction;
import androidx.camera.core.ImageAnalysis;
import androidx.camera.core.ImageProxy;
import androidx.camera.core.Preview;
import androidx.camera.core.UseCaseGroup;
import androidx.camera.core.ViewPort;
import androidx.camera.lifecycle.ProcessCameraProvider;
import androidx.camera.view.PreviewView;
import androidx.camera.view.transform.CoordinateTransform;
import androidx.camera.view.transform.ImageProxyTransformFactory;
import androidx.camera.view.transform.OutputTransform;
import androidx.core.content.ContextCompat;

import com.google.common.util.concurrent.ListenableFuture;
import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.text.DateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

public class MainActivity extends ComponentActivity implements SensorEventListener {
    private static final int BG=0xff0b090b,PANEL=0xff181215,INNER=0xff100c0e,BORDER=0xff37272d,TEXT=0xfffaf3f5,SUB=0xffbfb2b6,ACCENT=0xffff697b,PRIMARY=0xffb7223e,WARN=0xfff1c27c;
    private static final int CAMERA_PERMISSION=7,EXPORT_REQUEST=9;
    private static final String[] ZONES={"Bed & headboard","Bathroom & vanity","Desk & electronics","TV & media area","Ceiling & wall fixtures","Mirrors & wall décor","Wardrobe & storage","Entry & common area"};
    private static final String[] ZONE_HINTS={"Check visible objects facing the sleeping area.","Inspect shelves, mirrors, vents, and visible fixtures.","Check clocks, chargers, and accessories.","Look at unfamiliar openings and objects.","Observe fixtures without touching or removing them.","Check unfamiliar objects or openings near décor.","Inspect visible shelves and objects.","Check furniture and objects near the door."};
    private static final String[] REASONS={"Possible lens reflection","Unexpected light point","Unusual opening or object","Magnetic field change","Other observation"};
    private final Handler main=new Handler(Looper.getMainLooper());
    private final ExecutorService analyzer=Executors.newSingleThreadExecutor();
    private LinearLayout root,body,nav;
    private ScrollView scroll;
    private Button[] navButtons=new Button[3];
    private int tab=0,checkedMask=0,facing=CameraSelector.LENS_FACING_BACK;
    private SharedPreferences prefs;
    private JSONArray findings=new JSONArray();
    private long roomStarted;
    private String pendingReport;
    private PreviewView preview;
    private ScanOverlay overlay;
    private LinearLayout placeholder;
    private TextView cameraStatus,points,scanTime,scanHint,modeAdvice,flagCount;
    private Button startButton,torchButton,flipButton,zoomButton;
    private Button[] modes=new Button[3];
    private SeekBar sensitivityBar;
    private ProcessCameraProvider provider;
    private Camera camera;
    private volatile boolean cameraRunning=false,cameraPending=false;
    private boolean torchOn=false;
    private volatile long generation=0,modeGeneration=0;
    private volatile int scanMode=PointDetector.LENS,sensitivity=50;
    private long startedAt=0,lastSample=0,trackGen=-1,trackMode=-1;
    private List<PointDetector.Point> tracks=new ArrayList<>();
    private SensorManager sensorManager;
    private Sensor magnetometer;
    private boolean sensorRunning=false;
    private double field=Double.NaN,baseline=Double.NaN,peak=0;
    private TextView magneticValue,magneticDelta,magneticPeak,magneticStatus;
    private Button sensorStart,baselineButton;
    private final Runnable tick=new Runnable(){public void run(){
        if(cameraRunning&&scanTime!=null){long s=(SystemClock.elapsedRealtime()-startedAt)/1000;scanTime.setText(String.format(Locale.US,"%02d:%02d",s/60,s%60));main.postDelayed(this,250);}
    }};

    @Override public void onCreate(Bundle saved){
        super.onCreate(saved);
        getWindow().setStatusBarColor(0xff120d10);getWindow().setNavigationBarColor(0xff120d10);
        prefs=getSharedPreferences("roomlens_private",MODE_PRIVATE);loadRoom();
        sensorManager=(SensorManager)getSystemService(SENSOR_SERVICE);
        magnetometer=sensorManager==null?null:sensorManager.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD);
        root=column();root.setBackgroundColor(BG);
        root.setOnApplyWindowInsetsListener((v,insets)->{
            if(Build.VERSION.SDK_INT>=30){android.graphics.Insets e=insets.getInsets(WindowInsets.Type.systemBars());v.setPadding(e.left,e.top,e.right,e.bottom);}
            else v.setPadding(insets.getSystemWindowInsetLeft(),insets.getSystemWindowInsetTop(),insets.getSystemWindowInsetRight(),insets.getSystemWindowInsetBottom());
            return insets;
        });
        // Use edge-to-edge explicitly, then reserve space for system bars.
        if(Build.VERSION.SDK_INT>=30)getWindow().setDecorFitsSystemWindows(false);
        LinearLayout header=row();header.setGravity(Gravity.CENTER_VERTICAL);header.setPadding(dp(16),dp(11),dp(16),dp(11));header.setBackgroundColor(0xff120d10);
        LinearLayout brand=column();brand.addView(text("RoomLens Guard",21,TEXT,true));brand.addView(text("Private room inspection",12,SUB,false));header.addView(brand,new LinearLayout.LayoutParams(0,-2,1));
        Button help=button("Help",false);help.setOnClickListener(v->showHelp());header.addView(help,new LinearLayout.LayoutParams(dp(76),dp(44)));root.addView(header);
        scroll=new ScrollView(this);scroll.setFillViewport(true);scroll.setClipToPadding(false);body=column();body.setPadding(dp(12),dp(14),dp(12),dp(18));scroll.addView(body,new ScrollView.LayoutParams(-1,-2));root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        nav=row();nav.setPadding(dp(8),dp(7),dp(8),dp(7));nav.setBackgroundColor(0xff120d10);
        String[] labels={"◉  Scan","◈  Magnetic","☷  Review"};
        for(int i=0;i<3;i++){final int index=i;navButtons[i]=button(labels[i],false);navButtons[i].setTextSize(13);navButtons[i].setOnClickListener(v->showTab(index));LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,dp(48),1);p.setMargins(dp(3),0,dp(3),0);nav.addView(navButtons[i],p);}
        root.addView(nav);setContentView(root);root.requestApplyInsets();showTab(0);
    }
    private int dp(float n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private LinearLayout column(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);return l;}
    private LinearLayout row(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.HORIZONTAL);return l;}
    private GradientDrawable bg(int fill,int border,int radius){GradientDrawable d=new GradientDrawable();d.setColor(fill);d.setCornerRadius(dp(radius));if(border!=0)d.setStroke(dp(1),border);return d;}
    private TextView text(String s,float size,int color,boolean bold){TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(color);if(bold)t.setTypeface(Typeface.DEFAULT,Typeface.BOLD);t.setLineSpacing(dp(2),1f);return t;}
    private android.graphics.drawable.RippleDrawable buttonBackground(boolean active){return new android.graphics.drawable.RippleDrawable(ColorStateList.valueOf(active?0x30ffffff:0x36ff697b),bg(active?PRIMARY:0xff26191e,active?0xffda4962:BORDER,11),null);}
    private Button button(String s,boolean primary){Button b=new Button(this);b.setText(s);b.setAllCaps(false);b.setTextSize(14);b.setTextColor(primary?0xfffff4f6:TEXT);b.setTypeface(Typeface.DEFAULT,Typeface.BOLD);b.setPadding(dp(7),dp(5),dp(7),dp(5));b.setMinHeight(dp(42));b.setMinimumHeight(dp(42));b.setMinWidth(0);b.setMinimumWidth(0);b.setBackground(buttonBackground(primary));b.setStateListAnimator(null);return b;}
    private void styleButton(Button b,boolean active){if(b==null)return;b.setBackground(buttonBackground(active));b.setTextColor(active?0xfffff4f6:TEXT);}
    private void enabled(Button b,boolean enable){if(b!=null){b.setEnabled(enable);b.setAlpha(enable?1f:.42f);}}
    private void add(LinearLayout parent,View v,int top){LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.topMargin=dp(top);parent.addView(v,p);}
    private LinearLayout card(){LinearLayout l=column();l.setPadding(dp(14),dp(14),dp(14),dp(14));l.setBackground(bg(PANEL,BORDER,16));add(body,l,12);return l;}
    private void addWeighted(LinearLayout r,View v){LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,dp(47),1);p.setMargins(dp(3),0,dp(3),0);r.addView(v,p);}
    private void headline(String h,String sub){add(body,text(h,29,TEXT,true),0);add(body,text(sub,15,SUB,false),5);}
    private void note(LinearLayout c,String message){TextView t=text(message,13,0xffe4c9a2,false);t.setPadding(dp(12),dp(11),dp(12),dp(11));t.setBackground(bg(0xff241f19,0xff553f2a,10));add(c,t,12);}
    private void setNote(TextView t,String s){if(t!=null)t.setText(s);}
    private void toast(String s){Toast.makeText(this,s,Toast.LENGTH_LONG).show();}
    private void showTab(int next){
        if(tab==0)stopCamera(false);if(tab==1)stopMagnetic();
        tab=next;for(int i=0;i<3;i++)styleButton(navButtons[i],i==tab);
        body.removeAllViews();scroll.scrollTo(0,0);if(tab==0)buildScan();else if(tab==1)buildMagnetic();else buildReview();
    }

    private void buildScan(){
        headline("Inspect your room","Look for visible clues. No phone can confirm a room is camera-free.");
        LinearLayout c=card();LinearLayout top=row();top.setGravity(Gravity.CENTER_VERTICAL);TextView heading=text("Live room scanner",19,TEXT,true);top.addView(heading,new LinearLayout.LayoutParams(0,-2,1));cameraStatus=text("Camera off",12,SUB,true);top.addView(cameraStatus);add(c,top,0);
        LinearLayout modeRow=row();String[] names={"◉  Lens","☾  Night / IR","▣  Visual"};for(int i=0;i<3;i++){final int m=i;modes[i]=button(names[i],m==scanMode);modes[i].setTextSize(13);modes[i].setOnClickListener(v->setMode(m));addWeighted(modeRow,modes[i]);}add(c,modeRow,13);
        FrameLayout frame=new FrameLayout(this);frame.setBackground(bg(0xff090709,0xff60313c,14));frame.setClipToOutline(true);preview=new PreviewView(this);preview.setImplementationMode(PreviewView.ImplementationMode.COMPATIBLE);preview.setScaleType(PreviewView.ScaleType.FILL_CENTER);
        frame.addView(preview,new FrameLayout.LayoutParams(-1,-1));
        overlay=new ScanOverlay();frame.addView(overlay,new FrameLayout.LayoutParams(-1,-1));
        placeholder=column();placeholder.setGravity(Gravity.CENTER);placeholder.setPadding(dp(24),dp(20),dp(24),dp(20));placeholder.setBackground(bg(0xff1d0e14,0xff4f2631,14));
        Radar radar=new Radar();placeholder.addView(radar,new LinearLayout.LayoutParams(dp(92),dp(92)));TextView ready=text("Ready to scan",22,TEXT,true);ready.setGravity(Gravity.CENTER);add(placeholder,ready,11);TextView desc=text("Enable the camera and sweep slowly across the room.",14,SUB,false);desc.setGravity(Gravity.CENTER);add(placeholder,desc,5);
        Button center=button("Start camera scan",true);center.setOnClickListener(v->startScan());LinearLayout.LayoutParams centerParams=new LinearLayout.LayoutParams(-2,dp(46));centerParams.gravity=Gravity.CENTER;centerParams.topMargin=dp(14);placeholder.addView(center,centerParams);frame.addView(placeholder,new FrameLayout.LayoutParams(-1,-1));
        LinearLayout.LayoutParams fp=new LinearLayout.LayoutParams(-1,dp(330));fp.topMargin=dp(12);c.addView(frame,fp);
        preview.setOnTouchListener((v,event)->{if(event.getAction()==MotionEvent.ACTION_UP&&camera!=null&&cameraRunning){try{var point=preview.getMeteringPointFactory().createPoint(event.getX(),event.getY());camera.getCameraControl().startFocusAndMetering(new FocusMeteringAction.Builder(point,FocusMeteringAction.FLAG_AF|FocusMeteringAction.FLAG_AE).setAutoCancelDuration(3,TimeUnit.SECONDS).build());setNote(scanHint,"Focus requested · inspect small points from several angles.");}catch(Exception ignored){}return true;}return cameraRunning;});
        LinearLayout controls=row();startButton=button("Start scan",true);startButton.setOnClickListener(v->{if(cameraRunning||cameraPending)stopCamera(true);else startScan();});addWeighted(controls,startButton);torchButton=button("☼  Light",false);torchButton.setOnClickListener(v->toggleTorch(!torchOn));addWeighted(controls,torchButton);flipButton=button("⇄  Flip",false);flipButton.setOnClickListener(v->flipCamera());addWeighted(controls,flipButton);Button flag=button("⚑  Flag",false);flag.setTextColor(WARN);flag.setOnClickListener(v->showFlag());addWeighted(controls,flag);add(c,controls,10);
        LinearLayout zoomRow=row();zoomRow.setGravity(Gravity.CENTER_VERTICAL);scanHint=text("Tap the preview to focus when scanning.",13,SUB,false);zoomRow.addView(scanHint,new LinearLayout.LayoutParams(0,-2,1));zoomButton=button("1×",false);zoomButton.setOnClickListener(v->zoom());zoomRow.addView(zoomButton,new LinearLayout.LayoutParams(dp(61),dp(42)));add(c,zoomRow,8);
        LinearLayout tuning=row();tuning.setGravity(Gravity.CENTER_VERTICAL);TextView tune=text("Sensitivity",13,SUB,false);tuning.addView(tune);sensitivityBar=new SeekBar(this);sensitivityBar.setMax(100);sensitivityBar.setProgress(sensitivity);sensitivityBar.setProgressTintList(ColorStateList.valueOf(ACCENT));sensitivityBar.setThumbTintList(ColorStateList.valueOf(ACCENT));tuning.addView(sensitivityBar,new LinearLayout.LayoutParams(0,dp(48),1));TextView sense=text(sensText(),13,SUB,true);tuning.addView(sense);
        sensitivityBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){public void onProgressChanged(SeekBar b,int p,boolean from){sensitivity=p;modeGeneration++;sense.setText(sensText());}public void onStartTrackingTouch(SeekBar b){}public void onStopTrackingTouch(SeekBar b){}});add(c,tuning,5);
        LinearLayout stats=row();stats.setBackground(bg(INNER,BORDER,12));points=metric(stats,"VISIBLE POINTS","—");scanTime=metric(stats,"SCAN TIME","00:00");flagCount=metric(stats,"FLAGGED",String.valueOf(findings.length()));add(c,stats,7);
        modeAdvice=text("",13,0xffe4c9a2,false);modeAdvice.setPadding(dp(12),dp(11),dp(12),dp(11));modeAdvice.setBackground(bg(0xff241f19,0xff553f2a,10));add(c,modeAdvice,12);
        note(c,"Highlights are ordinary visible-light clues, not camera identifications. A negative scan does not prove privacy.");setMode(scanMode);updateControls();
    }
    private String sensText(){return sensitivity<34?"Low":sensitivity>66?"High":"Balanced";}
    private TextView metric(LinearLayout parent,String label,String val){LinearLayout x=column();x.setGravity(Gravity.CENTER);x.setPadding(dp(3),dp(12),dp(3),dp(12));TextView key=text(label,10,SUB,true);key.setGravity(Gravity.CENTER);x.addView(key);TextView value=text(val,23,TEXT,true);value.setGravity(Gravity.CENTER);x.addView(value);parent.addView(x,new LinearLayout.LayoutParams(0,-2,1));return value;}
    private void setMode(int mode){scanMode=mode;modeGeneration++;if(modes[0]==null)return;for(int i=0;i<3;i++)styleButton(modes[i],mode==i);if(overlay!=null)overlay.setPoints(new ArrayList<>());setNote(points,cameraRunning&&mode!=PointDetector.VISUAL?"0":"—");if(sensitivityBar!=null)sensitivityBar.setEnabled(mode!=PointDetector.VISUAL);
        String[] advice={"Dim lights if safe. Use the rear flashlight if available. Sweep at varying angles and inspect small highlights manually.","Turn the flashlight off. A TV remote may help you test whether this phone camera sees near-infrared emission. Many cameras filter IR; absence of purple or white points is not proof.","Inspect unfamiliar objects directly. Look for unusual openings or contraptions without touching electrical fixtures."};
        setNote(modeAdvice,advice[mode]);if(mode==PointDetector.NIGHT&&torchOn)toggleTorch(false);
    }
    private void startScan(){if(tab!=0||cameraRunning||cameraPending)return;if(checkSelfPermission(Manifest.permission.CAMERA)!=PackageManager.PERMISSION_GRANTED){requestPermissions(new String[]{Manifest.permission.CAMERA},CAMERA_PERMISSION);return;}bindCamera();}
    @Override public void onRequestPermissionsResult(int request,String[] permissions,int[] grant){super.onRequestPermissionsResult(request,permissions,grant);if(request==CAMERA_PERMISSION){if(grant.length>0&&grant[0]==PackageManager.PERMISSION_GRANTED){if(tab==0)startScan();}else setNote(cameraStatus,"Permission denied");}}
    private void bindCamera(){
        if(preview==null||tab!=0)return;
        long session=++generation;cameraPending=true;cameraRunning=false;updateControls();setNote(cameraStatus,"Starting…");setNote(scanHint,"Opening camera…");
        ListenableFuture<ProcessCameraProvider> f=ProcessCameraProvider.getInstance(this);
        f.addListener(()->{
            if(session!=generation||tab!=0)return;
            try{
                provider=f.get();CameraSelector selector=new CameraSelector.Builder().requireLensFacing(facing).build();
                if(!provider.hasCamera(selector)){cameraPending=false;setNote(scanHint,"This camera is not available. Try the other camera.");setNote(cameraStatus,"Unavailable");updateControls();return;}
                preview.post(()->{
                    if(session!=generation||tab!=0)return;
                    try{
                        ViewPort vp=preview.getViewPort();
                        if(vp==null)throw new IllegalStateException("Preview has not been laid out");
                        int rotation=preview.getDisplay()==null?Surface.ROTATION_0:preview.getDisplay().getRotation();
                        Preview p=new Preview.Builder().setTargetRotation(rotation).build();p.setSurfaceProvider(preview.getSurfaceProvider());
                        ImageAnalysis analysis=new ImageAnalysis.Builder().setTargetRotation(rotation).setTargetResolution(new android.util.Size(640,480)).setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888).setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST).build();
                        analysis.setAnalyzer(analyzer,image->analyze(image,session));
                        UseCaseGroup group=new UseCaseGroup.Builder().setViewPort(vp).addUseCase(p).addUseCase(analysis).build();
                        provider.unbindAll();camera=provider.bindToLifecycle(this,selector,group);
                        cameraPending=false;cameraRunning=true;torchOn=false;startedAt=SystemClock.elapsedRealtime();placeholder.setVisibility(View.GONE);getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
                        setNote(cameraStatus,"Camera active");setNote(scanHint,"Tap to focus. Sweep slowly across the room.");updateControls();main.removeCallbacks(tick);main.post(tick);
                        if(scanMode==PointDetector.LENS&&!camera.getCameraInfo().hasFlashUnit())setNote(scanHint,"This camera has no torch. Use a separate flashlight.");
                    }catch(Exception ex){stopCamera(false);setNote(cameraStatus,"Camera unavailable");setNote(scanHint,"Could not bind camera. Close other camera apps and try again.");}
                });
            }catch(Exception ex){stopCamera(false);setNote(cameraStatus,"Camera unavailable");setNote(scanHint,"Could not open the camera. Please try again.");}
        },ContextCompat.getMainExecutor(this));
    }
    private void stopCamera(boolean update){
        generation++;cameraRunning=false;cameraPending=false;torchOn=false;main.removeCallbacks(tick);
        if(camera!=null){try{camera.getCameraControl().enableTorch(false);}catch(Exception ignored){}}
        if(provider!=null){try{provider.unbindAll();}catch(Exception ignored){}}
        camera=null;getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        if(overlay!=null)overlay.setPoints(new ArrayList<>());if(placeholder!=null)placeholder.setVisibility(View.VISIBLE);
        if(update){setNote(cameraStatus,"Camera off");setNote(points,"—");setNote(scanHint,"Tap the preview to focus when scanning.");}
        updateControls();
    }
    private void updateControls(){
        if(startButton==null)return;startButton.setText(cameraRunning||cameraPending?"Stop scan":"Start scan");styleButton(startButton,!cameraRunning&&!cameraPending);
        boolean hasTorch=cameraRunning&&camera!=null&&camera.getCameraInfo().hasFlashUnit();enabled(torchButton,hasTorch);styleButton(torchButton,torchOn);enabled(flipButton,!cameraPending); // allow switching even if one camera is unavailable
        enabled(zoomButton,cameraRunning&&camera!=null);if(!cameraRunning&&zoomButton!=null)zoomButton.setText("1×");
    }
    private void toggleTorch(boolean target){
        Camera c=camera;if(c==null||!cameraRunning||!c.getCameraInfo().hasFlashUnit()){toast("Flashlight is unavailable for this camera.");return;}
        try{ListenableFuture<Void> task=c.getCameraControl().enableTorch(target);task.addListener(()->{try{task.get();if(c!=camera)return;torchOn=target;updateControls();}catch(Exception e){setNote(scanHint,"Could not change the flashlight.");}},ContextCompat.getMainExecutor(this));}catch(Exception ex){setNote(scanHint,"Flashlight unavailable.");}
    }
    private void flipCamera(){
        if(cameraPending)return;
        int target=facing==CameraSelector.LENS_FACING_BACK?CameraSelector.LENS_FACING_FRONT:CameraSelector.LENS_FACING_BACK;
        if(provider!=null){try{if(!provider.hasCamera(new CameraSelector.Builder().requireLensFacing(target).build())){toast("No alternate camera available.");return;}}catch(Exception ignored){}}
        boolean was=cameraRunning;stopCamera(true);facing=target;setNote(scanHint,facing==CameraSelector.LENS_FACING_FRONT?"Front camera selected.":"Rear camera selected.");if(was)startScan();
    }
    private void zoom(){
        Camera c=camera;if(c==null)return;
        var z=c.getCameraInfo().getZoomState().getValue();if(z==null){toast("Zoom unavailable.");return;}
        float target=z.getZoomRatio()>=1.7f?Math.max(1f,z.getMinZoomRatio()):Math.min(2f,z.getMaxZoomRatio());
        if(Math.abs(target-z.getZoomRatio())<.01){toast("Additional zoom unavailable.");return;}
        c.getCameraControl().setZoomRatio(target);zoomButton.setText(String.format(Locale.US,"%.1f×",target));
    }
    private void analyze(ImageProxy image,long session){
        try{
            long now=SystemClock.elapsedRealtime(),mg=modeGeneration;int currentMode=scanMode,threshold=sensitivity;
            if(session!=generation||!cameraRunning||currentMode==PointDetector.VISUAL)return;
            if(trackGen!=session||trackMode!=mg){tracks=new ArrayList<>();trackGen=session;trackMode=mg;lastSample=0;}
            if(now-lastSample<135)return;lastSample=now;
            int iw=image.getWidth(),ih=image.getHeight();float scale=Math.min(1,420f/Math.max(iw,ih));int w=Math.max(12,Math.round(iw*scale)),h=Math.max(12,Math.round(ih*scale));
            ImageProxy.PlaneProxy plane=image.getPlanes()[0];ByteBuffer b=plane.getBuffer();int base=b.position(),stride=plane.getRowStride(),pixel=plane.getPixelStride();if(pixel<4)throw new IllegalStateException("Unexpected pixel format");
            int[] rgb=new int[w*h];
            for(int y=0;y<h;y++){int yy=Math.min(ih-1,(int)((y+.5f)*ih/h));int row=base+yy*stride;for(int x=0;x<w;x++){int xx=Math.min(iw-1,(int)((x+.5f)*iw/w)),idx=row+xx*pixel;if(idx+2>=b.limit())continue;rgb[y*w+x]=((b.get(idx)&255)<<16)|((b.get(idx+1)&255)<<8)|(b.get(idx+2)&255);}}
            tracks=PointDetector.track(tracks,PointDetector.find(rgb,w,h,currentMode,threshold),Math.max(11,Math.min(w,h)*.062f));
            List<PointDetector.Point> stable=new ArrayList<>();for(PointDetector.Point p:tracks)if(p.hits>=2)stable.add(p);
            // Coordinates are in the original, unrotated, uncropped image buffer.
            // CameraX uses the shared ViewPort to map them to the matching preview.
            ImageProxyTransformFactory factory=new ImageProxyTransformFactory();
            factory.setUsingCropRect(false);factory.setUsingRotationDegrees(false);
            OutputTransform src=factory.getOutputTransform(image);
            main.post(()->{
                if(session!=generation||mg!=modeGeneration||tab!=0||!cameraRunning||overlay==null||preview==null)return;
                try{
                    OutputTransform dst=preview.getOutputTransform();if(dst==null)return;
                    CoordinateTransform transform=new CoordinateTransform(src,dst);
                    List<float[]> draw=new ArrayList<>();
                    for(PointDetector.Point p:stable){float x=(p.x+.5f)*iw/w,y=(p.y+.5f)*ih/h,r=p.r*iw/w;float[] pos={x,y,x+r,y};transform.mapPoints(pos);float rr=(float)Math.hypot(pos[2]-pos[0],pos[3]-pos[1]);if(pos[0]>=0&&pos[1]>=0&&pos[0]<overlay.getWidth()&&pos[1]<overlay.getHeight())draw.add(new float[]{pos[0],pos[1],Math.max(dp(5),rr)});}
                    overlay.setPoints(draw);setNote(points,String.valueOf(draw.size()));
                }catch(Exception e){overlay.setPoints(new ArrayList<>());setNote(points,"—");}
            });
        }catch(Exception ex){main.post(()->{if(session==generation&&tab==0){setNote(points,"—");setNote(scanHint,"Frame analysis unavailable; use Visual mode or restart the camera.");if(overlay!=null)overlay.setPoints(new ArrayList<>());}});}
        finally{image.close();}
    }
    private class ScanOverlay extends View{
        final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);List<float[]> marks=new ArrayList<>();
        ScanOverlay(){super(MainActivity.this);setClickable(false);setFocusable(false);}
        void setPoints(List<float[]> p){marks=p;invalidate();}
        @Override protected void onDraw(Canvas c){super.onDraw(c);float a=dp(13),b=dp(25),ww=getWidth(),hh=getHeight();paint.setStrokeWidth(dp(2));paint.setColor(ACCENT);paint.setStyle(Paint.Style.STROKE);c.drawLine(a,a,a+b,a,paint);c.drawLine(a,a,a,a+b,paint);c.drawLine(ww-a,a,ww-a-b,a,paint);c.drawLine(ww-a,a,ww-a,a+b,paint);c.drawLine(a,hh-a,a+b,hh-a,paint);c.drawLine(a,hh-a,a,hh-a-b,paint);c.drawLine(ww-a,hh-a,ww-a-b,hh-a,paint);c.drawLine(ww-a,hh-a,ww-a,hh-a-b,paint);
            paint.setColor(WARN);paint.setStrokeWidth(dp(2));for(float[] m:marks)c.drawCircle(m[0],m[1],m[2],paint);}
    }
    private class Radar extends View{
        final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);Radar(){super(MainActivity.this);}
        @Override protected void onDraw(Canvas c){float x=getWidth()/2f,y=getHeight()/2f,r=Math.min(x,y)-dp(2);p.setColor(0xff72303e);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(dp(1));c.drawCircle(x,y,r,p);c.drawCircle(x,y,r*.66f,p);c.drawCircle(x,y,r*.33f,p);c.drawLine(x-r,y,x+r,y,p);c.drawLine(x,y-r,x,y+r,p);p.setColor(0x55d82b4b);p.setStyle(Paint.Style.FILL);c.drawArc(new RectF(x-r,y-r,x+r,y+r),-90,58,true,p);p.setColor(ACCENT);c.drawCircle(x,y,dp(4),p);}
    }

    private void buildMagnetic(){
        headline("Magnetic field","Use the phone’s magnetometer to observe local magnetic-field changes.");
        LinearLayout c=card();add(c,text("Live field strength",17,SUB,true),0);magneticValue=text("—  µT",45,ACCENT,true);add(c,magneticValue,10);magneticStatus=text(magnetometer==null?"Magnetometer unavailable on this phone.":"Sensor off. Start and set a baseline away from objects.",15,SUB,false);add(c,magneticStatus,5);
        LinearLayout stats=row();stats.setBackground(bg(INNER,BORDER,12));magneticDelta=metric(stats,"FROM BASELINE","—");magneticPeak=metric(stats,"PEAK CHANGE","—");add(c,stats,15);
        sensorStart=button("Start sensor",true);sensorStart.setOnClickListener(v->{if(sensorRunning)stopMagnetic();else startMagnetic();});add(c,sensorStart,15);enabled(sensorStart,magnetometer!=null);
        baselineButton=button("Set baseline",false);baselineButton.setOnClickListener(v->{if(Double.isFinite(field)){baseline=field;peak=0;updateMagnetic();}});add(c,baselineButton,8);enabled(baselineButton,false);
        Button flag=button("⚑  Flag an observation",false);flag.setOnClickListener(v->showFlag());add(c,flag,8);
        note(c,"This is not an RF detector. Magnets, speakers, wiring, metal, and the phone case can affect the reading. A change does not identify a camera, and many cameras produce no distinct magnetic reading.");
        LinearLayout guide=card();add(guide,text("How to use",18,TEXT,true),0);add(guide,text("1. Remove magnetic accessories if practical.\n2. Start the sensor and hold the phone away from nearby objects.\n3. Set a baseline, then approach visible objects slowly without touching them.\n4. Investigate any change visually; never rely on this reading alone.",15,SUB,false),9);
    }
    private void startMagnetic(){if(magnetometer==null)return;field=Double.NaN;baseline=Double.NaN;peak=0;sensorRunning=sensorManager.registerListener(this,magnetometer,SensorManager.SENSOR_DELAY_UI);if(!sensorRunning){setNote(magneticStatus,"Sensor not available.");return;}sensorStart.setText("Stop sensor");styleButton(sensorStart,false);setNote(magneticStatus,"Waiting for the first measurement…");}
    private void stopMagnetic(){if(sensorManager!=null)sensorManager.unregisterListener(this);sensorRunning=false;if(sensorStart!=null){sensorStart.setText("Start sensor");styleButton(sensorStart,true);}enabled(baselineButton,false);if(magneticStatus!=null)setNote(magneticStatus,"Sensor stopped · last measurement retained.");}
    @Override public void onSensorChanged(SensorEvent e){if(!sensorRunning||tab!=1||e.sensor.getType()!=Sensor.TYPE_MAGNETIC_FIELD||e.values.length<3)return;double m=Math.sqrt(e.values[0]*e.values[0]+e.values[1]*e.values[1]+e.values[2]*e.values[2]);if(!Double.isFinite(m))return;field=Double.isFinite(field)?field*.72+m*.28:m;if(Double.isFinite(baseline))peak=Math.max(peak,Math.abs(field-baseline));updateMagnetic();}
    @Override public void onAccuracyChanged(Sensor sensor,int accuracy){}
    private void updateMagnetic(){if(magneticValue==null||!Double.isFinite(field))return;setNote(magneticValue,String.format(Locale.US,"%.1f µT",field));enabled(baselineButton,sensorRunning);if(Double.isFinite(baseline)){double delta=field-baseline;setNote(magneticDelta,String.format(Locale.US,"%+.1f",delta));setNote(magneticPeak,String.format(Locale.US,"%.1f",peak));setNote(magneticStatus,Math.abs(delta)>20?"Field differs from baseline. Inspect visually; this is not a camera alert.":"Field compared with your baseline; not a camera measurement.");}else{setNote(magneticDelta,"—");setNote(magneticPeak,"—");setNote(magneticStatus,"Ready to set a baseline away from nearby objects.");}}

    private void loadRoom(){checkedMask=prefs.getInt("checked",0);roomStarted=prefs.getLong("started",System.currentTimeMillis());try{findings=new JSONArray(prefs.getString("findings","[]"));}catch(Exception e){findings=new JSONArray();}}
    private void saveRoom(){prefs.edit().putInt("checked",checkedMask).putLong("started",roomStarted).putString("findings",findings.toString()).apply();}
    private String date(long when){return DateFormat.getDateTimeInstance(DateFormat.MEDIUM,DateFormat.SHORT).format(new Date(when));}
    private void buildReview(){
        headline("Room sweep","Check each area and document anything that deserves another look.");
        LinearLayout c=card();TextView progress=text(Integer.bitCount(checkedMask)+" / "+ZONES.length+" areas checked",18,ACCENT,true);add(c,progress,0);
        for(int i=0;i<ZONES.length;i++){final int index=i;CheckBox box=new CheckBox(this);box.setText(ZONES[i]);box.setTextColor(TEXT);box.setTextSize(15);box.setButtonTintList(ColorStateList.valueOf(ACCENT));box.setChecked((checkedMask&(1<<i))!=0);add(c,box,8);TextView hint=text(ZONE_HINTS[i],13,SUB,false);hint.setPadding(dp(37),0,0,dp(3));add(c,hint,0);box.setOnCheckedChangeListener((b,on)->{if(on)checkedMask|=1<<index;else checkedMask&=~(1<<index);saveRoom();progress.setText(Integer.bitCount(checkedMask)+" / "+ZONES.length+" areas checked");});}
        LinearLayout f=card();add(f,text("Flagged objects · "+findings.length(),19,TEXT,true),0);
        if(findings.length()==0)add(f,text("No observations saved. Flag an object while scanning, or add a note here.",14,SUB,false),7);
        for(int i=findings.length()-1;i>=0;i--){JSONObject obj=findings.optJSONObject(i);if(obj==null)continue;final int index=i;LinearLayout item=column();item.setPadding(dp(11),dp(11),dp(11),dp(11));item.setBackground(bg(INNER,BORDER,10));add(item,text(obj.optString("reason"),15,WARN,true),0);add(item,text(obj.optString("zone")+" · "+date(obj.optLong("time")),12,SUB,false),3);String n=obj.optString("note");if(!n.isEmpty())add(item,text(n,14,TEXT,false),8);
            String photo=obj.optString("photo");File file=photoFile(photo);if(file!=null&&file.exists()){Bitmap bm=BitmapFactory.decodeFile(file.getAbsolutePath());if(bm!=null){ImageView iv=new ImageView(this);iv.setImageBitmap(bm);iv.setAdjustViewBounds(true);iv.setScaleType(ImageView.ScaleType.FIT_CENTER);iv.setContentDescription("Saved observation photograph");iv.setMaxHeight(dp(210));add(item,iv,9);}}
            Button del=button("Remove observation",false);del.setTextColor(0xffff9ba8);del.setOnClickListener(v->new AlertDialog.Builder(this).setTitle("Remove this observation?").setMessage("The saved note and photo will be deleted from this inspection.").setNegativeButton("Cancel",null).setPositiveButton("Remove",(d,w)->{if(file!=null)file.delete();findings.remove(index);saveRoom();showTab(2);}).show());add(item,del,8);add(f,item,10);
        }
        Button add=button("＋  Add observation",true);add.setOnClickListener(v->showFlag());add(f,add,12);
        Button export=button("Export inspection report",false);export.setOnClickListener(v->exportReport());add(f,export,8);
        Button reset=button("Start new room",false);reset.setOnClickListener(v->new AlertDialog.Builder(this).setTitle("Start new room?").setMessage("This removes the current inspection’s checklist, notes and photos from the app. Export the report first to keep a copy.").setNegativeButton("Cancel",null).setPositiveButton("Reset",(d,w)->{for(int i=0;i<findings.length();i++){JSONObject o=findings.optJSONObject(i);if(o!=null){File f1=photoFile(o.optString("photo"));if(f1!=null)f1.delete();}}findings=new JSONArray();checkedMask=0;roomStarted=System.currentTimeMillis();saveRoom();showTab(2);}).show());add(f,reset,8);
        note(f,"No scan result confirms that a room is camera-free. If you find a suspicious object, leave the private area, avoid handling it, and contact hotel management or local authorities.");
    }
    private File photoFile(String name){if(name==null||!name.matches("[a-f0-9-]+\\.jpg"))return null;return new File(getFilesDir(),name);}
    private Spinner spinner(String[] labels){Spinner s=new Spinner(this);ArrayAdapter<String> a=new ArrayAdapter<>(this,android.R.layout.simple_spinner_item,labels);a.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);s.setAdapter(a);return s;}
    private void showFlag(){
        if(findings.length()>=20){toast("Export and remove an older observation before adding more (20 maximum).");return;}
        LinearLayout form=column();form.setPadding(dp(22),dp(12),dp(22),dp(8));add(form,text("Room area",14,SUB,true),0);Spinner zone=spinner(ZONES);int first=0;for(int i=0;i<ZONES.length;i++)if((checkedMask&(1<<i))==0){first=i;break;}zone.setSelection(first);add(form,zone,3);
        add(form,text("Observation",14,SUB,true),13);Spinner reason=spinner(REASONS);reason.setSelection(tab==1?3:scanMode==PointDetector.NIGHT?1:scanMode==PointDetector.VISUAL?2:0);add(form,reason,3);
        EditText notes=new EditText(this);notes.setHint("Describe what you noticed…");notes.setTextSize(16);notes.setMinLines(2);notes.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(500)});add(form,notes,11);
        if(tab==1&&Double.isFinite(field))notes.setText(String.format(Locale.US,"Magnetic field: %.1f µT%s. ",field,Double.isFinite(baseline)?String.format(Locale.US,"; baseline %.1f µT",baseline):""));
        CheckBox photo=new CheckBox(this);photo.setText("Include a camera image (optional)");photo.setTextColor(SUB);photo.setButtonTintList(ColorStateList.valueOf(ACCENT));photo.setEnabled(tab==0&&cameraRunning);add(form,photo,10);
        TextView hint=text("Photos and notes stay in private app storage. Do not photograph other people.",12,SUB,false);add(form,hint,6);
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle("Flag an object").setView(form).setNegativeButton("Cancel",null).setPositiveButton("Save",null).create();dialog.setOnShowListener(d->dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            String filename="";
            if(photo.isChecked()){
                Bitmap bitmap=preview==null?null:preview.getBitmap();if(bitmap==null){hint.setText("No image available. Uncheck the photo option, or return to a running scanner.");return;}
                float scal=Math.min(1f,640f/Math.max(bitmap.getWidth(),bitmap.getHeight()));Bitmap small=Bitmap.createScaledBitmap(bitmap,Math.max(1,Math.round(bitmap.getWidth()*scal)),Math.max(1,Math.round(bitmap.getHeight()*scal)),true);filename=UUID.randomUUID()+".jpg";
                try(FileOutputStream out=new FileOutputStream(photoFile(filename))){if(!small.compress(Bitmap.CompressFormat.JPEG,65,out))throw new Exception("JPEG failed");}
                catch(Exception x){File bad=photoFile(filename);if(bad!=null)bad.delete();hint.setText("Could not save the photo. Uncheck the photo option to save the note.");return;}
            }
            try{JSONObject entry=new JSONObject();entry.put("zone",ZONES[zone.getSelectedItemPosition()]);entry.put("reason",REASONS[reason.getSelectedItemPosition()]);entry.put("note",notes.getText().toString().trim());entry.put("time",System.currentTimeMillis());entry.put("photo",filename);findings.put(entry);saveRoom();dialog.dismiss();if(tab==2)showTab(2);else if(flagCount!=null)flagCount.setText(String.valueOf(findings.length()));toast("Observation saved on this phone.");}
            catch(Exception e){File bad=photoFile(filename);if(bad!=null)bad.delete();hint.setText("Could not save the observation.");}
        }));dialog.show();
    }
    private static String esc(String s){return (s==null?"":s).replace("&","&amp;").replace("<","&lt;").replace(">","&gt;").replace("\"","&quot;").replace("'","&#39;");}
    private void exportReport(){
        StringBuilder report=new StringBuilder("<!doctype html><html lang='en'><meta charset='utf-8'><meta name='viewport' content='width=device-width'><title>RoomLens inspection</title><style>body{font:16px/1.6 system-ui;max-width:780px;margin:30px auto;padding:0 20px;color:#222}section{border:1px solid #ddd;border-radius:8px;padding:12px;margin:12px 0}img{max-width:100%;max-height:420px}h1,h2{line-height:1.2}</style><h1>RoomLens inspection report</h1><p>Started: ");
        report.append(esc(date(roomStarted))).append(" · Exported: ").append(esc(date(System.currentTimeMillis()))).append("</p><p><b>Important:</b> These are unverified observations, not confirmed cameras. This app cannot certify a room as camera-free.</p><h2>Room checklist</h2><ul>");
        for(int i=0;i<ZONES.length;i++)report.append("<li>").append((checkedMask&(1<<i))!=0?"Checked — ":"Not checked — ").append(esc(ZONES[i])).append("</li>");
        report.append("</ul><h2>Flagged objects (").append(findings.length()).append(")</h2>");
        for(int i=0;i<findings.length();i++){JSONObject o=findings.optJSONObject(i);if(o==null)continue;report.append("<section><b>").append(esc(o.optString("reason"))).append("</b><p>").append(esc(o.optString("zone"))).append(" · ").append(esc(date(o.optLong("time")))).append("</p><p>").append(esc(o.optString("note"))).append("</p>");File f=photoFile(o.optString("photo"));if(f!=null&&f.exists()){try{byte[] bytes=java.nio.file.Files.readAllBytes(f.toPath());report.append("<img alt='Observation photo' src='data:image/jpeg;base64,").append(Base64.encodeToString(bytes,Base64.NO_WRAP)).append("'>");}catch(Exception ex){report.append("<p>Image unavailable.</p>");}}report.append("</section>");}
        report.append("</html>");pendingReport=report.toString();Intent intent=new Intent(Intent.ACTION_CREATE_DOCUMENT);intent.addCategory(Intent.CATEGORY_OPENABLE);intent.setType("text/html");intent.putExtra(Intent.EXTRA_TITLE,"RoomLens-inspection.html");try{startActivityForResult(intent,EXPORT_REQUEST);}catch(Exception ex){pendingReport=null;toast("No compatible file picker available.");}
    }
    @Override protected void onActivityResult(int r,int result,Intent data){super.onActivityResult(r,result,data);if(r==EXPORT_REQUEST){if(result==RESULT_OK&&data!=null&&pendingReport!=null){Uri uri=data.getData();try(OutputStream out=getContentResolver().openOutputStream(uri)){if(out==null)throw new IllegalStateException("No destination");out.write(pendingReport.getBytes(StandardCharsets.UTF_8));toast("Inspection report exported.");}catch(Exception ex){toast("Could not export report.");}}pendingReport=null;}}
    private void showHelp(){new AlertDialog.Builder(this).setTitle("Inspect safely").setMessage("Lens reflection: use a light in a dim room and sweep at different angles. Ordinary objects reflect light too.\n\nNight / IR aid: test your phone with a TV remote. Some phone cameras filter infrared; a white or purple light is not proof.\n\nMagnetic: measures real magnetic field strength, not RF transmissions and not camera presence.\n\nVisual: examine visible openings and oddly positioned objects. Do not dismantle fixtures or touch suspicious devices.\n\nIf you suspect surveillance, leave the private area and contact hotel management or local authorities. No result guarantees privacy.").setPositiveButton("Got it",null).show();}
    @Override protected void onPause(){super.onPause();if(cameraRunning||cameraPending){stopCamera(true);setNote(scanHint,"Camera paused when you left the app. Start a new scan to resume.");}if(sensorRunning)stopMagnetic();}
    @Override protected void onDestroy(){stopCamera(false);if(sensorRunning)stopMagnetic();analyzer.shutdownNow();super.onDestroy();}
}
