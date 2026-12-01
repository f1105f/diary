package kz.diary.local;

import java.time.*;
import java.time.temporal.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import org.json.*;

final class DiaryPresentation {
    static final String[] MODES={"Таблица","Диаграмма","Ежедневник","Расписание"};
    static final String[] METRICS={"Сдано","Выполнено","Готовность"};
    static final Locale RU=new Locale("ru");
    static final DateTimeFormatter DAY=DateTimeFormatter.ofPattern("d MMMM",RU);
    static final DateTimeFormatter SHORT=DateTimeFormatter.ofPattern("d MMM",RU);
    static final DateTimeFormatter DAY_NAME=DateTimeFormatter.ofPattern("EEEE",RU);
    static int week(LocalDate start,LocalDate day){
        if(start==null)return -1;
        if(day.isBefore(start))return 0;
        return 1+(int)(ChronoUnit.DAYS.between(monday(start),day)/7);
    }
    static LocalDate monday(LocalDate date){return date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));}
    static String weekTitle(DiaryState s,LocalDate monday){
        int n=week(s.startDate(),monday.plusDays(6));
        return (n>0?"Неделя "+n:"Неделя")+"  ·  "+monday.format(SHORT)+" – "+monday.plusDays(6).format(SHORT);
    }
    static final class Row{
        final String subject,name;
        final int color;
        final LinkedHashMap<Integer,List<DiaryState.Task>> cells=new LinkedHashMap<>();
        Row(String subject,String name,int color){this.subject=subject;this.name=name;this.color=color;}
        void add(DiaryState.Task t){cells.computeIfAbsent(t.week,w->new ArrayList<>()).add(t);}
        List<DiaryState.Task> at(int week){List<DiaryState.Task> found=cells.get(week);return found==null?Collections.emptyList():found;}
    }
    static List<Row> rows(DiaryState state,String subject,boolean onlyOpen)throws JSONException{
        List<DiaryState.Task> tasks=state.tasks();
        LinkedHashMap<String,Row> result=new LinkedHashMap<>();
        for(DiaryState.Task t:tasks){
            if(subject!=null&&!subject.equals(t.subject))continue;
            Row r=result.computeIfAbsent(t.rowKey,k->new Row(t.subject,t.row,t.rowColor));
            if(!onlyOpen || !"submitted".equals(t.status) || !t.conflict.isEmpty())r.add(t);
        }
        if(onlyOpen)result.values().removeIf(r->r.cells.isEmpty());
        return new ArrayList<>(result.values());
    }
    static final class Segment {
        final String name;
        final int color;
        final double percent;
        Segment(String name,int color,double percent){this.name=name;this.color=color;this.percent=percent;}
    }
    static final class Bar {
        final String title;final int tasks;
        final List<Segment> segments=new ArrayList<>();
        double percent;
        Bar(String title,int tasks){this.title=title;this.tasks=tasks;}
        void add(String label,int color,long sum){double p=tasks==0?0:(double)sum/tasks;segments.add(new Segment(label,color,p));percent+=p;}
    }
    static List<Bar> chart(List<Row> rows,int metric){
        LinkedHashMap<String,List<Row>> bySubject=new LinkedHashMap<>();
        int overallCount=0;long totalWeight=0;
        for(Row r:rows){
            bySubject.computeIfAbsent(r.subject,k->new ArrayList<>()).add(r);
            overallCount+=rowCount(r);totalWeight+=rowWeight(r,metric);
        }
        List<Bar> bars=new ArrayList<>();
        Bar overall=new Bar("Общий",overallCount);
        overall.add("Общий",0xff3167c9,totalWeight);bars.add(overall);
        for(Map.Entry<String,List<Row>> entry:bySubject.entrySet()){
            int count=0;for(Row r:entry.getValue())count+=rowCount(r);
            Bar bar=new Bar(entry.getKey(),count);
            for(Row r:entry.getValue())bar.add(r.name,r.color,rowWeight(r,metric));
            bars.add(bar);
        }
        return bars;
    }
    static int rowCount(Row r){
        int n=0;for(List<DiaryState.Task> tasks:r.cells.values())n+=tasks.size();return n;
    }
    static long rowWeight(Row r,int metric){
        long n=0;for(List<DiaryState.Task> tasks:r.cells.values())for(DiaryState.Task t:tasks)n+=weight(t.status,metric);return n;
    }
    static int weight(String status,int metric){
        if("submitted".equals(status))return 100;
        if("done".equals(status))return metric==0?0:metric==1?100:75;
        return metric==2&&"in_progress".equals(status)?50:0;
    }
    static final class Spread{
        final LocalDate monday;
        final List<List<DiaryState.Task>> days=new ArrayList<>();
        final List<List<PlanState.Personal>> personals=new ArrayList<>();
        final List<DiaryState.Task> unplanned=new ArrayList<>();
        Spread(LocalDate monday){this.monday=monday;for(int i=0;i<7;i++){days.add(new ArrayList<>());personals.add(new ArrayList<>());}}
    }
    static Spread spread(DiaryState state,LocalDate day)throws JSONException{
        LocalDate start=monday(day);
        Spread out=new Spread(start);int period=week(state.startDate(),start.plusDays(6));
        for(DiaryState.Task t:state.tasks()){
            LocalDate scheduled=state.plan().scheduled(t.id);
            if(scheduled!=null){
                long offset=ChronoUnit.DAYS.between(start,scheduled);
                if(offset>=0&&offset<7)out.days.get((int)offset).add(t);
            }else if(!"submitted".equals(t.status))out.unplanned.add(t);
        }
        if(period>0)out.unplanned.sort(Comparator.comparingInt(t->t.week==period?0:1));
        for(PlanState.Personal personal:state.plan().personal()){
            long offset=ChronoUnit.DAYS.between(start,personal.date);
            if(offset>=0&&offset<7)out.personals.get((int)offset).add(personal);
        }
        return out;
    }
    private DiaryPresentation(){}
}
