package kz.diary.local;

import java.time.*;
import java.util.*;
import org.json.JSONException;

/** The phone day view never guesses a live lesson when week parity is unknown. */
final class ScheduleDay {
    enum Status { FINISHED, LIVE, NEXT, PLANNED, CANCELLED, MOVED_OUT, UNCERTAIN }
    final LocalDate date;
    final LocalDateTime now;
    final int week;
    final List<Timetable.Occurrence> lessons;
    final Timetable.Occurrence live, next, focus;
    final Map<String,Timetable.Gap> gaps;
    final boolean unknownParity;

    ScheduleDay(DiaryState state, LocalDate date, LocalDateTime now) throws JSONException {
        this.date=date;this.now=now;week=state.academicWeek(date);
        Timetable timetable=state.timetable();
        List<Timetable.Lesson> all=timetable.entries();
        Map<String,LessonExceptions.Change> changes=state.exceptions().entries();
        lessons=displayOccurrences(timetable,all,changes,date);
        boolean today=date.equals(now.toLocalDate());
        unknownParity=lessons.stream().anyMatch(o->!known(o));
        gaps=unknownParity?Collections.emptyMap():Timetable.gaps(timetable.occurrences(all,changes,date,true));
        Timetable.Occurrence running=null;
        if(today)for(Timetable.Occurrence o:lessons)
            if(!o.cancelled()&&!movedAway(o)&&known(o)&&!now.toLocalTime().isBefore(o.start)&&now.toLocalTime().isBefore(o.end)){running=o;break;}
        live=running;
        next=today?timetable.next(all,changes,now):null;
        focus=live==null?next:live;
    }

    boolean known(Timetable.Occurrence o){return o.change!=null||o.lesson.occurs(date,week);}
    private static boolean same(Timetable.Occurrence a,Timetable.Occurrence b){
        return b!=null&&a.id().equals(b.id())&&a.date.equals(b.date);
    }
    Status status(Timetable.Occurrence o){
        if(o.cancelled())return Status.CANCELLED;
        if(movedAway(o))return Status.MOVED_OUT;
        if(!known(o))return Status.UNCERTAIN;
        if(o.date.atTime(o.end).compareTo(now)<=0)return Status.FINISHED;
        if(!o.date.atTime(o.start).isAfter(now))return Status.LIVE;
        if(same(o,next))return Status.NEXT;
        return Status.PLANNED;
    }
    static boolean movedAway(Timetable.Occurrence o){
        return o.change!=null&&!o.change.cancelled&&o.date.equals(o.original)&&!o.date.equals(o.change.newDate);
    }
    static List<Timetable.Occurrence> displayOccurrences(Timetable timetable,List<Timetable.Lesson> all,
            Map<String,LessonExceptions.Change> changes,LocalDate date)throws JSONException{
        List<Timetable.Occurrence> rows=timetable.occurrences(all,changes,date,true);
        for(Timetable.Lesson l:timetable.forDate(all,date,true)){
            LessonExceptions.Change change=changes.get(l.id+"@"+date);
            if(change!=null&&!change.cancelled&&!date.equals(change.newDate))
                rows.add(new Timetable.Occurrence(l,date,date,l.start,l.end,change));
        }
        rows.sort(Comparator.comparing((Timetable.Occurrence o)->o.start).thenComparing(o->o.lesson.subject));
        return rows;
    }
    static LocalDate visibleDay(DiaryState state,LocalDate date,int direction,boolean editing,boolean includeStart)throws JSONException{
        if(editing)return date.plusDays(includeStart?0:direction);
        Timetable t=state.timetable();List<Timetable.Lesson> lessons=t.entries();
        Map<String,LessonExceptions.Change> changes=state.exceptions().entries();
        for(int i=includeStart?0:1;i<=42;i++){
            LocalDate day=date.plusDays((long)i*direction);
            if(!displayOccurrences(t,lessons,changes,day).isEmpty())return day;
        }
        return date.plusDays(includeStart?0:direction);
    }
    static int shiftDays(int span){return span==1?7:1;}
    static LocalDate monday(LocalDate date){return date.minusDays(date.getDayOfWeek().getValue()-1);}
    static LocalDate withinWeek(LocalDate selected,int index){return monday(selected).plusDays(index);}
}
