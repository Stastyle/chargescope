package com.touchless.studio.newapp82a9a1;

import android.app.Service;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import java.util.Locale;

public class ChargeMonitorService extends Service {
    public static final String START="chargescope.START";
    public static final String STOP="chargescope.STOP";
    public static final String MARK="chargescope.MARK";
    public static final String EXTRA_MARK="marker";
    private final Handler handler=new Handler(Looper.getMainLooper());
    private PowerManager.WakeLock wake;
    private boolean recording=false;
    private long started;
    private int total,onCount,offCount;
    private double onSum,offSum;
    private float maxTemp=-999,peakW=-999;
    private static final int NOTIFICATION_ID=6174;
    private final Runnable sample=new Runnable(){
        @Override public void run(){
            if(!recording)return;
            long elapsed=SystemClock.elapsedRealtime()-started;
            if(elapsed>=ChargeDiagnostics.LIMIT_MS){finish("הבדיקה הושלמה אוטומטית אחרי 10 דקות");return;}
            ChargeDiagnostics.Capture c=ChargeDiagnostics.capture(ChargeMonitorService.this);
            ChargeDiagnostics.append(ChargeMonitorService.this,c.csv(elapsed,""));
            total++;
            double w=c.netWatts();
            if(Double.isFinite(w)){
                if(c.interactive){onSum+=w;onCount++;}
                else {offSum+=w;offCount++;}
                peakW=Math.max(peakW,(float)w);
            }
            double t=c.degrees();
            if(Double.isFinite(t))maxTemp=Math.max(maxTemp,(float)t);
            SharedPreferences.Editor edit=ChargeDiagnostics.prefs(ChargeMonitorService.this).edit();
            edit.putBoolean("active",true).putInt("count",total)
                .putInt("on_count",onCount).putInt("off_count",offCount)
                .putFloat("on_average",onCount>0?(float)(onSum/onCount):0f)
                .putFloat("off_average",offCount>0?(float)(offSum/offCount):0f)
                .putFloat("max_temp",maxTemp).putFloat("peak_power",peakW)
                .putLong("last_sample",System.currentTimeMillis()).apply();
            if(total%15==1)updateNotification(c,total);
            handler.postDelayed(this,2000);
        }
    };
    @Override public void onCreate(){super.onCreate();}
    @Override public int onStartCommand(Intent intent,int flags,int startId){
        if(intent==null)return START_NOT_STICKY;
        String action=intent.getAction();
        if(STOP.equals(action)){finish("הקלטת האבחון הופסקה");return START_NOT_STICKY;}
        if(MARK.equals(action)){
            if(recording){
                String label=intent.getStringExtra(EXTRA_MARK);
                if(label!=null&&label.length()<75)ChargeDiagnostics.mark(this,label,SystemClock.elapsedRealtime()-started);
            }
            return START_NOT_STICKY;
        }
        if(START.equals(action)&&!recording){
            ChargeDiagnostics.reset(this);
            started=SystemClock.elapsedRealtime();
            recording=true;total=onCount=offCount=0;onSum=offSum=0;maxTemp=peakW=-999;
            NotificationManager manager=(NotificationManager)getSystemService(Context.NOTIFICATION_SERVICE);
            if(manager!=null&&Build.VERSION.SDK_INT>=26){
                NotificationChannel channel=new NotificationChannel("charge_debug","בדיקת טעינה",NotificationManager.IMPORTANCE_LOW);
                channel.setDescription("הקלטת דיאגנוסטיקה יזומה בזמן טעינה");
                manager.createNotificationChannel(channel);
            }
            try{startForeground(NOTIFICATION_ID,notification("אוסף מדדים למשך עד 10 דקות"));}
            catch(Exception e){
                recording=false;ChargeDiagnostics.prefs(this).edit().putBoolean("active",false).apply();
                stopSelf();return START_NOT_STICKY;
            }
            PowerManager pm=(PowerManager)getSystemService(Context.POWER_SERVICE);
            if(pm!=null)try{
                wake=pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK,"ChargeScope:Diagnostic");
                wake.acquire(ChargeDiagnostics.LIMIT_MS+30000);
            }catch(Exception ignored){}
            handler.removeCallbacks(sample);handler.post(sample);
        }
        return START_NOT_STICKY;
    }
    private Notification notification(String line){
        Intent open=new Intent(this,MainActivity.class);
        open.addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP|Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent openPi=PendingIntent.getActivity(this,0,open,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
        Intent stop=new Intent(this,ChargeMonitorService.class).setAction(STOP);
        PendingIntent stopPi=PendingIntent.getService(this,1,stop,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
        return new Notification.Builder(this,"charge_debug")
            .setContentTitle("ChargeScope • הקלטת טעינה")
            .setContentText(line)
            .setSmallIcon(android.R.drawable.ic_lock_idle_charging)
            .setContentIntent(openPi)
            .addAction(android.R.drawable.ic_media_pause,"הפסק",stopPi)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .build();
    }
    private void updateNotification(ChargeDiagnostics.Capture c,int count){
        NotificationManager m=(NotificationManager)getSystemService(Context.NOTIFICATION_SERVICE);
        if(m==null)return;
        String w=Double.isFinite(c.netWatts())?String.format(Locale.US,"%.1fW נטו",c.netWatts()):"הספק לא זמין";
        m.notify(NOTIFICATION_ID,notification(w+" • "+c.percent+"% • "+count+" דגימות"));
    }
    private void finish(String note){
        if(recording){
            ChargeDiagnostics.mark(this,note,SystemClock.elapsedRealtime()-started);
            recording=false;
        }
        handler.removeCallbacks(sample);
        ChargeDiagnostics.prefs(this).edit().putBoolean("active",false).apply();
        if(wake!=null&&wake.isHeld())try{wake.release();}catch(Exception ignored){}
        stopForeground(STOP_FOREGROUND_REMOVE);
        stopSelf();
    }
    @Override public void onDestroy(){finish("השירות נסגר");super.onDestroy();}
    @Override public IBinder onBind(Intent intent){return null;}
}
