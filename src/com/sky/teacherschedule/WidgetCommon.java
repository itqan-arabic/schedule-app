package com.sky.teacherschedule;
import android.app.*;
import android.appwidget.*;
import android.content.*;
import android.net.Uri;
import android.os.SystemClock;
import android.view.View;
import android.widget.RemoteViews;
import java.util.*;
/** ويدجتات قابلة للضبط: معلم مشرف / معلم محدد / فصل محدد — كل نسخة بضبطها المستقل */
public class WidgetCommon {
    public static final int SUP=0, TEACH=1, CLASS=2, STUDENTS=3;
    public static final String ACTION_TOGGLE="com.sky.teacherschedule.WIDGET_TOGGLE_ATTENDANCE";
    public static final String ACTION_OPEN_STUDENT="com.sky.teacherschedule.WIDGET_OPEN_STUDENT";
    static SharedPreferences prefs(Context c){return c.getSharedPreferences("widgets",Context.MODE_PRIVATE);}
    static String key(int kind,int id){return kind+"_"+id;}
    public static String config(Context c,int kind,int id){return prefs(c).getString(key(kind,id),"");}
    public static void setConfig(Context c,int kind,int id,String v){
        prefs(c).edit().putString(key(kind,id),v==null?"":v).apply();}
    public static void clearConfig(Context c,int kind,int id){
        prefs(c).edit().remove(key(kind,id)).apply();}

    static Set<String> classSet(String s){
        Set<String> out=new LinkedHashSet<>();
        if(s!=null) for(String p:s.split("[،,؛\\s]+")) if(!p.trim().isEmpty()) out.add(p.trim());
        return out;
    }
    /** خيارات الضبط: كل عنصر {القيمة المحفوظة، التسمية المعروضة} */
    public static List<String[]> options(Context c,int kind){
        List<String[]> out=new ArrayList<>();
        List<Store.Entry> all=Store.load(c);
        if(kind==SUP){
            Map<String,Set<String>> map=new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
            for(Store.Entry e:all){
                String s=e.supervisor==null?"":e.supervisor.trim();
                if(s.isEmpty()) continue;
                Set<String> cls=map.get(s);
                if(cls==null){cls=new TreeSet<>(String.CASE_INSENSITIVE_ORDER);map.put(s,cls);}
                cls.addAll(classSet(e.classes));
            }
            for(Map.Entry<String,Set<String>> en:map.entrySet())
                out.add(new String[]{en.getKey(),en.getKey()+(en.getValue().isEmpty()?"":" — "+join(en.getValue()))});
        }else if(kind==TEACH){
            Set<String> set=new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
            for(Store.Entry e:all){
                String t=e.teacher==null?"":e.teacher.trim();
                if(!t.isEmpty()&&!"class".equals(e.source)&&!t.equals("معلم غير محدد")) set.add(t);
            }
            for(String t:set) out.add(new String[]{t,t});
        }else if(kind==STUDENTS){
            Set<String> set=new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
            for(Store.Entry e:all) set.addAll(classSet(e.classes));
            org.json.JSONObject st=Store.jsonObject(c,"students");
            java.util.Iterator<String> it=st.keys();while(it.hasNext())set.add(it.next());
            for(String t:set){
                int n=Store.students(c,t).size();
                out.add(new String[]{t,t+(n>0?" — "+n+" "+Lang.tr("طالب"):"")});
            }
        }else{
            Set<String> set=new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
            for(Store.Entry e:all) set.addAll(classSet(e.classes));
            for(String t:set) out.add(new String[]{t,t});
        }
        return out;
    }
    static String join(Collection<String> s){
        StringBuilder b=new StringBuilder();
        for(String x:s){if(b.length()>0)b.append("، ");b.append(x);}
        return b.toString();
    }
    /** فصول المعلم المشرف */
    public static Set<String> supervisorClasses(Context c,String sup){
        Set<String> out=new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        for(Store.Entry e:Store.load(c))
            if(sup!=null&&sup.equalsIgnoreCase(e.supervisor==null?"":e.supervisor.trim()))
                out.addAll(classSet(e.classes));
        return out;
    }
    public static List<Store.Entry> entriesFor(Context c,int kind,String value){
        List<Store.Entry> out=new ArrayList<>();
        if(value==null||value.isEmpty()) return out;
        for(Store.Entry e:Store.load(c)){
            boolean ok;
            if(kind==SUP) ok=value.equalsIgnoreCase(e.supervisor==null?"":e.supervisor.trim());
            else if(kind==TEACH) ok=value.equalsIgnoreCase(e.teacher==null?"":e.teacher.trim())&&!"class".equals(e.source);
            else { ok=false; for(String cl:classSet(e.classes)) if(cl.equalsIgnoreCase(value)) ok=true; }
            if(ok) out.add(e);
        }
        Collections.sort(out,(x,y)->x.day!=y.day?x.day-y.day:x.start-y.start);
        return out;
    }

