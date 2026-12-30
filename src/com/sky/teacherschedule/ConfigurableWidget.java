package com.sky.teacherschedule;
import android.appwidget.*;
import android.content.*;
/** قاعدة الويدجتات الثلاثة القابلة للضبط */
public abstract class ConfigurableWidget extends AppWidgetProvider {
    abstract int kind();
    public void onUpdate(Context c,AppWidgetManager mgr,int[] ids){
        for(int id:ids) mgr.updateAppWidget(id,WidgetCommon.build(c,kind(),id));
    }
    public void onDeleted(Context c,int[] ids){
        for(int id:ids) WidgetCommon.clearConfig(c,kind(),id);
    }
}
