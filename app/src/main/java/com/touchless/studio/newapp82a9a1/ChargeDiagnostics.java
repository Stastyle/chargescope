package com.touchless.studio.newapp82a9a1;

import android.os.BatteryManager;
import android.os.Build;
import android.os.PowerManager;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.provider.MediaStore;
import android.content.ContentValues;
import android.net.Uri;
import android.os.Environment;
import android.content.ContentResolver;
import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.Locale;

public final class ChargeDiagnostics {
    public static final String PREFS="charge_debug_prefs";
    public static final String CSV="charging_diagnostics.csv";
    public static final long LIMIT_MS=10*60*1000L;
    public static final String HEADER="kind,time_iso,elapsed_sec,plug_type,status,battery_percent,battery_current_ua,battery_average_ua,battery_voltage_mv,net_battery_w,battery_temp_c,charge_counter_uah,screen_on,power_save,system_thermal_status,charging_max_current_ua,charging_max_voltage_uv,wireless_current_raw,wireless_voltage_raw,wireless_current_limit_raw,wireless_charge_type_raw,wireless_online_raw,note\n";
    private ChargeDiagnostics(){}

    public static final class Capture {
        public long timestamp;
        public int plugged,status,percent,temp,voltage,thermal,chargingMaxCurrent,chargingMaxVoltage;
        public long current,average,chargeCounter;
        public boolean interactive,powerSave;
        public String wCurrent,wVoltage,wLimit,wType,wOnline;
        public double netWatts(){
            return current!=Long.MIN_VALUE&&voltage>0?current/1000000.0*voltage/1000.0:Double.NaN;
        }
        public double maxClaimedWatts(){
            return chargingMaxCurrent>0&&chargingMaxVoltage>0?
                chargingMaxCurrent/1000000.0*chargingMaxVoltage/1000000.0:Double.NaN;
        }
        public double degrees(){return temp>=0?temp/10.0:Double.NaN;}
        public String csv(long elapsed,String note){
            return "sample,"+date(timestamp)+","+(elapsed/1000)+","+plugged+","+status+","+percent+","+
                number(current)+","+number(average)+","+voltage+","+decimal(netWatts())+","+
                decimal(degrees())+","+number(chargeCounter)+","+(interactive?1:0)+","+(powerSave?1:0)+
                ","+thermal+","+chargingMaxCurrent+","+chargingMaxVoltage+","+safe(wCurrent)+","+
                safe(wVoltage)+","+safe(wLimit)+","+safe(wType)+","+safe(wOnline)+","+safe(note)+"\n";
        }
    }
    private static String safe(String x){
        if(x==null)return "";
        return x.replace(',',';').replace('\n',' ').replace('\r',' ').replace('"','\'');
    }
    private static String number(long n){return n==Long.MIN_VALUE?"":Long.toString(n);}
    public static String decimal(double n){return Double.isFinite(n)?String.format(Locale.US,"%.3f",n):"";}
    public static String date(long ms){return new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSSZ",Locale.US).format(new Date(ms));}
    public static String systemFile(String path){
        try(FileInputStream in=new FileInputStream(path)){
            byte[] b=new byte[128];int n=in.read(b);
            if(n<=0)return "";
            String str=new String(b,0,n,StandardCharsets.UTF_8).trim();
            return str.matches("[a-zA-Z0-9_ .:/+()-]{1,90}")?str:"";
        }catch(Exception e){return "";}
    }
    private static long batteryValue(BatteryManager m,int field){
        try{
            long val=m.getLongProperty(field);
            return val==Integer.MIN_VALUE||val==Long.MIN_VALUE?Long.MIN_VALUE:val;
        }catch(Exception e){return Long.MIN_VALUE;}
    }
    public static Capture capture(Context ctx){
        Capture c=new Capture();
        c.timestamp=System.currentTimeMillis();
        c.current=Long.MIN_VALUE;c.average=Long.MIN_VALUE;c.chargeCounter=Long.MIN_VALUE;
        Intent i=ctx.registerReceiver(null,new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        if(i!=null){
            c.plugged=i.getIntExtra(BatteryManager.EXTRA_PLUGGED,0);
            c.status=i.getIntExtra(BatteryManager.EXTRA_STATUS,-1);
            int level=i.getIntExtra(BatteryManager.EXTRA_LEVEL,-1), scale=i.getIntExtra(BatteryManager.EXTRA_SCALE,100);
            c.percent=level>=0&&scale>0?(int)Math.round(level*100.0/scale):-1;
            c.temp=i.getIntExtra(BatteryManager.EXTRA_TEMPERATURE,-1);
            c.voltage=i.getIntExtra(BatteryManager.EXTRA_VOLTAGE,-1);
            c.chargingMaxCurrent=i.getIntExtra("max_charging_current",0);
            c.chargingMaxVoltage=i.getIntExtra("max_charging_voltage",0);
        } else {c.percent=-1;c.temp=-1;c.voltage=-1;c.status=-1;}
        BatteryManager m=(BatteryManager)ctx.getSystemService(Context.BATTERY_SERVICE);
        if(m!=null){
            c.current=batteryValue(m,BatteryManager.BATTERY_PROPERTY_CURRENT_NOW);
            c.average=batteryValue(m,BatteryManager.BATTERY_PROPERTY_CURRENT_AVERAGE);
            c.chargeCounter=batteryValue(m,BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER);
        }
        PowerManager power=(PowerManager)ctx.getSystemService(Context.POWER_SERVICE);
        c.interactive=power!=null&&power.isInteractive();
        c.powerSave=power!=null&&power.isPowerSaveMode();
        c.thermal=-1;
        if(Build.VERSION.SDK_INT>=29&&power!=null)try{c.thermal=power.getCurrentThermalStatus();}catch(Exception ignored){}
        c.wCurrent=systemFile("/sys/class/power_supply/wireless/current_now");
        c.wVoltage=systemFile("/sys/class/power_supply/wireless/voltage_now");
        c.wLimit=systemFile("/sys/class/power_supply/wireless/input_current_limit");
        if(c.wLimit.isEmpty())c.wLimit=systemFile("/sys/class/power_supply/wireless/current_max");
        c.wType=systemFile("/sys/class/power_supply/wireless/charge_type");
        if(c.wType.isEmpty())c.wType=systemFile("/sys/class/power_supply/wireless/real_type");
        c.wOnline=systemFile("/sys/class/power_supply/wireless/online");
        return c;
    }
    public static SharedPreferences prefs(Context ctx){return ctx.getSharedPreferences(PREFS,Context.MODE_PRIVATE);}
    public static File logfile(Context ctx){return new File(ctx.getFilesDir(),CSV);}
    public static void reset(Context ctx){
        try(FileOutputStream out=new FileOutputStream(logfile(ctx),false)){
            out.write(HEADER.getBytes(StandardCharsets.UTF_8));
        }catch(Exception ignored){}
        prefs(ctx).edit().putBoolean("active",false).putInt("count",0).putInt("on_count",0)
            .putInt("off_count",0).putFloat("on_average",0).putFloat("off_average",0)
            .putFloat("max_temp",-999).putFloat("peak_power",-999).putLong("start",System.currentTimeMillis())
            .putString("last_event","בדיקה חדשה").putLong("last_sample",0).apply();
    }
    public static void append(Context ctx,String row){
        try(FileOutputStream out=new FileOutputStream(logfile(ctx),true)){
            out.write(row.getBytes(StandardCharsets.UTF_8));
        }catch(Exception ignored){}
    }
    public static void mark(Context ctx,String label,long elapsed){
        StringBuilder row=new StringBuilder("marker,"+date(System.currentTimeMillis())+","+(elapsed/1000));
        for(int i=0;i<20;i++)row.append(',');
        row.append(safe(label)).append('\n');
        append(ctx,row.toString());
        prefs(ctx).edit().putString("last_event",label).apply();
    }
    public static String thermalLabel(int status){
        switch(status){
            case 0:return "תקין (NONE)";
            case 1:return "התחממות קלה (LIGHT)";
            case 2:return "הגבלה אפשרית (MODERATE)";
            case 3:return "חום משמעותי (SEVERE)";
            case 4:return "חום קריטי (CRITICAL)";
            case 5:return "חום חירום (EMERGENCY)";
            case 6:return "סכנת כיבוי (SHUTDOWN)";
            default:return "לא זמין";
        }
    }
    public static String cableLabel(int plugged){
        switch(plugged){
            case BatteryManager.BATTERY_PLUGGED_WIRELESS:return "אלחוטי";
            case BatteryManager.BATTERY_PLUGGED_AC:return "מתאם AC";
            case BatteryManager.BATTERY_PLUGGED_USB:return "USB";
            case BatteryManager.BATTERY_PLUGGED_DOCK:return "Dock";
            default:return "מנותק";
        }
    }
    public static String report(Context ctx){
        SharedPreferences p=prefs(ctx);
        int n=p.getInt("count",0),on=p.getInt("on_count",0),off=p.getInt("off_count",0);
        float maxT=p.getFloat("max_temp",-999),maxW=p.getFloat("peak_power",-999);
        ChargeDiagnostics.Capture c=capture(ctx);
        StringBuilder b=new StringBuilder();
        b.append("ChargeScope - wireless charging diagnostic\n");
        b.append("Device: ").append(Build.MANUFACTURER).append(" ").append(Build.MODEL).append(" | Android ").append(Build.VERSION.RELEASE).append("\n");
        b.append("Generated: ").append(date(System.currentTimeMillis())).append("\n");
        b.append("Sample interval: 2 seconds, 10-minute maximum; local log only.\n");
        b.append("Samples: ").append(n).append(" (screen on: ").append(on).append(", off: ").append(off).append(")\n");
        b.append("Battery net power CURRENT: ").append(decimal(c.netWatts())).append(" W | temp ").append(decimal(c.degrees())).append(" C\n");
        if(on>0)b.append("Mean battery net power, screen ON: ").append(String.format(Locale.US,"%.2f",p.getFloat("on_average",0))).append(" W\n");
        if(off>0)b.append("Mean battery net power, screen OFF: ").append(String.format(Locale.US,"%.2f",p.getFloat("off_average",0))).append(" W\n");
        if(maxT>-100)b.append("Peak temperature: ").append(maxT).append(" C\n");
        if(maxW>-100)b.append("Peak battery net power: ").append(maxW).append(" W\n");
        b.append("Plug type: ").append(cableLabel(c.plugged)).append(" | status: ").append(c.status).append(" | SOC: ").append(c.percent).append("%\n");
        b.append("Android advertised charging max: ").append(c.chargingMaxCurrent).append(" uA, ").append(c.chargingMaxVoltage).append(" uV (limits only, not measured input)\n");
        b.append("System thermal status: ").append(thermalLabel(c.thermal)).append("\n");
        b.append("Wireless readable raw nodes: current=").append(c.wCurrent).append(", voltage=").append(c.wVoltage)
            .append(", limit=").append(c.wLimit).append(", type=").append(c.wType).append(", online=").append(c.wOnline).append("\n");
        b.append("\nINTERPRETATION\n");
        b.append("- Net battery power is current * battery voltage. It is not wireless transmitter or receiver power.\n");
        if(c.plugged!=BatteryManager.BATTERY_PLUGGED_WIRELESS)b.append("- Device is not on wireless charging at report time.\n");
        if(c.percent>=80)b.append("- Battery is at/above 80%; charging taper or protection may affect rate.\n");
        if(c.thermal>=2)b.append("- Android reports thermal pressure; heat may limit charging.\n");
        if(maxT>=40)b.append("- Battery reached 40C or more; check heat throttling and pad alignment.\n");
        if(on>0&&off>0){
            float diff=p.getFloat("off_average",0)-p.getFloat("on_average",0);
            b.append("- Screen-off minus screen-on net power: ").append(String.format(Locale.US,"%.2f",diff)).append(" W; conditions may differ.\n");
        }else b.append("- Compare with screen off, centered coil, case removed, and another wall adapter.\n");
        if("SM-F976B".equalsIgnoreCase(Build.MODEL))b.append("- Samsung documents the Fold8 Ultra receiver coil toward the LOWER back: align that lower area with the pad center.\\n");
        b.append("- A pad advertised as 15W may negotiate a lower mode; an app without privileged hardware access cannot establish the actual protocol or charger input wattage.\n");
        b.append("- Thermal status and charge power limits do not prove a specific cause without controlled comparisons.\n");
        return b.toString();
    }
    public static void export(Context ctx){
        try {
            String date=new SimpleDateFormat("yyyyMMdd_HHmm",Locale.US).format(new Date());
            ArrayList<Uri> uris=new ArrayList<>();
            Uri csv=save(ctx,"ChargeScope_"+date+".csv","text/csv",logfile(ctx),null);
            if(csv!=null)uris.add(csv);
            Uri txt=save(ctx,"ChargeScope_Report_"+date+".txt","text/plain",null,report(ctx));
            if(txt!=null)uris.add(txt);
            if(uris.isEmpty())throw new IllegalStateException("No files");
            Intent send=new Intent(Intent.ACTION_SEND_MULTIPLE);
            send.setType("*/*");
            send.putParcelableArrayListExtra(Intent.EXTRA_STREAM,uris);
            send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            ctx.startActivity(Intent.createChooser(send,"שתף נתוני אבחון טעינה").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        }catch(Exception e){
            Intent send=new Intent(Intent.ACTION_SEND);
            send.setType("text/plain");
            send.putExtra(Intent.EXTRA_TEXT,report(ctx));
            send.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            ctx.startActivity(Intent.createChooser(send,"שתף דו״ח אבחון"));
        }
    }
    private static Uri save(Context ctx,String name,String mime,File file,String content)throws Exception{
        if(Build.VERSION.SDK_INT<29)return null;
        ContentValues values=new ContentValues();
        values.put(MediaStore.MediaColumns.DISPLAY_NAME,name);
        values.put(MediaStore.MediaColumns.MIME_TYPE,mime);
        values.put(MediaStore.MediaColumns.RELATIVE_PATH,Environment.DIRECTORY_DOWNLOADS+"/ChargeScope");
        ContentResolver resolver=ctx.getContentResolver();
        Uri uri=resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI,values);
        if(uri==null)throw new IllegalStateException("insert failed");
        try(OutputStream out=resolver.openOutputStream(uri)){
            if(out==null)throw new IllegalStateException("open failed");
            if(file!=null){
                try(FileInputStream in=new FileInputStream(file)){
                    byte[] buffer=new byte[8192];int n;
                    while((n=in.read(buffer))>0)out.write(buffer,0,n);
                }
            }else if(content!=null)out.write(content.getBytes(StandardCharsets.UTF_8));
        }
        return uri;
    }
}
