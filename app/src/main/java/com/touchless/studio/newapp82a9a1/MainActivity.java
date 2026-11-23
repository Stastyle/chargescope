package com.touchless.studio.newapp82a9a1;

import android.app.Activity;
import android.os.Bundle;
import android.os.Build;
import android.os.BatteryManager;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.Manifest;
import android.content.pm.PackageManager;
import com.touchless.studio.newapp82a9a1.kit.Snack;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import com.touchless.studio.newapp82a9a1.kit.EdgeToEdge;
import com.touchless.studio.newapp82a9a1.kit.NavBar;
import java.io.FileInputStream;
import java.util.ArrayList;
import java.util.Locale;
import java.text.SimpleDateFormat;
import java.util.Date;

public class MainActivity extends Activity {
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final ArrayList<Sample> samples = new ArrayList<>();
    private BatteryManager batteryManager;
    private LinearLayout root, page, nav;
    private ScrollView scroller;
    private int tab = 0, graphMode = 0, lastPlug = -1;
    private Snapshot now;
    private long sessionStartMs = 0, lastMeasuredMs = 0;
    private double sessionEnergyWh = 0;
    private long initialCounter = -1;
    private boolean running = false;
    private final Runnable poll = new Runnable() {
        @Override public void run() {
            if (!running) return;
            updateSnapshot();
            render();
            handler.postDelayed(this, 2000);
        }
    };

