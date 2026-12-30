package com.sky.teacherschedule;
import android.app.*;
import android.content.*;
import android.os.Build;
import java.util.*;
public class Notifier {
    static boolean mine(Context c,String teacher){
        String me=Store.myTeacher(c);
        return me.isEmpty()||me.equalsIgnoreCase(teacher==null?"":teacher.trim());
    }
    static void setAlarm(Context c,long when,PendingIntent pi){
        AlarmManager am=(AlarmManager)c.getSystemService(Context.ALARM_SERVICE);
        try{
            if(Build.VERSION.SDK_INT>=31 && !am.canScheduleExactAlarms())
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,when,pi);
            else am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,when,pi);
        }catch(Exception ex){am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,when,pi);}
    }
    static void cancelPi(Context c,int code){try{AlarmManager am=(AlarmManager)c.getSystemService(Context.ALARM_SERVICE);
        Intent i=new Intent(c,AlarmReceiver.class);
        am.cancel(PendingIntent.getBroadcast(c,code,i,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE));}catch(Exception ignored){}}
    /** إلغاء كل المنبهات المعروفة قبل إعادة الجدولة حتى لا تبقى تنبيهات محذوفة/موقوفة */
    static void cancelAllKnown(Context c){
        for(Store.Entry e:Store.load(c)){cancelPi(c,(int)(e.id%100000000));
            cancelPi(c,(int)((e.id^0x9a7e)%100000000));cancelPi(c,(int)((e.id^0x9a7e^1)%100000000));
            cancelPi(c,(int)((e.id^0xbe11^1)%100000000));cancelPi(c,(int)((e.id^0xbe11^2)%100000000));}
        for(Store.Duty d:Store.loadDuties(c))for(int ph=1;ph<=3;ph++)cancelPi(c,(int)((d.id*10+ph)%100000000));
        for(Store.Cover v:Store.loadCovers(c))cancelPi(c,(int)((v.id^0x5eed)%100000000));
        org.json.JSONArray a=Store.jsonArray(c,"events");
        for(int k=0;k<a.length();k++){org.json.JSONObject o=a.optJSONObject(k);if(o!=null){cancelPi(c,(int)((o.optLong("id")^0xe7e7)%100000000));cancelPi(c,(int)((o.optLong("id")^0xe7e8)%100000000));cancelPi(c,(int)((o.optLong("id")^0xe7e9)%100000000));}}
    }
    public static void scheduleAll(Context c){
        cancelAllKnown(c);
        scheduleAutoBackup(c);
        scheduleWidgetTick(c);
        scheduleDuties(c);
        scheduleCovers(c);
        scheduleEvents(c);
        scheduleMute(c);
        scheduleBell(c);
        NextLessonWidget.updateAll(c);
        WidgetCommon.updateAll(c);
        if(!Store.lessonAlert(c)) return;
        AlarmManager am=(AlarmManager)c.getSystemService(Context.ALARM_SERVICE);
        int lead=Store.lead(c);
        for(Store.Entry e:Store.load(c)){ if(!mine(c,e.teacher))continue;
            Intent i=new Intent(c,AlarmReceiver.class);
            i.putExtra("id",e.id);i.putExtra("teacher",e.teacher);i.putExtra("subject",e.subject);
            i.putExtra("classes",e.classes);i.putExtra("start",e.start);i.putExtra("lead",lead);
            PendingIntent pi=PendingIntent.getBroadcast(c,(int)(e.id%100000000),i,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
            long when=next(c,e.day,e.start,lead);
            try{
                if(Build.VERSION.SDK_INT>=31 && !am.canScheduleExactAlarms())
                    am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,when,pi);
                else am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,when,pi);
            }catch(Exception ex){am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,when,pi);}
        }
    }
    /** لا نسخ احتياطي تلقائي: إلغاء أي منبّه قديم فقط؛ النسخ عند طلب المستخدم. */
    public static void scheduleAutoBackup(Context c){
        AlarmManager am=(AlarmManager)c.getSystemService(Context.ALARM_SERVICE);
        Intent i=new Intent(c,AlarmReceiver.class);i.putExtra("autobackup",true);
        PendingIntent pi=PendingIntent.getBroadcast(c,0xba60,i,
            PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
        am.cancel(pi);
    }
    /** تحديث ويدجت «حصتي الآن» كل دقيقة حتى يتحرك العدّاد (فقط إن وُجد ويدجت) */
    public static void scheduleWidgetTick(Context c){
        try{
            android.appwidget.AppWidgetManager mgr=android.appwidget.AppWidgetManager.getInstance(c);
            int[] ids=mgr.getAppWidgetIds(new ComponentName(c,NextLessonWidget.class));
            if(ids.length==0)return;
            Intent i=new Intent(c,AlarmReceiver.class);i.putExtra("widgettick",true);
            PendingIntent pi=PendingIntent.getBroadcast(c,0x71c4,i,
                PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
            long now=System.currentTimeMillis();
            long nextMin=((now/60000)+1)*60000+500;
            AlarmManager am=(AlarmManager)c.getSystemService(Context.ALARM_SERVICE);
            am.setAndAllowWhileIdle(AlarmManager.RTC,nextMin,pi);
        }catch(Exception ignored){}
    }
    /** تنبيها إشراف البوابة قبل 10 دقائق: 6:05 صباحًا و12:05 قبل الانصراف في تاريخ المهمة. */
    public static void scheduleDuties(Context c){
        if(!Store.dutyAlert(c)) return;
        AlarmManager am=(AlarmManager)c.getSystemService(Context.ALARM_SERVICE);
        int morning=6*60+15-Store.dutyLead(c);
        for(Store.Duty d:Store.loadDuties(c)){ if(!mine(c,d.teacher))continue;
            int[][] times;
            if(d.type==null||d.type.equals("بوابة")) times=new int[][]{{morning/60,morning%60,1},{12,5,2}};
            else {int t=Math.max(0,d.start-Store.dutyLead(c)); times=new int[][]{{t/60,t%60,3}};}
            for(int[] t:times){
                try{
                    String[] pp=d.date.split("-");
                    Calendar cal=Calendar.getInstance();
                    cal.set(Integer.parseInt(pp[0]),Integer.parseInt(pp[1])-1,Integer.parseInt(pp[2]),t[0],t[1],0);
                    cal.set(Calendar.MILLISECOND,0);
                    if(cal.getTimeInMillis()<=System.currentTimeMillis()) continue;
                    Intent i=new Intent(c,AlarmReceiver.class);
                    i.putExtra("duty",true);i.putExtra("id",d.id*10+t[2]);
                    i.putExtra("teacher",d.teacher);i.putExtra("date",d.date);
                    i.putExtra("phase",t[2]);i.putExtra("type",d.type);
                    i.putExtra("start",d.start);i.putExtra("end",d.end);
                    PendingIntent pi=PendingIntent.getBroadcast(c,(int)((d.id*10+t[2])%100000000),i,
                        PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
                    if(Build.VERSION.SDK_INT>=31 && !am.canScheduleExactAlarms())
                        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,cal.getTimeInMillis(),pi);
                    else am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,cal.getTimeInMillis(),pi);
                }catch(Exception ignored){}
            }
        }
    }
    /** تنبيه حصص الاحتياطي/التبديل قبل موعدها بمدة التنبيه المضبوطة */
    public static void scheduleCovers(Context c){
        AlarmManager am=(AlarmManager)c.getSystemService(Context.ALARM_SERVICE);
        int lead=Store.lead(c);
        for(Store.Cover v:Store.loadCovers(c)){ if(!mine(c,v.teacher))continue;
            try{
                String[] pp=v.date.split("-");
                Calendar cal=Calendar.getInstance();
                cal.set(Integer.parseInt(pp[0]),Integer.parseInt(pp[1])-1,Integer.parseInt(pp[2]),v.start/60,v.start%60,0);
                cal.set(Calendar.MILLISECOND,0);cal.add(Calendar.MINUTE,-lead);
                if(cal.getTimeInMillis()<=System.currentTimeMillis()) continue;
                Intent i=new Intent(c,AlarmReceiver.class);
                i.putExtra("cover",true);i.putExtra("id",v.id);
                i.putExtra("teacher",v.teacher);i.putExtra("subject",v.subject);
                i.putExtra("classes",v.classes);i.putExtra("start",v.start);
                i.putExtra("kind",v.kind);i.putExtra("withTeacher",v.withTeacher);i.putExtra("lead",lead);i.putExtra("date",v.date);
                PendingIntent pi=PendingIntent.getBroadcast(c,(int)((v.id^0x5eed)%100000000),i,
                    PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
                if(Build.VERSION.SDK_INT>=31 && !am.canScheduleExactAlarms())
                    am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,cal.getTimeInMillis(),pi);
                else am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,cal.getTimeInMillis(),pi);
            }catch(Exception ignored){}
        }
    }
    /** تنبيه التقويم المدرسي: 8 صباحًا قبل الحدث بعدد الأيام المضبوط */
    public static void scheduleEvents(Context c){
        org.json.JSONArray a=Store.jsonArray(c,"events");
        for(int k=0;k<a.length();k++){
            org.json.JSONObject o=a.optJSONObject(k);if(o==null)continue;
            try{
                String[] pp=o.optString("date").split("-");
                Calendar cal=Calendar.getInstance();
                cal.set(Integer.parseInt(pp[0]),Integer.parseInt(pp[1])-1,Integer.parseInt(pp[2]),8,0,0);
                cal.set(Calendar.MILLISECOND,0);
                // الاختبارات: تنبيه قبلها بأسبوع ويوم تلقائيًا؛ غيرها حسب الإعداد
                boolean exam="اختبار".equals(o.optString("kind"));
                int[] leads=exam?new int[]{7,1}:new int[]{o.optInt("remindDays",1)};
                for(int li=0;li<leads.length;li++){
                    Calendar cal2=(Calendar)cal.clone();
                    cal2.add(Calendar.DAY_OF_YEAR,-leads[li]);
                    if(cal2.getTimeInMillis()<=System.currentTimeMillis())continue;
                    Intent i=new Intent(c,AlarmReceiver.class);
                    i.putExtra("event",true);i.putExtra("id",o.optLong("id"));
                    i.putExtra("title",o.optString("title"));i.putExtra("kind",o.optString("kind"));
                    i.putExtra("date",o.optString("date"));i.putExtra("notes",o.optString("notes"));
                    int code=(int)((o.optLong("id")^(0xe7e7+li))%100000000);
                    PendingIntent pi=PendingIntent.getBroadcast(c,code,i,
                        PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
                    setAlarm(c,cal2.getTimeInMillis(),pi);
                }
            }catch(Exception ignored){}
        }
    }
    /** كتم تلقائي أثناء حصصي (أو كل الحصص إن لم يُختر معلم): عند البداية والنهاية */
    public static void scheduleMute(Context c){
        if(!Store.autoMute(c))return;
        for(Store.Entry e:Store.load(c)){
            if(!mine(c,e.teacher))continue;
            for(int phase=0;phase<2;phase++){
                Intent i=new Intent(c,AlarmReceiver.class);
                i.putExtra("mute",phase==0?1:0);i.putExtra("id",e.id);
                PendingIntent pi=PendingIntent.getBroadcast(c,(int)((e.id^0x9a7e^phase)%100000000),i,
                    PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
                setAlarm(c,next(c,e.day,phase==0?e.start:e.end,0),pi);
            }
        }
    }

    /** جرس المدرسة عند بداية ونهاية حصص المعلم المحدد في «من أنا» فقط.
        يُلغى أي جرس قديم أولًا حتى لا يرن لمعلم سابق أو بعد إيقافه. */
    public static void scheduleBell(Context c){
        AlarmManager am=(AlarmManager)c.getSystemService(Context.ALARM_SERVICE);
        String me=Store.myTeacher(c).trim();
        boolean on=Store.schoolBell(c)&&!me.isEmpty();
        for(Store.Entry e:Store.load(c)){
            for(int phase=1;phase<=2;phase++){
                Intent i=new Intent(c,AlarmReceiver.class);
                i.putExtra("bell",phase);i.putExtra("id",e.id);
                i.putExtra("teacher",e.teacher);i.putExtra("subject",e.subject);
                i.putExtra("classes",e.classes);i.putExtra("start",e.start);i.putExtra("end",e.end);
                PendingIntent pi=PendingIntent.getBroadcast(c,(int)((e.id^0xbe11^phase)%100000000),i,
                    PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
                am.cancel(pi);
                if(on&&me.equalsIgnoreCase(e.teacher==null?"":e.teacher.trim()))
                    setAlarm(c,next(c,e.day,phase==1?e.start:e.end,0),pi);
            }
        }
    }
    static long next(Context c,int day,int startMin,int lead){
        // day 0=Sunday .. 4=Thursday ; Calendar SUNDAY=1
        Calendar cal=Calendar.getInstance();
        cal.set(Calendar.SECOND,0);cal.set(Calendar.MILLISECOND,0);
        int targetDow=day+1;
        int curDow=cal.get(Calendar.DAY_OF_WEEK);
        int add=(targetDow-curDow+7)%7;
        cal.add(Calendar.DAY_OF_YEAR,add);
        cal.set(Calendar.HOUR_OF_DAY,startMin/60);cal.set(Calendar.MINUTE,startMin%60);
        cal.add(Calendar.MINUTE,-lead);
        if(cal.getTimeInMillis()<=System.currentTimeMillis()) cal.add(Calendar.DAY_OF_YEAR,7);
        // تخطي الإجازات وأيام خارج الفصلين عند تحديد التقويم
        for(int guard=0;guard<60;guard++){
            String ds=String.format(java.util.Locale.US,"%04d-%02d-%02d",cal.get(Calendar.YEAR),cal.get(Calendar.MONTH)+1,cal.get(Calendar.DAY_OF_MONTH));
            boolean hol=!Store.holidayNameOn(c,ds).isEmpty();
            boolean outside=Store.academicReady(c)&&Store.calendarDefined(c)&&!((ds.compareTo(Store.termStart(c,1))>=0&&ds.compareTo(Store.termEnd(c,1))<=0)||(ds.compareTo(Store.termStart(c,2))>=0&&ds.compareTo(Store.termEnd(c,2))<=0));
            if(!hol&&!outside)break;
            cal.add(Calendar.DAY_OF_YEAR,7);
        }
        return cal.getTimeInMillis();
    }
    public static void cancel(Context c,long id){
        AlarmManager am=(AlarmManager)c.getSystemService(Context.ALARM_SERVICE);
        Intent i=new Intent(c,AlarmReceiver.class);
        PendingIntent pi=PendingIntent.getBroadcast(c,(int)(id%100000000),i,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
        am.cancel(pi);
    }
}
