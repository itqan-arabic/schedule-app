package com.sky.teacherschedule;
import android.content.*;
/** ويدجت طلاب الفصل: أسماء الطلاب وتبديل الحضور ✓/× من الويدجت، والضغط على الاسم يفتح تبويب الطلاب */
public class StudentsWidget extends ConfigurableWidget {
    int kind(){return WidgetCommon.STUDENTS;}
    public void onReceive(Context c,Intent i){
        super.onReceive(c,i);
        if(i!=null&&WidgetCommon.ACTION_OPEN_STUDENT.equals(i.getAction())){
            Intent open=new Intent(c,MainActivity.class);
            open.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP);
            open.putExtra("widgetTab",4);
            open.putExtra("widgetStudentClass",i.getStringExtra("widgetStudentClass"));
            open.putExtra("widgetStudentName",i.getStringExtra("widgetStudentName"));
            c.startActivity(open);
        }else if(i!=null&&WidgetCommon.ACTION_TOGGLE.equals(i.getAction())){
            String cls=i.getStringExtra("cls");
            String student=i.getStringExtra("student");
            int id=i.getIntExtra("widgetId",0);
            if(cls!=null&&student!=null){
                WidgetCommon.toggleAttendance(c,cls,student);
                WidgetCommon.updateOne(c,WidgetCommon.STUDENTS,id);
            }
        }
    }
}
