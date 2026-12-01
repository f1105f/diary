package kz.diary.local;

import java.time.*;
import org.json.*;

public final class ScheduleDayTest {
    private static void check(boolean ok,String what){if(!ok)throw new AssertionError(what);}
    public static void main(String[] args) {
        LocalDate date=ExceptionTest.THU;
        Timetable.Lesson first=ExceptionTest.l(TimetableTest.ONE,"09:45","10:35");
        Timetable.Lesson middle=ExceptionTest.l(TimetableTest.TWO,"10:45","11:35");
        Timetable.Lesson last=ExceptionTest.l(TimetableTest.THREE,"12:10","13:00");
        DiaryState state=new DiaryState();
        LessonExceptions.Change cancel=new LessonExceptions.Change(middle.id,date,true,null,null,null);
        state.receive(ExceptionTest.response(new Timetable.Lesson[]{first,middle,last},cancel),null);
        check(ScheduleDay.visibleDay(state,date.minusDays(2),1,false,false).equals(date),"day navigation skips empty dates");
        check(ScheduleDay.visibleDay(state,date.minusDays(2),1,true,false).equals(date.minusDays(1)),"editor still visits empty dates");
        DiaryState relocated=new DiaryState();
        LessonExceptions.Change move=new LessonExceptions.Change(first.id,date,false,date.plusDays(1),LocalTime.of(15,0),LocalTime.of(15,50));
        relocated.receive(ExceptionTest.response(new Timetable.Lesson[]{first},move),null);
        ScheduleDay origin=new ScheduleDay(relocated,date,date.atTime(9,52));
        check(origin.lessons.size()==1&&origin.status(origin.lessons.get(0))==ScheduleDay.Status.MOVED_OUT&&origin.live==null,"moved-away notice keeps origin visible but not live");
        ScheduleDay running=new ScheduleDay(state,date,date.atTime(9,45));
        check(running.focus.lesson.id.equals(first.id),"at start the current lesson wins");
        check(running.status(running.lessons.get(0))==ScheduleDay.Status.LIVE,"inclusive start");
        check(running.status(running.lessons.get(1))==ScheduleDay.Status.CANCELLED,"cancelled classes cannot become next");
        check(running.status(running.lessons.get(2))==ScheduleDay.Status.NEXT,"future confirmed lesson is next");
        check(running.gaps.get(last.id+"@"+date).minutes()==95,"gap crosses cancelled class");
        ScheduleDay gap=new ScheduleDay(state,date,date.atTime(10,35));
        check(gap.live==null&&gap.focus.lesson.id.equals(last.id),"at end show next, not the finished lesson");
        check(gap.status(gap.lessons.get(0))==ScheduleDay.Status.FINISHED,"exclusive end");
        ScheduleDay past=new ScheduleDay(state,date.minusWeeks(1),date.atTime(10,35));
        check(past.focus==null&&past.status(past.lessons.get(0))==ScheduleDay.Status.FINISHED,"browsing past does not show today's hero");
        ScheduleDay future=new ScheduleDay(state,date.plusWeeks(1),date.atTime(10,35));
        check(future.focus==null&&future.status(future.lessons.get(0))==ScheduleDay.Status.PLANNED,"browsing future keeps focus on selected date");
        ScheduleDay empty=new ScheduleDay(state,date.plusDays(1),date.plusDays(1).atTime(1,0));
        check(empty.lessons.isEmpty()&&empty.focus!=null&&empty.focus.date.isAfter(empty.date),"free day still surfaces next date");
        Timetable.Lesson odd=new Timetable.Lesson(first.id,first.day,first.start,first.end,"Нечётная", "","","","","odd");
        JSONObject unknown=ExceptionTest.response(new Timetable.Lesson[]{odd});
        unknown.getJSONObject("planning").remove("startDate");
        state=new DiaryState();state.receive(unknown,null);
        ScheduleDay uncertain=new ScheduleDay(state,date,date.atTime(10,0));
        check(uncertain.unknownParity&&uncertain.focus==null&&uncertain.gaps.isEmpty(),"unknown parity does not produce a fake live class or gap");
        check(uncertain.status(uncertain.lessons.get(0))==ScheduleDay.Status.UNCERTAIN,"unknown repeated class stays visible with warning");
        check(ScheduleDay.shiftDays(0)==1&&ScheduleDay.shiftDays(1)==7,"navigation steps match view mode");
        check(ScheduleDay.withinWeek(date,0).getDayOfWeek()==DayOfWeek.MONDAY&&ScheduleDay.withinWeek(date,6).getDayOfWeek()==DayOfWeek.SUNDAY,"7 day keys from Monday and Sunday");
        System.out.println("PASS: phone day focus, boundary times, first future pair, cancellations, gaps, unknown parity and navigation");
    }
}
