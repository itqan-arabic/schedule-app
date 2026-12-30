package com.sky.teacherschedule;
import android.app.*;
import android.appwidget.*;
import android.content.*;
import android.widget.RemoteViews;
import java.util.*;
/** ويدجت الشاشة الرئيسية: الحصة الحالية/القادمة */
public class NextLessonWidget extends AppWidgetProvider {
    public void onUpdate(Context c,AppWidgetManager mgr,int[] ids){
        for(int id:ids) mgr.updateAppWidget(id,build(c));
    }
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
        Calendar now=Calendar.getInstance();
        int today=now.get(Calendar.DAY_OF_WEEK)-1; // Sun=0
        int nowMin=now.get(Calendar.HOUR_OF_DAY)*60+now.get(Calendar.MINUTE);
        Store.Entry best=null;int bestIn=Integer.MAX_VALUE;boolean current=false;
        for(Store.Entry e:Store.load(c)){
            int add=(e.day-today+7)%7;
            int in=add*1440+e.start-nowMin;
            boolean cur=add==0&&nowMin>=e.start&&nowMin<e.end;
            if(cur){best=e;current=true;bestIn=0;break;}
            if(in>0&&in<bestIn){bestIn=in;best=e;}
        }
        if(best==null){
            rv.setTextViewText(R.id.widget_title,Lang.tr("الحصة القادمة"));
            rv.setTextViewText(R.id.widget_subject,Lang.tr("لا حصص مسجلة"));
            rv.setTextViewText(R.id.widget_detail,Lang.tr("افتح التطبيق لإضافة جدولك"));
        }else{
            rv.setTextViewText(R.id.widget_title,Lang.tr(current?"الحصة الحالية الآن":"الحصة القادمة")+
                "  •  "+Lang.dayLabel(best.day));
            rv.setTextViewText(R.id.widget_subject,Subjects.display(best.subject)+" — "+best.classes);
            String when=current?Lang.tr("تنتهي ")+Store.fmt(best.end)
                :bestIn<60?Lang.tr("بعد ")+bestIn+Lang.tr(" دقيقة")
                :bestIn<1440?Lang.tr("بعد ")+(bestIn/60)+Lang.tr(" ساعة و")+(bestIn%60)+Lang.tr(" دقيقة")
                :Lang.tr("بعد ")+(bestIn/1440)+Lang.tr(" يوم");
            rv.setTextViewText(R.id.widget_detail,best.teacher+"  •  "+Store.fmt(best.start)+"–"+Store.fmt(best.end)+"  •  "+when);
        }
        Intent open=new Intent(c,MainActivity.class);
        PendingIntent pi=PendingIntent.getActivity(c,7,open,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
        rv.setOnClickPendingIntent(R.id.widget_root,pi);
        return rv;
    }
}
