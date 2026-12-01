package kz.diary.local;

import org.json.*;
import java.time.*;
import java.util.*;

public final class TimetableTest {
    static final String ONE="11000000-0000-0000-0000-000000000000",TWO="22000000-0000-0000-0000-000000000000",
                        THREE="33000000-0000-0000-0000-000000000000",FOUR="44000000-0000-0000-0000-000000000000";
    static final LocalDate ODD=LocalDate.parse("2026-11-24"),EVEN=ODD.plusWeeks(1);
    static void check(boolean value,String label){if(!value)throw new AssertionError(label);}
    static Timetable.Lesson lesson(String id,int day,int h,int end,String label,String repeat){
        return new Timetable.Lesson(id,day,LocalTime.of(h,0),LocalTime.of(end,0),label,"1-214","Лекция","Петров","",repeat);
    }
    static JSONObject response(Timetable.Lesson... lessons){
        JSONObject r=PresentationTest.response();JSONArray a=new JSONArray();for(Timetable.Lesson l:lessons)a.put(l.json());
        return r.put("planning",r.getJSONObject("planning").put("timetable",a));
    }
    public static void main(String[] args){
        DiaryState state=new DiaryState();state.receive(PresentationTest.response(),null);
        check(!state.timetable().supported(),"older PC accepted");
        Timetable.Lesson odd=lesson(ONE,2,10,11,"Сети","odd"),even=lesson(TWO,2,10,11,"ПО","even"),all=lesson(THREE,2,14,15,"Базы","all");
        state.timetable().stage(ONE,null,odd);
        state=new DiaryState(new JSONObject(state.data.toString()));
        check(state.timetable().entries().size()==1&&state.timetable().batch().getJSONObject(0).isNull("baseLesson"),"offline create persists without a modern PC");
        state.receive(response(),null);
        check(state.timetable().supported(),"feature detected on upgrade");
        JSONArray sent=state.timetable().batch();
        JSONObject success=response(odd,even,all).put("results",new JSONArray().put(new JSONObject().put("id",ONE).put("status","applied")));
        state.receive(success,null);state.timetable().ack(success,sent);
        List<Timetable.Lesson> entries=state.timetable().entries();
        check(state.timetable().pending().length()==0&&entries.size()==3,"matched acknowledgement clears pending");
        check(state.timetable().forDate(entries,ODD,false).get(0).id.equals(ONE)&&state.timetable().forDate(entries,EVEN,false).get(0).id.equals(TWO),"odd/even follows academic weeks");
        check(state.timetable().forDate(entries,LocalDate.parse("2026-08-25"),true).isEmpty(),"no classes before semester");
        check(state.timetable().forDate(entries,LocalDate.parse("2027-01-12"),true).isEmpty(),"no classes after semester");
        check(state.timetable().next(entries,ODD.atTime(10,0)).lesson.id.equals(THREE),"next ignores currently running lesson");
        check(state.timetable().next(entries,ODD.atTime(16,0)).date.equals(EVEN),"next wraps to following week");
        check(!Timetable.overlaps(odd,even)&&Timetable.overlaps(odd,lesson(FOUR,2,10,12,"Other","all")),"overlap uses cadence intersection");
        Timetable.Lesson newer=lesson(ONE,2,11,12,"Телефон","odd"),remote=lesson(ONE,2,9,10,"ПК","odd");
        state.timetable().stage(ONE,odd,newer);sent=state.timetable().batch();
        JSONObject conflict=response(remote,even,all).put("results",new JSONArray().put(new JSONObject().put("id",ONE).put("status","conflict")));
        state.receive(conflict,null);state.timetable().ack(conflict,sent);
        check(state.timetable().batch().length()==0&&state.timetable().entries().get(1).id.equals(ONE),"conflict doesn't retry blindly and keeps phone record");
        state.timetable().resolve(ONE,true);
        check(state.timetable().batch().getJSONObject(0).getJSONObject("baseLesson").getString("subject").equals("ПК"),"conflict can explicitly rebase");
        state.timetable().stage(ONE,newer,null);
        check(state.timetable().batch().getJSONObject(0).isNull("lesson")&&state.timetable().entries().size()==2,"remove stages explicit null");
        check(state.plannedDate(PresentationTest.e).equals(LocalDate.parse("2026-11-25"))&&state.find(PresentationTest.a)!=null,"manual timetable doesn't write homework/deadlines");
        boolean valid=false;try{lesson(FOUR,2,12,12,"Invalid","all");}catch(IllegalArgumentException expected){valid=true;}
        check(valid,"reject empty or backwards period");
        System.out.println("PASS: legacy/offline timetable, dates and academic parity, next/clashes, conflicts, removal, no homework changes");
    }
}
