package com.sky.teacherschedule;
import android.content.*;
import org.json.*;
import java.io.*;
import java.net.*;
import java.text.SimpleDateFormat;
import java.util.*;
/**
 * التقويم الأكاديمي من الإنترنت (سعودي/مصري):
 * يُجلب ملف academic-calendars.json المُصان من تقاويم الوزارتين الرسمية
 * (السعودية: moe.gov.sa/ar/education/academic-calendar،
 *  مصر: الخريطة الزمنية لوزارة التربية والتعليم والتعليم الفني)
 * ويُطبَّق تلقائيًا عند نجاح الجلب من الإنترنت: حدود الفصلين + العطل/الأعياد/الإجازات المطولة في
 * «العطل والإجازات» بالإعدادات (تتفعّل في حضور وغياب الطلاب) + فترات
 * الاختبارات كأحداث في التقويم المدرسي. التعديلات اليدوية محفوظة:
 * الإجازات/الأحداث اليدوية لا تُمس، وما حذفه المستخدم من عناصر
 * التقويم لا يعود، وحدود الفصلين المعدّلة يدويًا لا تُستبدل في
 * التحديث التلقائي (اختيار الدولة صراحة يعيد تطبيقها).
 * بعد مسح كافة البيانات تبقى أيام/أسابيع الدراسة 0 ولا تُحتسب إجازات ولا
 * أيام اختبارات حتى يختار المستخدم السعودي/المصري وينجح الجلب من الإنترنت
 * (البيانات مُصانة من الجهتين الرسميتين: وزارة التعليم السعودية، ووزارة
 * التربية والتعليم والتعليم الفني المصرية). دون إنترنت بعد تفعيل التقويم
 * تبقى آخر بيانات مطبقة كما هي دون تغيير.
 */
