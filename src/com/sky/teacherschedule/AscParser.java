package com.sky.teacherschedule;
import java.util.*;
import java.util.regex.*;
/** فهم شبكة جداول aSc Timetables من كلمات بإحداثيات (OCR أو نص PDF). Pure Java. */
public class AscParser {
    public static class Word{
        public String text; public float x,y,w,h;
        public Word(String t,float x,float y,float w,float h){text=t;this.x=x;this.y=y;this.w=w;this.h=h;}
        public float cx(){return x+w/2;} public float cy(){return y+h/2;}
    }
    public static class Result{
        public List<Store.Entry> entries=new ArrayList<>();
        public String headerClass="", headerTeacher="", headerSupervisor=""; public boolean teacherMode=false;
    }
    static final String[] DAY_EN={"sun","mon","tue","wed","thu"};
    static final Pattern CLASS_CODE=Pattern.compile("(?i)^(HC\\.)?(\\d{1,2})\\s*[-/]?\\s*([A-Za-z])$");
    static final Pattern TIME_RANGE=Pattern.compile("(\\d{1,2})[:.](\\d{2})\\s*[-–]\\s*(\\d{1,2})[:.](\\d{2})");
    // أسماء المواد تبقى بالإنجليزية كما في جدول aSc، مع توحيد الاختصارات فقط (Subjects)
    static String mapSubject(String raw){ return Subjects.canonicalImported(raw); }
    static String norm(String s){
        return s.toLowerCase(Locale.US).replaceAll("[^a-z0-9 .\\-]"," ").replaceAll("\\s+"," ").trim();
    }
    static int mins(int h,int m){ if(h>=1&&h<=5) h+=12; return h*60+m; }

