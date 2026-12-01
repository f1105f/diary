package kz.diary.local;

import java.time.LocalDate;
import java.util.*;
import org.json.*;

final class WorkCatalog {
    static final int UNSUBMITTED=-2, ALL=-1, AVAILABLE=0, ANY_PLACEMENT=1, PLACED=2;
    static final class Entry{
        final DiaryState.Task task;
        final LocalDate placed, deadline;
        Entry(DiaryState.Task t,LocalDate placed,LocalDate deadline){task=t;this.placed=placed;this.deadline=deadline;}
        String title(){return task.row.trim().isEmpty()?"Учебная работа":task.row;}
    }
    static final class Filter{
        String query="",subject=null;
        int week=0,status=UNSUBMITTED,placement=AVAILABLE;
    }
    static List<Entry> all(DiaryState diary)throws JSONException{
        ArrayList<Entry> items=new ArrayList<>();
        for(DiaryState.Task t:diary.tasks())items.add(new Entry(t,diary.plan().scheduled(t.id),diary.plannedDate(t.id)));
        items.sort(Comparator.comparingInt((Entry e)->e.task.week).thenComparing(e->e.task.subject).thenComparing(Entry::title));
        return items;
    }
    static List<Entry> search(List<Entry> source,Filter f){
        ArrayList<Entry> result=new ArrayList<>();
        String[] tokens=norm(f.query).trim().split("\\s+");
        for(Entry e:source){
            DiaryState.Task t=e.task;
            if(f.subject!=null&&!f.subject.equals(t.subject))continue;
            if(f.week!=0&&t.week!=f.week)continue;
            if(f.status==UNSUBMITTED&&"submitted".equals(t.status))continue;
            if(f.status>=0&&!DiaryState.STATUSES[f.status].equals(t.status))continue;
            if((f.placement==AVAILABLE&&e.placed!=null)||(f.placement==PLACED&&e.placed==null))continue;
            String content=norm(t.subject+" "+e.title()+" "+t.description+" неделя "+t.week);
            boolean matches=true;for(String token:tokens)if(!content.contains(token)){matches=false;break;}
            if(matches)result.add(e);
        }
        return result;
    }
    private static String norm(String value){return value.toLowerCase(DiaryPresentation.RU).replace('ё','е');}
    private WorkCatalog(){}
}