public class AcademicCalendar {
    static final String URL="https://raw.githubusercontent.com/itqan-arabic/schedule-app/main/academic-calendars.json";
    static SharedPreferences prefs(Context c){return Store.prefs(c);}
    /** هل التقويم محدّث ومفعّل للحساب؟ (انظر Store.academicReady) */
    public static boolean ready(Context c){return Store.academicReady(c);}
    public static String country(Context c){String v=prefs(c).getString("calCountry","");return "eg".equals(v)?"eg":"sa".equals(v)?"sa":"";}
    public static boolean autoUpdate(Context c){return prefs(c).getBoolean("calAutoUpdate",true);}
    public static void setAutoUpdate(Context c,boolean v){prefs(c).edit().putBoolean("calAutoUpdate",v).apply();}
    public static long lastUpdated(Context c){return prefs(c).getLong("calLastUpdated",0);}
    public static String lastStatus(Context c){return prefs(c).getString("calLastStatus","");}
    public static String dataUpdated(Context c){return prefs(c).getString("calDataUpdated","");}
    public static String sourceName(Context c){return prefs(c).getString(Lang.en?"calSourceEn":"calSourceAr","");}
    public static String sourceUrl(Context c){return prefs(c).getString("calSourceUrl","");}
    public static String academicYear(Context c){return prefs(c).getString("calYear","");}
    static boolean termManual(Context c){return prefs(c).getBoolean("calTermManual",false);}
    public static void markTermManual(Context c){if(!country(c).isEmpty())prefs(c).edit().putBoolean("calTermManual",true).apply();}
    static Set<String> suppressed(Context c){
        Set<String> s=new HashSet<>();
        try{JSONArray a=new JSONArray(prefs(c).getString("calSuppressed","[]"));
            for(int i=0;i<a.length();i++)s.add(a.optString(i));}catch(Exception ignored){}
        return s;}
    /** حذف المستخدم لعنصر من التقويم: لا يعيده التحديث التلقائي */
    public static void suppress(Context c,String key){
        if(key==null||key.isEmpty())return;
        Set<String> s=suppressed(c);s.add(key);
        prefs(c).edit().putString("calSuppressed",new JSONArray(s).toString()).apply();}
    static long autoId(String key){return -Math.abs((long)key.hashCode()*1000003L+77);}
    static String bundled(Context c){
        try{InputStream in=c.getAssets().open("academic-calendars.json");
            ByteArrayOutputStream b=new ByteArrayOutputStream();byte[] buf=new byte[8192];int n;
            while((n=in.read(buf))>0)b.write(buf,0,n);in.close();return b.toString("UTF-8");}
        catch(Exception e){return null;}}
    static String cached(Context c){
        String v=prefs(c).getString("calCacheJson","");
        return v==null||v.isEmpty()?bundled(c):v;}
    static JSONObject countryData(String json,String country){
        try{return new JSONObject(json).getJSONObject("countries").getJSONObject(country);}
        catch(Exception e){return null;}}
    /** تطبيق تقويم دولة من JSON؛ forceTerms عند اختيار الدولة صراحة */
    public static synchronized boolean apply(Context c,String json,String country,boolean forceTerms){
        JSONObject root;JSONObject d;
        try{root=new JSONObject(json);d=root.getJSONObject("countries").getJSONObject(country);}
        catch(Exception e){return false;}
        String t1s=d.optString("term1Start"),t1e=d.optString("term1End"),
               t2s=d.optString("term2Start"),t2e=d.optString("term2End");
        if(Store.parseDate(t1s)==null||Store.parseDate(t1e)==null||Store.parseDate(t2s)==null||Store.parseDate(t2e)==null)return false;
        if(forceTerms||!termManual(c)){
            Store.setTermStart(c,1,t1s);Store.setTermEnd(c,1,t1e);
            Store.setTermStart(c,2,t2s);Store.setTermEnd(c,2,t2e);
            if(forceTerms)prefs(c).edit().putBoolean("calTermManual",false).apply();
        }
        Set<String> sup=suppressed(c);
        // الإجازات: استبدال عناصر التقويم فقط، واليدوية باقية
        List<Store.Holiday> hols=new ArrayList<>();
        for(Store.Holiday h:Store.holidays(c))
            if(h.source==null||h.source.isEmpty()||"manual".equals(h.source))hols.add(h);
        JSONArray ha=d.optJSONArray("holidays");
        if(ha!=null)for(int i=0;i<ha.length();i++){JSONObject o=ha.optJSONObject(i);if(o==null)continue;
            String key=o.optString("key");if(sup.contains(key))continue;
            Store.Holiday h=new Store.Holiday();h.id=autoId(key);
            h.name=Lang.en&&!o.optString("nameEn").isEmpty()?o.optString("nameEn"):o.optString("name");
            h.start=o.optString("start");h.end=o.optString("end",h.start);
            h.kind=o.optString("kind","إجازة");h.source=country+":"+key;
            if(Store.parseDate(h.start)!=null&&Store.parseDate(h.end)!=null)hols.add(h);}
        Store.saveHolidays(c,hols);
        // الأحداث: حذف أحداث التقويم القديمة (عطل+اختبارات) وإعادة بنائها، واليدوية باقية
        JSONArray keep=new JSONArray();JSONArray ev=Store.jsonArray(c,"events");
        for(int i=0;i<ev.length();i++){JSONObject o=ev.optJSONObject(i);if(o==null)continue;
            if(o.optString("calSource").isEmpty())keep.put(o);}
        try{
            if(ha!=null)for(int i=0;i<ha.length();i++){JSONObject o=ha.optJSONObject(i);if(o==null)continue;
                String key=o.optString("key");if(sup.contains(key))continue;
                JSONObject e=new JSONObject();e.put("id",autoId(key));e.put("kind",o.optString("kind","إجازة"));
                e.put("title",Lang.en&&!o.optString("nameEn").isEmpty()?o.optString("nameEn"):o.optString("name"));
                e.put("notes","");e.put("date",o.optString("start"));e.put("endDate",o.optString("end",o.optString("start")));
                e.put("remindDays",1);e.put("calSource",country+":"+key);keep.put(e);}
            JSONArray xa=d.optJSONArray("exams");
            if(xa!=null)for(int i=0;i<xa.length();i++){JSONObject o=xa.optJSONObject(i);if(o==null)continue;
                String key=o.optString("key");if(sup.contains(key))continue;
                JSONObject e=new JSONObject();e.put("id",autoId(key));e.put("kind","اختبار");
                e.put("title",Lang.en&&!o.optString("nameEn").isEmpty()?o.optString("nameEn"):o.optString("name"));
                e.put("notes","");e.put("date",o.optString("start"));e.put("endDate",o.optString("end",o.optString("start")));
                e.put("remindDays",7);e.put("calSource",country+":"+key);keep.put(e);}
        }catch(Exception ignored){}
        Store.putJsonArray(c,"events",keep);
        Store.setAcademicReady(c,true);
        prefs(c).edit().putString("calCountry",country)
            .putString("calCacheJson",json)
            .putString("calDataUpdated",root.optString("updated",""))
            .putString("calYear",d.optString("academicYear",""))
            .putString("calSourceAr",d.optString("sourceAr",""))
            .putString("calSourceEn",d.optString("sourceEn",""))
            .putString("calSourceUrl",d.optString("sourceUrl",""))
            .apply();
        return true;
    }
    /** اختيار الدولة صراحة: يُسجَّل الاختيار ويُجلب التقويم من الإنترنت؛
        لا يُفعَّل الحساب (تبقى الأيام/الأسابيع 0) حتى ينجح الجلب من المصدر
        الرسمي. تبديل الدولة بعد تفعيل سابق يُبقي البيانات الحالية حتى ينجح
        جلب الدولة الجديدة، فلا تُفقد الحسابات عند انقطاع الإنترنت. */
    public static boolean selectCountry(Context c,String country){
        boolean same=country.equals(country(c));
        prefs(c).edit().putString("calCountry",country)
            .putLong("calLastCheck",0).apply();
        if(!same&&!ready(c)){
            // اختيار أول/بعد مسح: صفر حتى نجاح التحديث من الإنترنت
            Store.setAcademicReady(c,false);}
        return true;
    }
    static String fetch()throws Exception{
        String bust=URL+"?t="+System.currentTimeMillis();
        HttpURLConnection conn=(HttpURLConnection)new URL(bust).openConnection();
        conn.setConnectTimeout(15000);conn.setReadTimeout(20000);
        conn.setUseCaches(false);conn.setDefaultUseCaches(false);
        conn.setRequestProperty("Cache-Control","no-cache, no-store, max-age=0");
        conn.setRequestProperty("User-Agent","Schedule-AcademicCalendar");
        if(conn.getResponseCode()!=200)throw new IOException("HTTP "+conn.getResponseCode());
        InputStream in=conn.getInputStream();ByteArrayOutputStream b=new ByteArrayOutputStream();
        byte[] buf=new byte[8192];int n;while((n=in.read(buf))>0)b.write(buf,0,n);
        in.close();conn.disconnect();return b.toString("UTF-8");
    }
    public interface Done{void run(boolean ok,String message);}
    /** تحديث من الإنترنت وتطبيق تلقائي؛ عند الفشل يبقى المخزن/المدمج */
    public static void refresh(final Context c,final Done done){
        final String country=country(c);
        if(country.isEmpty()){if(done!=null)done.run(false,"");return;}
        new Thread(()->{
            boolean ok=false;String msg="";
            try{
                String json=fetch();
                if(countryData(json,country)==null)throw new IOException("bad data");
                ok=apply(c,json,country,!ready(c));
                if(ok){prefs(c).edit().putLong("calLastUpdated",System.currentTimeMillis())
                    .putLong("calLastCheck",System.currentTimeMillis())
                    .putString("calLastStatus","online").apply();msg="online";}
            }catch(Exception e){
                // دون إنترنت: لا تطبيق لنسخة مخزنة/مدمجة؛ إن لم يكن التقويم
                // مفعّلًا تبقى الأيام/الأسابيع 0 حتى نجاح التحديث، وإن كان
                // مفعّلًا تبقى آخر بيانات رسمية مطبقة كما هي.
                ok=false;
                prefs(c).edit().putLong("calLastCheck",System.currentTimeMillis())
                    .putString("calLastStatus","offline").apply();msg="offline";
            }
            final boolean fok=ok;final String fmsg=msg;
            if(done!=null)new android.os.Handler(android.os.Looper.getMainLooper()).post(()->done.run(fok,fmsg));
        }).start();
    }
    /** تحديث تلقائي عند الفتح: مرة يوميًا على الأكثر إن كان مفعّلًا واختيرت دولة */
    public static void autoRefresh(Context c,Done done){
        if(country(c).isEmpty())return;
        if(!ready(c)){refresh(c,done);return;} // اختيار معلّق: حاول حتى ينجح التحديث
        if(!autoUpdate(c))return;
        long last=prefs(c).getLong("calLastCheck",0);
        if(System.currentTimeMillis()-last<24L*3600*1000)return;
        refresh(c,done);
    }
    public static String lastUpdatedText(Context c){
        long t=lastUpdated(c);if(t<=0)return "";
        return new SimpleDateFormat("yyyy-MM-dd HH:mm",Locale.US).format(new Date(t));}
    /** ملخص للعرض: إجازات واختبارات التقويم الحالي */
    public static int[] counts(Context c){
        if(!ready(c))return new int[]{0,0};
        int hol=0,exam=0;String country=country(c);
        for(Store.Holiday h:Store.holidays(c))if(h.source!=null&&h.source.startsWith(country+":"))hol++;
        JSONArray ev=Store.jsonArray(c,"events");
        for(int i=0;i<ev.length();i++){JSONObject o=ev.optJSONObject(i);
            if(o!=null&&o.optString("calSource").startsWith(country+":")&&"اختبار".equals(o.optString("kind")))exam++;}
        return new int[]{hol,exam};}
}