    public static Result parse(List<Word> words){
        Result r=new Result();
        if(words==null||words.isEmpty()) return r;
        List<Word> ws=new ArrayList<>(words);
        ws.sort((a,b)-> a.y!=b.y? Float.compare(a.y,b.y):Float.compare(a.x,b.x));
        float pageW=0,pageH=0;
        for(Word w:ws){pageW=Math.max(pageW,w.x+w.w);pageH=Math.max(pageH,w.y+w.h);}

        // الترويسة: فصل مثل 11A أو HC.11A. الاسم بعد Teacher: في جدول الفصل هو مشرف الفصل (Grade Level Teacher) لا صاحب الجدول
        for(int i=0;i<ws.size();i++){
            Word w=ws.get(i);
            Matcher cm=CLASS_CODE.matcher(w.text.trim());
            if(cm.matches()&&w.y<pageH*0.22&&r.headerClass.isEmpty())
                r.headerClass=cm.group(2)+cm.group(3).toUpperCase(Locale.US);
            if(w.text.equalsIgnoreCase("Teacher")||w.text.equalsIgnoreCase("Teacher:")){
                StringBuilder name=new StringBuilder();
                for(int j=i+1;j<ws.size()&&j<i+5;j++){
                    Word n=ws.get(j);
                    if(Math.abs(n.cy()-w.cy())>Math.max(w.h,n.h)) break;
                    String t=n.text.replace(":","").trim();
                    if(t.isEmpty()) continue;
                    if(t.matches("(?i)HC\\..*")) break;
                    if(name.length()>0) name.append(' ');
                    name.append(t);
                    if(name.toString().split(" ").length>=3) break;
                }
                if(name.length()>2) r.headerTeacher=name.toString();
            }
        }

        // صفوف الأيام: كلمة Sun..Thu في أقصى اليسار (أو أي مكان إن لم توجد)
        float[] dayY=new float[5]; Arrays.fill(dayY,-1);
        for(Word w:ws){
            String t=norm(w.text);
            for(int d=0;d<5;d++)
                if(t.equals(DAY_EN[d])||t.startsWith(DAY_EN[d]+" ")||t.equals(DAY_EN[d]+"day"))
                    if(dayY[d]<0||w.x<pageW*0.2) dayY[d]=w.cy();
        }
        int daysFound=0; for(float y:dayY) if(y>=0) daysFound++;
        if(daysFound<3) return r; // ليست شبكة aSc

        // أعمدة الحصص 1st..7th من الترويسة
        float[] colX=new float[8]; Arrays.fill(colX,-1);
        String[] labels={"1st","2nd","3rd","4th","5th","6th","7th","8th"};
        for(Word w:ws){
            String t=norm(w.text).replace(" ","");
            // أخطاء OCR: lst, 1si, 2nd...
            t=t.replace("lst","1st").replace("ist","1st").replace("1si","1st");
            for(int c=0;c<8;c++) if(t.equals(labels[c])&&colX[c]<0) colX[c]=w.cx();
        }
        int colsFound=0; for(int c=0;c<7;c++) if(colX[c]>=0) colsFound++;
        if(colsFound<5) return r;
        // استكمال أعمدة ناقصة بالاستيفاء
        float step=0; int cnt=0;
        for(int c=1;c<7;c++) if(colX[c]>=0&&colX[c-1]>=0){step+=colX[c]-colX[c-1];cnt++;}
        if(cnt>0) step/=cnt; else step=pageW/10;
        for(int c=0;c<7;c++) if(colX[c]<0){
            float base=-1; int bc=-1;
            for(int k=0;k<7;k++) if(colX[k]>=0){base=colX[k];bc=k;break;}
            colX[c]=base+(c-bc)*step;
        }

        // أوقات الترويسة تحت كل عمود (أقرب مدى زمني تحت التسمية)
        int[][] headerTimes=new int[8][];
        List<Word> timeWords=new ArrayList<>();
        for(Word w:ws) if(TIME_RANGE.matcher(w.text).find()||w.text.matches("\\d{1,2}[:.]\\d{2}")) timeWords.add(w);
        // مديات مكتوبة كثلاث كلمات: 6:30 - 7:15 -> ندمج كلمات متجاورة أفقيًا بنفس السطر
        List<Object[]> ranges=new ArrayList<>(); // {cx,cy,start,end}
        for(int i=0;i<ws.size();i++){
            Word w=ws.get(i);
            Matcher m=TIME_RANGE.matcher(w.text);
            if(m.find()){ranges.add(new Object[]{w.cx(),w.cy(),
                mins(Integer.parseInt(m.group(1)),Integer.parseInt(m.group(2))),
                mins(Integer.parseInt(m.group(3)),Integer.parseInt(m.group(4)))});continue;}
            if(w.text.matches("\\d{1,2}[:.]\\d{2}")&&i+2<ws.size()){
                Word dash=ws.get(i+1),w2=ws.get(i+2);
                if(dash.text.contains("-")&&w2.text.matches("\\d{1,2}[:.]\\d{2}")
                   &&Math.abs(dash.cy()-w.cy())<w.h&&Math.abs(w2.cy()-w.cy())<w.h){
                    String[] a=w.text.split("[:.]"),b=w2.text.split("[:.]");
                    ranges.add(new Object[]{(w.cx()+w2.cx())/2,w.cy(),
                        mins(Integer.parseInt(a[0]),Integer.parseInt(a[1])),
                        mins(Integer.parseInt(b[0]),Integer.parseInt(b[1]))});
                }
            }
        }
        float headerBottom=0;
        for(Word w:ws){String t=norm(w.text).replace(" ","");
            for(String l:labels) if(t.equals(l)) headerBottom=Math.max(headerBottom,w.y+w.h);}
        for(int c=0;c<8;c++){
            float bestD=1e9f;
            for(Object[] rg:ranges){
                float cx=(Float)rg[0],cy=(Float)rg[1];
                if(cy<headerBottom) continue;
                if(cy>dayY[0]&&dayY[0]>0) continue; // أوقات الترويسة فوق أول يوم
                float d=Math.abs(cx-colX[c]);
                if(d<bestD&&d<step*0.8){bestD=d;headerTimes[c]=new int[]{(Integer)rg[2],(Integer)rg[3]};}
            }
        }
        int[][] fallback={{390,435},{435,480},{480,525},{525,570},{600,645},{645,690},{690,735},{735,780}};
        for(int c=0;c<7;c++) if(headerTimes[c]==null||headerTimes[c][0]==headerTimes[c][1]) headerTimes[c]=fallback[c];
        if(headerTimes[7]!=null&&headerTimes[7][0]==headerTimes[7][1]) headerTimes[7]=null;

        // حدود الصفوف: منتصف المسافة بين مراكز الأيام
        float[] rowTop=new float[5],rowBot=new float[5];
        for(int d=0;d<5;d++){
            if(dayY[d]<0) continue;
            float prev=d>0&&dayY[d-1]>=0?dayY[d-1]:dayY[d]-(pageH*0.16f);
            float next=d<4&&dayY[d+1]>=0?dayY[d+1]:dayY[d]+(pageH*0.16f);
            rowTop[d]=(prev+dayY[d])/2; if(d==0) rowTop[d]=Math.max(headerBottom,dayY[d]-(pageH*0.10f));
            rowBot[d]=(dayY[d]+next)/2; if(d==4) rowBot[d]=pageH;
        }

        // أوقات داخلية لكل يوم (Tue/Wed): مديات داخل نطاق الصف مرتبة بالأعمدة
        int[][][] dayTimes=new int[5][8][];
        for(int d=0;d<5;d++){
            if(dayY[d]<0) continue;
            List<Object[]> inRow=new ArrayList<>();
            for(Object[] rg:ranges){
                float cx=(Float)rg[0],cy=(Float)rg[1];
                if(cy>=rowTop[d]&&cy<rowBot[d]&&cx>colX[0]-step) inRow.add(rg);
            }
            // ربط كل مدى بأقرب عمود
            for(Object[] rg:inRow){
                float cx=(Float)rg[0]; int best=-1; float bd=1e9f;
                for(int c=0;c<8;c++){if(colX[c]<0)continue;float dd=Math.abs(cx-colX[c]);if(dd<bd){bd=dd;best=c;}}
                if(best>=0&&bd<step*0.75){
                    int s=(Integer)rg[2],e=(Integer)rg[3];
                    if(e>s&&dayTimes[d][best]==null) dayTimes[d][best]=new int[]{s,e};
                }
            }
            int found=0; for(int c=0;c<8;c++) if(dayTimes[d][c]!=null) found++;
            if(found<4) Arrays.fill(dayTimes[d],null); // ليست أوقات يوم خاصة
        }

        // تجميع كلمات الخلايا
        // حدود الأعمدة: منتصفات، مع إقصاء Assembly يسارًا وBreak بين 4th و5th و8th يمينًا
        float[] colL=new float[8],colR=new float[8];
        for(int c=0;c<8;c++){
            if(colX[c]<0){colL[c]=1e9f;colR[c]=1e9f;continue;}
            colL[c]=c==0?colX[0]-step*0.55f:(colX[c-1]+colX[c])/2;
            colR[c]=c==7?colX[7]+step*0.55f:(colX[c]+colX[c+1])/2;
        }
        // عمود Break يقع بين 4th و5th بمسافة أكبر؛ حدّا 4 و5 عند المنتصف يفيان
        Map<String,List<Word>> cells=new HashMap<>();
        for(Word w:ws){
            String t=w.text.trim();
            if(t.isEmpty()) continue;
            if(TIME_RANGE.matcher(t).find()||t.matches("\\d{1,2}[:.]\\d{2}")||t.equals("-")) continue;
            String nt=norm(t);
            boolean isDay=false; for(String dn:DAY_EN) if(nt.equals(dn)) isDay=true;
            if(isDay) continue;
            if(nt.matches("(1st|2nd|3rd|4th|5th|6th|7th|8th|morning|assembly|break|time|am|pm)")) continue;
            int day=-1;
            for(int d=0;d<5;d++) if(dayY[d]>=0&&w.cy()>=rowTop[d]&&w.cy()<rowBot[d]) day=d;
            if(day<0) continue;
            int col=-1;
            for(int c=0;c<8;c++) if(w.cx()>=colL[c]&&w.cx()<colR[c]) col=c;
            if(col<0) continue;
            cells.computeIfAbsent(day+":"+col,k->new ArrayList<>()).add(w);
        }

        long base=System.currentTimeMillis();
        // تحديد وضع المعلم: خلايا كثيرة تحوي رمز فصل ولا فصل ثابت بالترويسة
        int classCells=0;
        for(List<Word> cell:cells.values())
            for(Word w:cell) if(CLASS_CODE.matcher(w.text.trim()).matches()) classCells++;
        r.teacherMode=r.headerClass.isEmpty()&&classCells>=3;
        if(!r.teacherMode){ r.headerSupervisor=r.headerTeacher; }

        List<String> keys=new ArrayList<>(cells.keySet());
        Collections.sort(keys);
        for(String key:keys){
            String[] p=key.split(":"); int day=Integer.parseInt(p[0]),col=Integer.parseInt(p[1]);
            List<Word> cell=cells.get(key);
            cell.sort((a,b)-> Math.abs(a.cy()-b.cy())>Math.max(a.h,b.h)*0.6
                ? Float.compare(a.cy(),b.cy()) : Float.compare(a.x,b.x));
            StringBuilder sb=new StringBuilder(); String cellClass="";
            for(Word w:cell){
                Matcher cm=CLASS_CODE.matcher(w.text.trim());
                if(cm.matches()&&r.teacherMode){
                    cellClass=cm.group(2)+cm.group(3).toUpperCase(Locale.US); continue;
                }
                if(sb.length()>0) sb.append(' ');
                sb.append(w.text.trim());
            }
            String raw=sb.toString().replaceAll("\\s+"," ").trim();
            if(raw.length()<2) continue;
            String low=norm(raw);
            if(low.contains("morning assembly")||low.equals("break")||low.contains("break time")) continue;
            Store.Entry e=new Store.Entry();
            e.id=base+r.entries.size()*7+1;
            e.day=day;
            int[] tm=dayTimes[day][col]!=null?dayTimes[day][col]:headerTimes[col];
            if(tm==null) continue;
            e.start=tm[0]; e.end=tm[1];
            e.subject=mapSubject(raw);
            e.classes=r.teacherMode?(cellClass.isEmpty()?"غير محدد":cellClass)
                                   :(r.headerClass.isEmpty()?"غير محدد":r.headerClass);
            if(r.teacherMode){
                e.teacher=r.headerTeacher.isEmpty()?"معلم غير محدد":r.headerTeacher;
                e.source="teacher";
            }else{
                // جدول فصل: يذهب لجداول الطلاب فقط، واسم الترويسة مشرف الفصل لا معلم الحصص
                e.teacher="";
                e.supervisor=r.headerTeacher;
                e.source="class";
            }
            e.notes="مستورد من جدول aSc";
            r.entries.add(e);
        }
        Collections.sort(r.entries,(x,y)->x.day!=y.day?x.day-y.day:x.start-y.start);
        return r;
    }
}
