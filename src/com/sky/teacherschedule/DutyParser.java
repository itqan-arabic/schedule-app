package com.sky.teacherschedule;
import java.util.*;
import java.util.regex.*;
/** استخراج جدول إشراف البوابة (اسم المعلم + التاريخ + اليوم) من كلمات OCR/PDF. Pure Java. */
public class DutyParser {
    static final Pattern DATE=Pattern.compile("(\\d{1,2})\\s*[-/]\\s*(\\d{1,2})\\s*[-/]\\s*(20\\d{2})");
    static final String[] DAYS_EN={"Sunday","Monday","Tuesday","Wednesday","Thursday","Friday","Saturday"};
    public static List<Store.Duty> parse(List<AscParser.Word> words){
        List<Store.Duty> out=new ArrayList<>();
        if(words==null||words.isEmpty()) return out;
        // دمج كلمات السطر الواحد أفقيًا للعثور على التواريخ المقسمة
        List<AscParser.Word> ws=new ArrayList<>(words);
        ws.sort((a,b)-> Math.abs(a.cy()-b.cy())>Math.max(a.h,b.h)*0.6
            ? Float.compare(a.cy(),b.cy()) : Float.compare(a.x,b.x));
        // تجميع أسطر
        List<List<AscParser.Word>> lines=new ArrayList<>();
        for(AscParser.Word w:ws){
            List<AscParser.Word> line=null;
            for(List<AscParser.Word> l:lines)
                if(Math.abs(l.get(0).cy()-w.cy())<=Math.max(l.get(0).h,w.h)*0.7){line=l;break;}
            if(line==null){line=new ArrayList<>();lines.add(line);}
            line.add(w);
        }
        long base=System.currentTimeMillis();
        Set<String> seen=new HashSet<>();
        for(List<AscParser.Word> line:lines){
            line.sort((a,b)->Float.compare(a.x,b.x));
            StringBuilder sb=new StringBuilder();
            for(AscParser.Word w:line){if(sb.length()>0)sb.append(' ');sb.append(w.text);}
            String text=sb.toString()
                // تصحيح أخطاء OCR الشائعة داخل التواريخ: O بدل 0 وl/I بدل 1
                .replaceAll("(?<=[0-9OoIl|])\\s*[-/]\\s*(?=[0-9OoIl|])","-")
                .replaceAll("\\b([0-9OoIl|{}\\[\\(]{1,2})-([0-9OoIl|{}\\[\\(]{1,2})-(20[0-9OoIl|{}\\[\\(]{2})\\b",
                    "$1-$2-$3");
            Matcher m=DATE.matcher(normalizeDateDigits(text));
            text=normalizeDateDigits(text);
            if(!m.find()) continue;
            int d=Integer.parseInt(m.group(1)),mo=Integer.parseInt(m.group(2)),y=Integer.parseInt(m.group(3));
            if(d<1||d>31||mo<1||mo>12) continue;
            String date=String.format(Locale.US,"%04d-%02d-%02d",y,mo,d);
            // الاسم: ما قبل التاريخ في السطر، بعد حذف الرقم التسلسلي وMr.
            String before=text.substring(0,m.start()).trim();
            before=before.replaceAll("^\\d{1,2}\\s+","")
                         .replaceAll("(?i)\\b(Mr|Mrs|Ms|Dr|sar)\\.?\\s*","")
                         .replaceAll("[^A-Za-z\\u0600-\\u06FF /.'-]"," ")
                         .replaceAll("\\s+"," ").trim()
                         // حذف بقايا الرقم التسلسلي المشوّشة في أول الاسم
                         .replaceAll("(?i)^(Il|Ss|I|l)\\s+","")
                         .replaceAll("^[.'-]+\\s*","");
            // تجاهل سطر الترويسة Date: 20/12/2026 بلا اسم
            if(before.length()<3||before.matches("(?i).*date.*")) continue;
            String dayName="";
            for(String dn:DAYS_EN) if(text.toLowerCase(Locale.US).contains(dn.toLowerCase(Locale.US))) dayName=dn;
            String key=date+"|"+before.toLowerCase(Locale.US);
            if(!seen.add(key)) continue;
            Store.Duty duty=new Store.Duty();
            duty.id=base+out.size()*11+1;
            duty.teacher=before; duty.date=date; duty.dayName=dayName;
            out.add(duty);
        }
        // إصلاح سنة شاذة من خطأ OCR (مثل 2028 بدل 2026) بما يناسب تسلسل جيرانها
        if(out.size()>=5){
            Map<Integer,Integer> years=new HashMap<>();
            for(Store.Duty d:out) years.merge(Integer.parseInt(d.date.substring(0,4)),1,Integer::sum);
            for(int i=0;i<out.size();i++){
                Store.Duty d=out.get(i);
                int y=Integer.parseInt(d.date.substring(0,4));
                if(years.getOrDefault(y,0)!=1) continue;
                String prev=i>0?out.get(i-1).date:null;
                String next=i<out.size()-1?out.get(i+1).date:null;
                for(int cand:new int[]{y-1,y-2,y+1}){
                    String cd=cand+d.date.substring(4);
                    if((prev==null||cd.compareTo(prev)>0)&&(next==null||cd.compareTo(next)<0)){
                        d.date=cd; break;
                    }
                }
            }
        }
        Collections.sort(out,(a,b)->a.date.compareTo(b.date));
        return out;
    }
    /** تحويل حروف تشبه الأرقام داخل مقاطع التاريخ فقط إلى أرقام. */
    static String normalizeDateDigits(String text){
        Matcher m=Pattern.compile("([0-9OoIl|{}\\[\\(\\\\]{1,2})\\s*[-/]\\s*([0-9OoIl|Mm{}\\[\\(]{1,2})\\s*[-/]\\s*(20[0-9OoIl|{}\\[\\(]{2})").matcher(text);
        StringBuffer sb=new StringBuffer();
        while(m.find()){
            String d=m.group(1).replaceAll("[OoM]","0").replaceAll("[Il|{}\\[\\(]","1");
            String mo=m.group(2).replaceAll("[OoM]","0").replaceAll("[Il|{}\\[\\(]","1");
            String y=m.group(3).replaceAll("[OoM]","0").replaceAll("[Il|{}\\[\\(]","1");
            m.appendReplacement(sb,Matcher.quoteReplacement(d+"-"+mo+"-"+y));
        }
        m.appendTail(sb);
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
