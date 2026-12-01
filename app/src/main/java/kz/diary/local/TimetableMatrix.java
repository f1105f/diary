package kz.diary.local;

import java.time.*;
import java.util.*;
import org.json.*;

final class TimetableMatrix {
    static final class Row {
        final PairSlots.Slot slot;
        final LocalTime start,end;
        final List<List<Timetable.Occurrence>> cells=new ArrayList<>();
        Row(PairSlots.Slot slot,LocalTime start,LocalTime end){
            this.slot=slot;this.start=start;this.end=end;
            for(int i=0;i<7;i++)cells.add(new ArrayList<>());
        }
        String clock(){return start.format(Timetable.CLOCK)+"–"+end.format(Timetable.CLOCK);}
    }
    final LocalDate monday;
    final ArrayList<Row> rows=new ArrayList<>();
    int slotCount;
    private TimetableMatrix(LocalDate monday){this.monday=monday;}
    private static String key(LocalTime start,LocalTime end){return start.toString()+"/"+end.toString();}
    static final class AddSelection {
        final LocalDate day;
        final LocalTime start,end;
        AddSelection(LocalDate day,LocalTime start,LocalTime end){this.day=day;this.start=start;this.end=end;}
    }
    AddSelection emptySelection(Row row,int weekday){
        if(weekday<0||weekday>6||!rows.contains(row)||!row.cells.get(weekday).isEmpty())
            throw new IllegalArgumentException("Нужно выбрать пустую ячейку расписания.");
        return new AddSelection(monday.plusDays(weekday),row.start,row.end);
    }
    static TimetableMatrix build(DiaryState state,LocalDate anyDay,boolean template)throws JSONException{
        LocalDate monday=DiaryPresentation.monday(anyDay);
        TimetableMatrix grid=new TimetableMatrix(monday);
        Map<String,Row> configured=new LinkedHashMap<>(),custom=new TreeMap<>();
        for(PairSlots.Slot s:state.slots().entries()){
            Row row=new Row(s,s.start,s.end);grid.rows.add(row);
            configured.putIfAbsent(key(s.start,s.end),row);
        }
        grid.slotCount=grid.rows.size();
        Timetable timetable=state.timetable();List<Timetable.Lesson> lessons=timetable.entries();
        Map<String,LessonExceptions.Change> changes=template?Collections.emptyMap():state.exceptions().entries();
        for(int d=0;d<7;d++){
            LocalDate date=monday.plusDays(d);
            List<Timetable.Occurrence> entries;
            if(template){
                entries=new ArrayList<>();
                for(Timetable.Lesson l:lessons)if(l.day==d+1)entries.add(new Timetable.Occurrence(l,date));
            }else entries=ScheduleDay.displayOccurrences(timetable,lessons,changes,date);
            for(Timetable.Occurrence o:entries){
                String k=key(o.start,o.end);
                Row row=configured.get(k);
                if(row==null)row=custom.computeIfAbsent(k,x->new Row(null,o.start,o.end));
                row.cells.get(d).add(o);
            }
        }
        grid.rows.addAll(custom.values());return grid;
    }
}
