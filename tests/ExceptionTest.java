package kz.diary.local;

import org.json.*;
import java.time.*;
import java.util.*;

public final class ExceptionTest {
    static final LocalDate THU=LocalDate.parse("2026-11-26");
    static Timetable.Lesson l(String id,String starts,String ends){
        return new Timetable.Lesson(id,4,LocalTime.parse(starts),LocalTime.parse(ends),starts,"1-214","","","","all");
    }
    static JSONObject response(Timetable.Lesson[] lessons,LessonExceptions.Change... changes){
        JSONObject r=TimetableTest.response(lessons);JSONArray a=new JSONArray();
        for(LessonExceptions.Change c:changes)a.put(c.json());
        r.getJSONObject("planning").put("timetableExceptions",a);return r;
    }
    static void check(boolean v,String message){if(!v)throw new AssertionError(message);}
    public static void main(String[] args){
        DiaryState s=new DiaryState();
        Timetable.Lesson first=l(TimetableTest.ONE,"09:45","10:35"),middle=l(TimetableTest.TWO,"10:45","11:35"),last=l(TimetableTest.THREE,"12:10","13:00");
        Timetable.Lesson[] lessons={first,middle,last};
        s.receive(response(lessons),null);
        LessonExceptions.Change cancel=new LessonExceptions.Change(middle.id,THU,true,null,null,null);
        s.exceptions().stage(cancel.id,null,cancel);
        s=new DiaryState(new JSONObject(s.data.toString()));
        Timetable t=s.timetable();List<Timetable.Lesson> all=t.entries();
        List<Timetable.Occurrence> today=t.occurrences(all,s.exceptions().entries(),THU,false);
        check(today.get(1).cancelled(),"cancel distinct from recurring template");
        Timetable.Gap gap=Timetable.gaps(today).get(last.id+"@"+THU);
        check(gap.from.equals(LocalTime.of(10,35))&&gap.until.equals(LocalTime.of(12,10))&&gap.minutes()==95,"cancelled middle class creates 95-minute gap");
        check(t.next(all,THU.atTime(10,35)).lesson.id.equals(last.id),"next ignores canceled class");
        check(t.occurrences(all,s.exceptions().entries(),THU.plusWeeks(1),false).size()==3,"next Thursday unchanged");
        JSONArray sent=s.exceptions().batch();
        JSONObject ack=response(lessons,cancel).put("results",new JSONArray().put(new JSONObject().put("id",cancel.id).put("status","applied")));
        s.receive(ack,null);s.exceptions().ack(ack,sent);
        check(s.exceptions().pending().length()==0,"synced cancellation clears queue");
        LessonExceptions.Change move=new LessonExceptions.Change(middle.id,THU,false,THU.plusDays(1),LocalTime.of(15,0),LocalTime.of(15,50));
        s.exceptions().stage(move.id,cancel,move);
        check(t.occurrences(all,s.exceptions().entries(),THU,false).size()==2,"replaces original occurrence when moved");
        Timetable.Occurrence moved=t.occurrences(all,s.exceptions().entries(),THU.plusDays(1),false).get(0);
        check(moved.id().equals(cancel.id)&&moved.start.equals(LocalTime.of(15,0)),"moves use original stable occurrence identity");
        s.exceptions().stage(move.id,move,null);
        check(t.occurrences(all,s.exceptions().entries(),THU,false).size()==3,"restoring returns original recurring class");
        System.out.println("PASS: dated cancel and reschedule, 95-minute gap, next-week independence, offline and sync ACK");
    }
}
