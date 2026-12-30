package com.sky.teacherschedule;
import android.app.*;
import android.appwidget.*;
import android.content.*;
import android.graphics.Color;
import android.os.Bundle;
import android.text.*;
import android.view.*;
import android.widget.*;
import java.util.*;
/** شاشة ضبط الويدجت: اختيار المعلم المشرف / المعلم / الفصل لهذه النسخة من الويدجت */
public class WidgetConfigActivity extends Activity {
    int widgetId=AppWidgetManager.INVALID_APPWIDGET_ID;
    int kind=WidgetCommon.TEACH;
    List<String[]> all=new ArrayList<>(), shown=new ArrayList<>();
    ArrayAdapter<String> adapter;
    int dp(int v){return (int)(v*getResources().getDisplayMetrics().density+0.5f);}
    String tr(String s){return Lang.tr(s);}

    protected void onCreate(Bundle b){
        super.onCreate(b);
        Lang.init(this);
        setResult(RESULT_CANCELED);
        Intent i=getIntent();
        Bundle ex=i.getExtras();
        if(ex!=null) widgetId=ex.getInt(AppWidgetManager.EXTRA_APPWIDGET_ID,AppWidgetManager.INVALID_APPWIDGET_ID);
        if(widgetId==AppWidgetManager.INVALID_APPWIDGET_ID){finish();return;}
        // نوع الويدجت من مكوّن المزوّد
        try{
            AppWidgetProviderInfo info=AppWidgetManager.getInstance(this).getAppWidgetInfo(widgetId);
            String cls=info!=null&&info.provider!=null?info.provider.getClassName():"";
            if(cls.contains("Supervisor")) kind=WidgetCommon.SUP;
            else if(cls.contains("Students")) kind=WidgetCommon.STUDENTS;
            else if(cls.contains("Class")) kind=WidgetCommon.CLASS;
            else kind=WidgetCommon.TEACH;
        }catch(Exception ignored){}
        boolean dark=Store.dark(this);
        int bg=dark?Color.rgb(7,10,24):Color.rgb(232,240,255);
        int text=dark?Color.rgb(240,244,255):Color.rgb(15,32,58);
        int card=dark?Color.rgb(20,27,48):Color.WHITE;
        getWindow().getDecorView().setLayoutDirection(Lang.en?View.LAYOUT_DIRECTION_LTR:View.LAYOUT_DIRECTION_RTL);

        LinearLayout root=new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(bg);
        root.setPadding(dp(18),dp(18),dp(18),dp(18));
        TextView title=new TextView(this);
        title.setText(tr(kind==WidgetCommon.SUP?"اختر المعلم المشرف":kind==WidgetCommon.TEACH?"اختر المعلم":kind==WidgetCommon.STUDENTS?"اختر فصل الطلاب":"اختر الفصل"));
        title.setTextSize(21);title.setTextColor(text);title.setTypeface(null,android.graphics.Typeface.BOLD);
        root.addView(title);
        TextView sub=new TextView(this);
        sub.setText(tr(kind==WidgetCommon.STUDENTS?"سيعرض الويدجت أسماء طلاب الفصل، واضغط ✓/× لتبديل الحضور أو الاسم لفتح تبويب متابعة الطلاب.":"سيعرض الويدجت كل حصص اليوم الدراسي في قائمة قابلة للتمرير، مع تمييز الحصة الحالية."));
        sub.setTextSize(14);sub.setTextColor(dark?Color.rgb(165,180,205):Color.rgb(92,110,140));
        sub.setPadding(0,dp(4),0,dp(12));
        root.addView(sub);

        all=WidgetCommon.options(this,kind);
        if(all.isEmpty()){
            TextView empty=new TextView(this);
            empty.setText(tr(kind==WidgetCommon.SUP
                ?"لا يوجد معلمون مشرفون بعد — امسح جدول فصل (aSc) أولًا ليظهر مشرفه هنا."
                :"لا توجد بيانات بعد — افتح التطبيق وامسح جدولًا أولًا."));
            empty.setTextSize(16);empty.setTextColor(text);
            root.addView(empty);
            setContentView(root);
            return;
        }
        EditText search=new EditText(this);
        search.setHint(tr("بحث…"));search.setSingleLine(true);
        search.setTextColor(text);search.setHintTextColor(dark?Color.rgb(165,180,205):Color.rgb(92,110,140));search.setBackgroundColor(card);
        search.setPadding(dp(14),dp(12),dp(14),dp(12));
        root.addView(search);
        ListView list=new ListView(this);
        list.setBackgroundColor(card);
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,0,1);
        lp.setMargins(0,dp(12),0,0);list.setLayoutParams(lp);
        adapter=new ArrayAdapter<String>(this,android.R.layout.simple_list_item_1,new ArrayList<String>()){
            public View getView(int pos,View v,ViewGroup parent){
                TextView t=(TextView)super.getView(pos,v,parent);
                t.setTextColor(text);t.setTextSize(17);
                t.setPadding(dp(16),dp(14),dp(16),dp(14));
                return t;
            }
        };
        list.setAdapter(adapter);
        root.addView(list);
        filter("");
        search.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int a,int b,int c){}
            public void onTextChanged(CharSequence s,int a,int b,int c){filter(s.toString());}
            public void afterTextChanged(Editable e){}
        });
        list.setOnItemClickListener((parent,view,pos,id)->{
            if(pos<0||pos>=shown.size()) return;
            String value=shown.get(pos)[0];
            WidgetCommon.setConfig(this,kind,widgetId,value);
            WidgetCommon.updateOne(this,kind,widgetId);
            Intent result=new Intent();
            result.putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,widgetId);
            setResult(RESULT_OK,result);
            finish();
        });
        setContentView(root);
    }
    void filter(String q){
        shown.clear();adapter.clear();
        String needle=q==null?"":q.trim().toLowerCase(Locale.US);
        for(String[] o:all)
            if(needle.isEmpty()||o[1].toLowerCase(Locale.US).contains(needle)){shown.add(o);adapter.add(o[1]);}
        adapter.notifyDataSetChanged();
    }
}
