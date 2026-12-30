package com.sky.teacherschedule;
import java.util.*;
/** أسماء المواد تبقى بالإنجليزية دائمًا كما استُوردت، في الواجهتين العربية والإنجليزية.
    display(): يحوّل الأسماء العربية القديمة المخزنة إلى الإنجليزية عند العرض فقط (لا يغيّر البيانات).
    canonicalImported(): يوحّد اختصارات aSc/OCR إلى الاسم الإنجليزي الكامل عند الاستيراد. */
public class Subjects {
    // اختصار/اسم إنجليزي -> الاسم الإنجليزي المعتمد (الأخص أولًا)
    static final String[][] EN_MAP={
        {"sat-math","SAT Math"},{"sat math","SAT Math"},{"sat mathematics","SAT Math"},
        {"sat-eng","SAT English"},{"sat eng","SAT English"},{"sat-english","SAT English"},{"sat english","SAT English"},
        {"pre calculus","Pre-Calculus"},{"pre-calculus","Pre-Calculus"},{"precalculus","Pre-Calculus"},{"pre calcul us","Pre-Calculus"},
        {"islamic stds","Islamic Studies"},{"islamic studies","Islamic Studies"},{"islamic","Islamic Studies"},
        {"s.studies","Social Studies"},{"s studies","Social Studies"},{"social studies","Social Studies"},{"social","Social Studies"},
        {"physical education","Physical Education"},{"pe","Physical Education"},{"sport","Physical Education"},{"sports","Physical Education"},
        {"computer science","Computer Science"},{"ict","Computer Science"},{"computer","Computer Science"},{"computing","Computer Science"},
        {"vocabulary","Vocabulary"},{"vocab","Vocabulary"},
        {"economics","Economics"},{"econ","Economics"},
        {"chemistry","Chemistry"},{"chem","Chemistry"},
        {"busns","Business"},{"business","Business"},{"business studies","Business"},
        {"literature","Literature"},{"lit","Literature"},
        {"physics","Physics"},{"phy","Physics"},
        {"grammar","Grammar"},{"biology","Biology"},{"bio","Biology"},
        {"writing","Writing"},{"wrt","Writing"},
        {"quran","Quran"},{"qur'an","Quran"},{"quraan","Quran"},{"koran","Quran"},
        {"mathematics","Mathematics"},{"math","Mathematics"},{"maths","Mathematics"},
        {"english","English"},{"eng","English"},
        {"arabic","Arabic"},{"science","Science"},{"history","History"},{"geography","Geography"},
        {"art","Art"},{"french","French"},{"calculus","Calculus"},{"algebra","Algebra"},{"geometry","Geometry"},
        {"activity","Activity"},{"homeroom","Homeroom"},{"shg","SHG"}};
    // أسماء عربية قديمة مخزنة -> إنجليزية (الأخص أولًا، قبل الأعم)
    static final String[][] AR_MAP={
        {"SAT رياضيات","SAT Math"},{"SAT إنجليزي","SAT English"},{"SAT انجليزي","SAT English"},
        {"ما قبل التفاضل والتكامل","Pre-Calculus"},
        {"مفردات إنجليزية","Vocabulary"},{"المفردات","Vocabulary"},{"مفردات","Vocabulary"},
        {"قواعد إنجليزية","Grammar"},{"القواعد","Grammar"},{"النحو","Grammar"},{"نحو","Grammar"},
        {"كتابة إنجليزية","Writing"},{"الكتابة","Writing"},{"الكتابه","Writing"},{"كتابة","Writing"},
        {"أدب إنجليزي","Literature"},{"الأدب","Literature"},{"البلاغة","Literature"},{"أدب","Literature"},
        {"اللغة الإنجليزية","English"},{"اللغة الانجليزية","English"},{"لغة إنجليزية","English"},
        {"لغة انجليزية","English"},{"الإنجليزية","English"},{"إنجليزي","English"},{"انجليزي","English"},
        {"اللغة العربية","Arabic"},{"لغة عربية","Arabic"},{"العربية","Arabic"},{"لغتي","Arabic"},{"عربي","Arabic"},
        {"الدراسات الإسلامية","Islamic Studies"},{"دراسات إسلامية","Islamic Studies"},
        {"التربية الإسلامية","Islamic Studies"},{"إسلامية","Islamic Studies"},{"اسلامية","Islamic Studies"},
        {"القرآن الكريم","Quran"},{"قرآن كريم","Quran"},{"القرآن","Quran"},{"قرآن","Quran"},{"قران","Quran"},
        {"الدراسات الاجتماعية","Social Studies"},{"دراسات اجتماعية","Social Studies"},
        {"الاجتماعيات","Social Studies"},{"اجتماعيات","Social Studies"},
        {"التربية البدنية","Physical Education"},{"تربية بدنية","Physical Education"},{"البدنية","Physical Education"},
        {"التربية الفنية","Art"},{"تربية فنية","Art"},{"الفنية","Art"},
        {"الحاسب الآلي","Computer Science"},{"الحاسب","Computer Science"},{"حاسب","Computer Science"},
        {"المهارات الرقمية","Digital Skills"},{"المهارات الحياتية","Life Skills"},
        {"التفكير الناقد","Critical Thinking"},
        {"إدارة أعمال","Business"},{"الاقتصاد","Economics"},{"اقتصاد","Economics"},
        {"الرياضيات","Mathematics"},{"رياضيات","Mathematics"},
        {"الفيزياء","Physics"},{"فيزياء","Physics"},
        {"الكيمياء","Chemistry"},{"كيمياء","Chemistry"},
        {"الأحياء","Biology"},{"الاحياء","Biology"},{"أحياء","Biology"},{"احياء","Biology"},
        {"العلوم","Science"},{"علوم","Science"},
        {"التاريخ","History"},{"تاريخ","History"},
        {"الجغرافيا","Geography"},{"جغرافيا","Geography"},
        {"اللغة الفرنسية","French"},{"فرنسي","French"},
        {"التجويد","Tajweed"},{"الفقه","Fiqh"},{"التوحيد","Tawhid"},{"الحديث","Hadith"},{"التفسير","Tafsir"},
        {"الإملاء","Dictation"},{"القراءة","Reading"},
        {"مادة غير محددة","Unspecified Subject"}};
    static String normEn(String s){
        return s.toLowerCase(Locale.US).replaceAll("[^a-z0-9 .'\\-]"," ").replaceAll("\\s+"," ").trim();
    }
    static boolean hasArabic(String s){
        for(char c:s.toCharArray()) if(c>='\u0600'&&c<='\u06FF') return true;
        return false;
    }
    /** اسم المادة للعرض: إنجليزي دائمًا. الإنجليزي الأصلي يبقى كما هو (عدا توحيد الاختصار الكامل). */
    public static String display(String raw){
        if(raw==null) return "";
        String s=raw.trim();
        if(s.isEmpty()) return s;
        if(hasArabic(s)){
            for(String[] m:AR_MAP) if(s.equals(m[0])) return m[1];
            for(String[] m:AR_MAP) if(s.contains(m[0])) return m[1];
            return s; // اسم عربي مخصص كتبه المستخدم بنفسه: يبقى كما هو
        }
        String n=normEn(s);
        for(String[] m:EN_MAP) if(n.equals(m[0])) return m[1];
        return s; // كما استُورد تمامًا
    }
    /** عند الاستيراد من aSc/OCR: اختصار داخل نص الخلية -> الاسم الإنجليزي الكامل. */
    public static String canonicalImported(String raw){
        if(raw==null) return "";
        String s=raw.trim();
        if(hasArabic(s)) return display(s);
        String n=normEn(s);
        for(String[] m:EN_MAP) if(n.equals(m[0])) return m[1];
        // احتواء بحدود كلمات حتى لا يطابق "pe" داخل كلمات أخرى
        String padded=" "+n.replace('-',' ').replace('.',' ')+" ";
        for(String[] m:EN_MAP){
            String k=" "+m[0].replace('-',' ').replace('.',' ')+" ";
            if(padded.contains(k)) return m[1];
        }
        // تقريب لأخطاء OCR الشائعة
        String[][] fuzzy={{"chem","Chemistry"},{"phys","Physics"},{"bio","Biology"},{"arab","Arabic"},
            {"quran","Quran"},{"gram","Grammar"},{"vocab","Vocabulary"},{"econ","Economics"},
            {"busn","Business"},{"islam","Islamic Studies"},{"calcul","Pre-Calculus"}};
        for(String[] f:fuzzy) if(n.contains(f[0])) return f[1];
        return s;
    }
}