    public static void updateAll(Context c){
        try{
            AppWidgetManager mgr=AppWidgetManager.getInstance(c);
            Class<?>[] provs={SupervisorWidget.class,TeacherWidget.class,ClassWidget.class,StudentsWidget.class};
            int[] kinds={SUP,TEACH,CLASS,STUDENTS};
            for(int i=0;i<provs.length;i++){
                int[] ids=mgr.getAppWidgetIds(new ComponentName(c,provs[i]));
                for(int id:ids){
                    mgr.updateAppWidget(id,build(c,kinds[i],id));
                    mgr.notifyAppWidgetViewDataChanged(id,R.id.widget_list);
                }
            }
        }catch(Exception ignored){}
    }
    public static void updateOne(Context c,int kind,int id){
        try{
            AppWidgetManager mgr=AppWidgetManager.getInstance(c);
            mgr.updateAppWidget(id,build(c,kind,id));
            mgr.notifyAppWidgetViewDataChanged(id,R.id.widget_list);
        }catch(Exception ignored){}
    }
    // ===== سجل طلاب اليوم (نفس بنية تبويب الطلاب: studentRecords بمادة فارغة) =====
    public static String todayStr(){
        return new java.text.SimpleDateFormat("yyyy-MM-dd",Locale.US).format(new Date());}
    public static org.json.JSONObject todayRecord(Context c,String cls,boolean create){
        String date=todayStr();
        org.json.JSONArray a=Store.jsonArray(c,"studentRecords");
        for(int i=0;i<a.length();i++){org.json.JSONObject o=a.optJSONObject(i);
            if(o!=null&&o.optString("class").equals(cls)&&o.optString("subject").isEmpty()
               &&o.optString("date").equals(date)) return o;}
        if(!create) return null;
        org.json.JSONObject o=new org.json.JSONObject();
        try{o.put("id",System.currentTimeMillis());o.put("date",date);o.put("week",Store.weekOfDate(c,date));o.put("class",cls);
            o.put("subject","");o.put("triState",1);o.put("marks",new org.json.JSONObject());
            o.put("participation",new org.json.JSONObject());o.put("homework",new org.json.JSONObject());}
        catch(Exception ignored){}
        a.put(o);Store.putJsonArray(c,"studentRecords",a);
        return o;
    }
    public static int recInt(org.json.JSONObject rec,String field,String name,int def){
        if(rec==null) return def;
        org.json.JSONObject m=rec.optJSONObject(field);
        return m==null?def:m.optInt(name,def);
    }
    /** حضور ثلاثي: ‎-1 غير مسجل / 0 حاضر / 1 غائب (سجل قديم بلا triState: الغائب عن marks حاضر ضمنيًا كما كان) */
    public static int attMark(org.json.JSONObject rec,String name){
        if(rec==null)return -1;
        org.json.JSONObject m=rec.optJSONObject("marks");
        if(m==null||!m.has(name))return rec.optInt("triState",0)==1?-1:0;
        int v=m.optInt(name,-1);
        return v==1?1:v==0?0:-1;
    }
    /** تبديل حضور طالب اليوم من الويدجت: غير مسجل ← ✓ حاضر ← × غائب ← غير مسجل */
    public static void toggleAttendance(Context c,String cls,String student){
        org.json.JSONObject rec=todayRecord(c,cls,true);
        if(rec==null) return;
        try{
            org.json.JSONObject m=rec.optJSONObject("marks");
            if(m==null){m=new org.json.JSONObject();rec.put("marks",m);}
            if(rec.optInt("triState",0)!=1){ // تثبيت الحاضرين ضمنيًا في السجل القديم أول مرة
                for(String n:Store.students(c,cls))if(!m.has(n))m.put(n,0);
                rec.put("triState",1);
            }
            int cur=attMark(rec,student);
            int nm=cur<0?0:cur==0?1:-1;
            if(nm<0)m.remove(student);else m.put(student,nm);
        }catch(Exception ignored){}
        org.json.JSONArray a=Store.jsonArray(c,"studentRecords");
        for(int i=0;i<a.length();i++){org.json.JSONObject o=a.optJSONObject(i);
            if(o!=null&&o.optLong("id")==rec.optLong("id")){
                try{a.put(i,rec);}catch(Exception ignored){}
                Store.putJsonArray(c,"studentRecords",a);return;}}
        a.put(rec);Store.putJsonArray(c,"studentRecords",a);
    }

