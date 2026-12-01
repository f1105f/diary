package kz.diary.local;

import java.util.*;
import java.util.regex.*;

final class SubjectShort{
    private static final Pattern WORD=Pattern.compile("[\\p{L}\\p{N}]+");
    private static final Set<String> SKIP=new HashSet<>(Arrays.asList("и","в","к","с","по","для","на","of","and","the","in"));
    static String display(String full,boolean enabled){
        if(!enabled)return full;
        String s=full.trim();
        if(s.codePointCount(0,s.length())<=5)return full;
        Matcher m=WORD.matcher(s);StringBuilder initials=new StringBuilder();int count=0;
        while(m.find()){
            String word=m.group();if(SKIP.contains(word.toLowerCase(DiaryPresentation.RU)))continue;
            initials.appendCodePoint(Character.toUpperCase(word.codePointAt(0)));count++;
        }
        if(count>=2&&count<=8)return initials.toString();
        if(count>8)return initials.substring(0,initials.offsetByCodePoints(0,8))+"…";
        return s.substring(0,s.offsetByCodePoints(0,Math.min(5,s.codePointCount(0,s.length()))))+"…";
    }
    private SubjectShort(){}
}
