package kz.diary.local;

import org.json.*;
import java.time.LocalDate;
import java.util.*;

public final class PresentationTest {
    static String a="aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa",b="bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb",c="cccccccc-cccc-cccc-cccc-cccccccccccc",d="dddddddd-dddd-dddd-dddd-dddddddddddd",e="eeeeeeee-eeee-eeee-eeee-eeeeeeeeeeee";
    static void check(boolean v,String label){if(!v)throw new AssertionError(label);}
    static boolean near(double x,double y){return Math.abs(x-y)<0.00001;}
    static JSONObject task(String id,int week,String status,String desc){return new JSONObject().put("id",id).put("week",week).put("status",status).put("description",desc);}
    static JSONObject row(String id,String name,int color,JSONObject... tasks){return new JSONObject().put("id",id).put("name",name).put("colorArgb",color).put("tasks",new JSONArray(Arrays.asList(tasks)));}
    static JSONObject subject(String id,String name,JSONObject... rows){return new JSONObject().put("id",id).put("name",name).put("rows",new JSONArray(Arrays.asList(rows)));}
    static JSONObject response(){
        return new JSONObject().put("revision",String.join("",Collections.nCopies(32,"ab")))
            .put("diary",new JSONObject().put("schemaVersion",1).put("weeks",16).put("subjects",new JSONArray()
                .put(subject("a","Информатика",row("p","Практика",0xff0055ff,task(a,13,"submitted","Сдано"),task(b,13,"done","Готово")),
                    row("l","Лабораторная",0xffff4400,task(c,13,"in_progress","Работаю"),task(d,16,"not_done",""))))
                .put(subject("b","Математика",row("t","Тест",0xff228833,task(e,13,"not_done","Другая работа"))))))
            .put("planning",new JSONObject().put("startDate","2026-09-01")
                .put("plannedDates",new JSONObject().put(e,"2026-11-25"))
                .put("scheduledDates",new JSONObject().put(a,"2026-11-30").put(c,"2026-11-29")).put("personalTasks",new JSONArray()));
    }
    public static void main(String[] args){
        DiaryState state=new DiaryState();state.receive(response(),null);
        List<DiaryPresentation.Row> rows=DiaryPresentation.rows(state,null,false);
        check(rows.size()==3&&rows.get(1).at(16).get(0).id.equals(d),"full semester retains off-screen week 16");
        check(DiaryPresentation.rows(state,"Математика",false).size()==1,"explicit subject filter only");
        check(DiaryPresentation.rows(state,"Информатика",true).get(0).at(13).get(0).id.equals(b),"not-submitted includes completed but unsent");
        List<DiaryPresentation.Bar> submitted=DiaryPresentation.chart(rows,0);
        check(submitted.size()==3&&submitted.get(0).tasks==5&&near(submitted.get(0).percent,20),"overall based on real canonical count, including placeholders");
        check(near(submitted.get(1).percent,25)&&near(submitted.get(1).segments.get(0).percent,25),"submitted metric and subject row-share");
        check(submitted.get(1).segments.get(0).color==0xff0055ff,"row-specific Windows color retained");
        List<DiaryPresentation.Bar> done=DiaryPresentation.chart(rows,1), readiness=DiaryPresentation.chart(rows,2);
        check(near(done.get(1).percent,50)&&near(readiness.get(1).percent,56.25),"done vs readiness weighted 0/50/75/100");
        LocalDate tue=LocalDate.parse("2026-11-24");
        check(state.academicWeek(tue)==13&&state.academicWeek(tue.plusDays(6))==14,"Monday week boundary");
        DiaryPresentation.Spread week=DiaryPresentation.spread(state,tue);
        check(week.monday.equals(LocalDate.parse("2026-11-23"))&&week.days.size()==7,"seven day page including off-screen Sunday");
        check(week.days.get(6).size()==1&&week.days.get(6).get(0).id.equals(c),"Sunday scheduled task included");
        check(week.unplanned.size()==3&&week.unplanned.stream().noneMatch(t->t.id.equals(a)),"date-free shelf excludes task moved to next week");
        check(week.days.get(2).isEmpty(),"deadline cannot schedule a task by itself");
        check(DiaryPresentation.spread(state,tue.plusWeeks(1)).days.get(0).get(0).id.equals(a),"manual date decides the agenda week, not assignment number");
        state.edit(c,"submitted",null);
        check(near(DiaryPresentation.chart(DiaryPresentation.rows(state,null,false),0).get(1).percent,50),"unconfirmed local edits reflected in chart");
        check(DiaryPresentation.chart(Collections.emptyList(),2).get(0).percent==0,"empty chart stable, not NaN");
        ExportGeometry.Size image=ExportGeometry.fit(9320,3580,12_000_000,8192);
        check(image.width>=9320*image.scale&&image.height>=3580*image.scale&&image.width<=8192
                &&image.scale<1&&image.scale>.27,"long/wide export scales both axes without cropping");
        ExportGeometry.Size small=ExportGeometry.fit(720,1920,12_000_000,8192);
        check(small.scale==1&&small.width==720&&small.height==1920,"normal weekly export not compressed");
        boolean tooLarge=false;
        try{ExportGeometry.fit(30000,50000,12_000_000,8192);}catch(IllegalArgumentException expected){tooLarge=true;}
        check(tooLarge,"huge full-table export fails explicitly rather than silently omitting content");
        System.out.println("PASS: full-semester filtered table, all three aggregate metrics, Monday transition, seven-day planning, offline overlays");
    }
}