    public static int bgRes(Context c){
        int t=Store.colorTheme(c);
        if(Store.dark(c))return R.drawable.widget_bg_dark;
        return t==1?R.drawable.widget_bg_purple:t==2?R.drawable.widget_bg_gold
            :t==3?R.drawable.widget_bg_pink:R.drawable.widget_bg_light;
    }
    public static String supervisionToday(Context c){
        String today=todayStr();
        for(Store.Duty d:Store.loadDuties(c))if(d.date.equals(today))
            return Lang.tr("🛡️ إشراف اليوم: ")+d.teacher+"  •  "+Store.fmt(d.start)+"–"+Store.fmt(d.end);
        return Lang.tr("🛡️ لا إشراف مسجل اليوم");
    }
    static RemoteViews build(Context c,int kind,int id){
        Lang.init(c);
        RemoteViews rv=new RemoteViews(c.getPackageName(),R.layout.widget_collection);
        rv.setInt(R.id.widget_root,"setBackgroundResource",bgRes(c));
        rv.setTextViewText(R.id.widget_supervision,supervisionToday(c));
        rv.setTextViewText(R.id.widget_attendance_btn,Lang.tr("✓ الحضور"));
        rv.setTextViewText(R.id.widget_refresh_btn,Lang.tr("🔄 تحديث"));
        String value=config(c,kind,id);
        String icon=kind==SUP?"🛡️ ":kind==TEACH?"👨‍🏫 ":kind==STUDENTS?"🎓 ":"🏫 ";
        if(value.isEmpty()){
            rv.setTextViewText(R.id.widget_title,Lang.tr(kind==SUP?"ويدجت المعلم المشرف"
                :kind==TEACH?"ويدجت حصص معلم":kind==STUDENTS?"ويدجت طلاب الفصل":"ويدجت حصص فصل"));
            rv.setTextViewText(R.id.widget_subject,Lang.tr("اضغط مطولًا ثم «إعادة الضبط» للاختيار"));
            rv.setTextViewText(R.id.widget_detail,"");
            rv.setTextViewText(R.id.widget_empty,"");
        }else if(kind==STUDENTS){
            List<String> students=Store.students(c,value);
            org.json.JSONObject rec=todayRecord(c,value,false);
            int present=0,absent=0,notRec=0;
            for(String n:students){int mk=attMark(rec,n);
                if(mk==1)absent++;else if(mk==0)present++;else notRec++;}
            rv.setTextViewText(R.id.widget_title,icon+Lang.tr("طلاب الفصل")+" "+value);
            rv.setTextViewText(R.id.widget_subject,todayStr()+"  •  "+Lang.tr("سُجّل ")
                +(present+absent)+Lang.tr(" من ")+students.size()
                +"  •  ✓ "+present+" "+Lang.tr("حاضر")+"  •  × "+absent+" "+Lang.tr("غائب")
                +"  •  — "+notRec+" "+Lang.tr("غير مسجل"));
            rv.setTextViewText(R.id.widget_detail,Lang.tr("اضغط —/✓/× لتبديل الحضور، والاسم للمشاركات والواجب والدرجات"));
            rv.setTextViewText(R.id.widget_empty,students.isEmpty()
                ?Lang.tr("لا طلاب مسجلون لهذا الفصل بعد — افتح التطبيق وأضف الأسماء"):"");
        }else{
            String title=icon+value;
            if(kind==SUP){
                Set<String> cls=supervisorClasses(c,value);
                if(!cls.isEmpty()) title+=" — "+join(cls);
            }
            rv.setTextViewText(R.id.widget_title,title);
            List<Store.Entry> list=entriesFor(c,kind,value);
            Calendar now=Calendar.getInstance();
            int today=now.get(Calendar.DAY_OF_WEEK)-1; // Sun=0
            int nowMin=now.get(Calendar.HOUR_OF_DAY)*60+now.get(Calendar.MINUTE);
            int todayCount=0;
            Store.Entry best=null;int bestIn=Integer.MAX_VALUE;boolean current=false;
            for(Store.Entry e:list){
                if(e.day==today) todayCount++;
                int add=(e.day-today+7)%7;
                int in=add*1440+e.start-nowMin;
                boolean cur=add==0&&nowMin>=e.start&&nowMin<e.end;
                if(cur){best=e;current=true;bestIn=0;continue;}
                if(in>0&&in<bestIn&&!current){bestIn=in;best=e;}
            }
            if(best==null){
                rv.setTextViewText(R.id.widget_subject,Lang.tr("لا حصص مسجلة"));
                rv.setTextViewText(R.id.widget_detail,Lang.tr("افتح التطبيق لإضافة جدولك"));
            }else{
                rv.setTextViewText(R.id.widget_subject,
                    Lang.tr(current?"الحصة الحالية الآن":"الحصة القادمة")+"  •  "+Lang.dayLabel(best.day)+"  •  "+
                    Subjects.display(best.subject)+(kind==TEACH?" — "+best.classes:
                        best.teacher!=null&&!best.teacher.trim().isEmpty()?" — "+best.teacher.trim():" — "+best.classes));
                String when=current?Lang.tr("تنتهي ")+Store.fmt(best.end)
                    :bestIn<60?Lang.tr("بعد ")+bestIn+Lang.tr(" دقيقة")
                    :bestIn<1440?Lang.tr("بعد ")+(bestIn/60)+Lang.tr(" ساعة و")+(bestIn%60)+Lang.tr(" دقيقة")
                    :Lang.tr("بعد ")+(bestIn/1440)+Lang.tr(" يوم");
                rv.setTextViewText(R.id.widget_detail,Store.fmt(best.start)+"–"+Store.fmt(best.end)
                    +"  •  "+when+"  •  "+Lang.tr("حصص اليوم:")+" "+todayCount);
            }
            rv.setTextViewText(R.id.widget_empty,todayCount==0?Lang.tr("لا حصص اليوم"):"");
            rv.setViewVisibility(R.id.widget_countdown,View.GONE);
            if(best!=null){
                Calendar target=Calendar.getInstance();
                target.add(Calendar.DAY_OF_YEAR,(best.day-today+7)%7);
                int tm=current?best.end:best.start;
                target.set(Calendar.HOUR_OF_DAY,tm/60);target.set(Calendar.MINUTE,tm%60);
                target.set(Calendar.SECOND,0);target.set(Calendar.MILLISECOND,0);
                long remain=target.getTimeInMillis()-System.currentTimeMillis();
                if(remain>0&&remain<86400000L){
                    rv.setViewVisibility(R.id.widget_countdown,View.VISIBLE);
                    rv.setChronometer(R.id.widget_countdown,SystemClock.elapsedRealtime()+remain,
                        Lang.tr(current?"⏳ تنتهي بعد %s":"⏳ تبدأ بعد %s"),true);
                    if(android.os.Build.VERSION.SDK_INT>=24)
                        rv.setChronometerCountDown(R.id.widget_countdown,true);
                }
            }
        }
        // قائمة قابلة للتمرير: كل حصص اليوم / أسماء الطلاب
        Intent svc=new Intent(c,WidgetListService.class);
        svc.putExtra("kind",kind);svc.putExtra("widgetId",id);
        svc.setData(Uri.parse("widgetlist://"+kind+"/"+id));
        rv.setRemoteAdapter(R.id.widget_list,svc);
        rv.setEmptyView(R.id.widget_list,R.id.widget_empty);
        // قالب ضغط عناصر القائمة: فتح التطبيق (للدروس ولاسم الطالب)
        Intent openItem=new Intent(c,MainActivity.class);
        openItem.setData(Uri.parse("widgetitem://"+kind+"/"+id));
        openItem.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent itemPi=PendingIntent.getActivity(c,2000+kind*100000+id,openItem,
            PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_MUTABLE);
        if(kind==STUDENTS){
            // قالب بثّي واحد للقائمة: fill-in الاسم يفتح تبويب الطلاب، وfill-in زر ✓/× يبدّل الحضور
            Intent tpl=new Intent(c,StudentsWidget.class);
            tpl.setData(Uri.parse("widgettoggle://"+id));
            PendingIntent tplPi=PendingIntent.getBroadcast(c,3000+id,tpl,
                PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_MUTABLE);
            rv.setPendingIntentTemplate(R.id.widget_list,tplPi);
        }else{
            rv.setPendingIntentTemplate(R.id.widget_list,itemPi);
        }
        // الضغط على رأس الويدجت يفتح التطبيق على العرض المناسب
        Intent open=new Intent(c,MainActivity.class);
        open.setData(Uri.parse("widget://"+kind+"/"+id));
        open.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP);
        if(!value.isEmpty()){
            if(kind==STUDENTS){open.putExtra("widgetTab",4);open.putExtra("widgetStudentClass",value);}
            else if(kind==TEACH){open.putExtra("widgetTab",2);open.putExtra("widgetGrid","المعلم: "+value);}
            else{
                String cls=kind==CLASS?value:"";
                if(kind==SUP){Set<String> s=supervisorClasses(c,value);if(!s.isEmpty())cls=s.iterator().next();}
                open.putExtra("widgetTab",1);
                if(!cls.isEmpty()) open.putExtra("widgetGrid","الفصل: "+cls);
            }
        }
        PendingIntent pi=PendingIntent.getActivity(c,1000+kind*100000+id,open,
            PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
        rv.setOnClickPendingIntent(R.id.widget_title,pi);
        rv.setOnClickPendingIntent(R.id.widget_subject,pi);
        rv.setOnClickPendingIntent(R.id.widget_detail,pi);
        Intent att=new Intent(c,MainActivity.class);
        att.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP);
        att.putExtra("widgetTab",4);
        if(kind==STUDENTS&&!value.isEmpty())att.putExtra("widgetStudentClass",value);
        else if(kind==CLASS&&!value.isEmpty())att.putExtra("widgetStudentClass",value);
        PendingIntent attPi=PendingIntent.getActivity(c,4000+kind*100000+id,att,
            PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
        rv.setOnClickPendingIntent(R.id.widget_attendance_btn,attPi);
        Intent ref=new Intent(c,kind==SUP?SupervisorWidget.class:kind==TEACH?TeacherWidget.class
            :kind==STUDENTS?StudentsWidget.class:ClassWidget.class);
        ref.setAction(AppWidgetManager.ACTION_APPWIDGET_UPDATE);
        ref.putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS,new int[]{id});
        PendingIntent refPi=PendingIntent.getBroadcast(c,5000+kind*100000+id,ref,
            PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
        rv.setOnClickPendingIntent(R.id.widget_refresh_btn,refPi);
        return rv;
    }
}
