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
    public static void draw(Canvas cv,int W,int H,List<Store.Entry> list,String title){
        draw(cv,W,H,list,title,null);
    }
    public static void draw(Canvas cv,int W,int H,List<Store.Entry> list,String title,String subtitle){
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
            ?"Sunday / Monday / Thursday: "+durA+"-minute lessons  |  Tuesday / Wednesday *: "+durB+"-minute lessons - times differ and are written in each cell"
            :"الأحد / الاثنين / الخميس: حصص "+durA+" دقيقة  |  الثلاثاء / الأربعاء *: حصص "+durB+" دقيقة - الأوقات مختلفة ومكتوبة داخل كل خلية";
        drawFitted(cv,bannerText,W/2f,bannerY+bannerH*0.70f,W*0.70f,p);

        // الأعمدة: Assembly,1st,2nd,3rd,4th,Break,5th,6th,7th,8th
        String[] cols={"Assembly","1st","2nd","3rd","4th","Break","5th","6th","7th","8th"};
        int[] colPeriod={-1,0,1,2,3,-2,4,5,6,7};
        float dayW=W*0.105f;
        float gridX=margin+dayW;
        float colW=(W-margin-gridX)/cols.length;
        float top=bannerY+bannerH+H*0.035f;
        float headH=H*0.052f;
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
            p.setColor(Color.WHITE);p.setTextSize(Math.min(headH*0.44f,colW*0.24f));
            cv.drawText(cols[c],x+colW/2,top+headH*0.66f,p);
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
                    if(per==-1){
                        int[] first=typicalTime(list,new int[]{d},0);
                        if(first!=null) time=t12(first[0]-15)+"-"+t12(first[0]);
                    }else{
                        int[] fourth=typicalTime(list,new int[]{d},3);
                        int[] fifth=typicalTime(list,new int[]{d},4);
                        if(fourth!=null&&fifth!=null) time=t12(fourth[1])+"-"+t12(fifth[0]);
                    }
                    if(!time.isEmpty()) cv.drawText(time,x+colW/2,y+rh*0.74f,p);
                    continue;
                }
                Store.Entry e=per<de.size()?de.get(per):null;
                // مداخل إضافية بنفس البداية (أكثر من فصل/معلم)
                List<Store.Entry> extra=new ArrayList<>();
                if(e!=null) for(Store.Entry x2:de) if(x2!=e&&x2.start==e.start) extra.add(x2);
                if(e==null){
                    p.setColor(Color.rgb(245,245,245));
                    cv.drawRoundRect(cell,10,10,p);
                    p.setColor(Color.rgb(170,170,170));
                    p.setTypeface(Typeface.DEFAULT);
                    p.setTextSize(rh*0.22f);
                    cv.drawText("–",x+colW/2,y+rh*0.44f,p);
                    int[] tm=typicalTime(list,shortDay?new int[]{2,3}:new int[]{0,1,4},per);
                    if(tm!=null){p.setTextSize(Math.min(rh*0.17f,colW*0.17f));
                        cv.drawText(t12(tm[0])+"-"+t12(tm[1]),x+colW/2,y+rh*0.74f,p);}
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
        drawFitted(cv,timesLine(list,new int[]{2,3},"Tue / Wed"),W/2f,fy,W-margin*2,p);
        p.setColor(Color.rgb(27,79,114));
        drawFitted(cv,timesLine(list,new int[]{0,1,4},"Sun / Mon / Thu"),W/2f,fy+H*0.030f,W-margin*2,p);
    }
    static String timesLine(List<Store.Entry> list,int[] days,String label){
        StringBuilder sb=new StringBuilder(label+": ");
        String[] names={"1st","2nd","3rd","4th","5th","6th","7th","8th"};
        for(int i=0;i<8;i++){
            int[] tm=typicalTime(list,days,i);
            if(tm==null) continue;
            if(i==4){
                int[] fourth=typicalTime(list,days,3);
                if(fourth!=null) sb.append("Break ").append(t12(fourth[1])).append("-").append(t12(tm[0])).append(" | ");
            }
            sb.append(names[i]).append(' ').append(t12(tm[0])).append('-').append(t12(tm[1]));
            if(i<7) sb.append(" | ");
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
