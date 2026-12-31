package com.sky.teacherschedule;
import android.app.*;
import android.appwidget.*;
import android.content.*;
import android.os.SystemClock;
import android.view.View;
import android.widget.RemoteViews;
import java.util.*;
/** ويدجت «حصتي الآن»: الحصة الحالية مع عدّاد حي لنهايتها + الحصة القادمة.
    مقصور على المعلم المحدد في «من أنا» إن اختير، وإلا كل الحصص. */
public class NextLessonWidget extends AppWidgetProvider {
    public void onUpdate(Context c,AppWidgetManager mgr,int[] ids){
        for(int id:ids) mgr.updateAppWidget(id,build(c));
        Notifier.scheduleWidgetTick(c);
    }
    public void onEnabled(Context c){ Notifier.scheduleWidgetTick(c); }
    public static void updateAll(Context c){
        try{
            AppWidgetManager mgr=AppWidgetManager.getInstance(c);
            int[] ids=mgr.getAppWidgetIds(new ComponentName(c,NextLessonWidget.class));
            for(int id:ids) mgr.updateAppWidget(id,build(c));
        }catch(Exception ignored){}
    }
    static RemoteViews build(Context c){
        Lang.init(c);
        RemoteViews rv=new RemoteViews(c.getPackageName(),R.layout.widget_next);
        rv.setInt(R.id.widget_root,"setBackgroundResource",WidgetCommon.bgRes(c));
        rv.setTextViewText(R.id.widget_supervision,WidgetCommon.supervisionToday(c));
        rv.setTextViewText(R.id.widget_attendance_btn,Lang.tr("✓ تسجيل حضور الفصل"));
        Calendar now=Calendar.getInstance();
        int today=now.get(Calendar.DAY_OF_WEEK)-1; // Sun=0
        int nowMin=now.get(Calendar.HOUR_OF_DAY)*60+now.get(Calendar.MINUTE);
        String me=Store.myTeacher(c).trim();
        Store.Entry current=null,next=null;int nextIn=Integer.MAX_VALUE;
        for(Store.Entry e:Store.load(c)){
            if(!me.isEmpty()&&!me.equalsIgnoreCase(e.teacher==null?"":e.teacher.trim()))continue;
            int add=(e.day-today+7)%7;
            if(add==0&&nowMin>=e.start&&nowMin<e.end){
                if(current==null||e.start>current.start)current=e;
                continue;
            }
            int in=add*1440+e.start-nowMin;
            if(in>0&&in<nextIn){nextIn=in;next=e;}
        }
        rv.setViewVisibility(R.id.widget_countdown,View.GONE);
        if(current!=null){
            rv.setTextViewText(R.id.widget_title,Lang.tr("حصتي الآن")+"  •  "+Lang.dayLabel(current.day));
            rv.setTextViewText(R.id.widget_subject,Subjects.display(current.subject)+" — "+current.classes);
            rv.setTextViewText(R.id.widget_detail,current.teacher+"  •  "+
                Store.fmt(current.start)+"–"+Store.fmt(current.end));
            // عدّاد حي حتى نهاية الحصة
            Calendar end=Calendar.getInstance();
            end.set(Calendar.HOUR_OF_DAY,current.end/60);end.set(Calendar.MINUTE,current.end%60);
            end.set(Calendar.SECOND,0);end.set(Calendar.MILLISECOND,0);
            long remain=end.getTimeInMillis()-System.currentTimeMillis();
            if(remain>0){
                rv.setViewVisibility(R.id.widget_countdown,View.VISIBLE);
                rv.setChronometer(R.id.widget_countdown,
                    SystemClock.elapsedRealtime()+remain,Lang.tr("⏳ تنتهي بعد %s"),true);
                if(android.os.Build.VERSION.SDK_INT>=24)
                    rv.setChronometerCountDown(R.id.widget_countdown,true);
            }
        }else if(next!=null){
            rv.setTextViewText(R.id.widget_title,Lang.tr("الحصة القادمة")+"  •  "+Lang.dayLabel(next.day));
            rv.setTextViewText(R.id.widget_subject,Subjects.display(next.subject)+" — "+next.classes);
            String when=nextIn<60?Lang.tr("بعد ")+nextIn+Lang.tr(" دقيقة")
                :nextIn<1440?Lang.tr("بعد ")+(nextIn/60)+Lang.tr(" ساعة و")+(nextIn%60)+Lang.tr(" دقيقة")
                :Lang.tr("بعد ")+(nextIn/1440)+Lang.tr(" يوم");
            rv.setTextViewText(R.id.widget_detail,next.teacher+"  •  "+
                Store.fmt(next.start)+"–"+Store.fmt(next.end)+"  •  "+when);
            Calendar startCal=Calendar.getInstance();
            startCal.add(Calendar.DAY_OF_YEAR,(next.day-today+7)%7);
            startCal.set(Calendar.HOUR_OF_DAY,next.start/60);startCal.set(Calendar.MINUTE,next.start%60);
            startCal.set(Calendar.SECOND,0);startCal.set(Calendar.MILLISECOND,0);
            long remain2=startCal.getTimeInMillis()-System.currentTimeMillis();
            if(remain2>0&&remain2<86400000L){
                rv.setViewVisibility(R.id.widget_countdown,View.VISIBLE);
                rv.setChronometer(R.id.widget_countdown,
                    SystemClock.elapsedRealtime()+remain2,Lang.tr("⏳ تبدأ بعد %s"),true);
                if(android.os.Build.VERSION.SDK_INT>=24)
                    rv.setChronometerCountDown(R.id.widget_countdown,true);
            }
            next=null; // عُرضت كرئيسية فلا تُكرر في سطر القادمة
        }else{
            rv.setTextViewText(R.id.widget_title,Lang.tr("حصتي الآن"));
            rv.setTextViewText(R.id.widget_subject,Lang.tr("لا حصص مسجلة"));
            rv.setTextViewText(R.id.widget_detail,Lang.tr("افتح التطبيق لإضافة جدولك"));
        }
        if(next!=null){
            rv.setTextViewText(R.id.widget_next_lesson,Lang.tr("التالي: ")+
                Subjects.display(next.subject)+" — "+next.classes+"  •  "+
                Lang.dayLabel(next.day)+" "+Store.fmt(next.start));
        }else rv.setTextViewText(R.id.widget_next_lesson,"");
        Intent open=new Intent(c,MainActivity.class);
        PendingIntent pi=PendingIntent.getActivity(c,7,open,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
        rv.setOnClickPendingIntent(R.id.widget_root,pi);
        Intent att=new Intent(c,MainActivity.class);
        att.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP);
        att.putExtra("widgetTab",4);
        Store.Entry focus=current!=null?current:null;
        if(focus!=null)for(String cl:WidgetCommon.classSet(focus.classes)){att.putExtra("widgetStudentClass",cl);break;}
        PendingIntent attPi=PendingIntent.getActivity(c,8,att,
            PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
        rv.setOnClickPendingIntent(R.id.widget_attendance_btn,attPi);
        return rv;
    }
}
