package kz.diary.local;

import java.time.*;
import org.json.*;
import java.util.*;

public final class MatrixTest {
    static final LocalDate MON=LocalDate.parse("2026-11-23"), TUE=MON.plusDays(1),THU=MON.plusDays(3);
    static void check(boolean yes,String label){if(!yes)throw new AssertionError(label);}
    static Timetable.Lesson lesson(String id,int day,String a,String b,String repeat){
        return new Timetable.Lesson(id,day,LocalTime.parse(a),LocalTime.parse(b),id,"204","","","",repeat);
    }
    static PairSlots.Slot pair(String id,int num,String a,String b){
        return new PairSlots.Slot(id,num,LocalTime.parse(a),LocalTime.parse(b));
    }
    public static void main(String[] args){
        Timetable.Lesson exact=lesson(TimetableTest.ONE,2,"09:00","09:50","all"),
            custom=lesson(TimetableTest.TWO,2,"09:00","09:55","all"), moved=lesson(TimetableTest.THREE,4,"11:00","11:50","odd");
        PairSlots.Slot one=pair(TimetableTest.ONE,1,"09:00","09:50"),two=pair(TimetableTest.TWO,2,"09:00","09:50"),
            three=pair(TimetableTest.THREE,3,"11:00","11:50");
        LessonExceptions.Change move=new LessonExceptions.Change(moved.id,THU,false,MON.plusDays(4),LocalTime.of(12,0),LocalTime.of(12,40));
        JSONObject response=ExceptionTest.response(new Timetable.Lesson[]{exact,custom,moved},move);
        response.getJSONObject("planning").put("timetableSlots",new JSONArray().put(three.json()).put(two.json()).put(one.json()));
        DiaryState state=new DiaryState();state.receive(response,null);
        TimetableMatrix actual=TimetableMatrix.build(state,TUE,false);
        check(actual.monday.equals(MON)&&actual.slotCount==3&&actual.rows.size()==5,"week starts Monday, 3 slot rows + 2 off-grid");
        check(actual.rows.get(0).cells.get(1).get(0).lesson.id.equals(exact.id)&&actual.rows.get(1).cells.get(1).isEmpty(),
            "same interval picks lowest slot and never repeats");
        check(actual.rows.get(3).slot==null&&actual.rows.get(3).cells.get(1).get(0).lesson.id.equals(custom.id),"same start/different end remains visible off-grid");
        check(ScheduleDay.movedAway(actual.rows.get(2).cells.get(3).get(0))&&actual.rows.get(4).cells.get(4).get(0).id().equals(move.id),"dated view shows moved-away notice and one destination without modifying source");
        TimetableMatrix template=TimetableMatrix.build(state,TUE,true);
        check(template.rows.get(2).cells.get(3).get(0).lesson.id.equals(moved.id),"template ignores date-only move");
        TimetableMatrix.AddSelection picked=actual.emptySelection(actual.rows.get(0),5);
        check(picked.day.equals(MON.plusDays(5))&&picked.start.equals(one.start)&&picked.end.equals(one.end),"empty Saturday slot flows exact weekday + start + end to form");
        Timetable.Lesson added=new Timetable.Lesson(TimetableTest.FOUR,picked.day.getDayOfWeek().getValue(),picked.start,picked.end,"Практикум","","","","","all");
        state.timetable().stage(added.id,null,added);
        check(TimetableMatrix.build(state,TUE,false).rows.get(0).cells.get(5).get(0).lesson.id.equals(added.id),"save through timetable store renders selected cell without server");
        PairSlots.Slot changed=pair(one.id,1,"09:10","09:50");
        state.slots().stage(state.slots().entries(),Arrays.asList(changed,three));
        TimetableMatrix changedGrid=TimetableMatrix.build(state,TUE,false);
        check(changedGrid.rows.get(0).cells.get(1).isEmpty()&&changedGrid.rows.stream().filter(r->r.slot==null)
            .flatMap(r->r.cells.get(1).stream()).anyMatch(o->o.lesson.id.equals(exact.id)&&o.start.equals(LocalTime.of(9,0))),
            "slot edited/deleted: saved lesson moves to off-grid, time untouched");
        System.out.println("PASS: schedule-grid entrypoint prefill/add, exact duplicate-slot choice, off-grid visibility, dated/template difference, preserved times");
    }
}
