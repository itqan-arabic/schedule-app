package com.sky.teacherschedule;
import android.content.*;
import android.os.Bundle;
import android.widget.*;
import java.util.*;
/** خدمة قوائم الويدجت القابلة للتمرير: كل حصص اليوم / أسماء طلاب الفصل */
public class WidgetListService extends RemoteViewsService {
    public RemoteViewsFactory onGetViewFactory(Intent intent){
        int kind=intent.getIntExtra("kind",WidgetCommon.TEACH);
        int id=intent.getIntExtra("widgetId",0);
        return new Factory(getApplicationContext(),kind,id);
    }
    static class Factory implements RemoteViewsFactory {
        final Context c; final int kind,widgetId;
        List<Store.Entry> lessons=new ArrayList<>();
        List<String> students=new ArrayList<>();
        String value="";
        Factory(Context c,int kind,int widgetId){this.c=c;this.kind=kind;this.widgetId=widgetId;}
        public void onCreate(){load();}
        public void onDataSetChanged(){load();}
        public void onDestroy(){lessons.clear();students.clear();}
        void load(){
            Lang.init(c);
            value=WidgetCommon.config(c,kind,widgetId);
            lessons.clear();students.clear();
            if(value.isEmpty()) return;
            if(kind==WidgetCommon.STUDENTS){
                students=Store.students(c,value);
            }else{
                int today=Calendar.getInstance().get(Calendar.DAY_OF_WEEK)-1; // Sun=0
                for(Store.Entry e:WidgetCommon.entriesFor(c,kind,value))
                    if(e.day==today) lessons.add(e);
                Collections.sort(lessons,(x,y)->x.start-y.start);
            }
        }
        public int getCount(){return kind==WidgetCommon.STUDENTS?students.size():lessons.size();}
        public long getItemId(int pos){return pos;}
        public boolean hasStableIds(){return false;}
        public int getViewTypeCount(){return 1;}
        public RemoteViews getLoadingView(){return null;}
        public RemoteViews getViewAt(int pos){
            Lang.init(c);
            if(kind==WidgetCommon.STUDENTS){
                if(pos<0||pos>=students.size()) return null;
                String name=students.get(pos);
                org.json.JSONObject rec=WidgetCommon.todayRecord(c,value,false);
                int mark=WidgetCommon.attMark(rec,name);
                int part=WidgetCommon.recInt(rec,"participation",name,0);
                int hw=WidgetCommon.recInt(rec,"homework",name,0);
                RemoteViews rv=new RemoteViews(c.getPackageName(),R.layout.widget_item_student);
                rv.setTextViewText(R.id.item_title,(pos+1)+". "+name);
                rv.setTextViewText(R.id.item_detail,
                    Lang.tr(mark==1?"غائب":mark==0?"حاضر":"غير مسجل")+"  •  "+Lang.tr("المشاركات")+" "+part
                    +"  •  "+Lang.tr(hw==1?"الواجب ✓":hw==2?"الواجب ×":"الواجب —"));
                rv.setTextViewText(R.id.item_toggle,mark==1?"×":mark==0?"✓":"—");
                rv.setInt(R.id.item_toggle,"setBackgroundResource",
                    mark==1?R.drawable.widget_btn_absent:mark==0?R.drawable.widget_btn_present
                        :R.drawable.widget_btn_unrecorded);
                // الضغط على الاسم يفتح تبويب الطلاب لهذا الفصل والطالب
                Intent open=new Intent();
                open.setAction(WidgetCommon.ACTION_OPEN_STUDENT);
                Bundle ex=new Bundle();
                ex.putInt("widgetTab",4);
                ex.putString("widgetStudentClass",value);
                ex.putString("widgetStudentName",name);
                open.putExtras(ex);
                rv.setOnClickFillInIntent(R.id.item_main,open);
                // زر ✓/× يبدّل الحضور من الويدجت مباشرة (قالب البث في WidgetCommon)
                Intent toggle=new Intent();
                toggle.setAction(WidgetCommon.ACTION_TOGGLE);
                Bundle tx=new Bundle();
                tx.putString("cls",value);
                tx.putString("student",name);
                tx.putInt("widgetId",widgetId);
                toggle.putExtras(tx);
                rv.setOnClickFillInIntent(R.id.item_toggle,toggle);
                return rv;
            }
            if(pos<0||pos>=lessons.size()) return null;
            Store.Entry e=lessons.get(pos);
            Calendar now=Calendar.getInstance();
            int nowMin=now.get(Calendar.HOUR_OF_DAY)*60+now.get(Calendar.MINUTE);
            boolean cur=nowMin>=e.start&&nowMin<e.end;
            boolean done=nowMin>=e.end;
            RemoteViews rv=new RemoteViews(c.getPackageName(),R.layout.widget_item_lesson);
            rv.setInt(R.id.item_root,"setBackgroundResource",
                cur?R.drawable.widget_item_current_bg:R.drawable.widget_item_bg);
            rv.setTextViewText(R.id.item_marker,cur?"▶":done?"✓":"•");
            rv.setTextViewText(R.id.item_time,Store.fmt(e.start)+"–"+Store.fmt(e.end));
            rv.setTextViewText(R.id.item_title,Subjects.display(e.subject)
                +(cur?"  •  "+Lang.tr("الحصة الحالية الآن"):""));
            String detail;
            if(kind==WidgetCommon.TEACH) detail=e.classes;
            else if(e.teacher!=null&&!e.teacher.trim().isEmpty())
                detail=e.teacher.trim()+(kind==WidgetCommon.SUP?" — "+e.classes:"");
            else detail=e.classes;
            rv.setTextViewText(R.id.item_detail,detail);
            Intent open=new Intent();
            Bundle ex=new Bundle();
            if(kind==WidgetCommon.TEACH){ex.putInt("widgetTab",2);ex.putString("widgetGrid","المعلم: "+value);}
            else{
                String cls=kind==WidgetCommon.CLASS?value:"";
                if(kind==WidgetCommon.SUP){
                    Set<String> s=WidgetCommon.supervisorClasses(c,value);
                    if(!s.isEmpty()) cls=s.iterator().next();
                }
                ex.putInt("widgetTab",1);
                if(!cls.isEmpty()) ex.putString("widgetGrid","الفصل: "+cls);
            }
            open.putExtras(ex);
            rv.setOnClickFillInIntent(R.id.item_root,open);
            return rv;
        }
    }
}
