package com.sky.teacherschedule;
import android.content.*;
import org.json.*;
import java.util.*;
public class Store {
    public static final String[] DAYS={"الأحد","الاثنين","الثلاثاء","الأربعاء","الخميس"};
    public static class Entry{
        public long id; public String teacher="",subject="",classes="",notes="",supervisor="",source=""; // source: class|teacher|manual
        public int day,start,end; // minutes
    }
    /** حصة احتياطي أو تبديل بتاريخ محدد */
    public static class Cover{
        public long id; public String date="",teacher="",subject="",classes="",kind="احتياطي",withTeacher="",notes="";
        public int start,end;
    }
    static String coversRaw=null;static List<Cover> coversCache=null;
    public static List<Cover> loadCovers(Context c){
        String raw=prefs(c).getString("covers","[]");
        if(coversCache!=null&&raw!=null&&raw.equals(coversRaw))return new ArrayList<>(coversCache);
        List<Cover> out=new ArrayList<>();
        try{
            JSONArray a=new JSONArray(raw);
            for(int i=0;i<a.length();i++){JSONObject o=a.getJSONObject(i);Cover v=new Cover();
                v.id=o.optLong("id");v.date=o.optString("date");v.teacher=o.optString("teacher");
                v.subject=o.optString("subject");v.classes=o.optString("classes");v.kind=o.optString("kind","احتياطي");
                v.withTeacher=o.optString("withTeacher");v.notes=o.optString("notes");
                v.start=o.optInt("start");v.end=o.optInt("end");out.add(v);}
        }catch(Exception ignored){}
        Collections.sort(out,(x,y)->x.date.equals(y.date)?x.start-y.start:x.date.compareTo(y.date));
        coversRaw=raw;coversCache=out;return new ArrayList<>(out);
    }
    public static void saveCovers(Context c,List<Cover> list){
        JSONArray a=new JSONArray();
        for(Cover v:list){JSONObject o=new JSONObject();
            try{o.put("id",v.id);o.put("date",v.date);o.put("teacher",v.teacher);o.put("subject",v.subject);
            o.put("classes",v.classes);o.put("kind",v.kind);o.put("withTeacher",v.withTeacher);
            o.put("notes",v.notes);o.put("start",v.start);o.put("end",v.end);}catch(Exception ignored){}
            a.put(o);}
        prefs(c).edit().putString("covers",a.toString()).apply();
    }
    public static int colorTheme(Context c){return prefs(c).getInt("colorTheme",0);}
    public static void setColorTheme(Context c,int v){prefs(c).edit().putInt("colorTheme",v).apply();}
    public static int fontSize(Context c){return prefs(c).getInt("fontSize",1);} // قديم: 0 صغير 1 متوسط 2 كبير
    public static void setFontSize(Context c,int v){prefs(c).edit().putInt("fontSize",v).apply();}
    /** حجم الخط العربي بالنسبة المئوية 70-150، يرث الإعداد القديم عند أول مرة */
    public static int fontScaleAr(Context c){
        int v=prefs(c).getInt("fontScaleAr",-1);
        if(v<0)v=new int[]{90,100,115}[Math.max(0,Math.min(2,fontSize(c)))];
        return Math.max(70,Math.min(150,v));}
    public static void setFontScaleAr(Context c,int v){
        prefs(c).edit().putInt("fontScaleAr",Math.max(70,Math.min(150,v))).apply();}
    /** حجم الخط الإنجليزي بالنسبة المئوية 70-150، يرث الإعداد القديم عند أول مرة */
    public static int fontScaleEn(Context c){
        int v=prefs(c).getInt("fontScaleEn",-1);
        if(v<0)v=new int[]{90,100,115}[Math.max(0,Math.min(2,fontSize(c)))];
        return Math.max(70,Math.min(150,v));}
    public static void setFontScaleEn(Context c,int v){
        prefs(c).edit().putInt("fontScaleEn",Math.max(70,Math.min(150,v))).apply();}
    public static int attWeek(Context c){int t=totalWeeks(c);return t<=0?0:Math.max(1,Math.min(t,prefs(c).getInt("attWeek",1)));}
    // ===== التقويم الأكاديمي: فصلان دراسيان + إجازات، أسابيع الأحد–الخميس =====
    public static class Holiday{public long id;public String name="",start="",end="",kind="إجازة",source="";}
    public static class WeekInfo{public int num,term,termWeek;public String start="",end="";
        public boolean[] holidayDay=new boolean[5];public String[] holidayName=new String[5];
        public boolean partialHoliday(){for(boolean b:holidayDay)if(b)return true;return false;}}
    // ===== تخزين مؤقت للتقويم: يمنع إعادة تحليل الإجازات وحساب الأسابيع داخل الحلقات (سبب تهنيج) =====
    static String calCacheKey=null; static List<WeekInfo> calCacheWeeks=null; static List<Holiday> calCacheHolidays=null;
    static String calKey(Context c){
        SharedPreferences pr=prefs(c);
        return pr.getBoolean("calReady",false)+"|"+pr.getString("term1Start","")+"|"+pr.getString("term1End","")+"|"
            +pr.getString("term2Start","")+"|"+pr.getString("term2End","")+"|"
            +pr.getString("schoolYearStart","")+"|"+pr.getString("holidays","[]");}
    /** هل حدّد المستخدم أسابيع الفصلين صراحة في الإعدادات؟ (الأربعة تواريخ موجودة وصحيحة ومرتبة) */
    public static boolean calendarDefined(Context c){
        String t1s=prefDate(c,"term1Start",""),t1e=prefDate(c,"term1End",""),
               t2s=prefDate(c,"term2Start",""),t2e=prefDate(c,"term2End","");
        if(t1s.isEmpty()||t1e.isEmpty()||t2s.isEmpty()||t2e.isEmpty())return false;
        return t1e.compareTo(t1s)>=0&&t2e.compareTo(t2s)>=0&&t2s.compareTo(t1e)>0;}
    /** هل بيانات التقويم الأكاديمي محدّثة ومفعّلة للحساب؟
        بعد مسح كافة البيانات (أو قبل أول تحديث) تكون false: أيام وأسابيع الدراسة
        المحسوبة 0، ولا تُحتسب إجازات ولا أيام اختبارات، حتى يُختار التقويم
        السعودي/المصري ويُجلب بنجاح من مصدره الرسمي التعليمي عبر الإنترنت.
        توافقًا مع النسخ السابقة: تقويم محدد أصلًا قبل هذا الإصدار يبقى مفعّلًا. */
    public static boolean academicReady(Context c){
        if(prefs(c).contains("calReady"))return prefs(c).getBoolean("calReady",false);
        return calendarDefined(c);}
    public static void setAcademicReady(Context c,boolean v){
        prefs(c).edit().putBoolean("calReady",v).apply();calCacheKey=null;calCacheWeeks=null;}
    /** أيام الدراسة المحسوبة (الأحد–الخميس داخل الفصلين دون أيام الإجازات)؛ 0 قبل تحديث التقويم */
    public static int studyDays(Context c){
        if(!academicReady(c))return 0;int n=0;
        for(WeekInfo w:weeks(c))for(int d=0;d<5;d++)if(!w.holidayDay[d])n++;
        return n;}
    /** أيام الإجازات/العطل المحسوبة (أيام دراسة واقعة داخل إجازة)؛ 0 قبل تحديث التقويم */
    public static int holidayDays(Context c){
        if(!academicReady(c))return 0;int n=0;
        for(WeekInfo w:weeks(c))for(int d=0;d<5;d++)
            if(w.holidayDay[d]&&w.holidayName[d]!=null&&!"خارج الفصل".equals(w.holidayName[d]))n++;
        return n;}
    /** أيام الاختبارات المحسوبة من أحداث التقويم (الأحد–الخميس، دون تكرار)؛ 0 قبل تحديث التقويم */
    public static int examDays(Context c){
        if(!academicReady(c))return 0;
        Set<String> days=new HashSet<>();JSONArray ev=jsonArray(c,"events");
        for(int i=0;i<ev.length();i++){JSONObject o=ev.optJSONObject(i);
            if(o==null||!"اختبار".equals(o.optString("kind")))continue;
            String a=o.optString("date"),b=o.optString("endDate",a);
            Calendar cur=parseDate(a);if(cur==null||parseDate(b)==null)continue;
            int guard=0;
            while(fmtDate(cur).compareTo(b)<=0&&guard++<120){
                int dow=cur.get(Calendar.DAY_OF_WEEK);
                if(dow>=Calendar.SUNDAY&&dow<=Calendar.THURSDAY)days.add(fmtDate(cur));
                cur.add(Calendar.DAY_OF_YEAR,1);}}
        return days.size();}
    /** مسح كافة بيانات التطبيق الداخلية: كل التفضيلات (بيانات+إعدادات+تقويم+قفل)
        وإعدادات الويدجت وحالة المحدّث، مع بقاء أيام الدراسة 0 حتى تحديث التقويم.
        الملفات الخارجية في مجلد schedule (نسخ/صور/تقارير) لا تُمس. */
    public static void clearAllData(Context c){
        prefs(c).edit().clear().putBoolean("calReady",false).apply();
        c.getSharedPreferences("widgets",Context.MODE_PRIVATE).edit().clear().apply();
        c.getSharedPreferences("updater",Context.MODE_PRIVATE).edit().clear().apply();
        jsonRawCache.clear();jsonArrCache.clear();jsonObjCache.clear();
        calCacheKey=null;calCacheWeeks=null;calCacheHolidays=null;}
    /** مسح الإعدادات والتقويم الأكاديمي فقط (دون بيانات الجداول/الطلاب):
        تصبح أيام/أسابيع الدراسة 0 حتى تحديث التقويم من الجهة الرسمية. */
    public static void clearSettingsData(Context c){
        SharedPreferences.Editor ed=prefs(c).edit();
        for(String k:new String[]{"myTeacher","dark","langEn","colorTheme","fontSize",
            "fontScaleAr","fontScaleEn","appIcon","alertSound","dutyAlert","dutyLead",
            "lessonAlert","schoolBell","autoMute","autoBackup","lastAutoBackup","lead",
            "lockEnabled","pinHash","attWeek","oldAttMigrated","examMaxV2","prevRinger",
            "term1Start","term1End","term2Start","term2End","schoolYearStart",
            "calCountry","calAutoUpdate","calCacheJson","calSuppressed","calTermManual",
            "calLastCheck","calLastUpdated","calLastStatus","calDataUpdated","calYear",
            "calSourceAr","calSourceEn","calSourceUrl"})
            ed.remove(k);
        ed.putBoolean("calReady",false).apply();
        c.getSharedPreferences("widgets",Context.MODE_PRIVATE).edit().clear().apply();
        c.getSharedPreferences("updater",Context.MODE_PRIVATE).edit().clear().apply();
        calCacheKey=null;calCacheWeeks=null;calCacheHolidays=null;}
    static String prefDate(Context c,String key,String def){
        String v=prefs(c).getString(key,"");
        return v!=null&&v.matches("\\d{4}-\\d{2}-\\d{2}")?v:def;}
    static String addDays(String iso,int n){Calendar cal=parseDate(iso);if(cal==null)cal=Calendar.getInstance();
        cal.add(Calendar.DAY_OF_YEAR,n);return fmtDate(cal);}
    static String sundayOf(String iso){Calendar cal=parseDate(iso);if(cal==null)cal=Calendar.getInstance();
        while(cal.get(Calendar.DAY_OF_WEEK)!=Calendar.SUNDAY)cal.add(Calendar.DAY_OF_YEAR,-1);return fmtDate(cal);}
    /** بداية العام الدراسي (أحد) yyyy-MM-dd؛ الافتراضي: الأحد قبل ١ سبتمبر */
    public static String schoolYearStart(Context c){return termStart(c,1);}
    public static void setSchoolYearStart(Context c,String v){setTermStart(c,1,v);}
    public static String termStart(Context c,int term){
        if(term==1){String v=prefDate(c,"term1Start","");
            if(!v.isEmpty())return sundayOf(v);
            v=prefDate(c,"schoolYearStart","");
            if(!v.isEmpty())return sundayOf(v);
            Calendar now=Calendar.getInstance();
            int y=now.get(Calendar.MONTH)>=6?now.get(Calendar.YEAR):now.get(Calendar.YEAR)-1;
            Calendar cal=Calendar.getInstance();cal.clear();cal.set(y,Calendar.SEPTEMBER,1);
            while(cal.get(Calendar.DAY_OF_WEEK)!=Calendar.SUNDAY)cal.add(Calendar.DAY_OF_YEAR,-1);
            return fmtDate(cal);}
        String v=prefDate(c,"term2Start","");
        return v.isEmpty()?addDays(termEnd(c,1),3):sundayOf(v);}
    public static String termEnd(Context c,int term){
        String v=prefDate(c,term==1?"term1End":"term2End","");
        if(!v.isEmpty())return v;
        // افتراضي متوافق مع القديم: ١٤ أسبوعًا لكل فصل (٢٨ إجمالًا)
        return addDays(termStart(c,term),13*7+4);}
    public static void setTermStart(Context c,int term,String v){
        if(v==null||!v.matches("\\d{4}-\\d{2}-\\d{2}"))return;
        prefs(c).edit().putString(term==1?"term1Start":"term2Start",v)
            .putString("schoolYearStart",termStart(c,1)).apply();}
    /** بداية الفصل كما هي (قد تكون سبتًا في التقويم المصري) */
    public static String termStartExact(Context c,int term){
        String v=prefDate(c,term==1?"term1Start":"term2Start","");
        return v.isEmpty()?termStart(c,term):v;}
    public static void setTermEnd(Context c,int term,String v){
        if(v!=null&&v.matches("\\d{4}-\\d{2}-\\d{2}"))
            prefs(c).edit().putString(term==1?"term1End":"term2End",v).apply();}
    public static List<Holiday> holidays(Context c){
        String key=calKey(c);
        if(key.equals(calCacheKey)&&calCacheHolidays!=null)return new ArrayList<>(calCacheHolidays);
        List<Holiday> out=new ArrayList<>();
        try{JSONArray a=new JSONArray(prefs(c).getString("holidays","[]"));
            for(int i=0;i<a.length();i++){JSONObject o=a.optJSONObject(i);if(o==null)continue;
                Holiday h=new Holiday();h.id=o.optLong("id",i+1);h.name=o.optString("name");
                h.start=o.optString("start");h.end=o.optString("end",h.start);h.kind=o.optString("kind","إجازة");if(h.kind.isEmpty())h.kind="إجازة";h.source=o.optString("source","");
                if(parseDate(h.start)!=null&&parseDate(h.end)!=null)out.add(h);}}catch(Exception ignored){}
        Collections.sort(out,(x,y)->x.start.compareTo(y.start));
        calCacheKey=key;calCacheHolidays=new ArrayList<>(out);calCacheWeeks=null;
        return out;}
    public static void saveHolidays(Context c,List<Holiday> list){
        JSONArray a=new JSONArray();
        for(Holiday h:list){JSONObject o=new JSONObject();
            try{o.put("id",h.id);o.put("name",h.name);o.put("start",h.start);o.put("end",h.end);o.put("kind",h.kind);o.put("source",h.source==null?"":h.source);}catch(Exception ignored){}
            a.put(o);}
        prefs(c).edit().putString("holidays",a.toString()).apply();}
    public static String holidayNameOn(Context c,String date){
        if(!academicReady(c))return "";
        for(Holiday h:holidays(c))if(date.compareTo(h.start)>=0&&date.compareTo(h.end)<=0)
            return h.name.isEmpty()?"إجازة":h.name;
        return "";}
    public static boolean isHoliday(Context c,String date){return !holidayNameOn(c,date).isEmpty();}
    /** أسابيع الدراسة: كل أحد داخل حدود الفصل، وتُستبعد الأسابيع التي كل أيامها إجازة من الترقيم */
    public static List<WeekInfo> weeks(Context c){
        if(!academicReady(c))return new ArrayList<>();
        String key=calKey(c);
        if(key.equals(calCacheKey)&&calCacheWeeks!=null)return calCacheWeeks;
        List<WeekInfo> out=new ArrayList<>();int num=0;
        for(int term=1;term<=2;term++){
            Calendar cur=parseDate(termStart(c,term));Calendar end=parseDate(termEnd(c,term));
            if(cur==null||end==null||end.before(cur))continue;
            int tw=0,guard=0;
            while(!cur.after(end)&&guard++<60){
                WeekInfo w=new WeekInfo();w.term=term;w.start=fmtDate(cur);w.end=addDays(w.start,4);
                boolean allHoliday=true;
                for(int d=0;d<5;d++){String dt=addDays(w.start,d);
                    w.holidayName[d]=holidayNameOn(c,dt);w.holidayDay[d]=!w.holidayName[d].isEmpty();
                    if(dt.compareTo(termEnd(c,term))>0||dt.compareTo(termStartExact(c,term))<0){w.holidayDay[d]=true;if(w.holidayName[d].isEmpty())w.holidayName[d]="خارج الفصل";}
                    if(!w.holidayDay[d])allHoliday=false;}
                if(!allHoliday){w.num=++num;w.termWeek=++tw;out.add(w);}
                cur.add(Calendar.DAY_OF_YEAR,7);}}
        calCacheKey=key;calCacheWeeks=out;
        return out;}
    /** الأسبوع الدراسي الحالي لتاريخ اليوم، أو null إن لم نكن داخل أسبوع دراسة */
    public static WeekInfo currentWeek(Context c){
        String today=fmtDate(Calendar.getInstance());
        for(WeekInfo w:weeks(c))
            if(today.compareTo(w.start)>=0&&today.compareTo(addDays(w.start,6))<=0)return w;
        return null;}
    /** أقرب أسبوع دراسة قادم بعد اليوم، أو null إن انتهت السنة */
    public static WeekInfo nextWeek(Context c){
        String today=fmtDate(Calendar.getInstance());
        for(WeekInfo w:weeks(c))if(w.start.compareTo(today)>0)return w;
        return null;}
    public static int totalWeeks(Context c){return weeks(c).size();}
    public static WeekInfo weekInfo(Context c,int week){
        List<WeekInfo> ws=weeks(c);
        if(ws.isEmpty())return null;
        return ws.get(Math.max(1,Math.min(ws.size(),week))-1);}
    public static Calendar parseDate(String s){
        if(s==null)return null;
        String[] p=s.split("-");if(p.length!=3)return null;
        try{Calendar cal=Calendar.getInstance();cal.clear();
            cal.set(Integer.parseInt(p[0]),Integer.parseInt(p[1])-1,Integer.parseInt(p[2]));
            return cal;}catch(Exception e){return null;}
    }
    public static String fmtDate(Calendar cal){
        return String.format(Locale.US,"%04d-%02d-%02d",
            cal.get(Calendar.YEAR),cal.get(Calendar.MONTH)+1,cal.get(Calendar.DAY_OF_MONTH));}
    /** تاريخ يوم دراسي حسب التقويم الأكاديمي: اليوم ٠=الأحد … ٤=الخميس */
    public static String weekDayDate(Context c,int week,int day){
        WeekInfo w=weekInfo(c,week);
        return w==null?"":addDays(w.start,Math.max(0,Math.min(4,day)));}
    /** رقم الأسبوع الدراسي لتاريخ؛ أيام الإجازة/بين الفصلين تُقرَّب لأقرب أسبوع دراسة */
    public static int weekOfDate(Context c,String date){
        if(!academicReady(c))return 0;
        if(parseDate(date)==null)return attWeek(c);
        List<WeekInfo> ws=weeks(c);int best=1;long bestDiff=Long.MAX_VALUE;
        for(WeekInfo w:ws){
            if(date.compareTo(w.start)>=0&&date.compareTo(addDays(w.start,6))<=0)return w.num;
            long diff=Math.abs(parseDate(date).getTimeInMillis()-parseDate(w.start).getTimeInMillis());
            if(diff<bestDiff){bestDiff=diff;best=w.num;}}
        return best;}
    public static void setAttWeek(Context c,int v){int t=totalWeeks(c);prefs(c).edit().putInt("attWeek",t<=0?0:Math.max(1,Math.min(t,v))).apply();}
    public static boolean oldAttMigrated(Context c){return prefs(c).getBoolean("oldAttMigrated",false);}
    public static void setOldAttMigrated(Context c){prefs(c).edit().putBoolean("oldAttMigrated",true).apply();}
    public static boolean examMaxV2(Context c){return prefs(c).getBoolean("examMaxV2",false);}
    public static void setExamMaxV2(Context c){prefs(c).edit().putBoolean("examMaxV2",true).apply();}
    public static int appIcon(Context c){return prefs(c).getInt("appIcon",0);}
    public static void setAppIcon(Context c,int v){prefs(c).edit().putInt("appIcon",v).apply();}
    public static boolean lessonAlert(Context c){return prefs(c).getBoolean("lessonAlert",true);}
    public static void setLessonAlert(Context c,boolean v){prefs(c).edit().putBoolean("lessonAlert",v).apply();}
    /** نسخة احتياطية JSON كاملة: حصص + إشراف + احتياطي/تبديل + إعدادات */
    public static String exportJson(Context c){
        try{
            JSONObject root=new JSONObject();
            root.put("app","teacher-schedule");root.put("version",3);
            root.put("entries",new JSONArray(prefs(c).getString("entries","[]")));
            root.put("duties",new JSONArray(prefs(c).getString("duties","[]")));
            root.put("covers",new JSONArray(prefs(c).getString("covers","[]")));
            root.put("students",jsonObject(c,"students"));
            root.put("attendance",jsonArray(c,"attendance"));
            root.put("studentRecords",jsonArray(c,"studentRecords"));
            root.put("grades",jsonArray(c,"grades"));
            root.put("weeklyGrades",jsonArray(c,"weeklyGrades"));
            root.put("examGrades",jsonArray(c,"examGrades"));
            root.put("events",jsonArray(c,"events"));
            JSONObject s=new JSONObject();
            s.put("lead",lead(c));s.put("alertSound",sound(c));s.put("dutyAlert",dutyAlert(c));
            s.put("dutyLead",dutyLead(c));s.put("lessonAlert",lessonAlert(c));s.put("schoolBell",schoolBell(c));s.put("autoBackup",autoBackup(c));
            s.put("dark",dark(c));s.put("langEn",langEn(c));
            s.put("myTeacher",myTeacher(c));s.put("appIcon",appIcon(c));s.put("autoMute",autoMute(c));
            s.put("colorTheme",colorTheme(c));s.put("fontSize",fontSize(c));
            s.put("fontScaleAr",fontScaleAr(c));s.put("fontScaleEn",fontScaleEn(c));s.put("attWeek",attWeek(c));s.put("schoolYearStart",schoolYearStart(c));
            s.put("term1Start",termStart(c,1));s.put("term1End",termEnd(c,1));s.put("term2Start",termStart(c,2));s.put("term2End",termEnd(c,2));
            s.put("calReady",academicReady(c));
            s.put("calCountry",prefs(c).getString("calCountry",""));s.put("calAutoUpdate",prefs(c).getBoolean("calAutoUpdate",true));
            s.put("calSuppressed",prefs(c).getString("calSuppressed","[]"));s.put("calTermManual",prefs(c).getBoolean("calTermManual",false));
            JSONArray hol=new JSONArray();for(Holiday h:holidays(c)){JSONObject ho=new JSONObject();ho.put("id",h.id);ho.put("name",h.name);ho.put("start",h.start);ho.put("end",h.end);ho.put("kind",h.kind);ho.put("source",h.source==null?"":h.source);hol.put(ho);}s.put("holidays",hol);
            root.put("settings",s);
            return root.toString(2);
        }catch(Exception e){return null;}
    }
    /** استعادة نسخة احتياطية؛ ترجع عدد الحصص أو -1 عند الفشل */
    public static int importJson(Context c,String json){
        try{
            JSONObject root=new JSONObject(json);
            if(root.has("app")&&!"teacher-schedule".equals(root.optString("app")))return -1;
            JSONArray entries=root.getJSONArray("entries");
            SharedPreferences.Editor ed=prefs(c).edit();
            ed.putString("entries",entries.toString());
            if(root.has("duties"))ed.putString("duties",root.getJSONArray("duties").toString());
            if(root.has("covers"))ed.putString("covers",root.getJSONArray("covers").toString());
            if(root.has("students"))ed.putString("students",root.getJSONObject("students").toString());
            if(root.has("attendance"))ed.putString("attendance",root.getJSONArray("attendance").toString());
            if(root.has("studentRecords"))ed.putString("studentRecords",root.getJSONArray("studentRecords").toString());
            if(root.has("grades"))ed.putString("grades",root.getJSONArray("grades").toString());
            if(root.has("weeklyGrades"))ed.putString("weeklyGrades",root.getJSONArray("weeklyGrades").toString());
            if(root.has("examGrades")){ed.putString("examGrades",root.getJSONArray("examGrades").toString());ed.putBoolean("examMaxV2",true);}
            if(root.has("events"))ed.putString("events",root.getJSONArray("events").toString());
            if(root.has("settings")){
                JSONObject s=root.getJSONObject("settings");
                ed.putInt("lead",s.optInt("lead",5));ed.putInt("alertSound",s.optInt("alertSound",0));
                ed.putBoolean("dutyAlert",s.optBoolean("dutyAlert",true));
                ed.putInt("dutyLead",s.optInt("dutyLead",15));
                ed.putBoolean("lessonAlert",s.optBoolean("lessonAlert",true));
                ed.putBoolean("schoolBell",s.optBoolean("schoolBell",true));
                ed.putBoolean("autoBackup",false);
                ed.putBoolean("dark",s.optBoolean("dark",false));
                ed.putBoolean("langEn",s.optBoolean("langEn",false));
                ed.putString("myTeacher",s.optString("myTeacher",""));
                ed.putBoolean("autoMute",s.optBoolean("autoMute",false));
                ed.putInt("appIcon",s.optInt("appIcon",0));
                ed.putInt("colorTheme",s.optInt("colorTheme",0));
                ed.putInt("fontSize",s.optInt("fontSize",1));
                if(s.has("fontScaleAr"))ed.putInt("fontScaleAr",Math.max(70,Math.min(150,s.optInt("fontScaleAr",100))));
                if(s.has("fontScaleEn"))ed.putInt("fontScaleEn",Math.max(70,Math.min(150,s.optInt("fontScaleEn",100))));
                if(s.has("attWeek"))ed.putInt("attWeek",Math.max(1,s.optInt("attWeek",1)));
                if(s.has("schoolYearStart"))ed.putString("schoolYearStart",s.optString("schoolYearStart",""));
                for(String k:new String[]{"term1Start","term1End","term2Start","term2End"})
                    if(s.has(k))ed.putString(k,s.optString(k,""));
                if(s.has("holidays"))ed.putString("holidays",s.optJSONArray("holidays")==null?"[]":s.optJSONArray("holidays").toString());
                if(s.has("calReady"))ed.putBoolean("calReady",s.optBoolean("calReady",false));
                if(s.has("calCountry"))ed.putString("calCountry",s.optString("calCountry",""));
                if(s.has("calAutoUpdate"))ed.putBoolean("calAutoUpdate",s.optBoolean("calAutoUpdate",true));
                if(s.has("calSuppressed"))ed.putString("calSuppressed",s.optString("calSuppressed","[]"));
                if(s.has("calTermManual"))ed.putBoolean("calTermManual",s.optBoolean("calTermManual",false));
            }
            ed.apply();
            jsonRawCache.clear();jsonArrCache.clear();jsonObjCache.clear();calCacheKey=null;
            return entries.length();
        }catch(Exception e){return -1;}
    }
    public static class Duty{
        public long id; public String teacher="",date="",dayName=""; // date yyyy-MM-dd
        public String type="بوابة",notes=""; // بوابة | فسحة | ممرات
        public int start=375,end=420;
    }
    // ===== بيانات الدفعة الثانية: طلاب/حضور/درجات/فعاليات (JSON في التفضيلات) =====
    // تخزين مؤقت للJSON: يمنع إعادة تحليل كل السجلات مع كل ضغطة/بحث/تقرير في تبويب الطلاب (تهنيج)
    static final Map<String,String> jsonRawCache=new HashMap<>();
    static final Map<String,JSONArray> jsonArrCache=new HashMap<>();
    static final Map<String,JSONObject> jsonObjCache=new HashMap<>();
    public static String rawString(Context c,String key){
        String v=prefs(c).getString(key,"[]");return v==null?"[]":v;}
    public static void putRawString(Context c,String key,String v){
        prefs(c).edit().putString(key,v).apply();
        jsonRawCache.remove(key);jsonArrCache.remove(key);jsonObjCache.remove(key);}
    public static JSONArray jsonArray(Context c,String key){
        String raw=rawString(c,key);
        JSONArray hit=jsonArrCache.get(key);
        if(hit!=null&&raw.equals(jsonRawCache.get(key)))return hit;
        try{JSONArray a=new JSONArray(raw);
            jsonRawCache.put(key,raw);jsonArrCache.put(key,a);return a;}
        catch(Exception e){return new JSONArray();}
    }
    public static void putJsonArray(Context c,String key,JSONArray a){
        String raw=a.toString();
        prefs(c).edit().putString(key,raw).apply();
        jsonRawCache.put(key,raw);jsonArrCache.put(key,a);}
    public static JSONObject jsonObject(Context c,String key){
        String raw=prefs(c).getString(key,"{}");if(raw==null)raw="{}";
        JSONObject hit=jsonObjCache.get(key);
        if(hit!=null&&raw.equals(jsonRawCache.get(key)))return hit;
        try{JSONObject o=new JSONObject(raw);
            jsonRawCache.put(key,raw);jsonObjCache.put(key,o);return o;}
        catch(Exception e){return new JSONObject();}
    }
    public static void putJsonObject(Context c,String key,JSONObject o){
        String raw=o.toString();
        prefs(c).edit().putString(key,raw).apply();
        jsonRawCache.put(key,raw);jsonObjCache.put(key,o);}
    public static List<String> students(Context c,String cls){
        List<String> out=new ArrayList<>();
        JSONArray a=jsonObject(c,"students").optJSONArray(cls);
        if(a!=null)for(int i=0;i<a.length();i++){String n=a.optString(i).trim();if(!n.isEmpty())out.add(n);}
        return out;
    }
    public static void saveStudents(Context c,String cls,List<String> names){
        JSONObject o=jsonObject(c,"students");JSONArray a=new JSONArray();
        for(String n:names)if(!n.trim().isEmpty())a.put(n.trim());
        try{o.put(cls,a);}catch(Exception ignored){}
        putJsonObject(c,"students",o);
    }
    public static String myTeacher(Context c){return prefs(c).getString("myTeacher","");}
    public static void setMyTeacher(Context c,String v){prefs(c).edit().putString("myTeacher",v==null?"":v).apply();}
    public static boolean autoMute(Context c){return prefs(c).getBoolean("autoMute",false);}
    public static void setAutoMute(Context c,boolean v){prefs(c).edit().putBoolean("autoMute",v).apply();}
    public static boolean lockEnabled(Context c){return prefs(c).getBoolean("lockEnabled",false)&&!prefs(c).getString("pinHash","").isEmpty();}
    public static void setPin(Context c,String pin){
        prefs(c).edit().putString("pinHash",pin==null||pin.isEmpty()?"":sha256("ts-lock:"+pin))
            .putBoolean("lockEnabled",pin!=null&&!pin.isEmpty()).apply();
    }
    public static boolean checkPin(Context c,String pin){
        return pin!=null&&sha256("ts-lock:"+pin).equals(prefs(c).getString("pinHash",""));
    }
    static String sha256(String s){
        try{byte[] d=java.security.MessageDigest.getInstance("SHA-256").digest(s.getBytes("UTF-8"));
            StringBuilder b=new StringBuilder();for(byte x:d)b.append(String.format(Locale.US,"%02x",x));return b.toString();
        }catch(Exception e){return "";}
    }
    static String dutiesRaw=null;static List<Duty> dutiesCache=null;
    public static List<Duty> loadDuties(Context c){
        String raw=prefs(c).getString("duties","[]");
        if(dutiesCache!=null&&raw!=null&&raw.equals(dutiesRaw))return new ArrayList<>(dutiesCache);
        List<Duty> out=new ArrayList<>();
        try{
            JSONArray a=new JSONArray(raw);
            for(int i=0;i<a.length();i++){JSONObject o=a.getJSONObject(i);Duty d=new Duty();
                d.id=o.optLong("id");d.teacher=o.optString("teacher");
                d.date=o.optString("date");d.dayName=o.optString("dayName");
                d.type=o.optString("type","بوابة");d.notes=o.optString("notes");
                d.start=o.optInt("start",375);d.end=o.optInt("end",420);out.add(d);}
        }catch(Exception ignored){}
        Collections.sort(out,(x,y)->x.date.compareTo(y.date));
        dutiesRaw=raw;dutiesCache=out;return new ArrayList<>(out);
    }
    public static void saveDuties(Context c,List<Duty> list){
        JSONArray a=new JSONArray();
        for(Duty d:list){JSONObject o=new JSONObject();
            try{o.put("id",d.id);o.put("teacher",d.teacher);o.put("date",d.date);o.put("dayName",d.dayName);
            o.put("type",d.type);o.put("notes",d.notes);o.put("start",d.start);o.put("end",d.end);}catch(Exception ignored){}
            a.put(o);}
        prefs(c).edit().putString("duties",a.toString()).apply();
    }
    static SharedPreferences prefs(Context c){return c.getSharedPreferences("schedule",Context.MODE_PRIVATE);}
    public static boolean dark(Context c){return prefs(c).getBoolean("dark",false);}
    public static void setDark(Context c,boolean v){prefs(c).edit().putBoolean("dark",v).apply();}
    /** لغة الواجهة: false عربية (افتراضي) / true إنجليزية */
    public static boolean langEn(Context c){return prefs(c).getBoolean("langEn",false);}
    public static void setLangEn(Context c,boolean v){prefs(c).edit().putBoolean("langEn",v).apply();}
    /** تنبيه الحصة هادئ وثابت: قبل الحصة بـ5 دقائق دائمًا */
    public static int lead(Context c){return 5;}
    /** جرس المدرسة عند بداية ونهاية حصص المعلم المحدد في «من أنا» */
    public static boolean schoolBell(Context c){return prefs(c).getBoolean("schoolBell",true);}
    public static void setSchoolBell(Context c,boolean v){prefs(c).edit().putBoolean("schoolBell",v).apply();}
    public static int sound(Context c){return prefs(c).getInt("alertSound",0);}
    public static void setSound(Context c,int v){prefs(c).edit().putInt("alertSound",v).apply();}
    public static boolean dutyAlert(Context c){return prefs(c).getBoolean("dutyAlert",true);}
    public static void setDutyAlert(Context c,boolean v){prefs(c).edit().putBoolean("dutyAlert",v).apply();}
    /** تنبيه الإشراف ثابت: قبل المهمة بـ10 دقائق دائمًا (بوابة/فسحة/ممرات) */
    public static int dutyLead(Context c){return 10;}
    public static void setDutyLead(Context c,int v){prefs(c).edit().putInt("dutyLead",10).apply();}
    /** نسخ احتياطي تلقائي أسبوعي إلى Download/schedule */
    public static boolean autoBackup(Context c){return false;} // لا حفظ تلقائي أبدًا — النسخ عند طلب المستخدم فقط
    public static void setAutoBackup(Context c,boolean v){prefs(c).edit().putBoolean("autoBackup",v).apply();}
    public static long lastAutoBackup(Context c){return prefs(c).getLong("lastAutoBackup",0);}
    public static void setLastAutoBackup(Context c,long v){prefs(c).edit().putLong("lastAutoBackup",v).apply();}
    public static void setLead(Context c,int v){prefs(c).edit().putInt("lead",5).apply();}
    static String entriesRaw=null;static List<Entry> entriesCache=null;
    public static List<Entry> load(Context c){
        String raw=prefs(c).getString("entries","[]");
        if(entriesCache!=null&&raw!=null&&raw.equals(entriesRaw)){
            List<Entry> copy=new ArrayList<>();
            for(Entry e:entriesCache){Entry n=new Entry();n.id=e.id;n.teacher=e.teacher;n.subject=e.subject;
                n.classes=e.classes;n.notes=e.notes;n.supervisor=e.supervisor;n.source=e.source;
                n.day=e.day;n.start=e.start;n.end=e.end;copy.add(n);}
            return copy;
        }
        List<Entry> out=new ArrayList<>();
        try{
            JSONArray a=new JSONArray(raw);
            for(int i=0;i<a.length();i++){JSONObject o=a.getJSONObject(i);Entry e=new Entry();
                e.id=o.optLong("id");e.teacher=o.optString("teacher");e.subject=o.optString("subject");
                e.classes=o.optString("classes");e.notes=o.optString("notes");e.supervisor=o.optString("supervisor");e.source=o.optString("source");e.day=o.optInt("day");
                e.start=o.optInt("start");e.end=o.optInt("end");out.add(e);}
        }catch(Exception ignored){}
        migrateClassSupervisors(out);
        Collections.sort(out,(x,y)-> x.day!=y.day? x.day-y.day : x.start-y.start);
        entriesRaw=raw;entriesCache=out;
        List<Entry> copy=new ArrayList<>();
        for(Entry e:out){Entry n=new Entry();n.id=e.id;n.teacher=e.teacher;n.subject=e.subject;
            n.classes=e.classes;n.notes=e.notes;n.supervisor=e.supervisor;n.source=e.source;
            n.day=e.day;n.start=e.start;n.end=e.end;copy.add(n);}
        return copy;
    }
    /** تنظيف بيانات قديمة: جدول فصل كامل أُدخل باسم مشرف الفصل كأنه معلم (قبل 2.3.1).
        العلامة: معلم واحد له 25+ حصة مستوردة من aSc وكلها لفصل واحد فقط. */
    static void migrateClassSupervisors(List<Entry> list){
        Map<String,List<Entry>> byTeacher=new HashMap<>();
        for(Entry e:list){
            if(e.source.isEmpty()&&e.notes.contains("aSc")&&!e.teacher.trim().isEmpty()
               &&!e.teacher.equals("معلم غير محدد"))
                byTeacher.computeIfAbsent(e.teacher.trim(),k->new ArrayList<>()).add(e);
        }
        for(Map.Entry<String,List<Entry>> en:byTeacher.entrySet()){
            List<Entry> es=en.getValue();
            if(es.size()<25) continue;
            Set<String> cls=new HashSet<>();
            for(Entry e:es) cls.add(e.classes.trim().toUpperCase(Locale.US));
            if(cls.size()!=1) continue;
            for(Entry e:es){ e.supervisor=en.getKey(); e.teacher=""; e.source="class"; }
        }
    }
    public static void save(Context c,List<Entry> list){
        JSONArray a=new JSONArray();
        for(Entry e:list){JSONObject o=new JSONObject();
            try{o.put("id",e.id);o.put("teacher",e.teacher);o.put("subject",e.subject);o.put("classes",e.classes);o.put("supervisor",e.supervisor);o.put("source",e.source);
            o.put("notes",e.notes);o.put("day",e.day);o.put("start",e.start);o.put("end",e.end);}catch(Exception ignored){}
            a.put(o);}
        prefs(c).edit().putString("entries",a.toString()).apply();
    }
    public static String fmt(int m){return String.format(Locale.US,"%02d:%02d",m/60,m%60);}
}