    static final class Snapshot {
        int percent = -1, status = -1, plugged = 0, health = -1;
        int temperature = -1, voltage = -1, avgCurrentUa = Integer.MIN_VALUE;
        long currentUa = Long.MIN_VALUE, chargeCounterUah = Long.MIN_VALUE;
        long etaMs = -1;
        String technology = "", protocol = "", protocolEvidence = "";
        boolean charging() { return plugged != 0 && status == BatteryManager.BATTERY_STATUS_CHARGING; }
        boolean powerConnected() { return plugged != 0; }
        double amps() { return currentUa == Long.MIN_VALUE ? Double.NaN : currentUa / 1000000.0; }
        double watts() { return currentUa == Long.MIN_VALUE || voltage <= 0 ? Double.NaN : currentUa / 1000000.0 * voltage / 1000.0; }
        double celsius() { return temperature < 0 ? Double.NaN : temperature / 10.0; }
    }
    static final class Sample {
        final long time;
        final double watts, temp;
        final int percent;
        Sample(long t,double w,double te,int p){time=t;watts=w;temp=te;percent=p;}
    }

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        batteryManager = (BatteryManager) getSystemService(Context.BATTERY_SERVICE);
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(getColor(R.color.background));
        root.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        setContentView(root);
        EdgeToEdge.apply(root);
        buildScaffold();
        updateSnapshot();
        showTab(0);
    }
    @Override protected void onStart() { super.onStart(); running = true; handler.removeCallbacks(poll); handler.post(poll); }
    @Override protected void onStop() { running=false; handler.removeCallbacks(poll); super.onStop(); }

    private int dp(float v) { return Math.round(getResources().getDisplayMetrics().density*v); }
    private String num(double value, int places) { return String.format(Locale.US,"%."+places+"f",value); }
    private LinearLayout vertical() { LinearLayout v=new LinearLayout(this); v.setOrientation(LinearLayout.VERTICAL); return v; }
    private LinearLayout horizontal() { LinearLayout v=new LinearLayout(this); v.setOrientation(LinearLayout.HORIZONTAL); v.setGravity(Gravity.CENTER_VERTICAL); return v; }
    private TextView text(String s, int style, int color) {
        TextView t=new TextView(this,null,0,style);
        t.setText(s);
        t.setTextColor(getColor(color));
        return t;
    }
    private TextView caption(String s){ return text(s,R.style.Text_Caption,R.color.on_surface_variant); }
    private TextView body(String s){ return text(s,R.style.Text_Body,R.color.on_surface_variant); }
    private TextView title(String s){ return text(s,R.style.Text_Title,R.color.on_surface); }
    private LinearLayout card(){
        LinearLayout v=vertical();
        v.setBackgroundResource(R.drawable.kit_card);
        v.setPadding(dp(18),dp(18),dp(18),dp(18));
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);
        p.bottomMargin=dp(14);
        page.addView(v,p);
        return v;
    }
    private void gap(LinearLayout parent,int height){
        View v=new View(this);
        parent.addView(v,new LinearLayout.LayoutParams(1,dp(height)));
    }
    private void buildScaffold(){
        LinearLayout top=horizontal();
        top.setPadding(dp(20),dp(16),dp(20),dp(14));
        ImageView logo=new ImageView(this);
        logo.setImageResource(R.drawable.ic_launcher_foreground);
        logo.setColorFilter(getColor(R.color.primary_text));
        logo.setContentDescription("ChargeScope");
        LinearLayout.LayoutParams lip=new LinearLayout.LayoutParams(dp(44),dp(44));
        lip.setMarginEnd(dp(10));
        top.addView(logo,lip);
        LinearLayout heading=vertical();
        TextView brand=text("ChargeScope",R.style.Text_Subtitle,R.color.on_surface);
        brand.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
        heading.addView(brand);
        heading.addView(caption("CHARGING INTELLIGENCE"));
        top.addView(heading,new LinearLayout.LayoutParams(0,-2,1));
        TextView live=caption("LIVE  •  2s");
        live.setTextColor(getColor(R.color.primary_text));
        live.setBackgroundResource(R.drawable.kit_status);
        live.setPadding(dp(9),dp(7),dp(9),dp(7));
        top.addView(live);
        root.addView(top,new LinearLayout.LayoutParams(-1,-2));
        View line=new View(this);line.setBackgroundColor(getColor(R.color.outline_variant));
        root.addView(line,new LinearLayout.LayoutParams(-1,dp(1)));
        scroller=new ScrollView(this);
        scroller.setClipToPadding(false);
        scroller.setFillViewport(false);
        page=vertical();
        page.setPadding(dp(18),dp(16),dp(18),dp(24));
        scroller.addView(page);
        root.addView(scroller,new LinearLayout.LayoutParams(-1,0,1));
        nav=horizontal();
        nav.setGravity(Gravity.CENTER);
        nav.setBackgroundColor(getColor(R.color.surface));
        nav.setElevation(dp(3));
        nav.addView(navItem("סקירה",R.drawable.cs_ic_overview),new LinearLayout.LayoutParams(0,dp(74),1));
        nav.addView(navItem("מגמות",R.drawable.cs_ic_chart),new LinearLayout.LayoutParams(0,dp(74),1));
        nav.addView(navItem("פרטים",R.drawable.cs_ic_info),new LinearLayout.LayoutParams(0,dp(74),1));
        nav.addView(navItem("אבחון",R.drawable.cs_ic_debug),new LinearLayout.LayoutParams(0,dp(74),1));
        root.addView(nav,new LinearLayout.LayoutParams(-1,dp(74)));
        NavBar.bind(nav,0,this::showTab);
    }
    private LinearLayout navItem(String label,int iconRes){
        // The text and icon share one center axis, independent of RTL text measurement.
        LinearLayout item=new LinearLayout(this,null,0,R.style.NavItem);
        item.setOrientation(LinearLayout.VERTICAL);
        item.setGravity(Gravity.CENTER_HORIZONTAL | Gravity.CENTER_VERTICAL);
        item.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        item.setPadding(0,0,0,0);
        FrameLayout indicator=new FrameLayout(this);
        indicator.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        indicator.setBackgroundResource(R.drawable.kit_nav_indicator);
        ImageView icon=new ImageView(this);
        icon.setImageResource(iconRes);
        icon.setImageTintList(getColorStateList(R.color.kit_nav_icon));
        icon.setScaleType(ImageView.ScaleType.FIT_CENTER);
        FrameLayout.LayoutParams ip=new FrameLayout.LayoutParams(dp(24),dp(24),Gravity.CENTER);
        indicator.addView(icon,ip);
        item.addView(indicator,new LinearLayout.LayoutParams(dp(60),dp(32)));
        TextView labelView=text(label,R.style.NavLabel,R.color.on_surface_variant);
        labelView.setTextColor(getColorStateList(R.color.kit_nav_label));
        labelView.setGravity(Gravity.CENTER);
        labelView.setTextAlignment(View.TEXT_ALIGNMENT_CENTER);
        labelView.setIncludeFontPadding(false);
        labelView.setMaxLines(1);
        LinearLayout.LayoutParams labelParams=new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,dp(24));
        labelParams.topMargin=dp(4);
        item.addView(labelView,labelParams);
        item.setContentDescription(label);
        return item;
    }
    private void showTab(int next){
        tab=next;
        page.removeAllViews();
        if(next==0) overview();
        if(next==1) trends();
        if(next==2) details();
        if(next==3) diagnostics();
        NavBar.select(nav,next);
        scroller.scrollTo(0,0);
        render();
    }
    private void topTitle(String eyebrow,String heading,String subtitle){
        TextView eye=caption(eyebrow);
        eye.setTextColor(getColor(R.color.primary_text));
        page.addView(eye);
        TextView h=title(heading);
        LinearLayout.LayoutParams hp=new LinearLayout.LayoutParams(-1,-2);
        hp.topMargin=dp(5);page.addView(h,hp);
        TextView sub=body(subtitle);
        LinearLayout.LayoutParams sp=new LinearLayout.LayoutParams(-1,-2);
        sp.topMargin=dp(5);sp.bottomMargin=dp(18);page.addView(sub,sp);
    }
    private void overview(){
        topTitle("LIVE MONITOR","סקירת טעינה","נתונים בזמן אמת מהסוללה וממערכת Android");
        LinearLayout main=card();
        LinearLayout head=horizontal();
        head.addView(text("מצב הסוללה",R.style.Text_Label,R.color.on_surface),new LinearLayout.LayoutParams(0,-2,1));
        TextView status=caption("");
        status.setId(2101);
        status.setTextColor(getColor(R.color.primary_text));
        head.addView(status);
        main.addView(head);
        gap(main,12);
        LinearLayout hero=horizontal();
        GaugeView gauge=new GaugeView();
        gauge.setId(2102);
        hero.addView(gauge,new LinearLayout.LayoutParams(dp(154),dp(154)));
        LinearLayout right=vertical();
        right.setPadding(dp(14),0,0,0);
        right.addView(caption("הספק נטו בצד הסוללה"));
        TextView power=text("—",R.style.Text_Title,R.color.on_surface);
        power.setId(2103);
        power.setTextSize(31);power.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
        right.addView(power);
        gap(right,14);
        right.addView(caption("סיום טעינה משוער"));
        TextView eta=text("—",R.style.Text_Subtitle,R.color.on_surface);
        eta.setId(2104);
        right.addView(eta);
        TextView etas=caption("");etas.setId(2105);right.addView(etas);
        hero.addView(right,new LinearLayout.LayoutParams(0,-2,1));
        main.addView(hero);
        gap(main,12);
        ProgressBar progress=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);
        progress.setId(2106);
        progress.setProgressDrawable(getDrawable(R.drawable.kit_progress));
        progress.setMax(100);
        progress.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        main.addView(progress,new LinearLayout.LayoutParams(-1,dp(7)));
        gap(main,8);
        TextView note=caption("ההספק מחושב מהזרם והמתח של הסוללה, ואינו ההספק של המטען");
        main.addView(note);
        LinearLayout tiles=horizontal();
        tiles.setGravity(Gravity.TOP);
        LinearLayout.LayoutParams rowp=new LinearLayout.LayoutParams(-1,-2);rowp.bottomMargin=dp(14);
        page.addView(tiles,rowp);
        tile(tiles,"זרם",2107,"mA",R.color.item_blue);
        tile(tiles,"מתח",2108,"V",R.color.item_sky);
        tile(tiles,"חום",2109,"°C",R.color.item_amber);
        LinearLayout source=card();
        source.addView(text("חיבור ופרוטוקול",R.style.Text_Subtitle,R.color.on_surface));
        gap(source,14);
        rowValue(source,"אופן חיבור",2110);
        rowValue(source,"פרוטוקול מזוהה",2111);
        rowValue(source,"מקור הזיהוי",2112);
        gap(source,7);
        TextView disclaimer=caption("USB-PD / PPS / AFC / Qi2 אינם ניתנים לזיהוי ודאי בכל מכשיר. מוצג רק מידע שהמערכת חושפת.");
        source.addView(disclaimer);
        LinearLayout info=card();
        info.addView(text("מצב ויעילות",R.style.Text_Subtitle,R.color.on_surface));
        gap(info,12);
        rowValue(info,"בריאות הסוללה",2113);
        rowValue(info,"סטטוס",2114);
        rowValue(info,"נותר עד 80%",2115);
        TextView tip=caption("");tip.setId(2116);
        LinearLayout.LayoutParams tipP=new LinearLayout.LayoutParams(-1,-2);
        tipP.topMargin=dp(10);info.addView(tip,tipP);
    }

    private void diagnostics(){
        topTitle("WIRELESS DEBUG","אבחון טעינה","בודקים האם המכשיר נטען לאט או שצורכי האנרגיה גבוהים.");
        LinearLayout warning=card();
        warning.addView(text("15W על המטען ≠ 15W בסוללה",R.style.Text_Subtitle,R.color.primary_text));
        gap(warning,7);
        warning.addView(body("הספק שמופיע ב-ChargeScope מחושב מהסוללה, אחרי צריכת המכשיר. אי אפשר להסיק ממנו לבדו כמה ואט משטח הטעינה משדר."));
        LinearLayout live=card();
        live.addView(text("נתונים בזמן אמת",R.style.Text_Subtitle,R.color.on_surface));
        gap(live,10);
        rowValue(live,"מקור החיבור",2401);
        rowValue(live,"נטו בסוללה",2402);
        rowValue(live,"טמפרטורת סוללה",2403);
        rowValue(live,"דרגת חום מערכת",2404);
        rowValue(live,"מצב המסך",2405);
        rowValue(live,"מגבלת הספק מדווחת",2406);
        gap(live,8);
        TextView finding=body("—");finding.setId(2408);
        finding.setTextColor(getColor(R.color.primary_text));
        live.addView(finding);
        LinearLayout runner=card();
        runner.addView(text("בדיקה מבוקרת • עד 10 דקות",R.style.Text_Subtitle,R.color.on_surface));
        gap(runner,8);
        runner.addView(body("התחל הקלטה. ב-Fold8 Ultra יש ליישר את הסליל שבתחתית גב המכשיר עם מרכז המטען - לא את מרכז הטלפון. המתן 2 דקות, כבה מסך ל-2 דקות ואז בדוק שינוי מיקום או כיסוי."));
        gap(runner,14);
        Button toggle=new Button(this,null,0,R.style.Button_Filled);
        toggle.setId(2407);
        toggle.setText("התחל בדיקת טעינה");
        toggle.setOnClickListener(v->toggleDiagnostics());
        runner.addView(toggle,new LinearLayout.LayoutParams(-1,dp(50)));
        gap(runner,9);
        TextView state=caption("הבדיקה טרם התחילה");state.setId(2409);
        runner.addView(state);
        gap(runner,12);
        LinearLayout marks=horizontal();
        Button reposition=new Button(this,null,0,R.style.Button_Tonal);
        reposition.setText("שיניתי מיקום");
        reposition.setTextSize(13);
        reposition.setOnClickListener(v->markDiagnostics("שינוי מיקום המטען / מיקום הטלפון"));
        LinearLayout.LayoutParams m1=new LinearLayout.LayoutParams(0,dp(50),1);
        m1.setMarginEnd(dp(6));marks.addView(reposition,m1);
        Button cover=new Button(this,null,0,R.style.Button_Tonal);
        cover.setText("הסרתי כיסוי");
        cover.setTextSize(13);
        cover.setOnClickListener(v->markDiagnostics("הסרתי כיסוי"));
        marks.addView(cover,new LinearLayout.LayoutParams(0,dp(50),1));
        runner.addView(marks);
        gap(runner,12);
        Button export=new Button(this,null,0,R.style.Button_Outlined);
        export.setText("שתף CSV ודו״ח אבחון");
        export.setOnClickListener(v->ChargeDiagnostics.export(this));
        runner.addView(export,new LinearLayout.LayoutParams(-1,dp(50)));
        gap(runner,10);
        runner.addView(caption("המידע נשמר מקומית בטלפון. קבצים נוצרים בתיקיית Downloads רק כשמשתפים. ההקלטה נעצרת אוטומטית לאחר 10 דקות."));
        LinearLayout stats=card();
        stats.addView(text("השוואת מסך דלוק / כבוי",R.style.Text_Subtitle,R.color.on_surface));
        gap(stats,10);
        rowValue(stats,"מספר מדידות",2410);
        rowValue(stats,"ממוצע נטו • מסך דלוק",2411);
        rowValue(stats,"ממוצע נטו • מסך כבוי",2412);
        rowValue(stats,"שיא חום",2413);
        rowValue(stats,"שיא הספק נטו",2414);
        stats.addView(caption("ההשוואה אינה מדידה של הספק המטען. כדי להסיק מסקנות, יש להשוות באותו אחוז סוללה, טמפרטורה ומיקום."));
        LinearLayout hardware=card();
        hardware.addView(text("חומרת טעינה • ערכים גולמיים",R.style.Text_Subtitle,R.color.on_surface));
        gap(hardware,10);
        rowValue(hardware,"כניסת זרם מדווחת",2415);
        rowValue(hardware,"מתח כניסה מדווח",2416);
        rowValue(hardware,"זרם מקלט אלחוטי",2417);
        rowValue(hardware,"מתח מקלט אלחוטי",2418);
        rowValue(hardware,"מגבלת זרם מקלט",2419);
        rowValue(hardware,"סוג טעינה (יצרן)",2420);
        rowValue(hardware,"מצב חיבור (יצרן)",2421);
        gap(hardware,8);
        hardware.addView(caption("שדות שהיצרן חוסם יופיעו כ״לא נגיש״. מגבלות זרם ומתח אינן מדידה של הספק בפועל; לא מבצעים המרת יחידות לערכים גולמיים לא מאומתים."));
        LinearLayout instructions=card();
        instructions.addView(text("מה כדאי לבדוק?",R.style.Text_Subtitle,R.color.on_surface));
        gap(instructions,9);
        instructions.addView(body("1. מטען קיר שמתאים למשטח, כולל תקן ההזנה הנדרש לו."));
        gap(instructions,5);
        instructions.addView(body("2. ב-Fold8 Ultra סליל הטעינה ממוקם בחלק התחתון של גב המכשיר. יישר את החלק התחתון עם מרכז משטח הטעינה; שינוי מיקום קטן עשוי לשנות את ההספק."));
        gap(instructions,5);
        instructions.addView(body("3. כיסוי עבה או אביזרי מתכת, וטמפרטורת הטלפון."));
        gap(instructions,5);
        instructions.addView(body("4. טעינה מהירה אלחוטית בהגדרות Samsung, הגנת סוללה ואחוז טעינה נמוך מספיק לבדיקה."));
        gap(instructions,5);
        instructions.addView(body("5. השוואה עם מטען אלחוטי אחר. לבדיקת הספק אמיתי צריך מד כניסה למטען או נתוני מקלט זמינים."));
    }
    private boolean isDiagnosticsRecording(){
        SharedPreferences p=ChargeDiagnostics.prefs(this);
        boolean requested=p.getBoolean("active",false);
        long last=p.getLong("last_sample",0);
        if(requested && System.currentTimeMillis()-last>16000){
            p.edit().putBoolean("active",false).apply();
            return false;
        }
        return requested;
    }
    private void toggleDiagnostics(){
        if(isDiagnosticsRecording()){
            Intent stop=new Intent(this,ChargeMonitorService.class).setAction(ChargeMonitorService.STOP);
            startService(stop);
            Snack.show(this,"ההקלטה נעצרה. אפשר לשתף את הדו״ח.");
            handler.postDelayed(this::renderDiagnostics,650);
        }else{
            if(Build.VERSION.SDK_INT>=33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED){
                requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},603);
            }else startDiagnostics();
        }
    }
    @Override public void onRequestPermissionsResult(int requestCode,String[] permissions,int[] grants){
        super.onRequestPermissionsResult(requestCode,permissions,grants);
        if(requestCode==603)startDiagnostics();
    }
    private void startDiagnostics(){
        try{
            Intent start=new Intent(this,ChargeMonitorService.class).setAction(ChargeMonitorService.START);
            if(Build.VERSION.SDK_INT>=26)startForegroundService(start);else startService(start);
            Snack.show(this,"מתחילה בדיקת טעינה למשך עד 10 דקות");
            handler.postDelayed(this::renderDiagnostics,750);
        }catch(Exception e){
            Snack.show(this,"לא ניתן להפעיל הקלטה ברקע: "+e.getClass().getSimpleName());
        }
    }
    private void markDiagnostics(String marker){
        if(!isDiagnosticsRecording()){
            Snack.show(this,"יש להתחיל בדיקה לפני סימון שינוי");
            return;
        }
        try{
            startService(new Intent(this,ChargeMonitorService.class)
                .setAction(ChargeMonitorService.MARK).putExtra(ChargeMonitorService.EXTRA_MARK,marker));
            Snack.show(this,"סומן בלוג: "+marker);
        }catch(Exception e){Snack.show(this,"לא ניתן לסמן את האירוע");}
    }
    private String rawText(String raw){return raw==null||raw.isEmpty()?"לא נגיש":raw;}
    private void renderDiagnostics(){
        ChargeDiagnostics.Capture c=ChargeDiagnostics.capture(this);
        SharedPreferences pref=ChargeDiagnostics.prefs(this);
        boolean active=isDiagnosticsRecording();
        set(2401,ChargeDiagnostics.cableLabel(c.plugged));
        set(2402,Double.isFinite(c.netWatts())?num(c.netWatts(),2)+" W":"לא זמין");
        set(2403,Double.isFinite(c.degrees())?num(c.degrees(),1)+" °C":"לא זמין");
        set(2404,ChargeDiagnostics.thermalLabel(c.thermal));
        set(2405,c.interactive?"דלוק":"כבוי");
        set(2406,Double.isFinite(c.maxClaimedWatts())?num(c.maxClaimedWatts(),1)+" W (מקס׳, לא מדידה)":"לא מדווח");
        set(2408,interpretation(c,pref));
        Button toggle=page.findViewById(2407);
        if(toggle!=null){
            toggle.setText(active?"עצור הקלטה":"התחל בדיקת טעינה");
            toggle.setBackgroundResource(active?R.drawable.kit_btn_error:R.drawable.kit_btn_filled);
        }
        int n=pref.getInt("count",0);
        long elapsed=System.currentTimeMillis()-pref.getLong("start",System.currentTimeMillis());
        String status=active?"מקליט כעת • "+(Math.max(0,elapsed)/60000)+" דקות מתוך 10":"ההקלטה אינה פעילה";
        set(2409,status+" • "+n+" דגימות");
        set(2410,""+n);
        int on=pref.getInt("on_count",0),off=pref.getInt("off_count",0);
        set(2411,on>0?num(pref.getFloat("on_average",0),2)+" W ("+on+")":"אין מדידות");
        set(2412,off>0?num(pref.getFloat("off_average",0),2)+" W ("+off+")":"אין מדידות");
        set(2413,pref.getFloat("max_temp",-999)>-100?num(pref.getFloat("max_temp",0),1)+" °C":"אין מדידות");
        set(2414,pref.getFloat("peak_power",-999)>-100?num(pref.getFloat("peak_power",0),2)+" W":"אין מדידות");
        set(2415,c.chargingMaxCurrent>0?c.chargingMaxCurrent+" µA":"לא מדווח");
        set(2416,c.chargingMaxVoltage>0?c.chargingMaxVoltage+" µV":"לא מדווח");
        set(2417,rawText(c.wCurrent));
        set(2418,rawText(c.wVoltage));
        set(2419,rawText(c.wLimit));
        set(2420,rawText(c.wType));
        set(2421,rawText(c.wOnline));
    }
    private String interpretation(ChargeDiagnostics.Capture c,SharedPreferences p){
        if(c.plugged!=BatteryManager.BATTERY_PLUGGED_WIRELESS)
            return "אין כרגע חיבור אלחוטי. כדי לאבחן 1W יש להניח את הטלפון על המטען.";
        if(c.thermal>=2)
            return "יש לחץ תרמי לפי Android. חימום עלול לצמצם הספק, אבל אינו מוכיח את הסיבה.";
        if(Double.isFinite(c.degrees())&&c.degrees()>=40)
            return "טמפרטורת הסוללה גבוהה יחסית. בדוק צירוף של חום, מיקום וכיסוי.";
        if(c.percent>=80)
            return "הסוללה כבר ב-"+c.percent+"%. בקרת טעינה או האטה לקראת הסיום עשויות להשפיע.";
        if(p.getInt("off_count",0)>=15&&p.getInt("on_count",0)>=15){
            float diff=p.getFloat("off_average",0)-p.getFloat("on_average",0);
            if(diff>=1.5f)return "במדידה זו נטו בסוללה עלה כשהמסך כבה. חלק מהפער עשוי להיות צריכת המכשיר.";
        }
        if(Double.isFinite(c.netWatts())&&c.netWatts()<3)
            return "נטו בסוללה נמוך. ב-Fold8 Ultra יישר דווקא את החלק התחתון של גב המכשיר עם מרכז המטען; בדוק גם כיסוי ומתאם קיר.";
        return "לא נמצאה אינדיקציה חד-משמעית למגבלה. בדיקה מבוקרת תאפשר להשוות תנאים.";
    }

    private void tile(LinearLayout parent,String label,int valueId,String unit,int accent){
        LinearLayout c=vertical();
        c.setBackgroundResource(R.drawable.kit_card);
        c.setPadding(dp(11),dp(13),dp(11),dp(13));
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,dp(110),1);
        lp.setMarginEnd(dp(5));
        parent.addView(c,lp);
        TextView small=caption(label);c.addView(small);
        gap(c,8);
        TextView value=text("—",R.style.Text_Subtitle,accent);
        value.setId(valueId);value.setTextSize(23);value.setMaxLines(1);
        c.addView(value);
        TextView u=caption(unit);c.addView(u);
    }
    private void rowValue(LinearLayout parent,String name,int valueId){
        LinearLayout r=horizontal();
        r.setPadding(0,dp(6),0,dp(8));
        TextView l=body(name);
        l.setTextSize(14);
        r.addView(l,new LinearLayout.LayoutParams(0,-2,1));
        TextView v=text("—",R.style.Text_Label,R.color.on_surface);
        v.setId(valueId);v.setTextSize(14);
        v.setGravity(Gravity.END);
        v.setMaxWidth(dp(220));
        r.addView(v);
        parent.addView(r,new LinearLayout.LayoutParams(-1,-2));
        View sep=new View(this);sep.setBackgroundColor(getColor(R.color.outline_variant));
        parent.addView(sep,new LinearLayout.LayoutParams(-1,dp(1)));
    }
    private void trends(){
        topTitle("SESSION ANALYTICS","מגמות טעינה","היסטוריה מאז פתיחת האפליקציה, בזמן שהיא פעילה");
        LinearLayout chartCard=card();
        chartCard.addView(text("היסטוריית מדידות",R.style.Text_Subtitle,R.color.on_surface));
        gap(chartCard,12);
        LinearLayout toggles=horizontal();
        Button watts=new Button(this,null,0,graphMode==0?R.style.Button_Tonal:R.style.Button_Outlined);
        watts.setText("הספק (W)");
        watts.setOnClickListener(v->{graphMode=0;showTab(1);});
        Button temp=new Button(this,null,0,graphMode==1?R.style.Button_Tonal:R.style.Button_Outlined);
        temp.setText("טמפרטורה (°C)");
        temp.setOnClickListener(v->{graphMode=1;showTab(1);});
        LinearLayout.LayoutParams bp=new LinearLayout.LayoutParams(0,dp(48),1);
        bp.setMarginEnd(dp(5));toggles.addView(watts,bp);
        toggles.addView(temp,new LinearLayout.LayoutParams(0,dp(48),1));
        chartCard.addView(toggles);
        gap(chartCard,14);
        TrendGraph chart=new TrendGraph();
        chart.setId(2201);
        chartCard.addView(chart,new LinearLayout.LayoutParams(-1,dp(228)));
        gap(chartCard,6);
        chartCard.addView(caption("עד 30 הדקות האחרונות • דגימה בכל 2 שניות • ללא נתונים מדומים"));
        LinearLayout stats=card();
        stats.addView(text("סיכום המדידה",R.style.Text_Subtitle,R.color.on_surface));
        gap(stats,10);
        rowValue(stats,"זמן מדידה",2202);
        rowValue(stats,"הספק ממוצע בטעינה",2203);
        rowValue(stats,"הספק שיא",2204);
        rowValue(stats,"אנרגיה משוערת לסוללה",2205);
        rowValue(stats,"שינוי במטען הסוללה",2206);
        TextView explain=caption("המדידות מבוססות על הסוללה ולא על צריכת החשמל מהשקע; מדידה מושבתת כשהאפליקציה אינה פעילה.");
        stats.addView(explain);
    }
    private void details(){
        topTitle("SYSTEM TELEMETRY","פרטים טכניים","ערכים גולמיים והמקור שלהם, בלי לנחש פרוטוקולים");
        LinearLayout battery=card();
        battery.addView(text("מדדי סוללה",R.style.Text_Subtitle,R.color.on_surface));
        gap(battery,12);
        rowValue(battery,"רמת טעינה",2301);
        rowValue(battery,"מתח",2302);
        rowValue(battery,"זרם רגעי",2303);
        rowValue(battery,"זרם ממוצע (Android)",2304);
        rowValue(battery,"מונה מטען",2305);
        rowValue(battery,"טמפרטורה",2306);
        rowValue(battery,"טכנולוגיית סוללה",2307);
        LinearLayout power=card();
        power.addView(text("מערכת הטעינה",R.style.Text_Subtitle,R.color.on_surface));
        gap(power,12);
        rowValue(power,"מקור חשמל",2308);
        rowValue(power,"סטטוס",2309);
        rowValue(power,"קוד בריאות",2310);
        rowValue(power,"פרוטוקול",2311);
        rowValue(power,"נתון יצרן",2312);
        rowValue(power,"זמן מלא (Android)",2313);
        LinearLayout facts=card();
        facts.addView(text("מה נמדד בפועל?",R.style.Text_Subtitle,R.color.on_surface));
        gap(facts,10);
        facts.addView(body("זרם, מתח, טמפרטורה ורמת טעינה מתקבלים מ-BatteryManager ומ-ACTION_BATTERY_CHANGED. ערך שאינו חשוף יופיע כ\"לא זמין\"."));
        gap(facts,8);
        facts.addView(body("למדידת סוללה באמצעות API רגיל של Android אין צורך בהרשאות מיוחדות. הרשאת מערכת לא יכולה להוסיף זיהוי פרוטוקול שלא נחשף על ידי המכשיר."));
        gap(facts,8);
        gap(facts,8);
        facts.addView(body("חישוב ההספק הוא בצד הסוללה (W = A × V). הוא אינו מודד את ההספק בשקע או את היעילות של המטען."));
        gap(facts,8);
        facts.addView(body("סוג החיבור מגיע מ-Android. זיהוי PD, PPS, Quick Charge או פרוטוקול יצרן יוצג רק אם נמצא סימון מפורש בקובץ מערכת נגיש."));
        gap(facts,8);
        facts.addView(body("האפליקציה אינה יכולה לנהל מו״מ טעינה, לשנות מתח מטען, או לכפות פרוטוקול. תחזית הסיום עשויה להשתנות עקב חום, הגבלת טעינה ושימוש במכשיר."));
    }
    private void set(int id,String value){
        TextView v=page.findViewById(id);
        if(v!=null)v.setText(value);
    }
    private String sourceLabel(int plug){
        if(plug==BatteryManager.BATTERY_PLUGGED_USB)return "USB (כבל)";
        if(plug==BatteryManager.BATTERY_PLUGGED_AC)return "מתאם חשמל (AC)";
        if(plug==BatteryManager.BATTERY_PLUGGED_WIRELESS)return "טעינה אלחוטית";
        if(plug==BatteryManager.BATTERY_PLUGGED_DOCK)return "תחנת עגינה";
        return "אין חיבור";
    }
    private String stateLabel(Snapshot s){
        switch(s.status){
            case BatteryManager.BATTERY_STATUS_CHARGING:return "בטעינה";
            case BatteryManager.BATTERY_STATUS_FULL:return "טעונה במלואה";
            case BatteryManager.BATTERY_STATUS_DISCHARGING:return "בפריקה";
            case BatteryManager.BATTERY_STATUS_NOT_CHARGING:return s.powerConnected()?"מחובר • לא נטען":"לא בטעינה";
            default:return "סטטוס לא ידוע";
        }
    }
    private String healthLabel(int health){
        switch(health){
            case BatteryManager.BATTERY_HEALTH_GOOD:return "תקינה (מערכת)";
            case BatteryManager.BATTERY_HEALTH_OVERHEAT:return "התחממות יתר";
            case BatteryManager.BATTERY_HEALTH_DEAD:return "תקלה בסוללה";
            case BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE:return "מתח יתר";
            case BatteryManager.BATTERY_HEALTH_COLD:return "קרה מדי";
            case BatteryManager.BATTERY_HEALTH_UNSPECIFIED_FAILURE:return "תקלה בלתי מוגדרת";
            default:return "לא ידועה";
        }
    }
    private String clockEstimate(long eta){
        if(eta<0)return "לא זמין";
        if(eta==0)return "כעת";
        SimpleDateFormat df=new SimpleDateFormat("HH:mm",Locale.getDefault());
        return df.format(new Date(System.currentTimeMillis()+eta));
    }
    private String timeLeft(long ms){
        if(ms<0)return "לא זמין";
        if(ms<60000)return "פחות מדקה";
        long m=(ms+59999)/60000;
        if(m>=60)return (m/60)+" שע׳ "+(m%60)+" דק׳";
        return m+" דקות";
    }
    private String measurable(double value,int decimals,String suffix){
        return Double.isFinite(value)?num(value,decimals)+suffix:"לא זמין";
    }
    private void render(){
        if(now==null)return;
        Snapshot s=now;
        if(tab==0){
            set(2101,stateLabel(s));
            GaugeView g=page.findViewById(2102);if(g!=null){g.percent=Math.max(0,s.percent);g.invalidate();}
            set(2103,measurable(s.watts(),1," W"));
            set(2104,s.charging()||s.status==BatteryManager.BATTERY_STATUS_FULL?clockEstimate(s.etaMs):"—");
            set(2105,s.status==BatteryManager.BATTERY_STATUS_FULL?"טעון במלואו":s.charging()?(s.etaMs>=0?timeLeft(s.etaMs)+" נותרו":"נדרשות עוד מדידות"):"ללא טעינה פעילה");
            ProgressBar progress=page.findViewById(2106);if(progress!=null)progress.setProgress(Math.max(0,s.percent));
            set(2107,measurable(s.amps()*1000.0,0,""));
            set(2108,s.voltage>0?num(s.voltage/1000.0,2):"—");
            set(2109,measurable(s.celsius(),1,""));
            set(2110,sourceLabel(s.plugged));
            set(2111,s.protocol);
            set(2112,s.protocolEvidence);
            set(2113,healthLabel(s.health));
            set(2114,stateLabel(s));
            set(2115,estimate80(s));
            set(2116,Double.isFinite(s.celsius()) && s.celsius()>=43?"הסוללה חמה יחסית. ייתכן שקצב הטעינה יופחת להגנה עליה.":"נתוני ההספק והזמן מתעדכנים כל שתי שניות כשהאפליקציה פתוחה.");
        }else if(tab==1){
            TrendGraph g=page.findViewById(2201);if(g!=null)g.invalidate();
            long duration=sessionStartMs>0?System.currentTimeMillis()-sessionStartMs:0;
            set(2202,sessionStartMs>0?timeLeft(duration):"אין טעינה פעילה");
            double total=0,max=Double.NEGATIVE_INFINITY;int count=0;
            for(Sample a:samples)if(Double.isFinite(a.watts)&&a.watts>0){total+=a.watts;max=Math.max(max,a.watts);count++;}
            set(2203,count>0?num(total/count,2)+" W":"לא זמין");
            set(2204,count>0?num(max,2)+" W":"לא זמין");
            set(2205,sessionStartMs>0?num(sessionEnergyWh,3)+" Wh":"לא זמין");
            set(2206,initialCounter>=0&&s.chargeCounterUah>=0?num((s.chargeCounterUah-initialCounter)/1000.0,0)+" mAh":"לא זמין");
        }else if(tab==2){
            set(2301,s.percent<0?"לא זמין":s.percent+"%");
            set(2302,s.voltage>0?s.voltage+" mV":"לא זמין");
            set(2303,s.currentUa!=Long.MIN_VALUE?s.currentUa+" µA":"לא זמין");
            set(2304,s.avgCurrentUa!=Integer.MIN_VALUE?s.avgCurrentUa+" µA":"לא זמין");
            set(2305,s.chargeCounterUah!=Long.MIN_VALUE?num(s.chargeCounterUah/1000.0,1)+" mAh":"לא זמין");
            set(2306,measurable(s.celsius(),1," °C"));
            set(2307,s.technology.isEmpty()?"לא זמין":s.technology);
            set(2308,sourceLabel(s.plugged));
            set(2309,stateLabel(s));
            set(2310,healthLabel(s.health));
            set(2311,s.protocol);
            set(2312,s.protocolEvidence);
            set(2313,s.etaMs>=0?timeLeft(s.etaMs):"לא זמין");
        }else if(tab==3){
            renderDiagnostics();
        }
    }
    private String estimate80(Snapshot s){
        if(s.percent>=80)return "הגעת ל-80%";
        if(!s.charging())return "אין טעינה פעילה";
        double rate=currentEstimateMa(s);
        if(!Double.isFinite(rate)||rate<100||s.chargeCounterUah<=0||s.percent<=3)return "לא זמין";
        double fullMah=s.chargeCounterUah/1000.0*100.0/s.percent;
        double minutes=(80-s.percent)*fullMah/100.0/rate*60;
        return minutes>0&&minutes<1440?"~ "+timeLeft((long)(minutes*60000)):"לא זמין";
    }
    private double currentEstimateMa(Snapshot s){
        if(s.avgCurrentUa>100000)return s.avgCurrentUa/1000.0;
        if(s.currentUa>100000)return s.currentUa/1000.0;
        return Double.NaN;
    }
    private void updateSnapshot(){
        Intent intent=registerReceiver(null,new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        if(intent==null)return;
        Snapshot s=new Snapshot();
        s.percent=intent.getIntExtra(BatteryManager.EXTRA_LEVEL,-1);
        int scale=intent.getIntExtra(BatteryManager.EXTRA_SCALE,100);
        if(s.percent>=0&&scale>0)s.percent=(int)Math.round(s.percent*100.0/scale);
        s.status=intent.getIntExtra(BatteryManager.EXTRA_STATUS,-1);
        s.plugged=intent.getIntExtra(BatteryManager.EXTRA_PLUGGED,0);
        s.health=intent.getIntExtra(BatteryManager.EXTRA_HEALTH,-1);
        s.temperature=intent.getIntExtra(BatteryManager.EXTRA_TEMPERATURE,-1);
        s.voltage=intent.getIntExtra(BatteryManager.EXTRA_VOLTAGE,-1);
        String tech=intent.getStringExtra(BatteryManager.EXTRA_TECHNOLOGY);
        s.technology=tech==null?"":tech;
        if(batteryManager!=null){
            s.currentUa=readBattery(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW);
            long average=readBattery(BatteryManager.BATTERY_PROPERTY_CURRENT_AVERAGE);
            s.avgCurrentUa=average!=Long.MIN_VALUE && average>=Integer.MIN_VALUE && average<=Integer.MAX_VALUE?(int)average:Integer.MIN_VALUE;
            s.chargeCounterUah=readBattery(BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER);
            if(Build.VERSION.SDK_INT>=28&&s.charging())try { long e=batteryManager.computeChargeTimeRemaining();if(e>=0)s.etaMs=e; } catch(Exception ignored){}
        }
        if(s.etaMs<0&&s.charging()){
            double rate=currentEstimateMa(s);
            if(Double.isFinite(rate)&&s.chargeCounterUah>0&&s.percent>3&&s.percent<100){
                double fullMah=s.chargeCounterUah/1000.0*100.0/s.percent;
                double remaining=fullMah*(100-s.percent)/100.0;
                long estimate=(long)(remaining/rate*3600000.0);
                if(estimate>0&&estimate<=24L*3600000)s.etaMs=estimate;
            }
        }
        classify(s);
        long tick=SystemClock.elapsedRealtime();
        if(s.plugged!=lastPlug){
            samples.clear();
            sessionEnergyWh=0;
            sessionStartMs=s.plugged==0?0:System.currentTimeMillis();
            initialCounter=s.chargeCounterUah==Long.MIN_VALUE?-1:s.chargeCounterUah;
            lastMeasuredMs=0;
            lastPlug=s.plugged;
        }
        if(s.plugged!=0 && lastMeasuredMs>0 && tick-lastMeasuredMs<=10000 && Double.isFinite(s.watts())&&s.watts()>0 && s.charging()){
            sessionEnergyWh+=s.watts()*(tick-lastMeasuredMs)/3600000.0;
        }
        lastMeasuredMs=tick;
        samples.add(new Sample(System.currentTimeMillis(),s.watts(),s.celsius(),s.percent));
        long cutoff=System.currentTimeMillis()-30*60000L;
        while(samples.size()>1 && (samples.size()>900||samples.get(0).time<cutoff))samples.remove(0);
        now=s;
    }
    private long readBattery(int prop){
        if(batteryManager==null)return Long.MIN_VALUE;
        try{
            long value=batteryManager.getLongProperty(prop);
            return value==Long.MIN_VALUE||value==Integer.MIN_VALUE?Long.MIN_VALUE:value;
        }catch(Exception e){return Long.MIN_VALUE;}
    }
    private String sys(String path){
        try(FileInputStream in=new FileInputStream(path)){
            byte[] b=new byte[160];int n=in.read(b);
            if(n<1)return "";
            String v=new String(b,0,n,"UTF-8").trim();
            return v.matches("[a-zA-Z0-9_ ,./+():-]{1,120}")?v:"";
        }catch(Exception ex){return "";}
    }
    private void classify(Snapshot s){
        s.protocol="לא זוהה";
        s.protocolEvidence="Android לא חושף את המו״מ";
        if(s.plugged==0){s.protocol="לא מחובר";s.protocolEvidence="אין ספק כוח";return;}
        String[][] fields={
            {"/sys/class/power_supply/usb/real_type","usb/real_type"},
            {"/sys/class/power_supply/usb/usb_type","usb/usb_type"},
            {"/sys/class/power_supply/battery/charging_type","battery/charging_type"},
            {"/sys/class/power_supply/wireless/real_type","wireless/real_type"},
            {"/sys/class/power_supply/wireless/type","wireless/type"}
        };
        String generic="";
        for(String[] f:fields){
            String val=sys(f[0]);if(val.isEmpty())continue;
            String u=val.toUpperCase(Locale.US);
            String label=null;
            if(u.contains("PPS"))label="USB PD PPS";
            else if(u.contains("USB_PD")||u.equals("PD")||u.contains("POWER_DELIVERY"))label="USB Power Delivery";
            else if(u.contains("QUICK_CHARGE")||u.equals("QC")||u.startsWith("QC_"))label="Quick Charge";
            else if(u.contains("AFC"))label="Samsung AFC";
            else if(u.contains("QI2"))label="Qi2";
            else if(u.equals("QI")||u.contains("WPC"))label="Qi / WPC";
            if(label!=null){
                if(s.plugged==BatteryManager.BATTERY_PLUGGED_WIRELESS && !label.startsWith("Qi"))continue;
                if(s.plugged!=BatteryManager.BATTERY_PLUGGED_WIRELESS && label.startsWith("Qi"))continue;
                s.protocol=label;
                s.protocolEvidence="סיווג מערכת: "+f[1]+" = "+val;
                return;
            }
            if(generic.isEmpty())generic=f[1]+" = "+val;
        }
        if(!generic.isEmpty())s.protocolEvidence="נתון יצרן: "+generic+" (לא פרוטוקול מאומת)";
    }

    private class GaugeView extends View{
        int percent=0;
        Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        GaugeView(){super(MainActivity.this);setLayoutDirection(View.LAYOUT_DIRECTION_LTR);setLayerType(View.LAYER_TYPE_SOFTWARE,null);}
        @Override protected void onDraw(Canvas c){
            super.onDraw(c);
            float cx=getWidth()/2f,cy=getHeight()/2f;
            float radius=Math.min(getWidth(),getHeight())/2f-dp(12);
            RectF circle=new RectF(cx-radius,cy-radius,cx+radius,cy+radius);
            p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(dp(12));p.setStrokeCap(Paint.Cap.ROUND);
            p.setColor(getColor(R.color.surface_high));c.drawArc(circle,-90,360,false,p);
            p.setColor(getColor(R.color.primary));c.drawArc(circle,-90,Math.max(0,Math.min(100,percent))*3.6f,false,p);
            p.setStyle(Paint.Style.FILL);p.setColor(getColor(R.color.on_surface));p.setTypeface(Typeface.create("sans-serif",Typeface.BOLD));
            p.setTextSize(dp(40));String val=percent+"%";
            c.drawText(val,cx-p.measureText(val)/2,cy+dp(9),p);
            p.setTextSize(dp(11));p.setTypeface(Typeface.DEFAULT);
            p.setColor(getColor(R.color.on_surface_variant));
            String tag="BATTERY";c.drawText(tag,cx-p.measureText(tag)/2,cy+dp(28),p);
        }
    }
    private class TrendGraph extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        TrendGraph(){super(MainActivity.this);setLayoutDirection(View.LAYOUT_DIRECTION_LTR);}
        @Override protected void onDraw(Canvas c){
            super.onDraw(c);
            float l=dp(12), r=getWidth()-dp(12), t=dp(22), b=getHeight()-dp(27);
            p.setStrokeWidth(dp(1));p.setStyle(Paint.Style.STROKE);p.setColor(getColor(R.color.outline_variant));
            for(int i=0;i<4;i++){
                float y=t+(b-t)*i/3f;c.drawLine(l,y,r,y,p);
            }
            long newest=System.currentTimeMillis(), earliest=newest-30*60000L;
            ArrayList<Sample> valid=new ArrayList<>();
            double max=graphMode==0?1:45,min=graphMode==0?0:18;
            for(Sample a:samples){
                double v=graphMode==0?a.watts:a.temp;
                if(a.time>=earliest&&Double.isFinite(v)){valid.add(a);if(graphMode==0)max=Math.max(max,v*1.13);else {max=Math.max(max,v+2);min=Math.min(min,v-2);}}
            }
            if(valid.size()<2){
                p.setStyle(Paint.Style.FILL);p.setTextSize(dp(13));p.setColor(getColor(R.color.on_surface_variant));p.setTypeface(Typeface.DEFAULT);
                String message="הגרף מתמלא עם מדידות חדשות";
                c.drawText(message,(getWidth()-p.measureText(message))/2f,(t+b)/2f,p);
            }else{
                Path path=new Path();boolean began=false;
                for(Sample a:valid){
                    double v=graphMode==0?a.watts:a.temp;
                    float x=(float)(l+(r-l)*(a.time-earliest)/(30*60000.0));
                    float y=(float)(b-(b-t)*(Math.max(min,Math.min(max,v))-min)/Math.max(0.01,max-min));
                    if(!began){path.moveTo(x,y);began=true;}else path.lineTo(x,y);
                }
                p.setColor(getColor(R.color.primary_text));p.setStrokeWidth(dp(3));p.setStrokeJoin(Paint.Join.ROUND);p.setStrokeCap(Paint.Cap.ROUND);
                p.setStyle(Paint.Style.STROKE);c.drawPath(path,p);
            }
            p.setStyle(Paint.Style.FILL);p.setTextSize(dp(11));p.setTypeface(Typeface.DEFAULT);p.setColor(getColor(R.color.on_surface_variant));
            c.drawText("30m ago",l,getHeight()-dp(7),p);
            String current="עכשיו";c.drawText(current,r-p.measureText(current),getHeight()-dp(7),p);
            String maxLabel=graphMode==0?num(max,1)+" W":num(max,0)+"°C";
            c.drawText(maxLabel,l,t-dp(7),p);
        }
    }
}
