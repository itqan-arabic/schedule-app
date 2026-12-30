package com.sky.teacherschedule;
import java.util.*;
import java.util.regex.*;
/** تحليل نص OCR لاستخراج حصص الجدول. Pure Java ليُختبر على المضيف. */
public class ScanParser {
    static final String[] SUBJECTS={
        "اللغة العربية","لغة عربية","العربية","الرياضيات","رياضيات","العلوم","علوم",
        "اللغة الإنجليزية","اللغة الانجليزية","إنجليزي","انجليزي","English","الدراسات الاجتماعية",
        "الاجتماعيات","التاريخ","الجغرافيا","التربية الإسلامية","الدراسات الإسلامية","إسلامية",
        "القرآن الكريم","القرآن","قرآن","التجويد","الفقه","التوحيد","الحديث","التفسير",
        "الفيزياء","الكيمياء","الأحياء","الاحياء","الحاسب الآلي","الحاسب","حاسب","التربية الفنية",
        "الفنية","التربية البدنية","البدنية","المهارات الحياتية","المهارات الرقمية","التفكير الناقد",
        "لغتي","النحو","الأدب","البلاغة","الإملاء","القراءة","الكتابه","الكتابة",
        // أسماء إنجليزية كما تظهر في الجداول المطبوعة (تبقى إنجليزية)
        "Mathematics","Math","English","Arabic","Science","Physics","Chemistry","Biology",
        "History","Geography","Social Studies","Islamic Studies","Quran","Computer Science",
        "Physical Education","French","Literature","Grammar","Vocabulary","Writing",
        "SAT Math","SAT English","Pre-Calculus","Economics","Business","Art"};
    static final String[][] DAY_ALIASES={
        {"الأحد","الاحد","أحد","Sunday","Sun"},
        {"الاثنين","الإثنين","الاثنين","اثنين","Monday","Mon"},
        {"الثلاثاء","ثلاثاء","Tuesday","Tue"},
        {"الأربعاء","الاربعاء","أربعاء","Wednesday","Wed"},
        {"الخميس","خميس","Thursday","Thu"}};
    static final Pattern TIME=Pattern.compile("(?<!\\d)(\\d{1,2})\\s*[:.٫]\\s*(\\d{2})(?!\\d)\\s*(ص|م|AM|PM|am|pm)?");
    static final Pattern CLASS_PAT=Pattern.compile("\\d{1,2}\\s*/\\s*\\d{1,2}");

