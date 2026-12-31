package com.sky.teacherschedule;
import android.app.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.media.ExifInterface;
import android.net.Uri;
import android.provider.MediaStore;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.text.*;
import android.util.TypedValue;
import android.view.*;
import android.widget.*;
import java.util.*;
import java.io.InputStream;

/** Schedule 4.0.1 — جداول الطلاب / جداول المعلمين / الإشراف */
public class MainActivity extends Activity {
    // لوحة الألوان
    boolean dark;
    int C_BG,C_CARD,C_TEXT,C_MUTED,C_LINE;
    int colorTheme=0; float fontScale=1f,fontScaleAr=1f,fontScaleEn=1f; Typeface appFont,appFontBold;
    float scaleFor(String txt){ if(txt!=null) for(int i=0;i<txt.length();i++){char ch=txt.charAt(i);
        if(ch>=0x0600&&ch<=0x06FF) return fontScaleAr; if((ch>='A'&&ch<='Z')||(ch>='a'&&ch<='z')) return fontScaleEn;}
        return fontScale; }
    int themePrimary(){return new int[]{TEAL,PURPLE,GOLD,PINK}[Math.max(0,Math.min(3,colorTheme))];}
    int themeSecondary(){return new int[]{CYAN,PINK,ORANGE,PURPLE}[Math.max(0,Math.min(3,colorTheme))];}
    void loadFonts(){ if(appFont!=null)return;
        try{appFont=Typeface.createFromAsset(getAssets(),"fonts/NotoSansArabic-Regular.ttf");
            appFontBold=Typeface.createFromAsset(getAssets(),"fonts/NotoSansArabic-Bold.ttf");}
        catch(Exception e){appFont=Typeface.DEFAULT;appFontBold=Typeface.DEFAULT_BOLD;} }
    void applyFont(TextView t,boolean bold){loadFonts();t.setTypeface(bold?appFontBold:appFont);}
    void haptic(View v){ try{v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);}catch(Exception ignored){}
        try{android.os.Vibrator vb=(android.os.Vibrator)getSystemService(VIBRATOR_SERVICE);
            if(vb!=null)vb.vibrate(18);}catch(Exception ignored){} }
    TextView avatarView(String name,int sizeDp){
        String n=name==null?"":name.trim(); String ini="؟";
        if(!n.isEmpty()){String[] parts=n.split("\\s+");
            ini=parts[0].substring(0,1)+(parts.length>1?parts[1].substring(0,1):"");}
        TextView a=tvRaw(ini,sizeDp>=48?18:16,Color.WHITE,true);
        a.setGravity(Gravity.CENTER);
        int[] cols={TEAL,BLUE,PURPLE,ORANGE,GREEN,RED,PINK,CYAN};
        int c1=cols[Math.abs(n.hashCode())%cols.length];
        a.setBackground(gradR(darken(c1,0.15f),darken(c1,0.35f),sizeDp/2));
        a.setLayoutParams(new LinearLayout.LayoutParams(iconDp(sizeDp,sizeDp+4),iconDp(sizeDp,sizeDp+4)));
        a.setContentDescription(n); return a; }
    static final int NAVY=Color.rgb(8,47,110), TEAL=Color.rgb(0,172,150),
        BLUE=Color.rgb(37,99,235), ORANGE=Color.rgb(249,115,22),
        PURPLE=Color.rgb(147,51,234), RED=Color.rgb(225,29,72), GREEN=Color.rgb(16,185,129),
        CYAN=Color.rgb(6,182,212), PINK=Color.rgb(236,72,153), GOLD=Color.rgb(245,158,11);
    List<Store.Entry> entries=new ArrayList<>();
    FrameLayout content; LinearLayout navBar; TextView headerSub;
    Button stuActionsBtn; String stuActionLabel=""; Button[] stuActionBtns=null;
    AlertDialog searchDialog; EditText globalSearchInput, stuSearchInput;
    LinearLayout todayBar; TextView todayBarText;
    // ألوان حالة موحدة في كل الشاشات والتقارير: أخضر جيد، أصفر تنبيه، أحمر ضعيف/غائب
    static final int STATUS_GOOD=GREEN, STATUS_WARN=ORANGE, STATUS_BAD=RED;
    int statusColorPercent(double pct){return pct<0?C_MUTED:accentText(pct>=75?STATUS_GOOD:pct>=50?STATUS_WARN:STATUS_BAD);}
    int statusColorScore(double v,double max){return max<=0?C_MUTED:statusColorPercent(100*v/max);}
    int tab=0; // 0 الرئيسية 1 جداول الطلاب 2 جداول المعلمين 3 الإشراف 4 الطلاب 5 المزيد
    int schoolSub=0; // 0 الشبكة 1 القائمة 2 يوم واحد
    int schoolDay=-1; String schoolQuery="",schoolSubject=""; int peopleLimit=60;
    final Map<String,Bitmap> gridCache=new HashMap<>(); int gridDrawToken=0;
    String importKind="general";
    LinearLayout pageBody;
    // تحديث الإعدادات في مكانها دون إعادة تحميل: مراجع عناصر الواجهة الحالية
    ScrollView curScroll; boolean noPageAnim=false;
    View rootView,headerView,updateBadge; Button updateBtn;
    final List<LinearLayout> navItems=new ArrayList<>();
    final List<IconView> navIcons=new ArrayList<>();
    int cachedDutyCount=-1; long cachedDutyAt=0;
    int dutyFilter=0; String dutySearch=""; // 0 اليوم 1 القادمة 2 السابقة
    String settingsQuery="";
    final List<View> setGroupViews=new ArrayList<>();
    final List<TextView> setGroupTitles=new ArrayList<>();
    final List<String> setGroupKeys=new ArrayList<>();
    TextView setNoResults;
    final List<Button[]> soundBtnRows=new ArrayList<>();
    final List<LinearLayout> themeCells=new ArrayList<>();
    final List<TextView> themeCellLabels=new ArrayList<>();
    final List<TextView> accentTexts=new ArrayList<>();
    final List<Button> accentGhostBtns=new ArrayList<>();
    final List<ImageView> iconCellImgs=new ArrayList<>();
    final List<TextView> iconCellLabels=new ArrayList<>();
    android.media.MediaPlayer previewPlayer;
    final android.os.Handler bgHandler=new android.os.Handler(android.os.Looper.getMainLooper());
    Runnable pendingSchedule;
    /** جدولة التنبيهات في الخلفية مع دمج الضغطات المتتالية حتى لا يتجمد التطبيق */
    void scheduleAllAsync(){
        if(pendingSchedule!=null)bgHandler.removeCallbacks(pendingSchedule);
        pendingSchedule=()->new Thread(()->{try{Notifier.scheduleAll(getApplicationContext());}catch(Exception ignored){}}).start();
        bgHandler.postDelayed(pendingSchedule,400);
    }
    /** إعادة بناء هادئة عند الضرورة فقط (لغة/وضع ليلي): بلا حركة تحميل وبلا فقدان موضع التمرير */
    void rebuildInPlace(){
        final int y=curScroll!=null?curScroll.getScrollY():0;
        noPageAnim=true;buildShell();noPageAnim=false;
        if(curScroll!=null)curScroll.post(()->curScroll.scrollTo(0,y));
    }
    /** تبديل تبويب في مكانه: تحديث التنقل والشريط والمحتوى فقط، دون إعادة بناء التطبيق */
    void switchTab(int idx){
        if(idx==tab&&content!=null&&content.getChildCount()>0){return;}
        tab=idx;
        if(tab<4||tab>6)hideStuActionBar();
        int[] hc = tab==3? new int[]{Color.rgb(154,52,18),ORANGE,GOLD}
                 : tab==1? new int[]{Color.rgb(8,74,110),TEAL,CYAN}
                 : tab==2? new int[]{Color.rgb(30,27,150),BLUE,CYAN}
                 : tab==4? new int[]{Color.rgb(6,78,59),GREEN,CYAN}
                 : tab==5? new int[]{Color.rgb(76,29,149),PURPLE,PINK}
                 : tab==6? new int[]{Color.rgb(30,64,175),BLUE,CYAN}
                 : tab==7? new int[]{Color.rgb(76,29,149),PURPLE,PINK}
                 :         new int[]{NAVY,darken(themePrimary(),0.28f),darken(themeSecondary(),0.38f)};
        if(headerView!=null)headerView.setBackground(new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,hc));
        for(int i=0;i<navItems.size();i++){boolean sel=i==tab;
            navItems.get(i).setBackground(sel?gradR(darken(themePrimary(),0.22f),darken(themeSecondary(),0.38f),22):null);
            if(i<navIcons.size()){navIcons.get(i).color=sel?Color.WHITE:C_MUTED;navIcons.get(i).invalidate();}
            if(sel){navItems.get(i).setScaleX(0.92f);navItems.get(i).setScaleY(0.92f);
                navItems.get(i).animate().scaleX(1f).scaleY(1f).setDuration(200).start();}}
        if(todayBar!=null){todayBar.setVisibility(tab==0?View.VISIBLE:View.GONE);updateTodayBar();}
        showTab();
    }
    /** تحديث المحتوى في مكانه بلا حركة تحميل وبلا فقدان موضع التمرير */
    void showTabInPlace(){
        final int y=curScroll!=null?curScroll.getScrollY():0;
        noPageAnim=true;showTab();noPageAnim=false;
        if(curScroll!=null)curScroll.post(()->curScroll.scrollTo(0,y));
    }
    int langOf(CharSequence t){ if(t!=null)for(int i=0;i<t.length();i++){char ch=t.charAt(i);
        if(ch>=0x0600&&ch<=0x06FF)return 1; if((ch>='A'&&ch<='Z')||(ch>='a'&&ch<='z'))return 2;} return 0; }
    void rescaleTextTree(View v,boolean arabic,float ratio){
        if(v instanceof TextView){TextView t=(TextView)v;
            if(langOf(t.getText())==(arabic?1:2))
                t.setTextSize(TypedValue.COMPLEX_UNIT_PX,t.getTextSize()*ratio);}
        if(v instanceof ViewGroup){ViewGroup g=(ViewGroup)v;
            for(int i=0;i<g.getChildCount();i++)rescaleTextTree(g.getChildAt(i),arabic,ratio);}
    }
    /** تطبيق حجم الخط على الشاشة الحالية مباشرة دون إعادة بناء */
    void applyFontScaleInPlace(boolean arabic,int newVal){
        int oldVal=Math.round((arabic?fontScaleAr:fontScaleEn)*100f);
        if(arabic)Store.setFontScaleAr(this,newVal);else Store.setFontScaleEn(this,newVal);
        if(newVal==oldVal||oldVal<=0)return;
        if(arabic)fontScaleAr=newVal/100f;else fontScaleEn=newVal/100f;
        fontScale=Lang.en?fontScaleEn:fontScaleAr;
        rescaleTextTree(getWindow().getDecorView(),arabic,newVal/(float)oldVal);
    }
    /** تطبيق لون التطبيق على الشريط والتنقل وعناصر الإعدادات مباشرة */
    void applyThemeInPlace(){
        palette();
        if(rootView!=null)rootView.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
            dark?new int[]{C_BG,Color.rgb(16,12,38),darken(themePrimary(),0.72f)}
                :new int[]{C_BG,Color.rgb(238,242,255),lighten(themeSecondary(),0.75f)}));
        if(headerView!=null&&tab==0)headerView.setBackground(new GradientDrawable(
            GradientDrawable.Orientation.LEFT_RIGHT,new int[]{NAVY,darken(themePrimary(),0.28f),darken(themeSecondary(),0.38f)}));
        if(tab>=0&&tab<navItems.size())
            navItems.get(tab).setBackground(gradR(darken(themePrimary(),0.22f),darken(themeSecondary(),0.38f),22));
        for(int i=0;i<themeCells.size();i++){boolean sel=colorTheme==i;
            themeCells.get(i).setBackground(sel?roundStroke(Color.TRANSPARENT,16,themePrimary()):null);
            if(i<themeCellLabels.size()){TextView lb=themeCellLabels.get(i);
                lb.setTextColor(sel?accentText(themePrimary()):C_MUTED);
                String tx=lb.getText().toString().replace("✓ ","");
                lb.setText((sel?"✓ ":"")+tx);}}
        for(TextView t:accentTexts)t.setTextColor(accentText(themePrimary()));
        for(Button b:accentGhostBtns){b.setTextColor(accentText(themePrimary()));
            b.setBackground(roundStroke(C_CARD,12,accentText(themePrimary())));}
    }
    void updateSoundRows(){
        String[] names={"🔔 جرس لطيف","🎵 نغمة هادئة","⏰ تنبيه واضح"};
        for(Button[] row:soundBtnRows)for(int i=0;i<row.length;i++){
            boolean sel=Store.sound(this)==i;
            row[i].setText(tr((sel?"✓ ":"")+names[i]));
            row[i].setTextColor(sel?Color.WHITE:C_TEXT);
            row[i].setBackground(sel?round(ORANGE,14):roundStroke(C_CARD,14,C_LINE));}
    }
    // عناصر الشبكة
    Spinner gridSpinner; EditText gridSearch; ImageView gridImage; TextView gridInfo;
    List<String> gridOptions=new ArrayList<>(); String gridSelected="الجدول كاملًا"; boolean gridUpdating=false;
    EditText search; LinearLayout list;
    Uri cameraUri;
    final android.os.Handler ticker=new android.os.Handler(android.os.Looper.getMainLooper());
    final Runnable tickRun=new Runnable(){public void run(){
        // تحديث خفيف فقط: لا إعادة بناء للرئيسية كل دقيقة (كانت سبب تهنيج)
        if(tab==0)updateTodayBar();
        ticker.postDelayed(this,60000);}};

    int dp(int v){return (int)(v*getResources().getDisplayMetrics().density+0.5f);}
    String tr(String s){return Lang.tr(s);}
    /** اسم المادة بالإنجليزية دائمًا (يحوّل المخزن بالعربية عند العرض فقط) */
    String subjectName(String s){return Subjects.display(s);}
    String dispTeacher(String s){return "معلم غير محدد".equals(s==null?"":s.trim())?tr(s.trim()):s;}
    int dir(){return Lang.en?View.LAYOUT_DIRECTION_LTR:View.LAYOUT_DIRECTION_RTL;}
    boolean isTablet(){return getResources().getConfiguration().smallestScreenWidthDp>=600;}
    int iconDp(int phone,int tablet){return dp(isTablet()?tablet:phone);}
    void palette(){
        dark=Store.dark(this);
        colorTheme=Store.colorTheme(this);
        fontScaleAr=Store.fontScaleAr(this)/100f; fontScaleEn=Store.fontScaleEn(this)/100f;
        fontScale=Lang.en?fontScaleEn:fontScaleAr;
        int[][] bgL={{224,248,246},{243,232,255},{255,247,220},{255,236,245}};
        int[][] bgD={{4,26,30},{24,14,42},{34,26,8},{36,14,28}};
        int[] bg=dark?bgD[Math.max(0,Math.min(3,colorTheme))]:bgL[Math.max(0,Math.min(3,colorTheme))];
        C_BG=Color.rgb(bg[0],bg[1],bg[2]);
        C_CARD=dark?Color.rgb(22,30,54):Color.WHITE;
        C_TEXT=dark?Color.rgb(240,244,255):Color.rgb(15,32,58);
        C_MUTED=dark?Color.rgb(165,180,205):Color.rgb(92,110,140);
        C_LINE=dark?Color.rgb(62,80,122):Color.rgb(196,214,242);
    }

    /** لون نص مميز واضح على البطاقات في الوضعين: أغمق في الفاتح وأفتح في الداكن */
    int accentText(int c){
        if(c==Color.WHITE)return dark?Color.WHITE:Color.rgb(15,32,58);
        float f=dark?0.45f:0.38f;
        int r=Color.red(c),g=Color.green(c),b=Color.blue(c);
        if(dark){r+=(255-r)*f;g+=(255-g)*f;b+=(255-b)*f;}
        else{r*= (1-f);g*=(1-f);b*=(1-f);}
        return Color.rgb(r,g,b);
    }
    int darken(int c,float f){return Color.rgb((int)(Color.red(c)*(1-f)),(int)(Color.green(c)*(1-f)),(int)(Color.blue(c)*(1-f)));}

    CheckBox styledCheckBox(){CheckBox c=new CheckBox(this);c.setTextColor(C_TEXT);
        c.setButtonTintList(android.content.res.ColorStateList.valueOf(accentText(TEAL)));return c;}
    Switch styledSwitch(){Switch s=new Switch(this);s.setTextColor(C_TEXT);
        s.setThumbTintList(android.content.res.ColorStateList.valueOf(accentText(TEAL)));
        s.setTrackTintList(android.content.res.ColorStateList.valueOf(C_LINE));return s;}
    /** نوافذ منبثقة بثيم يتبع وضع التطبيق حتى لا يظهر نص أبيض على أبيض أو أسود على أسود */
    int dialogTheme(){return dark?R.style.ScheduleDialogDark:R.style.ScheduleDialogLight;}
    AlertDialog.Builder dlgBuilder(){return new AlertDialog.Builder(this,dialogTheme());}
    /** منزلق حجم خط مستقل للعربية أو الإنجليزية: 70٪ إلى 150٪ بخطوات 5٪ */
    LinearLayout fontSliderRow(boolean arabic){
        LinearLayout box=col();box.setPadding(0,dp(8),0,dp(4));
        LinearLayout head=rowL();
        head.addView(tv(arabic?"حجم الخط العربي":"حجم الخط الإنجليزي",14,C_TEXT,true),
            new LinearLayout.LayoutParams(0,-2,1));
        final int cur=arabic?Store.fontScaleAr(this):Store.fontScaleEn(this);
        final TextView pct=tvRaw(cur+"٪",14,accentText(themePrimary()),true);accentTexts.add(pct);
        head.addView(pct);box.addView(head);
        LinearLayout row=rowL();
        Button minus=ghostBtn("−",themePrimary());accentGhostBtns.add(minus);
        minus.setLayoutParams(new LinearLayout.LayoutParams(dp(48),dp(44)));
        Button plus=ghostBtn("＋",themePrimary());accentGhostBtns.add(plus);
        plus.setLayoutParams(new LinearLayout.LayoutParams(dp(48),dp(44)));
        final SeekBar bar=new SeekBar(this);
        bar.setMax(16);bar.setProgress(Math.max(0,Math.min(16,(cur-70)/5)));
        bar.setContentDescription(tr(arabic?"حجم الخط العربي":"حجم الخط الإنجليزي"));
        row.addView(minus);row.addView(bar,new LinearLayout.LayoutParams(0,-2,1));row.addView(plus);
        box.addView(row);
        final TextView preview=tvRaw(arabic?"معاينة: جدول الحصص والطلاب":"Preview: Timetable and Students",
            16,C_MUTED,false);
        preview.setTextSize(16*cur/100f);
        box.addView(preview);
        final int[] val={cur};
        Runnable applyVal=()->{pct.setText(val[0]+"٪");preview.setTextSize(16*val[0]/100f);
            bar.setProgress(Math.max(0,Math.min(16,(val[0]-70)/5)));};
        final Runnable[] pendingApply={null};
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onProgressChanged(SeekBar b,int prog,boolean fromUser){
                if(fromUser){val[0]=70+prog*5;applyVal.run();
                    // تطبيق مؤجل مدمج أثناء السحب حتى لا تتعثر الواجهة
                    if(pendingApply[0]!=null)bgHandler.removeCallbacks(pendingApply[0]);
                    pendingApply[0]=()->{applyFontScaleInPlace(arabic,val[0]);applyVal.run();};
                    bgHandler.postDelayed(pendingApply[0],250);}}
            public void onStartTrackingTouch(SeekBar b){}
            public void onStopTrackingTouch(SeekBar b){
                if(pendingApply[0]!=null)bgHandler.removeCallbacks(pendingApply[0]);
                applyFontScaleInPlace(arabic,val[0]);applyVal.run();haptic(b);}});
        minus.setOnClickListener(v->{val[0]=Math.max(70,val[0]-5);
            applyFontScaleInPlace(arabic,val[0]);applyVal.run();haptic(v);});
        plus.setOnClickListener(v->{val[0]=Math.min(150,val[0]+5);
            applyFontScaleInPlace(arabic,val[0]);applyVal.run();haptic(v);});
        return box;
    }
    GradientDrawable round(int color,int radius){
        GradientDrawable g=new GradientDrawable();g.setColor(color);g.setCornerRadius(dp(radius));return g;}
    GradientDrawable roundStroke(int color,int radius,int stroke){
        GradientDrawable g=round(color,radius);g.setStroke(dp(1),stroke);return g;}
    TextView tv(String s,int size,int color,boolean bold){
        TextView t=new TextView(this);String txt=tr(s);t.setText(txt);t.setTextSize(size*scaleFor(txt));t.setTextColor(color);
        t.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
        t.setLineSpacing(0,1.15f);
        applyFont(t,bold);return t;}
    /** نص خام بلا ترجمة: أسماء المعلمين والفصول والمواد والملاحظات كما هي */
    TextView tvRaw(String s,int size,int color,boolean bold){
        TextView t=tv("",size,color,bold);t.setText(s);return t;}
    /** مسافة فاصلة واضحة بين كل عنصرين متجاورين في أي قائمة/صف بالتطبيق */
    LinearLayout col(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable d=new GradientDrawable();d.setColor(Color.TRANSPARENT);d.setSize(0,dp(8));
        l.setDividerDrawable(d);l.setShowDividers(LinearLayout.SHOW_DIVIDER_MIDDLE);return l;}
    LinearLayout rowL(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.HORIZONTAL);
        l.setGravity(Gravity.CENTER_VERTICAL);
        GradientDrawable d=new GradientDrawable();d.setColor(Color.TRANSPARENT);d.setSize(dp(6),0);
        l.setDividerDrawable(d);l.setShowDividers(LinearLayout.SHOW_DIVIDER_MIDDLE);return l;}
    LinearLayout card(){
        LinearLayout c=col();c.setBackground(roundStroke(C_CARD,26,C_LINE));
        c.setPadding(dp(20),dp(18),dp(20),dp(18));c.setElevation(dp(2));
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);
        p.setMargins(0,dp(9),0,dp(9));c.setLayoutParams(p);return c;}
    Button primaryBtn(String s,int bg){
        Button b=new Button(this);b.setText(tr(s));b.setTextColor(Color.WHITE);b.setTextSize(15*fontScale);
        applyFont(b,true);b.setBackground(gradR(darken(bg,0.10f),darken(bg,0.42f),17));b.setElevation(dp(5));b.setAllCaps(false);
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,dp(52),1);
        p.setMargins(dp(6),dp(7),dp(6),dp(7));b.setLayoutParams(p);return b;}
    Button ghostBtn(String s,int color){
        Button b=new Button(this);b.setText(tr(s));b.setTextColor(accentText(color));b.setTextSize(14*fontScale);
        applyFont(b,true);b.setBackground(roundStroke(C_CARD,16,accentText(color)));b.setAllCaps(false);
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,dp(46),1);
        p.setMargins(dp(6),dp(7),dp(6),dp(7));b.setLayoutParams(p);return b;}
    /** عرض كامل مع هوامش واضحة حتى لا تلتصق الأزرار ببعضها */
    LinearLayout.LayoutParams fullW(int h){
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,dp(h));
        p.setMargins(dp(6),dp(7),dp(6),dp(7));return p;}
    EditText input(String hint){
        EditText e=new EditText(this);e.setHint(tr(hint));e.setSingleLine(true);
        e.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);e.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
        e.setTextColor(C_TEXT);e.setHintTextColor(C_MUTED);e.setTextSize(15*fontScale);applyFont(e,false);
        e.setBackground(roundStroke(C_CARD,16,C_LINE));e.setPadding(dp(16),dp(13),dp(16),dp(13));
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);
        p.setMargins(0,dp(7),0,dp(7));e.setLayoutParams(p);return e;}

    // ===== القوائم المنسدلة: نص واضح في الوضعين الليلي والنهاري =====
    // (قوالب أندرويد الافتراضية سوداء لأن ثيم التطبيق فاتح، فلا تظهر على البطاقات الداكنة)
    void styleDropdownText(TextView t,boolean dropdown){
        t.setTextColor(C_TEXT);t.setHintTextColor(C_MUTED);t.setTextSize(16*fontScale);applyFont(t,false);
        t.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);
        t.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
        t.setPadding(dp(14),dp(dropdown?14:12),dp(14),dp(dropdown?14:12));
        if(dropdown) t.setBackgroundColor(C_CARD);
    }
    ArrayAdapter<String> spinnerAdapter(List<String> items){
        return new ArrayAdapter<String>(this,android.R.layout.simple_spinner_item,items){
            public View getView(int pos,View v,ViewGroup parent){
                TextView t=(v instanceof TextView)?(TextView)v:new TextView(MainActivity.this);
                t.setText(getItem(pos));t.setSingleLine(true);
                t.setEllipsize(android.text.TextUtils.TruncateAt.END);
                t.setLayoutParams(new AbsListView.LayoutParams(-1,dp(48)));
                styleDropdownText(t,false);return t;
            }
            public View getDropDownView(int pos,View v,ViewGroup parent){
                TextView t=(v instanceof TextView)?(TextView)v:new TextView(MainActivity.this);
                t.setText(getItem(pos));t.setSingleLine(true);
                t.setEllipsize(android.text.TextUtils.TruncateAt.END);
                t.setLayoutParams(new AbsListView.LayoutParams(-1,dp(54)));
                styleDropdownText(t,true);return t;
            }
        };
    }
    ArrayAdapter<String> spinnerAdapter(String[] items){return spinnerAdapter(Arrays.asList(items));}
    Spinner newSpinner(){
        Spinner sp=new Spinner(this);
        sp.setBackground(roundStroke(C_CARD,16,C_LINE));
        sp.setPadding(dp(6),dp(4),dp(6),dp(4));
        sp.setPopupBackgroundDrawable(roundStroke(C_CARD,18,C_LINE));
        sp.setDropDownVerticalOffset(dp(4));
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);
        p.setMargins(dp(6),dp(7),dp(6),dp(7));sp.setLayoutParams(p);
        return sp;
    }
    TextView sectionTitle(String s){
        TextView t=tv(s,19,C_TEXT,true);
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);
        p.setMargins(0,dp(22),0,dp(10));t.setLayoutParams(p);return t;}

    // أيقونات مرسومة برمجيًا
    static class IconView extends View{
        int kind,color; IconView(Context c,int kind,int color){super(c);this.kind=kind;this.color=color;}
        protected void onDraw(Canvas cv){
            float w=getWidth(),h=getHeight(),u=Math.min(w,h)/24f;
            Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
            p.setColor(color);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(2f*u);
            p.setStrokeCap(Paint.Cap.ROUND);p.setStrokeJoin(Paint.Join.ROUND);
            float cx=w/2,cy=h/2;
            if(kind==0){ // اليوم: تقويم
                cv.drawRoundRect(new RectF(cx-8*u,cy-7*u,cx+8*u,cy+8*u),2*u,2*u,p);
                cv.drawLine(cx-8*u,cy-2*u,cx+8*u,cy-2*u,p);
                cv.drawLine(cx-4*u,cy-9*u,cx-4*u,cy-5*u,p);cv.drawLine(cx+4*u,cy-9*u,cx+4*u,cy-5*u,p);
                p.setStyle(Paint.Style.FILL);cv.drawCircle(cx,cy+3*u,1.8f*u,p);
            }else if(kind==1){ // شبكة
                cv.drawRoundRect(new RectF(cx-8*u,cy-8*u,cx+8*u,cy+8*u),2*u,2*u,p);
                cv.drawLine(cx-8*u,cy-2.7f*u,cx+8*u,cy-2.7f*u,p);
                cv.drawLine(cx-8*u,cy+2.7f*u,cx+8*u,cy+2.7f*u,p);
                cv.drawLine(cx-2.7f*u,cy-8*u,cx-2.7f*u,cy+8*u,p);
                cv.drawLine(cx+2.7f*u,cy-8*u,cx+2.7f*u,cy+8*u,p);
            }else if(kind==2){ // معلمون
                cv.drawCircle(cx-3*u,cy-4*u,3.4f*u,p);
                Path path=new Path();path.moveTo(cx-9*u,cy+8*u);
                path.quadTo(cx-3*u,cy+1*u,cx+3*u,cy+8*u);cv.drawPath(path,p);
                cv.drawCircle(cx+5.5f*u,cy-3*u,2.6f*u,p);
                Path p2=new Path();p2.moveTo(cx+4*u,cy+8*u);
                p2.quadTo(cx+7*u,cy+2.5f*u,cx+10*u,cy+8*u);cv.drawPath(p2,p);
            }else if(kind==3){ // إشراف: درع
                Path path=new Path();path.moveTo(cx,cy-9*u);
                path.lineTo(cx+7*u,cy-6*u);path.lineTo(cx+7*u,cy+1*u);
                path.quadTo(cx+7*u,cy+7*u,cx,cy+9.5f*u);
                path.quadTo(cx-7*u,cy+7*u,cx-7*u,cy+1*u);
                path.lineTo(cx-7*u,cy-6*u);path.close();cv.drawPath(path,p);
                Path chk=new Path();chk.moveTo(cx-3*u,cy);chk.lineTo(cx-0.8f*u,cy+2.6f*u);
                chk.lineTo(cx+3.4f*u,cy-3*u);cv.drawPath(chk,p);
            }else if(kind==5){ // الرئيسية: منزل
                Path path=new Path();path.moveTo(cx-8*u,cy+1*u);path.lineTo(cx,cy-8*u);
                path.lineTo(cx+8*u,cy+1*u);cv.drawPath(path,p);
                cv.drawRoundRect(new RectF(cx-6*u,cy,  cx+6*u,cy+8*u),1.5f*u,1.5f*u,p);
                cv.drawRoundRect(new RectF(cx-2*u,cy+3*u,cx+2*u,cy+8*u),1*u,1*u,p);
            }else if(kind==6){ // الجدول المدرسي: كتاب وجدول
                cv.drawRoundRect(new RectF(cx-8*u,cy-8*u,cx+8*u,cy+8*u),2*u,2*u,p);
                cv.drawLine(cx-8*u,cy-3*u,cx+8*u,cy-3*u,p);
                cv.drawLine(cx,cy-3*u,cx,cy+8*u,p);
                cv.drawLine(cx-8*u,cy+2.5f*u,cx+8*u,cy+2.5f*u,p);
            }else if(kind==7){ // الطلاب: طالب وكتاب
                cv.drawCircle(cx-2*u,cy-5*u,3.2f*u,p);
                Path sp=new Path();sp.moveTo(cx-8*u,cy+7*u);
                sp.quadTo(cx-2*u,cy+0.5f*u,cx+4*u,cy+7*u);cv.drawPath(sp,p);
                Path bk=new Path();bk.moveTo(cx+3*u,cy+1*u);bk.lineTo(cx+9*u,cy-1*u);
                bk.lineTo(cx+9*u,cy+7*u);bk.lineTo(cx+3*u,cy+8.5f*u);bk.close();cv.drawPath(bk,p);
                Path chk=new Path();chk.moveTo(cx+4.6f*u,cy+3.8f*u);chk.lineTo(cx+5.8f*u,cy+5.2f*u);
                chk.lineTo(cx+7.8f*u,cy+2.2f*u);cv.drawPath(chk,p);
            }else if(kind==8){ // انضباط: نجمة
                Path st=new Path();
                for(int i=0;i<10;i++){double ang=-Math.PI/2+i*Math.PI/5;float rr=i%2==0?8.5f*u:3.8f*u;
                    float x=cx+(float)Math.cos(ang)*rr,y=cy+(float)Math.sin(ang)*rr;
                    if(i==0)st.moveTo(x,y);else st.lineTo(x,y);}
                st.close();cv.drawPath(st,p);
            }else if(kind==9){ // اختبارات: ورقة وقلم
                cv.drawRoundRect(new RectF(cx-7*u,cy-8*u,cx+5*u,cy+8*u),2*u,2*u,p);
                cv.drawLine(cx-4*u,cy-3*u,cx+2*u,cy-3*u,p);
                cv.drawLine(cx-4*u,cy+1*u,cx+2*u,cy+1*u,p);
                Path pen=new Path();pen.moveTo(cx+3*u,cy+8*u);pen.lineTo(cx+9*u,cy+2*u);
                pen.lineTo(cx+6.5f*u,cy-0.5f*u);pen.lineTo(cx+0.5f*u,cy+5.5f*u);pen.close();cv.drawPath(pen,p);
            }else{ // المزيد
                p.setStyle(Paint.Style.FILL);
                cv.drawCircle(cx-6*u,cy,1.9f*u,p);cv.drawCircle(cx,cy,1.9f*u,p);cv.drawCircle(cx+6*u,cy,1.9f*u,p);
            }
        }
    }

    protected void onCreate(Bundle b){
        super.onCreate(b);
        Lang.init(this);
        palette();
        getWindow().getDecorView().setLayoutDirection(dir());
        entries=Store.load(this);
        syncHolidayEvents();
        applyWidgetIntent(getIntent());
        if(Store.lockEnabled(this)&&!unlocked)lockScreen();else{unlocked=true;buildShell();}
        if(Build.VERSION.SDK_INT>=33) requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"},1);
        scheduleAllAsync();
        Updater.autoCheck(this,()->refreshUpdateBadge());
        AcademicCalendar.autoRefresh(this,(ok,msg)->{if(ok){syncHolidayEvents();scheduleAllAsync();showTabInPlace();}});
        ticker.postDelayed(tickRun,60000);
    }
    protected void onResume(){super.onResume();Updater.maybeResume(this);}
    /** رسم دائري متحرك للحضور */
    class DonutView extends View{
        float presentFrac,absentFrac,anim=0f;
        DonutView(float pf,float af){super(MainActivity.this);presentFrac=pf;absentFrac=af;
            android.animation.ValueAnimator va=android.animation.ValueAnimator.ofFloat(0f,1f);
            va.setDuration(900);va.setInterpolator(new android.view.animation.DecelerateInterpolator());
            va.addUpdateListener(a->{anim=(Float)a.getAnimatedValue();invalidate();});va.start();}
        protected void onDraw(Canvas cv){
            float w=getWidth(),h=getHeight(),r=Math.min(w,h)/2f-dp(10);
            RectF rect=new RectF(w/2-r,h/2-r,w/2+r,h/2+r);
            Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(dp(20));p.setStrokeCap(Paint.Cap.ROUND);
            p.setColor(dark?Color.rgb(40,50,80):Color.rgb(226,235,250));
            cv.drawArc(rect,-90,360,false,p);
            p.setColor(GREEN);cv.drawArc(rect,-90,360*presentFrac*anim,false,p);
            p.setColor(RED);cv.drawArc(rect,-90+360*presentFrac*anim,360*absentFrac*anim,false,p);
            Paint tp=new Paint(Paint.ANTI_ALIAS_FLAG);tp.setColor(C_TEXT);tp.setTextAlign(Paint.Align.CENTER);
            loadFonts();tp.setTypeface(appFontBold);tp.setTextSize(dp(20)*fontScale);
            cv.drawText(Math.round(presentFrac*100*anim)+"%",w/2,h/2+dp(7),tp);
        }
    }
    /** فتح من ويدجت: الانتقال للتبويب والجدول المناسبين */
    void applyWidgetIntent(Intent i){
        if(i==null) return;
        int t=i.getIntExtra("widgetTab",-1);
        if(t>=0&&t<=7){tab=t==5?7:t;schoolSub=0;} // توافق: 5 قديمًا = الإعدادات
        String g=i.getStringExtra("widgetGrid");
        if(g!=null&&!g.isEmpty()) gridSelected=g;
        String sc=i.getStringExtra("widgetStudentClass");
        if(sc!=null&&!sc.isEmpty()){stuClass=sc;stuDate="";stuSubject="";}
        String sn=i.getStringExtra("widgetStudentName");
        if(sn!=null) stuFocus=sn;
        String ac=i.getStringExtra("attendanceClass");
        if(ac!=null&&!ac.isEmpty()){
            tab=4;stuSection=0;stuClass=ac;
            String ad=i.getStringExtra("attendanceDate");
            stuDate=(ad!=null&&ad.matches("\\d{4}-\\d{2}-\\d{2}"))?ad:todayStr();
            String asub=i.getStringExtra("attendanceSubject");
            if(asub!=null)stuSubject=asub;
            stuAttWeek=Store.weekOfDate(this,stuDate);Store.setAttWeek(this,stuAttWeek);
            Calendar pc=Store.parseDate(stuDate);
            stuAttDay=pc==null?0:Math.max(0,Math.min(4,pc.get(Calendar.DAY_OF_WEEK)-1));
            Store.WeekInfo wi=Store.weekInfo(this,stuAttWeek);
            if(wi!=null){stuTerm=wi.term;stuTermInit=true;}
            stuFocus="";stuSearch="";
        }
    }
    protected void onNewIntent(Intent i){
        super.onNewIntent(i);setIntent(i);
        entries=Store.load(this);
        applyWidgetIntent(i);
        if(unlocked) rebuildInPlace();
    }
    protected void onDestroy(){ticker.removeCallbacks(tickRun);super.onDestroy();}
    protected void onStop(){stoppedAt=System.currentTimeMillis();super.onStop();}
    protected void onStart(){super.onStart();
        if(Store.lockEnabled(this)&&unlocked&&stoppedAt>0
           &&System.currentTimeMillis()-stoppedAt>60000){unlocked=false;lockScreen();}}
    int accent(){ return tab==3?ORANGE:tab==1?TEAL:tab==2||tab==6?BLUE:tab==4?GREEN:tab==5||tab==7?PURPLE:NAVY; }
    boolean isStudentTab(){return tab>=4&&tab<=6;}
    GradientDrawable grad(int a,int b){return gradR(a,b,24);}
    GradientDrawable gradR(int a,int b,int r){
        GradientDrawable g=new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{a,b});
        g.setCornerRadius(dp(r));return g;}
    int lighten(int c,float f){return Color.rgb(
        (int)(Color.red(c)+(255-Color.red(c))*f),
        (int)(Color.green(c)+(255-Color.green(c))*f),
        (int)(Color.blue(c)+(255-Color.blue(c))*f));}
    /** تحديث شارة التحديث في مكانها دون إعادة بناء */
    void refreshUpdateBadge(){
        boolean avail=Updater.updateAvailable(this);
        if(updateBadge!=null)updateBadge.setVisibility(avail?View.VISIBLE:View.GONE);
        if(updateBtn!=null)updateBtn.setText(tr(avail?"🔄 تحديث التطبيق 🔴":"🔄 تحديث التطبيق"));
    }
    void buildShell(){
        Lang.init(this);
        palette();
        getWindow().getDecorView().setLayoutDirection(dir());
        FrameLayout frame=new FrameLayout(this);frame.setLayoutDirection(dir());
        LinearLayout root=col();root.setLayoutDirection(dir());rootView=root;
        root.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
            dark?new int[]{C_BG,Color.rgb(16,12,38),darken(themePrimary(),0.72f)}
                :new int[]{C_BG,Color.rgb(238,242,255),lighten(themeSecondary(),0.75f)}));
        // الشريط العلوي المتدرج حسب القسم
        int[] hc = tab==3? new int[]{Color.rgb(154,52,18),ORANGE,GOLD}
                 : tab==1? new int[]{Color.rgb(8,74,110),TEAL,CYAN}
                 : tab==2? new int[]{Color.rgb(30,27,150),BLUE,CYAN}
                 : tab==4? new int[]{Color.rgb(6,78,59),GREEN,CYAN}
                 : tab==5? new int[]{Color.rgb(76,29,149),PURPLE,PINK}
                 : tab==6? new int[]{Color.rgb(30,64,175),BLUE,CYAN}
                 : tab==7? new int[]{Color.rgb(76,29,149),PURPLE,PINK}
                 :         new int[]{NAVY,darken(themePrimary(),0.28f),darken(themeSecondary(),0.38f)};
        LinearLayout header=rowL();headerView=header;
        GradientDrawable headerBg=new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,hc);
        headerBg.setCornerRadii(new float[]{0,0,0,0,dp(30),dp(30),dp(30),dp(30)});
        header.setBackground(headerBg);
        header.setPadding(dp(isTablet()?24:12),dp(8),dp(isTablet()?24:12),dp(8));header.setElevation(dp(6));
        // بلا أيقونة جدول بجانب العنوان (طلب Sky): العنوان وحده في سطر واحد
        LinearLayout titles=col();
        TextView headerTitle=tv("جدول المدرسة",isTablet()?25:22,Color.WHITE,true);
        headerTitle.setSingleLine(true);
        titles.addView(headerTitle);
        headerSub=tv("",13,Color.argb(235,255,255,255),false);
        headerSub.setMaxLines(1);headerSub.setSingleLine(true);headerSub.setEllipsize(android.text.TextUtils.TruncateAt.END);
        titles.addView(headerSub);
        header.addView(titles,new LinearLayout.LayoutParams(0,-2,1));
        // زر إجراءات القسم المدمج في الشريط العلوي (حضور/انضباط/اختبارات فقط):
        // بديل صغير عن الشريط السفلي الكبير، يفتح قائمة بكل إجراءات القسم
        stuActionsBtn=new Button(this);
        stuActionsBtn.setText("⚡");stuActionsBtn.setTextColor(Color.WHITE);stuActionsBtn.setTextSize(15);
        stuActionsBtn.setTypeface(null,Typeface.BOLD);
        stuActionsBtn.setBackground(round(Color.argb(60,255,255,255),14));stuActionsBtn.setAllCaps(false);
        stuActionsBtn.setPadding(0,0,0,0);
        stuActionsBtn.setContentDescription(tr("إجراءات القسم"));
        LinearLayout.LayoutParams abp=new LinearLayout.LayoutParams(dp(36),dp(34));
        abp.setMarginEnd(dp(6));stuActionsBtn.setLayoutParams(abp);
        stuActionsBtn.setVisibility(View.GONE);
        stuActionsBtn.setOnClickListener(v->{haptic(v);
            if(stuActionBtns!=null&&stuActionBtns.length>0)stuMoreDialog(stuActionLabel,stuActionBtns,0);});
        header.addView(stuActionsBtn);
        // زر بحث شامل أيقوني في الشريط العلوي يفتح البحث دون أخذ مساحة من الرئيسية
        Button searchBtn=new Button(this);
        searchBtn.setText("🔍");searchBtn.setTextColor(Color.WHITE);searchBtn.setTextSize(14);
        searchBtn.setBackground(round(Color.argb(60,255,255,255),14));searchBtn.setAllCaps(false);
        searchBtn.setPadding(0,0,0,0);
        searchBtn.setContentDescription(tr("🔎 بحث شامل"));
        LinearLayout.LayoutParams sbp=new LinearLayout.LayoutParams(dp(36),dp(34));
        sbp.setMarginEnd(dp(6));searchBtn.setLayoutParams(sbp);
        searchBtn.setOnClickListener(v->{haptic(v);globalSearchDialog();});
        header.addView(searchBtn);
        // زرا اللغة والمظهر جنبًا إلى جنب: «ع» للعربية و«E» للإنجليزية (الحالية)، وشمس/هلال للمظهر
        Button langBtn=new Button(this);
        langBtn.setText(Lang.en?"E":"ع");langBtn.setTextColor(Color.WHITE);langBtn.setTextSize(14);
        langBtn.setTypeface(null,Typeface.BOLD);
        langBtn.setBackground(round(Color.argb(60,255,255,255),14));langBtn.setAllCaps(false);
        langBtn.setPadding(0,0,0,0);
        langBtn.setContentDescription(Lang.en?"Language: English":"اللغة: العربية");
        LinearLayout.LayoutParams lbp=new LinearLayout.LayoutParams(dp(36),dp(34));
        lbp.setMarginEnd(dp(6));langBtn.setLayoutParams(lbp);
        langBtn.setOnClickListener(v->{Lang.set(this,!Lang.en);rebuildInPlace();});
        header.addView(langBtn);
        Button theme=new Button(this);
        theme.setText(dark?"☀":"☾");theme.setTextColor(Color.WHITE);theme.setTextSize(16);
        theme.setTypeface(null,Typeface.BOLD);
        theme.setBackground(round(Color.argb(60,255,255,255),14));theme.setAllCaps(false);
        theme.setPadding(0,0,0,0);
        theme.setContentDescription(dark?tr("الوضع النهاري"):tr("الوضع الليلي"));
        theme.setLayoutParams(new LinearLayout.LayoutParams(dp(36),dp(34)));
        theme.setOnClickListener(v->{Store.setDark(this,!dark);rebuildInPlace();scheduleWidgetUpdate();NextLessonWidget.updateAll(this);});
        header.addView(theme);
        root.addView(header);
        // شريط «اليوم» ثابت أعلى الرئيسية: الأسبوع الحالي وحصتك القادمة وإشراف اليوم
        todayBar=rowL();todayBar.setLayoutDirection(dir());
        todayBar.setBackground(roundStroke(dark?Color.rgb(10,38,44):Color.rgb(236,253,245),0,TEAL));
        todayBar.setPadding(dp(16),dp(9),dp(16),dp(9));todayBar.setElevation(dp(4));
        todayBarText=tvRaw("",14,C_TEXT,true);todayBarText.setSingleLine(false);
        todayBar.addView(todayBarText,new LinearLayout.LayoutParams(0,-2,1));
        todayBar.setContentDescription(tr("شريط اليوم: الأسبوع الحالي وحصتك القادمة وإشراف اليوم"));
        todayBar.setOnClickListener(v->{haptic(v);switchTab(4);});
        todayBar.setVisibility(tab==0?View.VISIBLE:View.GONE);
        root.addView(todayBar);
        content=new FrameLayout(this);
        root.addView(content,new LinearLayout.LayoutParams(-1,0,1));
        // التنقل السفلي: قائمتان منفصلتان بوضوح
        navBar=rowL();navBar.setElevation(dp(16));
        navBar.setBackground(new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
            dark?new int[]{Color.rgb(18,24,46),Color.rgb(28,18,54),Color.rgb(8,38,44)}
                :new int[]{Color.WHITE,Color.rgb(238,242,255),Color.rgb(224,252,246)}));
        navBar.setPadding(dp(12),dp(10),dp(12),dp(12));
        GradientDrawable navBg=(GradientDrawable)navBar.getBackground();navBg.setCornerRadius(dp(30));
        navBg.setStroke(dp(1),C_LINE);
        LinearLayout.LayoutParams navLp=new LinearLayout.LayoutParams(-1,-2);
        navLp.setMargins(dp(14),dp(6),dp(14),dp(14));navBar.setLayoutParams(navLp);
        String[] labels={"الرئيسية","جداول الطلاب","جداول المعلمين","الإشراف","الحضور والغياب","تقارير الانضباط","اختبارات الطلاب","المزيد"};
        int[] kinds={5,6,2,3,7,8,9,4};
        int[] accents={NAVY,TEAL,BLUE,ORANGE,GREEN,PURPLE,BLUE,PURPLE};
        navItems.clear();navIcons.clear();
        for(int i=0;i<8;i++){
            final int idx=i;
            LinearLayout item=col();item.setGravity(Gravity.CENTER);navItems.add(item);
            item.setPadding(dp(4),dp(8),dp(4),dp(8));
            boolean sel=tab==i;
            if(sel){item.setBackground(gradR(darken(themePrimary(),0.22f),darken(themeSecondary(),0.38f),22));
                if(!noPageAnim){item.setScaleX(0.9f);item.setScaleY(0.9f);
                item.animate().scaleX(1f).scaleY(1f).setDuration(220).start();}}
            IconView icon=new IconView(this,kinds[i],sel?Color.WHITE:C_MUTED);navIcons.add(icon);
            if(i==7){
                FrameLayout wrap=new FrameLayout(this);
                wrap.addView(icon,new FrameLayout.LayoutParams(iconDp(32,38),iconDp(32,38)));
                TextView dot=new TextView(this);dot.setText("●");dot.setTextColor(RED);
                dot.setTextSize(13);dot.setGravity(Gravity.CENTER);
                dot.setContentDescription(tr("يتوفر تحديث جديد"));
                FrameLayout.LayoutParams dlp=new FrameLayout.LayoutParams(dp(16),dp(16));
                dlp.gravity=Gravity.TOP|Gravity.END;wrap.addView(dot,dlp);
                updateBadge=dot;dot.setVisibility(Updater.updateAvailable(this)?View.VISIBLE:View.GONE);
                item.addView(wrap,new LinearLayout.LayoutParams(iconDp(33,40),iconDp(27,34)));
            }else item.addView(icon,new LinearLayout.LayoutParams(iconDp(27,34),iconDp(27,34)));
            // الرئيسية (i==0): أيقونة فقط بلا تسمية تحتها (طلب Sky) — باقي التبويبات تحتفظ بتسميتها عند الاختيار
            if(sel&&i!=0){TextView navLab=tv(labels[i],10,Color.WHITE,true);navLab.setSingleLine(true);
                navLab.setGravity(Gravity.CENTER);item.addView(navLab);}
            item.setContentDescription(tr(labels[i]));
            item.setOnClickListener(v->{haptic(v);switchTab(idx);});
            LinearLayout.LayoutParams nip=new LinearLayout.LayoutParams(0,-2,1);
            nip.setMargins(dp(3),0,dp(3),0);navBar.addView(item,nip);
        }
        root.addView(navBar);
        frame.addView(root);
        setContentView(frame);
        updateHeaderSub();
        showTab();
    }
    /** نص شريط اليوم الثابت: الأسبوع الحالي + الحصة الحالية/القادمة + إشراف اليوم */
    void updateTodayBar(){
        if(todayBarText==null)return;
        StringBuilder sb=new StringBuilder("📌 ");
        if(!Store.academicReady(this))sb.append(tr("أيام الدراسة المحسوبة: 0 — حدّث التقويم الأكاديمي من الإعدادات"));
        else{
            Store.WeekInfo cur=Store.currentWeek(this);
            if(cur!=null)sb.append(tr("الأسبوع ")).append(cur.num).append("/").append(Store.totalWeeks(this))
                .append(" • ").append(termLabel(cur.term));
            else sb.append(weekStatusText());
        }
        int ti=todayIndex();String me=Store.myTeacher(this);
        Calendar nowC=Calendar.getInstance();
        int nowMin=nowC.get(Calendar.HOUR_OF_DAY)*60+nowC.get(Calendar.MINUTE);
        Store.Entry next=null;
        if(ti>=0)for(Store.Entry e:entries){
            if(e.day!=ti||e.end<=nowMin)continue;
            if(!me.isEmpty()&&!me.equalsIgnoreCase(e.teacher.trim()))continue;
            if(next==null||e.start<next.start)next=e;}
        sb.append("  •  ");
        if(next!=null)sb.append(tr(next.start<=nowMin?"● حصتك الآن: ":"⏳ حصتك القادمة: "))
            .append(subjectName(next.subject)).append(" ").append(next.classes)
            .append(" ").append(Store.fmt(next.start));
        else sb.append(tr("لا حصص قادمة اليوم"));
        String td=todayStr();String duty="";
        for(Store.Duty d:Store.loadDuties(this))if(d.date.equals(td)){
            duty=(duty.isEmpty()?"":"، ")+tr(d.type==null||d.type.isEmpty()?"بوابة":d.type)+": "+d.teacher;}
        sb.append("  •  🛡️ ").append(duty.isEmpty()?tr("لا إشراف اليوم"):duty);
        todayBarText.setText(sb.toString());
    }
    void updateHeaderSub(){
        updateTodayBar();
        if(headerSub==null)return;
        String[] tabNames={"لوحة اليوم في لمحة","جداول الفصول والطلاب","جداول المعلمين","إشراف بوابة المدرسة","حضور وغياب الطلاب","تقارير انضباط الصف وملاحظات المعلم","اختبارات الطلاب ودرجاتهم","الإعدادات وأسماء الطلاب"};
        long now=System.currentTimeMillis();
        if(cachedDutyCount<0||now-cachedDutyAt>3000){cachedDutyCount=Store.loadDuties(this).size();cachedDutyAt=now;}
        headerSub.setText(tr(tabNames[tab]));
    }
    ScrollView page(){
        soundBtnRows.clear();themeCells.clear();themeCellLabels.clear();
        accentTexts.clear();accentGhostBtns.clear();iconCellImgs.clear();iconCellLabels.clear();
        ScrollView sv=new ScrollView(this);curScroll=sv;
        LinearLayout body=col();int pad=isTablet()?36:16;body.setPadding(dp(pad),dp(12),dp(pad),dp(28));pageBody=body;
        sv.addView(body);sv.setTag(body);
        content.removeAllViews();content.addView(sv);
        if(!noPageAnim&&!isStudentTab()){body.setAlpha(0f);body.setTranslationY(dp(18));
        body.animate().alpha(1f).translationY(0).setDuration(320)
            .setInterpolator(new android.view.animation.DecelerateInterpolator()).start();}
        return sv;
    }
    LinearLayout bodyOf(ScrollView sv){return (LinearLayout)sv.getTag();}
    void showTab(){
        if(tab==0)showHome();
        else if(tab==1)showSchool(false);
        else if(tab==2)showSchool(true);
        else if(tab==3)showDutyTab();
        else if(isStudentTab())showStudentsTab(tab-4);
        else {try{showMore();}catch(Exception e){android.util.Log.e("Schedule","settings failed",e);settingsFallback();}}
        updateHeaderSub();
    }
    /** صفحة إعدادات احتياطية بسيطة: لا إغلاق تلقائي أبدًا عند فتح الإعدادات */
    void settingsFallback(){
        try{
            LinearLayout body=bodyOf(page());
            body.addView(sectionTitle("⚙️ الإعدادات"));
            LinearLayout c=card();
            c.addView(tv("تعذّر فتح الإعدادات كاملة هذه المرة، لكن التطبيق وبياناتك بخير. اضغط إعادة المحاولة، وإن تكرر الأمر حدّث التطبيق لآخر إصدار.",15,C_TEXT,false));
            Button retry=primaryBtn("🔄 إعادة محاولة فتح الإعدادات",PURPLE);
            retry.setLayoutParams(fullW(54));retry.setSingleLine(false);
            retry.setOnClickListener(v->{settingsQuery="";showTabInPlace();});
            c.addView(retry);
            Button home=ghostBtn("🏠 العودة إلى الرئيسية",TEAL);
            home.setLayoutParams(fullW(50));home.setSingleLine(false);
            home.setOnClickListener(v->switchTab(0));
            c.addView(home);body.addView(c);
        }catch(Exception ignored){}
    }
    // ===== تبويبا جداول الطلاب وجداول المعلمين =====
    void showSchool(boolean teachers){
        LinearLayout body=bodyOf(page());
        int ac=teachers?BLUE:TEAL;
        LinearLayout hero=col();hero.setBackground(grad(teachers?Color.rgb(30,64,175):Color.rgb(8,74,110),ac));
        hero.setElevation(dp(6));hero.setPadding(dp(20),dp(18),dp(20),dp(18));
        LinearLayout.LayoutParams hp=new LinearLayout.LayoutParams(-1,-2);
        hp.setMargins(0,dp(8),0,dp(12));hero.setLayoutParams(hp);
        hero.addView(tv(teachers?"جداول المعلمين":"جداول الطلاب",24,Color.WHITE,true));
        hero.addView(tv(teachers?"اختر معلمًا لعرض جدوله الأسبوعي كاملًا وتصديره":"اختر فصلًا لعرض جدول الطلاب الأسبوعي كاملًا وتصديره",14,Color.argb(235,255,255,255),false));
        body.addView(hero);
        LinearLayout seg=rowL();
        seg.setBackground(roundStroke(C_CARD,18,C_LINE));seg.setPadding(dp(5),dp(5),dp(5),dp(5));
        String[] subs={teachers?"شبكة المعلمين":"شبكة الفصول",teachers?"قائمة المعلمين":"قائمة الفصول","📅 يوم واحد"};
        for(int i=0;i<3;i++){
            final int idx=i;
            Button b=new Button(this);b.setText(tr(subs[i]));b.setAllCaps(false);b.setTextSize(13);b.setSingleLine(false);
            b.setTypeface(null,Typeface.BOLD);
            boolean sel=schoolSub==i;
            b.setTextColor(sel?Color.WHITE:C_MUTED);
            b.setBackground(sel?round(ac,14):round(Color.TRANSPARENT,14));
            b.setLayoutParams(new LinearLayout.LayoutParams(0,dp(46),1));
            b.setOnClickListener(v->{if(schoolSub!=idx){schoolSub=idx;showTabInPlace();}});
            seg.addView(b);
        }
        body.addView(seg);
        LinearLayout qa=rowL();
        Button scan=primaryBtn(teachers?"إدخال جدول معلم":"إدخال جدول طلاب",PURPLE);
        Button add=primaryBtn("＋ إضافة حصة",ac);
        scan.setOnClickListener(v->scanChooser(teachers?"teachers":"students"));
        add.setOnClickListener(v->editDialog(null));
        qa.addView(scan);qa.addView(add);body.addView(qa);
        if(teachers){body.addView(shareMySection());}
        body.addView(conflictCard());
        if(schoolSub==0)showGridTab(teachers);
        else if(schoolSub==2)showDayTab(teachers);
        else showPeople(teachers);
    }
    LinearLayout bigSectionCard(String title,String desc,int a,int b,int kind,Runnable go){
        LinearLayout c=col();c.setBackground(grad(a,b));c.setElevation(dp(6));
        c.setPadding(dp(20),dp(20),dp(20),dp(20));
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);
        p.setMargins(0,dp(9),0,dp(9));c.setLayoutParams(p);
        LinearLayout r=rowL();
        LinearLayout ic=new LinearLayout(this);ic.setGravity(Gravity.CENTER);
        ic.setBackground(round(Color.argb(60,255,255,255),18));
        ic.addView(new IconView(this,kind,Color.WHITE),new LinearLayout.LayoutParams(iconDp(27,31),iconDp(27,31)));
        r.addView(ic,new LinearLayout.LayoutParams(iconDp(48,54),iconDp(48,54)));
        LinearLayout texts=col();texts.setPaddingRelative(dp(14),0,0,0);
        texts.addView(tv(title,22,Color.WHITE,true));
        texts.addView(tv(desc,14,Color.argb(230,255,255,255),false));
        r.addView(texts,new LinearLayout.LayoutParams(0,-2,1));
        r.addView(tv("‹",30,Color.WHITE,true));
        c.addView(r);
        c.setOnClickListener(v->go.run());
        return c;
    }
    String hijriDateStr(){
        try{
            android.icu.util.IslamicCalendar ic=new android.icu.util.IslamicCalendar();
            ic.setTime(new Date());
            String[] monthsAr={"محرم","صفر","ربيع الأول","ربيع الآخر","جمادى الأولى","جمادى الآخرة","رجب","شعبان","رمضان","شوال","ذو القعدة","ذو الحجة"};
            String[] monthsEn={"Muharram","Safar","Rabi' al-awwal","Rabi' al-thani","Jumada al-awwal","Jumada al-thani","Rajab","Sha'ban","Ramadan","Shawwal","Dhu al-Qa'dah","Dhu al-Hijjah"};
            int d=ic.get(android.icu.util.IslamicCalendar.DAY_OF_MONTH);
            int m=ic.get(android.icu.util.IslamicCalendar.MONTH);
            int y=ic.get(android.icu.util.IslamicCalendar.YEAR);
            return d+" "+(Lang.en?monthsEn[m]:monthsAr[m])+" "+y+(Lang.en?" AH":"هـ");
        }catch(Exception e){return "";}
    }
    int stuBuildToken=0;
    /** بناء بطاقات الطلاب على دفعات صغيرة بين الإطارات حتى لا يتجمد التبويب عند الفتح */
    void buildStuCardsChunked(int total,java.util.function.IntConsumer buildOne,Runnable done){
        final int token=++stuBuildToken;
        final int[] next={0};
        Runnable[] step=new Runnable[1];
        step[0]=()->{
            if(token!=stuBuildToken)return;
            int end=Math.min(total,next[0]+(next[0]==0?14:10));
            while(next[0]<end)buildOne.accept(next[0]++);
            if(next[0]<total)ticker.postDelayed(step[0],16);
            else if(done!=null)done.run();
        };
        step[0].run();
    }
    /** إخفاء زر إجراءات القسم العلوي وإلغاء إجراءاته المسجلة */
    void hideStuActionBar(){
        stuBuildToken++;
        stuActionBtns=null;stuActionLabel="";stuStickyText=null;
        if(stuActionsBtn!=null)stuActionsBtn.setVisibility(View.GONE);
    }
    /** تسجيل إجراءات القسم الحالي لزر ⚡ المدمج في الشريط العلوي — بلا أي شريط سفلي */
    void setStuActionBar(String label,Button[] btns){
        stuActionLabel=label;stuActionBtns=btns;
        if(stuActionsBtn!=null)stuActionsBtn.setVisibility(
            btns!=null&&btns.length>0?View.VISIBLE:View.GONE);
    }
    /** قائمة إجراءات القسم من زر ⚡ العلوي: كل الإجراءات كبيرة وواضحة دون شريط سفلي */
    void stuMoreDialog(String label,Button[] btns,int from){
        LinearLayout box=col();box.setLayoutDirection(dir());box.setPadding(dp(6),dp(4),dp(6),dp(4));
        box.addView(tvRaw(label,14,C_MUTED,true));
        AlertDialog[] holder=new AlertDialog[1];
        for(int i=from;i<btns.length;i++){
            Button src=btns[i];
            String txt=src.getText()==null?"":src.getText().toString().trim();
            int col=src.getTag() instanceof Integer?(Integer)src.getTag():TEAL;
            Button b=ghostBtn(txt,col);
            b.setSingleLine(false);b.setEllipsize(null);b.setTextSize(16*fontScale);
            b.setGravity(Gravity.CENTER_VERTICAL|Gravity.START);
            b.setPadding(dp(18),dp(8),dp(18),dp(8));
            LinearLayout.LayoutParams bp=new LinearLayout.LayoutParams(-1,dp(64));
            bp.setMargins(dp(2),dp(6),dp(2),dp(6));b.setLayoutParams(bp);
            b.setOnClickListener(v->{haptic(v);if(holder[0]!=null)holder[0].dismiss();src.performClick();});
            box.addView(b);
        }
        holder[0]=dlgBuilder().setTitle(tr("⚡ إجراءات القسم")).setView(box)
            .setNegativeButton(tr("إغلاق"),null).create();
        holder[0].show();
    }
    Button stuBarBtn(String label,int color,Runnable go){
        Button b=ghostBtn(label,color);b.setTag(color);
        b.setOnClickListener(v->{haptic(v);go.run();});
        return b;
    }
    /** زر بحث الشريط اللاصق: يمرّر لأعلى القسم ويركّز حقل بحث الطالب في مكانه */
    void focusStuSearch(){
        if(curScroll!=null)curScroll.smoothScrollTo(0,0);
        if(stuSearchInput!=null){
            stuSearchInput.requestFocus();
            stuSearchInput.postDelayed(()->{
                try{android.view.inputmethod.InputMethodManager imm=
                    (android.view.inputmethod.InputMethodManager)getSystemService(INPUT_METHOD_SERVICE);
                    if(imm!=null)imm.showSoftInput(stuSearchInput,0);}catch(Exception ignored){}
            },250);}
    }
    /** البحث الشامل من أيقونة الشريط العلوي: نفس بحث الرئيسية السابق داخل نافذة */
    void globalSearchDialog(){
        LinearLayout box=col();box.setLayoutDirection(dir());
        box.setPadding(dp(8),dp(4),dp(8),dp(4));
        box.addView(quickSearchCard());
        ScrollView sv=new ScrollView(this);sv.addView(box);
        searchDialog=dlgBuilder().setTitle(tr("🔎 بحث شامل")).setView(sv)
            .setNegativeButton(tr("إغلاق"),null).create();
        searchDialog.setOnDismissListener(d->searchDialog=null);
        searchDialog.show();
        if(globalSearchInput!=null){
            globalSearchInput.requestFocus();
            if(searchDialog.getWindow()!=null)
                searchDialog.getWindow().setSoftInputMode(
                    android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE);}
    }
    /** بطاقة اليوم فقط: إشراف اليوم وفعاليات اليوم وحصص احتياطي اليوم */
    LinearLayout todayDutyEventsCard(){
        LinearLayout c=card();
        String today=todayStr();
        c.addView(tv("🛡️ إشراف وفعاليات اليوم",16,C_TEXT,true));
        boolean any=false;
        for(Store.Duty d:Store.loadDuties(this))if(d.date.equals(today)){any=true;
            c.addView(tvRaw(tr(d.type==null||d.type.isEmpty()?"بوابة":d.type)+": "+d.teacher
                +"  •  "+Store.fmt(d.start)+"–"+Store.fmt(d.end),14,C_TEXT,false));}
        org.json.JSONArray evs=Store.jsonArray(this,"events");
        for(int i=0;i<evs.length();i++){org.json.JSONObject o=evs.optJSONObject(i);if(o==null)continue;
            String st=o.optString("date"),en=o.optString("endDate",st);
            if(st.compareTo(today)<=0&&en.compareTo(today)>=0){any=true;
                c.addView(tvRaw("🗓️ "+tr(o.optString("kind"))+" — "+o.optString("title"),14,C_TEXT,false));}}
        for(Store.Cover v:Store.loadCovers(this))if(v.date.equals(today)){any=true;
            c.addView(tvRaw("🔄 "+tr(v.kind)+" — "+subjectName(v.subject)+" — "+v.classes
                +"  •  "+Store.fmt(v.start)+"–"+Store.fmt(v.end),14,C_TEXT,false));}
        if(!any)c.addView(tv("لا إشراف ولا فعاليات ولا احتياطي اليوم",13,C_MUTED,false));
        return c;
    }
    void showHome(){
        LinearLayout body=bodyOf(page());
        int ti=todayIndex();
        String me=Store.myTeacher(this);
        String dayName=new java.text.SimpleDateFormat("EEEE",Lang.locale()).format(new Date());
        String greg=new java.text.SimpleDateFormat("d MMMM yyyy",Lang.locale()).format(new Date());
        // 1) اليوم والتاريخ والمعلم المستخدم
        LinearLayout hero=col();hero.setBackground(grad(NAVY,Color.rgb(14,116,144)));
        hero.setElevation(dp(6));hero.setPadding(dp(20),dp(20),dp(20),dp(20));
        LinearLayout.LayoutParams hp=new LinearLayout.LayoutParams(-1,-2);
        hp.setMargins(0,dp(8),0,dp(12));hero.setLayoutParams(hp);
        hero.addView(tvRaw(dayName,28,Color.WHITE,true));
        hero.addView(tvRaw("📅 "+greg+" "+(Lang.en?"(Gregorian)":"ميلادي"),16,Color.argb(235,255,255,255),true));
        String hijri=hijriDateStr();
        if(!hijri.isEmpty())hero.addView(tvRaw("🌙 "+hijri+" "+(Lang.en?"(Hijri)":"هجري"),16,Color.argb(235,255,255,255),true));
        hero.addView(tvRaw(me.isEmpty()?tr("👨‍🏫 لم تختر اسمك بعد — اختره من «من أنا؟» في الإعدادات لعرض حصصك ومادتك واختباراتك"):"👨‍🏫 "+me,16,Color.WHITE,true));
        // الرئيسية لليوم فقط: عدّاد ومواد اليوم دون إحصائيات عامة
        int todayCount=0;Set<String> mySubjects=new LinkedHashSet<>();
        for(Store.Entry e:entries){
            if(e.day==ti&&(me.isEmpty()||me.equalsIgnoreCase(e.teacher.trim()))){
                todayCount++;mySubjects.add(subjectName(e.subject));}
        }
        if(!mySubjects.isEmpty()){
            StringBuilder subj=new StringBuilder();
            for(String x:mySubjects){if(subj.length()>0)subj.append("  •  ");subj.append(x);}
            hero.addView(tvRaw(tr("📚 مواد اليوم: ")+subj.toString(),16,Color.WHITE,true));
        }
        // اختبار اليوم فقط في الواجهة؛ القادم داخل قسم التقويم المطوي أسفل الصفحة
        String todayStr2=todayStr();
        org.json.JSONArray evs=Store.jsonArray(this,"events");
        for(int i=0;i<evs.length();i++){org.json.JSONObject o=evs.optJSONObject(i);if(o==null)continue;
            if("اختبار".equals(o.optString("kind"))&&o.optString("date").equals(todayStr2))
                hero.addView(tvRaw(tr("📝 اختبار اليوم: ")+o.optString("title"),15,Color.argb(235,255,255,255),true));}
        hero.addView(tv(todayCount+" حصة اليوم",15,Color.WHITE,true));
        hero.addView(tvRaw(weekStatusText(),15,Color.WHITE,true));
        body.addView(hero);
        LinearLayout examDay=examDayCard();if(examDay!=null)body.addView(examDay);
        // البحث الشامل صار أيقونة 🔍 في الشريط العلوي
        // 2) أقسام البرنامج
        body.addView(sectionTitle("أقسام التطبيق"));
        body.addView(bigSectionCard("جداول الطلاب","جداول الفصول الأسبوعية والمسح والتصدير",
            Color.rgb(8,74,110),TEAL,6,()->{schoolSub=0;switchTab(1);}));
        body.addView(bigSectionCard("جداول المعلمين","جداول المعلمين الأسبوعية والمسح والتصدير",
            Color.rgb(30,64,175),BLUE,2,()->{schoolSub=0;switchTab(2);}));
        Store.Duty td=null;for(Store.Duty d:Store.loadDuties(this))if(d.date.equals(todayStr2))td=d;
        body.addView(bigSectionCard("جدول الإشراف",
            td!=null?("مشرف اليوم: "+td.teacher+"  •  صباحًا 6:15–7:00 وانصراف من 12:15"):"إشراف بوابة المدرسة والتنبيهات اليومية",
            Color.rgb(154,52,18),ORANGE,3,()->{switchTab(3);}));
        body.addView(bigSectionCard("الحضور والغياب","تسجيل حضور الطلاب ✓ والغياب × وتقرير الأسبوع لفصل كامل",
            Color.rgb(6,78,59),GREEN,7,()->{switchTab(4);}));
        body.addView(bigSectionCard("تقارير الانضباط","السلوك والمشاركة والواجب وملاحظات المعلم وتقرير فصل كامل",
            Color.rgb(76,29,149),PURPLE,8,()->{switchTab(5);}));
        body.addView(bigSectionCard("اختبارات الطلاب","درجات الكويز والاختبار النهائي وتقرير درجات فصل كامل",
            Color.rgb(30,64,175),BLUE,9,()->{switchTab(6);}));
        // 3) الباقي: حصص المعلم اليوم، الاحتياطي، التقويم — كل ميزة مرة واحدة
        if(ti>=0&&!me.isEmpty()){
            List<Store.Entry> todays=new ArrayList<>();
            for(Store.Entry e:entries)if(e.day==ti&&me.equalsIgnoreCase(e.teacher.trim()))todays.add(e);
            Collections.sort(todays,(x,y)->x.start-y.start);
            body.addView(sectionTitle("حصصي اليوم ("+todays.size()+")"));
            body.addView(nowNextCard(ti));
            if(todays.isEmpty())body.addView(emptyState("لا حصص لك اليوم","لا حصص مسجلة باسمك لهذا اليوم"));
            for(Store.Entry e:todays)body.addView(lessonCard(e,false));
        }else if(me.isEmpty()){
            LinearLayout c=card();
            c.addView(tv("اختر اسمك لعرض حصصك اليومية هنا",16,C_TEXT,true));
            Button pick=primaryBtn("🙋 من أنا؟ — اختر اسمك من الإعدادات",PURPLE);
            pick.setLayoutParams(fullW(52));
            pick.setOnClickListener(v->{switchTab(7);});
            c.addView(pick);body.addView(c);
        }else{
            body.addView(emptyState("اليوم عطلة أسبوعية","استمتع بيومك، وجدول الأسبوع في تبويبي الطلاب والمعلمين"));
        }
        body.addView(todayDutyEventsCard());
        // ما ليس لليوم (احتياطي قادم + تقويم قادم) مطوي خلف قسم واحد يُفتح في مكانه
        final LinearLayout moreBox=col();moreBox.setVisibility(View.GONE);
        moreBox.addView(coversSection(false));
        moreBox.addView(eventsSection());
        Button moreBtn=ghostBtn("📅 القادم: الاحتياطي والتقويم ▾",PURPLE);
        moreBtn.setLayoutParams(fullW(52));moreBtn.setSingleLine(false);
        moreBtn.setOnClickListener(v->{haptic(v);
            boolean open=moreBox.getVisibility()!=View.VISIBLE;
            moreBox.setVisibility(open?View.VISIBLE:View.GONE);
            moreBtn.setText(tr(open?"📅 القادم: الاحتياطي والتقويم ▴":"📅 القادم: الاحتياطي والتقويم ▾"));});
        body.addView(moreBtn);
        body.addView(moreBox);
    }
    LinearLayout emptyState(String title,String desc){
        LinearLayout c=card();c.setGravity(Gravity.CENTER);
        LinearLayout ic=new LinearLayout(this);ic.setGravity(Gravity.CENTER);
        ic.setBackground(round(Color.argb(dark?70:30,13,148,136),30));
        ic.addView(new IconView(this,0,TEAL),new LinearLayout.LayoutParams(iconDp(28,32),iconDp(28,32)));
        LinearLayout.LayoutParams ip=new LinearLayout.LayoutParams(iconDp(54,60),iconDp(54,60));
        ip.gravity=Gravity.CENTER_HORIZONTAL;ip.setMargins(0,dp(8),0,dp(8));
        c.addView(ic,ip);
        TextView t=tv(title,18,C_TEXT,true);t.setGravity(Gravity.CENTER);c.addView(t);
        TextView d=tv(desc,14,C_MUTED,false);d.setGravity(Gravity.CENTER);c.addView(d);
        return c;
    }
    void refresh(){entries=Store.load(this);cachedDutyCount=-1;gridCache.clear();showTabInPlace();}

    int todayIndex(){
        int dow=Calendar.getInstance().get(Calendar.DAY_OF_WEEK); // Sun=1
        int idx=dow-1; return idx<=4?idx:-1;
    }
    LinearLayout lessonCard(Store.Entry e,boolean actions){
        LinearLayout c=card();
        // تمييز الحصة الحالية/القادمة اليوم
        Calendar _now=Calendar.getInstance();
        int _nowMin=_now.get(Calendar.HOUR_OF_DAY)*60+_now.get(Calendar.MINUTE);
        boolean _isCurrent=e.day==todayIndex()&&_nowMin>=e.start&&_nowMin<e.end;
        boolean _isNext=false;
        if(e.day==todayIndex()&&e.start>_nowMin){
            _isNext=true;
            for(Store.Entry x:entries)if(x.day==e.day&&x.start>_nowMin&&x.start<e.start
                &&x.teacher.equals(e.teacher)&&x.classes.equals(e.classes)){_isNext=false;break;}
        }
        if(_isCurrent)c.setBackground(roundStroke(dark?Color.rgb(18,52,44):Color.rgb(220,252,240),22,GREEN));
        else if(_isNext)c.setBackground(roundStroke(dark?Color.rgb(64,44,10):Color.rgb(255,251,235),22,ORANGE));
        LinearLayout top=rowL();
        View stripe=new View(this);
        stripe.setBackground(round(GridExport.subjectAccent(subjectName(e.subject)),4));
        LinearLayout.LayoutParams sp=new LinearLayout.LayoutParams(dp(6),dp(44));
        sp.setMarginEnd(dp(12));stripe.setLayoutParams(sp);top.addView(stripe);
        LinearLayout texts=col();
        LinearLayout subjRow=rowL();
        View dot=new View(this);dot.setBackground(round(GridExport.subjectAccent(subjectName(e.subject)),6));
        LinearLayout.LayoutParams dotP=new LinearLayout.LayoutParams(dp(11),dp(11));dotP.setMarginEnd(dp(8));
        subjRow.addView(dot,dotP);
        subjRow.addView(tvRaw(subjectName(e.subject),17,C_TEXT,true));
        texts.addView(subjRow);
        TextView chip=tvRaw(tr(e.classes),12,Color.rgb(50,50,50),true);chip.setGravity(Gravity.CENTER);chip.setBackground(round(GridExport.subjectColor(subjectName(e.subject)),10));chip.setPadding(dp(10),dp(3),dp(10),dp(3));texts.addView(chip);
        texts.addView(tvRaw(dispTeacher(e.teacher),14,C_MUTED,false));
        if(_isCurrent)texts.addView(tv("● الحصة الحالية الآن — تنتهي بعد "+(e.end-_nowMin)+" دقيقة",13,accentText(GREEN),true));
        else if(_isNext)texts.addView(tv("⏳ الحصة القادمة — تبدأ بعد "+(e.start-_nowMin)+" دقيقة",13,accentText(ORANGE),true));
        if(!e.notes.isEmpty())texts.addView(tvRaw("📝 "+tr(e.notes),13,accentText(ORANGE),false));
        top.addView(texts,new LinearLayout.LayoutParams(0,-2,1));
        LinearLayout times=col();times.setGravity(Gravity.CENTER);
        TextView t1=tv(Store.fmt(e.start),17,NAVY==C_TEXT?C_TEXT:TEAL,true);t1.setGravity(Gravity.CENTER);
        TextView t2=tv(Store.fmt(e.end),13,C_MUTED,false);t2.setGravity(Gravity.CENTER);
        times.addView(t1);times.addView(t2);top.addView(times);
        c.addView(top);
        if(actions){
            LinearLayout br=rowL();
            Button ed=ghostBtn("تعديل",BLUE),del=ghostBtn("حذف",RED),note=ghostBtn("📝 ملاحظة",ORANGE);
            br.addView(ed);br.addView(note);br.addView(del);c.addView(br);
            note.setOnClickListener(v->noteDialog(e));
            ed.setOnClickListener(v->editDialog(e));
            del.setOnClickListener(v->dlgBuilder().setTitle(tr("حذف الحصة"))
                .setMessage(tr("حذف حصة "+subjectName(e.subject)+" للمعلم "+e.teacher+" يوم "+Lang.day(e.day)+"؟"))
                .setPositiveButton(tr("حذف"),(d,w)->{entries.remove(e);Store.save(this,entries);
                    Notifier.cancel(this,e.id);scheduleAllAsync();refresh();})
                .setNegativeButton(tr("إلغاء"),null).show());
        }
        return c;
    }
    /** تأكيد صريح قبل أي حذف/استبدال للبيانات — لا حذف دون موافقة المستخدم */
    void confirmDelete(String title,String message,Runnable action){
        dlgBuilder().setTitle(tr(title))
            .setMessage(tr(message)+tr("\n\nلا يمكن التراجع بعد الحذف."))
            .setPositiveButton(tr("نعم، احذف"),(d,w)->action.run())
            .setNegativeButton(tr("إلغاء"),null).show();
    }
    void showToday(){
        LinearLayout body=pageBody!=null?pageBody:bodyOf(page());
        int ti=todayIndex();
        String dateStr=new java.text.SimpleDateFormat("EEEE d MMMM yyyy",Lang.locale()).format(new Date());
        body.addView(sectionTitle(ti>=0?tr("اليوم — ")+Lang.day(ti):"اليوم"));
        body.addView(tv(dateStr,14,C_MUTED,false));
        // مشرف اليوم
        String today=new java.text.SimpleDateFormat("yyyy-MM-dd",Locale.US).format(new Date());
        Store.Duty todayDuty=null;
        for(Store.Duty d:Store.loadDuties(this)) if(d.date.equals(today)) todayDuty=d;
        LinearLayout dutyCard=card();
        dutyCard.setBackground(roundStroke(dark?Color.rgb(50,36,18):Color.rgb(255,247,237),18,ORANGE));
        dutyCard.addView(tv("إشراف بوابة المدرسة اليوم",14,accentText(ORANGE),true));
        dutyCard.addView(tvRaw(todayDuty!=null?todayDuty.teacher:tr("لا يوجد مشرف مسجل لهذا اليوم"),19,C_TEXT,true));
        if(todayDuty!=null)dutyCard.addView(tv("صباحًا 6:15–7:00  •  الانصراف من 12:15",13,C_MUTED,false));
        body.addView(dutyCard);
        // إجراءات سريعة
        LinearLayout qa=rowL();
        Button add=primaryBtn("＋ إضافة حصة",NAVY);
        Button scan=primaryBtn("مسح جدول",PURPLE);
        add.setOnClickListener(v->editDialog(null));
        scan.setOnClickListener(v->scanChooser("general"));
        qa.addView(add);qa.addView(scan);body.addView(qa);
        if(ti<0){
            LinearLayout c=card();c.addView(tv("اليوم عطلة أسبوعية — لا حصص.",16,C_MUTED,false));body.addView(c);
            return;
        }
        List<Store.Entry> todays=new ArrayList<>();
        for(Store.Entry e:entries) if(e.day==ti) todays.add(e);
        Collections.sort(todays,(a,b)->a.start-b.start);
        Calendar now=Calendar.getInstance();
        int nowMin=now.get(Calendar.HOUR_OF_DAY)*60+now.get(Calendar.MINUTE);
        Store.Entry current=null,next=null;
        for(Store.Entry e:todays){
            if(nowMin>=e.start&&nowMin<e.end) current=e;
            if(next==null&&e.start>nowMin) next=e;
        }
        if(current!=null||next!=null){
            LinearLayout hero=card();
            hero.setBackground(new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{NAVY,Color.rgb(14,116,144)}));
            Store.Entry show=current!=null?current:next;
            hero.addView(tv(current!=null?"الحصة الحالية الآن":"الحصة القادمة",13,Color.rgb(191,219,254),true));
            hero.addView(tvRaw(subjectName(show.subject)+" — "+show.classes,22,Color.WHITE,true));
            hero.addView(tvRaw(dispTeacher(show.teacher)+"  •  "+Store.fmt(show.start)+" – "+Store.fmt(show.end),15,Color.rgb(224,242,254),false));
            body.addView(hero);
        }
        body.addView(sectionTitle("حصص اليوم ("+todays.size()+")"));
        if(todays.isEmpty()){
            LinearLayout c=card();
            c.addView(tv(entries.isEmpty()?"لا توجد حصص بعد. امسح أو استورد ملف الحصص من «المزيد».":"لا حصص مسجلة لهذا اليوم.",15,C_MUTED,false));
            body.addView(c);
        }
        for(Store.Entry e:todays) body.addView(lessonCard(e,false));
    }
    int ac2(boolean teachers){return teachers?BLUE:TEAL;}
    void stepGrid(int dir){
        if(gridOptions==null||gridOptions.isEmpty())return;
        int i=gridOptions.indexOf(gridSelected);
        i=(i+dir+gridOptions.size())%gridOptions.size();
        gridSelected=gridOptions.get(i);
        if(gridSpinner!=null){gridUpdating=true;gridSpinner.setSelection(i);gridUpdating=false;}
        drawMainGrid();
    }
    void showGridTab(boolean teachers){
        LinearLayout body=pageBody!=null?pageBody:bodyOf(page());
        body.addView(sectionTitle(teachers?"شبكة جداول المعلمين":"شبكة جداول الطلاب"));
        body.addView(tv(teachers?"اختر معلمًا من القائمة لعرض جدوله الكامل مثل ملف الحصص.":"اختر فصلًا من القائمة لعرض جدول الطلاب الكامل مثل ملف الحصص.",14,C_MUTED,false));
        gridSearch=input(teachers?"ابحث باسم المعلم":"ابحث باسم الفصل (مثال: 11A)");
        body.addView(gridSearch);
        LinearLayout spCard=card();spCard.setPadding(dp(8),dp(4),dp(8),dp(4));
        gridSpinner=newSpinner();spCard.addView(gridSpinner);body.addView(spCard);
        LinearLayout navRow=rowL();
        Button prevB=ghostBtn("◀ السابق",ac2(teachers));
        Button nextB=ghostBtn("التالي ▶",ac2(teachers));
        prevB.setOnClickListener(v->stepGrid(-1));
        nextB.setOnClickListener(v->stepGrid(1));
        navRow.addView(prevB);navRow.addView(nextB);body.addView(navRow);
        gridInfo=tv("",14,C_MUTED,true);body.addView(gridInfo);
        LinearLayout imgCard=card();imgCard.setPadding(dp(6),dp(6),dp(6),dp(6));
        gridImage=new ImageView(this);gridImage.setAdjustViewBounds(true);
        int screenDp=(int)(getResources().getDisplayMetrics().widthPixels/getResources().getDisplayMetrics().density);
        int gridW=isTablet()?Math.min(1180,screenDp-96):820;
        gridImage.setLayoutParams(new LinearLayout.LayoutParams(dp(gridW),dp((int)(gridW*0.70f))));
        HorizontalScrollView hsv=new HorizontalScrollView(this);hsv.addView(gridImage);
        imgCard.addView(hsv);body.addView(imgCard);
        body.addView(subjectLegend());
        LinearLayout er=rowL();
        Button gSave=primaryBtn("💾 حفظ الجدول كصورة",GREEN);
        Button gShare=ghostBtn("📤 مشاركة كصورة",TEAL);
        Button gPdf=ghostBtn("تصدير PDF",ORANGE);
        for(Button b:new Button[]{gSave,gShare,gPdf}){b.setSingleLine(false);b.setTextSize(13*fontScale);}
        er.addView(gSave);er.addView(gShare);er.addView(gPdf);body.addView(er);
        Button gAll=primaryBtn(teachers?"تصدير كل جداول المعلمين PDF واحد":"تصدير كل جداول الفصول PDF واحد",PURPLE);
        gAll.setLayoutParams(fullW(54));
        gAll.setOnClickListener(v->exportAllPdf());body.addView(gAll);
        gSave.setOnClickListener(v->saveGridImage(false));
        gShare.setOnClickListener(v->saveGridImage(true));
        gPdf.setOnClickListener(v->exportPdf(filterEntries(gridSelected),
            gridSelected.equals("الجدول كاملًا")?"جدول المدرسة الأسبوعي":"جدول "+gridSelected));
        gridSpinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){
            public void onItemSelected(AdapterView<?>p,View v,int pos,long id){
                if(gridUpdating||pos<0||pos>=gridOptions.size())return;
                gridSelected=gridOptions.get(pos);drawMainGrid();}
            public void onNothingSelected(AdapterView<?>p){}});
        final Runnable[] gdeb=new Runnable[1];
        gridSearch.addTextChangedListener(new TextWatcher(){
            public void afterTextChanged(Editable e){
                if(gdeb[0]!=null)ticker.removeCallbacks(gdeb[0]);
                gdeb[0]=()->refreshGridOptions(tab==2);
                ticker.postDelayed(gdeb[0],300);}
            public void beforeTextChanged(CharSequence s,int a,int b,int c){}
            public void onTextChanged(CharSequence s,int a,int b,int c){}});
        refreshGridOptions(teachers);
    }

    // دليل ألوان المواد: لون ثابت لكل مادة في الشبكة والبطاقات والتصدير
    LinearLayout subjectLegend(){
        LinearLayout wrap=col();
        wrap.addView(sectionTitle("ألوان المواد"));
        LinkedHashSet<String> subs=new LinkedHashSet<>();
        for(Store.Entry e:entries) if(e.subject!=null&&!e.subject.trim().isEmpty())subs.add(subjectName(e.subject));
        if(subs.isEmpty()){wrap.addView(tv("ستظهر ألوان المواد هنا بعد إضافة الحصص.",13,C_MUTED,false));return wrap;}
        LinearLayout row=null;int n=0;int perRow=isTablet()?4:2;
        for(String sub:subs){
            if(n%perRow==0){row=rowL();wrap.addView(row);}
            LinearLayout chip=rowL();chip.setGravity(Gravity.CENTER_VERTICAL);
            chip.setBackground(roundStroke(GridExport.subjectColor(sub),12,GridExport.subjectAccent(sub)));
            chip.setPadding(dp(10),dp(6),dp(10),dp(6));
            View dot=new View(this);dot.setBackground(round(GridExport.subjectAccent(sub),6));
            LinearLayout.LayoutParams dp2=new LinearLayout.LayoutParams(dp(10),dp(10));dp2.setMarginEnd(dp(7));
            chip.addView(dot,dp2);
            chip.addView(tvRaw(sub,13,Color.rgb(45,55,72),true));
            LinearLayout.LayoutParams cp=new LinearLayout.LayoutParams(0,-2,1);
            cp.setMargins(dp(5),dp(5),dp(5),dp(5));chip.setLayoutParams(cp);
            row.addView(chip);n++;
        }
        return wrap;
    }
    // ===== عرض يوم واحد كبير + فلاتر سريعة + تعارضات =====
    List<String> allConflicts(){
        List<String> out=new ArrayList<>();Set<String> seen=new HashSet<>();
        for(int i=0;i<entries.size();i++)for(int j=i+1;j<entries.size();j++){
            Store.Entry a=entries.get(i),b=entries.get(j);
            if(a.day!=b.day||!(a.start<b.end&&b.start<a.end))continue;
            boolean sameT=!a.teacher.trim().isEmpty()&&a.teacher.trim().equalsIgnoreCase(b.teacher.trim())
                &&!"class".equals(a.source)&&!"class".equals(b.source);
            Set<String> sh=new HashSet<>(classSet(a.classes));sh.retainAll(classSet(b.classes));
            if(!sameT&&sh.isEmpty())continue;
            String key=a.day+"|"+Math.min(a.id,b.id)+"|"+Math.max(a.id,b.id);
            if(!seen.add(key))continue;
            out.add(Lang.dayLabel(a.day)+" "+Store.fmt(Math.max(a.start,b.start))+"–"+Store.fmt(Math.min(a.end,b.end))
                +" • "+(sameT?dispTeacher(a.teacher):tr("الفصل ")+sh)
                +" • "+subjectName(a.subject)+" / "+subjectName(b.subject));
        }
        return out;
    }
    LinearLayout conflictCard(){
        List<String> cs=allConflicts();
        LinearLayout c=card();
        if(cs.isEmpty()){
            c.setBackground(roundStroke(dark?Color.rgb(18,52,44):Color.rgb(236,253,245),18,GREEN));
            c.addView(tv("✅ لا تعارضات في الجدول",15,accentText(GREEN),true));
        }else{
            c.setBackground(roundStroke(dark?Color.rgb(64,24,24):Color.rgb(255,241,242),18,RED));
            c.addView(tv("⚠️ تعارضات في الجدول ("+cs.size()+") — معلم أو فصل في حصتين بنفس الوقت",15,accentText(RED),true));
            int n=0;for(String x:cs){if(n++>=6)break;c.addView(tvRaw("• "+x,13,C_TEXT,false));}
            if(cs.size()>6)c.addView(tv("…و"+(cs.size()-6)+" تعارضًا آخر",13,C_MUTED,false));
        }
        return c;
    }
    void showDayTab(boolean teachers){
        LinearLayout body=pageBody!=null?pageBody:bodyOf(page());
        if(schoolDay<0)schoolDay=Math.max(0,todayIndex());
        body.addView(sectionTitle("📅 عرض يوم واحد"));
        body.addView(tv("ابحث وفلتر بالمادة، وتنقّل بين الأيام بالأسهم أو بالسحب يمينًا ويسارًا على القائمة.",13,C_MUTED,false));
        EditText q=input(teachers?"ابحث بمعلم أو مادة أو فصل":"ابحث بفصل أو مادة أو معلم");
        q.setText(schoolQuery);body.addView(q);
        // فلاتر مواد سريعة
        LinearLayout chips=col();body.addView(chips);
        LinkedHashSet<String> subs=new LinkedHashSet<>();
        for(Store.Entry e:entries)subs.add(subjectName(e.subject));
        List<String> chipVals=new ArrayList<>();chipVals.add("");chipVals.addAll(subs);
        LinearLayout crow=null;int ci=0;
        for(String sv:chipVals){
            if(ci%3==0){crow=rowL();chips.addView(crow);}
            final String v=sv;boolean sel=schoolSubject.equals(v);
            Button b=new Button(this);b.setText(tr(v.isEmpty()?"كل المواد":v));b.setAllCaps(false);
            b.setTextSize(12);b.setSingleLine(false);b.setTypeface(null,Typeface.BOLD);
            b.setTextColor(sel?Color.WHITE:C_MUTED);
            b.setBackground(sel?round(ac2(teachers),14):roundStroke(C_CARD,14,C_LINE));
            LinearLayout.LayoutParams bp=new LinearLayout.LayoutParams(0,dp(42),1);
            bp.setMargins(dp(4),dp(4),dp(4),dp(4));b.setLayoutParams(bp);
            b.setOnClickListener(x->{schoolSubject=v;showTabInPlace();});
            crow.addView(b);ci++;
        }
        // تنقل الأيام
        LinearLayout nav=rowL();
        Button prev=ghostBtn("◀ اليوم السابق",ac2(teachers));
        Button todayB=ghostBtn("📍 اليوم",GREEN);
        Button next=ghostBtn("اليوم التالي ▶",ac2(teachers));
        prev.setOnClickListener(v->{schoolDay=(schoolDay+4)%5;showTabInPlace();});
        next.setOnClickListener(v->{schoolDay=(schoolDay+1)%5;showTabInPlace();});
        todayB.setOnClickListener(v->{int t=todayIndex();schoolDay=t<0?0:t;showTabInPlace();});
        nav.addView(prev);nav.addView(todayB);nav.addView(next);body.addView(nav);
        TextView dh=tv(Lang.dayLabel(schoolDay)+(schoolDay==todayIndex()?"  •  ● اليوم":""),19,C_TEXT,true);
        dh.setGravity(Gravity.CENTER);body.addView(dh);
        // الآن/القادمة ضمن الفلتر الحالي لليوم الحقيقي
        List<Store.Entry> filtered=dayFiltered();
        if(schoolDay==todayIndex())body.addView(nowNextFor(filtered));
        LinearLayout listBox=col();body.addView(listBox);
        if(filtered.isEmpty())listBox.addView(emptyState("لا حصص مطابقة","جرّب تغيير البحث أو المادة أو اليوم"));
        int shown=0;
        for(Store.Entry e:filtered){if(shown++>=80)break;listBox.addView(lessonCard(e,true));}
        if(filtered.size()>80)listBox.addView(tv("عُرضت أول 80 حصة — ضيّق البحث لعرض الباقي",13,C_MUTED,false));
        // مشاركة صورة الجدول الحالي
        Button share=primaryBtn("📤 مشاركة الجدول كصورة",TEAL);share.setLayoutParams(fullW(52));
        share.setOnClickListener(v->imagePreviewDialog("📅 "+gridSelected,timetableBitmap(gridSelected),
            "timetable-"+gridSelected,"مشاركة الجدول الملون"));
        body.addView(share);
        // سحب بين الأيام
        final float[] downX={0};
        listBox.setOnTouchListener((v,ev)->{
            if(ev.getAction()==MotionEvent.ACTION_DOWN)downX[0]=ev.getX();
            else if(ev.getAction()==MotionEvent.ACTION_UP){
                float dx=ev.getX()-downX[0];
                if(Math.abs(dx)>dp(70)){schoolDay=(schoolDay+(dx<0?1:4))%5;showTabInPlace();return true;}
            }
            return false;});
        final Runnable[] deb=new Runnable[1];
        q.addTextChangedListener(new TextWatcher(){
            public void afterTextChanged(Editable e){
                if(deb[0]!=null)ticker.removeCallbacks(deb[0]);
                deb[0]=()->{schoolQuery=e.toString().trim();showTabInPlace();};
                ticker.postDelayed(deb[0],350);}
            public void beforeTextChanged(CharSequence s,int a,int b,int c){}
            public void onTextChanged(CharSequence s,int a,int b,int c){}});
        q.setSelection(q.getText().length());
    }
    List<Store.Entry> dayFiltered(){
        String qq=schoolQuery.toLowerCase(Locale.US);
        List<Store.Entry> out=new ArrayList<>();
        for(Store.Entry e:entries){
            if(e.day!=schoolDay)continue;
            if(!schoolSubject.isEmpty()&&!subjectName(e.subject).equals(schoolSubject))continue;
            if(!qq.isEmpty()&&!(e.teacher.toLowerCase(Locale.US).contains(qq)
                ||e.classes.toLowerCase(Locale.US).contains(qq)
                ||subjectName(e.subject).toLowerCase(Locale.US).contains(qq)
                ||e.subject.contains(schoolQuery)))continue;
            out.add(e);
        }
        Collections.sort(out,(x,y)->x.start-y.start);
        return out;
    }
    LinearLayout nowNextFor(List<Store.Entry> todays){
        Calendar now=Calendar.getInstance();
        int nowMin=now.get(Calendar.HOUR_OF_DAY)*60+now.get(Calendar.MINUTE);
        Store.Entry current=null,next=null;
        for(Store.Entry e:todays){
            if(nowMin>=e.start&&nowMin<e.end&&current==null)current=e;
            if(next==null&&e.start>nowMin)next=e;
        }
        LinearLayout c=card();
        if(current==null&&next==null){
            c.addView(tv(todays.isEmpty()?"لا حصص اليوم ضمن الفلتر":"انتهت حصص اليوم ضمن الفلتر 🎉",16,C_TEXT,true));
            return c;
        }
        Store.Entry show=current!=null?current:next;final boolean isCur=current!=null;
        c.setBackground(grad(isCur?Color.rgb(6,95,70):NAVY,isCur?GREEN:Color.rgb(14,116,144)));
        c.addView(tv(isCur?"● الآن":"⏳ القادمة",13,Color.rgb(191,219,254),true));
        c.addView(tvRaw(subjectName(show.subject)+" — "+show.classes,22,Color.WHITE,true));
        c.addView(tvRaw(dispTeacher(show.teacher)+"  •  "+Store.fmt(show.start)+" – "+Store.fmt(show.end),15,Color.rgb(224,242,254),false));
        final TextView countTv=tv("",16,Color.WHITE,true);c.addView(countTv);
        final Runnable[] tick=new Runnable[1];
        tick[0]=()->{if(!countTv.isAttachedToWindow())return;
            Calendar n2=Calendar.getInstance();
            long diff=(isCur?show.end:show.start)*60L-(n2.get(Calendar.HOUR_OF_DAY)*3600L+n2.get(Calendar.MINUTE)*60L+n2.get(Calendar.SECOND));
            if(diff<0)diff=0;
            countTv.setText(tr(isCur?"⏱ تنتهي بعد ":"⏱ تبدأ بعد ")
                +String.format(Locale.US,"%d:%02d:%02d",diff/3600,(diff%3600)/60,diff%60));
            countTv.postDelayed(tick[0],1000);};
        countTv.post(tick[0]);
        if(current!=null&&next!=null)
            c.addView(tvRaw(tr("وبعدها: ")+subjectName(next.subject)+" — "+next.classes+"  •  "+Store.fmt(next.start),13,Color.rgb(224,242,254),false));
        return c;
    }
    void showPeople(boolean teachers){
        LinearLayout body=pageBody!=null?pageBody:bodyOf(page());
        body.addView(sectionTitle(teachers?"قائمة المعلمين":"قائمة الفصول"));
        search=input(teachers?"ابحث باسم المعلم أو المادة":"ابحث باسم الفصل أو المادة");
        body.addView(search);
        list=col();body.addView(list);
        final Runnable[] pdeb=new Runnable[1];
        search.addTextChangedListener(new TextWatcher(){
            public void afterTextChanged(Editable e){
                if(pdeb[0]!=null)ticker.removeCallbacks(pdeb[0]);
                pdeb[0]=()->{peopleLimit=60;renderPeople(tab==2);};
                ticker.postDelayed(pdeb[0],300);}
            public void beforeTextChanged(CharSequence s,int a,int b,int c){}
            public void onTextChanged(CharSequence s,int a,int b,int c){}});
        renderPeople(teachers);
    }
    String teacherSubjects(String teacher){
        LinkedHashSet<String> subs=new LinkedHashSet<>();
        for(Store.Entry e:entries)if(e.teacher.equals(teacher))subs.add(subjectName(e.subject));
        return String.join(" • ",subs);
    }
    void renderPeople(boolean teachers){
        if(list==null)return;
        list.removeAllViews();
        String q=search==null?"":search.getText().toString().trim();
        // بطاقات المعلمين والفصول
        Map<String,Integer> tCount=new TreeMap<>(),cCount=new TreeMap<>();
        for(Store.Entry e:entries){
            tCount.put(e.teacher,tCount.getOrDefault(e.teacher,0)+1);
            for(String c:classSet(e.classes)) cCount.put(c,cCount.getOrDefault(c,0)+1);
        }
        if(teachers) list.addView(sectionTitle("المعلمون ("+tCount.size()+")"));
        for(Map.Entry<String,Integer> en:tCount.entrySet()){
            if(!teachers)break;
            if(!q.isEmpty()&&!en.getKey().toLowerCase(Locale.US).contains(q.toLowerCase(Locale.US))
                &&!teacherSubjects(en.getKey()).toLowerCase(Locale.US).contains(q.toLowerCase(Locale.US)))continue;
            LinearLayout c=card();LinearLayout r=rowL();
            r.addView(avatarView(dispTeacher(en.getKey()),44));
            LinearLayout texts=col();texts.setPaddingRelative(dp(12),0,0,0);
            texts.addView(tvRaw(dispTeacher(en.getKey()),17,C_TEXT,true));
            texts.addView(tv(en.getValue()+" حصة أسبوعيًا — اضغط لعرض الشبكة",13,C_MUTED,false));
            texts.addView(tvRaw(teacherSubjects(en.getKey()),12,accentText(TEAL),false));
            r.addView(texts,new LinearLayout.LayoutParams(0,-2,1));
            final String name=en.getKey();
            Button imgB=ghostBtn("💾 صورة",GREEN);
            imgB.setLayoutParams(new LinearLayout.LayoutParams(dp(84),dp(44)));
            imgB.setOnClickListener(v->imagePreviewDialog("📅 جدول المعلم: "+name,
                timetableBitmap("المعلم: "+name),"timetable-teacher-"+name,"مشاركة الجدول الملون"));
            r.addView(imgB);
            c.addView(r);
            c.setOnClickListener(v->{gridSelected="المعلم: "+name;schoolSub=0;switchTab(2);});
            list.addView(c);
        }
        if(!teachers) list.addView(sectionTitle("الفصول ("+cCount.size()+")"));
        for(Map.Entry<String,Integer> en:cCount.entrySet()){
            if(teachers)break;
            if(!q.isEmpty()&&!en.getKey().contains(q))continue;
            LinearLayout c=card();LinearLayout r=rowL();
            TextView chip=tvRaw(en.getKey(),16,Color.rgb(50,50,50),true);
            chip.setGravity(Gravity.CENTER);chip.setBackground(round(GridExport.colorFor(en.getKey()),12));
            chip.setLayoutParams(new LinearLayout.LayoutParams(dp(60),dp(42)));
            r.addView(chip);
            LinearLayout texts=col();texts.setPaddingRelative(dp(12),0,0,0);
            texts.addView(tv("الفصل "+en.getKey(),17,C_TEXT,true));
            texts.addView(tv(en.getValue()+" حصة أسبوعيًا — اضغط لعرض الشبكة",13,C_MUTED,false));
            r.addView(texts,new LinearLayout.LayoutParams(0,-2,1));
            final String name=en.getKey();
            Button imgB=ghostBtn("💾 صورة",GREEN);
            imgB.setLayoutParams(new LinearLayout.LayoutParams(dp(84),dp(44)));
            imgB.setOnClickListener(v->imagePreviewDialog("📅 جدول الفصل: "+name,
                timetableBitmap("الفصل: "+name),"timetable-class-"+name,"مشاركة الجدول الملون"));
            r.addView(imgB);
            c.addView(r);
            c.setOnClickListener(v->{gridSelected="الفصل: "+name;schoolSub=0;switchTab(1);});
            list.addView(c);
        }
        // كل الحصص
        list.addView(sectionTitle("كل الحصص"));
        List<Store.Entry> shown=new ArrayList<>();
        for(Store.Entry e:entries)
            if(q.isEmpty()||e.teacher.contains(q)||e.subject.contains(q)||subjectName(e.subject).toLowerCase(Locale.US).contains(q.toLowerCase(Locale.US))||e.classes.contains(q)) shown.add(e);
        if(shown.isEmpty()){
            LinearLayout c=card();
            c.addView(tv(entries.isEmpty()?"لا توجد حصص بعد.":"لا نتائج مطابقة للبحث.",15,C_MUTED,false));
            list.addView(c);return;
        }
        int curDay=-1;int shownCount=0;
        for(Store.Entry e:shown){
            if(shownCount++>=peopleLimit)break;
            if(e.day!=curDay){curDay=e.day;
                TextView h=tv(Lang.dayLabel(curDay),16,Color.WHITE,true);
                h.setBackground(round(NAVY,12));h.setPadding(dp(14),dp(8),dp(14),dp(8));
                LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);
                p.setMargins(0,dp(14),0,dp(2));h.setLayoutParams(p);list.addView(h);}
            list.addView(lessonCard(e,true));
        }
        if(shown.size()>peopleLimit){
            Button more=ghostBtn("عرض المزيد ("+(shown.size()-peopleLimit)+" حصة أخرى)",ac2(teachers));
            more.setLayoutParams(fullW(50));
            more.setOnClickListener(v->{peopleLimit+=60;renderPeople(teachers);});
            list.addView(more);
        }
    }
    void showDutyTab(){
        LinearLayout body=bodyOf(page());
        LinearLayout hero=col();hero.setBackground(grad(Color.rgb(154,52,18),ORANGE));
        hero.setElevation(dp(6));hero.setPadding(dp(20),dp(18),dp(20),dp(18));
        LinearLayout.LayoutParams hp2=new LinearLayout.LayoutParams(-1,-2);
        hp2.setMargins(0,dp(8),0,dp(12));hero.setLayoutParams(hp2);
        hero.addView(tv("الإشراف الكامل",22,Color.WHITE,true));
        hero.addView(tv("إشراف البوابة والفسحة والممرات، مع تنبيه تلقائي قبل كل مهمة باسم المشرف.",14,Color.argb(235,255,255,255),false));
        body.addView(hero);
        Button scan=primaryBtn("مسح جدول الإشراف",ORANGE);
        scan.setLayoutParams(fullW(54));
        scan.setOnClickListener(v->dutyChooser());body.addView(scan);
        Button addDuty=primaryBtn("＋ إضافة مهمة إشراف (بوابة / فسحة / ممرات)",PURPLE);
        addDuty.setLayoutParams(fullW(54));
        addDuty.setOnClickListener(v->dutyDialog());body.addView(addDuty);
        body.addView(dutyAlertCard());
        // بحث فوري في مكانه: يحدّث القائمة فقط دون إعادة بناء الصفحة أو فقدان التركيز
        EditText q=input("🔍 ابحث في الإشراف بالاسم أو النوع أو التاريخ أو ملاحظة");
        q.setText(dutySearch);q.setSelection(q.getText().length());
        q.setContentDescription(tr("بحث في مهام الإشراف"));
        body.addView(q);
        List<Store.Duty> all=Store.loadDuties(this);
        String today=todayStr();int[] counts=new int[3];
        for(Store.Duty d:all)counts[d.date.equals(today)?0:d.date.compareTo(today)>0?1:2]++;
        String[] segLabels={"اليوم","القادمة","السابقة"};
        LinearLayout seg=rowL();
        seg.setBackground(roundStroke(C_CARD,18,C_LINE));seg.setPadding(dp(5),dp(5),dp(5),dp(5));
        final Button[] segBtns=new Button[3];
        final LinearLayout listBox=col();listBox.setLayoutDirection(dir());
        for(int i=0;i<3;i++){
            final int idx=i;
            Button b=new Button(this);b.setAllCaps(false);b.setTextSize(14*fontScale);
            applyFont(b,true);
            b.setText(tr(segLabels[i])+" ("+counts[i]+")");
            b.setLayoutParams(new LinearLayout.LayoutParams(0,dp(48),1));
            b.setContentDescription(tr(segLabels[i])+" ("+counts[i]+")");
            segBtns[i]=b;
            b.setOnClickListener(v->{haptic(v);if(dutyFilter!=idx){dutyFilter=idx;
                styleDutySeg(segBtns);renderDutyList(listBox);}});
            seg.addView(b);
        }
        styleDutySeg(segBtns);
        body.addView(seg);
        body.addView(listBox);
        renderDutyList(listBox);
        q.addTextChangedListener(new TextWatcher(){
            public void afterTextChanged(Editable e){dutySearch=e.toString();renderDutyList(listBox);}
            public void beforeTextChanged(CharSequence t,int a,int b,int c){}
            public void onTextChanged(CharSequence t,int a,int b,int c){}});
    }
    void styleDutySeg(Button[] segBtns){
        for(int i=0;i<segBtns.length;i++){boolean sel=dutyFilter==i;
            segBtns[i].setTextColor(sel?Color.WHITE:C_MUTED);
            segBtns[i].setBackground(sel?round(darken(ORANGE,0.18f),14):round(Color.TRANSPARENT,14));}
    }
    void renderDutyList(LinearLayout listBox){
        listBox.removeAllViews();
        String today=todayStr();
        String query=dutySearch==null?"":dutySearch.trim().toLowerCase(Locale.ROOT);
        List<Store.Duty> shown=new ArrayList<>();
        for(Store.Duty d:Store.loadDuties(this)){
            int sec=d.date.equals(today)?0:d.date.compareTo(today)>0?1:2;
            if(sec!=dutyFilter)continue;
            if(!query.isEmpty()){
                String hay=(d.teacher+" "+d.type+" "+tr(d.type)+" "+d.date+" "+shortDate(d.date)
                    +" "+d.dayName+" "+Lang.storedDay(d.dayName)+" "+d.notes).toLowerCase(Locale.ROOT);
                boolean ok=true;
                for(String w:query.split("\\s+"))if(!hay.contains(w)){ok=false;break;}
                if(!ok)continue;
            }
            shown.add(d);
        }
        Collections.sort(shown,(a,b)->dutyFilter==2
            ?(b.date.compareTo(a.date)!=0?b.date.compareTo(a.date):b.start-a.start)
            :(a.date.compareTo(b.date)!=0?a.date.compareTo(b.date):a.start-b.start));
        if(shown.isEmpty()){
            listBox.addView(emptyState(
                !query.isEmpty()?"لا نتائج مطابقة في هذا القسم"
                :dutyFilter==0?"لا مهام إشراف اليوم"
                :dutyFilter==1?"لا مهام إشراف قادمة":"لا مهام إشراف سابقة",
                !query.isEmpty()?"جرّب كلمة أخرى أو امسح البحث أو بدّل القسم (اليوم / القادمة / السابقة)"
                :"امسح جدول إشراف البوابة أو أضف مهمة فسحة/ممرات يدويًا"));
            return;
        }
        for(Store.Duty d:shown){
            boolean isToday=d.date.equals(today);
            LinearLayout c=card();
            if(isToday)c.setBackground(roundStroke(dark?Color.rgb(50,36,18):Color.rgb(255,247,237),18,ORANGE));
            c.addView(tvRaw((isToday?tr("مشرف اليوم: "):"")+tr(d.type)+" — "+d.teacher,17,isToday?accentText(ORANGE):C_TEXT,true));
            c.addView(tvRaw(shortDate(d.date)+(d.dayName.isEmpty()?"":" ("+Lang.storedDay(d.dayName)+")")+"  •  "+
                (d.type.equals("بوابة")?tr("صباحًا 6:15–7:00  •  انصراف من 12:15"):Store.fmt(d.start)+"–"+Store.fmt(d.end))+
                (d.notes.isEmpty()?"":"  •  "+d.notes),14,C_MUTED,false));
            LinearLayout br=rowL();
            Button ed=ghostBtn("✏ تعديل المهمة",BLUE);
            Button del=ghostBtn("حذف المهمة",RED);
            ed.setSingleLine(false);del.setSingleLine(false);
            ed.setOnClickListener(v->{haptic(v);dutyDialog(d);});
            del.setOnClickListener(v->confirmDelete("حذف مهمة الإشراف",
                "هل تريد حذف مهمة "+d.type+" — "+d.teacher+" ("+d.date+")؟",()->{
                List<Store.Duty> all2=Store.loadDuties(this);
                all2.removeIf(x->x.id==d.id);
                Store.saveDuties(this,all2);scheduleAllAsync();refresh();}));
            br.addView(ed);br.addView(del);c.addView(br);
            listBox.addView(c);
        }
    }
    LinearLayout dutyAlertCard(){
        LinearLayout c=card();
        LinearLayout r=rowL();
        LinearLayout texts=col();
        texts.addView(tv("🔔 تنبيه الإشراف قبل 10 دقائق",16,C_TEXT,true));
        texts.addView(tv("يصل قبل كل مهمة إشراف (بوابة / فسحة / ممرات) بـ10 دقائق باسم المشرف",13,C_MUTED,false));
        r.addView(texts,new LinearLayout.LayoutParams(0,-2,1));
        Switch sw=styledSwitch();sw.setChecked(Store.dutyAlert(this));
        sw.setOnCheckedChangeListener((b,chk)->{Store.setDutyAlert(this,chk);scheduleAllAsync();
            Toast.makeText(this,tr(chk?"تم تفعيل تنبيه الإشراف التلقائي":"تم إيقاف تنبيه الإشراف"),Toast.LENGTH_SHORT).show();});
        r.addView(sw);c.addView(r);
        c.addView(soundRow());
        return c;
    }
    LinearLayout soundRow(){
        LinearLayout wrap=col();
        wrap.addView(tv("صوت التنبيه",15,C_TEXT,true));
        String[] names={"🔔 جرس لطيف","🎵 نغمة هادئة","⏰ تنبيه واضح"};
        LinearLayout r=rowL();
        final Button[] rowBtns=new Button[3];soundBtnRows.add(rowBtns);
        for(int i=0;i<3;i++){
            final int idx=i;
            boolean sel=Store.sound(this)==i;
            Button b=new Button(this);b.setText(tr((sel?"✓ ":"")+names[i]));b.setAllCaps(false);b.setTextSize(13);
            b.setTypeface(null,Typeface.BOLD);
            b.setTextColor(sel?Color.WHITE:C_TEXT);
            b.setBackground(sel?round(ORANGE,14):roundStroke(C_CARD,14,C_LINE));
            b.setLayoutParams(new LinearLayout.LayoutParams(0,dp(48),1));
            rowBtns[i]=b;
            b.setOnClickListener(v->{Store.setSound(this,idx);updateSoundRows();playSound(idx);
                Toast.makeText(this,tr("صوت التنبيه: "+names[idx]),Toast.LENGTH_SHORT).show();});
            r.addView(b);
        }
        wrap.addView(r);
        wrap.addView(tv("اضغط أي صوت لسماعه واختياره لتنبيهات الإشراف والفعاليات.",12,C_MUTED,false));
        return wrap;
    }
    /** تفعيل اسم مستعار واحد لأيقونة المشغّل وتعطيل الباقي */
    void applyAppIcon(int idx){
        String[] aliases={".IconCalendar",".IconClock",".IconBook"};
        android.content.pm.PackageManager pm=getPackageManager();
        for(int i=0;i<aliases.length;i++){
            pm.setComponentEnabledSetting(new ComponentName(this,getPackageName()+aliases[i]),
                i==idx?android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_ENABLED
                      :android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                android.content.pm.PackageManager.DONT_KILL_APP);
        }
    }
    /** مجموعة إعدادات واضحة بعنوان، مسجلة للبحث الفوري (إخفاء/إظهار وتمييز في المكان) */
    LinearLayout settingsGroup(LinearLayout parent,String title,String keywords){
        LinearLayout g=col();g.setLayoutDirection(dir());
        TextView t=sectionTitle(title);t.setPadding(dp(10),dp(6),dp(10),dp(6));
        g.addView(t);parent.addView(g);
        setGroupViews.add(g);setGroupTitles.add(t);
        setGroupKeys.add((title+" "+keywords).toLowerCase(Locale.ROOT));
        return g;
    }
    void filterSettings(){
        String q=settingsQuery==null?"":settingsQuery.trim().toLowerCase(Locale.ROOT);
        int visible=0;
        for(int i=0;i<setGroupViews.size();i++){
            boolean match=true;
            if(!q.isEmpty())for(String w:q.split("\\s+"))
                if(!setGroupKeys.get(i).contains(w)){match=false;break;}
            setGroupViews.get(i).setVisibility(match?View.VISIBLE:View.GONE);
            if(match)visible++;
            TextView t=setGroupTitles.get(i);
            if(match&&!q.isEmpty())
                t.setBackground(roundStroke(dark?Color.rgb(18,52,44):Color.rgb(220,252,240),14,accentText(TEAL)));
            else t.setBackground(null);
        }
        if(setNoResults!=null)setNoResults.setVisibility(visible==0?View.VISIBLE:View.GONE);
    }
    /** أسماء الطلاب تُضاف وتُدار من الإعدادات فقط */
    LinearLayout studentNamesSettingsCard(){
        LinearLayout c=card();
        List<String> cls=classesList();
        if(stuClass.isEmpty()&&!cls.isEmpty())stuClass=cls.get(0);
        c.addView(tv("أضف أسماء الطلاب هنا لكل فصل (كتابة أو استيراد)، وستظهر تلقائيًا في تبويبات الحضور والغياب وتقارير الانضباط واختبارات الطلاب.",13,C_MUTED,false));
        LinearLayout r=rowL();
        r.addView(tv("🏫 اختر الفصل",15,C_TEXT,true),new LinearLayout.LayoutParams(0,-2,1));
        if(cls.isEmpty())r.addView(tv("لا فصول بعد — أضفها من الإعدادات",13,C_MUTED,false));
        else r.addView(classSpinner(stuClass,v->{stuClass=v;stuUndoStack.clear();showTabInPlace();}),
            new LinearLayout.LayoutParams(0,-2,2));
        c.addView(r);
        c.addView(tv("أسماء الطلاب والفصول تُضاف وتُدار من الإعدادات 👥",12,C_MUTED,false));
        int count=(stuClass.isEmpty()||stuClass.equals("—"))?0:Store.students(this,stuClass).size();
        c.addView(tvRaw(tr("عدد طلاب الفصل المختار: ")+count,14,accentText(GREEN),true));
        LinearLayout br=rowL();
        Button manage=ghostBtn("👥 أسماء الطلاب",BLUE);
        Button imp=ghostBtn("📥 استيراد أسماء",PURPLE);
        Button addOne=ghostBtn("＋ طالب",GREEN);
        manage.setOnClickListener(v->studentListDialog(stuClass));
        imp.setOnClickListener(v->importStudentNamesChooser());
        addOne.setOnClickListener(v->addStudentDialog());
        for(Button bb:new Button[]{manage,imp,addOne}){bb.setSingleLine(false);bb.setEllipsize(null);
            bb.setTextSize(13*fontScale);bb.setMinHeight(dp(54));
            LinearLayout.LayoutParams bbp=new LinearLayout.LayoutParams(0,dp(54),1);
            bbp.setMargins(dp(4),dp(6),dp(4),dp(6));bb.setLayoutParams(bbp);}
        br.addView(manage);br.addView(imp);br.addView(addOne);c.addView(br);
        Button exp=ghostBtn("📤 تصدير أسماء الطلاب",TEAL);
        exp.setSingleLine(false);exp.setEllipsize(null);exp.setTextSize(14*fontScale);
        exp.setLayoutParams(fullW(56));
        exp.setOnClickListener(v->{haptic(v);exportStudentNamesDialog();});
        c.addView(exp);
        c.addView(tv("التصدير للفصل المختار أو كل الفصول بصيغة Excel أو CSV أو نص، حفظًا في Download/schedule أو مشاركة.",12,C_MUTED,false));
        return c;
    }
    /** إضافة بطاقة مجموعة إعدادات بأمان: فشل مجموعة واحدة لا يغلق التطبيق ولا يمنع بقية المجموعات */
    void safeSettingsCard(LinearLayout group,java.util.function.Supplier<View> make){
        try{View v=make.get();if(v!=null&&v.getParent()==null)group.addView(v);}
        catch(Exception e){android.util.Log.e("Schedule","settings group failed",e);
            try{group.addView(tv("تعذّر عرض هذا القسم مؤقتًا — بقية الإعدادات تعمل، أعد فتح الإعدادات للمحاولة مجددًا.",13,C_MUTED,false));}catch(Exception ignored){}}
    }
    void showMore(){
        LinearLayout body=bodyOf(page());
        // «...» للإعدادات فقط — لا إحصائيات هنا (إحصائيات الحضور في تبويب الطلاب)
        setGroupViews.clear();setGroupTitles.clear();setGroupKeys.clear();
        body.addView(sectionTitle("⚙️ الإعدادات"));
        EditText setQ=input("🔍 ابحث في الإعدادات (مثال: لغة، خط، قفل، نسخة، إجازة)");
        setQ.setText(settingsQuery);setQ.setSelection(setQ.getText().length());
        setQ.setContentDescription(tr("بحث في الإعدادات"));
        body.addView(setQ);
        setNoResults=tv("لا إعدادات مطابقة لبحثك — جرّب كلمة أخرى أو امسح البحث لعرض كل المجموعات.",14,C_MUTED,false);
        setNoResults.setVisibility(View.GONE);body.addView(setNoResults);
        setQ.addTextChangedListener(new TextWatcher(){
            public void afterTextChanged(Editable e){settingsQuery=e.toString();filterSettings();}
            public void beforeTextChanged(CharSequence t,int a,int b,int c){}
            public void onTextChanged(CharSequence t,int a,int b,int c){}});
        LinearLayout gPrivacy=settingsGroup(body,"🔕 الكتم والقفل",
            "كتم تلقائي حصص قفل بصمة رمز خصوصية mute lock pin fingerprint privacy do not disturb");
        safeSettingsCard(gPrivacy,()->settingsExtraCard());
        LinearLayout gProfile=settingsGroup(body,"🙋 من أنا؟",
            "من أنا أنا مين اسمي المعلم حسابي حصصي تنبيهاتي who am i my name teacher profile account");
        safeSettingsCard(gProfile,()->myTeacherCard());
        LinearLayout gNames=settingsGroup(body,"👥 أسماء الطلاب والفصول",
            "أسماء طلاب فصل فصول استيراد تصدير إضافة قائمة excel csv student names classes roster import export add list");
        safeSettingsCard(gNames,()->studentNamesSettingsCard());
        LinearLayout gAlerts=settingsGroup(body,"🔔 التنبيهات والجرس",
            "تنبيه حصة جرس مدرسة صوت رنين منبه دقيق alerts bell sound ring exact alarm notification");
        LinearLayout setCard=card();gAlerts.addView(setCard);
        LinearLayout exactBox=col();gAlerts.addView(exactBox);
        LinearLayout laRow=rowL();
        LinearLayout laTexts=col();
        laTexts.addView(tv("🔔 تنبيه هادئ قبل الحصة بـ5 دقائق",15,C_TEXT,true));
        laTexts.addView(tv("رنين خفيف قبل حصتك بخمس دقائق، بلا اهتزاز.",12,C_MUTED,false));
        laRow.addView(laTexts,new LinearLayout.LayoutParams(0,-2,1));
        Switch laSw=styledSwitch();laSw.setChecked(Store.lessonAlert(this));
        laSw.setOnCheckedChangeListener((b,chk)->{Store.setLessonAlert(this,chk);scheduleAllAsync();
            Toast.makeText(this,tr(chk?"تم تفعيل تنبيه الحصص":"تم إيقاف تنبيه الحصص"),Toast.LENGTH_SHORT).show();});
        laRow.addView(laSw);setCard.addView(laRow);
        LinearLayout bellRow=rowL();
        LinearLayout bellTexts=col();
        bellTexts.addView(tv("🔔 جرس المدرسة لبداية الحصة ونهايتها",15,C_TEXT,true));
        bellTexts.addView(tv("يرن عند بداية ونهاية حصص المعلم المحدد في «من أنا» فقط.",12,C_MUTED,false));
        bellRow.addView(bellTexts,new LinearLayout.LayoutParams(0,-2,1));
        Switch bellSw=styledSwitch();bellSw.setChecked(Store.schoolBell(this));
        bellSw.setOnCheckedChangeListener((b,chk)->{Store.setSchoolBell(this,chk);scheduleAllAsync();
            if(chk)playRaw(R.raw.school_bell);
            Toast.makeText(this,tr(chk?"تم تفعيل جرس المدرسة":"تم إيقاف جرس المدرسة"),Toast.LENGTH_SHORT).show();});
        bellRow.addView(bellSw);setCard.addView(bellRow);
        setCard.addView(soundRow());
        LinearLayout gLook=settingsGroup(body,"🎨 اللغة والمظهر",
            "لغة عربي انجليزي أيقونة لون ثيم خط حجم ليلي داكن نهاري language english arabic icon color theme font size dark light appearance");
        setCard=card();gLook.addView(setCard);
        LinearLayout langRow=rowL();
        langRow.addView(tv("اللغة",15,C_TEXT,true),new LinearLayout.LayoutParams(0,-2,1));
        Button langSet=new Button(this);langSet.setText(Lang.en?"E — English":"ع — العربية");
        langSet.setAllCaps(false);langSet.setTextSize(14);langSet.setTypeface(null,Typeface.BOLD);
        langSet.setTextColor(C_TEXT);langSet.setBackground(roundStroke(C_CARD,12,C_LINE));
        langSet.setLayoutParams(new LinearLayout.LayoutParams(dp(140),dp(44)));
        langSet.setOnClickListener(v->{Lang.set(this,!Lang.en);rebuildInPlace();});
        langRow.addView(langSet);setCard.addView(langRow);
        setCard.addView(tv("أيقونة التطبيق",15,C_TEXT,true));
        setCard.addView(tv("اختر شكل أيقونة التطبيق على الشاشة الرئيسية",12,C_MUTED,false));
        LinearLayout iconRow=rowL();iconRow.setGravity(Gravity.CENTER);
        int[] iconRes={R.mipmap.ic_launcher,R.mipmap.ic_launcher_clock,R.mipmap.ic_launcher_book};
        String[] iconNames={"التقويم","الساعة","الكتاب"};
        for(int i=0;i<3;i++){
            final int idx=i;
            LinearLayout cell=col();cell.setGravity(Gravity.CENTER);
            ImageView iv=new ImageView(this);iv.setImageResource(iconRes[i]);
            iv.setContentDescription(tr(iconNames[i]));
            int sz=iconDp(64,80);
            iv.setLayoutParams(new LinearLayout.LayoutParams(sz,sz));
            boolean sel=Store.appIcon(this)==i;
            GradientDrawable ring=new GradientDrawable();ring.setColor(Color.TRANSPARENT);
            ring.setCornerRadius(dp(18));ring.setStroke(dp(sel?3:1),sel?TEAL:C_LINE);
            iv.setBackground(ring);iv.setPadding(dp(4),dp(4),dp(4),dp(4));
            iconCellImgs.add(iv);
            iv.setOnClickListener(v->{if(Store.appIcon(this)!=idx){Store.setAppIcon(this,idx);applyAppIcon(idx);
                for(int k=0;k<iconCellImgs.size();k++){boolean s2=k==idx;
                    GradientDrawable rg=new GradientDrawable();rg.setColor(Color.TRANSPARENT);
                    rg.setCornerRadius(dp(18));rg.setStroke(dp(s2?3:1),s2?TEAL:C_LINE);
                    iconCellImgs.get(k).setBackground(rg);
                    if(k<iconCellLabels.size()){TextView lb=iconCellLabels.get(k);
                        lb.setTextColor(s2?TEAL:C_MUTED);
                        lb.setText((s2?"✓ ":"")+lb.getText().toString().replace("✓ ",""));}}
                Toast.makeText(this,tr("تم تغيير أيقونة التطبيق"),Toast.LENGTH_SHORT).show();}});
            cell.addView(iv);
            TextView iconLb=tv((sel?"✓ ":"")+iconNames[i],13,sel?TEAL:C_MUTED,sel);
            iconCellLabels.add(iconLb);cell.addView(iconLb);
            LinearLayout.LayoutParams clp=new LinearLayout.LayoutParams(0,-2,1);
            clp.setMargins(dp(6),dp(6),dp(6),dp(6));cell.setLayoutParams(clp);
            iconRow.addView(cell);
        }
        setCard.addView(iconRow);
        setCard.addView(tv("لون التطبيق",15,C_TEXT,true));
        setCard.addView(tv("اختر ثيم ألوان التطبيق",12,C_MUTED,false));
        LinearLayout themeColors=rowL();themeColors.setGravity(Gravity.CENTER);
        String[] themeNames={"فيروزي","بنفسجي","ذهبي","وردي"};
        int[][] themeCols={{TEAL,CYAN},{PURPLE,PINK},{GOLD,ORANGE},{PINK,PURPLE}};
        for(int i=0;i<4;i++){
            final int idx=i;
            LinearLayout cell=col();cell.setGravity(Gravity.CENTER);
            View swatch=new View(this);
            swatch.setBackground(gradR(themeCols[i][0],themeCols[i][1],24));
            swatch.setContentDescription(tr(themeNames[i]));
            LinearLayout.LayoutParams swp=new LinearLayout.LayoutParams(iconDp(48,56),iconDp(48,56));
            swp.gravity=Gravity.CENTER_HORIZONTAL;swatch.setLayoutParams(swp);
            cell.addView(swatch);
            boolean sel=Store.colorTheme(this)==i;
            TextView themeLb=tv((sel?"✓ ":"")+themeNames[i],13,sel?accentText(themePrimary()):C_MUTED,sel);
            themeCells.add(cell);themeCellLabels.add(themeLb);cell.addView(themeLb);
            cell.setPadding(dp(6),dp(6),dp(6),dp(6));
            if(sel)cell.setBackground(roundStroke(Color.TRANSPARENT,16,themePrimary()));
            cell.setOnClickListener(v->{if(Store.colorTheme(this)==idx)return;
                haptic(v);Store.setColorTheme(this,idx);colorTheme=idx;applyThemeInPlace();scheduleWidgetUpdate();NextLessonWidget.updateAll(this);});
            themeColors.addView(cell,new LinearLayout.LayoutParams(0,-2,1));
        }
        setCard.addView(themeColors);
        setCard.addView(tv("حجم الخط",15,C_TEXT,true));
        setCard.addView(tv("خصّص حجم الخط العربي والإنجليزي كلًّا على حدة (70٪ – 150٪)",12,C_MUTED,false));
        setCard.addView(fontSliderRow(true));
        setCard.addView(fontSliderRow(false));
        LinearLayout themeRow=rowL();
        themeRow.addView(tv("الوضع الليلي",15,C_TEXT,true),new LinearLayout.LayoutParams(0,-2,1));
        Switch sw=styledSwitch();sw.setChecked(dark);
        sw.setOnCheckedChangeListener((b,chk)->{Store.setDark(this,chk);rebuildInPlace();});
        themeRow.addView(sw);setCard.addView(themeRow);
        LinearLayout gCal=settingsGroup(body,"📅 التقويم الأكاديمي والإجازات",
            "تقويم أكاديمي فصل دراسي أسبوع إجازة عطلة صورة calendar term semester week holiday vacation");
        setCard=card();gCal.addView(setCard);
        // ===== التقويم الأكاديمي: حدود الفصلين + الإجازات =====
        setCard.addView(tv("📅 التقويم الأكاديمي (الفصلان والإجازات)",16,C_TEXT,true));
        setCard.addView(tv("حدّد الأسبوع الأول والأخير في كل فصل دراسي وأيام العطل والإجازات؛ تُحسب منها أسابيع الحضور والغياب ودرجات انضباط الصف، وأسابيع الإجازة الكاملة لا تُرقَّم.",12,C_MUTED,false));
        // ===== مصدر التقويم الأكاديمي من الإنترنت: سعودي / مصري =====
        setCard.addView(tv("🌐 مصدر التقويم الأكاديمي من الإنترنت",15,C_TEXT,true));
        setCard.addView(tv("اختر التقويم السعودي أو المصري وسيجلبه التطبيق من الإنترنت من الجهة الرسمية التعليمية ويحدّثه تلقائيًا: حدود الفصلين والعطل والأعياد والإجازات المطولة تنزل في «العطل والإجازات» وتتفعّل في حضور وغياب الطلاب، وفترات الاختبارات تنزل في التقويم المدرسي، وتُحسب أسابيع وأيام الدراسة والإجازات وأيام الاختبارات منها. تعديلاتك اليدوية محفوظة ولا تُمس.",12,C_MUTED,false));
        if(!Store.academicReady(this))
            setCard.addView(tv("⏳ التقويم الأكاديمي غير محدّث بعد: أيام الدراسة المحسوبة 0 وأسابيع الدراسة 0، ولا تُحتسب إجازات ولا أيام اختبارات (0) حتى تختار التقويم السعودي أو المصري وينجح تحديثه من الإنترنت من الجهة الرسمية التعليمية.",13,accentText(ORANGE),true));
        LinearLayout calSrcRow=rowL();
        String calCountry=AcademicCalendar.country(this);
        Button saBtn="sa".equals(calCountry)?primaryBtn("✓ 🇸🇦 التقويم السعودي",TEAL):ghostBtn("🇸🇦 التقويم السعودي",TEAL);
        Button egBtn="eg".equals(calCountry)?primaryBtn("✓ 🇪🇬 التقويم المصري",ORANGE):ghostBtn("🇪🇬 التقويم المصري",ORANGE);
        saBtn.setSingleLine(false);egBtn.setSingleLine(false);
        saBtn.setOnClickListener(v->selectAcademicCountry("sa"));
        egBtn.setOnClickListener(v->selectAcademicCountry("eg"));
        calSrcRow.addView(saBtn);calSrcRow.addView(egBtn);setCard.addView(calSrcRow);
        if(!calCountry.isEmpty()){
            int[] calCounts=AcademicCalendar.counts(this);
            String calInfo=(Store.academicReady(this)?tr("التقويم المستخدم: "):tr("التقويم المختار (بانتظار التحديث من الإنترنت): "))+tr("sa".equals(calCountry)?"السعودي":"المصري")
                +" "+AcademicCalendar.academicYear(this)
                +"\n"+tr("المصدر: ")+AcademicCalendar.sourceName(this)
                +(AcademicCalendar.dataUpdated(this).isEmpty()?"":"\n"+tr("بيانات التقويم محدثة بتاريخ: ")+AcademicCalendar.dataUpdated(this))
                +(AcademicCalendar.lastUpdatedText(this).isEmpty()?"":"\n"+tr("آخر تحديث من الإنترنت: ")+AcademicCalendar.lastUpdatedText(this))
                +("offline".equals(AcademicCalendar.lastStatus(this))?"\n"+tr(Store.academicReady(this)?"آخر محاولة لم تتصل بالإنترنت — تبقى آخر بيانات رسمية مطبقة كما هي.":"آخر محاولة لم تتصل بالإنترنت — تبقى أيام وأسابيع الدراسة 0 حتى ينجح التحديث."):"")
                +"\n"+tr("من التقويم: ")+calCounts[0]+tr(" إجازة/عطلة مفعّلة في الحضور، و")+calCounts[1]+tr(" فترة اختبارات في التقويم المدرسي.");
            setCard.addView(tvRaw(calInfo,13,C_MUTED,false));
            LinearLayout calAutoRow=rowL();
            calAutoRow.addView(tv("التحديث التلقائي من الإنترنت (يوميًا)",14,C_TEXT,true),new LinearLayout.LayoutParams(0,-2,1));
            Switch calAutoSw=styledSwitch();calAutoSw.setChecked(AcademicCalendar.autoUpdate(this));
            calAutoSw.setOnCheckedChangeListener((b,chk)->{AcademicCalendar.setAutoUpdate(this,chk);
                Toast.makeText(this,tr(chk?"التحديث التلقائي للتقويم مفعّل":"التحديث التلقائي للتقويم متوقف"),Toast.LENGTH_SHORT).show();});
            calAutoRow.addView(calAutoSw);setCard.addView(calAutoRow);
            Button calRefresh=primaryBtn("🔄 تحديث التقويم الآن من الإنترنت",PURPLE);
            calRefresh.setLayoutParams(fullW(52));calRefresh.setSingleLine(false);
            calRefresh.setOnClickListener(v->{calRefresh.setEnabled(false);calRefresh.setText(tr("جارٍ تحديث التقويم من الإنترنت…"));
                AcademicCalendar.refresh(this,(ok,msg)->{syncHolidayEvents();scheduleAllAsync();
                    Toast.makeText(this,tr("online".equals(msg)?"حُدّث التقويم الأكاديمي من الإنترنت ✅ وطُبّق تلقائيًا":Store.academicReady(this)?"تعذر الاتصال بالإنترنت — تبقى آخر بيانات رسمية مطبقة كما هي":"تعذر الاتصال بالإنترنت — تبقى أيام وأسابيع الدراسة 0 حتى ينجح تحديث التقويم"),Toast.LENGTH_LONG).show();
                    showTabInPlace();});});
            setCard.addView(calRefresh);
        }
        setCard.addView(termDateRow(1,true));
        setCard.addView(termDateRow(1,false));
        setCard.addView(termDateRow(2,true));
        setCard.addView(termDateRow(2,false));
        setCard.addView(tvRaw(tr("أيام الدراسة المحسوبة: ")+Store.studyDays(this)
            +"  •  "+tr("أسابيع الدراسة المحسوبة: ")+Store.totalWeeks(this)
            +"  •  "+tr("أيام الإجازات المحسوبة: ")+Store.holidayDays(this)
            +"  •  "+tr("أيام الاختبارات المحسوبة: ")+Store.examDays(this)
            +(Store.academicReady(this)
                ?"\n"+tr("الفصل الأول: ")+shortDate(Store.termStart(this,1))+" – "+shortDate(Store.termEnd(this,1))
                +"  •  "+tr("الفصل الثاني: ")+shortDate(Store.termStart(this,2))+" – "+shortDate(Store.termEnd(this,2))
                :""),13,accentText(Store.academicReady(this)?TEAL:ORANGE),true));
        setCard.addView(tvRaw(weekStatusText(),14,Store.academicReady(this)?TEAL:ORANGE,true));
        setCard.addView(tv("🏖 العطل والإجازات",15,C_TEXT,true));
        java.util.List<Store.Holiday> hols=Store.academicReady(this)?Store.holidays(this):new java.util.ArrayList<>();
        if(hols.isEmpty())setCard.addView(tv(Store.academicReady(this)?"لا إجازات محددة بعد":"لا إجازات محسوبة بعد (0) — حدّث التقويم الأكاديمي من الإنترنت أولًا",12,C_MUTED,false));
        for(Store.Holiday h:hols){
            LinearLayout hr=rowL();
            hr.addView(tvRaw("🏖 "+tr(h.kind)+" — "+h.name+"  •  "+shortDate(h.start)+(h.end.equals(h.start)?"":" – "+shortDate(h.end)),14,C_TEXT,false),
                new LinearLayout.LayoutParams(0,-2,1));
            Button delH=ghostBtn("حذف",RED);
            delH.setLayoutParams(new LinearLayout.LayoutParams(dp(84),dp(44)));
            final Store.Holiday fh=h;
            delH.setOnClickListener(v->confirmDelete("حذف إجازة",
                "هل تريد حذف إجازة «"+fh.name+"» ("+shortDate(fh.start)+" – "+shortDate(fh.end)+")؟ ستُحذف أيضًا من التقويم المدرسي ولن تُحتسب إجازة في حضور وغياب الطلاب.",
                ()->{java.util.List<Store.Holiday> l=Store.holidays(this);
                    l.removeIf(x->x.id==fh.id);Store.saveHolidays(this,l);
                    if(fh.source!=null&&fh.source.contains(":"))AcademicCalendar.suppress(this,fh.source.substring(fh.source.indexOf(':')+1));
                    removeLinkedEvent(fh);scheduleAllAsync();
                    Toast.makeText(this,tr("حُذفت الإجازة"),Toast.LENGTH_SHORT).show();showTabInPlace();}));
            hr.addView(delH);setCard.addView(hr);
        }
        LinearLayout calBtns=rowL();
        Button addHol=primaryBtn("＋ إضافة إجازة يدويًا",ORANGE);
        addHol.setSingleLine(false);addHol.setTextSize(13*fontScale);
        addHol.setOnClickListener(v->holidayDialog());
        Button imgCal=primaryBtn("📷 تحديد الأسابيع من صورة",PURPLE);
        imgCal.setSingleLine(false);imgCal.setTextSize(13*fontScale);
        imgCal.setOnClickListener(v->calendarImageChooser());
        calBtns.addView(addHol);calBtns.addView(imgCal);setCard.addView(calBtns);
        setCard.addView(tv("من صورة التقويم المدرسي (كاميرا أو معرض) سيقرأ التطبيق تواريخ الفصلين والإجازات، وستظهر معاينة قابلة للتعديل قبل الحفظ.",12,C_MUTED,false));
        LinearLayout gData=settingsGroup(body,"🗑 البيانات والمسح",
            "مسح حذف مدخلات بيانات clear delete data erase");
        setCard=card();gData.addView(setCard);
        setCard.addView(tv("مسح مدخلات التطبيق",15,accentText(RED),true));
        setCard.addView(tv("اختر ما تريد مسحه فقط، أو اختر «مسح كافة بيانات التطبيق» لتحديد الكل ومسح كل معلومات التطبيق. سيُطلب تأكيد قبل المسح.",12,C_MUTED,false));
        Button clearB=primaryBtn("🗑 مسح مدخلات محددة…",RED);
        clearB.setLayoutParams(fullW(52));
        clearB.setOnClickListener(v->clearDataDialog());
        setCard.addView(clearB);
        if(Build.VERSION.SDK_INT>=31){
            AlarmManager am=(AlarmManager)getSystemService(ALARM_SERVICE);
            if(!am.canScheduleExactAlarms()){
                Button ex=primaryBtn("السماح بالمنبهات الدقيقة للتنبيه في موعده",ORANGE);
                ex.setLayoutParams(fullW(54));
                ex.setOnClickListener(v->startActivity(new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                    Uri.parse("package:"+getPackageName()))));
                exactBox.addView(ex);
            }
        }
        LinearLayout gBackup=settingsGroup(body,"💾 النسخ الاحتياطي والاستعادة",
            "نسخة احتياطية استعادة حفظ تصدير استيراد backup restore export import save");
        LinearLayout bkCard=card();gBackup.addView(bkCard);
        LinearLayout bkRow=rowL();
        Button bkExp=primaryBtn("💾 نسخة احتياطية",TEAL);
        Button bkImp=primaryBtn("↩ استعادة نسخة",PURPLE);
        bkExp.setOnClickListener(v->exportBackup());
        bkImp.setOnClickListener(v->importBackup());
        bkRow.addView(bkExp);bkRow.addView(bkImp);bkCard.addView(bkRow);
        bkCard.addView(tv("النسخة تشمل الحصص والإشراف والاحتياطي والطلاب والحضور والمشاركات والواجب والدرجات والتقويم والإعدادات (دون رمز القفل). اختر مكان الحفظ (الجهاز أو Google Drive) من منتقي الملفات.",12,C_MUTED,false));
        bkCard.addView(tv("لا يوجد حفظ تلقائي: لا تُحفظ أي نسخة إلا عندما تضغط زر الحفظ بنفسك. بياناتك داخل التطبيق لا تُحذف إلا بتأكيد منك.",12,C_MUTED,false));
        Button bkNow=ghostBtn("💾 حفظ نسخة الآن في Download/schedule",TEAL);
        bkNow.setLayoutParams(fullW(50));
        bkNow.setOnClickListener(v->{haptic(v);
            new Thread(()->{boolean ok=false;try{ok=AutoBackup.runNow(getApplicationContext());}catch(Exception ignored){}
                final boolean done=ok;
                runOnUiThread(()->Toast.makeText(this,tr(done?"تم حفظ النسخة الاحتياطية في Download/schedule ✅":"تعذّر حفظ النسخة الاحتياطية"),Toast.LENGTH_LONG).show());}).start();});
        bkCard.addView(bkNow);
        LinearLayout gAbout=settingsGroup(body,"ℹ️ حول التطبيق والتحديث",
            "حول إصدار دليل استخدام تحديث about version guide update");
        LinearLayout about=card();gAbout.addView(about);
        about.addView(tv("Schedule — إصدار 7.7.0",15,C_TEXT,true));
        Button guideB=ghostBtn("📖 دليل الاستخدام السريع",TEAL);
        guideB.setLayoutParams(fullW(52));guideB.setSingleLine(false);
        guideB.setOnClickListener(v->{haptic(v);userGuideDialog();});
        about.addView(guideB);
        Button updB=primaryBtn(Updater.updateAvailable(this)?"🔄 تحديث التطبيق 🔴":"🔄 تحديث التطبيق",themePrimary());
        updateBtn=updB;
        updB.setLayoutParams(fullW(52));
        updB.setOnClickListener(v->{haptic(v);Updater.check(this);});
        about.addView(updB);
        about.addView(tv("جداول المعلمين والفصول، مسح واستيراد aSc، إشراف البوابة، وتنبيه قبل كل حصة. البيانات محفوظة على الجهاز فقط.",13,C_MUTED,false));
        filterSettings();
    }

    Button btn(String s,int bg){return primaryBtn(s,bg);}
    EditText field(LinearLayout p,String hint,String val){
        EditText e=input(hint);e.setText(val);p.addView(e);return e;}
    AutoCompleteTextView autoField(LinearLayout p,String label,String hint,String val,Collection<String> suggestions){
        p.addView(tv(label,14,C_MUTED,true));
        AutoCompleteTextView e=new AutoCompleteTextView(this);
        e.setHint(tr(hint));e.setText(val);e.setSingleLine(true);e.setThreshold(1);
        e.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);e.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
        e.setTextColor(C_TEXT);e.setHintTextColor(C_MUTED);e.setTextSize(16);
        e.setBackground(roundStroke(C_CARD,16,C_LINE));e.setPadding(dp(16),dp(13),dp(16),dp(13));
        List<String> sug=new ArrayList<>(new LinkedHashSet<>(suggestions));
        Collections.sort(sug,String.CASE_INSENSITIVE_ORDER);
        e.setDropDownBackgroundDrawable(roundStroke(C_CARD,14,C_LINE));
        e.setAdapter(spinnerAdapter(sug));
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);
        lp.setMargins(0,dp(7),0,dp(12));e.setLayoutParams(lp);
        p.addView(e);return e;}
    void editDialog(Store.Entry orig){
        Store.Entry e=orig==null?new Store.Entry():orig;
        if(orig==null){e.id=System.currentTimeMillis();e.start=8*60;e.end=8*60+45;}
        LinearLayout form=col();form.setLayoutDirection(dir());form.setPadding(dp(20),dp(10),dp(20),dp(10));
        Set<String> teachers=new LinkedHashSet<>(),subjects=new LinkedHashSet<>(),classesSet=new LinkedHashSet<>();
        for(Store.Entry x:entries){teachers.add(x.teacher);subjects.add(subjectName(x.subject));classesSet.addAll(classSet(x.classes));}
        AutoCompleteTextView teacher=autoField(form,"اسم المعلم","اختر من القائمة أو اكتب اسمًا جديدًا",e.teacher,teachers);
        AutoCompleteTextView subject=autoField(form,"المادة","اختر من القائمة أو اكتب مادة جديدة",subjectName(e.subject),subjects);
        AutoCompleteTextView classes=autoField(form,"الفصول","مثال: 11A أو 7/1، 7/2",e.classes,classesSet);
        form.addView(tv("اليوم",14,C_MUTED,true));
        Spinner day=newSpinner();
        day.setAdapter(spinnerAdapter(Lang.days()));
        day.setSelection(e.day);
        day.setBackground(roundStroke(C_CARD,14,C_LINE));day.setPadding(dp(10),dp(8),dp(10),dp(8));
        form.addView(day);
        int[] times={e.start,e.end};
        LinearLayout timeRow=rowL();
        Button startB=ghostBtn("",NAVY),endB=ghostBtn("",TEAL);
        Runnable upd=()->{startB.setText(tr("البداية: "+Store.fmt(times[0])));endB.setText(tr("النهاية: "+Store.fmt(times[1])));};
        upd.run();timeRow.addView(startB);timeRow.addView(endB);form.addView(timeRow);
        startB.setOnClickListener(v->new TimePickerDialog(this,dialogTheme(),(tp,h,m)->{times[0]=h*60+m;upd.run();},times[0]/60,times[0]%60,false).show());
        endB.setOnClickListener(v->new TimePickerDialog(this,dialogTheme(),(tp,h,m)->{times[1]=h*60+m;upd.run();},times[1]/60,times[1]%60,false).show());
        form.addView(tv("ملاحظات (اختياري)",14,C_MUTED,true));
        EditText notes=input("ملاحظات");notes.setText(e.notes);form.addView(notes);
        ScrollView sv=new ScrollView(this);sv.addView(form);
        dlgBuilder().setTitle(tr(orig==null?"إضافة حصة":"تعديل الحصة")).setView(sv)
            .setPositiveButton(tr("حفظ"),(d,w)->{
                String t=teacher.getText().toString().trim(),s=subject.getText().toString().trim(),cl=classes.getText().toString().trim();
                if((t.isEmpty()&&!"class".equals(e.source))||s.isEmpty()||cl.isEmpty()){Toast.makeText(this,tr("املأ اسم المعلم والمادة والفصول"),Toast.LENGTH_LONG).show();return;}
                if(times[1]<=times[0]){Toast.makeText(this,tr("وقت النهاية يجب أن يكون بعد البداية"),Toast.LENGTH_LONG).show();return;}
                Store.Entry ne=new Store.Entry();ne.id=e.id;ne.teacher=t;ne.subject=s;ne.classes=cl;
                ne.source=e.source;ne.supervisor=e.supervisor;
                ne.notes=notes.getText().toString().trim();ne.day=day.getSelectedItemPosition();ne.start=times[0];ne.end=times[1];
                String conflict=conflict(ne);
                Runnable doSave=()->{
                    entries.removeIf(x->x.id==ne.id);entries.add(ne);
                    Collections.sort(entries,(x,y)->x.day!=y.day?x.day-y.day:x.start-y.start);
                    Store.save(this,entries);scheduleAllAsync();refresh();
                    Toast.makeText(this,tr("تم حفظ الحصة وضبط التنبيه"),Toast.LENGTH_SHORT).show();};
                if(conflict!=null)
                    dlgBuilder().setTitle(tr("تعارض في الجدول")).setMessage(tr(conflict+"\n\nهل تحفظ رغم التعارض؟"))
                        .setPositiveButton(tr("حفظ رغم التعارض"),(d2,w2)->doSave.run())
                        .setNegativeButton(tr("رجوع للتعديل"),null).show();
                else doSave.run();
            })
            .setNegativeButton(tr("إلغاء"),null).show();
    }
    String conflict(Store.Entry ne){
        Set<String> myClasses=classSet(ne.classes);
        for(Store.Entry x:entries){
            if(x.id==ne.id||x.day!=ne.day) continue;
            if(!(ne.start<x.end&&x.start<ne.end)) continue;
            boolean sameTeacher=x.teacher.trim().equalsIgnoreCase(ne.teacher.trim());
            Set<String> shared=new HashSet<>(myClasses);shared.retainAll(classSet(x.classes));
            if(sameTeacher||!shared.isEmpty())
                return "يوجد تداخل يوم "+Lang.day(ne.day)+" مع حصة "+subjectName(x.subject)+" للمعلم "+x.teacher+
                    " (الفصول: "+x.classes+") من "+Store.fmt(x.start)+" إلى "+Store.fmt(x.end)+
                    (sameTeacher?" — نفس المعلم":" — نفس الفصل: "+shared);
        }
        return null;
    }
    Set<String> classSet(String s){
        Set<String> out=new HashSet<>();
        for(String p:s.split("[،,؛\\s]+")) if(!p.trim().isEmpty()) out.add(p.trim());
        return out;
    }
    void shareText(){
        StringBuilder sb=new StringBuilder("جدول المدرسة\n");
        int cur=-1;
        for(Store.Entry e:entries){
            if(e.day!=cur){cur=e.day;sb.append("\n").append(Lang.dayLabel(cur)).append(":\n");}
            sb.append(Store.fmt(e.start)).append("–").append(Store.fmt(e.end)).append(" | ")
              .append(subjectName(e.subject)).append(" | ").append(dispTeacher(e.teacher)).append(tr(" | الفصول: ")).append(e.classes);
            if(!e.notes.isEmpty()) sb.append(" | ").append(e.notes);
            sb.append("\n");
        }
        if(entries.isEmpty()) sb.append("لا توجد حصص بعد.\n");
        Intent i=new Intent(Intent.ACTION_SEND);i.setType("text/plain");
        i.putExtra(Intent.EXTRA_SUBJECT,tr("جدول المدرسة"));i.putExtra(Intent.EXTRA_TEXT,tr(sb.toString()));
        startActivity(Intent.createChooser(i,tr("مشاركة الجدول")));
    }

    // ===== التقويم الأكاديمي: إدخال يدوي أو من صورة =====
    /** اختيار دولة التقويم: تطبيق فوري ثم تحديث من الإنترنت */
    void selectAcademicCountry(String country){
        AcademicCalendar.selectCountry(this,country);
        Toast.makeText(this,tr("جارٍ جلب التقويم الأكاديمي من الإنترنت من الجهة الرسمية التعليمية…"),Toast.LENGTH_LONG).show();
        showTabInPlace();
        AcademicCalendar.refresh(this,(ok2,msg)->{
            if(ok2){syncHolidayEvents();scheduleAllAsync();
                Toast.makeText(this,tr("sa".equals(country)?"طُبّق التقويم الأكاديمي السعودي ✅":"طُبّق التقويم الأكاديمي المصري ✅"),Toast.LENGTH_LONG).show();}
            else Toast.makeText(this,tr(Store.academicReady(this)
                ?"تعذر الاتصال بالإنترنت — تبقى آخر بيانات رسمية مطبقة كما هي"
                :"تعذر الاتصال بالإنترنت — تبقى أيام وأسابيع الدراسة 0 حتى ينجح تحديث التقويم"),Toast.LENGTH_LONG).show();
            showTabInPlace();});
    }
    LinearLayout termDateRow(int term,boolean isStart){
        LinearLayout r=rowL();
        String label=(term==1?"الفصل الدراسي الأول":"الفصل الدراسي الثاني")
            +(isStart?" — بداية الأسبوع الأول":" — نهاية الأسبوع الأخير");
        r.addView(tv(label,14,C_TEXT,true),new LinearLayout.LayoutParams(0,-2,1));
        Button b=ghostBtn("",TEAL);
        b.setText(Store.academicReady(this)?shortDate(isStart?Store.termStart(this,term):Store.termEnd(this,term)):tr("غير محددة (0)"));
        b.setLayoutParams(new LinearLayout.LayoutParams(dp(130),dp(46)));
        b.setOnClickListener(v->{
            Calendar sc=Store.academicReady(this)?Store.parseDate(isStart?Store.termStart(this,term):Store.termEnd(this,term)):null;
            if(sc==null)sc=Calendar.getInstance();
            new DatePickerDialog(this,dialogTheme(),(dp2,y,m,d)->{
                String iso=String.format(Locale.US,"%04d-%02d-%02d",y,m+1,d);
                if(isStart)Store.setTermStart(this,term,iso);else Store.setTermEnd(this,term,iso);AcademicCalendar.markTermManual(this);
                if(Store.termEnd(this,term).compareTo(Store.termStart(this,term))<0)
                    Toast.makeText(this,tr("تنبيه: نهاية الفصل قبل بدايته — راجع التواريخ"),Toast.LENGTH_LONG).show();
                stuAttWeek=Store.weekOfDate(this,stuDate.isEmpty()?todayStr():stuDate);
                stuWeek=Store.weekOfDate(this,todayStr());
                Toast.makeText(this,tr("حُفظ التقويم الأكاديمي — أسابيع الدراسة: ")+Store.totalWeeks(this),Toast.LENGTH_LONG).show();
                showTabInPlace();
            },sc.get(Calendar.YEAR),sc.get(Calendar.MONTH),sc.get(Calendar.DAY_OF_MONTH)).show();});
        r.addView(b);return r;
    }
    void holidayDialog(){
        LinearLayout form=col();form.setLayoutDirection(dir());form.setPadding(dp(20),dp(10),dp(20),dp(10));
        EditText name=field(form,"اسم الإجازة (مثال: إجازة منتصف الفصل)","");
        String[] dates={todayStr(),todayStr()};
        Button sB=ghostBtn("",TEAL),eB=ghostBtn("",ORANGE);
        Runnable upd=()->{sB.setText(tr("من: ")+shortDate(dates[0]));eB.setText(tr("إلى: ")+shortDate(dates[1]));};
        upd.run();
        sB.setOnClickListener(v->pickDate(dates[0],iso->{dates[0]=iso;if(dates[1].compareTo(iso)<0)dates[1]=iso;upd.run();}));
        eB.setOnClickListener(v->pickDate(dates[1],iso->{dates[1]=iso;upd.run();}));
        LinearLayout r=rowL();r.addView(sB);r.addView(eB);form.addView(r);
        dlgBuilder().setTitle(tr("🏖 إضافة إجازة")).setView(form)
            .setPositiveButton(tr("حفظ الإجازة"),(d,w)->{
                if(dates[1].compareTo(dates[0])<0){Toast.makeText(this,tr("نهاية الإجازة قبل بدايتها"),Toast.LENGTH_LONG).show();return;}
                Store.Holiday h=new Store.Holiday();h.id=System.currentTimeMillis();
                h.name=name.getText().toString().trim();if(h.name.isEmpty())h.name="إجازة";
                h.start=dates[0];h.end=dates[1];
                java.util.List<Store.Holiday> l=Store.holidays(this);l.add(h);Store.saveHolidays(this,l);syncHolidayToEvent(h);scheduleAllAsync();
                Toast.makeText(this,tr("حُفظت الإجازة ✅ وستظهر في التقويم المدرسي وتتفعّل في حضور وغياب الطلاب"),Toast.LENGTH_LONG).show();showTabInPlace();})
            .setNegativeButton(tr("إلغاء"),null).show();
    }
    interface DatePick{void onPick(String iso);}
    void pickDate(String cur,DatePick cb){
        Calendar sc=Store.parseDate(cur);if(sc==null)sc=Calendar.getInstance();
        new DatePickerDialog(this,dialogTheme(),(dp2,y,m,d)->cb.onPick(
            String.format(Locale.US,"%04d-%02d-%02d",y,m+1,d)),
            sc.get(Calendar.YEAR),sc.get(Calendar.MONTH),sc.get(Calendar.DAY_OF_MONTH)).show();
    }
    void calendarImageChooser(){
        String[] opts={tr("📷 الكاميرا — صوّر التقويم المدرسي"),tr("🖼 صورة من المعرض")};
        dlgBuilder().setTitle(tr("تحديد الأسابيع من صورة"))
            .setItems(opts,(d,w)->{
                try{
                    if(w==0){
                        ContentValues cv=new ContentValues();
                        cv.put(MediaStore.Images.Media.DISPLAY_NAME,"academic-calendar-"+System.currentTimeMillis()+".jpg");
                        cv.put(MediaStore.Images.Media.MIME_TYPE,"image/jpeg");
                        if(Build.VERSION.SDK_INT>=29)cv.put(MediaStore.Images.Media.RELATIVE_PATH,"Pictures/schedule");
                        cameraUri=getContentResolver().insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI,cv);
                        Intent i=new Intent(MediaStore.ACTION_IMAGE_CAPTURE);
                        if(cameraUri!=null)i.putExtra(MediaStore.EXTRA_OUTPUT,cameraUri);
                        startActivityForResult(i,501);
                    }else{
                        Intent i=new Intent(Intent.ACTION_GET_CONTENT);
                        i.setType("image/*");i.addCategory(Intent.CATEGORY_OPENABLE);
                        startActivityForResult(Intent.createChooser(i,tr("اختر صورة التقويم المدرسي")),502);
                    }
                }catch(Exception e){Toast.makeText(this,tr("تعذّر فتح الاختيار"),Toast.LENGTH_LONG).show();}
            }).setNegativeButton(tr("إلغاء"),null).show();
    }
    void importCalendarImage(Uri uri){
        ProgressDialog pd=ProgressDialog.show(this,tr("قراءة التقويم المدرسي"),tr("جارٍ قراءة الصورة واستخراج تواريخ الفصلين والإجازات…"),true,false);
        new Thread(()->{
            try{
                Bitmap bmp=decodeUri(uri);
                String text=OcrEngine.recognize(this,bmp);
                runOnUiThread(()->{pd.dismiss();previewCalendarImport(text);});
            }catch(Exception e){
                runOnUiThread(()->{pd.dismiss();
                    dlgBuilder().setTitle(tr("تعذّرت القراءة"))
                        .setMessage(tr("حدث خطأ أثناء قراءة الصورة. جرّب صورة أوضح بإضاءة جيدة ودون ميل."))
                        .setPositiveButton(tr("حسنًا"),null).show();});
            }
        }).start();
    }
    static String normDigits(String t){
        StringBuilder sb=new StringBuilder();
        for(char ch:t.toCharArray()){
            if(ch>='٠'&&ch<='٩')sb.append((char)('0'+ch-'٠'));
            else if(ch>='۰'&&ch<='۹')sb.append((char)('0'+ch-'۰'));
            else sb.append(ch);}
        return sb.toString();
    }
    /** استخراج التواريخ من نص: yyyy-MM-dd أو dd/MM/yyyy أو «d شهر yyyy» عربي/إنجليزي */
    static java.util.List<String> extractDates(String line){
        java.util.List<String> out=new ArrayList<>();
        String t=normDigits(line);
        java.util.regex.Matcher m=java.util.regex.Pattern
            .compile("(\\d{4})[-/](\\d{1,2})[-/](\\d{1,2})").matcher(t);
        while(m.find())out.add(String.format(Locale.US,"%04d-%02d-%02d",
            Integer.parseInt(m.group(1)),Integer.parseInt(m.group(2)),Integer.parseInt(m.group(3))));
        if(!out.isEmpty())return out;
        m=java.util.regex.Pattern.compile("(\\d{1,2})[-/](\\d{1,2})[-/](\\d{4})").matcher(t);
        while(m.find())out.add(String.format(Locale.US,"%04d-%02d-%02d",
            Integer.parseInt(m.group(3)),Integer.parseInt(m.group(2)),Integer.parseInt(m.group(1))));
        if(!out.isEmpty())return out;
        String[][] months={{"يناير","january","jan"},{"فبراير","february","feb"},{"مارس","march","mar"},
            {"أبريل","ابريل","april","apr"},{"مايو","may"},{"يونيو","june","jun"},
            {"يوليو","july","jul"},{"أغسطس","اغسطس","august","aug"},{"سبتمبر","september","sep"},
            {"أكتوبر","اكتوبر","october","oct"},{"نوفمبر","november","nov"},{"ديسمبر","december","dec"}};
        String low=t.toLowerCase(Locale.US);
        for(int i=0;i<12;i++)for(String mn:months[i]){
            int idx=low.indexOf(mn);if(idx<0)continue;
            java.util.regex.Matcher dm=java.util.regex.Pattern.compile("(\\d{1,2})").matcher(t.substring(0,idx));
            String day=null;while(dm.find())day=dm.group(1);
            java.util.regex.Matcher ym=java.util.regex.Pattern.compile("(\\d{4})").matcher(t.substring(idx));
            if(day!=null&&ym.find())out.add(String.format(Locale.US,"%04d-%02d-%02d",
                Integer.parseInt(ym.group(1)),i+1,Integer.parseInt(day)));
            break;}
        return out;
    }
    /** معاينة قابلة للتعديل لتواريخ الفصلين والإجازات المستخرجة من صورة */
    void previewCalendarImport(String raw){
        String t1s=Store.termStart(this,1),t1e=Store.termEnd(this,1),
               t2s=Store.termStart(this,2),t2e=Store.termEnd(this,2);
        java.util.List<String> holLines=new ArrayList<>();
        boolean foundAny=false;
        for(String line0:raw.split("\\n")){
            String line=line0.trim();if(line.isEmpty())continue;
            java.util.List<String> ds=extractDates(line);if(ds.isEmpty())continue;
            foundAny=true;
            boolean term1=line.contains("الأول")||line.contains("الاول")||line.toLowerCase(Locale.US).contains("first term")||line.contains("فصل 1")||line.contains("فصل١");
            boolean term2=line.contains("الثاني")||line.toLowerCase(Locale.US).contains("second term")||line.contains("فصل 2")||line.contains("فصل٢");
            boolean hol=line.contains("إجازة")||line.contains("اجازة")||line.contains("عطلة")
                ||line.toLowerCase(Locale.US).contains("holiday")||line.toLowerCase(Locale.US).contains("vacation");
            boolean start=line.contains("بداية")||line.contains("يبدأ")||line.contains("الأسبوع الأول")
                ||line.toLowerCase(Locale.US).contains("start")||line.toLowerCase(Locale.US).contains("begin");
            boolean end=line.contains("نهاية")||line.contains("ينتهي")||line.contains("الأسبوع الأخير")
                ||line.toLowerCase(Locale.US).contains("end");
            if(hol&&!term1&&!term2){
                String nm=line.replaceAll("[0-9٠-٩/\\-–—:]+"," ").replaceAll("\\s+"," ").trim();
                if(nm.isEmpty())nm="إجازة";
                holLines.add(nm+" | "+ds.get(0)+" | "+(ds.size()>1?ds.get(1):ds.get(0)));
            }else if(term1||term2){
                if(ds.size()>=2){if(term1){t1s=ds.get(0);t1e=ds.get(1);}else{t2s=ds.get(0);t2e=ds.get(1);}}
                else if(end){if(term1)t1e=ds.get(0);else t2e=ds.get(0);}
                else{if(term1)t1s=ds.get(0);else t2s=ds.get(0);}
            }
        }
        LinearLayout form=col();form.setLayoutDirection(dir());form.setPadding(dp(20),dp(10),dp(20),dp(10));
        form.addView(wizardHeader(2));
        form.addView(tv(foundAny?"راجع التواريخ المستخرجة وعدّلها قبل الحفظ (الصيغة: سنة-شهر-يوم):"
            :"لم نستخرج تواريخ واضحة من الصورة؛ عدّل التواريخ يدويًا هنا أو ألغِ وجرّب صورة أوضح:",13,C_MUTED,false));
        form.addView(tv("الفصل الدراسي الأول — بداية الأسبوع الأول",14,C_TEXT,true));
        EditText f1s=field(form,"yyyy-MM-dd",t1s);
        form.addView(tv("الفصل الدراسي الأول — نهاية الأسبوع الأخير",14,C_TEXT,true));
        EditText f1e=field(form,"yyyy-MM-dd",t1e);
        form.addView(tv("الفصل الدراسي الثاني — بداية الأسبوع الأول",14,C_TEXT,true));
        EditText f2s=field(form,"yyyy-MM-dd",t2s);
        form.addView(tv("الفصل الدراسي الثاني — نهاية الأسبوع الأخير",14,C_TEXT,true));
        EditText f2e=field(form,"yyyy-MM-dd",t2e);
        form.addView(tv("🏖 الإجازات (سطر لكل إجازة: الاسم | من | إلى) — تُضاف إلى إجازاتك الحالية",14,C_TEXT,true));
        EditText fHol=field(form,"إجازة منتصف الفصل | 2026-11-01 | 2026-11-05",String.join("\n",holLines));
        fHol.setSingleLine(false);fHol.setMinLines(3);fHol.setGravity(Gravity.TOP|Gravity.START);
        ScrollView sv=new ScrollView(this);sv.addView(form);
        AlertDialog calDlg=dlgBuilder().setTitle(tr("معاينة التقويم الأكاديمي من الصورة")).setView(sv)
            .setPositiveButton(tr("التالي: الملخص"),null)
            .setNegativeButton(tr("إلغاء"),null).create();
        calDlg.setOnShowListener(d0->calDlg.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v0->{
                String[] vals={f1s.getText().toString().trim(),f1e.getText().toString().trim(),
                    f2s.getText().toString().trim(),f2e.getText().toString().trim()};
                for(String v:vals)if(Store.parseDate(normDigits(v))==null){
                    Toast.makeText(this,tr("تاريخ غير صحيح: ")+v,Toast.LENGTH_LONG).show();return;}
                int holCount=0;
                for(String hl:fHol.getText().toString().split("\n")){
                    String[] parts=hl.split("\\|");if(parts.length<2)continue;
                    if(Store.parseDate(normDigits(parts[1].trim()))!=null)holCount++;}
                String calSum=tr("• الفصل الأول: ")+shortDate(normDigits(vals[0]))+" – "+shortDate(normDigits(vals[1]))+"\n"
                    +tr("• الفصل الثاني: ")+shortDate(normDigits(vals[2]))+" – "+shortDate(normDigits(vals[3]))+"\n"
                    +tr("• إجازات ستُضاف إلى الحالية: ")+holCount+"\n"
                    +tr("• لن يتغير التقويم الحالي حتى تضغط تأكيد الحفظ.");
                importSummaryDialog(calSum,()->{
                Store.setTermStart(this,1,normDigits(vals[0]));Store.setTermEnd(this,1,normDigits(vals[1]));
                Store.setTermStart(this,2,normDigits(vals[2]));Store.setTermEnd(this,2,normDigits(vals[3]));
                java.util.List<Store.Holiday> l=Store.holidays(this);
                for(String hl:fHol.getText().toString().split("\\n")){
                    String[] parts=hl.split("\\|");if(parts.length<2)continue;
                    String hs=normDigits(parts[1].trim());
                    String he=parts.length>2?normDigits(parts[2].trim()):hs;
                    if(Store.parseDate(hs)==null||Store.parseDate(he)==null)continue;
                    Store.Holiday h=new Store.Holiday();h.id=System.currentTimeMillis()+l.size();
                    h.name=parts[0].trim();if(h.name.isEmpty())h.name="إجازة";
                    h.start=hs;h.end=he;l.add(h);}
                Store.saveHolidays(this,l);for(Store.Holiday hh:l)syncHolidayToEvent(hh);scheduleAllAsync();
                stuAttWeek=Store.weekOfDate(this,stuDate.isEmpty()?todayStr():stuDate);
                stuWeek=Store.weekOfDate(this,todayStr());
                Toast.makeText(this,tr("حُفظ التقويم الأكاديمي — أسابيع الدراسة: ")+Store.totalWeeks(this),Toast.LENGTH_LONG).show();
                calDlg.dismiss();showTabInPlace();});
        }));
        calDlg.show();
    }

    // ===== معالج الاستيراد: ١ اختيار المصدر/النوع ← ٢ معاينة وتعديل ← ٣ ملخص ← ٤ تأكيد الحفظ =====
    LinearLayout wizardHeader(int step){
        String[] labels={"اختيار المصدر","المعاينة والتعديل","الملخص","تأكيد الحفظ"};
        LinearLayout box=col();box.setLayoutDirection(dir());
        box.setBackground(roundStroke(dark?Color.rgb(18,52,44):Color.rgb(236,253,245),16,accentText(TEAL)));
        box.setPadding(dp(14),dp(10),dp(14),dp(10));
        LinearLayout.LayoutParams bp=new LinearLayout.LayoutParams(-1,-2);
        bp.setMargins(0,dp(8),0,dp(8));box.setLayoutParams(bp);
        box.addView(tvRaw(tr("🧭 معالج الاستيراد — الخطوة ")+step+tr(" من 4: ")+tr(labels[step-1]),
            15,C_TEXT,true));
        LinearLayout bars=rowL();
        for(int i=1;i<=4;i++){
            View bar=new View(this);
            bar.setBackground(round(i<=step?darken(TEAL,0.15f):C_LINE,6));
            bar.setContentDescription(tr(labels[i-1]));
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,dp(8),1);
            lp.setMargins(dp(3),dp(6),dp(3),dp(2));bar.setLayoutParams(lp);
            bars.addView(bar);
        }
        box.addView(bars);
        box.addView(tv("لن يُحفظ أي شيء حتى تراجع الملخص وتضغط «تأكيد الحفظ» بنفسك.",12,C_MUTED,false));
        return box;
    }
    /** الخطوة ٣ ملخص بالأعداد، وزرها هو الخطوة ٤ تأكيد الحفظ؛ الرجوع يبقي المعاينة كما هي */
    void importSummaryDialog(String summary,Runnable onConfirm){
        LinearLayout box=col();box.setLayoutDirection(dir());
        box.setPadding(dp(18),dp(10),dp(18),dp(8));
        box.addView(wizardHeader(3));
        TextView body=tvRaw(summary,16,C_TEXT,false);
        body.setSingleLine(false);box.addView(body);
        box.addView(tv("الخطوة 4: اضغط «✓ تأكيد الحفظ» للحفظ الآن، أو «رجوع للمعاينة» للتعديل دون حفظ أي شيء.",13,C_MUTED,false));
        ScrollView sv=new ScrollView(this);sv.addView(box);
        dlgBuilder().setTitle(tr("📋 ملخص الاستيراد قبل الحفظ")).setView(sv)
            .setPositiveButton(tr("✓ تأكيد الحفظ"),(d,w)->onConfirm.run())
            .setNegativeButton(tr("رجوع للمعاينة"),null).show();
    }
    void scanChooser(String kind){ importSheet(kind); }
    void dutyChooser(){ importSheet("duty"); }
    /** قائمة إدخال احترافية: كاميرا / PDF / صورة مخزنة — مناسبة لنوع الجدول */
    void importSheet(String kind){
        importKind=kind;
        boolean duty=kind.equals("duty");
        String title=duty?"إدخال جدول الإشراف":kind.equals("teachers")?"إدخال جدول معلم":kind.equals("students")?"إدخال جدول طلاب":"إدخال بيانات الجدول";
        String sub=duty?"سيستخرج التطبيق اسم المشرف وتاريخه، مع تنبيه تلقائي صباح يوم الإشراف قبل 6:15"
            :"سيقرأ التطبيق الجدول المطبوع (aSc) أو المكتوب، وتعاين الحصص وتعدّلها قبل الإدخال";
        int ac=duty?ORANGE:kind.equals("teachers")?BLUE:TEAL;
        LinearLayout box=col();box.setLayoutDirection(dir());box.setPadding(dp(20),dp(14),dp(20),dp(8));
        LinearLayout hero=col();hero.setBackground(grad(ac,PURPLE));hero.setPadding(dp(18),dp(16),dp(18),dp(16));
        hero.addView(tv(title,21,Color.WHITE,true));
        hero.addView(tv(sub,13,Color.argb(235,255,255,255),false));
        box.addView(hero);
        box.addView(wizardHeader(1));
        final AlertDialog[] dlg=new AlertDialog[1];
        String[][] opts={
            {"📷","الكاميرا","صوّر الجدول المطبوع الآن بإضاءة جيدة ودون ميل"},
            {"📄","ملف PDF","استورد ملف الحصص أو الجدول بصيغة PDF (aSc)"},
            {"🖼","صورة مخزنة في الجهاز","اختر صورة جدول محفوظة في المعرض أو الملفات"}};
        int[] cols={ac,ORANGE,PURPLE};
        for(int i=0;i<3;i++){
            final int idx=i;
            LinearLayout c=card();c.setPadding(dp(16),dp(14),dp(16),dp(14));
            LinearLayout r=rowL();
            TextView ic=tv(opts[i][0],26,cols[i],true);ic.setGravity(Gravity.CENTER);
            ic.setBackground(round(Color.argb(dark?70:28,Color.red(cols[i]),Color.green(cols[i]),Color.blue(cols[i])),16));
            r.addView(ic,new LinearLayout.LayoutParams(dp(56),dp(56)));
            LinearLayout texts=col();texts.setPaddingRelative(dp(14),0,0,0);
            texts.addView(tv(opts[i][1],18,C_TEXT,true));
            texts.addView(tv(opts[i][2],13,C_MUTED,false));
            r.addView(texts,new LinearLayout.LayoutParams(0,-2,1));
            r.addView(tv("‹",26,cols[i],true));
            c.addView(r);
            c.setOnClickListener(v->{ if(dlg[0]!=null)dlg[0].dismiss(); launchImport(kind,idx); });
            box.addView(c);
        }
        box.addView(tv("بعد القراءة ستظهر معاينة قابلة للتعديل، ولن يُدخل شيء دون تأكيدك.",12,C_MUTED,false));
        ScrollView sv=new ScrollView(this);sv.addView(box);
        dlg[0]=dlgBuilder().setView(sv).setNegativeButton(tr("إلغاء"),null).create();
        dlg[0].show();
    }
    void launchImport(String kind,int source){ // 0 كاميرا 1 PDF 2 صورة
        boolean duty=kind.equals("duty");
        try{
            if(source==0){
                ContentValues cv=new ContentValues();
                cv.put(MediaStore.Images.Media.DISPLAY_NAME,(duty?"gate-duty-":"schedule-")+System.currentTimeMillis()+".jpg");
                cv.put(MediaStore.Images.Media.MIME_TYPE,"image/jpeg");
                if(Build.VERSION.SDK_INT>=29) cv.put(MediaStore.Images.Media.RELATIVE_PATH,"Pictures/schedule");
                cameraUri=getContentResolver().insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI,cv);
                Intent i=new Intent(MediaStore.ACTION_IMAGE_CAPTURE);
                if(cameraUri!=null) i.putExtra(MediaStore.EXTRA_OUTPUT,cameraUri);
                startActivityForResult(i,duty?201:101);
            }else if(source==1){
                Intent i=new Intent(Intent.ACTION_GET_CONTENT);
                i.setType("application/pdf");i.addCategory(Intent.CATEGORY_OPENABLE);
                startActivityForResult(Intent.createChooser(i,tr(duty?"اختر ملف جدول الإشراف PDF":"اختر ملف الجدول PDF")),duty?203:103);
            }else{
                Intent i=new Intent(Intent.ACTION_GET_CONTENT);
                i.setType("image/*");i.addCategory(Intent.CATEGORY_OPENABLE);
                startActivityForResult(Intent.createChooser(i,tr(duty?"اختر صورة جدول الإشراف":"اختر صورة الجدول")),duty?202:102);
            }
        }catch(Exception e){Toast.makeText(this,tr("تعذّر فتح الاختيار"),Toast.LENGTH_LONG).show();}
    }
    void playSound(int idx){
        // معاينة غير متزامنة: لا تجميد للواجهة أثناء تجهيز الصوت
        try{
            if(previewPlayer!=null){try{previewPlayer.stop();}catch(Exception ignored){}
                previewPlayer.release();previewPlayer=null;}
            int[] raw={R.raw.alert_bell,R.raw.alert_chime,R.raw.alert_alarm};
            playRaw(raw[idx]);return;
        }catch(Exception ignored){}
    }
    void playRaw(int resId){
        try{
            if(previewPlayer!=null){try{previewPlayer.stop();}catch(Exception ignored){}
                previewPlayer.release();previewPlayer=null;}
            android.content.res.AssetFileDescriptor afd=getResources().openRawResourceFd(resId);
            if(afd==null)return;
            final android.media.MediaPlayer mp=new android.media.MediaPlayer();
            previewPlayer=mp;
            mp.setDataSource(afd.getFileDescriptor(),afd.getStartOffset(),afd.getLength());
            afd.close();
            mp.setOnPreparedListener(m->{try{m.start();}catch(Exception ignored){}});
            mp.setOnCompletionListener(m->{m.release();if(previewPlayer==m)previewPlayer=null;});
            mp.setOnErrorListener((m,w,e)->{m.release();if(previewPlayer==m)previewPlayer=null;return true;});
            mp.prepareAsync();
        }catch(Exception ignored){}
    }
    protected void onActivityResult(int req,int res,Intent data){
        super.onActivityResult(req,res,data);
        if(res!=RESULT_OK) return;
        if(req==301&&data!=null&&data.getData()!=null){writeBackup(data.getData());return;}
        if(req==302&&data!=null&&data.getData()!=null){readBackup(data.getData());return;}
        if(req==401&&data!=null&&data.getData()!=null){importStudentNames(data.getData());return;}
        if(req==405&&data!=null&&data.getData()!=null){importStudentNamesExcel(data.getData());return;}
        if(req==501||req==502){
            Uri cu=req==501?cameraUri:(data!=null?data.getData():null);
            if(cu==null){Toast.makeText(this,tr("لم يتم اختيار صورة"),Toast.LENGTH_SHORT).show();return;}
            importCalendarImage(cu);return;}
        if(req>=402&&req<=404){
            Uri su=req==402?cameraUri:(data!=null?data.getData():null);
            if(su==null&&data!=null&&data.getExtras()!=null){
                Object thumb=data.getExtras().get("data");
                if(thumb instanceof Bitmap){ocrStudentNames((Bitmap)thumb);return;}
            }
            if(su==null){Toast.makeText(this,tr("لم يتم اختيار صورة"),Toast.LENGTH_SHORT).show();return;}
            if(req==404)importStudentNamesPdf(su);else importStudentNamesImage(su);
            return;
        }
        Uri uri=null;
        if(req==201) uri=cameraUri;
        else if((req==202||req==203)&&data!=null) uri=data.getData();
        if(req>=201&&req<=203){
            if(uri!=null) importDuty(uri,req==203);
            return;
        }
        if(req==101) uri=cameraUri;
        else if((req==102||req==103)&&data!=null) uri=data.getData();
        if(req==103&&uri!=null){importPdf(uri);return;}
        if(uri==null&&data!=null&&data.getExtras()!=null){
            Object thumb=data.getExtras().get("data");
            if(thumb instanceof Bitmap){runOcr((Bitmap)thumb);return;}
        }
        if(uri==null){Toast.makeText(this,tr("لم يتم اختيار صورة"),Toast.LENGTH_SHORT).show();return;}
        final Uri u=uri;
        ProgressDialog pd=ProgressDialog.show(this,tr("قراءة الجدول"),tr("جارٍ قراءة الصورة واستخراج الحصص…"),true,false);
        new Thread(()->{
            try{
                Bitmap bmp=decodeUri(u);
                AscParser.Result asc=AscParser.parse(OcrEngine.recognizeWords(this,bmp));
                if(asc.entries.size()>=10){
                    runOnUiThread(()->{pd.dismiss();previewScan(asc.entries,"",asc);});
                }else{
                    String text=OcrEngine.recognize(this,bmp);
                    List<Store.Entry> found=ScanParser.parse(text);
                    runOnUiThread(()->{pd.dismiss();previewScan(found,text,null);});
                }
            }catch(Exception e){
                runOnUiThread(()->{pd.dismiss();
                    dlgBuilder().setTitle(tr("تعذّرت القراءة"))
                        .setMessage(tr("حدث خطأ أثناء قراءة الصورة. جرّب صورة أوضح بإضاءة جيدة ودون ميل."))
                        .setPositiveButton(tr("حسنًا"),null).show();});
            }
        }).start();
    }
    void runOcr(Bitmap bmp){
        ProgressDialog pd=ProgressDialog.show(this,tr("قراءة الجدول"),tr("جارٍ قراءة الصورة واستخراج الحصص…"),true,false);
        new Thread(()->{
            try{
                AscParser.Result asc=AscParser.parse(OcrEngine.recognizeWords(this,bmp));
                if(asc.entries.size()>=10){
                    runOnUiThread(()->{pd.dismiss();previewScan(asc.entries,"",asc);});
                }else{
                    String text=OcrEngine.recognize(this,bmp);
                    List<Store.Entry> found=ScanParser.parse(text);
                    runOnUiThread(()->{pd.dismiss();previewScan(found,text,null);});
                }
            }catch(Exception e){
                runOnUiThread(()->{pd.dismiss();Toast.makeText(this,tr("تعذّرت قراءة الصورة"),Toast.LENGTH_LONG).show();});
            }
        }).start();
    }
    Bitmap decodeUri(Uri uri)throws Exception{
        BitmapFactory.Options o=new BitmapFactory.Options();o.inJustDecodeBounds=true;
        try(InputStream in=getContentResolver().openInputStream(uri)){BitmapFactory.decodeStream(in,null,o);}
        int sample=1;
        while(Math.max(o.outWidth,o.outHeight)/sample>2600) sample*=2;
        BitmapFactory.Options o2=new BitmapFactory.Options();o2.inSampleSize=sample;
        Bitmap bmp;
        try(InputStream in=getContentResolver().openInputStream(uri)){bmp=BitmapFactory.decodeStream(in,null,o2);}
        if(bmp==null) throw new Exception("decode");
        try(InputStream in=getContentResolver().openInputStream(uri)){
            ExifInterface ex=new ExifInterface(in);
            int ori=ex.getAttributeInt(ExifInterface.TAG_ORIENTATION,ExifInterface.ORIENTATION_NORMAL);
            int deg=ori==ExifInterface.ORIENTATION_ROTATE_90?90:ori==ExifInterface.ORIENTATION_ROTATE_180?180:ori==ExifInterface.ORIENTATION_ROTATE_270?270:0;
            if(deg!=0){
                Matrix m=new Matrix();m.postRotate(deg);
                bmp=Bitmap.createBitmap(bmp,0,0,bmp.getWidth(),bmp.getHeight(),m,true);
            }
        }catch(Exception ignored){}
        return bmp;
    }
    void previewScan(List<Store.Entry> found,String rawText,AscParser.Result asc){
        if(found.isEmpty()){
            ScrollView sv=new ScrollView(this);
            TextView t=tv("لم نستخرج حصصًا من الصورة.\n\nنصائح: صورة مستقيمة بإضاءة جيدة، الجدول يملأ الصورة، وخط مطبوع أو واضح. الخط اليدوي أصعب في القراءة.\n\nالنص المقروء:\n"+(rawText.trim().isEmpty()?"(لا شيء)":rawText.trim()),15,C_TEXT,false);
            t.setPadding(dp(18),dp(12),dp(18),dp(12));sv.addView(t);
            dlgBuilder().setTitle(tr("نتيجة المسح")).setView(sv)
                .setPositiveButton(tr("حسنًا"),null).show();
            return;
        }
        List<Store.Entry> pending=new ArrayList<>(found);
        Set<Long> selected=new HashSet<>();
        for(Store.Entry e:pending) selected.add(e.id);
        LinearLayout box=new LinearLayout(this);box.setOrientation(LinearLayout.VERTICAL);box.setLayoutDirection(dir());box.setPadding(dp(14),dp(8),dp(14),dp(8));
        ScrollView sv=new ScrollView(this);sv.addView(box);
        AlertDialog dlg=dlgBuilder()
            .setTitle(tr("معاينة الحصص المستخرجة ("+pending.size()+")")).setView(sv)
            .setPositiveButton(tr("التالي: الملخص"),null)
            .setNegativeButton(tr("إلغاء"),null).create();
        Runnable[] renderRef=new Runnable[1];
        renderRef[0]=()->{
            box.removeAllViews();
            box.addView(wizardHeader(2));
            box.addView(tv("راجع الحصص وعدّل أو احذف أي حصة قبل الإدخال:",14,C_MUTED,false));
            // تصنيف الجدول: فصل (طلاب) أم معلم — الاسم أعلى جدول الفصل هو مشرف الفصل
            boolean detectedClass=asc!=null?!asc.teacherMode:"students".equals(importKind);
            if(asc==null&&pending.stream().anyMatch(e->"class".equals(e.source))) detectedClass=true;
            final boolean classTable=detectedClass;
            LinearLayout clsCard=card();
            clsCard.addView(tv(classTable?"📚 هذا جدول فصل — سيُدخل في جداول الطلاب فقط"
                                          :"👨‍🏫 هذا جدول معلم — سيُدخل في جداول المعلمين",16,classTable?TEAL:BLUE,true));
            if(classTable&&asc!=null&&!asc.headerSupervisor.isEmpty())
                clsCard.addView(tv("الاسم أعلى الجدول («"+asc.headerSupervisor+"») هو مشرف الفصل، ولن يُضاف إلى جداول المعلمين.",13,C_MUTED,false));
            LinearLayout toggle=rowL();
            Button toStudents=ghostBtn("جدول طلاب (فصل)",TEAL);
            Button toTeachers=ghostBtn("جدول معلم",BLUE);
            toStudents.setOnClickListener(v->{
                for(Store.Entry e:pending){
                    if(e.supervisor.isEmpty()&&!e.teacher.isEmpty()&&!e.teacher.equals("معلم غير محدد")) e.supervisor=e.teacher;
                    e.teacher=""; e.source="class";
                }
                if(asc!=null){asc.teacherMode=false;asc.headerSupervisor=asc.headerTeacher;}
                renderRef[0].run();
            });
            toTeachers.setOnClickListener(v->{
                for(Store.Entry e:pending){
                    if(e.teacher.isEmpty()) e.teacher=e.supervisor.isEmpty()?"معلم غير محدد":e.supervisor;
                    e.supervisor=""; e.source="teacher";
                }
                if(asc!=null) asc.teacherMode=true;
                renderRef[0].run();
            });
            toggle.addView(toStudents);toggle.addView(toTeachers);
            clsCard.addView(tv("لو التصنيف غلط، صحّحه قبل الإدخال:",13,C_MUTED,false));
            clsCard.addView(toggle);
            box.addView(clsCard);
            if(asc!=null&&(!asc.headerClass.isEmpty()||!asc.headerTeacher.isEmpty())){
                box.addView(tv("من ترويسة الجدول — صحّح مرة واحدة ويُطبق على الكل:",14,Color.rgb(11,79,138),true));
                EditText ht=field(box,classTable?"مشرف الفصل (الاسم أعلى الجدول)":"اسم المعلم",
                    classTable?asc.headerSupervisor:asc.headerTeacher);
                EditText hc=field(box,"الفصل",asc.headerClass);
                Button apply=btn("تطبيق على كل الحصص",Color.rgb(11,79,138));
                apply.setLayoutParams(fullW(48));
                apply.setOnClickListener(v->{
                    String name=ht.getText().toString().trim();
                    for(Store.Entry e:pending){
                        if(classTable){ if(!name.isEmpty()) e.supervisor=name; e.teacher=""; e.source="class"; }
                        else if(!name.isEmpty()){ e.teacher=name; e.source="teacher"; }
                        if(!hc.getText().toString().trim().isEmpty()&&!asc.teacherMode) e.classes=hc.getText().toString().trim();
                    }
                    asc.headerTeacher=name;
                    if(classTable) asc.headerSupervisor=name;
                    asc.headerClass=hc.getText().toString().trim();
                    renderRef[0].run();
                    Toast.makeText(this,tr("طُبّق على كل الحصص"),Toast.LENGTH_SHORT).show();
                });
                box.addView(apply);
            }
            for(Store.Entry e:new ArrayList<>(pending)){
                LinearLayout card=new LinearLayout(this);card.setOrientation(LinearLayout.VERTICAL);
                card.setBackgroundColor(C_CARD);card.setPadding(dp(10),dp(8),dp(10),dp(8));
                LinearLayout.LayoutParams cp=new LinearLayout.LayoutParams(-1,-2);cp.setMargins(0,dp(8),0,dp(8));card.setLayoutParams(cp);
                CheckBox cb=styledCheckBox();
                cb.setText(tr(Lang.dayLabel(e.day)+" | "+Store.fmt(e.start)+"–"+Store.fmt(e.end)+" | "+subjectName(e.subject)));
                cb.setTextSize(16);cb.setChecked(selected.contains(e.id));
                cb.setOnCheckedChangeListener((b,chk)->{if(chk)selected.add(e.id);else selected.remove(e.id);});
                card.addView(cb);
                card.addView(tv(("class".equals(e.source)?("مشرف الفصل: "+(e.supervisor.isEmpty()?"—":e.supervisor)):("المعلم: "+e.teacher))+"  |  الفصول: "+e.classes,15,C_TEXT,false));
                LinearLayout br=new LinearLayout(this);
                Button ed=btn("تعديل",Color.rgb(90,110,140));Button del=btn("حذف",Color.rgb(200,60,60));
                br.addView(ed);br.addView(del);card.addView(br);
                ed.setOnClickListener(v->editPending(e,renderRef[0]));
                del.setOnClickListener(v->confirmDelete("حذف الحصة من المعاينة",
                    "هل تريد حذف حصة "+subjectName(e.subject)+" يوم "+Lang.day(e.day)+" من قائمة الإدخال؟",
                    ()->{pending.remove(e);selected.remove(e.id);renderRef[0].run();}));
                box.addView(card);
            }
            if(pending.isEmpty()) box.addView(tv("لا حصص متبقية.",15,Color.GRAY,false));
        };
        renderRef[0].run();
        dlg.setOnShowListener(d->dlg.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            List<Store.Entry> chosen=new ArrayList<>();
            for(Store.Entry e:pending) if(selected.contains(e.id)) chosen.add(e);
            if(chosen.isEmpty()){Toast.makeText(this,tr("اختر حصة واحدة على الأقل"),Toast.LENGTH_SHORT).show();return;}
            StringBuilder conflicts=new StringBuilder();
            Set<String> existingKeys=new HashSet<>();for(Store.Entry x:entries)existingKeys.add(entryKey(x));
            for(Store.Entry e:chosen){if(existingKeys.contains(entryKey(e)))continue;String c=conflict(e);if(c!=null)conflicts.append("• ").append(c).append("\n");}
            Runnable insert=()->{
                Set<String> seen=new HashSet<>();
                for(Store.Entry x:entries) seen.add(entryKey(x));
                int added=0,skipped=0;long base=System.currentTimeMillis();
                for(Store.Entry e:chosen){
                    if(!seen.add(entryKey(e))){skipped++;continue;}
                    e.id=base+added*13+1;entries.add(e);added++;
                }
                Collections.sort(entries,(x,y)->x.day!=y.day?x.day-y.day:x.start-y.start);
                Store.save(this,entries);scheduleAllAsync();refresh();dlg.dismiss();
                Toast.makeText(this,tr("تم إدخال "+added+" حصة وضبط التنبيهات"+(skipped>0?" — وتخطينا "+skipped+" مكررة موجودة أصلًا":"")),Toast.LENGTH_LONG).show();
            };
            int dupCount=0;Set<String> seenKeys=new HashSet<>(existingKeys);
            Set<String> who=new LinkedHashSet<>(),clsSet=new LinkedHashSet<>();
            for(Store.Entry e:chosen){if(!seenKeys.add(entryKey(e)))dupCount++;
                if(!e.teacher.trim().isEmpty())who.add(e.teacher.trim());
                if(!e.supervisor.trim().isEmpty())who.add(e.supervisor.trim());
                clsSet.addAll(classSet(e.classes));}
            int conflictCount=0;
            for(String ln:conflicts.toString().split("\n"))if(!ln.trim().isEmpty())conflictCount++;
            String sum=tr("• حصص محددة للاستيراد: ")+chosen.size()+tr(" من ")+pending.size()+"\n"
                +tr("• حصص جديدة ستُحفظ: ")+(chosen.size()-dupCount)+"\n"
                +tr("• مكررة موجودة أصلًا ستُتخطى: ")+dupCount+"\n"
                +tr("• تعارضات مع الجدول الحالي: ")+conflictCount
                +(conflictCount>0?tr(" (سيُطلب تأكيد إضافي قبل الحفظ رغم التعارض)"):"")+"\n"
                +tr("• المعلمون/المشرفون: ")+(who.isEmpty()?"—":String.join(tr("، "),who))+"\n"
                +tr("• الفصول: ")+(clsSet.isEmpty()?"—":String.join(tr("، "),clsSet));
            Runnable confirmSave=()->{
                if(conflicts.length()>0)
                    dlgBuilder().setTitle(tr("⚠ تعارضات")).setMessage(tr(conflicts+"\nهل تدخل الحصص رغم التعارض؟"))
                        .setPositiveButton(tr("إدخال رغم التعارض"),(d2,w2)->insert.run())
                        .setNegativeButton(tr("رجوع"),null).show();
                else insert.run();};
            importSummaryDialog(sum,confirmSave);
        }));
        dlg.show();
    }
    void editPending(Store.Entry e,Runnable after){
        LinearLayout form=new LinearLayout(this);form.setOrientation(LinearLayout.VERTICAL);form.setLayoutDirection(dir());form.setPadding(dp(20),dp(8),dp(20),dp(8));
        EditText teacher=field(form,"اسم المعلم",e.teacher);
        EditText subject=field(form,"المادة",subjectName(e.subject));
        EditText classes=field(form,"الفصول (مثال: 7/1، 7/2)",e.classes);
        form.addView(tv("اليوم",15,C_TEXT,true));
        Spinner day=newSpinner();
        day.setAdapter(spinnerAdapter(Lang.days()));
        day.setSelection(e.day);form.addView(day);
        int[] times={e.start,e.end};
        Button startB=new Button(this),endB=new Button(this);
        Runnable upd=()->{startB.setText(tr("وقت البداية: "+Store.fmt(times[0])));endB.setText(tr("وقت النهاية: "+Store.fmt(times[1])));};
        upd.run();form.addView(startB);form.addView(endB);
        startB.setOnClickListener(v->new TimePickerDialog(this,dialogTheme(),(tp,h,m)->{times[0]=h*60+m;upd.run();},times[0]/60,times[0]%60,false).show());
        endB.setOnClickListener(v->new TimePickerDialog(this,dialogTheme(),(tp,h,m)->{times[1]=h*60+m;upd.run();},times[1]/60,times[1]%60,false).show());
        ScrollView sv=new ScrollView(this);sv.addView(form);
        dlgBuilder().setTitle(tr("تعديل الحصة المستخرجة")).setView(sv)
            .setPositiveButton(tr("حفظ"),(d,w)->{
                e.teacher=teacher.getText().toString().trim();
                e.subject=subject.getText().toString().trim();
                e.classes=classes.getText().toString().trim();
                e.day=day.getSelectedItemPosition();e.start=times[0];
                e.end=times[1]>times[0]?times[1]:times[0]+45;
                after.run();
            })
            .setNegativeButton(tr("إلغاء"),null).show();
    }
    void importPdf(Uri uri){
        ProgressDialog pd=ProgressDialog.show(this,tr("قراءة PDF"),tr("جارٍ قراءة ملف الجدول واستخراج الحصص…"),true,false);
        new Thread(()->{
            try{
                List<List<AscParser.Word>> pages;
                try(InputStream in=getContentResolver().openInputStream(uri)){pages=PdfText.extract(in);}
                List<Store.Entry> all=new ArrayList<>();
                AscParser.Result first=null;
                for(List<AscParser.Word> page:pages){
                    AscParser.Result r=AscParser.parse(page);
                    if(first==null&&!r.entries.isEmpty()) first=r;
                    all.addAll(r.entries);
                }
                if(all.isEmpty()){
                    // PDF بلا طبقة نص: نحوّل الصفحات لصور ونقرأها ضوئيًا
                    android.os.ParcelFileDescriptor fd=getContentResolver().openFileDescriptor(uri,"r");
                    android.graphics.pdf.PdfRenderer renderer=new android.graphics.pdf.PdfRenderer(fd);
                    for(int i=0;i<renderer.getPageCount();i++){
                        android.graphics.pdf.PdfRenderer.Page pg=renderer.openPage(i);
                        Bitmap bmp=Bitmap.createBitmap(pg.getWidth()*3,pg.getHeight()*3,Bitmap.Config.ARGB_8888);
                        bmp.eraseColor(Color.WHITE);
                        pg.render(bmp,null,null,android.graphics.pdf.PdfRenderer.Page.RENDER_MODE_FOR_PRINT);
                        pg.close();
                        AscParser.Result r=AscParser.parse(OcrEngine.recognizeWords(this,bmp));
                        if(first==null&&!r.entries.isEmpty()) first=r;
                        all.addAll(r.entries);
                    }
                    renderer.close(); fd.close();
                }
                // إزالة التكرار داخل الملف نفسه (صفحات مكررة)
                Map<String,Store.Entry> uniq=new LinkedHashMap<>();
                for(Store.Entry e:all) uniq.put(entryKey(e),e);
                all=new ArrayList<>(uniq.values());
                long base=System.currentTimeMillis();
                for(int i=0;i<all.size();i++) all.get(i).id=base+i*7+1;
                Collections.sort(all,(x,y)->x.day!=y.day?x.day-y.day:x.start-y.start);
                final AscParser.Result hdr=first;
                final List<Store.Entry> result=all;
                runOnUiThread(()->{pd.dismiss();previewScan(result,"",hdr);});
            }catch(Exception e){
                runOnUiThread(()->{pd.dismiss();
                    dlgBuilder().setTitle(tr("تعذّرت قراءة PDF"))
                        .setMessage(tr("لم نتمكن من قراءة هذا الملف. جرّب ملف جدول aSc الأصلي أو صورة مطبوعة واضحة."))
                        .setPositiveButton(tr("حسنًا"),null).show();});
            }
        }).start();
    }

    List<String> allGridOptions(boolean teachersMode){
        LinkedHashSet<String> teachers=new LinkedHashSet<>(),classes=new LinkedHashSet<>();
        if(entries!=null) for(Store.Entry e:entries){
            if(!e.teacher.trim().isEmpty()&&!"class".equals(e.source)&&!e.teacher.trim().equals("معلم غير محدد")) teachers.add(e.teacher.trim());
            for(String c:classSet(e.classes)) classes.add(c);
        }
        List<String> t=new ArrayList<>(teachers),c=new ArrayList<>(classes);
        Collections.sort(t,String.CASE_INSENSITIVE_ORDER);Collections.sort(c,String.CASE_INSENSITIVE_ORDER);
        List<String> out=new ArrayList<>();
        if(teachersMode){ for(String x:t) out.add("المعلم: "+x); }
        else { for(String x:c) out.add("الفصل: "+x); }
        if(out.isEmpty()) out.add(teachersMode?"لا معلمون بعد":"لا فصول بعد");
        return out;
    }
    void refreshGridOptions(boolean teachersMode){
        if(gridSpinner==null||entries==null) return;
        String q=gridSearch==null?"":gridSearch.getText().toString().trim().toLowerCase(Locale.US);
        List<String> all=allGridOptions(teachersMode);List<String> filtered=new ArrayList<>();
        for(String o:all) if(q.isEmpty()||o.toLowerCase(Locale.US).contains(q)) filtered.add(o);
        if(filtered.isEmpty()) filtered.add("لا نتائج مطابقة");
        gridOptions=filtered;gridUpdating=true;
        gridSpinner.setAdapter(spinnerAdapter(Lang.trAll(filtered)));
        int idx=filtered.indexOf(gridSelected);
        if(idx<0){idx=0;gridSelected=filtered.get(0);}
        gridSpinner.setSelection(idx);gridUpdating=false;
        drawMainGrid();
    }
    void drawMainGrid(){
        if(gridImage==null||entries==null) return;
        List<Store.Entry> filtered=filterEntries(gridSelected);
        if(filtered.isEmpty()){
            gridImage.setImageBitmap(null);gridImage.setTag(null);
            gridInfo.setText(tr(entries.isEmpty()?"لا توجد حصص بعد — امسح أو استورد ملف الحصص كاملًا (PDF) وستظهر كل جداول المعلمين والفصول هنا.":"لا حصص لهذا الاختيار."));
            return;
        }
        // رسم الشبكة في الخلفية مع كاش: لا تجميد عند فتح الجداول أو تبديل الاختيار
        String cacheKey=gridSelected+"|"+entries.size()+"|"+(entries.isEmpty()?0:entries.get(0).id+entries.get(entries.size()-1).id);
        Bitmap cached=gridCache.get(cacheKey);
        if(cached!=null){gridImage.setImageBitmap(cached);gridImage.setTag(cached);}
        else{
            final int token=++gridDrawToken;final String sel=gridSelected;
            final List<Store.Entry> snap=new ArrayList<>(filtered);
            final List<Store.Entry> allSnap=new ArrayList<>(entries);
            gridInfo.setText(tr("جارٍ رسم الجدول…"));
            new Thread(()->{
                Bitmap bmp=Bitmap.createBitmap(1754,1240,Bitmap.Config.ARGB_8888);
                GridExport.draw(new Canvas(bmp),1754,1240,snap,
                    sel.equals("الجدول كاملًا")?"جدول المدرسة الأسبوعي":"جدول "+sel,null,allSnap);
                runOnUiThread(()->{if(token!=gridDrawToken||gridImage==null)return;
                    if(gridCache.size()>4)gridCache.clear();
                    gridCache.put(cacheKey,bmp);
                    gridImage.setImageBitmap(bmp);gridImage.setTag(bmp);});
            }).start();
        }
        LinkedHashSet<String> ts=new LinkedHashSet<>(),cs=new LinkedHashSet<>();
        for(Store.Entry e:filtered){ts.add(e.teacher);cs.addAll(classSet(e.classes));}
        gridInfo.setText(tr(gridSelected+" — "+filtered.size()+" حصة | "+ts.size()+" معلم | "+cs.size()+" فصل — الأعمدة بأوقات الحصص الحقيقية والخلية «فارغة» خانة خالية (مرّر أفقيًا لتكبير العرض)"));
    }
    String entryKey(Store.Entry e){
        return e.teacher.trim().toLowerCase(Locale.US)+"|"+e.subject.trim().toLowerCase(Locale.US)+"|"+
            e.classes.trim().toUpperCase(Locale.US)+"|"+e.day+"|"+e.start+"|"+e.end;
    }
    void showGrid(){
        if(entries.isEmpty()){Toast.makeText(this,tr("لا توجد حصص بعد"),Toast.LENGTH_SHORT).show();return;}
        // خيارات التصفية: الكل + المعلمون + الفصول
        LinkedHashSet<String> opts=new LinkedHashSet<>();
        opts.add("الجدول كاملًا");
        for(Store.Entry e:entries) if(!e.teacher.trim().isEmpty()&&!"class".equals(e.source)) opts.add("المعلم: "+e.teacher);
        for(Store.Entry e:entries) opts.add("الفصل: "+e.classes);
        final String[] options=opts.toArray(new String[0]);
        final int[] chosen={0};
        LinearLayout box=new LinearLayout(this);box.setOrientation(LinearLayout.VERTICAL);box.setLayoutDirection(dir());box.setPadding(dp(10),dp(6),dp(10),dp(6));
        Spinner sp=newSpinner();
        sp.setAdapter(spinnerAdapter(Lang.trAll(options)));
        box.addView(sp);
        ImageView iv=new ImageView(this);
        iv.setAdjustViewBounds(true);
        HorizontalScrollView hsv=new HorizontalScrollView(this);hsv.addView(iv);
        box.addView(hsv);
        LinearLayout br=new LinearLayout(this);
        Button png=btn("💾 حفظ كصورة",Color.rgb(20,140,90));
        Button sharePng=btn("📤 مشاركة كصورة",Color.rgb(0,150,160));
        Button pdf=btn("تصدير PDF للطباعة",Color.rgb(200,90,40));
        br.addView(png);br.addView(sharePng);br.addView(pdf);box.addView(br);
        Button all=btn("📚 تصدير جداول كل المعلمين والفصول في ملف PDF واحد",Color.rgb(130,60,180));
        all.setLayoutParams(fullW(52));
        all.setOnClickListener(v->exportAllPdf());
        box.addView(all);
        box.addView(tv("اختر معلمًا أو فصلًا من الأعلى لعرض جدوله وحده وتصديره صورة أو PDF.",13,C_MUTED,false));
        Runnable[] drawRef=new Runnable[1];
        drawRef[0]=()->{
            List<Store.Entry> filtered=filterEntries(options[chosen[0]]);
            Bitmap bmp=Bitmap.createBitmap(1754,1240,Bitmap.Config.ARGB_8888);
            Canvas cv=new Canvas(bmp);
            GridExport.draw(cv,1754,1240,filtered,options[chosen[0]].equals("الجدول كاملًا")?"جدول المدرسة الأسبوعي":"جدول "+options[chosen[0]],null,entries);
            iv.setImageBitmap(bmp);
            iv.setTag(bmp);
        };
        sp.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){
            public void onItemSelected(AdapterView<?>p,View v,int pos,long id){chosen[0]=pos;drawRef[0].run();}
            public void onNothingSelected(AdapterView<?>p){}});
        drawRef[0].run();
        png.setOnClickListener(v->saveImageToGallery((Bitmap)iv.getTag(),"timetable-"+options[chosen[0]],false,"مشاركة الجدول الملون"));
        sharePng.setOnClickListener(v->saveImageToGallery((Bitmap)iv.getTag(),"timetable-"+options[chosen[0]],true,"مشاركة الجدول الملون"));
        pdf.setOnClickListener(v->exportPdf(filterEntries(options[chosen[0]]),
            options[chosen[0]].equals("الجدول كاملًا")?"جدول المدرسة الأسبوعي":"جدول "+options[chosen[0]]));
        ScrollView sv=new ScrollView(this);sv.addView(box);
        dlgBuilder().setTitle(tr("🎨 الجدول الملون")).setView(sv)
            .setPositiveButton(tr("إغلاق"),null).show();
    }
    List<Store.Entry> filterEntries(String opt){
        List<Store.Entry> out=new ArrayList<>();
        for(Store.Entry e:entries){
            if(opt.equals("الجدول كاملًا")) out.add(e);
            else if(opt.startsWith("المعلم: ")&&e.teacher.equals(opt.substring(8))) out.add(e);
            else if(opt.startsWith("الفصل: ")&&classSet(e.classes).contains(opt.substring(7))) out.add(e);
        }
        return out;
    }
    String safeFileName(String x){
        String y=x==null?"schedule":x.trim().replaceAll("[^\\p{L}\\p{N}._-]+","-");
        return y.isEmpty()?"schedule":y;
    }
    /** حفظ صورة في معرض الهاتف (Pictures/schedule) عبر MediaStore، ومشاركتها اختياريًا */
    Uri saveImageToGallery(Bitmap bmp,String baseName,boolean share,String chooser){
        try{
            if(bmp==null){Toast.makeText(this,tr("لا توجد صورة لحفظها بعد"),Toast.LENGTH_SHORT).show();return null;}
            ContentValues cv=new ContentValues();
            cv.put(MediaStore.Images.Media.DISPLAY_NAME,safeFileName(baseName)+"-"+System.currentTimeMillis()+".png");
            cv.put(MediaStore.Images.Media.MIME_TYPE,"image/png");
            if(Build.VERSION.SDK_INT>=29){
                cv.put(MediaStore.Images.Media.RELATIVE_PATH,"Pictures/schedule");
                cv.put(MediaStore.Images.Media.IS_PENDING,1);
            }
            Uri uri=getContentResolver().insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI,cv);
            if(uri==null)throw new Exception("no uri");
            try(java.io.OutputStream out=getContentResolver().openOutputStream(uri)){
                if(out==null||!bmp.compress(Bitmap.CompressFormat.PNG,100,out))throw new Exception("write");
            }
            if(Build.VERSION.SDK_INT>=29){
                ContentValues done=new ContentValues();
                done.put(MediaStore.Images.Media.IS_PENDING,0);
                getContentResolver().update(uri,done,null,null);
            }
            Toast.makeText(this,tr("حُفظت الصورة في المعرض (Pictures/schedule)"),Toast.LENGTH_LONG).show();
            if(share){
                Intent i=new Intent(Intent.ACTION_SEND);i.setType("image/png");
                i.putExtra(Intent.EXTRA_STREAM,uri);
                i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                startActivity(Intent.createChooser(i,tr(chooser)));
            }
            return uri;
        }catch(Exception e){Toast.makeText(this,tr("تعذّر حفظ الصورة"),Toast.LENGTH_LONG).show();return null;}
    }
    /** معاينة على الشاشة قبل الحفظ: صورة + خيار حفظها في الملفات/المعرض أو مشاركتها */
    void imagePreviewDialog(String title,Bitmap bmp,String baseName,String chooser,String text,String extraLabel,Runnable extraAction){
        if(bmp==null){Toast.makeText(this,tr("لا توجد صورة لعرضها بعد"),Toast.LENGTH_SHORT).show();return;}
        LinearLayout box=col();box.setLayoutDirection(dir());box.setPadding(dp(14),dp(10),dp(14),dp(10));
        box.addView(tv("معاينة — لن تُحفظ الصورة إلا إذا ضغطت «حفظ كصورة في الملفات».",13,C_MUTED,false));
        ImageView iv=new ImageView(this);iv.setAdjustViewBounds(true);iv.setImageBitmap(bmp);
        HorizontalScrollView hsv=new HorizontalScrollView(this);hsv.addView(iv);box.addView(hsv);
        if(extraLabel!=null&&extraAction!=null){
            Button extra=ghostBtn(extraLabel,ORANGE);extra.setLayoutParams(fullW(50));
            extra.setOnClickListener(v->extraAction.run());box.addView(extra);}
        if(text!=null&&!text.isEmpty()){
            TextView tx=tvRaw(text,14,C_TEXT,false);tx.setTextIsSelectable(true);box.addView(tx);}
        ScrollView sv=new ScrollView(this);sv.addView(box);
        dlgBuilder().setTitle(tr(title)).setView(sv)
            .setPositiveButton(tr("💾 حفظ كصورة في الملفات"),(d,w)->saveImageToGallery(bmp,baseName,false,chooser))
            .setNeutralButton(tr("📤 مشاركة كصورة"),(d,w)->saveImageToGallery(bmp,baseName,true,chooser))
            .setNegativeButton(tr("إغلاق"),null).show();
    }
    void imagePreviewDialog(String title,Bitmap bmp,String baseName,String chooser){
        imagePreviewDialog(title,bmp,baseName,chooser,null,null,null);}
    Bitmap timetableBitmap(String opt){
        Bitmap bmp=Bitmap.createBitmap(1754,1240,Bitmap.Config.ARGB_8888);
        GridExport.draw(new Canvas(bmp),1754,1240,filterEntries(opt),
            opt.equals("الجدول كاملًا")?"جدول المدرسة الأسبوعي":"جدول "+opt,null,entries);
        return bmp;
    }
    void exportPng(Bitmap bmp){saveImageToGallery(bmp,"schedule",true,"مشاركة الجدول الملون");}
    void saveGridImage(boolean share){
        if(gridImage!=null&&gridImage.getTag() instanceof Bitmap)
            saveImageToGallery((Bitmap)gridImage.getTag(),"timetable-"+gridSelected,share,"مشاركة الجدول الملون");
        else Toast.makeText(this,tr("لا يوجد جدول معروض بعد"),Toast.LENGTH_SHORT).show();
    }
    void drawA4PageNumber(Canvas cv,int W,int H,int page,int total){
        loadFonts();
        Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(Color.argb(220,255,255,255));
        String t=tr("صفحة ")+page+tr(" من ")+total;
        p.setTypeface(appFont);p.setTextSize(9);
        float tw=p.measureText(t)+16;
        float x=Lang.en?10:W-10-tw;
        cv.drawRoundRect(new RectF(x,H-24,x+tw,H-6),8,8,p);
        p.setColor(Color.rgb(70,80,100));p.setTextAlign(Paint.Align.CENTER);
        cv.drawText(t,x+tw/2,H-11,p);
    }
    void exportPdf(List<Store.Entry> list,String title){
        try{
            android.graphics.pdf.PdfDocument doc=new android.graphics.pdf.PdfDocument();
            android.graphics.pdf.PdfDocument.PageInfo info=
                new android.graphics.pdf.PdfDocument.PageInfo.Builder(842,595,1).create(); // A4 أفقي
            android.graphics.pdf.PdfDocument.Page page=doc.startPage(info);
            Canvas pc=page.getCanvas();pc.save();pc.scale(842f/1754f,595f/1240f);
            GridExport.draw(pc,1754,1240,list,title,null,entries);
            pc.restore();drawA4PageNumber(pc,842,595,1,1);
            doc.finishPage(page);
            ContentValues cv=new ContentValues();
            cv.put(MediaStore.Downloads.DISPLAY_NAME,"teacher-schedule-"+System.currentTimeMillis()+".pdf");
            cv.put(MediaStore.Downloads.MIME_TYPE,"application/pdf");
            Uri uri=null;
            if(Build.VERSION.SDK_INT>=29){
                cv.put(MediaStore.Downloads.RELATIVE_PATH,"Download/schedule");
                uri=getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI,cv);
            }
            if(uri!=null){
                try(java.io.OutputStream out=getContentResolver().openOutputStream(uri)){doc.writeTo(out);}
                doc.close();
                Intent i=new Intent(Intent.ACTION_SEND);i.setType("application/pdf");
                i.putExtra(Intent.EXTRA_STREAM,uri);
                i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                startActivity(Intent.createChooser(i,tr("مشاركة الجدول الملون PDF")));
                Toast.makeText(this,tr("حُفظ PDF في التنزيلات (Download/schedule)"),Toast.LENGTH_LONG).show();
            }else{
                doc.close();
                Toast.makeText(this,tr("تصدير PDF يحتاج أندرويد 10 أو أحدث، استخدم الصورة"),Toast.LENGTH_LONG).show();
            }
        }catch(Exception e){Toast.makeText(this,tr("تعذّر تصدير PDF"),Toast.LENGTH_LONG).show();}
    }
    void importDuty(Uri uri,boolean isPdf){
        ProgressDialog pd=ProgressDialog.show(this,tr("قراءة جدول الإشراف"),tr("جارٍ استخراج المشرفين والتواريخ…"),true,false);
        new Thread(()->{
            try{
                List<Store.Duty> found=new ArrayList<>();
                if(isPdf){
                    List<List<AscParser.Word>> pages;
                    try(InputStream in=getContentResolver().openInputStream(uri)){pages=PdfText.extract(in);}
                    for(List<AscParser.Word> page:pages) found.addAll(DutyParser.parse(page));
                    if(found.size()<3){
                        android.os.ParcelFileDescriptor fd=getContentResolver().openFileDescriptor(uri,"r");
                        android.graphics.pdf.PdfRenderer renderer=new android.graphics.pdf.PdfRenderer(fd);
                        for(int i=0;i<renderer.getPageCount();i++){
                            android.graphics.pdf.PdfRenderer.Page pg=renderer.openPage(i);
                            Bitmap bmp=Bitmap.createBitmap(pg.getWidth()*3,pg.getHeight()*3,Bitmap.Config.ARGB_8888);
                            bmp.eraseColor(Color.WHITE);
                            pg.render(bmp,null,null,android.graphics.pdf.PdfRenderer.Page.RENDER_MODE_FOR_PRINT);
                            pg.close();
                            for(Store.Duty d:DutyParser.parse(OcrEngine.recognizeWordsStrips(this,bmp,"eng"))){
                                boolean dup=false;
                                for(Store.Duty e:found) if(e.date.equals(d.date)
                                    ||e.teacher.equalsIgnoreCase(d.teacher)) dup=true;
                                if(!dup) found.add(d);
                            }
                        }
                        renderer.close(); fd.close();
                    }
                }else{
                    Bitmap bmp=decodeUri(uri);
                    // مساران مدمجان: نص الصورة الكاملة بعد إزالة خطوط الجدول + شرائح متداخلة
                    found=DutyParser.parseText(OcrEngine.recognizeDutyText(this,bmp));
                    for(Store.Duty d:DutyParser.parse(OcrEngine.recognizeWordsStrips(this,bmp,"eng"))){
                        boolean dup=false;
                        for(Store.Duty e:found) if(e.date.equals(d.date)
                            ||e.teacher.equalsIgnoreCase(d.teacher)) dup=true;
                        if(!dup) found.add(d);
                    }
                }
                Collections.sort(found,(a,b)->a.date.compareTo(b.date));
                List<Store.Duty> result=found;
                runOnUiThread(()->{pd.dismiss();previewDuties(result);});
            }catch(Exception e){
                runOnUiThread(()->{pd.dismiss();Toast.makeText(this,tr("تعذّرت قراءة جدول الإشراف"),Toast.LENGTH_LONG).show();});
            }
        }).start();
    }
    void previewDuties(List<Store.Duty> found){
        if(found.isEmpty()){
            dlgBuilder().setTitle(tr("إشراف البوابة"))
                .setMessage(tr("لم نستخرج مهام إشراف. جرّب صورة مستقيمة واضحة يظهر فيها الاسم والتاريخ واليوم."))
                .setPositiveButton(tr("حسنًا"),null).show();
            return;
        }
        List<Store.Duty> pending=new ArrayList<>(found);
        Set<Long> selected=new HashSet<>();
        for(Store.Duty d:pending) selected.add(d.id);
        LinearLayout box=new LinearLayout(this);box.setOrientation(LinearLayout.VERTICAL);box.setLayoutDirection(dir());box.setPadding(dp(14),dp(8),dp(14),dp(8));
        ScrollView sv=new ScrollView(this);sv.addView(box);
        AlertDialog dlg=dlgBuilder()
            .setTitle(tr("معاينة مشرفي البوابة ("+pending.size()+")")).setView(sv)
            .setPositiveButton(tr("التالي: الملخص"),null)
            .setNegativeButton(tr("إلغاء"),null).create();
        Runnable[] renderRef=new Runnable[1];
        renderRef[0]=()->{
            box.removeAllViews();
            box.addView(wizardHeader(2));
            box.addView(tv("تنبيه تلقائي قبل 6:15 صباحًا و12:00 قبل الانصراف في يوم كل مشرف:",14,C_MUTED,false));
            for(Store.Duty d:new ArrayList<>(pending)){
                LinearLayout card=new LinearLayout(this);card.setOrientation(LinearLayout.VERTICAL);
                card.setBackgroundColor(C_CARD);card.setPadding(dp(10),dp(8),dp(10),dp(8));
                LinearLayout.LayoutParams cp=new LinearLayout.LayoutParams(-1,-2);cp.setMargins(0,dp(8),0,dp(8));card.setLayoutParams(cp);
                CheckBox cb=styledCheckBox();
                cb.setText(tr(d.date+(d.dayName.isEmpty()?"":" ("+Lang.storedDay(d.dayName)+")")+" — "+d.teacher));
                cb.setTextSize(16);cb.setChecked(selected.contains(d.id));
                cb.setOnCheckedChangeListener((b,chk)->{if(chk)selected.add(d.id);else selected.remove(d.id);});
                card.addView(cb);
                LinearLayout br=new LinearLayout(this);
                Button ed=btn("تعديل",Color.rgb(90,110,140));Button del=btn("حذف",Color.rgb(200,60,60));
                br.addView(ed);br.addView(del);card.addView(br);
                ed.setOnClickListener(v->{
                    LinearLayout form=new LinearLayout(this);form.setOrientation(LinearLayout.VERTICAL);form.setLayoutDirection(dir());form.setPadding(dp(20),dp(8),dp(20),dp(8));
                    EditText teacher=field(form,"اسم المشرف",d.teacher);
                    EditText date=field(form,"التاريخ (yyyy-MM-dd)",d.date);
                    dlgBuilder().setTitle(tr("تعديل مهمة الإشراف")).setView(form)
                        .setPositiveButton(tr("حفظ"),(d2,w2)->{
                            String nd=date.getText().toString().trim();
                            java.util.Calendar dc=java.util.Calendar.getInstance(Locale.US);
                            dc.setLenient(false);
                            try{
                                String[] pp=nd.split("-");
                                dc.set(Integer.parseInt(pp[0]),Integer.parseInt(pp[1])-1,Integer.parseInt(pp[2]));
                                dc.getTime();
                            }catch(Exception ex){
                                Toast.makeText(this,tr("تاريخ غير صحيح، اكتبه بصيغة yyyy-MM-dd"),Toast.LENGTH_LONG).show();
                                return;
                            }
                            d.teacher=teacher.getText().toString().trim();
                            d.date=nd;
                            d.dayName=new java.text.SimpleDateFormat("EEEE",Locale.US).format(dc.getTime());
                            renderRef[0].run();
                        }).setNegativeButton(tr("إلغاء"),null).show();
                });
                del.setOnClickListener(v->confirmDelete("حذف المهمة من المعاينة",
                    "هل تريد حذف مهمة إشراف "+d.teacher+" ("+d.date+") من قائمة الإدخال؟",
                    ()->{pending.remove(d);selected.remove(d.id);renderRef[0].run();}));
                box.addView(card);
            }
        };
        renderRef[0].run();
        dlg.setOnShowListener(d->dlg.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            List<Store.Duty> chosenD=new ArrayList<>();
            for(Store.Duty duty:pending)if(selected.contains(duty.id))chosenD.add(duty);
            if(chosenD.isEmpty()){Toast.makeText(this,tr("اختر مهمة إشراف واحدة على الأقل"),Toast.LENGTH_SHORT).show();return;}
            List<Store.Duty> existingD=Store.loadDuties(this);
            int dupD=0;String firstD="",lastD="";
            Set<String> seenD=new HashSet<>();
            for(Store.Duty x:existingD)seenD.add(x.date+"|"+x.teacher.toLowerCase(Locale.ROOT));
            for(Store.Duty duty:chosenD){
                if(!seenD.add(duty.date+"|"+duty.teacher.toLowerCase(Locale.ROOT)))dupD++;
                if(firstD.isEmpty()||duty.date.compareTo(firstD)<0)firstD=duty.date;
                if(duty.date.compareTo(lastD)>0)lastD=duty.date;}
            String sumD=tr("• مهام إشراف محددة: ")+chosenD.size()+tr(" من ")+pending.size()+"\n"
                +tr("• مهام جديدة ستُحفظ: ")+(chosenD.size()-dupD)+"\n"
                +tr("• مكررة موجودة أصلًا ستُتخطى: ")+dupD+"\n"
                +tr("• الفترة: ")+shortDate(firstD)+" – "+shortDate(lastD)+"\n"
                +tr("• سيُضبط تنبيه قبل كل مهمة جديدة بعد تأكيد الحفظ.");
            importSummaryDialog(sumD,()->{
            List<Store.Duty> duties=Store.loadDuties(this);
            int added=0;
            long base=System.currentTimeMillis();
            for(Store.Duty duty:pending){
                if(!selected.contains(duty.id)) continue;
                boolean dup=false;
                for(Store.Duty x:duties) if(x.date.equals(duty.date)&&x.teacher.equalsIgnoreCase(duty.teacher)) dup=true;
                if(dup) continue;
                duty.id=base+added*11+1; duties.add(duty); added++;
            }
            Store.saveDuties(this,duties);
            scheduleAllAsync();
            refresh(); dlg.dismiss();
            Toast.makeText(this,tr("تم إدخال "+added+" مهمة إشراف وضبط التنبيهات اليومية"),Toast.LENGTH_LONG).show();
            });
        }));
        dlg.show();
    }
    void exportAllPdf(){
        try{
            LinkedHashSet<String> opts=new LinkedHashSet<>();
            if(tab==1){ for(String o:allGridOptions(false)) opts.add(o); }
            else if(tab==2){ for(String o:allGridOptions(true)) opts.add(o); }
            else { for(String o:allGridOptions(true)) opts.add(o); for(String o:allGridOptions(false)) opts.add(o); }
            List<String> pageOpts=new ArrayList<>();
            for(String opt:opts)if(!filterEntries(opt).isEmpty())pageOpts.add(opt);
            android.graphics.pdf.PdfDocument doc=new android.graphics.pdf.PdfDocument();
            int pageNo=1;
            for(String opt:pageOpts){
                List<Store.Entry> list=filterEntries(opt);
                android.graphics.pdf.PdfDocument.PageInfo info=
                    new android.graphics.pdf.PdfDocument.PageInfo.Builder(842,595,pageNo).create(); // A4 أفقي لكل جدول
                android.graphics.pdf.PdfDocument.Page page=doc.startPage(info);
                Canvas pc=page.getCanvas();pc.save();pc.scale(842f/1754f,595f/1240f);
                GridExport.draw(pc,1754,1240,list,"جدول "+opt,null,entries);
                pc.restore();drawA4PageNumber(pc,842,595,pageNo,pageOpts.size());
                pageNo++;
                doc.finishPage(page);
            }
            ContentValues cv=new ContentValues();
            cv.put(MediaStore.Downloads.DISPLAY_NAME,"school-timetables-"+System.currentTimeMillis()+".pdf");
            cv.put(MediaStore.Downloads.MIME_TYPE,"application/pdf");
            Uri uri=null;
            if(Build.VERSION.SDK_INT>=29){
                cv.put(MediaStore.Downloads.RELATIVE_PATH,"Download/schedule");
                uri=getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI,cv);
            }
            if(uri!=null){
                try(java.io.OutputStream out=getContentResolver().openOutputStream(uri)){doc.writeTo(out);}
                doc.close();
                Intent i=new Intent(Intent.ACTION_SEND);i.setType("application/pdf");
                i.putExtra(Intent.EXTRA_STREAM,uri);
                i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                startActivity(Intent.createChooser(i,tr("مشاركة جداول المعلمين والفصول")));
                Toast.makeText(this,tr("حُفظ ملف كل الجداول ("+(pageNo-1)+" جدولًا) في التنزيلات"),Toast.LENGTH_LONG).show();
            }else{doc.close();Toast.makeText(this,tr("يحتاج أندرويد 10 أو أحدث"),Toast.LENGTH_LONG).show();}
        }catch(Exception e){Toast.makeText(this,tr("تعذّر تصدير كل الجداول"),Toast.LENGTH_LONG).show();}
    }

    /** وضع يوم الامتحان: بطاقة مركزة في الرئيسية يوم وجود اختبار */
    LinearLayout examDayCard(){
        String today=todayStr();org.json.JSONArray evs=Store.jsonArray(this,"events");
        List<org.json.JSONObject> exams=new ArrayList<>();
        for(int i=0;i<evs.length();i++){org.json.JSONObject o=evs.optJSONObject(i);
            if(o!=null&&"اختبار".equals(o.optString("kind"))
                &&o.optString("date").compareTo(today)<=0
                &&o.optString("endDate",o.optString("date")).compareTo(today)>=0)exams.add(o);}
        if(exams.isEmpty())return null;
        LinearLayout c=col();c.setBackground(grad(Color.rgb(154,52,18),ORANGE));
        c.setElevation(dp(6));c.setPadding(dp(18),dp(14),dp(18),dp(14));
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);
        lp.setMargins(0,0,0,dp(12));c.setLayoutParams(lp);
        c.addView(tv("📝 وضع يوم الامتحان",20,Color.WHITE,true));
        for(org.json.JSONObject o:exams){
            c.addView(tvRaw("📝 "+tr(o.optString("title"))
                +(o.optString("notes").isEmpty()?"":"  •  "+tr(o.optString("notes"))),15,Color.WHITE,true));}
        int ti=todayIndex();String me=Store.myTeacher(this);
        if(ti>=0)for(Store.Entry e:entries)if(e.day==ti&&(me.isEmpty()||me.equalsIgnoreCase(e.teacher.trim())))
            c.addView(tvRaw("🕐 "+subjectName(e.subject)+" — "+e.classes+"  •  "
                +Store.fmt(e.start)+"–"+Store.fmt(e.end),14,Color.argb(240,255,255,255),false));
        Button att=new Button(this);att.setText(tr("✓ قائمة حضور اليوم"));
        att.setTextColor(Color.rgb(154,52,18));att.setTypeface(null,Typeface.BOLD);att.setAllCaps(false);
        att.setBackground(round(Color.WHITE,16));att.setLayoutParams(fullW(50));
        att.setOnClickListener(v->{haptic(v);stuDate=todayStr();
            stuAttWeek=Store.weekOfDate(this,stuDate);switchTab(4);});
        c.addView(att);
        Button grades=new Button(this);grades.setText(tr("📝 درجات الاختبارات"));
        grades.setTextColor(Color.WHITE);grades.setTypeface(null,Typeface.BOLD);grades.setAllCaps(false);
        grades.setBackground(round(Color.argb(70,255,255,255),16));grades.setLayoutParams(fullW(50));
        grades.setOnClickListener(v->{haptic(v);switchTab(6);});
        c.addView(grades);
        return c;
    }
    /** مشاركة تقرير الطالب واتساب مباشرة كصورة مع النص */
    void shareReportWhatsApp(Bitmap bmp,String baseName,String text){
        Uri uri=saveImageToGallery(bmp,baseName,false,"مشاركة تقرير الطالب");
        if(uri==null)return;
        Intent i=new Intent(Intent.ACTION_SEND);i.setType("image/png");
        i.putExtra(Intent.EXTRA_STREAM,uri);i.putExtra(Intent.EXTRA_TEXT,text);
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        i.setPackage("com.whatsapp");
        try{startActivity(i);}
        catch(Exception e){i.setPackage(null);
            try{startActivity(Intent.createChooser(i,tr("💬 مشاركة التقرير واتساب")));}
            catch(Exception e2){Toast.makeText(this,tr("واتساب غير مثبت على هذا الجهاز"),Toast.LENGTH_LONG).show();}}
    }
    // ===== 1) شاشة اليوم: الحالية/القادمة مع عدّاد =====
    LinearLayout nowNextCard(int ti){
        List<Store.Entry> todays=new ArrayList<>();
        String me3=Store.myTeacher(this);
        for(Store.Entry e:entries)if(e.day==ti&&(me3.isEmpty()||me3.equalsIgnoreCase(e.teacher.trim())))todays.add(e);
        Collections.sort(todays,(x,y)->x.start-y.start);
        Calendar now=Calendar.getInstance();
        int nowMin=now.get(Calendar.HOUR_OF_DAY)*60+now.get(Calendar.MINUTE);
        Store.Entry current=null,next=null;
        for(Store.Entry e:todays){
            if(nowMin>=e.start&&nowMin<e.end)current=e;
            if(next==null&&e.start>nowMin)next=e;
        }
        LinearLayout c=card();
        if(current==null&&next==null){
            c.addView(tv(todays.isEmpty()?"لا حصص اليوم":"انتهت حصص اليوم 🎉",17,C_TEXT,true));
            return c;
        }
        c.setBackground(grad(current!=null?Color.rgb(6,95,70):NAVY,current!=null?GREEN:Color.rgb(14,116,144)));
        Store.Entry show=current!=null?current:next;
        c.addView(tv(current!=null?"● الحصة الحالية الآن":"⏳ الحصة القادمة",13,Color.rgb(191,219,254),true));
        c.addView(tvRaw(subjectName(show.subject)+" — "+show.classes,23,Color.WHITE,true));
        c.addView(tvRaw(dispTeacher(show.teacher)+"  •  "+Store.fmt(show.start)+" – "+Store.fmt(show.end),15,Color.rgb(224,242,254),false));
        final boolean isCur=current!=null;
        final TextView countTv=tv("",16,Color.WHITE,true);c.addView(countTv);
        final Runnable[] tick=new Runnable[1];
        tick[0]=()->{if(!countTv.isAttachedToWindow())return;
            Calendar n2=Calendar.getInstance();
            int targetMin=isCur?show.end:show.start;
            long diff=(targetMin*60L-(n2.get(Calendar.HOUR_OF_DAY)*3600L+n2.get(Calendar.MINUTE)*60L+n2.get(Calendar.SECOND)));
            if(diff<0)diff=0;
            countTv.setText(tr(isCur?"⏱ تنتهي بعد ":"⏱ تبدأ بعد ")
                +String.format(Locale.US,"%d:%02d:%02d",diff/3600,(diff%3600)/60,diff%60));
            countTv.postDelayed(tick[0],1000);};
        countTv.post(tick[0]);
        Button attBtn=new Button(this);attBtn.setText(tr("✓ سجّل حضور الفصل"));
        attBtn.setTextColor(Color.rgb(6,78,59));attBtn.setTypeface(null,Typeface.BOLD);attBtn.setAllCaps(false);
        attBtn.setBackground(round(Color.WHITE,16));attBtn.setLayoutParams(fullW(50));
        attBtn.setOnClickListener(v->{haptic(v);
            for(String cl:classSet(show.classes))if(classesList().contains(cl)){stuClass=cl;break;}
            stuDate=todayStr();stuAttWeek=Store.weekOfDate(this,stuDate);
            Calendar tc2=Store.parseDate(stuDate);
            stuAttDay=tc2==null?0:Math.max(0,Math.min(4,tc2.get(Calendar.DAY_OF_WEEK)-1));
            switchTab(4);});
        c.addView(attBtn);
        if(current!=null&&next!=null)
            c.addView(tvRaw(tr("وبعدها: ")+subjectName(next.subject)+" — "+next.classes+"  •  "+Store.fmt(next.start),13,Color.rgb(224,242,254),false));
        if(!show.notes.isEmpty())c.addView(tvRaw("📝 "+tr(show.notes),13,Color.rgb(255,237,213),false));
        return c;
    }

    // ===== 3) بحث سريع معلم/فصل =====
    LinearLayout quickSearchCard(){
        LinearLayout c=card();
        c.addView(tv("🔎 بحث شامل",16,C_TEXT,true));
        EditText q=input("ابحث عن طالب أو معلم أو فصل أو مادة");globalSearchInput=q;
        c.addView(q);
        LinearLayout results=col();c.addView(results);
        q.addTextChangedListener(new TextWatcher(){
            public void afterTextChanged(Editable e){
                results.removeAllViews();
                String s=e.toString().trim().toLowerCase(Locale.US);
                if(s.isEmpty())return;
                Set<String> teachers=new LinkedHashSet<>(),classes=new LinkedHashSet<>();
                List<String[]> studentsFound=new ArrayList<>();
                for(Store.Entry x:entries){
                    if(!x.teacher.trim().isEmpty()&&x.teacher.toLowerCase(Locale.US).contains(s))teachers.add(x.teacher.trim());
                    for(String cl:classSet(x.classes))if(cl.toLowerCase(Locale.US).contains(s))classes.add(cl);
                }
                org.json.JSONObject stuObj=Store.jsonObject(MainActivity.this,"students");
                java.util.Iterator<String> clsKeys=stuObj.keys();
                while(clsKeys.hasNext()){
                    String cl=clsKeys.next();
                    if(cl.toLowerCase(Locale.US).contains(s))classes.add(cl);
                    for(String n:Store.students(MainActivity.this,cl))
                        if(n.toLowerCase(Locale.ROOT).contains(s))studentsFound.add(new String[]{cl,n});
                }
                int shown=0;
                for(String[] sf:studentsFound){
                    if(shown++>=8)break;
                    final String fCls=sf[0],fName=sf[1];
                    Button b=ghostBtn("🎓 "+fName,GREEN);b.setText("🎓 "+fName+tr(" — الفصل ")+fCls);
                    b.setLayoutParams(fullW(46));
                    b.setOnClickListener(v->{if(searchDialog!=null)searchDialog.dismiss();stuClass=fCls;stuSearch=fName;stuFocus=fName;stuSection=0;switchTab(4);});
                    results.addView(b);
                }
                for(String name:teachers){
                    if(shown++>=6)break;
                    Button b=ghostBtn("👨‍🏫 "+name,BLUE);b.setText(tr("👨‍🏫 ")+name);
                    b.setLayoutParams(fullW(46));
                    b.setOnClickListener(v->{if(searchDialog!=null)searchDialog.dismiss();gridSelected="المعلم: "+name;schoolSub=0;switchTab(2);});
                    results.addView(b);
                }
                for(String name:classes){
                    if(shown++>=12)break;
                    Button b=ghostBtn("📚 "+name,TEAL);b.setText(tr("📚 الفصل ")+name);
                    b.setLayoutParams(fullW(46));
                    b.setOnClickListener(v->{if(searchDialog!=null)searchDialog.dismiss();gridSelected="الفصل: "+name;schoolSub=0;switchTab(1);});
                    results.addView(b);
                }
                // حصص مطابقة للمادة/المعلم
                int lessons=0;
                for(Store.Entry x:entries){
                    if(lessons>=5)break;
                    if(subjectName(x.subject).toLowerCase(Locale.US).contains(s)||x.subject.contains(s)){
                        results.addView(lessonCard(x,false));lessons++;
                    }
                }
                if(studentsFound.isEmpty()&&teachers.isEmpty()&&classes.isEmpty()&&lessons==0)
                    results.addView(tv("لا نتائج مطابقة للبحث.",13,C_MUTED,false));
            }
            public void beforeTextChanged(CharSequence s,int a,int b,int c){}
            public void onTextChanged(CharSequence s,int a,int b,int c){}
        });
        return c;
    }

    // ===== 5) ملاحظة سريعة لكل حصة =====
    void noteDialog(Store.Entry e){
        LinearLayout form=col();form.setLayoutDirection(dir());form.setPadding(dp(20),dp(10),dp(20),dp(10));
        form.addView(tvRaw(subjectName(e.subject)+" — "+e.classes+"  •  "+Lang.dayLabel(e.day)+" "+Store.fmt(e.start),15,C_TEXT,true));
        EditText note=input("مثال: واجب / اختبار قصير / اجتماع");
        note.setSingleLine(false);note.setText(e.notes);form.addView(note);
        dlgBuilder().setTitle(tr("📝 ملاحظة الحصة")).setView(form)
            .setPositiveButton(tr("حفظ"),(d,w)->{
                for(Store.Entry x:entries)if(x.id==e.id)x.notes=note.getText().toString().trim();
                Store.save(this,entries);refresh();
                Toast.makeText(this,tr("تم حفظ الملاحظة"),Toast.LENGTH_SHORT).show();})
            .setNegativeButton(tr("إلغاء"),null).show();
    }

    // ===== 4) حصص الاحتياطي/التبديل =====
    LinearLayout coversSection(boolean homeOnly){
        LinearLayout wrap=col();
        String today=new java.text.SimpleDateFormat("yyyy-MM-dd",Locale.US).format(new Date());
        List<Store.Cover> covers=new ArrayList<>();
        for(Store.Cover v:Store.loadCovers(this))if(!homeOnly||v.date.compareTo(today)>=0)covers.add(v);
        if(homeOnly&&covers.isEmpty())return wrap;
        wrap.addView(sectionTitle("🔄 حصص الاحتياطي والتبديل"+(homeOnly?" القادمة":"")));
        if(covers.isEmpty())wrap.addView(tv("لا حصص احتياطي أو تبديل مسجلة. سجّلها وسيصلك تنبيه قبل موعدها.",13,C_MUTED,false));
        int shown=0;
        for(Store.Cover v:covers){
            if(homeOnly&&shown++>=3)break;
            LinearLayout c=card();
            boolean isToday=v.date.equals(today);
            if(isToday)c.setBackground(roundStroke(dark?Color.rgb(52,36,60):Color.rgb(250,245,255),22,PURPLE));
            c.addView(tvRaw(tr(v.kind)+" — "+subjectName(v.subject)+" — "+v.classes,16,C_TEXT,true));
            c.addView(tvRaw(v.date+"  •  "+Store.fmt(v.start)+"–"+Store.fmt(v.end)+"  •  "+dispTeacher(v.teacher)+
                (v.withTeacher.isEmpty()?"":tr("  •  مع: ")+v.withTeacher),13,C_MUTED,false));
            if(!v.notes.isEmpty())c.addView(tvRaw("📝 "+v.notes,13,accentText(ORANGE),false));
            if(!homeOnly){
                Button del=ghostBtn("حذف",RED);
                del.setLayoutParams(fullW(42));
                del.setOnClickListener(x->confirmDelete("حذف حصة الاحتياطي / التبديل",
                    "هل تريد حذف حصة "+v.kind+" — "+subjectName(v.subject)+" — "+v.classes+" ("+v.date+")؟",()->{
                    List<Store.Cover> all=Store.loadCovers(this);
                    all.removeIf(y->y.id==v.id);
                    Store.saveCovers(this,all);scheduleAllAsync();refresh();}));
                c.addView(del);
            }
            wrap.addView(c);
        }
        if(!homeOnly){
            Button add=primaryBtn("＋ تسجيل حصة احتياطي / تبديل",PURPLE);
            add.setLayoutParams(fullW(54));
            add.setOnClickListener(v->coverDialog());
            wrap.addView(add);
        }
        return wrap;
    }
    void coverDialog(){
        LinearLayout form=col();form.setLayoutDirection(dir());form.setPadding(dp(20),dp(10),dp(20),dp(10));
        Spinner kind=newSpinner();
        kind.setAdapter(spinnerAdapter(Lang.trAll(new String[]{"احتياطي","تبديل"})));
        form.addView(tv("نوع الحصة",14,C_MUTED,true));form.addView(kind);
        Set<String> teachers=new LinkedHashSet<>(),subjects=new LinkedHashSet<>(),classesSet=new LinkedHashSet<>();
        for(Store.Entry x:entries){teachers.add(x.teacher);subjects.add(subjectName(x.subject));classesSet.addAll(classSet(x.classes));}
        AutoCompleteTextView teacher=autoField(form,"اسم المعلم","اختر من القائمة أو اكتب اسمًا جديدًا","",teachers);
        AutoCompleteTextView subject=autoField(form,"المادة","اختر من القائمة أو اكتب مادة جديدة","",subjects);
        AutoCompleteTextView classes=autoField(form,"الفصول","مثال: 11A أو 7/1، 7/2","",classesSet);
        AutoCompleteTextView with=autoField(form,"مع الزميل (للتبديل، اختياري)","اسم الزميل","",teachers);
        Calendar cal=Calendar.getInstance();
        int[] ymd={cal.get(Calendar.YEAR),cal.get(Calendar.MONTH),cal.get(Calendar.DAY_OF_MONTH)};
        int[] times={8*60,8*60+45};
        Button dateB=ghostBtn("",PURPLE);dateB.setLayoutParams(fullW(48));
        Runnable updDate=()->dateB.setText(tr("التاريخ: ")+String.format(Locale.US,"%04d-%02d-%02d",ymd[0],ymd[1]+1,ymd[2]));
        updDate.run();form.addView(dateB);
        dateB.setOnClickListener(v->new DatePickerDialog(this,dialogTheme(),(dp2,y,m,d)->{ymd[0]=y;ymd[1]=m;ymd[2]=d;updDate.run();},ymd[0],ymd[1],ymd[2]).show());
        LinearLayout timeRow=rowL();
        Button startB=ghostBtn("",NAVY),endB=ghostBtn("",TEAL);
        Runnable upd=()->{startB.setText(tr("البداية: "+Store.fmt(times[0])));endB.setText(tr("النهاية: "+Store.fmt(times[1])));};
        upd.run();timeRow.addView(startB);timeRow.addView(endB);form.addView(timeRow);
        startB.setOnClickListener(v->new TimePickerDialog(this,dialogTheme(),(tp,h,m)->{times[0]=h*60+m;upd.run();},times[0]/60,times[0]%60,false).show());
        endB.setOnClickListener(v->new TimePickerDialog(this,dialogTheme(),(tp,h,m)->{times[1]=h*60+m;upd.run();},times[1]/60,times[1]%60,false).show());
        EditText notes=input("ملاحظات (اختياري)");form.addView(notes);
        ScrollView sv=new ScrollView(this);sv.addView(form);
        dlgBuilder().setTitle(tr("🔄 تسجيل حصة احتياطي / تبديل")).setView(sv)
            .setPositiveButton(tr("حفظ وضبط التنبيه"),(d,w)->{
                String t=teacher.getText().toString().trim(),s=subject.getText().toString().trim(),cl=classes.getText().toString().trim();
                if(t.isEmpty()||s.isEmpty()||cl.isEmpty()||times[1]<=times[0]){
                    Toast.makeText(this,tr("املأ المعلم والمادة والفصول ووقتًا صحيحًا"),Toast.LENGTH_LONG).show();return;}
                Store.Cover v=new Store.Cover();
                v.id=System.currentTimeMillis();
                v.kind=kind.getSelectedItemPosition()==1?"تبديل":"احتياطي";
                v.teacher=t;v.subject=s;v.classes=cl;v.withTeacher=with.getText().toString().trim();
                v.date=String.format(Locale.US,"%04d-%02d-%02d",ymd[0],ymd[1]+1,ymd[2]);
                v.start=times[0];v.end=times[1];v.notes=notes.getText().toString().trim();
                List<Store.Cover> all=Store.loadCovers(this);all.add(v);
                Store.saveCovers(this,all);scheduleAllAsync();refresh();
                Toast.makeText(this,tr("تم تسجيل الحصة وضبط التنبيه قبلها"),Toast.LENGTH_LONG).show();
            })
            .setNegativeButton(tr("إلغاء"),null).show();
    }

    // ===== 6) النسخ الاحتياطي والاستعادة =====
    void exportBackup(){
        try{
            Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT);
            i.addCategory(Intent.CATEGORY_OPENABLE);i.setType("application/json");
            i.putExtra(Intent.EXTRA_TITLE,"school-timetable-backup-"+
                new java.text.SimpleDateFormat("yyyy-MM-dd",Locale.US).format(new Date())+".json");
            startActivityForResult(i,301);
        }catch(Exception e){Toast.makeText(this,tr("تعذّر فتح منتقي الملفات"),Toast.LENGTH_LONG).show();}
    }
    void writeBackup(Uri uri){
        try(java.io.OutputStream out=getContentResolver().openOutputStream(uri)){
            String js=Store.exportJson(this);if(js==null)throw new Exception("export");
            out.write(js.getBytes("UTF-8"));
            Toast.makeText(this,tr("تم حفظ النسخة الاحتياطية ✅"),Toast.LENGTH_LONG).show();
        }catch(Exception e){Toast.makeText(this,tr("تعذّر حفظ النسخة الاحتياطية"),Toast.LENGTH_LONG).show();}
    }
    void importBackup(){
        try{
            Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);
            i.addCategory(Intent.CATEGORY_OPENABLE);i.setType("application/json");
            startActivityForResult(i,302);
        }catch(Exception e){Toast.makeText(this,tr("تعذّر فتح منتقي الملفات"),Toast.LENGTH_LONG).show();}
    }
    void readBackup(Uri uri){
        try{
            StringBuilder sb=new StringBuilder();
            try(java.io.BufferedReader br=new java.io.BufferedReader(new java.io.InputStreamReader(getContentResolver().openInputStream(uri),"UTF-8"))){
                char[] buf=new char[8192];int n;while((n=br.read(buf))>0)sb.append(buf,0,n);
            }
            String json=sb.toString();
            dlgBuilder().setTitle(tr("↩ استعادة نسخة احتياطية"))
                .setMessage(tr("ستستبدل الاستعادة الحصص والإشراف والاحتياطي والإعدادات الحالية بمحتوى النسخة. هل تتابع؟"))
                .setPositiveButton(tr("استعادة"),(d,w)->{
                    int n=Store.importJson(this,json);
                    if(n<0){Toast.makeText(this,tr("ملف النسخة غير صالح"),Toast.LENGTH_LONG).show();return;}
                    Lang.init(this);entries=Store.load(this);stuUndoStack.clear();scheduleAllAsync();rebuildInPlace();
                    Toast.makeText(this,tr("تمت الاستعادة: "+n+" حصة ✅"),Toast.LENGTH_LONG).show();})
                .setNegativeButton(tr("إلغاء"),null).show();
        }catch(Exception e){Toast.makeText(this,tr("تعذّرت قراءة ملف النسخة"),Toast.LENGTH_LONG).show();}
    }

    // ===== 8) إحصائيات الحضور (في تبويب الطلاب فقط) =====
    /** إحصائيات الحضور والغياب — مكانها تبويب الطلاب (قسم الحضور) فقط، لا الإعدادات */
    DonutView stuDonut; TextView stuLegendPres,stuLegendAbs,stuLegendLate;
    View stuStatPres,stuStatAbs,stuStatLate;
    int[] attStatsCounts(){
        int pres=0,abs=0,late=0;
        org.json.JSONArray recs=Store.jsonArray(this,"studentRecords");
        for(int i=0;i<recs.length();i++){org.json.JSONObject o=recs.optJSONObject(i);if(o==null)continue;
            if(!stuClass.isEmpty()&&!o.optString("class").equals(stuClass))continue;
            String rd=o.optString("date","");
            if(Store.parseDate(rd)!=null&&!dateInTerm(rd,stuTerm))continue;
            List<String> recStudents=stuClassStudentsCache.get(o.optString("class"));
            if(recStudents==null){recStudents=Store.students(this,o.optString("class"));
                stuClassStudentsCache.put(o.optString("class"),recStudents);}
            if(recStudents.isEmpty()){ // فصل أُعيدت تسميته: العلامات الصريحة فقط
                org.json.JSONObject m=o.optJSONObject("marks");
                if(m!=null){java.util.Iterator<String> it=m.keys();
                    while(it.hasNext()){int v=m.optInt(it.next(),-1);
                        if(v==1)abs++;else if(v==0)pres++;}}}
            for(String n:recStudents){
                int mk=attMark(o,n);
                if(mk==1)abs++;else if(mk==0)pres++;}} // غير المسجل خارج الإحصاء
        org.json.JSONArray atts=Store.jsonArray(this,"attendance");
        for(int i=0;i<atts.length();i++){org.json.JSONObject o=atts.optJSONObject(i);if(o==null)continue;
            if(!stuClass.isEmpty()&&!o.optString("class").equals(stuClass))continue;
            org.json.JSONObject m=o.optJSONObject("marks");if(m==null)continue;
            java.util.Iterator<String> it=m.keys();
            while(it.hasNext()){int v=m.optInt(it.next(),-1);
                if(v==1)abs++;else if(v==2)late++;else if(v==0)pres++;}}
        return new int[]{pres,abs,late};
    }
    LinearLayout attendanceStatsSection(boolean animate){
        LinearLayout wrap=col();
        wrap.addView(tvRaw(tr("📊 إحصائيات الحضور والغياب")+" — "+termLabel(stuTerm),17,C_TEXT,true));
        int[] cnt=attStatsCounts();int pres=cnt[0],abs=cnt[1],late=cnt[2];
        LinearLayout ac=card();ac.setElevation(dp(1));
        ac.addView(tv("📈 الحضور والغياب",16,C_TEXT,true));
        int total=Math.max(1,pres+abs+late);
        LinearLayout donutRow=rowL();
        DonutView donut=new DonutView((float)pres/total,(float)abs/total);stuDonut=donut;
        donutRow.addView(donut,new LinearLayout.LayoutParams(iconDp(130,160),iconDp(130,160)));
        LinearLayout legend=col();legend.setPaddingRelative(dp(14),0,0,0);
        stuLegendPres=tvRaw(tr("✓ حاضر: ")+pres,15,accentText(GREEN),true);legend.addView(stuLegendPres);
        stuLegendAbs=tvRaw(tr("× غائب: ")+abs,15,accentText(RED),true);legend.addView(stuLegendAbs);
        stuLegendLate=tvRaw(tr("⏰ متأخر: ")+late,15,accentText(GOLD),true);legend.addView(stuLegendLate);
        donutRow.addView(legend,new LinearLayout.LayoutParams(0,-2,1));
        ac.addView(donutRow);
        stuStatPres=statBar(tr("✓ حاضر"),pres,total,GREEN,animate);ac.addView(stuStatPres);
        stuStatAbs=statBar(tr("× غائب"),abs,total,RED,animate);ac.addView(stuStatAbs);
        stuStatLate=statBar(tr("⏰ متأخر"),late,total,GOLD,animate);ac.addView(stuStatLate);
        wrap.addView(ac);
        return wrap;
    }
    LinearLayout statBar(String label,int value,int max,int color){return statBar(label,value,max,color,true);}
    LinearLayout statBar(String label,int value,int max,int color,boolean animate){
        LinearLayout r=rowL();r.setPadding(0,dp(2),0,dp(2));
        TextView l=tvRaw(label,13,C_TEXT,false);
        l.setLayoutParams(new LinearLayout.LayoutParams(dp(110),-2));r.addView(l);
        LinearLayout track=rowL();
        track.setBackground(round(dark?Color.rgb(40,50,80):Color.rgb(226,235,250),8));
        View fill=new View(this);fill.setBackground(gradR(color,lighten(color,0.35f),8));
        int w=Math.max(4,(int)(100f*value/Math.max(1,max)));
        LinearLayout.LayoutParams fillP=new LinearLayout.LayoutParams(0,dp(14),0);
        View spacer=new View(this);
        LinearLayout.LayoutParams spacerP=new LinearLayout.LayoutParams(0,dp(14),100);
        track.addView(fill,fillP);track.addView(spacer,spacerP);
        if(animate){
            android.animation.ValueAnimator va=android.animation.ValueAnimator.ofInt(0,w);
            va.setDuration(750);va.setInterpolator(new android.view.animation.DecelerateInterpolator());
            va.addUpdateListener(a->{int cur=(Integer)a.getAnimatedValue();
                fillP.weight=cur;spacerP.weight=100-cur;
                fill.setLayoutParams(fillP);spacer.setLayoutParams(spacerP);});
            va.start();
        }else{fillP.weight=w;spacerP.weight=100-w;}
        r.addView(track,new LinearLayout.LayoutParams(0,-2,1));
        TextView v=tvRaw(""+value,13,C_TEXT,true);v.setGravity(Gravity.CENTER);
        v.setLayoutParams(new LinearLayout.LayoutParams(dp(36),-2));r.addView(v);
        r.setTag(new View[]{fill,spacer,v});
        return r;
    }

    /** تحديث شريط إحصائي موجود في مكانه دون إعادة بنائه */
    void setStatBar(View row,int value,int max){
        if(!(row.getTag() instanceof View[]))return;
        View[] t=(View[])row.getTag();
        int w=Math.max(4,(int)(100f*value/Math.max(1,max)));
        LinearLayout.LayoutParams fp=(LinearLayout.LayoutParams)t[0].getLayoutParams();
        LinearLayout.LayoutParams spp=(LinearLayout.LayoutParams)t[1].getLayoutParams();
        fp.weight=w;spp.weight=100-w;
        t[0].setLayoutParams(fp);t[1].setLayoutParams(spp);
        ((TextView)t[2]).setText(""+value);
    }
    // ===== الدفعة الثانية =====
    String attClass="", attDate="", attSubject="", gradeClass="";
    Map<String,Integer> attMarks=new HashMap<>();
    boolean unlocked=false; long stoppedAt=0;
    String todayStr(){return new java.text.SimpleDateFormat("yyyy-MM-dd",Locale.US).format(new Date());}
    List<String> teachersList(){
        LinkedHashSet<String> s=new LinkedHashSet<>();
        for(Store.Entry e:entries)if(!e.teacher.trim().isEmpty()&&!"class".equals(e.source))s.add(e.teacher.trim());
        List<String> out=new ArrayList<>(s);Collections.sort(out,String.CASE_INSENSITIVE_ORDER);return out;
    }
    List<String> classesList(){
        LinkedHashSet<String> s=new LinkedHashSet<>();
        for(Store.Entry e:entries)s.addAll(classSet(e.classes));
        // فصول لها طلاب مسجلون حتى لو لا حصص
        org.json.JSONObject st=Store.jsonObject(this,"students");
        java.util.Iterator<String> it=st.keys();while(it.hasNext())s.add(it.next());
        List<String> out=new ArrayList<>(s);Collections.sort(out,String.CASE_INSENSITIVE_ORDER);return out;
    }
    Spinner classSpinner(String current,java.util.function.Consumer<String> onPick){
        Spinner sp=newSpinner();
        List<String> cls=classesList();if(cls.isEmpty())cls.add("—");
        sp.setAdapter(spinnerAdapter(cls));
        int idx=cls.indexOf(current);if(idx>=0)sp.setSelection(idx);
        final boolean[] firstSel={idx<0};
        sp.setBackground(roundStroke(C_CARD,16,C_LINE));sp.setPadding(dp(10),dp(8),dp(10),dp(8));
        sp.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){
            public void onItemSelected(AdapterView<?>p,View v,int pos,long id){
                if(firstSel[0]){firstSel[0]=false;return;}
                String v2=cls.get(pos);if(!v2.equals(current))onPick.accept(v2);}
            public void onNothingSelected(AdapterView<?>p){}});
        return sp;
    }

    // ===== 6) وضع «من أنا» =====
    LinearLayout myTeacherCard(){
        LinearLayout wrap=col();
        LinearLayout c=card();
        String me=Store.myTeacher(this);
        c.addView(tv(me.isEmpty()?"اختر اسمك وسيفتح التطبيق على حصصك أنت، وتصلك تنبيهات حصصك وإشرافك فقط."
            :"أنت: "+me+" — الرئيسية تعرض حصصك، والتنبيهات لحصصك وإشرافك فقط.",14,C_MUTED,false));
        Spinner sp=newSpinner();
        List<String> opts=new ArrayList<>();opts.add(tr("— لم أختر بعد —"));opts.addAll(teachersList());
        sp.setAdapter(spinnerAdapter(opts));
        int idx=teachersList().indexOf(me);sp.setSelection(idx<0?0:idx+1);
        final boolean[] firstMe={idx<0&&!me.isEmpty()};
        sp.setBackground(roundStroke(C_CARD,16,C_LINE));sp.setPadding(dp(10),dp(8),dp(10),dp(8));
        sp.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){
            public void onItemSelected(AdapterView<?>p,View v,int pos,long id){
                if(firstMe[0]){firstMe[0]=false;return;}
                String v2=pos==0?"":teachersList().get(pos-1);
                if(!v2.equals(Store.myTeacher(MainActivity.this))){
                    Store.setMyTeacher(MainActivity.this,v2);scheduleAllAsync();
                    Toast.makeText(MainActivity.this,tr(v2.isEmpty()?"أُلغي وضع «من أنا»":"تم: حصصك وتنبيهاتك أنت فقط"),Toast.LENGTH_SHORT).show();
                    rebuildInPlace();
                }}
            public void onNothingSelected(AdapterView<?>p){}});
        c.addView(sp);wrap.addView(c);return wrap;
    }
    // ===== 5) مشاركة جدولي PDF/صورة =====
    LinearLayout shareMySection(){
        LinearLayout wrap=col();wrap.addView(sectionTitle("📤 مشاركة الجدول"));
        String me=Store.myTeacher(this);
        if(me.isEmpty()){
            wrap.addView(tv("اختر اسمك في «من أنا؟» في الإعدادات لمشاركة جدولك، أو شارك أي جدول من شبكة الطلاب/المعلمين بأزرار التصدير.",13,C_MUTED,false));
            Button shareTxt0=ghostBtn("مشاركة الجدول كنص",TEAL);
            shareTxt0.setLayoutParams(fullW(50));
            shareTxt0.setOnClickListener(v->shareText());
            wrap.addView(shareTxt0);
            return wrap;
        }
        LinearLayout r=rowL();
        Button pdf=primaryBtn("مشاركة جدولي PDF",ORANGE);
        Button png=primaryBtn("مشاركة جدولي صورة",GREEN);
        Button savePng=ghostBtn("💾 حفظ جدولي كصورة",TEAL);
        pdf.setOnClickListener(v->exportPdf(filterEntries("المعلم: "+me),"جدول المعلم: "+me));
        png.setOnClickListener(v->imagePreviewDialog("📅 جدول المعلم: "+me,
            timetableBitmap("المعلم: "+me),"timetable-teacher-"+me,"مشاركة الجدول الملون"));
        savePng.setOnClickListener(v->imagePreviewDialog("📅 جدول المعلم: "+me,
            timetableBitmap("المعلم: "+me),"timetable-teacher-"+me,"مشاركة الجدول الملون"));
        r.addView(pdf);r.addView(png);wrap.addView(r);
        savePng.setLayoutParams(fullW(50));wrap.addView(savePng);
        Button shareTxt=ghostBtn("مشاركة الجدول كنص",TEAL);
        shareTxt.setLayoutParams(fullW(50));
        shareTxt.setOnClickListener(v->shareText());
        wrap.addView(shareTxt);return wrap;
    }

    // ===== 1) حضور وغياب الطلاب =====
    void loadAttMarks(){
        attMarks.clear();
        org.json.JSONArray a=Store.jsonArray(this,"attendance");
        for(int i=0;i<a.length();i++){org.json.JSONObject o=a.optJSONObject(i);if(o==null)continue;
            if(o.optString("date").equals(attDate)&&o.optString("class").equals(attClass)
               &&(attSubject.isEmpty()||o.optString("subject").equals(attSubject))){
                if(attSubject.isEmpty())attSubject=o.optString("subject");
                org.json.JSONObject m=o.optJSONObject("marks");
                if(m!=null){java.util.Iterator<String> it=m.keys();
                    while(it.hasNext()){String k=it.next();attMarks.put(k,m.optInt(k,0));}}
                return;
            }}
    }
    void styleOldAttButton(Button b,int m){
        b.setText(tr(m==1?"❌ غائب":m==2?"⏰ متأخر":m==0?"✅ حاضر":"— غير مسجل"));
        if(m<0){b.setTextColor(C_TEXT);
            b.setBackground(roundStroke(dark?Color.rgb(51,65,85):Color.rgb(226,232,240),12,C_MUTED));}
        else{b.setTextColor(Color.WHITE);
            b.setBackground(round(m==1?RED:m==2?GOLD:GREEN,12));}
    }
    LinearLayout attendanceSection(){
        LinearLayout wrap=col();wrap.addView(sectionTitle("✅ حضور وغياب الطلاب"));
        if(attDate.isEmpty())attDate=todayStr();
        List<String> cls=classesList();
        if(attClass.isEmpty()&&!cls.isEmpty()){attClass=cls.get(0);loadAttMarks();}
        LinearLayout c=card();
        LinearLayout r=rowL();
        r.addView(tv("الفصل",15,C_TEXT,true),new LinearLayout.LayoutParams(0,-2,1));
        r.addView(classSpinner(attClass,v->{attClass=v;attSubject="";loadAttMarks();showTabInPlace();}));
        c.addView(r);
        LinearLayout r2=rowL();
        Button dateB=ghostBtn("",TEAL);dateB.setText(tr("التاريخ: ")+attDate);
        dateB.setOnClickListener(v->{
            String[] pp=attDate.split("-");
            new DatePickerDialog(this,dialogTheme(),(dp2,y,m,d)->{
                attDate=String.format(Locale.US,"%04d-%02d-%02d",y,m+1,d);loadAttMarks();showTabInPlace();
            },Integer.parseInt(pp[0]),Integer.parseInt(pp[1])-1,Integer.parseInt(pp[2])).show();});
        EditText subj=input("المادة (اختياري)");subj.setText(attSubject);
        subj.setLayoutParams(new LinearLayout.LayoutParams(0,-2,1));
        subj.addTextChangedListener(new TextWatcher(){
            public void afterTextChanged(Editable e){attSubject=e.toString().trim();}
            public void beforeTextChanged(CharSequence s,int a,int b,int cc){}
            public void onTextChanged(CharSequence s,int a,int b,int cc){}});
        r2.addView(dateB);r2.addView(subj);c.addView(r2);
        List<String> students=Store.students(this,attClass);
        if(students.isEmpty()){
            c.addView(tv("لا طلاب مسجلون لهذا الفصل بعد. أضف أسماءهم مرة واحدة وستبقى محفوظة.",13,C_MUTED,false));
        }else{
            final TextView attSummary=tv("",13,C_MUTED,true);
            Runnable refreshAttSummary=()->{
                int present=0,absent=0,late=0,notRec=0;
                for(String n:students){int m=attMarks.getOrDefault(n,-1);
                    if(m==1)absent++;else if(m==2)late++;else if(m==0)present++;else notRec++;}
                attSummary.setText(tr("سُجّل ")+(present+absent+late)+tr(" من ")+students.size()
                    +"  •  "+tr("✓ حاضر ")+present+"  •  "+tr("× غائب ")+absent
                    +"  •  "+tr("⏰ متأخر ")+late+"  •  "+tr("— غير مسجل ")+notRec);
            };
            refreshAttSummary.run();
            c.addView(attSummary);
            for(String n:students){
                int m=attMarks.getOrDefault(n,-1);
                LinearLayout row=rowL();row.setPadding(dp(6),dp(4),dp(6),dp(4));
                row.addView(tvRaw(n,16,C_TEXT,false),new LinearLayout.LayoutParams(0,-2,1));
                Button b=new Button(this);b.setAllCaps(false);b.setTextSize(14);b.setTypeface(null,Typeface.BOLD);
                b.setTextColor(Color.WHITE);
                b.setLayoutParams(new LinearLayout.LayoutParams(dp(110),dp(44)));
                styleOldAttButton(b,m);
                // تحديث في المكان فقط: لا إعادة بناء للصفحة ولا فقدان لموضع التمرير
                b.setOnClickListener(v->{haptic(v);
                    int cur=attMarks.getOrDefault(n,-1);
                    int nm=cur<0?0:cur==0?1:cur==1?2:-1; // غير مسجل←حاضر←غائب←متأخر←غير مسجل
                    if(nm<0)attMarks.remove(n);else attMarks.put(n,nm);
                    styleOldAttButton(b,nm);refreshAttSummary.run();});
                row.addView(b);c.addView(row);
            }
        }
        LinearLayout br=rowL();
        Button manage=ghostBtn("👥 أسماء الطلاب",BLUE);
        Button save=primaryBtn("حفظ الحضور",GREEN);
        manage.setOnClickListener(v->studentListDialog(attClass));
        save.setOnClickListener(v->saveAttendance());
        br.addView(manage);br.addView(save);c.addView(br);
        Button rep=ghostBtn("📋 تقرير الأسبوع (غياب وتأخر)",PURPLE);
        rep.setLayoutParams(fullW(46));
        rep.setOnClickListener(v->attendanceReport());
        c.addView(rep);
        wrap.addView(c);return wrap;
    }
    void studentListDialog(String cls){
        if(cls==null||cls.isEmpty()||cls.equals("—")){
            Toast.makeText(this,tr("أضف حصة بفصل أولًا أو اختر فصلًا"),Toast.LENGTH_LONG).show();return;}
        LinearLayout form=col();form.setLayoutDirection(dir());form.setPadding(dp(20),dp(10),dp(20),dp(10));
        form.addView(tv("اكتب أسماء طلاب الفصل "+cls+" — اسم في كل سطر (يمكن لصق قائمة جاهزة):",14,C_MUTED,false));
        EditText names=input("اسم الطالب في كل سطر");
        names.setSingleLine(false);names.setMinLines(8);names.setGravity(Gravity.TOP|Gravity.START);
        StringBuilder sb=new StringBuilder();
        for(String n:Store.students(this,cls))sb.append(n).append("\n");
        names.setText(sb.toString());form.addView(names);
        ScrollView sv=new ScrollView(this);sv.addView(form);
        dlgBuilder().setTitle(tr("👥 طلاب الفصل "+cls)).setView(sv)
            .setPositiveButton(tr("حفظ الأسماء"),(d,w)->{
                List<String> out=new ArrayList<>();
                for(String line:names.getText().toString().split("\n")){
                    String n=line.trim().replaceAll("^\\d+[.)\\-\\s]+","");
                    if(!n.isEmpty()&&!out.contains(n))out.add(n);
                }
                List<String> removed=new ArrayList<>();
                for(String old:Store.students(this,cls))if(!out.contains(old))removed.add(old);
                Runnable save=()->{Store.saveStudents(this,cls,out);showTabInPlace();
                    Toast.makeText(this,tr("حُفظ "+out.size()+" طالبًا"),Toast.LENGTH_SHORT).show();};
                if(removed.isEmpty())save.run();
                else confirmDelete("تأكيد حذف أسماء طلاب",
                    "سيُحذف "+removed.size()+" اسمًا من فصل "+cls+": "+String.join("، ",removed)+"\nهل تتابع الحفظ؟",save);})
            .setNegativeButton(tr("إلغاء"),null).show();
    }
    void saveAttendance(){
        List<String> students=Store.students(this,attClass);
        if(students.isEmpty()){Toast.makeText(this,tr("أضف أسماء الطلاب أولًا"),Toast.LENGTH_LONG).show();return;}
        try{
            org.json.JSONArray a=Store.jsonArray(this,"attendance");
            org.json.JSONObject rec=null;
            for(int i=0;i<a.length();i++){org.json.JSONObject o=a.optJSONObject(i);
                if(o!=null&&o.optString("date").equals(attDate)&&o.optString("class").equals(attClass)
                   &&o.optString("subject").equals(attSubject)){rec=o;break;}}
            if(rec==null){rec=new org.json.JSONObject();rec.put("id",System.currentTimeMillis());a.put(rec);}
            rec.put("date",attDate);rec.put("class",attClass);rec.put("subject",attSubject);
            rec.put("teacher",Store.myTeacher(this));
            org.json.JSONObject m=new org.json.JSONObject();
            for(String n:students)if(attMarks.containsKey(n))m.put(n,attMarks.get(n)); // غير المسجل لا يُحفظ حاضرًا
            rec.put("marks",m);
            Store.putJsonArray(this,"attendance",a);
            Toast.makeText(this,tr("تم حفظ حضور "+attClass+" بتاريخ "+attDate+" ✅"),Toast.LENGTH_LONG).show();
        }catch(Exception e){Toast.makeText(this,tr("تعذّر حفظ الحضور"),Toast.LENGTH_LONG).show();}
    }
    void attendanceReport(){
        Calendar cal=Calendar.getInstance();cal.add(Calendar.DAY_OF_YEAR,-6);
        String from=new java.text.SimpleDateFormat("yyyy-MM-dd",Locale.US).format(cal.getTime());
        Map<String,int[]> agg=new TreeMap<>();int records=0;
        org.json.JSONArray a=Store.jsonArray(this,"attendance");
        for(int i=0;i<a.length();i++){org.json.JSONObject o=a.optJSONObject(i);if(o==null)continue;
            if(!o.optString("class").equals(attClass)||o.optString("date").compareTo(from)<0)continue;
            records++;
            org.json.JSONObject m=o.optJSONObject("marks");if(m==null)continue;
            java.util.Iterator<String> it=m.keys();
            while(it.hasNext()){String n=it.next();int v=m.optInt(n,0);
                int[] x=agg.computeIfAbsent(n,k->new int[2]);
                if(v==1)x[0]++;else if(v==2)x[1]++;}}
        StringBuilder sb=new StringBuilder();
        sb.append(tr("تقرير حضور الفصل ")).append(attClass).append(" — ")
          .append(tr("آخر 7 أيام")).append(" (").append(records).append(tr(" تسجيل")).append(")\n");
        if(agg.isEmpty())sb.append(tr("لا تسجيلات حضور هذا الأسبوع."));
        for(Map.Entry<String,int[]> e:agg.entrySet())
            if(e.getValue()[0]+e.getValue()[1]>0)
                sb.append("• ").append(e.getKey()).append(": ")
                  .append(tr("غياب ")).append(e.getValue()[0]).append(tr("، تأخر ")).append(e.getValue()[1]).append("\n");
        if(sb.toString().endsWith(")\n"))sb.append(tr("لا غياب ولا تأخر هذا الأسبوع 🎉"));
        final String text=sb.toString();
        dlgBuilder().setTitle(tr("📋 تقرير الأسبوع"))
            .setMessage(text)
            .setPositiveButton(tr("مشاركة"),(d,w)->{
                Intent i=new Intent(Intent.ACTION_SEND);i.setType("text/plain");
                i.putExtra(Intent.EXTRA_TEXT,text);
                startActivity(Intent.createChooser(i,tr("مشاركة تقرير الحضور")));})
            .setNeutralButton(tr("📄 PDF (A4)"),(d,w)->{
                List<String[]> lines=new ArrayList<>();
                String[] parts=text.split("\n");
                for(int i=0;i<parts.length;i++)
                    lines.add(new String[]{parts[i],i==0?"2":"0"});
                exportLinesPdfA4(lines,tr("تقرير حضور الفصل ")+attClass,
                    "attendance-week-"+attClass+"-"+todayStr(),"مشاركة تقرير الحضور PDF");})
            .setNegativeButton(tr("إغلاق"),null).show();
    }

    // ===== 2) درجات واختبارات =====
    LinearLayout gradesSection(){
        LinearLayout wrap=col();wrap.addView(sectionTitle("📝 الدرجات والاختبارات"));
        List<String> cls=classesList();
        if(gradeClass.isEmpty()&&!cls.isEmpty())gradeClass=cls.get(0);
        LinearLayout c=card();
        LinearLayout r=rowL();
        r.addView(tv("الفصل",15,C_TEXT,true),new LinearLayout.LayoutParams(0,-2,1));
        r.addView(classSpinner(gradeClass,v->{gradeClass=v;showTabInPlace();}));
        c.addView(r);
        org.json.JSONArray a=Store.jsonArray(this,"grades");
        int shown=0;
        for(int i=a.length()-1;i>=0&&shown<8;i--){
            org.json.JSONObject o=a.optJSONObject(i);if(o==null)continue;
            if(!o.optString("class").equals(gradeClass))continue;
            shown++;
            org.json.JSONObject sc=o.optJSONObject("scores");
            double sum=0;int n=0;
            if(sc!=null){java.util.Iterator<String> it=sc.keys();
                while(it.hasNext()){sum+=sc.optDouble(it.next(),0);n++;}}
            double max=o.optDouble("max",10);
            String avg=n==0?"—":String.format(Locale.US,"%.1f",sum/n);
            String pct=(n==0||max<=0)?"":String.format(Locale.US," (%.0f%%)",100*sum/n/max);
            LinearLayout row=rowL();
            LinearLayout texts=col();
            texts.addView(tvRaw(o.optString("title")+" — "+subjectName(o.optString("subject")),16,C_TEXT,true));
            texts.addView(tv(o.optString("date")+"  •  "+n+" طالب  •  المتوسط "+avg+" من "+max+pct,13,C_MUTED,false));
            row.addView(texts,new LinearLayout.LayoutParams(0,-2,1));
            Button del=ghostBtn("حذف",RED);del.setLayoutParams(new LinearLayout.LayoutParams(dp(80),dp(42)));
            final long id=o.optLong("id");
            del.setOnClickListener(v->confirmDelete("حذف الاختبار",
                "هل تريد حذف اختبار «"+o.optString("title")+"» ودرجاته؟",()->{
                org.json.JSONArray all=Store.jsonArray(this,"grades");
                org.json.JSONArray keep=new org.json.JSONArray();
                for(int k=0;k<all.length();k++){org.json.JSONObject x=all.optJSONObject(k);
                    if(x!=null&&x.optLong("id")!=id)keep.put(x);}
                Store.putJsonArray(this,"grades",keep);showTabInPlace();}));
            row.addView(del);c.addView(row);
        }
        if(shown==0)c.addView(tv("لا اختبارات مسجلة لهذا الفصل بعد.",13,C_MUTED,false));
        LinearLayout br=rowL();
        Button add=primaryBtn("＋ تسجيل اختبار",BLUE);
        Button avgB=ghostBtn("📊 متوسطات الطلاب",PURPLE);
        add.setOnClickListener(v->gradeDialog());
        avgB.setOnClickListener(v->gradeAverages());
        br.addView(add);br.addView(avgB);c.addView(br);
        wrap.addView(c);return wrap;
    }
    void gradeDialog(){
        List<String> students=Store.students(this,gradeClass);
        if(students.isEmpty()){
            dlgBuilder().setTitle(tr("📝 الدرجات"))
                .setMessage(tr("أضف أسماء طلاب الفصل أولًا من قسم الحضور."))
                .setPositiveButton(tr("إضافة الأسماء"),(d,w)->studentListDialog(gradeClass))
                .setNegativeButton(tr("إلغاء"),null).show();
            return;
        }
        LinearLayout form=col();form.setLayoutDirection(dir());form.setPadding(dp(20),dp(10),dp(20),dp(10));
        EditText title=field(form,"اسم الاختبار (مثال: اختبار قصير 1)","");
        EditText subject=field(form,"المادة","");
        EditText maxF=field(form,"الدرجة الكاملة (مثال: 10)","10");
        maxF.setInputType(InputType.TYPE_CLASS_NUMBER|InputType.TYPE_NUMBER_FLAG_DECIMAL);
        Map<String,EditText> inputs=new LinkedHashMap<>();
        for(String n:students){
            LinearLayout row=rowL();
            row.addView(tvRaw(n,15,C_TEXT,false),new LinearLayout.LayoutParams(0,-2,1));
            EditText sc=input("الدرجة");
            sc.setInputType(InputType.TYPE_CLASS_NUMBER|InputType.TYPE_NUMBER_FLAG_DECIMAL);
            sc.setLayoutParams(new LinearLayout.LayoutParams(dp(110),-2));
            row.addView(sc);form.addView(row);inputs.put(n,sc);
        }
        ScrollView sv=new ScrollView(this);sv.addView(form);
        dlgBuilder().setTitle(tr("📝 تسجيل اختبار — "+gradeClass)).setView(sv)
            .setPositiveButton(tr("حفظ الدرجات"),(d,w)->{
                String t=title.getText().toString().trim();
                double max=10;try{max=Double.parseDouble(maxF.getText().toString().trim());}catch(Exception ignored){}
                if(t.isEmpty()||max<=0){Toast.makeText(this,tr("اكتب اسم الاختبار ودرجة كاملة صحيحة"),Toast.LENGTH_LONG).show();return;}
                try{
                    org.json.JSONObject o=new org.json.JSONObject();
                    o.put("id",System.currentTimeMillis());o.put("date",todayStr());
                    o.put("class",gradeClass);o.put("title",t);
                    o.put("subject",subject.getText().toString().trim());o.put("max",max);
                    org.json.JSONObject sc=new org.json.JSONObject();int n=0;
                    for(Map.Entry<String,EditText> e:inputs.entrySet()){
                        String v=e.getValue().getText().toString().trim();
                        if(v.isEmpty())continue;
                        try{sc.put(e.getKey(),Double.parseDouble(v));n++;}catch(Exception ignored){}
                    }
                    if(n==0){Toast.makeText(this,tr("أدخل درجة واحدة على الأقل"),Toast.LENGTH_LONG).show();return;}
                    o.put("scores",sc);
                    org.json.JSONArray a=Store.jsonArray(this,"grades");a.put(o);
                    Store.putJsonArray(this,"grades",a);
                    showTabInPlace();
                    Toast.makeText(this,tr("حُفظت درجات "+n+" طالبًا ✅"),Toast.LENGTH_LONG).show();
                }catch(Exception e){Toast.makeText(this,tr("تعذّر حفظ الدرجات"),Toast.LENGTH_LONG).show();}
            })
            .setNegativeButton(tr("إلغاء"),null).show();
    }
    void gradeAverages(){
        Map<String,double[]> agg=new TreeMap<>();
        org.json.JSONArray a=Store.jsonArray(this,"grades");
        for(int i=0;i<a.length();i++){org.json.JSONObject o=a.optJSONObject(i);if(o==null)continue;
            if(!o.optString("class").equals(gradeClass))continue;
            double max=o.optDouble("max",10);if(max<=0)continue;
            org.json.JSONObject sc=o.optJSONObject("scores");if(sc==null)continue;
            java.util.Iterator<String> it=sc.keys();
            while(it.hasNext()){String n=it.next();
                double[] x=agg.computeIfAbsent(n,k->new double[2]);
                x[0]+=100*sc.optDouble(n,0)/max;x[1]++;}}
        StringBuilder sb=new StringBuilder();
        sb.append(tr("متوسطات طلاب الفصل ")).append(gradeClass).append("\n");
        if(agg.isEmpty())sb.append(tr("لا درجات مسجلة بعد."));
        List<Map.Entry<String,double[]>> list=new ArrayList<>(agg.entrySet());
        Collections.sort(list,(x,y)->Double.compare(y.getValue()[0]/y.getValue()[1],x.getValue()[0]/x.getValue()[1]));
        for(Map.Entry<String,double[]> e:list)
            sb.append("• ").append(e.getKey()).append(": ")
              .append(String.format(Locale.US,"%.1f%%",e.getValue()[0]/e.getValue()[1]))
              .append(" (").append((int)e.getValue()[1]).append(tr(" اختبار")).append(")\n");
        final String text=sb.toString();
        dlgBuilder().setTitle(tr("📊 متوسطات الطلاب")).setMessage(text)
            .setPositiveButton(tr("مشاركة"),(d,w)->{
                Intent i=new Intent(Intent.ACTION_SEND);i.setType("text/plain");
                i.putExtra(Intent.EXTRA_TEXT,text);
                startActivity(Intent.createChooser(i,tr("مشاركة المتوسطات")));})
            .setNegativeButton(tr("إغلاق"),null).show();
    }


    // ===== مزامنة أحداث العطل/الإجازات مع إجازات الإعدادات (تتفعّل في حضور وغياب الطلاب) =====
    static boolean isHolidayKind(String k){return "إجازة".equals(k)||"عطلة مطولة".equals(k)||"إجازة قومية".equals(k);}
    /** حدث عطلة/إجازة ← قائمة العطل والإجازات في الإعدادات (نفس المعرّف، بلا تكرار) */
    void syncEventToHoliday(org.json.JSONObject o){
        if(!isHolidayKind(o.optString("kind")))return;
        String start=o.optString("date"),end=o.optString("endDate",start);
        if(end.compareTo(start)<0)end=start;
        java.util.List<Store.Holiday> l=Store.holidays(this);
        for(Store.Holiday h:l){
            if(h.id==o.optLong("id")){h.name=o.optString("title");h.start=start;h.end=end;h.kind=o.optString("kind");
                if(!o.optString("calSource").isEmpty())h.source=o.optString("calSource");
                Store.saveHolidays(this,l);return;}
            if(h.name.equals(o.optString("title"))&&h.start.equals(start)&&h.end.equals(end))return;}
        Store.Holiday h=new Store.Holiday();h.id=o.optLong("id");h.name=o.optString("title");
        h.start=start;h.end=end;h.kind=o.optString("kind");h.source=o.optString("calSource");l.add(h);Store.saveHolidays(this,l);
    }
    /** إجازة من الإعدادات ← حدث في التقويم المدرسي (نفس المعرّف، بلا تكرار) */
    void syncHolidayToEvent(Store.Holiday h){
        org.json.JSONArray a=Store.jsonArray(this,"events");
        for(int i=0;i<a.length();i++){org.json.JSONObject o=a.optJSONObject(i);if(o==null)continue;
            if(o.optLong("id")==h.id){try{o.put("kind",h.kind);o.put("title",h.name);o.put("date",h.start);o.put("endDate",h.end);
                if(h.source!=null&&h.source.contains(":"))o.put("calSource",h.source);}catch(Exception ignored){}
                Store.putJsonArray(this,"events",a);return;}
            if(isHolidayKind(o.optString("kind"))&&o.optString("title").equals(h.name)
                &&o.optString("date").equals(h.start)&&o.optString("endDate",o.optString("date")).equals(h.end))return;}
        try{org.json.JSONObject o=new org.json.JSONObject();
            o.put("id",h.id);o.put("kind",h.kind);o.put("title",h.name);o.put("notes","");
            o.put("date",h.start);o.put("endDate",h.end);o.put("remindDays",1);
            if(h.source!=null&&h.source.contains(":"))o.put("calSource",h.source);
            a.put(o);Store.putJsonArray(this,"events",a);}catch(Exception ignored){}
    }
    void removeLinkedHoliday(org.json.JSONObject o){
        String start=o.optString("date"),end=o.optString("endDate",start);
        java.util.List<Store.Holiday> l=Store.holidays(this);
        l.removeIf(h->h.id==o.optLong("id")||(h.name.equals(o.optString("title"))&&h.start.equals(start)&&h.end.equals(end)));
        Store.saveHolidays(this,l);
    }
    void removeLinkedEvent(Store.Holiday h){
        org.json.JSONArray keep=new org.json.JSONArray();org.json.JSONArray a=Store.jsonArray(this,"events");
        for(int i=0;i<a.length();i++){org.json.JSONObject o=a.optJSONObject(i);if(o==null)continue;
            if(o.optLong("id")==h.id)continue;
            if(isHolidayKind(o.optString("kind"))&&o.optString("title").equals(h.name)
                &&o.optString("date").equals(h.start)&&o.optString("endDate",o.optString("date")).equals(h.end))continue;
            keep.put(o);}
        Store.putJsonArray(this,"events",keep);
    }
    /** ترحيل/مزامنة عند الفتح: أحداث الإجازة القديمة تنزل في الإعدادات وتتفعّل في الحضور، والعكس */
    void syncHolidayEvents(){
        if(!Store.academicReady(this))return; // لا إجازات/أحداث محسوبة قبل تحديث التقويم
        org.json.JSONArray a=Store.jsonArray(this,"events");
        for(int i=0;i<a.length();i++){org.json.JSONObject o=a.optJSONObject(i);if(o!=null)syncEventToHoliday(o);}
        for(Store.Holiday h:Store.holidays(this))syncHolidayToEvent(h);
    }
    // ===== 4) تقويم مدرسي =====
    LinearLayout eventsSection(){
        LinearLayout wrap=col();wrap.addView(sectionTitle("🗓️ التقويم المدرسي"));
        LinearLayout c=card();
        org.json.JSONArray a=Store.jsonArray(this,"events");
        List<org.json.JSONObject> all=new ArrayList<>();
        for(int i=0;i<a.length();i++){org.json.JSONObject o=a.optJSONObject(i);if(o!=null)all.add(o);}
        Collections.sort(all,(x,y)->x.optString("date").compareTo(y.optString("date")));
        String today=todayStr();int shown=0;
        for(org.json.JSONObject o:all){
            if(o.optString("date").compareTo(today)<0)continue;
            if(shown++>=10)break;
            LinearLayout row=rowL();
            LinearLayout texts=col();
            texts.addView(tvRaw(tr(o.optString("kind"))+" — "+o.optString("title"),16,C_TEXT,true));
            texts.addView(tv(o.optString("date")+(o.optString("endDate",o.optString("date")).equals(o.optString("date"))?"":" – "+o.optString("endDate"))+(isHolidayKind(o.optString("kind"))?"  •  🏖 "+tr("مفعّلة في الإعدادات وحضور الطلاب"):"")+"  •  "+tr("تنبيه قبل ")+o.optInt("remindDays",1)+tr(" يوم")
                +(o.optString("notes").isEmpty()?"":"  •  "+o.optString("notes")),13,C_MUTED,false));
            row.addView(texts,new LinearLayout.LayoutParams(0,-2,1));
            Button del=ghostBtn("حذف",RED);del.setLayoutParams(new LinearLayout.LayoutParams(dp(80),dp(42)));
            final long id=o.optLong("id");
            del.setOnClickListener(v->confirmDelete("حذف الحدث",
                "هل تريد حذف حدث «"+o.optString("title")+"» ("+o.optString("date")+")؟"+(isHolidayKind(o.optString("kind"))?" ستُحذف أيضًا من العطل والإجازات في الإعدادات ولن تُحتسب إجازة في حضور وغياب الطلاب.":""),()->{
                org.json.JSONArray keep=new org.json.JSONArray();
                org.json.JSONArray cur=Store.jsonArray(this,"events");
                for(int k=0;k<cur.length();k++){org.json.JSONObject x=cur.optJSONObject(k);
                    if(x!=null&&x.optLong("id")!=id)keep.put(x);}
                Store.putJsonArray(this,"events",keep);
                if(!o.optString("calSource").isEmpty()&&o.optString("calSource").contains(":"))
                    AcademicCalendar.suppress(this,o.optString("calSource").substring(o.optString("calSource").indexOf(':')+1));
                if(isHolidayKind(o.optString("kind")))removeLinkedHoliday(o);scheduleAllAsync();showTabInPlace();}));
            row.addView(del);c.addView(row);
        }
        if(shown==0)c.addView(tv("لا فعاليات قادمة. أضف إجازة أو عطلة مطولة أو إجازة قومية أو اختبارًا أو فعالية وسيصلك تنبيه قبلها، والعطل والإجازات تنزل تلقائيًا في إعدادات البرنامج وتتفعّل في حضور وغياب الطلاب.",13,C_MUTED,false));
        Button add=primaryBtn("＋ إضافة حدث (إجازة / عطلة مطولة / إجازة قومية / اختبار / فعالية)",TEAL);
        add.setLayoutParams(fullW(52));
        add.setOnClickListener(v->eventDialog());
        c.addView(add);
        wrap.addView(c);return wrap;
    }
    void eventDialog(){
        LinearLayout form=col();form.setLayoutDirection(dir());form.setPadding(dp(20),dp(10),dp(20),dp(10));
        Spinner kind=newSpinner();
        String[] kinds={"إجازة","عطلة مطولة","إجازة قومية","اختبار","فعالية"};
        kind.setAdapter(spinnerAdapter(Lang.trAll(kinds)));
        form.addView(tv("نوع الحدث",14,C_MUTED,true));form.addView(kind);
        EditText title=field(form,"عنوان الحدث","");
        EditText notes=field(form,"ملاحظات (اختياري)","");
        Calendar cal=Calendar.getInstance();
        int[] ymd={cal.get(Calendar.YEAR),cal.get(Calendar.MONTH),cal.get(Calendar.DAY_OF_MONTH)};
        int[] ymdEnd={ymd[0],ymd[1],ymd[2]};
        Button dateB=ghostBtn("",TEAL);dateB.setLayoutParams(fullW(48));
        Button dateEndB=ghostBtn("",ORANGE);dateEndB.setLayoutParams(fullW(48));
        Runnable upd=()->{dateB.setText(tr("من تاريخ: ")+String.format(Locale.US,"%04d-%02d-%02d",ymd[0],ymd[1]+1,ymd[2]));
            dateEndB.setText(tr("إلى تاريخ (نهاية العطلة/الإجازة): ")+String.format(Locale.US,"%04d-%02d-%02d",ymdEnd[0],ymdEnd[1]+1,ymdEnd[2]));};
        upd.run();form.addView(dateB);form.addView(dateEndB);
        form.addView(tv("العطلة المطولة والإجازة القومية والإجازة تنزل تلقائيًا في «العطل والإجازات» بإعدادات البرنامج وتتفعّل في حضور وغياب الطلاب (أيامها لا تُحتسب حضورًا أو غيابًا).",12,C_MUTED,false));
        dateB.setOnClickListener(v->new DatePickerDialog(this,dialogTheme(),(dp2,y,m,d)->{ymd[0]=y;ymd[1]=m;ymd[2]=d;
            if(String.format(Locale.US,"%04d-%02d-%02d",ymdEnd[0],ymdEnd[1]+1,ymdEnd[2])
                .compareTo(String.format(Locale.US,"%04d-%02d-%02d",y,m+1,d))<0){ymdEnd[0]=y;ymdEnd[1]=m;ymdEnd[2]=d;}
            upd.run();},ymd[0],ymd[1],ymd[2]).show());
        dateEndB.setOnClickListener(v->new DatePickerDialog(this,dialogTheme(),(dp2,y,m,d)->{ymdEnd[0]=y;ymdEnd[1]=m;ymdEnd[2]=d;upd.run();},ymdEnd[0],ymdEnd[1],ymdEnd[2]).show());
        Spinner remind=newSpinner();
        String[] ropts={"تنبيه في نفس اليوم","تنبيه قبل يوم","تنبيه قبل 3 أيام","تنبيه قبل أسبوع"};
        int[] rvals={0,1,3,7};
        remind.setAdapter(spinnerAdapter(Lang.trAll(ropts)));
        remind.setSelection(1);
        form.addView(tv("التنبيه",14,C_MUTED,true));form.addView(remind);
        ScrollView sv=new ScrollView(this);sv.addView(form);
        dlgBuilder().setTitle(tr("🗓️ حدث في التقويم المدرسي")).setView(sv)
            .setPositiveButton(tr("حفظ وضبط التنبيه"),(d,w)->{
                String t=title.getText().toString().trim();
                if(t.isEmpty()){Toast.makeText(this,tr("اكتب عنوان الحدث"),Toast.LENGTH_LONG).show();return;}
                try{
                    org.json.JSONObject o=new org.json.JSONObject();
                    o.put("id",System.currentTimeMillis());
                    o.put("kind",kinds[kind.getSelectedItemPosition()]);o.put("title",t);
                    o.put("notes",notes.getText().toString().trim());
                    String evStart=String.format(Locale.US,"%04d-%02d-%02d",ymd[0],ymd[1]+1,ymd[2]);
                    String evEnd=String.format(Locale.US,"%04d-%02d-%02d",ymdEnd[0],ymdEnd[1]+1,ymdEnd[2]);
                    if(evEnd.compareTo(evStart)<0){Toast.makeText(this,tr("نهاية العطلة/الإجازة قبل بدايتها"),Toast.LENGTH_LONG).show();return;}
                    o.put("date",evStart);o.put("endDate",evEnd);
                    o.put("remindDays",rvals[remind.getSelectedItemPosition()]);
                    org.json.JSONArray a=Store.jsonArray(this,"events");a.put(o);
                    Store.putJsonArray(this,"events",a);syncEventToHoliday(o);scheduleAllAsync();showTabInPlace();
                    Toast.makeText(this,tr(isHolidayKind(o.optString("kind"))
                        ?"تم حفظ الحدث ✅ ونزل في العطل والإجازات بإعدادات البرنامج وتفعّل في حضور وغياب الطلاب"
                        :"تم حفظ الحدث وضبط التنبيه ✅"),Toast.LENGTH_LONG).show();
                }catch(Exception e){Toast.makeText(this,tr("تعذّر حفظ الحدث"),Toast.LENGTH_LONG).show();}
            })
            .setNegativeButton(tr("إلغاء"),null).show();
    }

    // ===== 3) إشراف كامل: إضافة يدوية بأنواعها =====
    void dutyDialog(){dutyDialog(null);}
    void dutyDialog(Store.Duty orig){
        LinearLayout form=col();form.setLayoutDirection(dir());form.setPadding(dp(20),dp(10),dp(20),dp(10));
        Spinner type=newSpinner();
        String[] types={"بوابة","فسحة","ممرات"};
        type.setAdapter(spinnerAdapter(Lang.trAll(types)));
        if(orig!=null)for(int i=0;i<types.length;i++)if(types[i].equals(orig.type))type.setSelection(i);
        form.addView(tv("نوع الإشراف",14,C_MUTED,true));form.addView(type);
        AutoCompleteTextView teacher=autoField(form,"اسم المشرف","اختر من القائمة أو اكتب اسمًا",
            orig!=null?orig.teacher:Store.myTeacher(this),teachersList());
        Calendar cal=orig!=null?Store.parseDate(orig.date):null;
        if(cal==null)cal=Calendar.getInstance();
        int[] ymd={cal.get(Calendar.YEAR),cal.get(Calendar.MONTH),cal.get(Calendar.DAY_OF_MONTH)};
        int[] times=orig!=null?new int[]{orig.start,orig.end}:new int[]{375,420};
        Button dateB=ghostBtn("",ORANGE);dateB.setLayoutParams(fullW(48));
        Runnable updD=()->dateB.setText(tr("التاريخ: ")+String.format(Locale.US,"%04d-%02d-%02d",ymd[0],ymd[1]+1,ymd[2]));
        updD.run();form.addView(dateB);
        dateB.setOnClickListener(v->new DatePickerDialog(this,dialogTheme(),(dp2,y,m,d)->{ymd[0]=y;ymd[1]=m;ymd[2]=d;updD.run();},ymd[0],ymd[1],ymd[2]).show());
        LinearLayout timeRow=rowL();
        Button startB=ghostBtn("",NAVY),endB=ghostBtn("",TEAL);
        Runnable upd=()->{startB.setText(tr("البداية: "+Store.fmt(times[0])));endB.setText(tr("النهاية: "+Store.fmt(times[1])));};
        upd.run();timeRow.addView(startB);timeRow.addView(endB);form.addView(timeRow);
        startB.setOnClickListener(v->new TimePickerDialog(this,dialogTheme(),(tp,h,m)->{times[0]=h*60+m;upd.run();},times[0]/60,times[0]%60,false).show());
        endB.setOnClickListener(v->new TimePickerDialog(this,dialogTheme(),(tp,h,m)->{times[1]=h*60+m;upd.run();},times[1]/60,times[1]%60,false).show());
        EditText notes=field(form,"ملاحظات (اختياري)",orig!=null?orig.notes:"");
        ScrollView sv=new ScrollView(this);sv.addView(form);
        dlgBuilder().setTitle(tr(orig==null?"🛡️ إضافة مهمة إشراف":"✏ تعديل مهمة الإشراف")).setView(sv)
            .setPositiveButton(tr("حفظ وضبط التنبيه"),(d,w)->{
                String t=teacher.getText().toString().trim();
                if(t.isEmpty()||times[1]<=times[0]){
                    Toast.makeText(this,tr("اكتب اسم المشرف ووقتًا صحيحًا"),Toast.LENGTH_LONG).show();return;}
                Store.Duty duty=new Store.Duty();
                duty.id=orig!=null?orig.id:System.currentTimeMillis();duty.teacher=t;
                duty.type=types[type.getSelectedItemPosition()];
                duty.date=String.format(Locale.US,"%04d-%02d-%02d",ymd[0],ymd[1]+1,ymd[2]);
                duty.start=times[0];duty.end=times[1];duty.notes=notes.getText().toString().trim();
                Calendar dc=Calendar.getInstance();dc.set(ymd[0],ymd[1],ymd[2]);
                duty.dayName=new java.text.SimpleDateFormat("EEEE",Locale.US).format(dc.getTime());
                List<Store.Duty> all=Store.loadDuties(this);
                if(orig!=null)all.removeIf(x->x.id==orig.id);
                all.add(duty);
                Store.saveDuties(this,all);scheduleAllAsync();
                String td=todayStr();
                dutyFilter=duty.date.equals(td)?0:duty.date.compareTo(td)>0?1:2;
                refresh();
                Toast.makeText(this,tr(orig==null?"تم حفظ مهمة الإشراف وضبط التنبيه ✅":"تم تعديل مهمة الإشراف وضبط التنبيه ✅"),Toast.LENGTH_LONG).show();
            })
            .setNegativeButton(tr("إلغاء"),null).show();
    }

    // ===== تبويب الطلاب: حضور ✓/× + مشاركات + واجب + درجات =====
    String stuClass="", stuDate="", stuSubject="", stuFocus="", stuSearch="";
    boolean stuAbsentOnly=false; int stuSort=0;
    int stuSection=0, stuWeek=0, stuAttWeek=0, stuAttDay=-1, stuTerm=1, stuMidterm=1;
    boolean stuTermInit=false;
    /** أسابيع فصل دراسي واحد فقط (ترقيم عام)، لتقارير منفصلة لكل فصل */
    List<Integer> termWeeks(int term){List<Integer> out=new ArrayList<>();
        for(Store.WeekInfo w:Store.weeks(this))if(w.term==term)out.add(w.num);return out;}
    boolean dateInTerm(String date,int term){
        return date.compareTo(Store.termStart(this,term))>=0&&date.compareTo(Store.termEnd(this,term))<=0;}
    void clampWeeksToTerm(){
        List<Integer> tw=termWeeks(stuTerm);if(tw.isEmpty())return;
        Store.WeekInfo cur=Store.currentWeek(this);
        int def=(cur!=null&&cur.term==stuTerm)?cur.num:tw.get(0);
        if(!tw.contains(stuAttWeek))stuAttWeek=def;
        if(!tw.contains(stuWeek))stuWeek=def;
        stuDate=Store.weekDayDate(this,stuAttWeek,Math.max(0,stuAttDay));}
    // ===== التقويم السنوي الميلادي: ٢٨ أسبوعًا × (الأحد–الخميس) من بداية العام الدراسي =====
    String shortDate(String iso){ // yyyy-MM-dd -> d/M/yyyy
        Calendar c=Store.parseDate(iso);if(c==null)return iso;
        return c.get(Calendar.DAY_OF_MONTH)+"/"+(c.get(Calendar.MONTH)+1)+"/"+c.get(Calendar.YEAR);}
    String termLabel(int term){return tr(term==1?"الفصل الدراسي الأول":"الفصل الدراسي الثاني");}
    String weekRangeText(int week){
        Store.WeekInfo wi=Store.weekInfo(this,week);
        return termLabel(wi.term)+" • "+tr("الأسبوع ")+wi.termWeek+" ("+tr("أسبوع الدراسة ")+week+"): "
            +Lang.day(0)+" "+shortDate(Store.weekDayDate(this,week,0))
            +" – "+Lang.day(4)+" "+shortDate(Store.weekDayDate(this,week,4))
            +(wi.partialHoliday()?"  •  🏖 "+tr("فيه أيام إجازة"):"");}
    String weekSpinnerLabel(int week){
        Store.WeekInfo wi=Store.weekInfo(this,week);
        return termLabel(wi.term)+" — "+tr("الأسبوع ")+wi.termWeek+" ("+shortDate(Store.weekDayDate(this,week,0))
            +" – "+shortDate(Store.weekDayDate(this,week,4))+")"
            +(wi.partialHoliday()?" 🏖":"");}
    /** محدّد أسبوع واضح: الفصل ورقم الأسبوع وتواريخه، السابق/التالي، اختيار من قائمة، وقفزة للأسبوع الحالي */
    void setStuWeek(boolean attendance,int week){
        if(attendance){if(week==stuAttWeek)return;stuAttWeek=week;Store.setAttWeek(this,week);
            stuDate=Store.weekDayDate(this,week,Math.max(0,stuAttDay));}
        else{if(week==stuWeek)return;stuWeek=week;}
        stuUndoStack.clear();showTabInPlace();}
    void weekPickDialog(boolean attendance){
        final List<Integer> nums=termWeeks(stuTerm);
        int sel=attendance?stuAttWeek:stuWeek;
        Store.WeekInfo cur=Store.currentWeek(this);
        String[] items=new String[nums.size()];
        for(int i=0;i<nums.size();i++){int w=nums.get(i);
            items[i]=(w==sel?"✓ ":"")+weekSpinnerLabel(w)
                +(cur!=null&&cur.num==w?"  ● "+tr("الأسبوع الحالي"):"");}
        dlgBuilder()
            .setTitle(tr(attendance?"📅 اختر أسبوع الحضور والغياب":"📅 اختر أسبوع انضباط الصف")
                +" — "+termLabel(stuTerm))
            .setSingleChoiceItems(items,Math.max(0,nums.indexOf(sel)),
                (d,pos)->{d.dismiss();setStuWeek(attendance,nums.get(pos));})
            .setNegativeButton(tr("إلغاء"),null).show();}
    LinearLayout weekSelector(boolean attendance,int color){
        int week=attendance?stuAttWeek:stuWeek;
        final List<Integer> nums=termWeeks(stuTerm);
        int idx=Math.max(0,nums.indexOf(week));
        Store.WeekInfo wi=Store.weekInfo(this,week);
        Store.WeekInfo cur=Store.currentWeek(this);
        boolean isCur=cur!=null&&cur.num==week;
        LinearLayout box=col();
        box.setBackground(roundStroke(dark?Color.rgb(16,32,44):Color.rgb(236,253,245),18,color));
        box.setPadding(dp(14),dp(12),dp(14),dp(12));
        LinearLayout.LayoutParams bp=new LinearLayout.LayoutParams(-1,-2);
        bp.setMargins(dp(2),dp(8),dp(2),dp(8));box.setLayoutParams(bp);
        LinearLayout title=rowL();
        TextView tt=tv(attendance?"📅 أسبوع الحضور والغياب":"📅 أسبوع انضباط الصف",15,color,true);
        tt.setSingleLine(false);
        title.addView(tt,new LinearLayout.LayoutParams(0,-2,1));
        TextView badge=tvRaw(isCur?tr("● الأسبوع الحالي")
            :tr("الأسبوع ")+wi.termWeek+"/"+nums.size(),13,isCur?GREEN:C_MUTED,true);
        badge.setSingleLine(false);badge.setGravity(Gravity.END);
        title.addView(badge);box.addView(title);
        TextView big=tvRaw(tr("الأسبوع ")+wi.termWeek+"  •  "+termLabel(wi.term),21,C_TEXT,true);
        big.setSingleLine(false);box.addView(big);
        TextView dates=tvRaw(Lang.day(0)+" "+shortDate(Store.weekDayDate(this,week,0))
            +"  –  "+Lang.day(4)+" "+shortDate(Store.weekDayDate(this,week,4))
            +"   •   "+tr("أسبوع الدراسة ")+week+"/"+Store.totalWeeks(this),14,C_MUTED,false);
        dates.setSingleLine(false);box.addView(dates);
        if(wi.partialHoliday()){
            TextView hol=tvRaw("🏖 "+tr("فيه أيام إجازة هذا الأسبوع"),13,accentText(ORANGE),true);
            hol.setSingleLine(false);box.addView(hol);}
        box.addView(statBar(tr("موضع الأسبوع في الفصل"),idx+1,Math.max(1,nums.size()),color,false));
        LinearLayout nav=rowL();
        Button prev=ghostBtn("◀ السابق",color);
        Button pick=primaryBtn("📅 اختيار أسبوع",color);
        Button next=ghostBtn("التالي ▶",color);
        for(Button b:new Button[]{prev,pick,next}){
            b.setSingleLine(false);b.setTextSize(14*fontScale);
            b.setMinHeight(dp(56));
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,dp(56),b==pick?1.35f:1f);
            lp.setMargins(dp(4),dp(6),dp(4),dp(6));b.setLayoutParams(lp);}
        prev.setEnabled(idx>0);prev.setAlpha(idx>0?1f:0.4f);
        next.setEnabled(idx<nums.size()-1);next.setAlpha(idx<nums.size()-1?1f:0.4f);
        prev.setContentDescription(tr("الأسبوع السابق"));
        next.setContentDescription(tr("الأسبوع التالي"));
        prev.setOnClickListener(v->{haptic(v);if(idx>0)setStuWeek(attendance,nums.get(idx-1));});
        next.setOnClickListener(v->{haptic(v);if(idx<nums.size()-1)setStuWeek(attendance,nums.get(idx+1));});
        pick.setOnClickListener(v->{haptic(v);weekPickDialog(attendance);});
        nav.addView(prev);nav.addView(pick);nav.addView(next);box.addView(nav);
        if(cur!=null&&!isCur){
            Button jump=ghostBtn("📍 الذهاب إلى الأسبوع الحالي",GREEN);
            jump.setSingleLine(false);jump.setLayoutParams(fullW(52));
            jump.setOnClickListener(v->{haptic(v);
                if(cur.term!=stuTerm){stuTerm=cur.term;stuMidterm=1;}
                if(attendance){stuAttWeek=cur.num;Store.setAttWeek(MainActivity.this,cur.num);
                    Calendar tc=Store.parseDate(todayStr());
                    stuAttDay=tc==null?0:Math.max(0,Math.min(4,tc.get(Calendar.DAY_OF_WEEK)-1));
                    stuDate=Store.weekDayDate(MainActivity.this,cur.num,stuAttDay);}
                else stuWeek=cur.num;
                stuUndoStack.clear();stuLastOrder.clear();showTabInPlace();});
            box.addView(jump);
        } else if(cur==null){
            TextView note=tv("لا يوجد أسبوع دراسة حالي الآن (إجازة أو بين الفصلين)",13,C_MUTED,false);
            note.setSingleLine(false);box.addView(note);
        }
        return box;
    }
    /** أسبوع سجل حضور من تاريخه الميلادي، أو من رقمه القديم إن لا تاريخ */
    int recordWeek(org.json.JSONObject o){
        String d=o.optString("date","");
        if(Store.parseDate(d)!=null)return Store.weekOfDate(this,d);
        int w=o.optInt("week",1);return Math.max(1,Math.min(Store.totalWeeks(this),w));}
    /** علامات طالب حسب اليوم: مفتاح yyyy-MM-dd -> ٠ حاضر / ١ غائب (الغياب يغلب عند تعدد المواد) */
    java.util.TreeMap<String,Integer> attendanceByDay(String name){return attendanceByDay(name,0);}
    /** term: 0 كل السنة، 1/2 فصل دراسي واحد فقط */
    java.util.TreeMap<String,Integer> attendanceByDay(String name,int term){
        java.util.TreeMap<String,Integer> out=new java.util.TreeMap<>();
        org.json.JSONArray a=Store.jsonArray(this,"studentRecords");
        for(int i=0;i<a.length();i++){org.json.JSONObject o=a.optJSONObject(i);if(o==null)continue;
            if(!o.optString("class").equals(stuClass))continue;
            int mark=attMark(o,name);
            if(mark<0)continue; // غير المسجل لا يُحتسب حاضرًا ولا غائبًا
            String d=o.optString("date","");
            if(Store.parseDate(d)==null)d=Store.weekDayDate(this,recordWeek(o),0);
            if(term!=0&&!dateInTerm(d,term))continue;
            Integer old=out.get(d);
            out.put(d,old!=null&&old==1?1:mark);}
        return out;}
    String absentDatesText(String name){return absentDatesText(name,attendanceByDay(name));}
    String absentDatesText(String name,java.util.TreeMap<String,Integer> byDay){
        StringBuilder sb=new StringBuilder();
        for(java.util.Map.Entry<String,Integer> e:byDay.entrySet()){
            if(e.getValue()!=1||Store.isHoliday(this,e.getKey()))continue;
            Calendar c=Store.parseDate(e.getKey());
            int dow=c==null?0:Math.max(0,Math.min(4,c.get(Calendar.DAY_OF_WEEK)-1));
            if(sb.length()>0)sb.append("، ");
            sb.append(Lang.day(dow)).append(" ").append(shortDate(e.getKey()));}
        return sb.toString();}
    final Map<String,List<String>> stuClassStudentsCache=new HashMap<>();
    final Map<String,String> stuLowerCache=new HashMap<>();
    org.json.JSONObject stuRecCache; String stuRecCacheKey="";
    final Map<String,org.json.JSONObject> examRecCache=new HashMap<>();
    TextView stuSummaryText, stuStickyText; LinearLayout stuBarsBox, stuCardsBox, stuAttStatsBox; Button stuUndoBtn;
    List<String> stuStudentsCache=new ArrayList<>();
    final Map<String,View> stuCards=new HashMap<>();
    final Map<String,Button> stuAttBtns=new HashMap<>(), stuHwBtns=new HashMap<>();
    final Map<String,TextView> stuPartTexts=new HashMap<>(), stuBehTexts=new HashMap<>(),
        stuBehNoteTexts=new HashMap<>(), stuGradeTexts=new HashMap<>();
    final List<String[]> stuUndoStack=new ArrayList<>();
    List<String> stuLastOrder=new ArrayList<>();
    void pushUndo(String label){pushUndo(label,-1);}
    /** which: 0 سجلات الحضور، 1 الأسبوعي، 2 الاختبارات، -1 الكل. لقطة الجزء المتغير فقط تخفف كل ضغطة */
    void pushUndo(String label,int which){
        stuUndoStack.add(new String[]{
            which==-1||which==0?Store.rawString(this,"studentRecords"):null,
            which==-1?Store.rawString(this,"grades"):null,label,
            which==-1||which==1?Store.rawString(this,"weeklyGrades"):null,
            which==-1||which==2?Store.rawString(this,"examGrades"):null});
        while(stuUndoStack.size()>20)stuUndoStack.remove(0);
        if(stuUndoBtn!=null){stuUndoBtn.setEnabled(true);stuUndoBtn.setAlpha(1f);}
    }
    void undoLastStu(){
        if(stuUndoStack.isEmpty()){Toast.makeText(this,tr("لا إجراء للتراجع عنه"),Toast.LENGTH_SHORT).show();return;}
        String[] u=stuUndoStack.remove(stuUndoStack.size()-1);
        if(u[0]!=null)Store.putRawString(this,"studentRecords",u[0]);
        if(u[1]!=null)Store.putRawString(this,"grades",u[1]);
        if(u.length>3&&u[3]!=null)Store.putRawString(this,"weeklyGrades",u[3]);
        if(u.length>4&&u[4]!=null)Store.putRawString(this,"examGrades",u[4]);
        stuRecCache=null;examRecCache.clear();
        refreshAllStuCards();refreshStudentSummary();applyStuFilterSort();scheduleWidgetUpdate();
        if(stuUndoBtn!=null){stuUndoBtn.setEnabled(!stuUndoStack.isEmpty());
            stuUndoBtn.setAlpha(stuUndoStack.isEmpty()?0.45f:1f);}
        Toast.makeText(this,tr("تم التراجع: ")+tr(u[2]),Toast.LENGTH_SHORT).show();
    }
    String recStr(org.json.JSONObject rec,String field,String name){
        if(rec==null)return "";
        org.json.JSONObject m=rec.optJSONObject(field);
        return m==null?"":m.optString(name,"");
    }
    void recPutStr(org.json.JSONObject rec,String field,String name,String v){
        try{org.json.JSONObject m=rec.optJSONObject(field);
            if(m==null){m=new org.json.JSONObject();rec.put(field,m);}
            if(v.isEmpty())m.remove(name);else m.put(name,v);}catch(Exception ignored){}
        saveStudentRecord(rec);scheduleWidgetUpdate();
    }
    /** حضور ثلاثي: ‎-1 غير مسجل / 0 حاضر / 1 غائب.
        سجل قديم بلا علامة triState: الغائب عن marks كان يُحتسب حاضرًا ضمنيًا فيبقى كذلك حفاظًا على التقارير القديمة؛
        أول تعديل عليه يُثبّت الحاضرين صراحةً ثم يصير ثلاثيًا. لا سجل أصلًا = غير مسجل. */
    int attMark(org.json.JSONObject rec,String name){
        if(rec==null)return -1;
        org.json.JSONObject m=rec.optJSONObject("marks");
        if(m==null||!m.has(name))return rec.optInt("triState",0)==1?-1:0;
        int v=m.optInt(name,-1);
        return v==1?1:v==0?0:-1;
    }
    /** كتابة علامة حضور (-1 يمسحها فتصير غير مسجلة) مع تثبيت السجل القديم أول مرة */
    void attPut(org.json.JSONObject rec,String name,int mark){
        try{
            org.json.JSONObject m=rec.optJSONObject("marks");
            if(m==null){m=new org.json.JSONObject();rec.put("marks",m);}
            if(rec.optInt("triState",0)!=1){
                for(String n:Store.students(this,rec.optString("class",stuClass)))
                    if(!m.has(n))m.put(n,0);
                rec.put("triState",1);
            }
            if(mark<0)m.remove(name);else m.put(name,mark);
        }catch(Exception ignored){}
        saveStudentRecord(rec);scheduleWidgetUpdate();
    }
    /** الدورة عند الضغط: غير مسجل ← حاضر ← غائب ← غير مسجل */
    int nextAttMark(int mark){return mark<0?0:mark==0?1:-1;}
    void refreshAllStuCards(){
        org.json.JSONObject rec=studentRecord(false);
        Map<String,double[]> gradeAggMap=gradeAggMap(stuClass);
        for(String name:stuStudentsCache){
            Button att=stuAttBtns.get(name); if(att!=null)styleAttButton(att,attMark(rec,name),name);
            Button hw=stuHwBtns.get(name); if(hw!=null)styleHwButton(hw,recInt(rec,"homework",name,0));
            TextView pc=stuPartTexts.get(name); if(pc!=null)pc.setText(""+recInt(rec,"participation",name,0));
            TextView bh=stuBehTexts.get(name); if(bh!=null)bh.setText(behText(recInt(rec,"behavior",name,0)));
            TextView bn=stuBehNoteTexts.get(name);
            if(bn!=null){String note=recStr(rec,"behaviorNotes",name);
                bn.setText(note.isEmpty()?"":tr("ملاحظة السلوك: ")+note);
                bn.setVisibility(note.isEmpty()?View.GONE:View.VISIBLE);}
            TextView gt=stuGradeTexts.get(name); if(gt!=null)gt.setText(gradeTextFor(name,gradeAggMap.get(name)));
        }
    }
    String behText(int v){return v>0?"+"+v:""+v;}
    void applyStuFilterSort(){
        if(stuCardsBox==null)return;
        org.json.JSONObject rec=studentRecord(false);
        List<String> order=new ArrayList<>(stuStudentsCache);
        if(stuSort==1)Collections.sort(order,String.CASE_INSENSITIVE_ORDER);
        else if(stuSort==2){Map<String,Integer> mk=new HashMap<>();
            for(String n:order)mk.put(n,attMark(rec,n));
            Collections.sort(order,(a,b)->Integer.compare(mk.get(b),mk.get(a)));}
        else if(stuSort==3)Collections.sort(order,(a,b)->
            Integer.compare(recInt(rec,"participation",b,0),recInt(rec,"participation",a,0)));
        else if(stuSort==4)Collections.sort(order,(a,b)->
            Integer.compare(recInt(rec,"behavior",b,0),recInt(rec,"behavior",a,0)));
        boolean sameOrder=order.equals(stuLastOrder);
        if(!sameOrder){stuCardsBox.removeAllViews();stuLastOrder=new ArrayList<>(order);}
        String q=stuSearch.trim().toLowerCase(Locale.ROOT);
        for(String name:order){
            View card=stuCards.get(name); if(card==null)continue;
            String low=stuLowerCache.get(name);
            if(low==null){low=name.toLowerCase(Locale.ROOT);stuLowerCache.put(name,low);}
            boolean show=(q.isEmpty()||low.contains(q))
                &&(!stuAbsentOnly||attMark(rec,name)==1);
            card.setVisibility(show?View.VISIBLE:View.GONE);
            if(!sameOrder)stuCardsBox.addView(card);
        }
    }
    void bulkStu(String field,int value,boolean presentOnly,String label){
        pushUndo(label,0);
        org.json.JSONObject rec=studentRecord(true);
        if(field.equals("marks"))try{rec.put("triState",1);}catch(Exception ignored){}
        for(String name:stuStudentsCache){
            if(presentOnly&&attMark(rec,name)!=0)continue;
            int v=field.equals("participation")?recInt(rec,field,name,0)+value:value;
            try{org.json.JSONObject m=rec.optJSONObject(field);
                if(m==null){m=new org.json.JSONObject();rec.put(field,m);}
                m.put(name,v);}catch(Exception ignored){}
        }
        saveStudentRecord(rec);scheduleWidgetUpdate();
        refreshAllStuCards();refreshStudentSummary();applyStuFilterSort();
        Toast.makeText(this,tr(label)+" ✓",Toast.LENGTH_SHORT).show();
    }
    void behaviorNoteDialog(String name,TextView noteTv){
        LinearLayout form=col();form.setLayoutDirection(dir());form.setPadding(dp(20),dp(10),dp(20),dp(10));
        EditText note=field(form,"ملاحظة السلوك (مثال: تعاون ممتاز / تشويش متكرر)",
            recStr(studentRecord(false),"behaviorNotes",name));
        note.setSingleLine(false);note.setMinLines(3);note.setGravity(Gravity.TOP|Gravity.START);
        dlgBuilder().setTitle(tr("🧭 سلوك — ")+name).setView(form)
            .setPositiveButton(tr("حفظ الملاحظة"),(d,w)->{
                pushUndo("ملاحظة سلوك",0);
                String v=note.getText().toString().trim();
                recPutStr(studentRecord(true),"behaviorNotes",name,v);
                if(noteTv!=null){noteTv.setText(v.isEmpty()?"":tr("ملاحظة السلوك: ")+v);
                    noteTv.setVisibility(v.isEmpty()?View.GONE:View.VISIBLE);}
                Toast.makeText(this,tr("حُفظت ملاحظة السلوك")+" ✓",Toast.LENGTH_SHORT).show();})
            .setNegativeButton(tr("إلغاء"),null).show();
    }
    final Runnable widgetUpdateRun=()->WidgetCommon.updateAll(this);
    void scheduleWidgetUpdate(){ticker.removeCallbacks(widgetUpdateRun);ticker.postDelayed(widgetUpdateRun,700);}
    Map<String,double[]> gradeAggMap(String cls){
        Map<String,double[]> out=new HashMap<>();
        org.json.JSONArray a=Store.jsonArray(this,"grades");
        for(int i=0;i<a.length();i++){org.json.JSONObject o=a.optJSONObject(i);if(o==null)continue;
            if(!o.optString("class").equals(cls))continue;
            org.json.JSONObject sc=o.optJSONObject("scores");if(sc==null)continue;
            double max=o.optDouble("max",10);if(max<=0)continue;
            java.util.Iterator<String> it=sc.keys();
            while(it.hasNext()){String n=it.next();double[] g=out.get(n);
                if(g==null){g=new double[]{-1,0,-1,0};out.put(n,g);}
                double sum=(g[1]==0?0:g[0]*g[1])+100*sc.optDouble(n,0)/max;
                g[1]++;g[0]=sum/g[1];g[2]=sc.optDouble(n,0);g[3]=max;}}
        return out;}
    String gradeTextFor(String name){return gradeTextFor(name,studentGradeAgg(stuClass,name));}
    String gradeTextFor(String name,double[] g){if(g==null)g=new double[]{-1,0,-1,0};
        return g[1]==0?tr("لا درجات اختبار بعد")
            :tr("آخر اختبار ")+trimNum(g[2])+"/"+trimNum(g[3])+tr("  •  المتوسط ")
             +String.format(Locale.US,"%.1f%%",g[0])+" ("+(int)g[1]+tr(" اختبار")+")";}
    /** تحديث ملخص الحضور في مكانه فقط، دون إعادة بناء الصفحة أو فقدان موضع التمرير */
    void refreshStudentSummary(){
        if(stuSummaryText==null||stuBarsBox==null)return;
        org.json.JSONObject rec=studentRecord(false);
        int present=0,absent=0,notRec=0,part=0,hwDone=0,beh=0;
        for(String n:stuStudentsCache){
            int mk=attMark(rec,n);
            if(mk==1)absent++;else if(mk==0)present++;else notRec++;
            part+=recInt(rec,"participation",n,0);
            beh+=recInt(rec,"behavior",n,0);
            if(recInt(rec,"homework",n,0)==1)hwDone++;}
        int recorded=present+absent;
        String sumTxt=tr("طلاب "+stuClass+" ("+stuStudentsCache.size()+")")
            +"  •  "+tr("سُجّل ")+recorded+tr(" من ")+stuStudentsCache.size()
            +"  •  "+tr("✓ حاضر ")+present+"  •  "+tr("× غائب ")+absent
            +"  •  "+tr("— غير مسجل ")+notRec;
        stuSummaryText.setText(sumTxt);
        stuActionLabel=stuClass+"  •  "+tr("سُجّل ")+recorded+tr(" من ")+stuStudentsCache.size()
            +"  •  ✓ "+present+"  •  × "+absent+"  •  — "+notRec;
        int tot=Math.max(1,stuStudentsCache.size());
        if(stuBarsBox.getChildCount()!=3){
            stuBarsBox.removeAllViews();
            stuBarsBox.addView(statBar(tr("✓ حاضر"),present,tot,GREEN,false));
            stuBarsBox.addView(statBar(tr("× غائب"),absent,tot,RED,false));
            stuBarsBox.addView(statBar(tr("— غير مسجل"),notRec,tot,
                dark?Color.rgb(148,163,184):Color.rgb(100,116,139),false));
        }else{
            setStatBar(stuBarsBox.getChildAt(0),present,tot);
            setStatBar(stuBarsBox.getChildAt(1),absent,tot);
            setStatBar(stuBarsBox.getChildAt(2),notRec,tot);
        }
        if(stuAttStatsBox!=null&&stuAttStatsBox.getParent()!=null){
            ticker.removeCallbacks(attStatsRun);ticker.postDelayed(attStatsRun,1100);
        }
    }
    final Runnable attStatsRun=()->{
        if(stuAttStatsBox==null||stuAttStatsBox.getParent()==null||tab!=4)return;
        if(stuAttStatsBox.getChildCount()==0||stuDonut==null||stuDonut.getParent()==null){
            stuAttStatsBox.removeAllViews();
            stuAttStatsBox.addView(attendanceStatsSection(false));return;}
        // تحديث الأرقام والدائرة في مكانها دون إعادة بناء القسم
        int[] cnt=attStatsCounts();int total=Math.max(1,cnt[0]+cnt[1]+cnt[2]);
        stuDonut.presentFrac=(float)cnt[0]/total;stuDonut.absentFrac=(float)cnt[1]/total;
        stuDonut.anim=1f;stuDonut.invalidate();
        if(stuLegendPres!=null)stuLegendPres.setText(tr("✓ حاضر: ")+cnt[0]);
        if(stuLegendAbs!=null)stuLegendAbs.setText(tr("× غائب: ")+cnt[1]);
        if(stuLegendLate!=null)stuLegendLate.setText(tr("⏰ متأخر: ")+cnt[2]);
        if(stuStatPres!=null)setStatBar(stuStatPres,cnt[0],total);
        if(stuStatAbs!=null)setStatBar(stuStatAbs,cnt[1],total);
        if(stuStatLate!=null)setStatBar(stuStatLate,cnt[2],total);};
    final Map<String,TextView> stuAttStatusTexts=new HashMap<>();
    void styleAttButton(Button att,int mark,String name){
        att.setText(mark==1?"×":mark==0?"✓":"—");
        att.setContentDescription(tr(mark==1?"غائب":mark==0?"حاضر":"غير مسجل"));
        if(mark<0){att.setTextColor(C_TEXT);
            att.setBackground(roundStroke(dark?Color.rgb(51,65,85):Color.rgb(226,232,240),14,C_MUTED));}
        else{att.setTextColor(Color.WHITE);
            att.setBackground(round(mark==1?RED:GREEN,14));}
        TextView st=name==null?null:stuAttStatusTexts.get(name);
        if(st!=null){st.setText(tr(mark==1?"× غائب":mark==0?"✓ حاضر":"— غير مسجل"));
            st.setTextColor(mark==1?accentText(RED):mark==0?accentText(GREEN):C_MUTED);}
    }
    void styleHwButton(Button hwb,int hw){hwb.setText(tr(hw==1?"الواجب ✓":hw==2?"الواجب ×":"الواجب —"));
        hwb.setBackground(round(hw==1?GREEN:hw==2?RED:C_MUTED,12));}
    org.json.JSONObject studentRecord(boolean create){
        String key=stuClass+"|"+stuSubject+"|"+stuDate;
        if(stuRecCache!=null&&key.equals(stuRecCacheKey))return stuRecCache;
        org.json.JSONArray a=Store.jsonArray(this,"studentRecords");
        if(stuAttWeek<1)stuAttWeek=Store.attWeek(this);
        for(int i=0;i<a.length();i++){org.json.JSONObject o=a.optJSONObject(i);
            if(o!=null&&o.optString("class").equals(stuClass)
               &&o.optString("subject").equals(stuSubject)
               &&o.optString("date").equals(stuDate)){stuRecCache=o;stuRecCacheKey=key;return o;}}
        if(!create) return null;
        org.json.JSONObject o=new org.json.JSONObject();
        try{o.put("id",System.currentTimeMillis());o.put("date",stuDate);
            o.put("week",Store.weekOfDate(this,stuDate));o.put("class",stuClass);
            o.put("subject",stuSubject);o.put("triState",1);o.put("marks",new org.json.JSONObject());
            o.put("participation",new org.json.JSONObject());o.put("homework",new org.json.JSONObject());}
        catch(Exception ignored){}
        a.put(o);Store.putJsonArray(this,"studentRecords",a);
        stuRecCache=o;stuRecCacheKey=key;
        return o;
    }
    void saveStudentRecord(org.json.JSONObject rec){
        try{rec.put("week",Store.weekOfDate(this,rec.optString("date",stuDate)));}catch(Exception ignored){}
        org.json.JSONArray a=Store.jsonArray(this,"studentRecords");
        for(int i=0;i<a.length();i++){org.json.JSONObject o=a.optJSONObject(i);
            if(o!=null&&o.optLong("id")==rec.optLong("id")){
                try{a.put(i,rec);}catch(Exception ignored){}
                Store.putJsonArray(this,"studentRecords",a);return;}}
        a.put(rec);Store.putJsonArray(this,"studentRecords",a);
        scheduleWidgetUpdate();
    }
    int recInt(org.json.JSONObject rec,String field,String name,int def){
        if(rec==null) return def;
        org.json.JSONObject m=rec.optJSONObject(field);
        return m==null?def:m.optInt(name,def);
    }
    void recPut(org.json.JSONObject rec,String field,String name,int v){
        try{org.json.JSONObject m=rec.optJSONObject(field);
            if(m==null){m=new org.json.JSONObject();rec.put(field,m);}
            m.put(name,v);}catch(Exception ignored){}
        saveStudentRecord(rec);scheduleWidgetUpdate();
    }
    double[] studentGradeAgg(String cls,String name){ // [avgPercent, count, lastScore, lastMax]
        double sum=0;int n=0;double last=-1,lastMax=0;
        org.json.JSONArray a=Store.jsonArray(this,"grades");
        for(int i=0;i<a.length();i++){org.json.JSONObject o=a.optJSONObject(i);if(o==null)continue;
            if(!o.optString("class").equals(cls))continue;
            org.json.JSONObject sc=o.optJSONObject("scores");
            if(sc==null||!sc.has(name))continue;
            double max=o.optDouble("max",10);if(max<=0)continue;
            sum+=100*sc.optDouble(name,0)/max;n++;last=sc.optDouble(name,0);lastMax=max;}
        return new double[]{n==0?-1:sum/n,n,last,lastMax};
    }
    /** ترحيل سجل الحضور القديم إلى قسم الحضور الجديد (الأسبوع ١) مرة واحدة، ثم مسحه حتى لا يتكرر */
    void migrateOldAttendance(){
        if(Store.oldAttMigrated(this))return;
        org.json.JSONArray old=Store.jsonArray(this,"attendance");
        if(old.length()>0){
            org.json.JSONArray recs=Store.jsonArray(this,"studentRecords");
            for(int i=0;i<old.length();i++){org.json.JSONObject o=old.optJSONObject(i);if(o==null)continue;
                String cls=o.optString("class"),subj=o.optString("subject");
                org.json.JSONObject rec=null;
                for(int k=0;k<recs.length();k++){org.json.JSONObject x=recs.optJSONObject(k);
                    if(x!=null&&x.optString("class").equals(cls)&&x.optString("subject").equals(subj)
                       &&x.optInt("week",0)==1){rec=x;break;}}
                if(rec==null){rec=new org.json.JSONObject();
                    try{rec.put("id",System.currentTimeMillis()+i);rec.put("date",o.optString("date"));
                        rec.put("week",1);rec.put("class",cls);rec.put("subject",subj);
                        rec.put("triState",1);rec.put("marks",new org.json.JSONObject());
                        rec.put("participation",new org.json.JSONObject());
                        rec.put("homework",new org.json.JSONObject());}catch(Exception ignored){}
                    recs.put(rec);}
                org.json.JSONObject marks=rec.optJSONObject("marks");
                org.json.JSONObject om=o.optJSONObject("marks");
                if(marks!=null&&om!=null){java.util.Iterator<String> it=om.keys();
                    while(it.hasNext()){String n=it.next();int v=om.optInt(n,0);
                        try{if(v==1)marks.put(n,1);
                            else if(!marks.has(n))marks.put(n,0);}catch(Exception ignored){}}}}
            Store.putJsonArray(this,"studentRecords",recs);
            Store.putJsonArray(this,"attendance",new org.json.JSONArray());
        }
        Store.setOldAttMigrated(this);
    }
    /** إجمالي أسابيع الدراسة (من بداية الدراسة لنهايتها دون أسابيع الإجازة الكاملة) ونحن في الأسبوع رقم كم */
    String weekStatusText(){
        if(!Store.academicReady(this))return tr("📅 أيام الدراسة المحسوبة: 0 • أسابيع الدراسة: 0 — حدّث التقويم الأكاديمي (السعودي/المصري) من الإنترنت في الإعدادات");
        int total=Store.totalWeeks(this);
        Store.WeekInfo cur=Store.currentWeek(this);
        if(cur!=null)return tr("📅 نحن في الأسبوع ")+cur.num+tr(" من ")+total+" "+tr("أسبوع دراسة")
            +"  •  "+termLabel(cur.term)+" — "+tr("الأسبوع ")+cur.termWeek
            +" ("+shortDate(cur.start)+" – "+shortDate(cur.end)+")";
        Store.WeekInfo next=Store.nextWeek(this);
        if(next!=null&&next.num==1)return tr("📅 إجمالي أسابيع الدراسة: ")+total
            +tr(" — لم تبدأ الدراسة بعد، الأسبوع الأول يبدأ ")+shortDate(next.start);
        if(next!=null)return tr("📅 إجمالي أسابيع الدراسة: ")+total
            +tr(" — نحن بين الفصلين/في إجازة، الأسبوع القادم رقم ")+next.num
            +tr(" يبدأ ")+shortDate(next.start);
        return tr("📅 إجمالي أسابيع الدراسة: ")+total+tr(" — انتهت أسابيع الدراسة لهذا العام");
    }
    void showStudentsTab(int section){
        stuSection=section;
        hideStuActionBar();
        stuRecCache=null;examRecCache.clear();stuClassStudentsCache.clear();
        ScrollView stuScroll=page();
        LinearLayout body=bodyOf(stuScroll);
        if(!Store.academicReady(this)){
            LinearLayout hero=col();hero.setBackground(grad(Color.rgb(154,52,18),ORANGE));
            hero.setElevation(dp(6));hero.setPadding(dp(20),dp(18),dp(20),dp(18));
            LinearLayout.LayoutParams hp=new LinearLayout.LayoutParams(-1,-2);
            hp.setMargins(0,dp(8),0,dp(12));hero.setLayoutParams(hp);
            hero.addView(tv(section==0?"الحضور والغياب":section==1?"تقارير الانضباط":"اختبارات الطلاب",24,Color.WHITE,true));
            body.addView(hero);
            LinearLayout gate=card();
            gate.addView(tv("⚠️ حدّث التقويم الأكاديمي أولًا",19,accentText(ORANGE),true));
            gate.addView(tv("أيام الدراسة المحسوبة الآن 0 وأسابيع الدراسة 0، ولا تُحتسب إجازات ولا أيام اختبارات. لا يمكن فتح تبويبات الطلاب حتى تختار في الإعدادات التقويم السعودي أو المصري وينجح تحديثه من الإنترنت من الجهة الرسمية التعليمية؛ عندها تُحسب الأسابيع والإجازات وأيام الاختبارات من التقويم ويُفتح هذا القسم.",15,C_TEXT,false));
            gate.addView(tvRaw(tr("أيام الدراسة المحسوبة: ")+"0  •  "+tr("أسابيع الدراسة المحسوبة: ")+"0  •  "+tr("أيام الإجازات المحسوبة: ")+"0  •  "+tr("أيام الاختبارات المحسوبة: ")+"0",14,accentText(ORANGE),true));
            Button go=primaryBtn("⚙️ الذهاب إلى الإعدادات لتحديث التقويم الأكاديمي",PURPLE);
            go.setLayoutParams(fullW(54));go.setSingleLine(false);
            go.setOnClickListener(v->{haptic(v);switchTab(7);});
            gate.addView(go);
            body.addView(gate);
            return;
        }
        if(stuDate.isEmpty())stuDate=todayStr();
        if(stuAttWeek<1)stuAttWeek=Store.weekOfDate(this,stuDate);
        if(stuWeek<1)stuWeek=Store.weekOfDate(this,todayStr());
        stuAttWeek=Math.max(1,Math.min(Store.totalWeeks(this),stuAttWeek));
        stuWeek=Math.max(1,Math.min(Store.totalWeeks(this),stuWeek));
        if(stuAttDay<0){Calendar tc=Store.parseDate(stuDate);
            stuAttDay=tc==null?0:Math.max(0,Math.min(4,tc.get(Calendar.DAY_OF_WEEK)-1));}
        migrateExamMax();migrateOldAttendance();
        List<String> cls=classesList();
        if(stuClass.isEmpty()&&!cls.isEmpty())stuClass=cls.get(0);
        LinearLayout hero=col();
        hero.setBackground(grad(section==0?Color.rgb(6,78,59):section==1?Color.rgb(76,29,149):Color.rgb(30,64,175),
            section==0?GREEN:section==1?PURPLE:BLUE));
        hero.setElevation(dp(6));hero.setPadding(dp(18),dp(14),dp(18),dp(14));
        LinearLayout.LayoutParams hp=new LinearLayout.LayoutParams(-1,-2);
        hp.setMargins(0,dp(8),0,dp(10));hero.setLayoutParams(hp);
        hero.addView(tv(section==0?"✓× الحضور والغياب":section==1?"⭐ تقارير الانضباط":"📝 اختبارات الطلاب",24,Color.WHITE,true));
        hero.addView(tv(section==0?"سجّل حضور طلاب الفصل وغيابهم، واطلب تقرير الحضور والغياب الأسبوعي لفصل كامل"
            :section==1?"السلوك والمشاركة والواجب أسبوعيًا من ٥ مع ملاحظات المعلم، وتقرير انضباط فصل كامل"
            :"درجات الكويز والاختبار النهائي، وتقرير درجات فصل كامل",14,Color.argb(235,255,255,255),false));
        hero.addView(tvRaw(weekStatusText(),15,Color.WHITE,true));
        body.addView(hero);
        LinearLayout c=card();
        // صف واحد: اختيار الفصل وبجانبه التاريخ (في الحضور والانضباط والاختبارات)
        LinearLayout r=rowL();
        LinearLayout classCol=col();
        classCol.addView(tv("🏫 الفصل",13,C_MUTED,true));
        Spinner classSp=classSpinner(stuClass,v->{stuClass=v;stuUndoStack.clear();showTabInPlace();});
        classSp.setLayoutParams(new LinearLayout.LayoutParams(-1,dp(52)));
        classCol.addView(classSp);
        {LinearLayout.LayoutParams ccp=new LinearLayout.LayoutParams(0,-2,1);
         ccp.setMargins(dp(4),dp(2),dp(4),dp(2));classCol.setLayoutParams(ccp);}
        r.addView(classCol);
        LinearLayout dateCol=col();
        dateCol.addView(tv("📅 التاريخ",13,C_MUTED,true));
        Button dateB=ghostBtn("",TEAL);
        {Calendar dc=Store.parseDate(stuDate);
         int ddow=dc==null?0:Math.max(0,Math.min(4,dc.get(Calendar.DAY_OF_WEEK)-1));
         dateB.setText(Lang.day(ddow)+" "+shortDate(stuDate));}
        dateB.setLayoutParams(new LinearLayout.LayoutParams(-1,dp(52)));
        dateCol.addView(dateB);
        {LinearLayout.LayoutParams dcp=new LinearLayout.LayoutParams(0,-2,1);
         dcp.setMargins(dp(4),dp(2),dp(4),dp(2));dateCol.setLayoutParams(dcp);}
        r.addView(dateCol);
        c.addView(r);
        dateB.setSingleLine(false);dateB.setEllipsize(null);dateB.setMinHeight(dp(52));
        dateB.setOnClickListener(v->{
            String[] pp=stuDate.split("-");
            new DatePickerDialog(this,dialogTheme(),(dp2,y,m,d)->{
                stuDate=String.format(Locale.US,"%04d-%02d-%02d",y,m+1,d);
                stuAttWeek=Store.weekOfDate(MainActivity.this,stuDate);Store.setAttWeek(MainActivity.this,stuAttWeek);
                stuWeek=stuAttWeek;Store.WeekInfo dwi=Store.weekInfo(MainActivity.this,stuWeek);
                if(dwi!=null)stuTerm=dwi.term;
                Calendar pc=Store.parseDate(stuDate);
                stuAttDay=pc==null?0:Math.max(0,Math.min(4,pc.get(Calendar.DAY_OF_WEEK)-1));
                stuUndoStack.clear();showTabInPlace();
            },Integer.parseInt(pp[0]),Integer.parseInt(pp[1])-1,Integer.parseInt(pp[2])).show();});
        EditText subj=input("المادة (اختياري)");subj.setText(stuSubject);
        subj.setMinHeight(dp(52));
        {LinearLayout.LayoutParams sjp=new LinearLayout.LayoutParams(-1,dp(52));
         sjp.setMargins(dp(4),dp(6),dp(4),dp(6));subj.setLayoutParams(sjp);}
        subj.addTextChangedListener(new TextWatcher(){
            public void afterTextChanged(Editable e){stuSubject=e.toString().trim();}
            public void beforeTextChanged(CharSequence s,int a,int b,int cc){}
            public void onTextChanged(CharSequence s,int a,int b,int cc){}});
        if(section==0)c.addView(subj); // المادة أسفل صف الفصل والتاريخ بعرض كامل
        body.addView(c);
        List<String> students=stuClass.isEmpty()?new ArrayList<>():Store.students(this,stuClass);
        if(stuClass.isEmpty()||stuClass.equals("—")||students.isEmpty()){
            body.addView(emptyState(stuClass.isEmpty()||stuClass.equals("—")?"لا فصول بعد":"لا طلاب مسجلون لهذا الفصل بعد",
                "أضف الفصل وأسماء الطلاب من الإعدادات: كتابة أو لصق قائمة أو استيراد من الكاميرا أو صورة أو PDF أو Excel، وستظهر هنا تلقائيًا"));
            Button goNames=primaryBtn("👥 الذهاب إلى الإعدادات لإضافة أسماء الطلاب",GREEN);
            goNames.setLayoutParams(fullW(54));goNames.setSingleLine(false);
            goNames.setOnClickListener(v->{haptic(v);switchTab(7);});
            body.addView(goNames);
            return;
        }
        migrateStudentData(students);
        if(!stuTermInit){stuTermInit=true;
            Store.WeekInfo cw=Store.currentWeek(this);
            if(cw!=null)stuTerm=cw.term;
            else{Store.WeekInfo nw=Store.nextWeek(this);stuTerm=nw!=null?nw.term:2;}
            clampWeeksToTerm();}
        LinearLayout termRow=rowL();
        for(int t=1;t<=2;t++){final int tt=t;
            Button tb=stuTerm==t?primaryBtn(t==1?"الفصل الدراسي الأول":"الفصل الدراسي الثاني",TEAL)
                                 :ghostBtn(t==1?"الفصل الدراسي الأول":"الفصل الدراسي الثاني",TEAL);
            tb.setSingleLine(false);tb.setEllipsize(null);tb.setTextSize(14*fontScale);
            tb.setMinHeight(dp(56));
            {LinearLayout.LayoutParams tp=new LinearLayout.LayoutParams(0,dp(56),1);
             tp.setMargins(dp(4),dp(6),dp(4),dp(6));tb.setLayoutParams(tp);}
            tb.setOnClickListener(v->{if(stuTerm!=tt){haptic(v);stuTerm=tt;stuMidterm=1;
                clampWeeksToTerm();stuUndoStack.clear();stuLastOrder.clear();showTabInPlace();}});
            termRow.addView(tb);}
        body.addView(termRow);
        if(stuSection==1){showWeeklySection(body,students);return;}
        if(stuSection==2){showExamSection(body,students);return;}
        org.json.JSONObject rec=studentRecord(false);
        int present=0,absent=0,notRec=0,part=0,hwDone=0;
        for(String n:students){
            int mk0=attMark(rec,n);
            if(mk0==1)absent++;else if(mk0==0)present++;else notRec++;
            part+=recInt(rec,"participation",n,0);
            if(recInt(rec,"homework",n,0)==1)hwDone++;
        }
        stuStudentsCache=new ArrayList<>(students);
        stuCards.clear();stuAttBtns.clear();stuHwBtns.clear();stuPartTexts.clear();
        stuBehTexts.clear();stuBehNoteTexts.clear();stuGradeTexts.clear();stuAttStatusTexts.clear();
        LinearLayout sum=card();
        stuSummaryText=tvRaw("",15,C_TEXT,true);
        sum.addView(stuSummaryText);
        sum.addView(tv("— غير مسجل: اضغط الزر للتبديل غير مسجل ← ✓ حاضر ← × غائب ← غير مسجل، أو اسحب البطاقة يمينًا للحاضر ويسارًا للغائب. غير المسجل لا يُحتسب حاضرًا ولا غائبًا.",12,C_MUTED,false));
        sum.addView(weekSelector(true,GREEN));
        LinearLayout dayRow=rowL();
        for(int d=0;d<5;d++){final int dd=d;
            String ddate=Store.weekDayDate(this,stuAttWeek,d);
            String hol=Store.holidayNameOn(this,ddate);
            boolean isToday=ddate.equals(todayStr());
            String dl=(stuAttDay==d?"✓ ":"")+Lang.day(d)+"\n"+shortDate(ddate)
                +(isToday?"\n● "+tr("اليوم"):"")
                +(hol.isEmpty()?"":"\n🏖 "+tr(hol.equals("إجازة")?"إجازة":hol));
            Button db=stuAttDay==d?primaryBtn(dl,hol.isEmpty()?GREEN:ORANGE):ghostBtn(dl,hol.isEmpty()?GREEN:ORANGE);
            db.setSingleLine(false);db.setEllipsize(null);db.setTextSize(15*fontScale);
            db.setContentDescription(Lang.day(d)+" "+shortDate(ddate));
            db.setLineSpacing(dp(3),1.15f);db.setPadding(dp(2),dp(10),dp(2),dp(10));
            LinearLayout.LayoutParams dbp=new LinearLayout.LayoutParams(0,dp(104),1);
            dbp.setMargins(dp(3),dp(8),dp(3),dp(8));db.setLayoutParams(dbp);
            db.setOnClickListener(v->{haptic(v);stuAttDay=dd;
                stuDate=Store.weekDayDate(MainActivity.this,stuAttWeek,dd);
                stuUndoStack.clear();showTabInPlace();});
            dayRow.addView(db);}
        sum.addView(dayRow);
        {String holToday=Store.holidayNameOn(this,stuDate);
         if(!holToday.isEmpty())sum.addView(tvRaw("🏖 "+tr("هذا اليوم إجازة: ")+holToday+" — "+tr("لا يُحتسب حضورًا أو غيابًا"),13,accentText(ORANGE),true));}
        stuUndoBtn=ghostBtn("↩ تراجع",PURPLE);
        stuUndoBtn.setEnabled(!stuUndoStack.isEmpty());
        LinearLayout qa3=rowL();
        EditText search=input("🔍 بحث عن طالب");search.setText(stuSearch);stuSearchInput=search;
        search.setMinHeight(dp(52));
        {LinearLayout.LayoutParams sep=new LinearLayout.LayoutParams(0,dp(52),1.2f);
         sep.setMargins(dp(4),dp(6),dp(4),dp(6));search.setLayoutParams(sep);}
        search.addTextChangedListener(new TextWatcher(){
            public void afterTextChanged(Editable e){stuSearch=e.toString();applyStuFilterSort();}
            public void beforeTextChanged(CharSequence s,int a,int b,int cc){}
            public void onTextChanged(CharSequence s,int a,int b,int cc){}});
        Spinner sortSp=newSpinner();
        sortSp.setAdapter(spinnerAdapter(Lang.trAll(new String[]
            {"الترتيب: القائمة","الترتيب: الاسم","الترتيب: الغائب أولًا"})));
        if(stuSort>2)stuSort=0;
        sortSp.setSelection(stuSort);
        {LinearLayout.LayoutParams sop=new LinearLayout.LayoutParams(0,dp(52),1);
         sop.setMargins(dp(4),dp(6),dp(4),dp(6));sortSp.setLayoutParams(sop);}
        sortSp.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener(){
            public void onItemSelected(android.widget.AdapterView<?> parent,View v,int pos,long id){
                if(pos!=stuSort){stuSort=pos;applyStuFilterSort();}}
            public void onNothingSelected(android.widget.AdapterView<?> parent){}});
        qa3.addView(search);qa3.addView(sortSp);sum.addView(qa3);
        stuBarsBox=col(); // تُملأ في refreshStudentSummary (حاضر/غائب/غير مسجل)
        sum.addView(stuBarsBox);
        body.addView(sum);
        // الأقسام الثقيلة (تنبيه الغياب المتكرر + الإحصائيات) تُبنى بعد أول إطار حتى يفتح التبويب فورًا
        LinearLayout bannerBox=col();body.addView(bannerBox);
        stuAttStatsBox=col();body.addView(stuAttStatsBox);
        final int deferToken=stuBuildToken+1;
        ticker.postDelayed(()->{
            if(tab!=4||bannerBox.getParent()==null)return;
            bannerBox.addView(repeatedAbsenceBanner(students));
            ticker.removeCallbacks(attStatsRun);ticker.postDelayed(attStatsRun,60);
        },180);
        // إجراءات القسم في زر ⚡ بالشريط العلوي: الكل حاضر/الغائبون/التقرير/البحث/التراجع
        final Button barAbsent=stuBarBtn(stuAbsentOnly?"الكل":"× الغائبون فقط",RED,()->{
            stuAbsentOnly=!stuAbsentOnly;applyStuFilterSort();showTabInPlace();});
        setStuActionBar(stuClass,new Button[]{
            stuBarBtn("✓ الكل حاضر",GREEN,()->bulkStu("marks",0,false,"الكل حاضر")),
            barAbsent,
            stuBarBtn("📋 التقرير",PURPLE,()->sectionReportDialog(0)),
            stuBarBtn("🔍 بحث",TEAL,()->focusStuSearch()),
            stuBarBtn("↩ تراجع",PURPLE,()->undoLastStu())});
        stuCardsBox=col();body.addView(stuCardsBox);
        refreshStudentSummary();
        buildStuCardsChunked(students.size(),i->{
            int idx=i+1;
            final String name=students.get(i);final String n=name;
            int mark=attMark(rec,n);
            int p=recInt(rec,"participation",n,0);
            int hw=recInt(rec,"homework",n,0);
            LinearLayout card=card();card.setElevation(dp(1));
            if(name.equals(stuFocus)) card.setBackground(roundStroke(dark?Color.rgb(10,46,38):Color.rgb(209,250,229),22,GREEN));
            LinearLayout row=rowL();
            LinearLayout texts=col();
            {TextView nm=tvRaw(idx+". "+n,17,C_TEXT,true);nm.setSingleLine(false);texts.addView(nm);}
            TextView attStatus=tvRaw("",13,C_MUTED,true);texts.addView(attStatus);
            stuAttStatusTexts.put(name,attStatus);
            final TextView gradeTv=tvRaw("",13,C_MUTED,false);
            final TextView behNoteTv=tvRaw("",13,C_MUTED,false);
            row.addView(texts,new LinearLayout.LayoutParams(0,-2,1));
            row.addView(studentReportBtn(name));
            Button att=new Button(this);att.setAllCaps(false);att.setTextSize(17);
            att.setTypeface(null,Typeface.BOLD);att.setTextColor(Color.WHITE);
            styleAttButton(att,mark,name);
            att.setLayoutParams(new LinearLayout.LayoutParams(dp(64),dp(56)));
            att.setOnClickListener(v->{haptic(v);pushUndo("حضور وغياب",0);
                org.json.JSONObject rr=studentRecord(true);
                int nm=nextAttMark(attMark(rr,name));
                attPut(rr,name,nm);styleAttButton(att,nm,name);refreshStudentSummary();
                if(stuAbsentOnly||stuSort==2)applyStuFilterSort();
                if(nm==1)ticker.postDelayed(()->checkRepeatedAbsence(name),350);});
            row.addView(att);
            card.addView(row);
            attachSwipe(card,name,att);
            stuCards.put(name,card);stuAttBtns.put(name,att);
            stuBehNoteTexts.put(name,behNoteTv);stuGradeTexts.put(name,gradeTv);
            String q0=stuSearch.trim().toLowerCase(Locale.ROOT);
            String low0=stuLowerCache.get(name);
            if(low0==null){low0=name.toLowerCase(Locale.ROOT);stuLowerCache.put(name,low0);}
            if((!q0.isEmpty()&&!low0.contains(q0))||(stuAbsentOnly&&mark!=1))
                card.setVisibility(View.GONE);
            stuCardsBox.addView(card);
        },()->{applyStuFilterSort();refreshStudentSummary();});
    }

    // ===== أقسام الطلاب الثلاثة: حضور / أسبوعي من ٥ / اختبارات =====
    org.json.JSONObject weeklyRecord(boolean create){
        org.json.JSONArray a=Store.jsonArray(this,"weeklyGrades");
        for(int i=0;i<a.length();i++){org.json.JSONObject o=a.optJSONObject(i);
            if(o!=null&&o.optString("class").equals(stuClass)&&o.optInt("week")==stuWeek)return o;}
        if(!create)return null;
        org.json.JSONObject o=new org.json.JSONObject();
        try{o.put("id",System.currentTimeMillis());o.put("class",stuClass);o.put("week",stuWeek);
            o.put("scores",new org.json.JSONObject());}catch(Exception ignored){}
        a.put(o);Store.putJsonArray(this,"weeklyGrades",a);return o;
    }
    void saveWeekly(org.json.JSONObject rec){
        org.json.JSONArray a=Store.jsonArray(this,"weeklyGrades");
        for(int i=0;i<a.length();i++){org.json.JSONObject o=a.optJSONObject(i);
            if(o!=null&&o.optLong("id")==rec.optLong("id")){
                try{a.put(i,rec);}catch(Exception ignored){}
                Store.putJsonArray(this,"weeklyGrades",a);return;}}
        a.put(rec);Store.putJsonArray(this,"weeklyGrades",a);
    }
    int[] weeklyScores(String name){return weeklyScores(weeklyRecord(false),name);}
    int[] weeklyScores(org.json.JSONObject rec,String name){ // behavior, participation, homework (0-5)
        org.json.JSONObject sc=rec==null?null:rec.optJSONObject("scores");
        org.json.JSONObject st=sc==null?null:sc.optJSONObject(name);
        if(st==null)return new int[]{0,0,0};
        return new int[]{st.optInt("behavior"),st.optInt("participation"),st.optInt("homework")};
    }
    void weeklyPut(String name,String field,int v){
        org.json.JSONObject rec=weeklyRecord(true);
        try{org.json.JSONObject sc=rec.optJSONObject("scores");
            if(sc==null){sc=new org.json.JSONObject();rec.put("scores",sc);}
            org.json.JSONObject st=sc.optJSONObject(name);
            if(st==null){st=new org.json.JSONObject();sc.put(name,st);}
            st.put(field,Math.max(0,Math.min(5,v)));}catch(Exception ignored){}
        saveWeekly(rec);
    }
    /** ملاحظة مكتوبة عن الطالب في أسبوع السلوك والمشاركة والواجب المحدد */
    String weeklyNote(String name){
        org.json.JSONObject rec=weeklyRecord(false);
        org.json.JSONObject sc=rec==null?null:rec.optJSONObject("scores");
        org.json.JSONObject st=sc==null?null:sc.optJSONObject(name);
        return st==null?"":st.optString("note","");
    }
    void weeklyNotePut(String name,String v){
        org.json.JSONObject rec=weeklyRecord(true);
        try{org.json.JSONObject sc=rec.optJSONObject("scores");
            if(sc==null){sc=new org.json.JSONObject();rec.put("scores",sc);}
            org.json.JSONObject st=sc.optJSONObject(name);
            if(st==null){st=new org.json.JSONObject();sc.put(name,st);}
            if(v.isEmpty())st.remove("note");else st.put("note",v);}catch(Exception ignored){}
        saveWeekly(rec);
    }
    /** كل ملاحظات الطالب الأسبوعية: أسبوع -> ملاحظة */
    java.util.TreeMap<Integer,String> weeklyNotesAll(String name){return weeklyNotesAll(name,stuTerm);}
    java.util.TreeMap<Integer,String> weeklyNotesAll(String name,int term){
        java.util.TreeMap<Integer,String> out=new java.util.TreeMap<>();
        org.json.JSONArray a=Store.jsonArray(this,"weeklyGrades");
        for(int i=0;i<a.length();i++){org.json.JSONObject o=a.optJSONObject(i);
            if(o==null||!o.optString("class").equals(stuClass))continue;
            int wk=o.optInt("week",0);if(wk<1||wk>Store.totalWeeks(this))continue;
            if(Store.weekInfo(this,wk).term!=term)continue;
            org.json.JSONObject sc=o.optJSONObject("scores");
            org.json.JSONObject st=sc==null?null:sc.optJSONObject(name);
            String note=st==null?"":st.optString("note","");
            if(!note.trim().isEmpty())out.put(wk,note.trim());}
        return out;
    }
    /** إضافة ملاحظة للتقرير مع لفّ النص الطويل على أسطر حتى لا يُقص في الصورة */
    void addReportNote(List<String[]> lines,String prefix,String note){
        String t=note==null?"":note.trim().replaceAll("\\s+"," ");
        if(t.isEmpty())return;
        String full=prefix+t;
        int max=78;
        while(full.length()>max){
            int cut=full.lastIndexOf(' ',max);
            if(cut<30)cut=max;
            lines.add(new String[]{full.substring(0,cut).trim(),"0"});
            full="      "+full.substring(cut).trim();
        }
        lines.add(new String[]{full,"0"});
    }
    void weeklyNoteDialog(String name,TextView noteTv,Button noteBtn){
        String existing=weeklyNote(name);
        LinearLayout form=col();form.setLayoutDirection(dir());form.setPadding(dp(20),dp(10),dp(20),dp(10));
        form.addView(tv("ملاحظة عن الطالب في السلوك والمشاركة والواجب — الأسبوع "+stuWeek,14,C_MUTED,false));
        EditText note=field(form,"اكتب ملاحظة عن الطالب (مثال: مشاركة ممتازة / لم يحضر الواجب / يحتاج متابعة)",existing);
        note.setSingleLine(false);note.setMinLines(3);note.setGravity(Gravity.TOP|Gravity.START);
        AlertDialog.Builder b=dlgBuilder()
            .setTitle(tr("📝 ملاحظة — ")+name).setView(form)
            .setPositiveButton(tr("حفظ الملاحظة"),(d,w)->{
                String v=note.getText().toString().trim();
                if(v.isEmpty()&&!existing.isEmpty()){
                    dlgBuilder().setTitle(tr("حذف الملاحظة"))
                        .setMessage(tr("هل تريد حذف ملاحظة ")+name+tr(" في الأسبوع ")+stuWeek+"؟")
                        .setPositiveButton(tr("نعم، احذف"),(d2,w2)->{
                            pushUndo("ملاحظة أسبوعية",1);weeklyNotePut(name,"");
                            refreshWeeklyNoteUi(name,noteTv,noteBtn);
                            Toast.makeText(this,tr("حُذفت الملاحظة"),Toast.LENGTH_SHORT).show();})
                        .setNegativeButton(tr("إلغاء"),null).show();
                    return;
                }
                pushUndo("ملاحظة أسبوعية",1);weeklyNotePut(name,v);
                refreshWeeklyNoteUi(name,noteTv,noteBtn);
                Toast.makeText(this,tr("حُفظت الملاحظة")+" ✓",Toast.LENGTH_SHORT).show();})
            .setNegativeButton(tr("إلغاء"),null);
        if(!existing.isEmpty())b.setNeutralButton(tr("حذف الملاحظة"),(d,w)->{
            dlgBuilder().setTitle(tr("حذف الملاحظة"))
                .setMessage(tr("هل تريد حذف ملاحظة ")+name+tr(" في الأسبوع ")+stuWeek+"؟")
                .setPositiveButton(tr("نعم، احذف"),(d2,w2)->{
                    pushUndo("ملاحظة أسبوعية",1);weeklyNotePut(name,"");
                    refreshWeeklyNoteUi(name,noteTv,noteBtn);
                    Toast.makeText(this,tr("حُذفت الملاحظة"),Toast.LENGTH_SHORT).show();})
                .setNegativeButton(tr("إلغاء"),null).show();});
        b.show();
    }
    void refreshWeeklyNoteUi(String name,TextView noteTv,Button noteBtn){
        String v=weeklyNote(name);
        if(noteTv!=null){noteTv.setText(v.isEmpty()?"":tr("📝 ملاحظة: ")+v);
            noteTv.setVisibility(v.isEmpty()?View.GONE:View.VISIBLE);}
        if(noteBtn!=null)noteBtn.setText(tr(v.isEmpty()?"📝 إضافة ملاحظة عن الطالب":"✏ تعديل الملاحظة"));
    }
    org.json.JSONObject examRecord(int term,int mid,boolean create){
        String key=stuClass+"|"+term+"|"+mid;
        org.json.JSONObject hit=examRecCache.get(key);if(hit!=null)return hit;
        org.json.JSONArray a=Store.jsonArray(this,"examGrades");
        for(int i=0;i<a.length();i++){org.json.JSONObject o=a.optJSONObject(i);
            if(o!=null&&o.optString("class").equals(stuClass)&&o.optInt("term")==term&&o.optInt("midterm")==mid){
                examRecCache.put(key,o);return o;}}
        if(!create)return null;
        org.json.JSONObject o=new org.json.JSONObject();
        try{o.put("id",System.currentTimeMillis()+term*10+mid);o.put("class",stuClass);
            o.put("term",term);o.put("midterm",mid);o.put("quizMax",20);o.put("finalMax",40);
            o.put("scores",new org.json.JSONObject());}catch(Exception ignored){}
        a.put(o);Store.putJsonArray(this,"examGrades",a);
        examRecCache.put(key,o);return o;
    }
    void saveExam(org.json.JSONObject rec){
        org.json.JSONArray a=Store.jsonArray(this,"examGrades");
        for(int i=0;i<a.length();i++){org.json.JSONObject o=a.optJSONObject(i);
            if(o!=null&&o.optLong("id")==rec.optLong("id")){
                try{a.put(i,rec);}catch(Exception ignored){}
                Store.putJsonArray(this,"examGrades",a);return;}}
        a.put(rec);Store.putJsonArray(this,"examGrades",a);
    }
    double examScore(org.json.JSONObject rec,String name,String field){
        if(rec==null)return -1;
        org.json.JSONObject sc=rec.optJSONObject("scores");
        org.json.JSONObject st=sc==null?null:sc.optJSONObject(name);
        return st==null||!st.has(field)?-1:st.optDouble(field,-1);
    }
    void examPut(String name,String field,double v){
        org.json.JSONObject rec=examRecord(stuTerm,stuMidterm,true);
        try{org.json.JSONObject sc=rec.optJSONObject("scores");
            if(sc==null){sc=new org.json.JSONObject();rec.put("scores",sc);}
            org.json.JSONObject st=sc.optJSONObject(name);
            if(st==null){st=new org.json.JSONObject();sc.put(name,st);}
            if(v<0)st.remove(field);else st.put(field,Math.min(v,field.equals("final")?40:20));}catch(Exception ignored){}
        saveExam(rec);
    }
    /** متوسط ميدتيرم كنسبة، أو -1 إن لا درجات */
    double midtermAvg(String name,int term,int mid){
        org.json.JSONObject r=examRecord(term,mid,false);if(r==null)return -1;
        double qm=r.optDouble("quizMax",20),fm=r.optDouble("finalMax",40);
        double sum=0;int n=0;
        double q1=examScore(r,name,"quiz1"),q2=examScore(r,name,"quiz2"),f=examScore(r,name,"final");
        if(q1>=0&&qm>0){sum+=100*q1/qm;n++;}
        if(q2>=0&&qm>0){sum+=100*q2/qm;n++;}
        if(f>=0&&fm>0){sum+=100*f/fm;n++;}
        return n==0?-1:sum/n;
    }
    /** scope: 0 سنة كاملة، 1/2 فصل دراسي */
    double examAvg(String name,int scope){
        double sum=0;int n=0;
        for(int t=1;t<=2;t++){if(scope!=0&&scope!=t)continue;
            for(int m=1;m<=2;m++){double a=midtermAvg(name,t,m);
                if(a>=0){sum+=a;n++;}}}
        return n==0?-1:sum/n;
    }
    String examAvgText(String name,int scope){
        double a=examAvg(name,scope);
        return a<0?"—":String.format(Locale.US,"%.1f%%",a);
    }
    String examSummaryText(String name){
        StringBuilder sb=new StringBuilder();
        for(int t=1;t<=2;t++)for(int m=1;m<=2;m++){
            org.json.JSONObject r=examRecord(t,m,false);
            double q1=examScore(r,name,"quiz1"),q2=examScore(r,name,"quiz2"),f=examScore(r,name,"final");
            if(sb.length()>0)sb.append(" ");
            sb.append("T").append(t).append("M").append(m).append(":");
            sb.append(q1<0?"-":trimNum(q1)).append("/").append(q2<0?"-":trimNum(q2))
              .append("/").append(f<0?"-":trimNum(f));
        }
        return sb.toString();
    }
    /** تثبيت درجات الاختبارات: الكويز من ٢٠ والنهائي من ٤٠، مع إعادة قياس الدرجات القديمة مرة واحدة */
    void migrateExamMax(){
        if(Store.examMaxV2(this))return;
        org.json.JSONArray a=Store.jsonArray(this,"examGrades");
        for(int i=0;i<a.length();i++){org.json.JSONObject o=a.optJSONObject(i);if(o==null)continue;
            double oq=o.optDouble("quizMax",10),of=o.optDouble("finalMax",20);
            org.json.JSONObject sc=o.optJSONObject("scores");
            if(sc!=null){java.util.Iterator<String> it=sc.keys();
                while(it.hasNext()){org.json.JSONObject st=sc.optJSONObject(it.next());if(st==null)continue;
                    try{
                        if(st.has("quiz1")&&oq>0)st.put("quiz1",Math.round(st.optDouble("quiz1")*20.0/oq*10)/10.0);
                        if(st.has("quiz2")&&oq>0)st.put("quiz2",Math.round(st.optDouble("quiz2")*20.0/oq*10)/10.0);
                        if(st.has("final")&&of>0)st.put("final",Math.round(st.optDouble("final")*40.0/of*10)/10.0);
                    }catch(Exception ignored){}}}
            try{o.put("quizMax",20);o.put("finalMax",40);}catch(Exception ignored){}}
        Store.putJsonArray(this,"examGrades",a);
        Store.setExamMaxV2(this);
    }
    /** ترحيل البيانات القديمة مرة واحدة: مشاركات/واجب/سلوك اليومي -> أسبوع ١ من ٥،
        ودرجات الاختبارات القديمة -> متوسطها في كويز ١ (فصل أول، ميدتيرم ١) */
    void migrateStudentData(List<String> students){
        if(Store.jsonArray(this,"weeklyGrades").length()>0
           ||Store.jsonArray(this,"examGrades").length()>0)return;
        boolean any=false;
        org.json.JSONArray recs=Store.jsonArray(this,"studentRecords");
        for(int i=0;i<recs.length()&&!any;i++){org.json.JSONObject o=recs.optJSONObject(i);
            if(o!=null&&o.optString("class").equals(stuClass))any=true;}
        if(any){
            int savedWeek=stuWeek;stuWeek=1;
            for(String name:students){
                int part=0,beh=0,hw=0;
                for(int i=0;i<recs.length();i++){org.json.JSONObject o=recs.optJSONObject(i);
                    if(o==null||!o.optString("class").equals(stuClass))continue;
                    part+=recInt(o,"participation",name,0);
                    beh+=recInt(o,"behavior",name,0);
                    if(recInt(o,"homework",name,0)==1)hw++;}
                if(part>0)weeklyPut(name,"participation",Math.min(5,part));
                if(beh!=0)weeklyPut(name,"behavior",Math.max(0,Math.min(5,3+beh)));
                if(hw>0)weeklyPut(name,"homework",Math.min(5,hw));
            }
            stuWeek=savedWeek;
        }
        if(Store.jsonArray(this,"examGrades").length()==0){
            for(String name:students){
                double[] g=studentGradeAgg(stuClass,name);
                if(g[1]>0){int t=stuTerm,m=stuMidterm;stuTerm=1;stuMidterm=1;
                    examPut(name,"quiz1",Math.round(g[0]/5.0*10)/10.0);
                    stuTerm=t;stuMidterm=m;}
            }
        }
    }
    /** أزرار تقرير القسم الحالي فقط: 0 حضور، 1 سلوك/مشاركة/واجب، 2 اختبارات */
    LinearLayout reportRow(int section){
        LinearLayout repRow=rowL();
        Button repT=primaryBtn(sectionReportTitle(section),PURPLE);
        repT.setSingleLine(false);repT.setTextSize(13*fontScale);
        Button repC=ghostBtn("CSV",TEAL);
        Button repP=ghostBtn("PDF",ORANGE);
        Button repI=ghostBtn("صورة",GREEN);
        repT.setOnClickListener(v->sectionReportDialog(section));
        repC.setOnClickListener(v->exportSectionCsv(section));
        repP.setOnClickListener(v->exportSectionPdf(section));
        repI.setOnClickListener(v->sectionReportDialog(section));
        repRow.addView(repT);repRow.addView(repC);repRow.addView(repP);repRow.addView(repI);
        LinearLayout wrap=col();wrap.addView(repRow);
        return wrap;
    }
    void bulkWeeklyAll5(List<String> students){
        pushUndo("درجات أسبوعية",1);
        org.json.JSONObject wr=weeklyRecord(true);
        try{org.json.JSONObject sc=wr.optJSONObject("scores");
            if(sc==null){sc=new org.json.JSONObject();wr.put("scores",sc);}
            for(String n:students){org.json.JSONObject st=sc.optJSONObject(n);
                if(st==null){st=new org.json.JSONObject();sc.put(n,st);}
                st.put("behavior",5);st.put("participation",5);st.put("homework",5);}}
        catch(Exception ignored){}
        saveWeekly(wr);showTabInPlace();
    }
    void showWeeklySection(LinearLayout body,List<String> students){
        LinearLayout head=card();
        head.addView(tv("⭐ تقرير انضباط الصف — درجات الأسبوع من ٥: السلوك والمشاركة والواجب",17,C_TEXT,true));
        head.addView(weekSelector(false,PURPLE));
        stuUndoBtn=ghostBtn("↩ تراجع",PURPLE);
        stuUndoBtn.setEnabled(!stuUndoStack.isEmpty());
        head.addView(tv("اضغط بطاقة الطالب لفتح السلوك والمشاركة والواجب وملاحظة المعلم. الإجراءات السريعة من زر ⚡ في الشريط العلوي.",12,C_MUTED,false));
        EditText wkSearch=input("🔍 بحث عن طالب");head.addView(wkSearch);stuSearchInput=wkSearch;
        setStuActionBar(stuClass+"  •  "+tr("⭐ تقرير انضباط الصف"),new Button[]{
            stuBarBtn("⭐ الكل ٥/٥",PURPLE,()->bulkWeeklyAll5(students)),
            stuBarBtn("📋 التقرير",PURPLE,()->sectionReportDialog(1)),
            stuBarBtn("🔍 بحث",TEAL,()->focusStuSearch()),
            stuBarBtn("↩ تراجع",PURPLE,()->{undoLastStu();showTabInPlace();})});
        body.addView(head);
        final List<LinearLayout> wkCards=new ArrayList<>();final List<String> wkNames=new ArrayList<>();
        wkSearch.addTextChangedListener(new TextWatcher(){
            public void afterTextChanged(Editable e){String q=e.toString().trim().toLowerCase(Locale.US);
                for(int i=0;i<wkCards.size();i++)wkCards.get(i).setVisibility(
                    q.isEmpty()||wkNames.get(i).toLowerCase(Locale.US).contains(q)?View.VISIBLE:View.GONE);}
            public void beforeTextChanged(CharSequence a,int b,int c,int d){}
            public void onTextChanged(CharSequence a,int b,int c,int d){}});
        String[] labels={"🧭 السلوك","🙋 المشاركة","📚 الواجب"};
        String[] fields={"behavior","participation","homework"};
        final org.json.JSONObject wkRec=weeklyRecord(false);
        buildStuCardsChunked(students.size(),i->{
            int idx=i+1;final String name=students.get(i);final String n=name;
            LinearLayout card=card();card.setElevation(dp(1));
            LinearLayout top=rowL();
            {TextView nm=tvRaw(idx+". "+n,17,C_TEXT,true);nm.setSingleLine(false);top.addView(nm,new LinearLayout.LayoutParams(0,-2,1));}
            final int[] sc0=weeklyScores(wkRec,name);
            TextView total=tvRaw((sc0[0]+sc0[1]+sc0[2])+"/15",16,statusColorScore(sc0[0]+sc0[1]+sc0[2],15),true);
            top.addView(total);top.addView(studentReportBtn(name));
            Button expandW=ghostBtn("التفاصيل ▾",PURPLE);
            expandW.setLayoutParams(new LinearLayout.LayoutParams(dp(92),dp(50)));
            top.addView(expandW);card.addView(top);
            LinearLayout detailsW=col();detailsW.setVisibility(View.GONE);
            for(int f=0;f<3;f++){
                final String field=fields[f];
                LinearLayout row=rowL();row.setPadding(dp(4),dp(4),dp(4),0);
                TextView flab=tv(labels[f],14,C_MUTED,true);flab.setSingleLine(false);
                row.addView(flab,new LinearLayout.LayoutParams(0,-2,1));
                Button minus=ghostBtn("−",RED);minus.setTextSize(18*fontScale);
                {LinearLayout.LayoutParams mp=new LinearLayout.LayoutParams(dp(56),dp(50));
                 mp.setMargins(dp(4),dp(5),dp(4),dp(5));minus.setLayoutParams(mp);}
                TextView val=tvRaw(sc0[f]+"/5",16,C_TEXT,true);
                val.setGravity(Gravity.CENTER);val.setLayoutParams(new LinearLayout.LayoutParams(dp(58),-2));
                Button plus=ghostBtn("＋",GREEN);plus.setTextSize(18*fontScale);
                {LinearLayout.LayoutParams pp2=new LinearLayout.LayoutParams(dp(56),dp(50));
                 pp2.setMargins(dp(4),dp(5),dp(4),dp(5));plus.setLayoutParams(pp2);}
                final int fi=field.equals("behavior")?0:field.equals("participation")?1:2;
                minus.setOnClickListener(v->{pushUndo("درجات أسبوعية",1);
                    int nv=Math.max(0,sc0[fi]-1);sc0[fi]=nv;
                    weeklyPut(name,field,nv);val.setText(nv+"/5");val.setTextColor(statusColorScore(nv,5));
                    total.setText((sc0[0]+sc0[1]+sc0[2])+"/15");
                    total.setTextColor(statusColorScore(sc0[0]+sc0[1]+sc0[2],15));});
                plus.setOnClickListener(v->{haptic(v);pushUndo("درجات أسبوعية",1);
                    int nv=Math.min(5,sc0[fi]+1);sc0[fi]=nv;
                    weeklyPut(name,field,nv);val.setText(nv+"/5");val.setTextColor(statusColorScore(nv,5));
                    total.setText((sc0[0]+sc0[1]+sc0[2])+"/15");
                    total.setTextColor(statusColorScore(sc0[0]+sc0[1]+sc0[2],15));});
                val.setTextColor(statusColorScore(sc0[field.equals("behavior")?0:field.equals("participation")?1:2],5));
                row.addView(minus);row.addView(val);row.addView(plus);
                detailsW.addView(row);
            }
            final TextView noteTv=tvRaw("",13,accentText(ORANGE),false);
            {org.json.JSONObject nsc=wkRec==null?null:wkRec.optJSONObject("scores");
             org.json.JSONObject nst=nsc==null?null:nsc.optJSONObject(name);
             String nv=nst==null?"":nst.optString("note","");
             noteTv.setText(nv.isEmpty()?"":tr("📝 ملاحظة: ")+nv);
             noteTv.setVisibility(nv.isEmpty()?View.GONE:View.VISIBLE);}
            noteTv.setPadding(dp(4),dp(6),dp(4),0);
            detailsW.addView(noteTv);
            Button noteBtn=ghostBtn("📝 إضافة ملاحظة عن الطالب",ORANGE);
            noteBtn.setLayoutParams(fullW(46));noteBtn.setSingleLine(false);
            noteBtn.setOnClickListener(v->{haptic(v);weeklyNoteDialog(name,noteTv,noteBtn);});
            detailsW.addView(noteBtn);
            if(!noteTv.getText().toString().isEmpty())noteBtn.setText(tr("✏ تعديل الملاحظة"));
            card.addView(detailsW);
            expandW.setOnClickListener(v->{haptic(v);
                boolean open=detailsW.getVisibility()!=View.VISIBLE;
                detailsW.setVisibility(open?View.VISIBLE:View.GONE);
                expandW.setText(tr(open?"إخفاء ▴":"التفاصيل ▾"));});
            top.setOnClickListener(v->expandW.performClick());
            wkCards.add(card);wkNames.add(name);
            String q1=wkSearch.getText().toString().trim().toLowerCase(Locale.US);
            if(!q1.isEmpty()&&!name.toLowerCase(Locale.US).contains(q1))card.setVisibility(View.GONE);
            body.addView(card);
        },null);
    }
    void showExamSection(LinearLayout body,List<String> students){
        LinearLayout head=card();
        head.addView(tv("📝 درجات الكويز والاختبار النهائي",17,C_TEXT,true));
        head.addView(tv("كل فصل دراسي منفصل: ميدتيرمان، وكل ميدتيرم كويزان واختبار نهائي واحد",13,C_MUTED,false));
        head.addView(tvRaw(termLabel(stuTerm),15,accentText(BLUE),true));
        LinearLayout r2=rowL();
        for(int m=1;m<=2;m++){final int mm=m;
            Button b=stuMidterm==m?primaryBtn("ميدتيرم "+m,TEAL):ghostBtn("ميدتيرم "+m,TEAL);
            b.setSingleLine(false);b.setEllipsize(null);b.setMinHeight(dp(54));
            {LinearLayout.LayoutParams mbp=new LinearLayout.LayoutParams(0,dp(54),1);
             mbp.setMargins(dp(4),dp(6),dp(4),dp(6));b.setLayoutParams(mbp);}
            b.setOnClickListener(v->{if(stuMidterm!=mm){stuMidterm=mm;stuUndoStack.clear();showTabInPlace();}});
            r2.addView(b);}
        head.addView(r2);
        org.json.JSONObject rec=examRecord(stuTerm,stuMidterm,false);
        head.addView(tv("درجة كل كويز من ٢٠، ودرجة الاختبار النهائي من ٤٠",14,accentText(TEAL),true));
        stuUndoBtn=ghostBtn("↩ تراجع",PURPLE);
        stuUndoBtn.setEnabled(!stuUndoStack.isEmpty());
        head.addView(tv("اضغط بطاقة الطالب لإدخال درجاته، أو استخدم «إدخال سريع» من زر ⚡ في الشريط العلوي لإدخال درجات الفصل بالتسلسل.",12,C_MUTED,false));
        EditText exSearch=input("🔍 بحث عن طالب");head.addView(exSearch);stuSearchInput=exSearch;
        setStuActionBar(stuClass+"  •  "+tr("📝 درجات الاختبارات"),new Button[]{
            stuBarBtn("⌨️ إدخال سريع",BLUE,()->quickGradeDialog(students)),
            stuBarBtn("📋 التقرير",PURPLE,()->sectionReportDialog(2)),
            stuBarBtn("🔍 بحث",TEAL,()->focusStuSearch()),
            stuBarBtn("↩ تراجع",PURPLE,()->{undoLastStu();showTabInPlace();})});
        body.addView(head);
        final List<LinearLayout> exCards=new ArrayList<>();final List<String> exNames=new ArrayList<>();
        exSearch.addTextChangedListener(new TextWatcher(){
            public void afterTextChanged(Editable e){String q=e.toString().trim().toLowerCase(Locale.US);
                for(int i=0;i<exCards.size();i++)exCards.get(i).setVisibility(
                    q.isEmpty()||exNames.get(i).toLowerCase(Locale.US).contains(q)?View.VISIBLE:View.GONE);}
            public void beforeTextChanged(CharSequence a,int b,int c,int d){}
            public void onTextChanged(CharSequence a,int b,int c,int d){}});
        String[] labels={"كويز ١ /٢٠","كويز ٢ /٢٠","الاختبار النهائي /٤٠"};
        String[] fields={"quiz1","quiz2","final"};
        buildStuCardsChunked(students.size(),i->{
            int idx=i+1;final String name=students.get(i);final String n=name;
            LinearLayout card=card();card.setElevation(dp(1));
            LinearLayout topE=rowL();
            {TextView nm=tvRaw(idx+". "+n,17,C_TEXT,true);nm.setSingleLine(false);topE.addView(nm,new LinearLayout.LayoutParams(0,-2,1));}
            topE.addView(studentReportBtn(name));
            Button expandE=ghostBtn("التفاصيل ▾",BLUE);
            expandE.setLayoutParams(new LinearLayout.LayoutParams(dp(92),dp(50)));
            topE.addView(expandE);card.addView(topE);
            TextView sum=tvRaw(examCardSummary(name),14,statusColorPercent(midtermAvg(name,stuTerm,stuMidterm)),true);
            card.addView(sum);
            LinearLayout detailsE=col();detailsE.setVisibility(View.GONE);
            LinearLayout row=rowL();
            for(int f=0;f<3;f++){
                final String field=fields[f];
                LinearLayout cell=col();
                TextView elab=tv(labels[f],13,C_MUTED,true);elab.setSingleLine(false);
                elab.setGravity(Gravity.CENTER);cell.addView(elab);
                double cur=examScore(rec,n,field);
                EditText e=input("—");e.setText(cur<0?"":trimNum(cur));
                e.setInputType(InputType.TYPE_CLASS_NUMBER|InputType.TYPE_NUMBER_FLAG_DECIMAL);
                e.setGravity(Gravity.CENTER);e.setMinHeight(dp(54));e.setTextSize(17*fontScale);
                e.setTextColor(cur<0?C_TEXT:statusColorScore(cur,field.equals("final")?40:20));
                e.addTextChangedListener(new TextWatcher(){
                    public void afterTextChanged(Editable ed){
                        String t=ed.toString().trim();
                        if(t.isEmpty()){examPut(name,field,-1);}
                        else{try{examPut(name,field,Double.parseDouble(t));}catch(Exception ignored){return;}}
                        sum.setText(examCardSummary(name));
                        sum.setTextColor(statusColorPercent(midtermAvg(name,stuTerm,stuMidterm)));
                        String tt=ed.toString().trim();
                        try{e.setTextColor(tt.isEmpty()?C_TEXT:statusColorScore(Double.parseDouble(tt),field.equals("final")?40:20));}catch(Exception ignored){}}
                    public void beforeTextChanged(CharSequence s,int a,int b,int c){}
                    public void onTextChanged(CharSequence s,int a,int b,int c){}});
                cell.addView(e);
                row.addView(cell,new LinearLayout.LayoutParams(0,-2,1));
            }
            detailsE.addView(row);
            card.addView(detailsE);
            expandE.setOnClickListener(v->{haptic(v);
                boolean open=detailsE.getVisibility()!=View.VISIBLE;
                detailsE.setVisibility(open?View.VISIBLE:View.GONE);
                expandE.setText(tr(open?"إخفاء ▴":"التفاصيل ▾"));});
            topE.setOnClickListener(v->expandE.performClick());
            exCards.add(card);exNames.add(name);
            String q2=exSearch.getText().toString().trim().toLowerCase(Locale.US);
            if(!q2.isEmpty()&&!name.toLowerCase(Locale.US).contains(q2))card.setVisibility(View.GONE);
            body.addView(card);
        },null);
    }
    String examCardSummary(String name){
        double mid=midtermAvg(name,stuTerm,stuMidterm);
        return tr("الميدتيرم ")+(mid<0?"—":String.format(Locale.US,"%.1f%%",mid))
            +tr("  •  متوسط الفصل ")+examAvgText(name,stuTerm);
    }
    /** سحب بطاقة الطالب: يمينًا = حاضر ✓، يسارًا = غائب × (اتجاه فيزيائي واضح في RTL وLTR) */
    void attachSwipe(View card,String name,Button att){
        final float[] start=new float[2]; final boolean[] swiping=new boolean[1];
        card.setOnTouchListener((v,ev)->{
            if(ev.getAction()==MotionEvent.ACTION_DOWN){
                start[0]=ev.getRawX();start[1]=ev.getRawY();swiping[0]=false;return false;}
            if(ev.getAction()==MotionEvent.ACTION_MOVE){
                float dx=ev.getRawX()-start[0],dy=ev.getRawY()-start[1];
                if(Math.abs(dx)>dp(14)&&Math.abs(dx)>Math.abs(dy)*1.6f){
                    swiping[0]=true;
                    v.getParent().requestDisallowInterceptTouchEvent(true);
                    v.setTranslationX(Math.max(-dp(90),Math.min(dp(90),dx*0.55f)));
                    v.setAlpha(1f-Math.min(0.35f,Math.abs(dx)/dp(320)));
                    return true;
                }
                return false;}
            if(ev.getAction()==MotionEvent.ACTION_UP||ev.getAction()==MotionEvent.ACTION_CANCEL){
                float dx=ev.getRawX()-start[0];
                boolean was=swiping[0];swiping[0]=false;
                v.animate().translationX(0).alpha(1f).setDuration(180).start();
                if(was&&Math.abs(dx)>dp(64)){
                    haptic(v);pushUndo("حضور وغياب",0);
                    org.json.JSONObject rr=studentRecord(true);
                    int nm=dx>0?0:1;
                    attPut(rr,name,nm);styleAttButton(att,nm,name);refreshStudentSummary();
                    if(stuAbsentOnly||stuSort==2)applyStuFilterSort();
                    Toast.makeText(this,name+(dx>0?tr(" ✓ حاضر"):tr(" × غائب")),Toast.LENGTH_SHORT).show();
                    if(nm==1)ticker.postDelayed(()->checkRepeatedAbsence(name),350);
                    return true;
                }
                return was;}
            return false;});
    }
    String trimNum(double v){
        return v==Math.rint(v)?String.valueOf((long)v):String.format(Locale.US,"%.1f",v);
    }
    void newClassDialog(){
        LinearLayout form=col();form.setLayoutDirection(dir());form.setPadding(dp(20),dp(10),dp(20),dp(10));
        EditText name=field(form,"اسم الفصل (مثال: 11A)","");
        dlgBuilder().setTitle(tr("＋ فصل جديد")).setView(form)
            .setPositiveButton(tr("إضافة"),(d,w)->{
                String n=name.getText().toString().trim();
                if(n.isEmpty()){Toast.makeText(this,tr("اكتب اسم الفصل"),Toast.LENGTH_SHORT).show();return;}
                if(Store.students(this,n).isEmpty())Store.saveStudents(this,n,new ArrayList<>());
                stuClass=n;showTabInPlace();
                Toast.makeText(this,tr("أُضيف الفصل ")+n,Toast.LENGTH_SHORT).show();})
            .setNegativeButton(tr("إلغاء"),null).show();
    }
    void addStudentDialog(){
        if(stuClass.isEmpty()||stuClass.equals("—")){
            Toast.makeText(this,tr("اختر فصلًا أولًا"),Toast.LENGTH_LONG).show();return;}
        LinearLayout form=col();form.setLayoutDirection(dir());form.setPadding(dp(20),dp(10),dp(20),dp(10));
        EditText name=field(form,"اسم الطالب","");
        dlgBuilder().setTitle(tr("＋ إضافة طالب — "+stuClass)).setView(form)
            .setPositiveButton(tr("إضافة"),(d,w)->{
                String n=name.getText().toString().trim();
                if(n.isEmpty())return;
                List<String> list=Store.students(this,stuClass);
                if(!list.contains(n)){list.add(n);Store.saveStudents(this,stuClass,list);}
                showTabInPlace();})
            .setNegativeButton(tr("إلغاء"),null).show();
    }
    void importStudentNamesChooser(){
        LinearLayout box=col();box.setLayoutDirection(dir());box.setPadding(dp(20),dp(14),dp(20),dp(8));
        LinearLayout hero=col();hero.setBackground(grad(GREEN,PURPLE));hero.setPadding(dp(18),dp(16),dp(18),dp(16));
        hero.addView(tv("استيراد أسماء الطلاب",21,Color.WHITE,true));
        hero.addView(tv("صوّر قائمة الطلاب أو اختر صورة أو ملف PDF أو ملف Excel بورقة لكل فصل، وستعاين كل الأسماء المستخرجة وتعدّلها وتختار الفصل قبل الحفظ",13,Color.argb(235,255,255,255),false));
        box.addView(hero);
        box.addView(wizardHeader(1));
        final AlertDialog[] dlg=new AlertDialog[1];
        String[][] opts={
            {"📷","الكاميرا","صوّر قائمة أسماء الطلاب الآن بإضاءة جيدة ودون ميل"},
            {"🖼","صورة مخزنة في الجهاز","اختر صورة قائمة الطلاب من المعرض أو الملفات"},
            {"📄","ملف PDF","استورد قائمة الطلاب بصيغة PDF (نص أو صورة)"},
            {"📝","ملف نصي / CSV","استورد الأسماء من ملف نصي، اسم في كل سطر"},
            {"📊","ملف Excel","استورد من ملف Excel ‏(xlsx / xls) — كل ورقة فصل واسم الورقة اسم الفصل"}};
        int[] cols={GREEN,TEAL,ORANGE,PURPLE,BLUE};
        for(int i=0;i<opts.length;i++){
            final int idx=i;
            LinearLayout c=card();c.setPadding(dp(16),dp(14),dp(16),dp(14));
            LinearLayout r=rowL();
            TextView ic=tv(opts[i][0],26,cols[i],true);ic.setGravity(Gravity.CENTER);
            ic.setBackground(round(Color.argb(dark?70:28,Color.red(cols[i]),Color.green(cols[i]),Color.blue(cols[i])),16));
            r.addView(ic,new LinearLayout.LayoutParams(dp(56),dp(56)));
            LinearLayout texts=col();texts.setPaddingRelative(dp(14),0,0,0);
            texts.addView(tv(opts[i][1],18,C_TEXT,true));
            texts.addView(tv(opts[i][2],13,C_MUTED,false));
            r.addView(texts,new LinearLayout.LayoutParams(0,-2,1));
            r.addView(tv("‹",26,cols[i],true));
            c.addView(r);
            c.setOnClickListener(v->{if(dlg[0]!=null)dlg[0].dismiss();launchStudentNamesImport(idx);});
            box.addView(c);
        }
        box.addView(tv("بعد القراءة ستظهر معاينة قابلة للتعديل بعدد الأسماء، ولن يُحفظ شيء دون تأكيدك.",12,C_MUTED,false));
        ScrollView sv=new ScrollView(this);sv.addView(box);
        dlg[0]=dlgBuilder().setView(sv).setNegativeButton(tr("إلغاء"),null).create();
        dlg[0].show();
    }
    void launchStudentNamesImport(int source){ // 0 كاميرا 1 صورة 2 PDF 3 نصي 4 Excel
        try{
            if(source==0){
                ContentValues cv=new ContentValues();
                cv.put(MediaStore.Images.Media.DISPLAY_NAME,"students-"+System.currentTimeMillis()+".jpg");
                cv.put(MediaStore.Images.Media.MIME_TYPE,"image/jpeg");
                if(Build.VERSION.SDK_INT>=29)cv.put(MediaStore.Images.Media.RELATIVE_PATH,"Pictures/schedule");
                cameraUri=getContentResolver().insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI,cv);
                Intent i=new Intent(MediaStore.ACTION_IMAGE_CAPTURE);
                if(cameraUri!=null)i.putExtra(MediaStore.EXTRA_OUTPUT,cameraUri);
                startActivityForResult(i,402);
            }else if(source==1){
                Intent i=new Intent(Intent.ACTION_GET_CONTENT);
                i.setType("image/*");i.addCategory(Intent.CATEGORY_OPENABLE);
                startActivityForResult(Intent.createChooser(i,tr("اختر صورة قائمة الطلاب")),403);
            }else if(source==2){
                Intent i=new Intent(Intent.ACTION_GET_CONTENT);
                i.setType("application/pdf");i.addCategory(Intent.CATEGORY_OPENABLE);
                startActivityForResult(Intent.createChooser(i,tr("اختر ملف قائمة الطلاب PDF")),404);
            }else if(source==3){
                Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);
                i.setType("*/*");
                i.putExtra(Intent.EXTRA_MIME_TYPES,new String[]{"text/plain","text/csv","text/comma-separated-values"});
                i.addCategory(Intent.CATEGORY_OPENABLE);
                startActivityForResult(i,401);
            }else{
                Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);
                i.setType("*/*");
                i.putExtra(Intent.EXTRA_MIME_TYPES,new String[]{
                    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                    "application/vnd.ms-excel","application/octet-stream"});
                i.addCategory(Intent.CATEGORY_OPENABLE);
                startActivityForResult(i,405);
            }
        }catch(Exception e){Toast.makeText(this,tr("تعذّر فتح الاختيار"),Toast.LENGTH_LONG).show();}
    }
    void importStudentNamesImage(Uri uri){
        ProgressDialog pd=ProgressDialog.show(this,tr("قراءة أسماء الطلاب"),tr("جارٍ قراءة الصورة واستخراج الأسماء…"),true,false);
        new Thread(()->{
            try{
                Bitmap bmp=decodeUri(uri);
                String text=OcrEngine.recognize(this,bmp);
                List<String> names=parseStudentNames(text);
                runOnUiThread(()->{pd.dismiss();previewStudentNames(names,text);});
            }catch(Exception e){
                runOnUiThread(()->{pd.dismiss();
                    dlgBuilder().setTitle(tr("تعذّرت القراءة"))
                        .setMessage(tr("حدث خطأ أثناء قراءة الصورة. جرّب صورة أوضح بإضاءة جيدة ودون ميل."))
                        .setPositiveButton(tr("حسنًا"),null).show();});
            }
        }).start();
    }
    void ocrStudentNames(Bitmap bmp){
        ProgressDialog pd=ProgressDialog.show(this,tr("قراءة أسماء الطلاب"),tr("جارٍ قراءة الصورة واستخراج الأسماء…"),true,false);
        new Thread(()->{
            try{
                String text=OcrEngine.recognize(this,bmp);
                List<String> names=parseStudentNames(text);
                runOnUiThread(()->{pd.dismiss();previewStudentNames(names,text);});
            }catch(Exception e){
                runOnUiThread(()->{pd.dismiss();Toast.makeText(this,tr("تعذّرت قراءة الصورة"),Toast.LENGTH_LONG).show();});
            }
        }).start();
    }
    void importStudentNamesPdf(Uri uri){
        ProgressDialog pd=ProgressDialog.show(this,tr("قراءة أسماء الطلاب"),tr("جارٍ قراءة ملف PDF واستخراج الأسماء…"),true,false);
        new Thread(()->{
            try{
                StringBuilder raw=new StringBuilder();
                List<String> names=new ArrayList<>();
                try{
                    List<List<AscParser.Word>> pages;
                    try(InputStream in=getContentResolver().openInputStream(uri)){pages=PdfText.extract(in);}
                    for(List<AscParser.Word> page:pages){
                        String text=wordsToLines(page);
                        raw.append(text).append("\n");
                        for(String n:parseStudentNames(text))if(!names.contains(n))names.add(n);
                    }
                }catch(Exception ignored){}
                if(names.isEmpty()){
                    // PDF بلا طبقة نص (أو قائمة قصيرة): نحوّل كل صفحة لصورة ونقرأها ضوئيًا
                    android.os.ParcelFileDescriptor fd=getContentResolver().openFileDescriptor(uri,"r");
                    android.graphics.pdf.PdfRenderer renderer=new android.graphics.pdf.PdfRenderer(fd);
                    for(int i=0;i<renderer.getPageCount();i++){
                        android.graphics.pdf.PdfRenderer.Page pg=renderer.openPage(i);
                        int scale=Math.max(2,Math.min(4,2400/Math.max(1,pg.getWidth())));
                        Bitmap bmp=Bitmap.createBitmap(pg.getWidth()*scale,pg.getHeight()*scale,Bitmap.Config.ARGB_8888);
                        bmp.eraseColor(Color.WHITE);
                        pg.render(bmp,null,null,android.graphics.pdf.PdfRenderer.Page.RENDER_MODE_FOR_PRINT);
                        pg.close();
                        String text=OcrEngine.recognize(this,bmp);
                        raw.append(text).append("\n");
                        for(String n:parseStudentNames(text))if(!names.contains(n))names.add(n);
                        bmp.recycle();
                    }
                    renderer.close();fd.close();
                }
                final List<String> result=names;final String rawText=raw.toString();
                runOnUiThread(()->{pd.dismiss();previewStudentNames(result,rawText);});
            }catch(Exception e){
                runOnUiThread(()->{pd.dismiss();
                    dlgBuilder().setTitle(tr("تعذّرت قراءة PDF"))
                        .setMessage(tr("لم نتمكن من قراءة هذا الملف. جرّب ملف PDF أصلي أو صورة مطبوعة واضحة للقائمة."))
                        .setPositiveButton(tr("حسنًا"),null).show();});
            }
        }).start();
    }
    /** كلمات PDF بإحداثيات -> أسطر مرتبة من الأعلى، والكلمات داخل السطر بترتيبها البصري */
    String wordsToLines(List<AscParser.Word> words){
        List<AscParser.Word> sorted=new ArrayList<>(words);
        Collections.sort(sorted,(a,b)->{
            double dy=a.cy()-b.cy();
            if(Math.abs(dy)>Math.max(a.h,b.h)*0.6)return dy<0?-1:1;
            return Double.compare(a.cx(),b.cx());
        });
        StringBuilder sb=new StringBuilder();
        List<AscParser.Word> line=new ArrayList<>();
        double lineY=Double.NaN;
        for(AscParser.Word w:sorted){
            if(!line.isEmpty()&&Math.abs(w.cy()-lineY)>Math.max(w.h,10)*0.6){
                appendWordLine(sb,line);line.clear();
            }
            if(line.isEmpty())lineY=w.cy();
            line.add(w);
        }
        if(!line.isEmpty())appendWordLine(sb,line);
        return sb.toString();
    }
    void appendWordLine(StringBuilder sb,List<AscParser.Word> line){
        Collections.sort(line,(a,b)->Double.compare(a.cx(),b.cx()));
        AscParser.Word prev=null;
        for(AscParser.Word w:line){
            if(prev!=null){
                double gap=w.x-(prev.x+prev.w);
                sb.append(gap>Math.max(28,prev.h*2.2)?" | ":" ");
            }
            sb.append(w.text);prev=w;
        }
        sb.append("\n");
    }
    /** تنظيف اسم مرشح: إزالة الترقيم والأرقام والرموز، وإبقاء الحروف والمسافات */
    String cleanStudentName(String s){
        if(s==null)return "";
        String n=s.replaceAll("[\\u200E\\u200F\\u202A-\\u202E]"," ").trim();
        n=n.replaceAll("^[\\d٠-٩]+\\s*[.)\\-–—:：|/\\\\]*\\s*","");
        n=n.replaceAll("^[-–—•·*✓×✔✗]+\\s*","");
        n=n.replaceAll("[0-9٠-٩]"," ");
        n=n.replaceAll("[^\\p{L}\\s'’\\-]"," ");
        n=n.replaceAll("\\s+"," ").trim();
        n=n.replaceAll("^-+|-+$","").trim();
        return n;
    }
    boolean isNameHeader(String n){
        String low=n.toLowerCase(Locale.ROOT);
        String[] bad={"الاسم","اسم الطالب","اسماء الطلاب","أسماء الطلاب","قائمة الطلاب","قائمة","الفصل","الصف","المدرسة","الحضور","الغياب","المشاركة","المشاركات","الواجب","الدرجة","الدرجات","الاختبار","التاريخ","اليوم","المادة","المعلم","المشرف","رقم","مسلسل","حاضر","غائب","name","student","students","class","grade","attendance","absence","participation","homework","score","test","date","subject","teacher","school","no","number","list"};
        for(String b:bad)if(low.equals(b))return true;
        // سطر عنوان مركب مثل: قائمة أسماء طلاب الفصل / Student Names List
        if(low.contains("قائمة")&&(low.contains("طلاب")||low.contains("أسماء")||low.contains("اسماء")))return true;
        if(low.contains("student")&&(low.contains("list")||low.contains("name")))return true;
        return false;
    }
    /** استخراج أسماء من نص OCR/PDF/نصي: سطر لكل طالب، مع تخطي العناوين والأرقام والتكرار */
    List<String> parseStudentNames(String text){
        List<String> out=new ArrayList<>();
        Set<String> seen=new HashSet<>();
        if(text==null)return out;
        for(String rawLine:text.split("\\r?\\n")){
            String line=rawLine.trim();
            if(line.isEmpty())continue;
            // أعمدة الجدول: نفصل بـ | أو تاب أو فاصلة منقوطة أو مسافات واسعة
            String[] segs=line.split("\\||\\t|;|؛|\\s{3,}");
            List<String> cands=new ArrayList<>();
            for(String seg:segs){
                // عمود CSV: الاسم أول حقل عادة
                String first=seg.split(",")[0];
                String n=cleanStudentName(first);
                if(n.length()>=3&&n.replaceAll("\\s","").length()>=3&&!isNameHeader(n))cands.add(n);
            }
            if(cands.isEmpty())continue;
            // في سطر الجدول نأخذ أطول مقطع اسمًا (يتجاهل أعمدة قصيرة كالحالة)
            String best=cands.get(0);
            for(String c:cands)if(c.length()>best.length())best=c;
            // اسم الطالب عادة 2-5 كلمات؛ أطول من ذلك غالبًا سطر عنوان/ملاحظة
            int wc=best.split("\\s+").length;
            if(wc>6)continue;
            String key=best.toLowerCase(Locale.ROOT);
            if(seen.add(key))out.add(best);
        }
        return out;
    }
    void previewStudentNames(List<String> names,String rawText){
        if(names.isEmpty()){
            ScrollView sv=new ScrollView(this);
            TextView t=tv("لم نستخرج أسماء طلاب من هذا المصدر.\n\nنصائح: صورة مستقيمة بإضاءة جيدة، القائمة تملأ الصورة، وخط مطبوع أو واضح، واسم في كل سطر.\n\nالنص المقروء:\n"+(rawText==null||rawText.trim().isEmpty()?"(لا شيء)":rawText.trim()),15,C_TEXT,false);
            t.setPadding(dp(18),dp(12),dp(18),dp(12));sv.addView(t);
            dlgBuilder().setTitle(tr("نتيجة القراءة")).setView(sv)
                .setPositiveButton(tr("حسنًا"),null).show();
            return;
        }
        LinearLayout box=col();box.setLayoutDirection(dir());box.setPadding(dp(18),dp(10),dp(18),dp(10));
        box.addView(wizardHeader(2));
        TextView count=tv("",16,accentText(GREEN),true);box.addView(count);
        box.addView(tv("راجع كل الأسماء المستخرجة وصحّح أي اسم أو احذف سطره قبل الحفظ (اسم في كل سطر):",13,C_MUTED,false));
        EditText namesEd=new EditText(this);
        namesEd.setText(String.join("\n",names));
        namesEd.setSingleLine(false);namesEd.setMinLines(Math.min(12,Math.max(4,names.size())));
        namesEd.setGravity(Gravity.START|Gravity.TOP);
        namesEd.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
        namesEd.setTextColor(C_TEXT);namesEd.setHintTextColor(C_MUTED);namesEd.setTextSize(16);
        namesEd.setBackground(roundStroke(C_CARD,14,C_LINE));
        namesEd.setPadding(dp(14),dp(12),dp(14),dp(12));
        LinearLayout.LayoutParams nep=new LinearLayout.LayoutParams(-1,-2);
        nep.setMargins(0,dp(8),0,dp(8));namesEd.setLayoutParams(nep);
        box.addView(namesEd);
        Runnable updCount=()->{
            int n=parseStudentNames(namesEd.getText().toString()).size();
            count.setText(tr("عدد الأسماء المستخرجة: ")+n);
        };
        namesEd.addTextChangedListener(new TextWatcher(){
            public void afterTextChanged(Editable e){updCount.run();}
            public void beforeTextChanged(CharSequence s,int a,int b,int c){}
            public void onTextChanged(CharSequence s,int a,int b,int c){}});
        updCount.run();
        box.addView(tv("الفصل الذي ستُضاف إليه الأسماء:",15,C_TEXT,true));
        List<String> cls=classesList();
        Spinner classSp=newSpinner();
        List<String> opts=new ArrayList<>(cls);
        if(opts.isEmpty())opts.add("—");
        classSp.setAdapter(spinnerAdapter(opts));
        int idx=opts.indexOf(stuClass);if(idx>=0)classSp.setSelection(idx);
        box.addView(classSp);
        EditText newClass=field(box,"أو اكتب اسم فصل جديد (مثال: 11A)","");
        CheckBox replace=styledCheckBox();
        replace.setText(tr("استبدال قائمة طلاب الفصل الحالية (بدل الإضافة إليها)"));
        replace.setTextColor(C_TEXT);replace.setTextSize(14);
        box.addView(replace);
        ScrollView sv=new ScrollView(this);sv.addView(box);
        AlertDialog dlg=dlgBuilder()
            .setTitle(tr("معاينة أسماء الطلاب ("+names.size()+")")).setView(sv)
            .setPositiveButton(tr("التالي: الملخص"),null)
            .setNegativeButton(tr("إلغاء"),null).create();
        dlg.setOnShowListener(d->dlg.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            List<String> finalNames=parseStudentNames(namesEd.getText().toString());
            if(finalNames.isEmpty()){
                Toast.makeText(this,tr("لا أسماء للحفظ — اكتب اسمًا واحدًا على الأقل"),Toast.LENGTH_LONG).show();return;}
            String target=newClass.getText().toString().trim();
            if(target.isEmpty()){
                Object sel=classSp.getSelectedItem();
                target=sel==null?"":sel.toString().trim();
            }
            if(target.isEmpty()||target.equals("—")){
                Toast.makeText(this,tr("اختر فصلًا أو اكتب اسم فصل جديد"),Toast.LENGTH_LONG).show();return;}
            final String targetF=target;
            List<String> existingNames=Store.students(this,targetF);
            Set<String> existingSet=new HashSet<>();
            for(String x:existingNames)existingSet.add(x.toLowerCase(Locale.ROOT));
            int newCount=0;
            for(String n:finalNames)if(replace.isChecked()||!existingSet.contains(n.toLowerCase(Locale.ROOT)))newCount++;
            String stuSum=tr("• أسماء في المعاينة: ")+finalNames.size()+"\n"
                +tr("• الفصل المستهدف: ")+targetF+"\n"
                +tr("• طلاب الفصل حاليًا: ")+existingNames.size()+"\n"
                +(replace.isChecked()
                    ?tr("• الوضع: استبدال القائمة الحالية (سيُطلب تأكيد حذف إضافي)")+"\n"
                    :tr("• الوضع: إضافة إلى القائمة الحالية")+"\n")
                +tr("• أسماء جديدة ستُحفظ: ")+newCount+"\n"
                +tr("• مكررة ستُتخطى: ")+(finalNames.size()-newCount);
            Runnable[] doSaveRef=new Runnable[1];
            doSaveRef[0]=()->{
            if(replace.isChecked()&&!Store.students(this,targetF).isEmpty()
                &&!Boolean.TRUE.equals(dlg.getWindow()==null?null:dlg.getWindow().getDecorView().getTag())){
                confirmDelete("تأكيد استبدال قائمة الطلاب",
                    "سيُستبدل طلاب فصل "+targetF+" الحاليون ("+Store.students(this,targetF).size()+" طالبًا) بالأسماء الجديدة، وستُحذف القائمة القديمة. هل تتابع؟",
                    ()->{if(dlg.getWindow()!=null)dlg.getWindow().getDecorView().setTag(Boolean.TRUE);
                        doSaveRef[0].run();});
                return;}
            List<String> list=replace.isChecked()?new ArrayList<>():Store.students(this,targetF);
            Set<String> seen=new HashSet<>();
            for(String x:list)seen.add(x.toLowerCase(Locale.ROOT));
            int added=0,skipped=0;
            for(String n:finalNames){
                if(seen.add(n.toLowerCase(Locale.ROOT))){list.add(n);added++;}
                else skipped++;
            }
            Store.saveStudents(this,targetF,list);
            stuClass=targetF;showTabInPlace();dlg.dismiss();
            Toast.makeText(this,tr("استُورد ")+added+tr(" اسمًا إلى ")+targetF
                +(skipped>0?tr(" — وتخطينا ")+skipped+tr(" مكررًا موجودًا أصلًا"):""),Toast.LENGTH_LONG).show();
            };
            importSummaryDialog(stuSum,doSaveRef[0]);
        }));
        dlg.show();
    }
    void importStudentNames(Uri uri){
        try{
            StringBuilder sb=new StringBuilder();
            try(InputStream in=getContentResolver().openInputStream(uri)){
                byte[] buf=new byte[8192];int r;
                while((r=in.read(buf))>0)sb.append(new String(buf,0,r,"UTF-8"));
            }
            previewStudentNames(parseStudentNames(sb.toString()),sb.toString());
        }catch(Exception e){
            Toast.makeText(this,tr("تعذّر قراءة ملف الأسماء"),Toast.LENGTH_LONG).show();}
    }
void importStudentNamesExcel(Uri uri){
        ProgressDialog pd=ProgressDialog.show(this,tr("قراءة أسماء الطلاب"),tr("جارٍ قراءة ملف Excel واستخراج الأسماء من كل ورقة…"),true,false);
        new Thread(()->{
            try{
                List<ExcelImport.Sheet> sheets;
                try(InputStream in=getContentResolver().openInputStream(uri)){sheets=ExcelImport.parse(in);}
                runOnUiThread(()->{pd.dismiss();previewExcelImport(sheets);});
            }catch(Exception e){
                runOnUiThread(()->{pd.dismiss();
                    dlgBuilder().setTitle(tr("تعذّرت قراءة Excel"))
                        .setMessage(tr("لم نتمكن من قراءة هذا الملف. تأكد أنه ملف Excel ‏(xlsx أو xls) وفيه ورقة لكل فصل وعمود لأسماء الطلاب."))
                        .setPositiveButton(tr("حسنًا"),null).show();});
            }
        }).start();
    }
    /** معاينة Excel: كل ورقة فصل — عدد الأسماء، تعديلها، وربط الورقة بفصل موجود أو جديد */
    void previewExcelImport(List<ExcelImport.Sheet> sheets){
        int total=0; for(ExcelImport.Sheet sh:sheets) total+=sh.names.size();
        if(sheets.isEmpty()||total==0){
            dlgBuilder().setTitle(tr("نتيجة القراءة"))
                .setMessage(tr("لم نستخرج أسماء طلاب من هذا الملف. تأكد أن كل ورقة لفصل واحد وفيه عمود «اسم الطالب» واسم في كل سطر."))
                .setPositiveButton(tr("حسنًا"),null).show();
            return;
        }
        LinearLayout box=col();box.setLayoutDirection(dir());box.setPadding(dp(18),dp(10),dp(18),dp(10));
        box.addView(wizardHeader(2));
        TextView summary=tv("",16,accentText(GREEN),true);box.addView(summary);
        box.addView(tv("كل ورقة في الملف فصل. راجع أسماء كل ورقة وعدّلها، واختر الفصل الذي ستُضاف إليه (اسم الورقة افتراضيًا)، وألغِ تحديد أي ورقة لا تريده:",13,C_MUTED,false));
        List<String> existing=classesList();
        final List<CheckBox> checks=new ArrayList<>();
        final List<Spinner> spinners=new ArrayList<>();
        final List<EditText> editors=new ArrayList<>();
        final List<TextView> counts=new ArrayList<>();
        Runnable updSummary=()->{
            int sh2=0,nm=0;
            for(int i=0;i<sheets.size();i++) if(checks.get(i).isChecked()){
                sh2++; nm+=parseStudentNames(editors.get(i).getText().toString()).size();}
            summary.setText(tr("سيُستورد ")+nm+tr(" اسمًا من ")+sh2+tr(" ورقة"));
        };
        for(ExcelImport.Sheet sh:sheets){
            LinearLayout c=card();c.setPadding(dp(16),dp(12),dp(16),dp(12));
            LinearLayout head=rowL();
            CheckBox cb=styledCheckBox();
            cb.setChecked(!sh.names.isEmpty());
            cb.setText(tr("ورقة «")+sh.name+"»");
            cb.setTextColor(C_TEXT);cb.setTextSize(17);
            head.addView(cb,new LinearLayout.LayoutParams(0,-2,1));
            TextView cnt=tv("",14,accentText(GREEN),true);head.addView(cnt);
            c.addView(head);
            c.addView(tv("الفصل الذي ستُضاف إليه أسماء هذا الورقة:",13,C_MUTED,false));
            List<String> opts=new ArrayList<>(existing);
            String match=null;
            for(String ex:existing) if(ex.equalsIgnoreCase(sh.name.trim())) match=ex;
            if(match==null&&!sh.name.trim().isEmpty()) opts.add(0,sh.name.trim());
            if(opts.isEmpty()) opts.add("—");
            Spinner sp=newSpinner();sp.setAdapter(spinnerAdapter(opts));
            int sel=opts.indexOf(match!=null?match:sh.name.trim());
            if(sel>=0) sp.setSelection(sel);
            c.addView(sp);
            EditText ed=new EditText(this);
            ed.setText(String.join("\n",sh.names));
            ed.setSingleLine(false);ed.setMinLines(Math.min(8,Math.max(2,sh.names.size())));
            ed.setGravity(Gravity.START|Gravity.TOP);
            ed.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
            ed.setTextColor(C_TEXT);ed.setHintTextColor(C_MUTED);ed.setTextSize(15);
            ed.setBackground(roundStroke(C_CARD,14,C_LINE));
            ed.setPadding(dp(12),dp(10),dp(12),dp(10));
            LinearLayout.LayoutParams ep=new LinearLayout.LayoutParams(-1,-2);
            ep.setMargins(0,dp(8),0,dp(4));ed.setLayoutParams(ep);
            c.addView(ed);
            Runnable updCnt=()->cnt.setText(parseStudentNames(ed.getText().toString()).size()+tr(" اسمًا"));
            ed.addTextChangedListener(new TextWatcher(){
                public void afterTextChanged(Editable e){updCnt.run();updSummary.run();}
                public void beforeTextChanged(CharSequence s,int a,int b,int cc){}
                public void onTextChanged(CharSequence s,int a,int b,int cc){}});
            cb.setOnCheckedChangeListener((v,checked)->updSummary.run());
            updCnt.run();
            checks.add(cb);spinners.add(sp);editors.add(ed);counts.add(cnt);
            box.addView(c);
        }
        CheckBox replace=styledCheckBox();
        replace.setText(tr("استبدال قائمة طلاب كل فصل حالية (بدل الإضافة إليها)"));
        replace.setTextColor(C_TEXT);replace.setTextSize(14);
        box.addView(replace);
        updSummary.run();
        ScrollView sv=new ScrollView(this);sv.addView(box);
        AlertDialog dlg=dlgBuilder()
            .setTitle(tr("معاينة Excel — ")+sheets.size()+tr(" ورقة، ")+total+tr(" اسمًا")).setView(sv)
            .setPositiveButton(tr("التالي: الملخص"),null)
            .setNegativeButton(tr("إلغاء"),null).create();
        dlg.setOnShowListener(d->dlg.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            StringBuilder xlSum=new StringBuilder();
            int xlSheets=0,xlNames=0;
            for(int i=0;i<sheets.size();i++){
                if(!checks.get(i).isChecked())continue;
                int n=parseStudentNames(editors.get(i).getText().toString()).size();
                Object sel0=spinners.get(i).getSelectedItem();
                String t0=sel0==null?"":sel0.toString().trim();
                if(n==0||t0.isEmpty()||t0.equals("—"))continue;
                xlSheets++;xlNames+=n;
                xlSum.append("• ").append(sheets.get(i).name).append(" ← ").append(t0)
                     .append(tr(": ")).append(n).append(tr(" اسمًا")).append("\n");}
            if(xlSheets==0){
                Toast.makeText(this,tr("لا أسماء للحفظ — حدّد ورقةًا واحدًا على الأقل فيه أسماء"),Toast.LENGTH_LONG).show();return;}
            String xlSummary=tr("• أوراق محددة: ")+xlSheets+tr(" من ")+sheets.size()+"\n"
                +tr("• إجمالي الأسماء في المعاينة: ")+xlNames+"\n"
                +(replace.isChecked()?tr("• الوضع: استبدال قوائم الفصول الحالية (سيُطلب تأكيد حذف إضافي)")
                                      :tr("• الوضع: إضافة إلى قوائم الفصول الحالية"))+"\n"+xlSum;
            Runnable[] doSaveRef=new Runnable[1];
            doSaveRef[0]=()->{
            if(replace.isChecked()&&!Boolean.TRUE.equals(dlg.getWindow()==null?null:dlg.getWindow().getDecorView().getTag())){
                boolean anyExisting=false;
                for(int i=0;i<sheets.size();i++)if(checks.get(i).isChecked()){
                    Object sel0=spinners.get(i).getSelectedItem();
                    String t0=sel0==null?"":sel0.toString().trim();
                    if(!t0.isEmpty()&&!Store.students(this,t0).isEmpty())anyExisting=true;}
                if(anyExisting){
                    confirmDelete("تأكيد استبدال قوائم الطلاب",
                        "ستُستبدل قوائم طلاب الفصول المحددة الحالية بأسماء Excel، وستُحذف القوائم القديمة. هل تتابع؟",
                        ()->{if(dlg.getWindow()!=null)dlg.getWindow().getDecorView().setTag(Boolean.TRUE);
                            doSaveRef[0].run();});
                    return;}}
            int added=0,skipped=0,usedSheets=0;String firstTarget="";
            for(int i=0;i<sheets.size();i++){
                if(!checks.get(i).isChecked()) continue;
                List<String> finalNames=parseStudentNames(editors.get(i).getText().toString());
                if(finalNames.isEmpty()) continue;
                Object sel=spinners.get(i).getSelectedItem();
                String target=sel==null?"":sel.toString().trim();
                if(target.isEmpty()||target.equals("—")) continue;
                List<String> list=replace.isChecked()?new ArrayList<>():Store.students(this,target);
                Set<String> seen=new HashSet<>();
                for(String x:list) seen.add(x.toLowerCase(Locale.ROOT));
                for(String n:finalNames){
                    if(seen.add(n.toLowerCase(Locale.ROOT))){list.add(n);added++;}
                    else skipped++;
                }
                Store.saveStudents(this,target,list);
                usedSheets++; if(firstTarget.isEmpty()) firstTarget=target;
            }
            if(usedSheets==0){
                Toast.makeText(this,tr("لا أسماء للحفظ — حدّد ورقةًا واحدًا على الأقل فيه أسماء"),Toast.LENGTH_LONG).show();return;}
            stuClass=firstTarget;showTabInPlace();dlg.dismiss();
            Toast.makeText(this,tr("استُورد ")+added+tr(" اسمًا من ")+usedSheets+tr(" ورقة")
                +(skipped>0?tr(" — وتخطينا ")+skipped+tr(" مكررًا موجودًا أصلًا"):""),Toast.LENGTH_LONG).show();
            };
            importSummaryDialog(xlSummary,doSaveRef[0]);
        }));
        dlg.show();
    }
    void studentGradeDialog(String name,TextView gradeTv){
        LinearLayout form=col();form.setLayoutDirection(dir());form.setPadding(dp(20),dp(10),dp(20),dp(10));
        EditText title=field(form,"اسم الاختبار (مثال: اختبار قصير 1)","");
        EditText subject=field(form,"المادة",stuSubject);
        EditText maxF=field(form,"الدرجة الكاملة (مثال: 10)","10");
        maxF.setInputType(InputType.TYPE_CLASS_NUMBER|InputType.TYPE_NUMBER_FLAG_DECIMAL);
        EditText score=field(form,"درجة الطالب","");
        score.setInputType(InputType.TYPE_CLASS_NUMBER|InputType.TYPE_NUMBER_FLAG_DECIMAL);
        ScrollView sv=new ScrollView(this);sv.addView(form);
        dlgBuilder().setTitle(tr("📝 درجة اختبار — ")+name).setView(sv)
            .setPositiveButton(tr("حفظ الدرجة"),(d,w)->{
                String t=title.getText().toString().trim();
                double max=10,sc=-1;
                try{max=Double.parseDouble(maxF.getText().toString().trim());}catch(Exception ignored){}
                try{sc=Double.parseDouble(score.getText().toString().trim());}catch(Exception ignored){}
                if(t.isEmpty()||max<=0||sc<0){
                    Toast.makeText(this,tr("اكتب اسم الاختبار والدرجة الكاملة ودرجة الطالب"),Toast.LENGTH_LONG).show();return;}
                pushUndo("درجة اختبار",2);
                try{
                    org.json.JSONObject o=new org.json.JSONObject();
                    o.put("id",System.currentTimeMillis());o.put("date",stuDate);
                    o.put("class",stuClass);o.put("title",t);
                    o.put("subject",subject.getText().toString().trim());o.put("max",max);
                    org.json.JSONObject scores=new org.json.JSONObject();scores.put(name,sc);
                    o.put("scores",scores);
                    org.json.JSONArray a=Store.jsonArray(this,"grades");a.put(o);
                    Store.putJsonArray(this,"grades",a);
                    if(gradeTv!=null)gradeTv.setText(gradeTextFor(name));
                    Toast.makeText(this,tr("حُفظت درجة ")+name+" ✅",Toast.LENGTH_LONG).show();
                }catch(Exception e){Toast.makeText(this,tr("تعذّر حفظ الدرجات"),Toast.LENGTH_LONG).show();}
            })
            .setNegativeButton(tr("إلغاء"),null).show();
    }


    /** إدخال سريع لدرجات الاختبارات: كيبورد أرقام كبير وزر التالي للطالب التالي */
    void quickGradeDialog(List<String> students){
        if(students.isEmpty())return;
        final String[] fields={"quiz1","quiz2","final"};
        final String[] labels={"كويز ١ /٢٠","كويز ٢ /٢٠","الاختبار النهائي /٤٠"};
        final int[] idx={0}, fld={0};
        final String[] buf={""};
        LinearLayout box=col();box.setLayoutDirection(dir());box.setPadding(dp(20),dp(12),dp(20),dp(8));
        TextView who=tvRaw("",20,C_TEXT,true);who.setGravity(Gravity.CENTER);box.addView(who);
        LinearLayout fRow=rowL();
        Button[] fBtns=new Button[3];
        for(int i=0;i<3;i++){final int fi=i;
            fBtns[i]=ghostBtn(labels[i],BLUE);fBtns[i].setSingleLine(false);
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,dp(52),1);
            lp.setMargins(dp(4),dp(6),dp(4),dp(6));fBtns[i].setLayoutParams(lp);
            fBtns[i].setOnClickListener(v->{fld[0]=fi;buf[0]="";refreshQuick(who,fBtns,idx,fld,buf,students,fields,labels);});
            fRow.addView(fBtns[i]);}
        box.addView(fRow);
        TextView disp=tvRaw("—",34,C_TEXT,true);disp.setGravity(Gravity.CENTER);
        disp.setBackground(roundStroke(C_CARD,16,C_LINE));disp.setPadding(dp(12),dp(10),dp(12),dp(10));
        box.addView(disp);
        final TextView dispRef=disp;
        String[][] keys={{"1","2","3"},{"4","5","6"},{"7","8","9"},{".","0","⌫"}};
        for(String[] kr:keys){
            LinearLayout kRow=rowL();
            for(String k:kr){
                Button kb=ghostBtn(k,TEAL);kb.setTextSize(24*fontScale);
                LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,dp(62),1);
                lp.setMargins(dp(4),dp(4),dp(4),dp(4));kb.setLayoutParams(lp);
                kb.setOnClickListener(v->{haptic(v);
                    if(k.equals("⌫")){if(!buf[0].isEmpty())buf[0]=buf[0].substring(0,buf[0].length()-1);}
                    else if(k.equals(".")){if(!buf[0].contains("."))buf[0]=buf[0].isEmpty()?"0.":buf[0]+".";}
                    else if(buf[0].replace(".","").length()<4)buf[0]+=k;
                    double max=fld[0]==2?40:20;
                    dispRef.setText(buf[0].isEmpty()?"—":buf[0]);
                    try{dispRef.setTextColor(buf[0].isEmpty()?C_TEXT:statusColorScore(Double.parseDouble(buf[0]),max));}
                    catch(Exception ignored){dispRef.setTextColor(C_TEXT);}});
                kRow.addView(kb);}
            box.addView(kRow);}
        LinearLayout nav=rowL();
        Button prevB=ghostBtn("◀ السابق",PURPLE);
        Button skipB=ghostBtn("تخطي",ORANGE);
        Button nextB=primaryBtn("التالي ▶",GREEN);
        for(Button b:new Button[]{prevB,skipB,nextB}){b.setSingleLine(false);b.setMinHeight(dp(56));
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,dp(56),1);
            lp.setMargins(dp(4),dp(8),dp(4),dp(4));b.setLayoutParams(lp);}
        nav.addView(prevB);nav.addView(skipB);nav.addView(nextB);box.addView(nav);
        box.addView(tv("اكتب الدرجة ثم «التالي» لحفظها والانتقال للطالب التالي. لا يُحفظ شيء دون ضغطك.",12,C_MUTED,false));
        AlertDialog dlg=dlgBuilder()
            .setTitle(tr("⌨️ إدخال سريع للدرجات")+" — "+stuClass+" — "+termLabel(stuTerm)+tr(" — ميدتيرم ")+stuMidterm)
            .setView(box)
            .setPositiveButton(tr("تم"),(d,w)->showTabInPlace())
            .setNegativeButton(tr("إلغاء"),(d,w)->showTabInPlace())
            .create();
        Runnable saveCur=()->{
            if(buf[0].isEmpty())return;
            try{double v=Double.parseDouble(buf[0]);
                pushUndo("درجات الاختبارات",2);
                examPut(students.get(idx[0]),fields[fld[0]],v);}catch(Exception ignored){}};
        prevB.setOnClickListener(v->{if(idx[0]>0){saveCur.run();idx[0]--;buf[0]="";
            dispRef.setText("—");refreshQuick(who,fBtns,idx,fld,buf,students,fields,labels);}});
        skipB.setOnClickListener(v->{buf[0]="";dispRef.setText("—");
            if(idx[0]<students.size()-1)idx[0]++;
            refreshQuick(who,fBtns,idx,fld,buf,students,fields,labels);});
        nextB.setOnClickListener(v->{haptic(v);saveCur.run();buf[0]="";dispRef.setText("—");
            if(idx[0]<students.size()-1){idx[0]++;
                refreshQuick(who,fBtns,idx,fld,buf,students,fields,labels);}
            else{Toast.makeText(this,tr("وصلت لآخر طالب ✅"),Toast.LENGTH_SHORT).show();
                dlg.dismiss();showTabInPlace();}});
        refreshQuick(who,fBtns,idx,fld,buf,students,fields,labels);
        dlg.show();
    }
    void refreshQuick(TextView who,Button[] fBtns,int[] idx,int[] fld,String[] buf,
                      List<String> students,String[] fields,String[] labels){
        String name=students.get(idx[0]);
        double cur=examScore(examRecord(stuTerm,stuMidterm,false),name,fields[fld[0]]);
        who.setText((idx[0]+1)+"/"+students.size()+"  •  "+name
            +(cur<0?"":"  ("+tr("الحالية: ")+trimNum(cur)+")"));
        for(int i=0;i<3;i++){boolean sel=fld[0]==i;
            fBtns[i].setText((sel?"✓ ":"")+tr(labels[i]));
            fBtns[i].setTextColor(sel?Color.WHITE:BLUE);
            fBtns[i].setBackground(sel?round(BLUE,14):roundStroke(C_CARD,14,C_LINE));}
    }
    /** دليل استخدام سريع داخل الإعدادات */
    void userGuideDialog(){
        String[][] steps={
            {"🏠 الرئيسية وشريط اليوم","شريط ثابت أعلى الرئيسية: الأسبوع الحالي وحصتك القادمة وإشراف اليوم. اضغطه للذهاب لتبويب الحضور والغياب."},
            {"🙋 من أنا؟","من الإعدادات اختر اسمك؛ يعرض التطبيق حصصك ومادتك واختباراتك ويرن الجرس لحصصك فقط."},
            {"📅 أسابيع الدراسة","من الإعدادات اختر التقويم السعودي أو المصري ليُجلب من الإنترنت من الجهة الرسمية التعليمية ويُحدَّث تلقائيًا. قبل نجاح التحديث تكون أيام وأسابيع الدراسة المحسوبة 0 ولا تُحتسب إجازات ولا أيام اختبارات، وتبويبات الطلاب لا تفتح."},
            {"👥 أسماء الطلاب من الإعدادات","أسماء الطلاب والفصول تُضاف من الإعدادات فقط: استورد من كاميرا أو معرض أو PDF أو Excel (ورقة لكل فصل) أو اكتبها، مع معاينة قابلة للتعديل قبل الحفظ، وتظهر في تبويبات الحضور والانضباط والاختبارات. ومن الإعدادات أيضًا تصدّر الأسماء لفصل أو كل الفصول Excel أو CSV أو نصًا."},
            {"✓× الحضور والغياب","اختر الفصل الدراسي والأسبوع واليوم، واضغط ✓/× أو اسحب البطاقة. من إشعار الحصة اضغط «سجّل حضور الفصل» ليفتح الفصل واليوم جاهزين."},
            {"⭐ انضباط الصف","سلوك ومشاركة وواجب أسبوعيًا من ٥ مع ملاحظة مكتوبة عن كل طالب تظهر في التقارير."},
            {"📝 الاختبارات","كويزان من ٢٠ ونهائي من ٤٠ لكل ميدتيرم. جرّب «إدخال سريع للدرجات» بكيبورد أرقام كبير وزر التالي."},
            {"📋 التقارير","تبويب منفصل للحضور والغياب، وتبويب منفصل لتقارير الانضباط وملاحظات المعلم، وتبويب منفصل لاختبارات الطلاب. تقرير الطالب يجمع حضوره وغيابه وانضباطه وملاحظات المعلم ودرجاته، ولكل تبويب تقرير فصل كامل. المعاينة أولًا، والحفظ أو المشاركة عند طلبك."},
            {"🏖 العطل والإجازات","حدث عطلة مطولة أو إجازة قومية ينزل في الإعدادات ويتفعّل في الحضور تلقائيًا."},
            {"🔔 التنبيه والجرس","تنبيه هادئ قبل الحصة بـ٥ دقائق، وجرس مدرسي عند بداية ونهاية حصصك، وتنبيه إشراف قبل ١٠ دقائق."},
            {"🎨 ألوان الحالة","أخضر = حاضر/ممتاز، أصفر = تنبيه/متوسط، أحمر = غائب/ضعيف — في كل الشاشات والتقارير."},
            {"💾 النسخ الاحتياطي","لا حفظ تلقائي: احفظ نسخة من الإعدادات عندما تطلب فقط، ولا يُحذف أي بيان إلا بتأكيد منك."},
        };
        LinearLayout box=col();box.setLayoutDirection(dir());box.setPadding(dp(20),dp(10),dp(20),dp(10));
        for(String[] st:steps){
            LinearLayout c=card();
            c.addView(tv(st[0],16,accentText(TEAL),true));
            TextView d=tv(st[1],14,C_TEXT,false);d.setSingleLine(false);c.addView(d);
            box.addView(c);}
        ScrollView sv=new ScrollView(this);sv.addView(box);
        dlgBuilder().setTitle(tr("📖 دليل الاستخدام السريع"))
            .setView(sv).setPositiveButton(tr("تم"),null).show();
    }

    Button studentReportBtn(String name){
        Button b=ghostBtn("📋 تقرير الطالب",PURPLE);
        b.setSingleLine(false);b.setTextSize(12*fontScale);
        b.setLayoutParams(new LinearLayout.LayoutParams(dp(104),dp(50)));
        b.setOnClickListener(v->{haptic(v);studentFullReportDialog(name);});
        return b;
    }
    /** تقرير شامل لطالب واحد: حضور ٢٨ أسبوعًا + أسبوعي من ٥ + كويز/نهائي ومتوسطات */
    /** تقرير الطالب الشامل: الفصلان معًا — حضور وغياب + انضباط وملاحظات المعلم + درجات الاختبارات */
    List<String[]> studentFullReportLines(String name){
        List<String[]> all=new ArrayList<>();
        all.add(new String[]{tr("📋 تقرير شامل عن الطالب — ")+name,"2"});
        all.add(new String[]{tr("الفصل: ")+stuClass+"  •  "+tr("التاريخ: ")+shortDate(stuDate)
            +"  •  "+tr("يشمل الفصلين الدراسيين: الحضور والغياب، وتقارير الانضباط وملاحظات المعلم، ودرجات الاختبارات"),"0"});
        for(int t=1;t<=2;t++){
            all.add(new String[]{termLabel(t),"2"});
            all.addAll(studentTermReportLines(name,t));
        }
        return all;
    }
    List<String[]> studentTermReportLines(String name,int term){
        List<String[]> lines=new ArrayList<>();
        lines.add(new String[]{tr("الفصل: ")+stuClass+"  •  "+tr("التاريخ: ")+shortDate(stuDate)
            +"  •  "+tr("بداية العام الدراسي: ")+shortDate(Store.schoolYearStart(this)),"0"});
        // الحضور والغياب حسب أيام وأسابيع التقويم السنوي الميلادي
        lines.add(new String[]{tr("✓× الحضور والغياب — ")+termLabel(term),"1"});
        java.util.TreeMap<String,Integer> byDay=attendanceByDay(name,term);
        int present=0,absent=0;
        for(java.util.Map.Entry<String,Integer> e:byDay.entrySet()){
            if(Store.isHoliday(this,e.getKey()))continue;
            if(e.getValue()==1)absent++;else if(e.getValue()==0)present++;}
        int recorded=present+absent;
        lines.add(new String[]{tr("✓ حاضر: ")+present+"  •  "+tr("× غائب: ")+absent
            +(recorded>0?"  •  "+tr("نسبة الحضور: ")+String.format(Locale.US,"%.1f%%",100.0*present/recorded):""),"0"});
        String absDates=absentDatesText(name,byDay);
        if(!absDates.isEmpty())addReportNote(lines,tr("أيام الغياب في الفصل: "),absDates);
        for(int wk:termWeeks(term)){
            StringBuilder sb=new StringBuilder();boolean any=false;
            for(int d=0;d<5;d++){
                String date=Store.weekDayDate(this,wk,d);
                Integer mk=byDay.get(date);
                if(mk!=null)any=true;
                if(d>0)sb.append("  |  ");
                sb.append(Lang.day(d)).append(" ").append(shortDate(date)).append(": ")
                  .append(!Store.holidayNameOn(this,date).isEmpty()?"🏖":mk==null?"—":mk==1?"×":"✓");}
            if(any)lines.add(new String[]{weekRangeText(wk)+"  —  "+sb,"0"});
        }
        if(recorded==0)lines.add(new String[]{tr("لا حضور مسجل بعد"),"0"});
        // السلوك والمشاركة والواجب أسبوعيًا من ٥
        lines.add(new String[]{tr("⭐ تقرير انضباط الصف — ")+termLabel(term),"1"});
        int tw=Store.totalWeeks(this);int[][] wkScores=new int[tw+1][];boolean[] wkHas=new boolean[tw+1];
        org.json.JSONArray wg=Store.jsonArray(this,"weeklyGrades");
        for(int i=0;i<wg.length();i++){org.json.JSONObject o=wg.optJSONObject(i);
            if(o==null||!o.optString("class").equals(stuClass))continue;
            int wk=o.optInt("week",0);if(wk<1||wk>Store.totalWeeks(this))continue;
            if(Store.weekInfo(this,wk).term!=term)continue;
            org.json.JSONObject sc=o.optJSONObject("scores");
            org.json.JSONObject st=sc==null?null:sc.optJSONObject(name);
            if(st==null)continue;
            wkHas[wk]=true;
            wkScores[wk]=new int[]{st.optInt("behavior"),st.optInt("participation"),st.optInt("homework")};
        }
        double bSum=0,pSum=0,hSum=0;int wkN=0;
        for(int wk=1;wk<=tw;wk++)if(wkHas[wk]){wkN++;bSum+=wkScores[wk][0];pSum+=wkScores[wk][1];hSum+=wkScores[wk][2];}
        if(wkN==0)lines.add(new String[]{tr("لا درجات أسبوعية مسجلة بعد"),"0"});
        else{
            lines.add(new String[]{tr("متوسط السلوك: ")+String.format(Locale.US,"%.2f",bSum/wkN)+"/5"
                +"  •  "+tr("متوسط المشاركة: ")+String.format(Locale.US,"%.2f",pSum/wkN)+"/5"
                +"  •  "+tr("متوسط الواجب: ")+String.format(Locale.US,"%.2f",hSum/wkN)+"/5"
                +"  ("+wkN+" "+tr("أسبوع مسجل")+")","0"});
            for(int wk=1;wk<=tw;wk++)if(wkHas[wk]){
                lines.add(new String[]{weekRangeText(wk)+": "
                    +tr("سلوك ")+wkScores[wk][0]
                    +" • "+tr("مشاركة ")+wkScores[wk][1]
                    +" • "+tr("واجب ")+wkScores[wk][2]
                    +"  |  "+tr("المجموع ")+(wkScores[wk][0]+wkScores[wk][1]+wkScores[wk][2])+"/15","0"});
            }
        }
        java.util.TreeMap<Integer,String> wnotes=weeklyNotesAll(name,term);
        for(java.util.Map.Entry<Integer,String> en:wnotes.entrySet())
            addReportNote(lines,"      "+tr("📝 ملاحظة الأسبوع ")+en.getKey()+" ("+shortDate(Store.weekDayDate(this,en.getKey(),0))+" – "+shortDate(Store.weekDayDate(this,en.getKey(),4))+"): ",en.getValue());
        String note=recStr(studentRecord(false),"behaviorNotes",name);
        if(!note.isEmpty())addReportNote(lines,"      "+tr("ملاحظة السلوك: "),note);
        // الكويز والاختبار النهائي
        lines.add(new String[]{tr("📝 درجات الكويز والاختبار النهائي"),"1"});
        for(int t=term;t<=term;t++){
            lines.add(new String[]{termLabel(t)
                +" — "+tr("متوسط الفصل ")+examAvgText(name,t),"1"});
            for(int m=1;m<=2;m++){
                org.json.JSONObject r=examRecord(t,m,false);
                double q1=examScore(r,name,"quiz1"),q2=examScore(r,name,"quiz2"),f=examScore(r,name,"final");
                double mid=midtermAvg(name,t,m);
                lines.add(new String[]{tr("ميدتيرم ")+m+": "
                    +tr("كويز ١ ")+(q1<0?"—":trimNum(q1)+"/20")+"  •  "
                    +tr("كويز ٢ ")+(q2<0?"—":trimNum(q2)+"/20")+"  •  "
                    +tr("الاختبار النهائي ")+(f<0?"—":trimNum(f)+"/40")+"  •  "
                    +tr("متوسط الميدتيرم ")+(mid<0?"—":String.format(Locale.US,"%.1f%%",mid)),"0"});
            }
        }
        return lines;
    }
    String studentFullReportText(String name){
        StringBuilder sb=new StringBuilder();
        for(String[] l:studentFullReportLines(name))sb.append(l[0]).append("\n");
        return sb.toString();
    }
    Bitmap studentFullReportBitmap(String name){
        return reportBitmap(studentFullReportLines(name),1500);
    }
    void studentFullReportDialog(String name){
        List<String[]> lines=studentFullReportLines(name);
        StringBuilder sb=new StringBuilder();
        for(String[] l:lines)sb.append(l[0]).append("\n");
        final Bitmap repBmp=reportBitmap(lines,1500);final String repText=sb.toString();
        imagePreviewDialog("📋 تقرير شامل عن الطالب — "+name,repBmp,
            "student-full-report-"+stuClass+"-"+name,"مشاركة تقرير الطالب",repText,
            "💬 مشاركة التقرير واتساب",
            ()->shareReportWhatsApp(repBmp,"student-full-report-"+stuClass+"-"+name,repText));
    }

    /** عدد مرات غياب طالب في أسبوع حضور محدد (عبر كل المواد المسجلة ذلك الأسبوع) */
    int absenceCountInWeek(String cls,String name,int week){
        java.util.Set<String> days=new java.util.HashSet<>();
        org.json.JSONArray a=Store.jsonArray(this,"studentRecords");
        for(int i=0;i<a.length();i++){org.json.JSONObject o=a.optJSONObject(i);if(o==null)continue;
            if(!o.optString("class").equals(cls))continue;
            if(recordWeek(o)!=week)continue;
            org.json.JSONObject m=o.optJSONObject("marks");
            if(m!=null&&m.optInt(name,0)==1){
                String d=o.optString("date","");
                days.add(Store.parseDate(d)!=null?d:"w"+week+"-"+o.optLong("id"));}}
        return days.size();
    }
    /** تنبيه غياب متكرر: 3 مرات أو أكثر في الأسبوع نفسه */
    void checkRepeatedAbsence(String name){
        int n=absenceCountInWeek(stuClass,name,stuAttWeek<1?Store.attWeek(this):stuAttWeek);
        if(n>=3){
            dlgBuilder().setTitle(tr("⚠️ تنبيه غياب متكرر"))
                .setMessage(name+tr(" غاب ")+n+tr(" مرات في الأسبوع ")+(stuAttWeek<1?Store.attWeek(this):stuAttWeek)
                    +tr(" (الفصل ")+stuClass+").")
                .setPositiveButton(tr("حسنًا"),null).show();
        }
    }
    /** شريط تحذير في قسم الحضور بمن غاب 3 مرات أو أكثر هذا الأسبوع */
    LinearLayout repeatedAbsenceBanner(List<String> students){
        LinearLayout wrap=col();
        int week=stuAttWeek<1?Store.attWeek(this):stuAttWeek;
        Map<String,java.util.Set<String>> absDays=new HashMap<>();
        org.json.JSONArray ra=Store.jsonArray(this,"studentRecords");
        for(int i=0;i<ra.length();i++){org.json.JSONObject o=ra.optJSONObject(i);if(o==null)continue;
            if(!o.optString("class").equals(stuClass)||recordWeek(o)!=week)continue;
            org.json.JSONObject m=o.optJSONObject("marks");if(m==null)continue;
            String d=o.optString("date","");
            String dk=Store.parseDate(d)!=null?d:"w"+week+"-"+o.optLong("id");
            java.util.Iterator<String> it=m.keys();
            while(it.hasNext()){String nm=it.next();
                if(m.optInt(nm,0)==1)absDays.computeIfAbsent(nm,k->new java.util.HashSet<>()).add(dk);}}
        List<String> names=new ArrayList<>();
        for(String n:students){java.util.Set<String> ds=absDays.get(n);
            int c=ds==null?0:ds.size();
            if(c>=3)names.add(n+" ("+c+")");}
        if(names.isEmpty())return wrap;
        LinearLayout c=card();
        c.setBackground(roundStroke(dark?Color.rgb(60,26,26):Color.rgb(254,242,242),18,RED));
        c.addView(tv("⚠️ تنبيه غياب متكرر — الأسبوع "+week,16,accentText(RED),true));
        StringBuilder sb=new StringBuilder();
        for(String n:names){if(sb.length()>0)sb.append("  •  ");sb.append(n);}
        c.addView(tvRaw(tr("غاب 3 مرات أو أكثر هذا الأسبوع: ")+sb.toString(),14,C_TEXT,false));
        wrap.addView(c);
        return wrap;
    }
    List<String[]> studentReportRows(){
        List<String[]> rows=new ArrayList<>();
        org.json.JSONObject rec=studentRecord(false);
        int i=0;
        for(String n:Store.students(this,stuClass)){
            i++;
            int mark=attMark(rec,n);
            int hw=recInt(rec,"homework",n,0);
            double[] g=studentGradeAgg(stuClass,n);
            int[] wk=weeklyScores(n);
            rows.add(new String[]{""+i,n,mark==1?"×":mark==0?"✓":"—",
                ""+wk[1],""+wk[2],
                examSummaryText(n),
                examAvgText(n,0),""+wk[0],
                weeklyNote(n).isEmpty()?recStr(rec,"behaviorNotes",n):weeklyNote(n)});
        }
        return rows;
    }
    String studentReportText(){
        StringBuilder sb=new StringBuilder();
        sb.append(tr("تقرير طلاب الفصل ")).append(stuClass).append(" — ").append(stuDate)
            .append(" — ").append(tr("أسبوع الحضور ")).append(stuAttWeek)
            .append(" — ").append(tr("أسبوع الدرجات ")).append(stuWeek);
        if(!stuSubject.isEmpty())sb.append(" — ").append(subjectName(stuSubject));
        sb.append("\n").append(tr("الاسم | الحضور | مشاركة الأسبوع /٥ | واجب الأسبوع /٥ | الاختبارات | متوسط السنة | سلوك الأسبوع /٥")).append("\n");
        for(String[] r:studentReportRows())
            sb.append(r[0]).append(". ").append(r[1]).append(" | ").append(r[2])
              .append(" | ").append(r[3]).append(" | ").append(r[4])
              .append(" | ").append(r[5]).append(" | ").append(r[6])
              .append(" | ").append(r[7])
              .append(r[8].isEmpty()?"":" ("+r[8]+")").append("\n");
        return sb.toString();
    }
    void studentReportDialog(){
        final String text=studentReportText();
        imagePreviewDialog("📋 تقرير الطلاب — "+stuClass,studentReportBitmap(),
            "students-report-"+stuClass+"-"+stuDate,"مشاركة تقرير الطلاب",text,
            "📄 تصدير التقرير PDF (A4)",()->exportStudentPdf());
    }

    // ===== تقارير منفصلة لكل قسم: حضور فقط / سلوك ومشاركة وواجب فقط / اختبارات فقط =====
    String sectionReportTitle(int section){
        return section==0?"📋 تقرير الحضور والغياب الأسبوعي — فصل كامل"
            :section==1?"📋 تقرير انضباط الصف — فصل كامل"
            :"📋 تقرير درجات اختبارات الفصل كاملًا";
    }
    String sectionReportBase(int section){
        return (section==0?"attendance-report-":section==1?"class-discipline-report-":"exams-report-")
            +"term"+stuTerm+"-"+stuClass+"-"+stuDate;
    }
    List<String[]> sectionReportLines(int section){
        List<String[]> lines=new ArrayList<>();
        List<String> students=Store.students(this,stuClass);
        lines.add(new String[]{tr(sectionReportTitle(section))+" — "+termLabel(stuTerm)+" — "+stuClass,"2"});
        String sub=tr("التاريخ: ")+shortDate(stuDate)+"  •  "+tr("عدد الطلاب: ")+students.size()
            +"  •  "+tr("بداية العام الدراسي: ")+shortDate(Store.schoolYearStart(this));
        if(section==0)sub+="  •  "+weekRangeText(stuAttWeek);
        if(section==1)sub+="  •  "+weekRangeText(stuWeek);
        if(!stuSubject.isEmpty())sub+="  •  "+subjectName(stuSubject);
        lines.add(new String[]{sub,"0"});
        if(section==0){
            lines.add(new String[]{weekRangeText(stuAttWeek),"1"});
            StringBuilder dh=new StringBuilder();
            for(int d=0;d<5;d++){if(d>0)dh.append("  |  ");
                dh.append(Lang.day(d)).append(" ").append(shortDate(Store.weekDayDate(this,stuAttWeek,d)));}
            lines.add(new String[]{dh.toString(),"1"});
            int i=0;
            for(String n:students){i++;
                java.util.TreeMap<String,Integer> byDay=attendanceByDay(n,stuTerm);
                StringBuilder days=new StringBuilder();
                for(int d=0;d<5;d++){
                    String date=Store.weekDayDate(this,stuAttWeek,d);
                    Integer mk=byDay.get(date);
                    if(d>0)days.append("  |  ");
                    days.append(Lang.day(d)).append(" ").append(shortDate(date)).append(": ")
                        .append(!Store.holidayNameOn(this,date).isEmpty()?"🏖 "+tr("إجازة"):mk==null?"—":mk==1?tr("× غائب"):tr("✓ حاضر"));}
                int[] tot=attendanceTotals(byDay);int all=tot[0]+tot[1];
                lines.add(new String[]{i+". "+n+"  |  "+days,"0"});
                lines.add(new String[]{"      "+tr("إجمالي الفصل: ✓ حاضر: ")+tot[0]
                    +"  •  "+tr("× غائب: ")+tot[1]
                    +(all>0?"  •  "+tr("نسبة الحضور: ")
                        +String.format(Locale.US,"%.1f%%",100.0*tot[0]/all):""),"0"});
                String abs=absentDatesText(n,byDay);
                if(!abs.isEmpty())addReportNote(lines,"      "+tr("أيام الغياب في الفصل: "),abs);
            }
        }else if(section==1){
            lines.add(new String[]{weekRangeText(stuWeek),"1"});
            lines.add(new String[]{tr("درجات هذا الأسبوع من ٥ (السلوك والمشاركة والواجب)، والمتوسطات عبر أسابيع هذا الفصل المسجلة"),"1"});
            int i=0;
            for(String n:students){i++;
                int[] wk=weeklyScores(n);double[] avg=weeklyAverages(n);
                String avgTxt="";
                String[] avgLabels={"متوسط السلوك: ","متوسط المشاركة: ","متوسط الواجب: "};
                for(int f=0;f<3;f++){
                    if(f>0)avgTxt+="  •  ";
                    avgTxt+=tr(avgLabels[f])+(avg[f]<0?"—":String.format(Locale.US,"%.2f",avg[f]))+"/5";
                }
                String note=weeklyNote(n);
                String legacy=recStr(studentRecord(false),"behaviorNotes",n);
                lines.add(new String[]{i+". "+n+"  |  "+tr("سلوك ")+wk[0]+"/5"
                    +"  •  "+tr("مشاركة ")+wk[1]+"/5"+"  •  "+tr("واجب ")+wk[2]+"/5"
                    +"  |  "+tr("المجموع ")+(wk[0]+wk[1]+wk[2])+"/15","0"});
                lines.add(new String[]{"      "+avgTxt,"0"});
                addReportNote(lines,"      "+tr("📝 ملاحظة الأسبوع ")+stuWeek+" ("+shortDate(Store.weekDayDate(this,stuWeek,0))+" – "+shortDate(Store.weekDayDate(this,stuWeek,4))+"): ",note);
                if(!legacy.isEmpty()&&!legacy.equals(note))
                    addReportNote(lines,"      "+tr("ملاحظة السلوك: "),legacy);
            }
        }else{
            lines.add(new String[]{tr("الكويز من 20 والاختبار النهائي من 40")+" — "+termLabel(stuTerm),"1"});
            int i=0;
            for(String n:students){i++;
                StringBuilder es=new StringBuilder();
                for(int m=1;m<=2;m++){org.json.JSONObject r=examRecord(stuTerm,m,false);
                    double q1=examScore(r,n,"quiz1"),q2=examScore(r,n,"quiz2"),f=examScore(r,n,"final");
                    if(es.length()>0)es.append("  |  ");
                    es.append(tr("ميدتيرم ")).append(m).append(": ")
                      .append(q1<0?"-":trimNum(q1)).append("/").append(q2<0?"-":trimNum(q2))
                      .append("/").append(f<0?"-":trimNum(f));}
                lines.add(new String[]{i+". "+n+"  |  "+es,"0"});
                lines.add(new String[]{"      "+tr("متوسط الفصل ")+examAvgText(n,stuTerm),"0"});
            }
        }
        return lines;
    }
    String sectionReportText(int section){
        StringBuilder sb=new StringBuilder();
        for(String[] l:sectionReportLines(section))sb.append(l[0]).append("\n");
        return sb.toString();
    }
    Bitmap sectionReportBitmap(int section){return reportBitmap(sectionReportLines(section),1700);}

    // ===== تقارير PDF A4 متعددة الصفحات: ترويسة وتذييل وترقيم، لفّ نص بلا قصّ =====
    List<String> wrapForPaint(String text,Paint paint,float maxW){
        List<String> out=new ArrayList<>();
        if(text==null||text.isEmpty()){out.add("");return out;}
        for(String para:text.split("\n",-1)){
            String cur="";
            for(String word:para.split("\\s+")){
                if(word.isEmpty())continue;
                String trial=cur.isEmpty()?word:cur+" "+word;
                if(paint.measureText(trial)<=maxW){cur=trial;continue;}
                if(!cur.isEmpty()){out.add(cur);cur="";}
                while(paint.measureText(word)>maxW&&word.length()>1){
                    int n=paint.breakText(word,true,maxW,null);
                    if(n<1)n=1;
                    out.add(word.substring(0,n));word=word.substring(n);
                }
                cur=word;
            }
            out.add(cur);
        }
        return out;
    }
    Paint reportPaint(int style,float scale){
        loadFonts();
        Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        if(style==2){p.setColor(Color.WHITE);p.setTextSize(17*scale);p.setTypeface(appFontBold);}
        else if(style==1){p.setColor(NAVY);p.setTextSize(13.5f*scale);p.setTypeface(appFontBold);}
        else{p.setColor(Color.rgb(25,35,55));p.setTextSize(11*scale);p.setTypeface(appFont);}
        p.setTextAlign(Lang.en?Paint.Align.LEFT:Paint.Align.RIGHT);
        return p;
    }
    void drawA4HeaderFooter(Canvas cv,int W,int H,String title,int page,int total){
        loadFonts();
        Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        float margin=42;
        p.setColor(NAVY);p.setTypeface(appFontBold);
        float size=12f;p.setTextSize(size);
        String t=title==null?"":title;
        while(size>6.5f&&p.measureText(t)>W-margin*2-90){size-=0.5f;p.setTextSize(size);}
        p.setTextAlign(Lang.en?Paint.Align.LEFT:Paint.Align.RIGHT);
        cv.drawText(t,Lang.en?margin:W-margin,34,p);
        p.setTextSize(9);p.setTypeface(appFont);p.setColor(Color.rgb(100,110,130));
        p.setTextAlign(Lang.en?Paint.Align.RIGHT:Paint.Align.LEFT);
        cv.drawText(new java.text.SimpleDateFormat("yyyy/MM/dd",Locale.US).format(new Date()),
            Lang.en?W-margin:margin,34,p);
        Paint line=new Paint();line.setColor(Color.rgb(180,190,210));line.setStrokeWidth(0.8f);
        cv.drawLine(margin,42,W-margin,42,line);
        cv.drawLine(margin,H-36,W-margin,H-36,line);
        p.setTextAlign(Paint.Align.CENTER);p.setTextSize(9.5f);
        cv.drawText(tr("صفحة ")+page+tr(" من ")+total,W/2f,H-20,p);
        p.setTextAlign(Lang.en?Paint.Align.LEFT:Paint.Align.RIGHT);
        cv.drawText("Schedule",Lang.en?margin:W-margin,H-20,p);
    }
    /** A4 عمودي 595×842 نقطة: كل سطر منطقي يُلفّ كاملًا ويبقى معًا إن أمكن، والعناوين لا تنفصل عما بعدها */
    byte[] a4LinesPdf(List<String[]> lines,String title)throws Exception{
        final int W=595,H=842;final float margin=42,top=58,bottom=H-48;
        // توسيع الأسطر المنطقية إلى أسطر ملفوفة مع رقم المجموعة
        List<Object[]> items=new ArrayList<>(); // text, style, height, group
        for(int g=0;g<lines.size();g++){
            int style=2;try{style=Integer.parseInt(lines.get(g)[1]);}catch(Exception ignored){}
            Paint paint=reportPaint(style,1f);
            float lh=style==2?24:style==1?20:16.5f;
            List<String> wrapped=wrapForPaint(lines.get(g)[0],paint,W-margin*2-(style==2?16:0));
            for(int i=0;i<wrapped.size();i++)
                items.add(new Object[]{wrapped.get(i),style,lh+(i==wrapped.size()-1?3f:0f),g});
        }
        // ترقيم الصفحات أولًا لمعرفة الإجمالي قبل الرسم
        List<List<Object[]>> pages=new ArrayList<>();
        List<Object[]> page=new ArrayList<>();float y=top;
        int i=0;
        while(i<items.size()){
            int g=(Integer)items.get(i)[3];
            float groupH=0;int j=i;
            while(j<items.size()&&(Integer)items.get(j)[3]==g){groupH+=(Float)items.get(j)[2];j++;}
            int style=(Integer)items.get(i)[1];
            float nextH=j<items.size()?(Float)items.get(j)[2]:0;
            boolean heading=style>=1;
            if(y>top&&((groupH<=bottom-top&&y+groupH>bottom)
                    ||(heading&&y+groupH+nextH>bottom))){
                pages.add(page);page=new ArrayList<>();y=top;continue;
            }
            if(groupH<=bottom-top||y+groupH<=bottom){
                for(int k=i;k<j;k++)page.add(items.get(k));
                y+=groupH;i=j;
            }else{ // مجموعة أطول من صفحة: تُقسم بين الصفحات سطرًا سطرًا دون قصّ
                while(i<j){
                    float h=(Float)items.get(i)[2];
                    if(y>top&&y+h>bottom){pages.add(page);page=new ArrayList<>();y=top;}
                    page.add(items.get(i));y+=h;i++;
                }
            }
        }
        if(!page.isEmpty()||pages.isEmpty())pages.add(page);
        android.graphics.pdf.PdfDocument doc=new android.graphics.pdf.PdfDocument();
        for(int pi=0;pi<pages.size();pi++){
            android.graphics.pdf.PdfDocument.PageInfo info=
                new android.graphics.pdf.PdfDocument.PageInfo.Builder(W,H,pi+1).create();
            android.graphics.pdf.PdfDocument.Page pg=doc.startPage(info);
            Canvas cv=pg.getCanvas();cv.drawColor(Color.WHITE);
            drawA4HeaderFooter(cv,W,H,title,pi+1,pages.size());
            float cy=top;
            for(Object[] it:pages.get(pi)){
                int style=(Integer)it[1];float h=(Float)it[2];
                Paint paint=reportPaint(style,1f);
                if(style==2){
                    Paint bg=new Paint();
                    bg.setShader(new LinearGradient(0,0,W,0,NAVY,darken(GREEN,0.35f),Shader.TileMode.CLAMP));
                    cv.drawRect(margin,cy,W-margin,cy+h,bg);
                }
                float x=Lang.en?margin+(style==2?8:0):W-margin-(style==2?8:0);
                cv.drawText((String)it[0],x,cy+h-8,paint);
                cy+=h;
            }
            doc.finishPage(pg);
        }
        java.io.ByteArrayOutputStream out=new java.io.ByteArrayOutputStream();
        doc.writeTo(out);doc.close();
        return out.toByteArray();
    }
    void exportLinesPdfA4(List<String[]> lines,String title,String baseName,String chooser){
        try{
            shareDownload(baseName+".pdf","application/pdf",a4LinesPdf(lines,title),chooser);
        }catch(Exception e){
            Toast.makeText(this,tr("تعذّر تصدير التقرير"),Toast.LENGTH_LONG).show();}
    }
    Bitmap reportBitmap(List<String[]> lines,int w){
        // لفّ كل سطر كاملًا على أسطر متتابعة بدل قصّه عند حافة الصورة
        List<String[]> expanded=new ArrayList<>();
        for(String[] l:lines){
            int style=0;try{style=Integer.parseInt(l[1]);}catch(Exception ignored){}
            Paint mp=new Paint(Paint.ANTI_ALIAS_FLAG);loadFonts();
            mp.setTextSize(style==2?42:style==1?34:30);
            mp.setTypeface(style==0?appFont:appFontBold);
            for(String part:wrapForPaint(l[0],mp,w-112))
                expanded.add(new String[]{part,l[1]});
        }
        int lineH=52;
        int h=110+expanded.size()*lineH;
        Bitmap bmp=Bitmap.createBitmap(w,Math.max(h,200),Bitmap.Config.ARGB_8888);
        Canvas cv=new Canvas(bmp);
        cv.drawColor(Color.WHITE);
        Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        loadFonts();
        float x=Lang.en?56:w-56;
        p.setTextAlign(Lang.en?Paint.Align.LEFT:Paint.Align.RIGHT);
        int y=86;
        for(String[] l:expanded){
            if(l[1].equals("2")){
                Paint bg=new Paint();
                bg.setShader(new LinearGradient(0,0,w,0,NAVY,darken(GREEN,0.35f),Shader.TileMode.CLAMP));
                cv.drawRect(0,y-62,w,y+18,bg);
                p.setColor(Color.WHITE);p.setTextSize(42);p.setTypeface(appFontBold);
            }else if(l[1].equals("1")){
                p.setColor(NAVY);p.setTextSize(34);p.setTypeface(appFontBold);
            }else{
                p.setColor(Color.rgb(25,35,55));p.setTextSize(30);p.setTypeface(appFont);
            }
            cv.drawText(l[0],x,y,p);
            y+=lineH;
        }
        return bmp;
    }
    /** معاينة تقرير القسم على الشاشة، والحفظ كصورة في الملفات أو المشاركة عند الطلب فقط */
    void sectionReportDialog(int section){
        List<String[]> lines=sectionReportLines(section);
        StringBuilder tsb=new StringBuilder();
        for(String[] l:lines)tsb.append(l[0]).append("\n");
        final String text=tsb.toString();
        imagePreviewDialog(sectionReportTitle(section)+" — "+termLabel(stuTerm)+" — "+stuClass,reportBitmap(lines,1700),
            sectionReportBase(section),"مشاركة تقرير الطلاب",text,
            "📤 مشاركة التقرير كنص",()->{
                Intent i=new Intent(Intent.ACTION_SEND);i.setType("text/plain");
                i.putExtra(Intent.EXTRA_TEXT,text);
                startActivity(Intent.createChooser(i,tr("مشاركة تقرير الطلاب")));});
    }
    void exportSectionCsv(int section){
        StringBuilder sb=new StringBuilder("\uFEFF");
        List<String> students=Store.students(this,stuClass);
        if(section==0){
            sb.append("Class,").append(stuClass).append(",School year start,")
              .append(Store.schoolYearStart(this)).append("\n");
            sb.append("Term,").append(stuTerm).append("\n");
            sb.append("No,Name,Present total,Absent total,Attendance rate,Absent dates");
            for(int w:termWeeks(stuTerm))for(int d=0;d<5;d++)
                sb.append(",W").append(Store.weekInfo(this,w).termWeek).append(" ").append(Store.weekDayDate(this,w,d));
            sb.append("\n");
            int i=0;
            for(String n:students){i++;
                java.util.TreeMap<String,Integer> byDay=attendanceByDay(n,stuTerm);
                int[] tot=attendanceTotals(byDay);int all=tot[0]+tot[1];
                sb.append(i).append(",\"").append(n.replace("\"","\"\"")).append("\",")
                  .append(tot[0]).append(",").append(tot[1]).append(",")
                  .append(all>0?String.format(Locale.US,"%.1f%%",100.0*tot[0]/all):"")
                  .append(",\"").append(absentDatesText(n,byDay).replace("\"","\"\"")).append("\"");
                for(int w:termWeeks(stuTerm))for(int d=0;d<5;d++){
                    Integer mk=byDay.get(Store.weekDayDate(this,w,d));
                    sb.append(",").append(!Store.holidayNameOn(this,Store.weekDayDate(this,w,d)).isEmpty()?"Holiday":mk==null?"":mk==1?"Absent":"Present");}
                sb.append("\n");}
        }else if(section==1){
            sb.append("Class,").append(stuClass).append(",Class discipline report week,").append(stuWeek)
              .append(",Week Sunday,").append(Store.weekDayDate(this,stuWeek,0))
              .append(",Week Thursday,").append(Store.weekDayDate(this,stuWeek,4))
              .append(",School year start,").append(Store.schoolYearStart(this)).append("\n");
            sb.append("No,Name,Behavior /5,Participation /5,Homework /5,Total /15,Behavior avg,Participation avg,Homework avg,Weekly note\n");
            int i=0;
            for(String n:students){i++;int[] wk=weeklyScores(n);double[] avg=weeklyAverages(n);
                sb.append(i).append(",\"").append(n.replace("\"","\"\"")).append("\",")
                  .append(wk[0]).append(",").append(wk[1]).append(",").append(wk[2]).append(",")
                  .append(wk[0]+wk[1]+wk[2]);
                for(int f=0;f<3;f++)sb.append(",").append(avg[f]<0?"":String.format(Locale.US,"%.2f",avg[f]));
                String csvNote=weeklyNote(n).isEmpty()?recStr(studentRecord(false),"behaviorNotes",n):weeklyNote(n);
                sb.append(",\"").append(csvNote.replace("\"","\"\"")).append("\"\n");}
        }else{
            sb.append("Class,").append(stuClass).append(",Term,").append(stuTerm).append("\n");
            sb.append("No,Name,M1 Q1/20,M1 Q2/20,M1 Final/40,M2 Q1/20,M2 Q2/20,M2 Final/40,Term avg\n");
            int i=0;
            for(String n:students){i++;
                sb.append(i).append(",\"").append(n.replace("\"","\"\"")).append("\"");
                for(int m=1;m<=2;m++){
                    org.json.JSONObject r=examRecord(stuTerm,m,false);
                    String[] fields={"quiz1","quiz2","final"};
                    for(String f:fields){double v=examScore(r,n,f);
                        sb.append(",").append(v<0?"":trimNum(v));}}
                sb.append(",").append(examAvgText(n,stuTerm)).append("\n");}
        }
        try{shareDownload(sectionReportBase(section)+".csv","text/csv",
            sb.toString().getBytes("UTF-8"),"مشاركة تقرير الطلاب CSV");}
        catch(Exception ignored){}
    }
    void exportSectionPdf(int section){
        exportLinesPdfA4(sectionReportLines(section),
            tr(sectionReportTitle(section))+" — "+termLabel(stuTerm)+" — "+stuClass,
            sectionReportBase(section),"مشاركة تقرير الطلاب PDF");
    }

    /** تصدير أسماء الطلاب: فصل مختار/كل الفصول × Excel/CSV/نص × حفظ/مشاركة */
    void exportStudentNamesDialog(){
        List<String> all=classesList();
        if(all.isEmpty()){Toast.makeText(this,tr("لا فصول بعد — أضف فصلًا وأسماء الطلاب أولًا"),Toast.LENGTH_LONG).show();return;}
        final boolean[] allClasses={false};final int[] fmt={0}; // 0 xlsx 1 csv 2 txt
        LinearLayout box=col();box.setLayoutDirection(dir());box.setPadding(dp(6),dp(4),dp(6),dp(4));
        box.addView(tv("اختر النطاق والصيغة، ثم احفظ في Download/schedule أو شارك الملف. ملف Excel بورقة لكل فصل ويمكن إعادة استيراده في البرنامج.",13,C_MUTED,false));
        box.addView(tv("النطاق",15,C_TEXT,true));
        LinearLayout scopeRow=rowL();Button[] scopeBtns=new Button[2];
        String[] scopeLabels={"الفصل المختار: "+stuClass,"كل الفصول ("+all.size()+")"};
        for(int i=0;i<2;i++){final int ii=i;scopeBtns[i]=ghostBtn(scopeLabels[i],TEAL);
            scopeBtns[i].setSingleLine(false);scopeBtns[i].setTextSize(13*fontScale);
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,dp(56),1);
            lp.setMargins(dp(4),dp(5),dp(4),dp(5));scopeBtns[i].setLayoutParams(lp);
            scopeBtns[i].setOnClickListener(v->{haptic(v);allClasses[0]=ii==1;
                for(int j=0;j<2;j++)scopeBtns[j].setAlpha(j==ii?1f:0.45f);});
            scopeRow.addView(scopeBtns[i]);}
        scopeBtns[1].setAlpha(0.45f);box.addView(scopeRow);
        box.addView(tv("الصيغة",15,C_TEXT,true));
        LinearLayout fmtRow=rowL();Button[] fmtBtns=new Button[3];
        String[] fmtLabels={"📊 Excel","CSV","📝 نص"};
        for(int i=0;i<3;i++){final int ii=i;fmtBtns[i]=ghostBtn(fmtLabels[i],PURPLE);
            fmtBtns[i].setSingleLine(false);fmtBtns[i].setTextSize(14*fontScale);
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,dp(56),1);
            lp.setMargins(dp(4),dp(5),dp(4),dp(5));fmtBtns[i].setLayoutParams(lp);
            fmtBtns[i].setOnClickListener(v->{haptic(v);fmt[0]=ii;
                for(int j=0;j<3;j++)fmtBtns[j].setAlpha(j==ii?1f:0.45f);});
            fmtRow.addView(fmtBtns[i]);}
        fmtBtns[1].setAlpha(0.45f);fmtBtns[2].setAlpha(0.45f);box.addView(fmtRow);
        AlertDialog[] holder=new AlertDialog[1];
        Button save=primaryBtn("💾 حفظ في Download/schedule",GREEN);
        save.setLayoutParams(fullW(56));save.setSingleLine(false);
        save.setOnClickListener(v->{haptic(v);if(holder[0]!=null)holder[0].dismiss();
            doExportStudentNames(allClasses[0],fmt[0],false);});
        box.addView(save);
        Button share=ghostBtn("📤 مشاركة الملف",BLUE);
        share.setLayoutParams(fullW(56));share.setSingleLine(false);
        share.setOnClickListener(v->{haptic(v);if(holder[0]!=null)holder[0].dismiss();
            doExportStudentNames(allClasses[0],fmt[0],true);});
        box.addView(share);
        holder[0]=dlgBuilder().setTitle(tr("📤 تصدير أسماء الطلاب")).setView(box)
            .setNegativeButton(tr("إغلاق"),null).create();
        holder[0].show();
    }
    void doExportStudentNames(boolean allClasses,int fmt,boolean share){
        try{
            List<String> classes=new ArrayList<>();
            if(allClasses)classes.addAll(classesList());else classes.add(stuClass);
            int total=0;for(String c:classes)total+=Store.students(this,c).size();
            if(total==0){Toast.makeText(this,tr("لا أسماء طلاب لتصديرها في النطاق المختار"),Toast.LENGTH_LONG).show();return;}
            String stamp=new java.text.SimpleDateFormat("yyyyMMdd-HHmm",Locale.US).format(new java.util.Date());
            String base="student-names-"+(allClasses?"all-classes":safeFileName(stuClass))+"-"+stamp;
            byte[] data;String name,mime;
            if(fmt==0){data=studentNamesXlsx(classes);name=base+".xlsx";
                mime="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";}
            else if(fmt==1){StringBuilder sb=new StringBuilder("\uFEFF");
                sb.append(tr("الفصل")).append(',').append(tr("م")).append(',').append(tr("اسم الطالب")).append('\n');
                for(String c:classes){List<String> ns=Store.students(this,c);
                    for(int i=0;i<ns.size();i++)sb.append(csvCell(c)).append(',').append(i+1).append(',').append(csvCell(ns.get(i))).append('\n');}
                data=sb.toString().getBytes("UTF-8");name=base+".csv";mime="text/csv";}
            else{StringBuilder sb=new StringBuilder();
                for(String c:classes){List<String> ns=Store.students(this,c);
                    sb.append(tr("الفصل: ")).append(c).append(" (").append(ns.size()).append(")\n");
                    for(int i=0;i<ns.size();i++)sb.append(i+1).append(". ").append(ns.get(i)).append('\n');
                    sb.append('\n');}
                data=sb.toString().getBytes("UTF-8");name=base+".txt";mime="text/plain";}
            if(share)shareDownload(name,mime,data,"مشاركة أسماء الطلاب");
            else saveDownloadOnly(name,mime,data);
        }catch(Exception e){
            Toast.makeText(this,tr("تعذّر تصدير أسماء الطلاب"),Toast.LENGTH_LONG).show();}
    }
    String csvCell(String v){return "\""+(v==null?"":v.replace("\"","\"\""))+"\"";}
    String xmlEsc(String v){return v==null?"":v.replace("&","&amp;").replace("<","&lt;").replace(">","&gt;").replace("\"","&quot;");}
    /** Excel حقيقي xlsx بورقة لكل فصل (اسم الورقة=الفصل) قابل لإعادة الاستيراد */
    byte[] studentNamesXlsx(List<String> classes)throws Exception{
        java.io.ByteArrayOutputStream bos=new java.io.ByteArrayOutputStream();
        java.util.zip.ZipOutputStream zip=new java.util.zip.ZipOutputStream(bos);
        List<String> sheetNames=new ArrayList<>();
        for(String c:classes){String sn=c.replaceAll("[\\\\/\\?\\*\\[\\]:]"," ").trim();
            if(sn.isEmpty())sn="Class";if(sn.length()>31)sn=sn.substring(0,31);
            String base=sn;int k=2;while(sheetNames.contains(sn)){String suf=" "+k++;
                sn=base.substring(0,Math.min(base.length(),31-suf.length()))+suf;}
            sheetNames.add(sn);}
        StringBuilder ct=new StringBuilder("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"
            +"<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\">"
            +"<Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/>"
            +"<Default Extension=\"xml\" ContentType=\"application/xml\"/>"
            +"<Override PartName=\"/xl/workbook.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml\"/>");
        for(int i=0;i<classes.size();i++)ct.append("<Override PartName=\"/xl/worksheets/sheet").append(i+1)
            .append(".xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml\"/>");
        ct.append("</Types>");
        zipEntry(zip,"[Content_Types].xml",ct.toString());
        zipEntry(zip,"_rels/.rels","<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"
            +"<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">"
            +"<Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument\" Target=\"xl/workbook.xml\"/></Relationships>");
        StringBuilder wb=new StringBuilder("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"
            +"<workbook xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\" "
            +"xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\"><sheets>");
        StringBuilder rels=new StringBuilder("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"
            +"<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">");
        for(int i=0;i<classes.size();i++){
            wb.append("<sheet name=\"").append(xmlEsc(sheetNames.get(i))).append("\" sheetId=\"").append(i+1)
              .append("\" r:id=\"rId").append(i+1).append("\"/>");
            rels.append("<Relationship Id=\"rId").append(i+1)
              .append("\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet\" Target=\"worksheets/sheet")
              .append(i+1).append(".xml\"/>");}
        wb.append("</sheets></workbook>");rels.append("</Relationships>");
        zipEntry(zip,"xl/workbook.xml",wb.toString());
        zipEntry(zip,"xl/_rels/workbook.xml.rels",rels.toString());
        for(int i=0;i<classes.size();i++){
            List<String> ns=Store.students(this,classes.get(i));
            StringBuilder sh=new StringBuilder("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"
                +"<worksheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\">"
                +"<sheetViews><sheetView workbookViewId=\"0\" rightToLeft=\""+(Lang.en?"0":"1")+"\"/></sheetViews>"
                +"<cols><col min=\"1\" max=\"1\" width=\"8\"/><col min=\"2\" max=\"2\" width=\"42\"/></cols><sheetData>");
            sh.append("<row r=\"1\"><c r=\"A1\" t=\"inlineStr\"><is><t>").append(xmlEsc(tr("م")))
              .append("</t></is></c><c r=\"B1\" t=\"inlineStr\"><is><t>").append(xmlEsc(tr("اسم الطالب")))
              .append("</t></is></c></row>");
            for(int j=0;j<ns.size();j++){int r=j+2;
                sh.append("<row r=\"").append(r).append("\"><c r=\"A").append(r).append("\"><v>").append(j+1)
                  .append("</v></c><c r=\"B").append(r).append("\" t=\"inlineStr\"><is><t xml:space=\"preserve\">")
                  .append(xmlEsc(ns.get(j))).append("</t></is></c></row>");}
            sh.append("</sheetData></worksheet>");
            zipEntry(zip,"xl/worksheets/sheet"+(i+1)+".xml",sh.toString());}
        zip.close();return bos.toByteArray();
    }
    void zipEntry(java.util.zip.ZipOutputStream zip,String name,String content)throws Exception{
        zip.putNextEntry(new java.util.zip.ZipEntry(name));
        zip.write(content.getBytes("UTF-8"));zip.closeEntry();}

    void shareDownload(String name,String mime,byte[] data,String chooser){shareDownloadMode(name,mime,data,chooser,true);}
    void saveDownloadOnly(String name,String mime,byte[] data){shareDownloadMode(name,mime,data,"",false);}
    void shareDownloadMode(String name,String mime,byte[] data,String chooser,boolean share){
        try{
            ContentValues cv=new ContentValues();
            cv.put(MediaStore.Downloads.DISPLAY_NAME,name);
            cv.put(MediaStore.Downloads.MIME_TYPE,mime);
            Uri uri=null;
            if(Build.VERSION.SDK_INT>=29){
                cv.put(MediaStore.Downloads.RELATIVE_PATH,"Download/schedule");
                uri=getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI,cv);
            }
            if(uri==null){ // أندرويد 9 وأقدم: مجلد schedule الخارجي الخاص بالتطبيق
                java.io.File base=getExternalFilesDir(null);
                java.io.File dir=new java.io.File(base==null?getFilesDir():base,"schedule");
                if(!dir.exists())dir.mkdirs();
                java.io.File f=new java.io.File(dir,name);
                try(java.io.FileOutputStream out=new java.io.FileOutputStream(f)){out.write(data);}
                Toast.makeText(this,tr("حُفظ في مجلد schedule: ")+f.getAbsolutePath(),Toast.LENGTH_LONG).show();return;}
            try(java.io.OutputStream out=getContentResolver().openOutputStream(uri)){out.write(data);}
            if(share){Intent i=new Intent(Intent.ACTION_SEND);i.setType(mime);
            i.putExtra(Intent.EXTRA_STREAM,uri);
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(Intent.createChooser(i,tr(chooser)));}
            Toast.makeText(this,tr("حُفظ في التنزيلات (Download/schedule)"),Toast.LENGTH_LONG).show();
        }catch(Exception e){
            Toast.makeText(this,tr("تعذّر تصدير التقرير"),Toast.LENGTH_LONG).show();}
    }

    /** متوسطات أسبوعية عبر الأسابيع المسجلة: [سلوك، مشاركة، واجب] أو -1 */
    double[] weeklyAverages(String name){return weeklyAverages(name,stuTerm);}
    double[] weeklyAverages(String name,int term){
        double[] sum=new double[3];int[] cnt=new int[3];
        String[] fields={"behavior","participation","homework"};
        org.json.JSONArray a=Store.jsonArray(this,"weeklyGrades");
        for(int i=0;i<a.length();i++){org.json.JSONObject o=a.optJSONObject(i);if(o==null)continue;
            if(!o.optString("class").equals(stuClass))continue;
            int ow=o.optInt("week",0);
            if(term!=0&&(ow<1||ow>Store.totalWeeks(this)||Store.weekInfo(this,ow).term!=term))continue;
            org.json.JSONObject sc=o.optJSONObject("scores");
            org.json.JSONObject st=sc==null?null:sc.optJSONObject(name);
            if(st==null)continue;
            for(int f=0;f<3;f++)if(st.has(fields[f])){sum[f]+=st.optDouble(fields[f]);cnt[f]++;}}
        double[] out=new double[3];
        for(int f=0;f<3;f++)out[f]=cnt[f]==0?-1:sum[f]/cnt[f];
        return out;
    }
    /** حضور طالب عبر كل الأسابيع: [حاضر، غائب] */
    int[] attendanceTotals(String name){return attendanceTotals(attendanceByDay(name,stuTerm));}
    int[] attendanceTotals(java.util.TreeMap<String,Integer> byDay){
        int pres=0,abs=0;
        for(java.util.Map.Entry<String,Integer> e:byDay.entrySet()){
            if(Store.isHoliday(this,e.getKey()))continue;
            if(e.getValue()==1)abs++;else if(e.getValue()==0)pres++;}
        return new int[]{pres,abs};
    }
    /** كشف درجات الفصل كاملًا في صفحة PDF واحدة أفقية جاهزة للطباعة:
        حضور + سلوك/مشاركة/واجب + كويزات ونهائي كل ميدتيرم + متوسط السنة */
    /** معاينة كشف درجات الفصل على الشاشة أولًا، مع حفظ كصورة أو PDF عند الطلب */
    void exportGradeSheetPdf(){
        Bitmap bmp=gradeSheetBitmap();
        if(bmp==null)return;
        imagePreviewDialog("🖨 كشف درجات الفصل "+stuClass,bmp,
            "grade-sheet-"+stuClass+"-"+stuDate,"مشاركة كشف درجات الفصل",null,
            "تصدير PDF للطباعة",()->exportGradeSheetPdfFile(bmp));
    }
    /** كشف الدرجات PDF: A4 أفقي متعدد الصفحات، رأس جدول مكرر، لفّ أسماء بلا قصّ، ترقيم صفحات */
    void exportGradeSheetPdfFile(Bitmap bmp){
        try{
            List<String> students=Store.students(this,stuClass);
            if(students.isEmpty()){
                Toast.makeText(this,tr("لا طلاب في هذا الفصل بعد"),Toast.LENGTH_LONG).show();return;}
            final int W=842,H=595;final float margin=36,top=58,bottom=H-48;
            String[] heads={tr("م"),tr("الاسم"),tr("الحضور"),tr("سلوك /5"),tr("مشاركة /5"),tr("واجب /5"),
                "M1 "+tr("ك1/ك2/نهائي"),"M2 "+tr("ك1/ك2/نهائي"),tr("متوسط الفصل")};
            float[] widths={30,190,92,62,72,62,104,104,80};
            float tableW=0;for(float w:widths)tableW+=w;
            float scale=(W-margin*2)/tableW;
            for(int i=0;i<widths.length;i++)widths[i]*=scale;
            int cols=heads.length;
            float[] colX=new float[cols];
            if(Lang.en){float x=margin;for(int i=0;i<cols;i++){colX[i]=x;x+=widths[i];}}
            else{float x=W-margin;for(int i=0;i<cols;i++){x-=widths[i];colX[i]=x;}}
            loadFonts();
            Paint cell=new Paint(Paint.ANTI_ALIAS_FLAG);
            cell.setTypeface(appFont);cell.setTextSize(10);cell.setColor(Color.rgb(20,30,50));
            Paint headP=new Paint(Paint.ANTI_ALIAS_FLAG);
            headP.setTypeface(appFontBold);headP.setTextSize(10);headP.setColor(Color.WHITE);
            // تجهيز الصفوف ملفوفة وحساب ارتفاع كل صف
            List<List<List<String>>> rows=new ArrayList<>();
            List<Float> rowHs=new ArrayList<>();
            List<List<String>> headCells=new ArrayList<>();float headH=24;
            for(int i=0;i<cols;i++){
                List<String> w=wrapForPaint(heads[i],headP,widths[i]-8);
                headCells.add(w);headH=Math.max(headH,w.size()*13+10);}
            for(int r=0;r<students.size();r++){
                String name=students.get(r);
                int[] att=attendanceTotals(name);
                int tot=att[0]+att[1];
                String attTxt=tot==0?"—":att[0]+"/"+tot+" ("+Math.round(100f*att[0]/tot)+"%)";
                double[] wk=weeklyAverages(name);
                String[] cells=new String[cols];
                cells[0]=""+(r+1);cells[1]=name;cells[2]=attTxt;
                for(int f=0;f<3;f++)cells[3+f]=wk[f]<0?"—":String.format(Locale.US,"%.1f",wk[f]);
                int ci=6;
                for(int m=1;m<=2;m++){
                    org.json.JSONObject rec=examRecord(stuTerm,m,false);
                    double q1=examScore(rec,name,"quiz1"),q2=examScore(rec,name,"quiz2"),fn=examScore(rec,name,"final");
                    cells[ci++]=(q1<0?"-":trimNum(q1))+"/"+(q2<0?"-":trimNum(q2))+"/"+(fn<0?"-":trimNum(fn));
                }
                cells[8]=examAvgText(name,stuTerm);
                List<List<String>> wrapped=new ArrayList<>();float rh=24;
                for(int i=0;i<cols;i++){
                    List<String> w=wrapForPaint(cells[i],cell,widths[i]-8);
                    wrapped.add(w);rh=Math.max(rh,w.size()*13+10);}
                rows.add(wrapped);rowHs.add(rh);
            }
            // تقسيم الصفوف على الصفحات دون تقسيم أي صف
            List<List<Integer>> pages=new ArrayList<>();
            List<Integer> page=new ArrayList<>();float y=top+headH;
            for(int r=0;r<rows.size();r++){
                if(!page.isEmpty()&&y+rowHs.get(r)>bottom){
                    pages.add(page);page=new ArrayList<>();y=top+headH;}
                page.add(r);y+=rowHs.get(r);
            }
            if(!page.isEmpty()||pages.isEmpty())pages.add(page);
            String title=tr("كشف درجات الفصل ")+stuClass+" — "+termLabel(stuTerm)
                +"  •  "+shortDate(stuDate)+(stuSubject.isEmpty()?"":"  •  "+subjectName(stuSubject));
            android.graphics.pdf.PdfDocument doc=new android.graphics.pdf.PdfDocument();
            Paint line=new Paint();line.setColor(Color.rgb(180,190,210));line.setStrokeWidth(0.7f);
            for(int pi=0;pi<pages.size();pi++){
                android.graphics.pdf.PdfDocument.PageInfo info=
                    new android.graphics.pdf.PdfDocument.PageInfo.Builder(W,H,pi+1).create();
                android.graphics.pdf.PdfDocument.Page pg=doc.startPage(info);
                Canvas cv=pg.getCanvas();cv.drawColor(Color.WHITE);
                drawA4HeaderFooter(cv,W,H,title,pi+1,pages.size());
                float cy=top;
                Paint headBg=new Paint();headBg.setColor(NAVY);
                cv.drawRect(margin,cy,W-margin,cy+headH,headBg);
                headP.setTextAlign(Paint.Align.CENTER);
                for(int i=0;i<cols;i++){
                    List<String> w=headCells.get(i);
                    float ty=cy+(headH-w.size()*13)/2+10;
                    for(String part:w){cv.drawText(part,colX[i]+widths[i]/2,ty,headP);ty+=13;}
                }
                cy+=headH;
                for(int r:pages.get(pi)){
                    float rh=rowHs.get(r);
                    if(r%2==1){Paint alt=new Paint();alt.setColor(Color.rgb(240,245,252));
                        cv.drawRect(margin,cy,W-margin,cy+rh,alt);}
                    for(int i=0;i<cols;i++){
                        List<String> w=rows.get(r).get(i);
                        float ty=cy+(rh-w.size()*13)/2+10;
                        if(i==1){
                            cell.setTextAlign(Lang.en?Paint.Align.LEFT:Paint.Align.RIGHT);
                            float nx=Lang.en?colX[i]+5:colX[i]+widths[i]-5;
                            for(String part:w){cv.drawText(part,nx,ty,cell);ty+=13;}
                        }else{
                            cell.setTextAlign(Paint.Align.CENTER);
                            for(String part:w){cv.drawText(part,colX[i]+widths[i]/2,ty,cell);ty+=13;}
                        }
                    }
                    cv.drawLine(margin,cy+rh,W-margin,cy+rh,line);
                    cy+=rh;
                }
                for(int i=0;i<cols;i++)cv.drawLine(colX[i],top,colX[i],cy,line);
                cv.drawLine(W-margin,top,W-margin,cy,line);
                cv.drawRect(margin,top,W-margin,cy,line);
                Paint foot=new Paint(Paint.ANTI_ALIAS_FLAG);
                foot.setTypeface(appFont);foot.setTextSize(9);foot.setColor(Color.rgb(100,110,130));
                foot.setTextAlign(Lang.en?Paint.Align.LEFT:Paint.Align.RIGHT);
                if(cy+16<H-40)cv.drawText(tr("الكويز من 20 والاختبار النهائي من 40 — السلوك والمشاركة والواجب متوسطات أسبوعية من 5"),
                    Lang.en?margin:W-margin,cy+16,foot);
                doc.finishPage(pg);
            }
            java.io.ByteArrayOutputStream out=new java.io.ByteArrayOutputStream();
            doc.writeTo(out);doc.close();
            shareDownload("grade-sheet-"+stuClass+"-"+stuDate+".pdf","application/pdf",
                out.toByteArray(),"مشاركة كشف درجات الفصل");
        }catch(Exception e){
            Toast.makeText(this,tr("تعذّر إنشاء كشف الدرجات"),Toast.LENGTH_LONG).show();}
    }
    Bitmap gradeSheetBitmap(){
        try{
            List<String> students=Store.students(this,stuClass);
            if(students.isEmpty()){
                Toast.makeText(this,tr("لا طلاب في هذا الفصل بعد"),Toast.LENGTH_LONG).show();return null;}
            int W=1754;int H=Math.max(1240,240+(students.size()+1)*52); // معاينة بارتفاع كامل بلا ضغط صفوف
            Bitmap bmp=Bitmap.createBitmap(W,H,Bitmap.Config.ARGB_8888);
            Canvas cv=new Canvas(bmp);
            cv.drawColor(Color.WHITE);
            loadFonts();
            Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
            // العنوان
            p.setColor(NAVY);p.setTypeface(appFontBold);p.setTextSize(42);
            p.setTextAlign(Lang.en?Paint.Align.LEFT:Paint.Align.RIGHT);
            float tx=Lang.en?46:W-46;
            cv.drawText(tr("كشف درجات الفصل ")+stuClass+" — "+termLabel(stuTerm),tx,62,p);
            p.setTextSize(26);p.setTypeface(appFont);p.setColor(Color.rgb(70,80,100));
            String sub=stuDate+(stuSubject.isEmpty()?"":"  •  "+subjectName(stuSubject))
                +"  •  "+tr("عدد الطلاب: ")+students.size();
            cv.drawText(sub,tx,104,p);
            // الأعمدة: م، الاسم، حضور، سلوك، مشاركة، واجب، 4 ميدتيرم (ك1 ك2 نهائي)، متوسط السنة
            String[] heads={tr("م"),tr("الاسم"),tr("الحضور"),tr("سلوك /5"),tr("مشاركة /5"),tr("واجب /5"),
                "M1","M2",tr("متوسط الفصل")};
            float[] widths={52,330,150,110,120,110,220,220,150};
            float tableW=0;for(float w:widths)tableW+=w;
            float scale=(W-72)/tableW;
            for(int i=0;i<widths.length;i++)widths[i]*=scale;
            float x0=36,top=132;
            float rowH=52f;
            float font=Math.max(17f,Math.min(27f,rowH*0.62f));
            // ترتيب الأعمدة بصريًا: عربي من اليمين، إنجليزي من اليسار
            int cols=heads.length;
            float[] colX=new float[cols];
            if(Lang.en){float x=x0;for(int i=0;i<cols;i++){colX[i]=x;x+=widths[i];}}
            else{float x=W-x0;for(int i=0;i<cols;i++){x-=widths[i];colX[i]=x;}}
            Paint line=new Paint();line.setColor(Color.rgb(180,190,210));line.setStrokeWidth(1.4f);
            Paint headBg=new Paint();headBg.setColor(NAVY);
            cv.drawRect(x0,top,W-x0,top+rowH,headBg);
            p.setColor(Color.WHITE);p.setTypeface(appFontBold);p.setTextSize(font);
            p.setTextAlign(Paint.Align.CENTER);
            for(int i=0;i<cols;i++)
                cv.drawText(heads[i],colX[i]+widths[i]/2,top+rowH*0.72f,p);
            p.setTextSize(font*0.8f);p.setColor(Color.rgb(190,215,255));
            for(int i=6;i<8;i++)
                cv.drawText(tr("ك1/ك2/نهائي"),colX[i]+widths[i]/2,top+rowH*0.72f+font*0.85f,p);
            float y=top+rowH;
            for(int r=0;r<students.size();r++){
                String name=students.get(r);
                if(r%2==1){Paint alt=new Paint();alt.setColor(Color.rgb(240,245,252));
                    cv.drawRect(x0,y,W-x0,y+rowH,alt);}
                int[] att=attendanceTotals(name);
                int tot=att[0]+att[1];
                String attTxt=tot==0?"—":att[0]+"/"+tot+" ("+Math.round(100f*att[0]/tot)+"%)";
                double[] wk=weeklyAverages(name);
                String[] cells=new String[cols];
                cells[0]=""+(r+1);cells[1]=name;cells[2]=attTxt;
                for(int f=0;f<3;f++)cells[3+f]=wk[f]<0?"—":String.format(Locale.US,"%.1f",wk[f]);
                int ci=6;
                for(int m=1;m<=2;m++){
                    org.json.JSONObject rec=examRecord(stuTerm,m,false);
                    double q1=examScore(rec,name,"quiz1"),q2=examScore(rec,name,"quiz2"),fn=examScore(rec,name,"final");
                    cells[ci++]=(q1<0?"-":trimNum(q1))+"/"+(q2<0?"-":trimNum(q2))+"/"+(fn<0?"-":trimNum(fn));
                }
                cells[8]=examAvgText(name,stuTerm);
                p.setColor(Color.rgb(20,30,50));p.setTypeface(appFont);p.setTextSize(font);
                for(int i=0;i<cols;i++){
                    if(i==1){p.setTextAlign(Lang.en?Paint.Align.LEFT:Paint.Align.RIGHT);
                        float nx=Lang.en?colX[i]+10:colX[i]+widths[i]-10;
                        String nm=name;
                        while(p.measureText(nm)>widths[i]-16&&nm.length()>4)nm=nm.substring(0,nm.length()-2);
                        cv.drawText(nm,nx,y+rowH*0.72f,p);
                        p.setTextAlign(Paint.Align.CENTER);
                    }else cv.drawText(cells[i],colX[i]+widths[i]/2,y+rowH*0.72f,p);
                }
                cv.drawLine(x0,y+rowH,W-x0,y+rowH,line);
                y+=rowH;
            }
            for(int i=0;i<cols;i++)cv.drawLine(colX[i],top,colX[i],y,line);
            cv.drawLine(W-x0,top,W-x0,y,line);
            cv.drawRect(x0,top,W-x0,y,line);
            p.setColor(Color.rgb(100,110,130));p.setTextSize(22);
            p.setTextAlign(Lang.en?Paint.Align.LEFT:Paint.Align.RIGHT);
            cv.drawText(tr("الكويز من 20 والاختبار النهائي من 40 — السلوك والمشاركة والواجب متوسطات أسبوعية من 5"),tx,H-26,p);
            return bmp;
        }catch(Exception e){
            Toast.makeText(this,tr("تعذّر إنشاء كشف الدرجات"),Toast.LENGTH_LONG).show();return null;}
    }
    void exportStudentCsv(){
        StringBuilder sb=new StringBuilder("\uFEFF");
        sb.append("Attendance week,").append(stuAttWeek).append(",Weekly grades week,").append(stuWeek).append("\n");
        sb.append("No,Name,Attendance,Weekly participation /5,Weekly homework /5,Exams Q1/20 Q2/20 Final/40 (T1M1 ...),Year average,Weekly behavior /5,Weekly note\n");
        for(String[] r:studentReportRows()){
            sb.append(r[0]).append(",\"").append(r[1].replace("\"","\"\"")).append("\",")
              .append(r[2]).append(",").append(r[3]).append(",").append(r[4]).append(",")
              .append(r[5]).append(",").append(r[6]).append(",").append(r[7])
              .append(",\"").append(r[8].replace("\"","\"\"")).append("\"\n");
        }
        try{shareDownload("students-"+stuClass+"-"+stuDate+".csv","text/csv",
            sb.toString().getBytes("UTF-8"),"مشاركة تقرير الطلاب CSV");}
        catch(Exception ignored){}
    }
    List<String[]> studentReportLines(){
        List<String[]> lines=new ArrayList<>();
        lines.add(new String[]{tr("تقرير طلاب الفصل ")+stuClass+" — "+shortDate(stuDate),"2"});
        lines.add(new String[]{tr("أسبوع الحضور ")+stuAttWeek+"  •  "+tr("أسبوع الدرجات ")+stuWeek
            +(stuSubject.isEmpty()?"":"  •  "+subjectName(stuSubject)),"0"});
        lines.add(new String[]{tr("الاسم | الحضور | مشاركة الأسبوع /٥ | واجب الأسبوع /٥ | الاختبارات | متوسط السنة | سلوك الأسبوع /٥"),"1"});
        for(String[] r:studentReportRows()){
            lines.add(new String[]{r[0]+". "+r[1]+"  |  "+r[2]+"  |  "+r[3]+"  |  "+r[4]
                +"  |  "+r[5]+"  |  "+r[6]+"  |  "+r[7],"0"});
            if(!r[8].isEmpty())addReportNote(lines,"      ",r[8]);
        }
        return lines;
    }
    Bitmap studentReportBitmap(){
        return reportBitmap(studentReportLines(),1240);
    }
    void exportStudentImage(){
        imagePreviewDialog("📋 تقرير الطلاب — "+stuClass,studentReportBitmap(),
            "students-report-"+stuClass+"-"+stuDate,"مشاركة تقرير الطلاب");}
    void exportStudentPdf(){
        exportLinesPdfA4(studentReportLines(),tr("تقرير طلاب الفصل ")+stuClass+" — "+shortDate(stuDate),
            "students-"+stuClass+"-"+stuDate,"مشاركة تقرير الطلاب PDF");
    }

    // ===== مسح مدخلات محددة من الإعدادات =====
    void clearDataDialog(){
        final String[] labels={
            "مسح كافة بيانات التطبيق",
            "الجدول كاملًا (كل الحصص)",
            "حصص المدرسين فقط",
            "حصص الفصول فقط",
            "الإشراف",
            "الحضور والغياب",
            "المشاركات والواجب والسلوك",
            "أسماء الطلاب",
            "درجات الاختبارات",
            "التقويم المدرسي والعطل والإجازات",
            "الاحتياطي والتبديل",
            "الإعدادات والتقويم الأكاديمي والقفل والويدجت"};
        final boolean[] checked=new boolean[labels.length];
        LinearLayout form=col();form.setLayoutDirection(dir());
        form.setPadding(dp(20),dp(8),dp(20),dp(8));
        form.addView(tv("اختيار «مسح كافة بيانات التطبيق» يحدّد كل الفئات لمسح كل معلومات التطبيق، وإلغاء أي فئة يلغي التحديد الكامل.",13,C_MUTED,false));
        final List<CheckBox> boxes=new ArrayList<>();
        final boolean[] syncing={false};
        for(int i=0;i<labels.length;i++){
            final int idx=i;
            CheckBox cb=styledCheckBox();cb.setText(tr(labels[i]));
            cb.setTextSize(15*fontScale);cb.setSingleLine(false);
            if(i==0){cb.setTextColor(accentText(RED));cb.setTypeface(appFontBold);}
            cb.setPadding(dp(6),dp(10),dp(6),dp(10));
            cb.setOnCheckedChangeListener((b,isChecked)->{
                if(syncing[0])return;
                syncing[0]=true;
                if(idx==0){
                    // تحديد الكل / إلغاء الكل
                    for(int k=0;k<labels.length;k++){checked[k]=isChecked;boxes.get(k).setChecked(isChecked);}
                }else{
                    checked[idx]=isChecked;
                    boolean all=true;
                    for(int k=1;k<labels.length;k++)if(!checked[k])all=false;
                    checked[0]=all;boxes.get(0).setChecked(all);
                }
                syncing[0]=false;});
            boxes.add(cb);form.addView(cb);
        }
        ScrollView sv=new ScrollView(this);sv.addView(form);
        dlgBuilder().setTitle(tr("🗑 مسح مدخلات محددة")).setView(sv)
            .setPositiveButton(tr("متابعة المسح"),(d,w)->{
                List<String> sel=new ArrayList<>();
                for(int i=1;i<labels.length;i++)if(checked[i])sel.add(tr(labels[i]));
                if(sel.isEmpty()){
                    Toast.makeText(this,tr("لم تختر شيئًا للمسح"),Toast.LENGTH_SHORT).show();return;}
                StringBuilder sb=new StringBuilder();
                sb.append(tr("سيتم مسح ما يلي نهائيًا من التطبيق:")).append("\n");
                for(String x:sel)sb.append("• ").append(x).append("\n");
                sb.append(tr("لا يمكن التراجع. يُنصح بعمل نسخة احتياطية أولًا من «المزيد»."));
                if(checked[0])confirmWipeAll(sb.toString(),checked);
                else dlgBuilder().setTitle(tr("⚠️ تأكيد المسح"))
                    .setMessage(sb.toString())
                    .setPositiveButton(tr("نعم، امسح المحدد"),(d2,w2)->clearSelectedData(checked))
                    .setNegativeButton(tr("إلغاء"),null).show();
            })
            .setNegativeButton(tr("إلغاء"),null).show();
    }
    /** تأكيد قوي لمسح كافة البيانات: كتابة كلمة المسح صراحة */
    void confirmWipeAll(String summary,boolean[] checked){
        LinearLayout form=col();form.setLayoutDirection(dir());
        form.setPadding(dp(20),dp(8),dp(20),dp(8));
        form.addView(tvRaw(summary,14,C_TEXT,false));
        form.addView(tv("⚠️ سيُمسح كل شيء داخل التطبيق: الجداول والإشراف ومتابعة الطلاب والحضور والدرجات والتقويم والإعدادات والقفل والويدجت، وتصبح أيام الدراسة المحسوبة 0 وأسابيع الدراسة 0 ولا تُحتسب إجازات ولا أيام اختبارات حتى تحديث التقويم الأكاديمي (السعودي/المصري) من الإنترنت من الجهة الرسمية التعليمية. ملفات مجلد schedule الخارجية (النسخ والصور والتقارير) لا تُمس.",14,accentText(RED),true));
        form.addView(tv("للتأكيد اكتب كلمة «مسح» ثم اضغط زر المسح:",14,C_TEXT,true));
        EditText word=input("مسح");word.setGravity(Gravity.CENTER);form.addView(word);
        ScrollView sv=new ScrollView(this);sv.addView(form);
        dlgBuilder().setTitle(tr("⚠️ مسح كافة بيانات التطبيق")).setView(sv)
            .setPositiveButton(tr("نعم، امسح كافة البيانات"),(d,w)->{
                String v=word.getText().toString().trim();
                if(!v.equals("مسح")&&!v.equalsIgnoreCase("DELETE")){
                    Toast.makeText(this,tr("لم تُكتب كلمة «مسح» — لم يُمسح شيء"),Toast.LENGTH_LONG).show();
                    confirmWipeAll(summary,checked);return;}
                clearSelectedData(checked);})
            .setNegativeButton(tr("إلغاء"),null).show();
    }
    void clearSelectedData(boolean[] c){
        // 0 الكل 1 الجدول 2 مدرسين 3 فصول 4 إشراف 5 حضور 6 مشاركات/واجب/سلوك
        // 7 أسماء 8 درجات 9 تقويم/إجازات 10 احتياطي 11 إعدادات/تقويم أكاديمي/قفل/ويدجت
        if(c[0]){
            Store.clearAllData(this);
            entries=new ArrayList<>();attMarks.clear();stuUndoStack.clear();stuLastOrder.clear();
            stuClass="";attClass="";gradeClass="";stuDate="";stuSubject="";stuFocus="";stuSearch="";
            stuSection=0;stuWeek=0;stuAttWeek=0;stuAttDay=-1;stuTerm=1;stuMidterm=1;stuTermInit=false;
            dutyFilter=0;dutySearch="";settingsQuery="";gridSelected="الجدول كاملًا";
            cachedDutyCount=-1;unlocked=true;
            applyAppIcon(0);Lang.init(this);
            scheduleAllAsync();
            Toast.makeText(this,tr("تم مسح كافة بيانات التطبيق ✅ أيام الدراسة المحسوبة الآن 0 حتى تحديث التقويم الأكاديمي"),Toast.LENGTH_LONG).show();
            rebuildInPlace();
            return;
        }
        if(c[1]||c[2]||c[3]){
            List<Store.Entry> keep=new ArrayList<>();
            for(Store.Entry e:entries){
                boolean classEntry="class".equals(e.source);
                boolean teacherEntry=!classEntry&&!e.teacher.trim().isEmpty();
                if(c[1])continue;
                if(c[2]&&teacherEntry)continue;
                if(c[3]&&classEntry)continue;
                keep.add(e);
            }
            entries=keep;Store.save(this,entries);
        }
        if(c[4])Store.saveDuties(this,new ArrayList<>());
        if(c[5]){
            Store.putJsonArray(this,"attendance",new org.json.JSONArray());
            org.json.JSONArray a=Store.jsonArray(this,"studentRecords");
            for(int i=0;i<a.length();i++){org.json.JSONObject o=a.optJSONObject(i);
                if(o!=null)try{o.put("marks",new org.json.JSONObject());o.put("triState",1);}catch(Exception ignored){}}
            Store.putJsonArray(this,"studentRecords",a);
        }
        if(c[6]){
            org.json.JSONArray a=Store.jsonArray(this,"studentRecords");
            for(int i=0;i<a.length();i++){org.json.JSONObject o=a.optJSONObject(i);
                if(o!=null)try{o.put("participation",new org.json.JSONObject());
                    o.put("homework",new org.json.JSONObject());
                    o.put("behavior",new org.json.JSONObject());
                    o.put("behaviorNotes",new org.json.JSONObject());}catch(Exception ignored){}}
            Store.putJsonArray(this,"studentRecords",a);
            Store.putJsonArray(this,"weeklyGrades",new org.json.JSONArray());
        }
        stuUndoStack.clear();if(c[7])Store.putJsonObject(this,"students",new org.json.JSONObject());
        if(c[8]){Store.putJsonArray(this,"grades",new org.json.JSONArray());Store.putJsonArray(this,"examGrades",new org.json.JSONArray());}
        if(c[5]&&c[6]&&c[7]&&c[8])Store.putJsonArray(this,"studentRecords",new org.json.JSONArray());
        if(c[9]){Store.putJsonArray(this,"events",new org.json.JSONArray());Store.saveHolidays(this,new java.util.ArrayList<>());}
        if(c[10])Store.saveCovers(this,new ArrayList<>());
        if(c[11]){Store.clearSettingsData(this);applyAppIcon(0);Lang.init(this);unlocked=true;
            stuWeek=0;stuAttWeek=0;}
        attMarks.clear();stuClass="";attClass="";gradeClass="";
        scheduleAllAsync();
        Toast.makeText(this,tr(c[11]
            ?"تم مسح المحدد ✅ أيام الدراسة المحسوبة الآن 0 حتى تحديث التقويم الأكاديمي"
            :"تم مسح المدخلات المحددة ✅"),Toast.LENGTH_LONG).show();
        rebuildInPlace();
    }

    // ===== 7+8) كتم تلقائي + قفل =====
    LinearLayout settingsExtraCard(){
        LinearLayout wrap=col();
        LinearLayout c=card();
        LinearLayout r=rowL();
        LinearLayout texts=col();
        texts.addView(tv("🔕 كتم تلقائي أثناء الحصص",16,C_TEXT,true));
        texts.addView(tv("يُكتم الهاتف (عدم إزعاج أو اهتزاز) مع بداية حصتك ويرجع صوته بعد نهايتها.",13,C_MUTED,false));
        r.addView(texts,new LinearLayout.LayoutParams(0,-2,1));
        Switch sw=styledSwitch();sw.setChecked(Store.autoMute(this));
        sw.setOnCheckedChangeListener((b,chk)->{
            Store.setAutoMute(this,chk);scheduleAllAsync();
            if(chk&&Build.VERSION.SDK_INT>=23){
                android.app.NotificationManager nm=(android.app.NotificationManager)getSystemService(NOTIFICATION_SERVICE);
                if(!nm.isNotificationPolicyAccessGranted())
                    dlgBuilder().setTitle(tr("🔕 إذن عدم الإزعاج"))
                        .setMessage(tr("للكتم الكامل اسمح للتطبيق بالوصول إلى وضع عدم الإزعاج. بدونه سيستخدم وضع الاهتزاز."))
                        .setPositiveButton(tr("فتح الإعدادات"),(d,w)->{
                            try{startActivity(new Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS));}
                            catch(Exception ignored){}})
                        .setNegativeButton(tr("لاحقًا"),null).show();
            }
            Toast.makeText(this,tr(chk?"تم تفعيل الكتم التلقائي أثناء الحصص":"تم إيقاف الكتم التلقائي"),Toast.LENGTH_SHORT).show();});
        r.addView(sw);c.addView(r);
        LinearLayout r2=rowL();
        LinearLayout texts2=col();
        texts2.addView(tv("🔐 قفل التطبيق (بصمة / رمز)",16,C_TEXT,true));
        texts2.addView(tv(Store.lockEnabled(this)?"القفل مفعّل: يُطلب عند فتح التطبيق وبعد تركه دقيقة."
            :"احمِ بيانات الطلاب والدرجات برمز، مع البصمة إن توفرت.",13,C_MUTED,false));
        r2.addView(texts2,new LinearLayout.LayoutParams(0,-2,1));
        Switch lsw=styledSwitch();lsw.setChecked(Store.lockEnabled(this));
        lsw.setOnCheckedChangeListener((b,chk)->{
            if(chk)pinDialog();
            else dlgBuilder().setTitle(tr("🔐 إيقاف القفل"))
                .setMessage(tr("سيفتح التطبيق دون رمز أو بصمة. هل تتابع؟"))
                .setPositiveButton(tr("إيقاف القفل"),(d,w)->{Store.setPin(this,"");rebuildInPlace();})
                .setNegativeButton(tr("إلغاء"),(d,w)->rebuildInPlace()).show();
        });
        r2.addView(lsw);c.addView(r2);
        wrap.addView(c);return wrap;
    }
    void pinDialog(){
        LinearLayout form=col();form.setLayoutDirection(dir());form.setPadding(dp(20),dp(10),dp(20),dp(10));
        EditText p1=input("رمز جديد (4 أرقام على الأقل)");
        p1.setInputType(InputType.TYPE_CLASS_NUMBER|InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        EditText p2=input("أعد كتابة الرمز");
        p2.setInputType(InputType.TYPE_CLASS_NUMBER|InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        form.addView(p1);form.addView(p2);
        dlgBuilder().setTitle(tr("🔐 تعيين رمز القفل")).setView(form)
            .setPositiveButton(tr("حفظ الرمز"),(d,w)->{
                String a=p1.getText().toString().trim(),b2=p2.getText().toString().trim();
                if(a.length()<4||!a.equals(b2)){
                    Toast.makeText(this,tr("الرمز 4 أرقام على الأقل ويجب تطابق الكتابتين"),Toast.LENGTH_LONG).show();
                    rebuildInPlace();return;}
                Store.setPin(this,a);unlocked=true;rebuildInPlace();
                Toast.makeText(this,tr("تم تفعيل قفل التطبيق 🔐"),Toast.LENGTH_LONG).show();})
            .setNegativeButton(tr("إلغاء"),(d,w)->rebuildInPlace()).show();
    }
    void lockScreen(){
        Lang.init(this);palette();
        getWindow().getDecorView().setLayoutDirection(dir());
        LinearLayout root=col();root.setLayoutDirection(dir());root.setGravity(Gravity.CENTER);
        root.setPadding(dp(28),dp(28),dp(28),dp(28));
        root.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
            new int[]{NAVY,Color.rgb(14,116,144),TEAL}));
        TextView lock=tv("🔐",54,Color.WHITE,true);lock.setGravity(Gravity.CENTER);root.addView(lock);
        TextView t=tv("جدول المدرسة مقفل",24,Color.WHITE,true);t.setGravity(Gravity.CENTER);root.addView(t);
        TextView sub=tv("أدخل الرمز أو استخدم البصمة",15,Color.argb(230,255,255,255),false);
        sub.setGravity(Gravity.CENTER);root.addView(sub);
        EditText pin=input("الرمز");
        pin.setInputType(InputType.TYPE_CLASS_NUMBER|InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        pin.setGravity(Gravity.CENTER);root.addView(pin);
        Button open=primaryBtn("فتح التطبيق",GREEN);
        open.setLayoutParams(fullW(54));
        open.setOnClickListener(v->{
            if(Store.checkPin(this,pin.getText().toString().trim())){
                unlocked=true;buildShell();
            }else Toast.makeText(this,tr("الرمز غير صحيح"),Toast.LENGTH_LONG).show();});
        root.addView(open);
        if(Build.VERSION.SDK_INT>=28){
            Button bio=ghostBtn("👆 الفتح بالبصمة",Color.WHITE);
            bio.setLayoutParams(fullW(50));
            bio.setOnClickListener(v->tryBiometric());
            root.addView(bio);
        }
        setContentView(root);
        if(Build.VERSION.SDK_INT>=28)tryBiometric();
    }
    void tryBiometric(){
        if(Build.VERSION.SDK_INT<28)return;
        try{
            android.hardware.biometrics.BiometricPrompt prompt=
                new android.hardware.biometrics.BiometricPrompt.Builder(this)
                    .setTitle(tr("فتح جدول المدرسة"))
                    .setSubtitle(tr("استخدم بصمتك أو أدخل الرمز"))
                    .setNegativeButton(tr("استخدام الرمز"),getMainExecutor(),(d,w)->{})
                    .build();
            prompt.authenticate(new android.os.CancellationSignal(),getMainExecutor(),
                new android.hardware.biometrics.BiometricPrompt.AuthenticationCallback(){
                    public void onAuthenticationSucceeded(
                        android.hardware.biometrics.BiometricPrompt.AuthenticationResult result){
                        unlocked=true;buildShell();
                    }
                });
        }catch(Exception ignored){}
    }
}
