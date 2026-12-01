package kz.diary.local;

import org.json.*;
import java.time.LocalDate;
import java.util.*;

public final class CatalogTest {
    static void check(boolean v,String label){if(!v)throw new AssertionError(label);}
    static boolean has(List<WorkCatalog.Entry> items,String id){return items.stream().anyMatch(e->id.equals(e.task.id));}
    public static void main(String[] args){
        DiaryState s=new DiaryState();
        JSONObject v=PresentationTest.response();
        JSONArray subjects=v.getJSONObject("diary").getJSONArray("subjects");
        subjects.getJSONObject(0).put("colorArgb",0xff113355);
        subjects.getJSONObject(0).getJSONArray("rows").getJSONObject(0).getJSONArray("tasks")
                .getJSONObject(1).put("description","Отчёт по сетям");
        s.receive(v,null);
        List<WorkCatalog.Entry> all=WorkCatalog.all(s);
        WorkCatalog.Filter f=new WorkCatalog.Filter();
        List<WorkCatalog.Entry> available=WorkCatalog.search(all,f);
        check(available.size()==3&&has(available,PresentationTest.d)&&!has(available,PresentationTest.a),"default filters all weeks, including week 16, not only current");
        f.week=16;check(WorkCatalog.search(all,f).size()==1,"week filtering");
        f.week=0;f.query="информатика отчет СЕТЯМ";
        List<WorkCatalog.Entry> found=WorkCatalog.search(all,f);
        check(found.size()==1&&found.get(0).task.id.equals(PresentationTest.b)&&found.get(0).task.subjectColor==0xff113355,"all token search, accent equivalence, subject color");
        f.subject="Математика";check(WorkCatalog.search(all,f).isEmpty(),"subject and query combine");
        f.subject=null;f.query="";f.status=WorkCatalog.ALL;f.placement=WorkCatalog.ANY_PLACEMENT;
        check(WorkCatalog.search(all,f).size()==5,"all statuses and scheduled items searchable on request");
        f.status=3;f.placement=WorkCatalog.PLACED;
        WorkCatalog.Entry placed=WorkCatalog.search(all,f).get(0);
        check(placed.placed.equals(LocalDate.parse("2026-11-30")),"already-placed assignment found for replan");
        s.plan().schedule(placed.task.id,placed.placed,LocalDate.parse("2026-11-24"));
        List<WorkCatalog.Entry> next=WorkCatalog.all(s);
        check(WorkCatalog.search(next,f).get(0).placed.equals(LocalDate.parse("2026-11-24")),"replan uses observed date and shows local move");
        check(s.plannedDate(PresentationTest.e).equals(LocalDate.parse("2026-11-25")),"independent deadline not rewritten");
        System.out.println("PASS: all-week catalog, live query/subject/week/status/placement, visible colors, move with observed date");
    }
}