    public static String normalize(String s){
        StringBuilder b=new StringBuilder();
        for(char c:s.toCharArray()){
            if(c>='٠'&&c<='٩') b.append((char)('0'+c-'٠'));
            else if(c>='۰'&&c<='۹') b.append((char)('0'+c-'۰'));
            else b.append(c);
        }
        String str=b.toString().replace('ـ',' ')
            .replaceAll("[\\u200e\\u200f\\u202a-\\u202e]","")
            // الشرطة المائلة في الفصول تُقرأ غالبًا [] أو |
            .replaceAll("(?<![:\\d])(\\d)\\s*[\\[\\]|\\\\]\\s*\\[?\\]?\\s*(\\d)(?![:\\d])","$1/$2")
            .replaceAll("[|_\\[\\]{}]"," ");
        // Tesseract بالعربية يُخرج النص بترتيب بصري معكوس؛ نعكس المقاطع العربية
        Matcher m=Pattern.compile("[\\u0600-\\u06FF]+(?: +[\\u0600-\\u06FF]+)*").matcher(str);
        StringBuffer sb=new StringBuffer();
        while(m.find()){
            String rev=new StringBuilder(m.group()).reverse().toString();
            m.appendReplacement(sb,Matcher.quoteReplacement(rev));
        }
        m.appendTail(sb);
        return sb.toString();
    }
    static String squash(String s){
        return s.replaceAll("[أإآ]","ا").replace('ة','ه').replace('ى','ي');
    }
    static int lev(String a,String b){
        int[][] d=new int[a.length()+1][b.length()+1];
        for(int i=0;i<=a.length();i++)d[i][0]=i;
        for(int j=0;j<=b.length();j++)d[0][j]=j;
        for(int i=1;i<=a.length();i++)for(int j=1;j<=b.length();j++)
            d[i][j]=Math.min(Math.min(d[i-1][j]+1,d[i][j-1]+1),d[i-1][j-1]+(a.charAt(i-1)==b.charAt(j-1)?0:1));
        return d[a.length()][b.length()];
    }
    static int dayOf(String line){
        for(int d=0;d<DAY_ALIASES.length;d++)
            for(String a:DAY_ALIASES[d]) if(line.contains(a)) return d;
        // مطابقة تقريبية لأخطاء القراءة في أسماء الأيام
        String[] days={"الاحد","الاثنين","الثلاثاء","الاربعاء","الخميس"};
        for(String w:line.split("[^\\u0600-\\u06FF]+")){
            if(w.length()<4) continue;
            String sw=squash(w);
            for(int d=0;d<days.length;d++)
                if(Math.abs(sw.length()-days[d].length())<=2&&lev(sw,days[d])<=(sw.length()>=6?3:2)) return d;
        }
        return -1;
    }
    static int toMinutes(Matcher m){
        int h=Integer.parseInt(m.group(1)), min=Integer.parseInt(m.group(2));
        String ap=m.group(3);
        if(ap!=null){
            if(ap.equals("م")||ap.equalsIgnoreCase("PM")){ if(h<12) h+=12; }
            else if(h==12) h=0;
        } else if(h>=1&&h<=6) h+=12; // حصص بعد الظهر غالبًا 1-6
        if(h>23||min>59) return -1;
        return h*60+min;
    }
    public static List<Store.Entry> parse(String raw){
        List<Store.Entry> out=new ArrayList<>();
        if(raw==null) return out;
        String text=normalize(raw);
        int curDay=0; boolean daySeen=false;
        long base=System.currentTimeMillis();
        for(String lineRaw:text.split("\\n")){
            String line=lineRaw.trim();
            if(line.length()<3) continue;
            int d=dayOf(line);
            if(d>=0){curDay=d;daySeen=true;}
            Matcher tm=TIME.matcher(line);
            List<Integer> times=new ArrayList<>();
            while(tm.find()){int v=toMinutes(tm); if(v>=0) times.add(v);}
            if(times.isEmpty()) continue;
            // مادة
            String subject="";
            String lowLine=line.toLowerCase(Locale.US);
            for(String s:SUBJECTS)
                if((line.contains(s)||lowLine.contains(s.toLowerCase(Locale.US)))&&s.length()>subject.length()) subject=s;
            if(subject.isEmpty()){ // مادة مكتشفة بدقة تُحوّل للإنجليزية عند الحفظ، فلا نستبدلها
                String[][] keys={{"نجليز","English"},{"اجتماع","Social Studies"},
                    {"رآن","Quran"},{"رياض","Mathematics"},{"عربي","Arabic"},
                    {"سلامي","Islamic Studies"},{"حاسب","Computer Science"},{"فيزيا","Physics"},
                    {"كيميا","Chemistry"},{"احيا","Biology"},{"جغراف","Geography"}};
                for(String[] k:keys) if(line.contains(k[0])){subject=k[1];break;}
            }
            // فصول
            List<String> classes=new ArrayList<>();
            Matcher cm=CLASS_PAT.matcher(line);
            while(cm.find()) classes.add(cm.group().replaceAll("\\s",""));
            // اسم المعلم: ما يتبقى بعد حذف الأوقات والمادة واليوم والفصول والعناوين
            String rest=TIME.matcher(line).replaceAll(" ");
            rest=CLASS_PAT.matcher(rest).replaceAll(" ");
            if(!subject.isEmpty()) rest=rest.replace(subject," ");
            for(String[] aliases:DAY_ALIASES) for(String a:aliases) rest=rest.replace(a," ");
            rest=rest.replaceAll("(?i)(المعلم|الأستاذ|الاستاذ|أستاذ|استاذ|المادة|الفصل|الفصول|اليوم|الحصة|من|إلى|الى|حتى|teacher|subject|class|period)"," ");
            rest=rest.replaceAll("[^\\u0600-\\u06FFa-zA-Z ]"," ").replaceAll("\\s+"," ").trim();
            // تجاهل سطور العناوين
            if(subject.isEmpty()&&rest.length()<3) continue;
            if(rest.matches(".*(جدول|حصص|مدرسة|الفصل الدراسي).*")&&subject.isEmpty()) continue;
            Store.Entry e=new Store.Entry();
            e.id=base+out.size()*7+1;
            e.day=curDay;
            e.start=times.get(0);
            e.end=times.size()>1?times.get(1):times.get(0)+45;
            if(times.size()>1&&e.end<e.start){int tmp=e.start;e.start=e.end;e.end=tmp;}
            if(e.end<=e.start) e.end=e.start+45;
            e.subject=subject.isEmpty()?"Unspecified Subject":Subjects.display(subject);
            e.teacher=rest.isEmpty()?"معلم غير محدد":rest;
            e.classes=classes.isEmpty()?"غير محدد":String.join("، ",classes);
            e.notes="أُدخلت بالمسح الضوئي";
            out.add(e);
        }
        Collections.sort(out,(x,y)->x.day!=y.day?x.day-y.day:x.start-y.start);
        return out;
    }
}
