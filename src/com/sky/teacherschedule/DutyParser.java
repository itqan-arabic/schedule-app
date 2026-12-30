package com.sky.teacherschedule;
import java.util.*;
import java.util.regex.*;
/** استخراج جدول إشراف البوابة (اسم المعلم + التاريخ + اليوم) من كلمات OCR/PDF. Pure Java. */
public class DutyParser {
    static final Pattern DATE=Pattern.compile("(\\d{1,2})\\s*[-/]\\s*(\\d{1,2})\\s*[-/]\\s*(20\\d{2})");
    static final String[] DAYS_EN={"Sunday","Monday","Tuesday","Wednesday","Thursday","Friday","Saturday"};
    static class Raw{Store.Duty duty;String rawDate,ocrDay;float y,nameX,h;}
    public static List<Store.Duty> parse(List<AscParser.Word> words){
        List<Store.Duty> out=new ArrayList<>();
        if(words==null||words.isEmpty()) return out;
        List<AscParser.Word> ws=new ArrayList<>(words);
        ws.sort((a,b)-> Math.abs(a.cy()-b.cy())>Math.max(a.h,b.h)*0.6
            ? Float.compare(a.cy(),b.cy()) : Float.compare(a.x,b.x));
        List<List<AscParser.Word>> lines=new ArrayList<>();
        for(AscParser.Word w:ws){
            List<AscParser.Word> line=null;
            for(List<AscParser.Word> l:lines)
                if(Math.abs(l.get(0).cy()-w.cy())<=Math.max(l.get(0).h,w.h)*0.7){line=l;break;}
            if(line==null){line=new ArrayList<>();lines.add(line);}
            line.add(w);
        }
        lines.sort((a,b)->Float.compare(a.get(0).cy(),b.get(0).cy()));
        long base=System.currentTimeMillis();
        List<Raw> raws=new ArrayList<>();
        Raw last=null;
        for(List<AscParser.Word> line:lines){
            line.sort((a,b)->Float.compare(a.x,b.x));
            StringBuilder sb=new StringBuilder();
            for(AscParser.Word w:line){if(sb.length()>0)sb.append(' ');sb.append(w.text);}
            String text=normalizeDashes(sb.toString())
                // تاريخ PDF مقسم لأرقام منفصلة وشرطته «؟»: 2 7 ? 01 - 202 7
                .replaceAll("(?<=[0-9])\\s*\\?\\s*(?=[0-9])","-")
                .replaceAll("(?<=[0-9])\\s+(?=[0-9])","");
            text=normalizeDateDigits(text);
            Matcher m=DATE.matcher(text);
            float lineY=line.get(0).cy(), lineH=Math.max(1,line.get(0).h);
            if(!m.find()){
                // سطر تكملة اسم ملفوف (مثل Abdulrahman تحت Mohammedhussien):
                // كلمات أبجدية قليلة تبدأ قرب عمود الاسم وتلي صفًا مؤرخًا مباشرة
                String cont=cleanName(text);
                if(last!=null&&cont.length()>=3&&cont.split(" ").length<=3
                    &&cont.matches("[A-Za-z\\u0600-\\u06FF][A-Za-z\\u0600-\\u06FF /.'-]*")
                    &&Math.abs(line.get(0).x-last.nameX)<=Math.max(60,last.h*6)
                    &&lineY-last.y>0&&lineY-last.y<=Math.max(last.h,lineH)*2.6
                    &&!cont.matches("(?i).*(note|morning|teachers?|signature|schedule|school|gate|duty|date|day).*")
                    &&!last.duty.teacher.toLowerCase(Locale.US).contains(cont.toLowerCase(Locale.US))){
                    last.duty.teacher=(last.duty.teacher+" "+cont).trim();
                }
                continue;
            }
            int d=Integer.parseInt(m.group(1)),mo=Integer.parseInt(m.group(2)),y=Integer.parseInt(m.group(3));
            if(d<1||d>31||mo<1||mo>12) continue;
            String before=cleanName(text.substring(0,m.start()));
            if(before.length()<3||before.matches("(?i).*(date|teachers? name|signature|schedule|school).*")) continue;
            Raw r=new Raw();
            r.rawDate=String.format(Locale.US,"%02d%02d%04d",d,mo,y);
            r.ocrDay=fuzzyDay(text.substring(m.end()));
            if(r.ocrDay.isEmpty()) r.ocrDay=fuzzyDay(text);
            r.y=lineY; r.h=lineH;
            // موضع بداية الاسم: أول كلمة أبجدية في السطر
            r.nameX=line.get(0).x;
            for(AscParser.Word w:line) if(w.text.matches(".*[A-Za-z\\u0600-\\u06FF].*")){r.nameX=w.x;break;}
            Store.Duty duty=new Store.Duty();
            duty.id=base+raws.size()*11+1;
            duty.teacher=before;
            duty.date=String.format(Locale.US,"%04d-%02d-%02d",y,mo,d);
            duty.dayName=r.ocrDay;
            duty.type="بوابة"; duty.start=375; duty.end=420; // 6:15–7:00 صباحًا، والانصراف من 12:15
            duty.notes="الانصراف من 12:15";
            r.duty=duty; raws.add(r); last=r;
        }
        repairDates(raws);
        Set<String> seen=new HashSet<>();
        for(Raw r:raws){
            String key=r.duty.date+"|"+r.duty.teacher.toLowerCase(Locale.US);
            if(!seen.add(key)) continue;
            r.duty.dayName=weekdayOf(r.duty.date);
            out.add(r.duty);
        }
        Collections.sort(out,(a,b)->a.date.compareTo(b.date));
        return out;
    }
    static String cleanName(String s){
        return s.replaceAll("^[^A-Za-z\\u0600-\\u06FF]+","")
             .replaceAll("^\\d{1,2}\\s+","")
             .replaceAll("(?i)^[a-z]\\s+(?=[A-Z])","")
             .replaceAll("(?i)\\b(Mr|Mrs|Ms|Dr|sar)\\s*[.,]?\\s*","")
             .replaceAll("[^A-Za-z\\u0600-\\u06FF /.'-]"," ")
             .replaceAll("\\s+"," ").trim()
             .replaceAll("(?i)^(Il|Ss|I|l)\\s+","")
             .replaceAll("^[a-z]\\s+(?=[A-Z])","")
             .replaceAll("^[.'-]+\\s*","")
             .replaceAll("\\s*[.'-]+$","");
    }
    static String normalizeDashes(String s){
        return s.replaceAll("[\\u2010-\\u2015\\u2212]","-");
    }
    /** يوم الأسبوع من نص قد يكون مشوّشًا في OCR (Sendey/Menioy...). */
    static String fuzzyDay(String text){
        for(String tok:text.split("[^A-Za-z]+")){
            if(tok.length()<4) continue;
            String t=tok.toLowerCase(Locale.US);
            for(String dn:DAYS_EN){
                String d=dn.toLowerCase(Locale.US);
                if(t.equals(d)||editDist(t,d)<=2) return dn;
            }
        }
        return "";
    }
    static int editDist(String a,String b){
        int[][] dp=new int[a.length()+1][b.length()+1];
        for(int i=0;i<=a.length();i++)dp[i][0]=i;
        for(int j=0;j<=b.length();j++)dp[0][j]=j;
        for(int i=1;i<=a.length();i++)for(int j=1;j<=b.length();j++)
            dp[i][j]=Math.min(Math.min(dp[i-1][j]+1,dp[i][j-1]+1),
                dp[i-1][j-1]+(a.charAt(i-1)==b.charAt(j-1)?0:1));
        return dp[a.length()][b.length()];
    }
    static Calendar calOf(String iso){
        Calendar c=Calendar.getInstance(Locale.US);c.setLenient(false);
        try{c.set(Integer.parseInt(iso.substring(0,4)),Integer.parseInt(iso.substring(5,7))-1,
            Integer.parseInt(iso.substring(8,10)),12,0,0);c.getTime();return c;}
        catch(Exception e){return null;}
    }
    static String isoOf(Calendar c){
        return String.format(Locale.US,"%04d-%02d-%02d",c.get(Calendar.YEAR),
            c.get(Calendar.MONTH)+1,c.get(Calendar.DAY_OF_MONTH));
    }
    static String weekdayOf(String iso){
        Calendar c=calOf(iso); if(c==null)return "";
        return DAYS_EN[c.get(Calendar.DAY_OF_WEEK)-1];
    }
    /**
     * إصلاح تاريخ OCR خاطئ (23-2-2028 بدل 23-12-2026) بالتسلسل واليوم المكتوب:
     * الصفوف مرتبة من أعلى الجدول لأسفله وتواريخها متزايدة، فأي تاريخ يكسر
     * التسلسل أو يخالف يومه يُستبدل بأقرب مرشح بين جاريه يوافق اليوم وأرقامه.
     */
    static void repairDates(List<Raw> raws){
        for(int i=0;i<raws.size();i++){
            Raw r=raws.get(i);
            Calendar cur=calOf(r.duty.date);
            String prev=i>0?raws.get(i-1).duty.date:null;
            String next=null;
            for(int j=i+1;j<raws.size();j++){
                String nd=raws.get(j).duty.date;
                if(calOf(nd)!=null&&(prev==null||nd.compareTo(prev)>0)
                    &&(raws.get(j).ocrDay.isEmpty()||raws.get(j).ocrDay.equals(weekdayOf(nd)))){
                    next=nd;break;
                }
            }
            boolean bad=cur==null
                ||(!r.ocrDay.isEmpty()&&!r.ocrDay.equals(weekdayOf(r.duty.date)))
                ||(prev!=null&&r.duty.date.compareTo(prev)<=0)
                ||(next!=null&&r.duty.date.compareTo(next)>=0);
            if(!bad) continue;
            Calendar start,end;
            if(prev!=null){start=calOf(prev);start.add(Calendar.DAY_OF_MONTH,1);}
            else if(next!=null){start=calOf(next);start.add(Calendar.DAY_OF_MONTH,-62);}
            else if(cur!=null){start=(Calendar)cur.clone();start.add(Calendar.DAY_OF_MONTH,-31);}
            else continue;
            if(next!=null){end=calOf(next);end.add(Calendar.DAY_OF_MONTH,-1);}
            else{end=(Calendar)start.clone();end.add(Calendar.DAY_OF_MONTH,62);}
            if(end.before(start)) continue;
            String best=null;int bestScore=Integer.MIN_VALUE;
            for(Calendar c=(Calendar)start.clone();!c.after(end);c.add(Calendar.DAY_OF_MONTH,1)){
                String iso=isoOf(c);
                int score=0;
                if(!r.ocrDay.isEmpty()) score+=r.ocrDay.equals(weekdayOf(iso))?1000:-1000;
                String digits=iso.substring(8,10)+iso.substring(5,7)+iso.substring(0,4);
                for(int k=0;k<8;k++) if(digits.charAt(k)==r.rawDate.charAt(k)) score+=40;
                // تفضيل أيام الدراسة الأحد–الخميس وقرب التاريخ من جاريه
                int dow=c.get(Calendar.DAY_OF_WEEK);
                if(dow>=Calendar.SUNDAY&&dow<=Calendar.THURSDAY) score+=25;
                if(prev!=null) score-=Math.min(60,(int)((c.getTimeInMillis()-calOf(prev).getTimeInMillis())/86400000L));
                if(score>bestScore){bestScore=score;best=iso;}
            }
            if(best!=null) r.duty.date=best;
        }
    }
    /** تحويل حروف تشبه الأرقام داخل مقاطع التاريخ فقط إلى أرقام. */
    static String normalizeDateDigits(String text){
        Matcher m=Pattern.compile("([0-9A-Za-z|{}\\[\\(\\\\]{1,2})\\s*[-/]\\s*([0-9A-Za-z|{}\\[\\(\\\\]{1,2})\\s*[-/]\\s*(20[0-9A-Za-z|{}\\[\\(\\\\]{2})").matcher(text);
        StringBuffer sb=new StringBuffer();
        while(m.find()){
            String d=digitsOnly(m.group(1)),mo=digitsOnly(m.group(2)),y=digitsOnly(m.group(3));
            m.appendReplacement(sb,Matcher.quoteReplacement(d+"-"+mo+"-"+y));
        }
        m.appendTail(sb);
        return sb.toString();
    }
    static String digitsOnly(String s){
        StringBuilder sb=new StringBuilder();
        for(char ch:s.toCharArray()){
            if(Character.isDigit(ch)) sb.append(ch);
            else if("OoQ".indexOf(ch)>=0) sb.append('0');
            else if("Il|()[]{}\\/fFtT".indexOf(ch)>=0) sb.append('1');
            else if("Zz".indexOf(ch)>=0) sb.append('2');
            else if("aA".indexOf(ch)>=0) sb.append('3');
            else if("Ss".indexOf(ch)>=0) sb.append('5');
            else if("bG".indexOf(ch)>=0) sb.append('6');
            else if("B".indexOf(ch)>=0) sb.append('8');
            else if("qg".indexOf(ch)>=0) sb.append('9');
            else sb.append(ch);
        }
        return sb.toString();
    }
    /** تحليل من نص خام (احتياطي). */
    public static List<Store.Duty> parseText(String raw){
        List<AscParser.Word> ws=new ArrayList<>();
        if(raw==null) return new ArrayList<>();
        String[] lines=raw.split("\\n");
        for(int i=0;i<lines.length;i++){
            float x=0;
            for(String tok:lines[i].trim().split("\\s+")){
                if(tok.isEmpty()) continue;
                ws.add(new AscParser.Word(tok,x,i*20,Math.max(10,tok.length()*8),14));
                x+=tok.length()*8+10;
            }
        }
        return parse(ws);
    }
}
