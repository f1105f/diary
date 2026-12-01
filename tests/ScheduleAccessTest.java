package kz.diary.local;

import java.time.*;
import org.json.*;

public final class ScheduleAccessTest {
    static void check(boolean yes,String label){if(!yes)throw new AssertionError(label);}
    public static void main(String[] args){
        DiaryState s=new DiaryState();
        JSONObject response=TimetableTest.response();
        PairSlots.Slot slot=new PairSlots.Slot(TimetableTest.ONE,1,LocalTime.of(9,0),LocalTime.of(9,50));
        response.getJSONObject("planning").put("timetableSlots",new JSONArray().put(slot.json()));
        s.receive(response,null);
        TimetableMatrix grid=TimetableMatrix.build(s,MatrixTest.TUE,false);
        TimetableMatrix.Row row=grid.rows.get(0);
        boolean editing=false;
        check(row.cells.get(1).isEmpty()&&ScheduleAccess.tap(editing,false,false)==ScheduleAccess.Tap.NONE,"fresh view: empty cell is blank/non-clickable");
        check(ScheduleAccess.tap(editing,false,true)==ScheduleAccess.Tap.DETAILS,"occupied view opens details, not edit");
        editing=true;
        check(ScheduleAccess.showEmptyAction(editing,false,row.cells.get(1).isEmpty()),"explicit editor enables empty-cell listener");
        TimetableMatrix.AddSelection selection=grid.emptySelection(row,1);
        Timetable.Lesson lesson=new Timetable.Lesson(TimetableTest.TWO,selection.day.getDayOfWeek().getValue(),selection.start,selection.end,"Тест","","","","","all");
        s.timetable().stage(lesson.id,null,lesson);
        TimetableMatrix updated=TimetableMatrix.build(s,MatrixTest.TUE,false);
        check(updated.rows.get(0).cells.get(1).get(0).lesson.id.equals(lesson.id),"selected editor cell saves in correct slot");
        check(ScheduleAccess.tap(editing,false,true)==ScheduleAccess.Tap.EDIT,"editor gates lesson/time changes");
        editing=false;
        check(ScheduleAccess.tap(editing,false,true)==ScheduleAccess.Tap.DETAILS&&!ScheduleAccess.showEmptyAction(editing,false,true),"Done restores read-only blank gaps");
        check(ScheduleAccess.tap(true,true,true)==ScheduleAccess.Tap.NONE&&!ScheduleAccess.showEmptyAction(true,true,true),"export has no editing artifacts");
        for(int width:new int[]{240,260,280,320,360}){
            check(ScheduleAccess.railWidth(width,false)+ScheduleAccess.dayWidth(width,false)+64<=width,"rail and first day fit "+width);
        }
        System.out.println("PASS: schedule view → editor → exact empty-cell add → Done restores read-only; narrow first-day width/export");
    }
}
