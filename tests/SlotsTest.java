package kz.diary.local;

import java.time.*;
import java.util.*;
import org.json.*;

public final class SlotsTest {
    static void check(boolean truth,String message){if(!truth)throw new AssertionError(message);}
    static PairSlots.Slot make(String id,int i,int start,int end){return new PairSlots.Slot(id,i,LocalTime.of(start,0),LocalTime.of(end,0));}
    static JSONObject snapshot(Timetable.Lesson lesson,JSONArray slots){
        JSONObject response=TimetableTest.response(lesson);
        if(slots!=null)response.getJSONObject("planning").put("timetableSlots",slots);
        return response;
    }
    public static void main(String[] args){
        Timetable.Lesson classRow=TimetableTest.lesson(TimetableTest.THREE,2,10,11,"Existing lesson","all");
        PairSlots.Slot one=make(TimetableTest.ONE,1,9,10),two=make(TimetableTest.TWO,2,10,11),oneChanged=make(TimetableTest.ONE,1,8,9);
        DiaryState s=new DiaryState();s.receive(snapshot(classRow,null),null);
        check(!s.slots().supported(),"old server without slot list stays compatible");
        s.slots().stage(Collections.emptyList(),Arrays.asList(two,one));
        s=new DiaryState(new JSONObject(s.data.toString()));
        check(s.slots().entries().get(0).number==1&&s.slots().request().getJSONArray("baseSlots").length()==0,"offline preferences survive and sort by number");
        s.receive(snapshot(classRow,new JSONArray()),null);
        check(s.slots().supported()&&s.slots().request().getJSONArray("slots").length()==2,"empty v6 server advertises first-create support");
        JSONObject result=snapshot(classRow,new JSONArray().put(one.json()).put(two.json()));
        result.put("results",new JSONArray().put(new JSONObject().put("id","slots").put("status","applied")));
        s.receive(result,null);s.slots().ack(result);
        check(s.slots().pending()==null,"only matched ACK clears request");
        s.slots().stage(s.slots().entries(),Arrays.asList(oneChanged,two));
        JSONObject conflict=snapshot(classRow,new JSONArray().put(two.json()));
        conflict.put("results",new JSONArray().put(new JSONObject().put("id","slots").put("status","conflict")));
        s.receive(conflict,null);s.slots().ack(conflict);
        check(s.slots().request()==null&&s.slots().entries().size()==2,"conflict retained and not silently retried");
        s.slots().resolve(true);check(s.slots().request().getJSONArray("baseSlots").length()==1,"explicit keep rebases onto PC list");
        boolean duplicate=false;
        try{s.slots().stage(s.slots().entries(),Arrays.asList(oneChanged,make(TimetableTest.FOUR,1,12,13)));}catch(IllegalArgumentException expected){duplicate=true;}
        check(duplicate,"duplicate pair numbers rejected");
        check(s.timetable().entries().get(0).start.equals(LocalTime.of(10,0))&&s.timetable().entries().get(0).end.equals(LocalTime.of(11,0)),"editing preset never changes existing lesson");
        String full="Архитектура компьютеров и сети";
        check(SubjectShort.display(full,false).equals(full)&&SubjectShort.display(full,true).equals("АКС"),"off means original and on yields initials");
        check(SubjectShort.display("Математика",true).equals("Матем…")&&SubjectShort.display("БД",true).equals("БД"),"short/acronym subjects remain legible");
        System.out.println("PASS: slots v5 compatibility, sorted/offline CAS, duplicate guard, no retroactivity, Cyrillic-only cell text transform");
    }
}
