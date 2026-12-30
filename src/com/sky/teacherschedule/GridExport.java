package com.sky.teacherschedule;
import android.graphics.*;
import java.util.*;
/** مخرجات جدول ملونة: لون متمايز ثابت لكل مادة ودليل ألوان المواد. */
public class GridExport {
    static final int[] PALETTE={
        0xFFFFD54F,0xFFFFA726,0xFFAED581,0xFF80CBC4,0xFF64B5F6,0xFFCE93D8,
        0xFFF48FB1,0xFFEF9A9A,0xFF90CAF9,0xFF81D4FA,0xFFFFCC80,0xFFC5E1A5,
        0xFFB39DDB,0xFFFFAB91,0xFF80DEEA,0xFFE6EE9C,0xFFBCAAA4,0xFFF8BBD0};
    public static int colorFor(String key){
        int h=0; for(char c:key.toCharArray()) h=h*31+c;
        return PALETTE[Math.abs(h)%PALETTE.length];
    }

    // لوحة مواد أنيقة: خلفية باستيل + لون مميز مشبع لكل مادة
    static final int[][] SUBJECT_PALETTE={
        {0xFFDBEAFE,0xFF2563EB},{0xFFD1FAE5,0xFF059669},{0xFFFFEDD5,0xFFEA580C},
        {0xFFFCE7F3,0xFFDB2777},{0xFFEDE9FE,0xFF7C3AED},{0xFFFEF3C7,0xFFD97706},
        {0xFFCCFBF1,0xFF0D9488},{0xFFFEE2E2,0xFFDC2626},{0xFFE0E7FF,0xFF4F46E5},
        {0xFFECFCCB,0xFF65A30D},{0xFFCFFAFE,0xFF0891B2},{0xFFF5D0FE,0xFFC026D3},
        {0xFFFFE4E6,0xFFE11D48},{0xFFD9F99D,0xFF4D7C0F},{0xFFBFDBFE,0xFF1D4ED8},
        {0xFFFDE68A,0xFFB45309}};
    static String normSubject(String s){
        if(s==null)return "";
        return s.toLowerCase(Locale.US).replaceAll("[^\\p{L}\\p{N}]+"," ").trim();
    }
    static int subjectIndex(String subject){
        String n=normSubject(subject);
        String[][] keys={
            {"math","calculus","رياضيات","حساب","تفاضل"},
            {"english","vocabulary","grammar","writing","انجليزي","إنجليزي","لغة انجليزية","مفردات","قواعد","كتابة"},
            {"arabic","عربي","لغة عربية","نحو"},{"science","علوم"},
            {"physics","فيزياء"},{"chemistry","كيمياء"},{"biology","أحياء","احياء"},
            {"history","تاريخ"},{"geography","جغرافيا"},
            {"social","economics","business","اجتماعيات","دراسات","اقتصاد","أعمال"},
            {"islamic","quran","إسلامية","اسلامية","قرآن","قران","دين"},
            {"computer","حاسب","حاسوب","تقنية"},{"art","فنية","رسم"},
            {"physical","sport","رياضة","بدنية"},{"french","فرنسي"},
            {"literature","أدب","ادب","بلاغة"}};
        for(int i=0;i<keys.length;i++)for(String k:keys[i])if(n.contains(k))return i;
        int h=0;for(char c:n.toCharArray())h=h*31+c;
        return Math.abs(h)%SUBJECT_PALETTE.length;
    }
    public static int subjectColor(String subject){return SUBJECT_PALETTE[subjectIndex(subject)][0];}
    public static int subjectAccent(String subject){return SUBJECT_PALETTE[subjectIndex(subject)][1];}
    static List<Store.Entry> dayEntries(List<Store.Entry> list,int day){
        List<Store.Entry> out=new ArrayList<>();
        for(Store.Entry e:list) if(e.day==day) out.add(e);
        Collections.sort(out,(a,b)->a.start-b.start);
        return out;
    }
    static int typicalDuration(List<Store.Entry> list,int[] days){
        Map<Integer,Integer> freq=new HashMap<>(); int best=45,bestF=-1;
        for(Store.Entry e:list) for(int d:days) if(e.day==d){
            int dur=e.end-e.start; if(dur<=0||dur>90) continue;
            int f=freq.getOrDefault(dur,0)+1; freq.put(dur,f);
            if(f>bestF){bestF=f;best=dur;}
        }
        return best;
    }
    static int[] typicalTime(List<Store.Entry> list,int[] days,int idx){
        Map<String,Integer> freq=new HashMap<>(); int[] best=null; int bestF=-1;
        for(int d:days){
            List<Store.Entry> de=dayEntries(list,d);
            if(idx<de.size()){
                String k=de.get(idx).start+"-"+de.get(idx).end;
                int f=freq.getOrDefault(k,0)+1; freq.put(k,f);
                if(f>bestF){bestF=f;best=new int[]{de.get(idx).start,de.get(idx).end};}
            }
        }
        return best;
    }
    static String t12(int m){
        int h=m/60,mm=m%60; int h12=h%12; if(h12==0)h12=12;
        return h12+":"+String.format(Locale.US,"%02d",mm);
    }
    /** خانات زمنية حقيقية من أوقات الحصص الفعلية لأيام مجموعة واحدة:
        تجميع بدايات متقاربة (≤15 دقيقة) واختيار البداية/النهاية الأكثر تكرارًا لكل خانة */
    static List<int[]> timeSlots(List<Store.Entry> ref,int[] days){
        List<Store.Entry> es=new ArrayList<>();
        for(Store.Entry e:ref)for(int d:days)if(e.day==d&&e.end>e.start)es.add(e);
        Collections.sort(es,(a,b)->a.start-b.start);
        List<List<Store.Entry>> clusters=new ArrayList<>();
        for(Store.Entry e:es){
            if(!clusters.isEmpty()){
                List<Store.Entry> last=clusters.get(clusters.size()-1);
                int modal=modalVal(last,true);
                if(Math.abs(e.start-modal)<=15){last.add(e);continue;}
            }
            List<Store.Entry> c=new ArrayList<>();c.add(e);clusters.add(c);
        }
        List<int[]> out=new ArrayList<>();
        for(List<Store.Entry> c:clusters)out.add(new int[]{modalVal(c,true),modalVal(c,false)});
        Collections.sort(out,(a,b)->a[0]-b[0]);
        return out;
    }
    static int modalVal(List<Store.Entry> es,boolean start){
        Map<Integer,Integer> freq=new HashMap<>();int best=es.get(0).start,bestF=-1;
        for(Store.Entry e:es){int v=start?e.start:e.end;
            int f=freq.getOrDefault(v,0)+1;freq.put(v,f);
            if(f>bestF){bestF=f;best=v;}}
        return best;
    }
    /** خانة حصة حسب وقت بدايتها الفعلي (أقرب خانة)، أو ‎-1 */
    static int slotIndex(List<int[]> slots,int start){
        int best=-1,bestDiff=Integer.MAX_VALUE;
        for(int i=0;i<slots.size();i++){
            int diff=Math.abs(slots.get(i)[0]-start);
            if(diff<bestDiff){bestDiff=diff;best=i;}
        }
        return bestDiff<=25?best:-1; // أقرب خانة: لا تختفي حصة لاختلاف بسيط في بدايتها
    }
    static String ordinal(int i){
        String[] o={"1st","2nd","3rd","4th","5th","6th","7th","8th","9th","10th","11th","12th"};
        return i<o.length?o[i]:(i+1)+"th";
    }
    public static void draw(Canvas cv,int W,int H,List<Store.Entry> list,String title){
        draw(cv,W,H,list,title,null,null);
    }
    public static void draw(Canvas cv,int W,int H,List<Store.Entry> list,String title,String subtitle){
        draw(cv,W,H,list,title,subtitle,null);
    }
    /** axisRef: كل حصص المدرسة لبناء محور الوقت (حتى تظهر الخانات الفارغة لمعلم/فصل بعينه) */
    public static void draw(Canvas cv,int W,int H,List<Store.Entry> list,String title,String subtitle,
                            List<Store.Entry> axisRef){
        List<Store.Entry> ref=(axisRef==null||axisRef.isEmpty())?list:axisRef;
        List<int[]> slotsA=timeSlots(ref,new int[]{0,1,4});
        List<int[]> slotsB=timeSlots(ref,new int[]{2,3});
        if(slotsA.isEmpty())slotsA=slotsB;
        if(slotsB.isEmpty())slotsB=slotsA;
        int periods=Math.max(1,Math.max(slotsA.size(),slotsB.size()));
        Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(Color.WHITE); cv.drawRect(0,0,W,H,p);
        float margin=W*0.018f;
        int durA=typicalDuration(list,new int[]{0,1,4});
        int durB=typicalDuration(list,new int[]{2,3});
        // العنوان
        p.setTextAlign(Paint.Align.CENTER);
        p.setColor(Color.rgb(60,60,60));
        p.setTypeface(Typeface.create(Typeface.DEFAULT,Typeface.BOLD));
        p.setTextSize(H*0.042f);
        drawFitted(cv,Lang.tr(title),W/2f,margin+H*0.040f,W-margin*2,p);
        p.setTypeface(Typeface.DEFAULT); p.setTextSize(H*0.020f); p.setColor(Color.rgb(110,125,140));
        String sub=subtitle!=null?Lang.tr(subtitle):((Lang.en?"School Timetable":"جدول المدرسة")+"  •  "+new java.text.SimpleDateFormat("yyyy/MM/dd",Locale.US).format(new java.util.Date()));
        drawFitted(cv,sub,W/2f,margin+H*0.068f,W-margin*2,p);
        // شريط التنبيه الأحمر
        float bannerY=margin+H*0.082f,bannerH=H*0.038f;
        p.setColor(Color.rgb(253,237,236));
        RectF banner=new RectF(W*0.14f,bannerY,W*0.86f,bannerY+bannerH);
        cv.drawRoundRect(banner,14,14,p);
        p.setStyle(Paint.Style.STROKE);p.setColor(Color.rgb(231,76,60));p.setStrokeWidth(2f);
        cv.drawRoundRect(banner,14,14,p);p.setStyle(Paint.Style.FILL);
        p.setColor(Color.rgb(192,57,43));p.setTextSize(H*0.023f);
        String bannerText=Lang.en
            ?"Columns are real lesson times ("+durA+" min Sun/Mon/Thu, "+durB+" min Tue/Wed *) - a dashed Free cell is an empty slot"
            :"الأعمدة بأوقات الحصص الحقيقية ("+durA+" دقيقة أحد/اثنين/خميس، "+durB+" ثلاثاء/أربعاء *) - الخلية المتقطعة «فارغة» خانة خالية";
        drawFitted(cv,bannerText,W/2f,bannerY+bannerH*0.70f,W*0.70f,p);

        // الأعمدة: Assembly ثم خانات الوقت الفعلية، وBreak بعد الحصة الرابعة إن وُجدت خامسة
        List<String> colsL=new ArrayList<>();List<Integer> colPeriodL=new ArrayList<>();
        colsL.add("Assembly");colPeriodL.add(-1);
        for(int i=0;i<periods;i++){
            if(i==4){colsL.add("Break");colPeriodL.add(-2);}
            colsL.add(ordinal(i));colPeriodL.add(i);
        }
        String[] cols=colsL.toArray(new String[0]);
        int[] colPeriod=new int[colPeriodL.size()];
        for(int i=0;i<colPeriod.length;i++)colPeriod[i]=colPeriodL.get(i);
        float dayW=W*0.105f;
        float gridX=margin+dayW;
        float colW=(W-margin-gridX)/cols.length;
        float top=bannerY+bannerH+H*0.035f;
        float headH=H*0.068f;
        float legendH=H*0.085f, footerH=H*0.075f;
        float rowH=(H-top-headH-legendH-footerH-margin)/5f;
        String[] dayEn={"Sunday","Monday","Tuesday *","Wednesday *","Thursday"};
        // رؤوس الأعمدة
        p.setTypeface(Typeface.create(Typeface.DEFAULT,Typeface.BOLD));
        for(int c=0;c<cols.length;c++){
            float x=gridX+c*colW;
            boolean dark=colPeriod[c]<0;
            p.setColor(dark?Color.rgb(44,62,80):Color.rgb(41,128,185));
            RectF rf=new RectF(x+2,top,x+colW-2,top+headH);
            cv.drawRoundRect(rf,8,8,p);
            p.setColor(Color.WHITE);p.setTextSize(Math.min(headH*0.38f,colW*0.24f));
            cv.drawText(cols[c],x+colW/2,top+headH*0.46f,p);
            int perH=colPeriod[c];
            List<int[]> headSlots=!slotsA.isEmpty()?slotsA:slotsB;
            String headTime="";
            if(perH>=0&&perH<headSlots.size())
                headTime=t12(headSlots.get(perH)[0])+"-"+t12(headSlots.get(perH)[1]);
            else if(perH==-1&&!headSlots.isEmpty())
                headTime=t12(headSlots.get(0)[0]-15)+"-"+t12(headSlots.get(0)[0]);
            else if(perH==-2&&headSlots.size()>4)
                headTime=t12(headSlots.get(3)[1])+"-"+t12(headSlots.get(4)[0]);
            if(!headTime.isEmpty()){
                p.setTypeface(Typeface.DEFAULT);
                p.setTextSize(Math.min(headH*0.30f,colW*0.19f));
                cv.drawText(headTime,x+colW/2,top+headH*0.84f,p);
                p.setTypeface(Typeface.create(Typeface.DEFAULT,Typeface.BOLD));
            }
        }
        // الصفوف
        for(int d=0;d<5;d++){
            float y=top+headH+d*rowH+4;
            float rh=rowH-8;
            boolean shortDay=(d==2||d==3);
            // خلية اليوم
            p.setColor(shortDay?Color.rgb(253,237,236):Color.rgb(234,242,248));
            RectF dr=new RectF(margin,y,margin+dayW-6,y+rh);
            cv.drawRoundRect(dr,12,12,p);
            if(shortDay){p.setStyle(Paint.Style.STROKE);p.setColor(Color.rgb(231,76,60));p.setStrokeWidth(2f);
                cv.drawRoundRect(dr,12,12,p);p.setStyle(Paint.Style.FILL);}
            p.setColor(shortDay?Color.rgb(192,57,43):Color.rgb(27,79,114));
            p.setTypeface(Typeface.create(Typeface.DEFAULT,Typeface.BOLD));
            p.setTextSize(Math.min(rh*0.24f,dayW*0.20f));
            cv.drawText(dayEn[d],margin+(dayW-6)/2,y+rh*0.42f,p);
            p.setTextSize(Math.min(rh*0.20f,dayW*0.17f));
            cv.drawText((shortDay?durB:durA)+" min",margin+(dayW-6)/2,y+rh*0.74f,p);
            List<Store.Entry> de=dayEntries(list,d);
            for(int c=0;c<cols.length;c++){
                float x=gridX+c*colW;
                RectF cell=new RectF(x+2,y,x+colW-2,y+rh);
                int per=colPeriod[c];
                if(per==-1||per==-2){ // Assembly / Break
                    p.setColor(per==-1?Color.rgb(238,238,238):Color.rgb(253,245,220));
                    cv.drawRoundRect(cell,10,10,p);
                    p.setColor(Color.rgb(80,80,80));
                    p.setTypeface(Typeface.create(Typeface.DEFAULT,Typeface.BOLD));
                    p.setTextSize(Math.min(rh*0.20f,colW*0.20f));
                    cv.drawText(per==-1?"Assembly":"Break",x+colW/2,y+rh*0.44f,p);
                    p.setTypeface(Typeface.DEFAULT);
                    p.setTextSize(Math.min(rh*0.18f,colW*0.18f));
                    p.setColor(Color.rgb(120,120,120));
                    String time="";
                    List<int[]> daySlots=shortDay?slotsB:slotsA;
                    if(per==-1){
                        if(!daySlots.isEmpty()) time=t12(daySlots.get(0)[0]-15)+"-"+t12(daySlots.get(0)[0]);
                    }else{
                        if(daySlots.size()>4) time=t12(daySlots.get(3)[1])+"-"+t12(daySlots.get(4)[0]);
                    }
                    if(!time.isEmpty()) cv.drawText(time,x+colW/2,y+rh*0.74f,p);
                    continue;
                }
                // مطابقة بالوقت الفعلي لا بترتيب حصص اليوم: غياب حصة لا يزحزح الباقي
                List<int[]> daySlots2=shortDay?slotsB:slotsA;
                List<Store.Entry> inSlot=new ArrayList<>();
                for(Store.Entry x2:de)if(slotIndex(daySlots2,x2.start)==per)inSlot.add(x2);
                Store.Entry e=inSlot.isEmpty()?null:inSlot.get(0);
                List<Store.Entry> extra=inSlot.size()>1
                    ?new ArrayList<>(inSlot.subList(1,inSlot.size())):new ArrayList<>();
                if(e==null){
                    // خانة فارغة ظاهرة: إطار متقطع + «فارغة» + وقت الخانة لهذا اليوم
                    p.setColor(Color.rgb(248,250,252));
                    cv.drawRoundRect(cell,10,10,p);
                    p.setStyle(Paint.Style.STROKE);p.setColor(Color.rgb(148,163,184));
                    p.setStrokeWidth(2f);
                    p.setPathEffect(new DashPathEffect(new float[]{8f,6f},0));
                    cv.drawRoundRect(cell,10,10,p);
                    p.setPathEffect(null);p.setStyle(Paint.Style.FILL);
                    p.setColor(Color.rgb(100,116,139));
                    p.setTypeface(Typeface.create(Typeface.DEFAULT,Typeface.BOLD));
                    p.setTextSize(Math.min(rh*0.20f,colW*0.20f));
                    cv.drawText(Lang.en?"— Free":"— فارغة",x+colW/2,y+rh*0.44f,p);
                    if(per<daySlots2.size()){
                        p.setTypeface(Typeface.DEFAULT);
                        p.setTextSize(Math.min(rh*0.17f,colW*0.17f));
                        cv.drawText(t12(daySlots2.get(per)[0])+"-"+t12(daySlots2.get(per)[1]),
                            x+colW/2,y+rh*0.74f,p);}
                    continue;
                }
                int bg=subjectColor(Subjects.display(e.subject));
                p.setColor(bg);
                cv.drawRoundRect(cell,14,14,p);
                p.setColor(subjectAccent(Subjects.display(e.subject)));
                cv.drawRoundRect(new RectF(cell.left,cell.top,cell.right,cell.top+rh*0.07f),14,14,p);
                cv.drawRect(cell.left,cell.top+rh*0.045f,cell.right,cell.top+rh*0.07f,p);
                p.setColor(Color.rgb(50,50,50));
                p.setTypeface(Typeface.create(Typeface.DEFAULT,Typeface.BOLD));
                p.setTextSize(Math.min(rh*0.34f,colW*0.30f));
                drawFitted(cv,e.classes,x+colW/2,y+rh*0.36f,colW-10,p);
                p.setTypeface(Typeface.DEFAULT);
                p.setTextSize(Math.min(rh*0.20f,colW*0.19f));
                String subj=Subjects.display(e.subject)+(extra.isEmpty()?"":" +"+extra.size());
                drawFitted(cv,subj,x+colW/2,y+rh*0.60f,colW-8,p);
                p.setTextSize(Math.min(rh*0.16f,colW*0.16f));
                p.setColor(Color.rgb(80,80,80));
                drawFitted(cv,e.teacher,x+colW/2,y+rh*0.76f,colW-8,p);
                // شريط الوقت
                String time=t12(e.start)+"-"+t12(e.end);
                p.setTextSize(Math.min(rh*0.17f,colW*0.18f));
                float tw=p.measureText(time)+16;
                p.setColor(Color.argb(200,255,255,255));
                RectF pill=new RectF(x+colW/2-tw/2,y+rh*0.80f,x+colW/2+tw/2,y+rh*0.97f);
                cv.drawRoundRect(pill,6,6,p);
                p.setColor(Color.rgb(27,79,114));
                p.setTypeface(Typeface.create(Typeface.DEFAULT,Typeface.BOLD));
                cv.drawText(time,x+colW/2,y+rh*0.94f,p);
            }
        }
        // دليل ألوان المواد
        float ly=top+headH+rowH*5+H*0.012f;
        LinkedHashSet<String> classes=new LinkedHashSet<>();
        for(Store.Entry e:list) if(e.subject!=null&&!e.subject.trim().isEmpty()) classes.add(Subjects.display(e.subject));
        List<String> cls=new ArrayList<>(classes);
        Collections.sort(cls);
        p.setTextAlign(Paint.Align.LEFT);
        p.setColor(Color.rgb(80,80,80));
        p.setTypeface(Typeface.create(Typeface.DEFAULT,Typeface.BOLD));
        p.setTextSize(H*0.024f);
        cv.drawText(Lang.en?"Subject Colors:":"ألوان المواد:",margin,ly+H*0.024f,p);
        float chipY=ly+H*0.034f,chipH=H*0.036f;
        float chipW=cls.isEmpty()?100:Math.max(W*0.085f,Math.min((W-margin*2)/Math.max(1,Math.min(cls.size(),8))-8,W*0.14f));
        p.setTextAlign(Paint.Align.CENTER);
        for(int i=0;i<cls.size();i++){
            float x=margin+i*(chipW+8);
            if(x+chipW>W-margin) break;
            p.setColor(subjectColor(cls.get(i)));
            RectF rf=new RectF(x,chipY,x+chipW,chipY+chipH);
            cv.drawRoundRect(rf,8,8,p);
            p.setColor(Color.rgb(50,50,50));
            p.setTextSize(Math.min(chipH*0.5f,chipW*0.28f));
            drawFitted(cv,cls.get(i),x+chipW/2,chipY+chipH*0.68f,chipW-6,p);
        }
        // سطرا الأوقات أسفل الجدول
        float fy=chipY+chipH+H*0.030f;
        p.setTextSize(H*0.021f);
        p.setColor(Color.rgb(192,57,43));
        drawFitted(cv,timesLine(ref,new int[]{2,3},"Tue / Wed"),W/2f,fy,W-margin*2,p);
        p.setColor(Color.rgb(27,79,114));
        drawFitted(cv,timesLine(ref,new int[]{0,1,4},"Sun / Mon / Thu"),W/2f,fy+H*0.030f,W-margin*2,p);
    }
    static String timesLine(List<Store.Entry> ref,int[] days,String label){
        StringBuilder sb=new StringBuilder(label+": ");
        List<int[]> slots=timeSlots(ref,days);
        for(int i=0;i<slots.size();i++){
            int[] tm=slots.get(i);
            if(i==4)sb.append("Break ").append(t12(slots.get(3)[1])).append("-").append(t12(tm[0])).append(" | ");
            sb.append(ordinal(i)).append(' ').append(t12(tm[0])).append('-').append(t12(tm[1]));
            if(i<slots.size()-1) sb.append(" | ");
        }
        return sb.toString();
    }
    static void drawFitted(Canvas cv,String s,float cx,float y,float maxW,Paint p){
        if(s==null) return;
        float ts=p.getTextSize();
        while(p.measureText(s)>maxW&&p.getTextSize()>8) p.setTextSize(p.getTextSize()-1);
        cv.drawText(s,cx,y,p);
        p.setTextSize(ts);
    }
}
