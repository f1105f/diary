package kz.diary.local;

import org.json.*;
import java.time.*;
import java.util.*;

public final class PlanTest {
    static final String WORK=PresentationTest.a;
    static final String PERSONAL="ffffffff-ffff-ffff-ffff-ffffffffffff";
    static final LocalDate MON=LocalDate.parse("2026-11-23"), TUE=MON.plusDays(1), THU=MON.plusDays(3);
    static void check(boolean yes,String label){if(!yes)throw new AssertionError(label);}
    static JSONObject server(LocalDate scheduled,PlanState.Personal p){
        JSONObject result=PresentationTest.response(), planning=result.getJSONObject("planning");
        JSONObject dates=new JSONObject();
        if(scheduled!=null)dates.put(WORK,scheduled.toString());
        planning.put("scheduledDates",dates).put("personalTasks",p==null?new JSONArray():new JSONArray().put(p.json()));
        planning.put("plannedDates",new JSONObject().put(WORK,MON.plusDays(6).toString()));
        return result;
    }
    static JSONObject result(String id,String status){return new JSONObject().put("id",id).put("status",status);}
    public static void main(String[] args){
        DiaryState state=new DiaryState();
        JSONObject legacy=server(null,null);
        legacy.getJSONObject("planning").remove("scheduledDates");
        legacy.getJSONObject("planning").remove("personalTasks");
        state.receive(legacy,null);
        check(!state.plan().supported()&&state.plannedDate(WORK).equals(MON.plusDays(6))&&state.plan().scheduled(WORK)==null,"preserve v2 deadline, never turn it into personal plan");
        PlanState.Personal custom=new PlanState.Personal(PERSONAL,TUE,"Перечитать лекцию",false);
        state.plan().personal(PERSONAL,null,custom);
        state.plan().schedule(WORK,null,TUE);
        state.plan().schedule(WORK,TUE,THU);
        state=new DiaryState(new JSONObject(state.data.toString()));
        check(state.plan().scheduled(WORK).equals(THU)&&state.plan().personal(PERSONAL).title.equals(custom.title),"offline changes survive restarts");
        check(state.plan().pending().getJSONObject("schedule/"+WORK).isNull("baseDate"),"moving pending slot keeps original CAS base");
        JSONObject upgrade=server(null,null);
        state.receive(upgrade,null);
        check(state.plan().supported()&&state.plan().scheduled(WORK).equals(THU),"Windows upgrade must retain local planner queue");
        JSONArray sent=state.plan().batch();check(sent.length()==2,"separate schedule and personal operations");
        JSONObject mixed=server(MON,custom).put("results",new JSONArray().put(result(WORK,"conflict")).put(result(PERSONAL,"applied")));
        state.receive(mixed,null);state.plan().ack(mixed,sent);
        check(state.plan().pending().length()==1&&state.plan().batch().length()==0&&state.plan().scheduled(WORK).equals(THU),"conflict is retained as phone override but not retried blindly");
        state.plan().resolve(PlanState.SCHEDULE,WORK,true);
        check(state.plan().batch().getJSONObject(0).getString("baseDate").equals(MON.toString()),"explicit conflict rebase to read current PC state");
        sent=state.plan().batch();
        JSONObject ack=server(THU,custom).put("results",new JSONArray().put(result(WORK,"applied")));
        state.receive(ack,null);state.plan().ack(ack,sent);
        check(state.plan().pending().length()==0&&state.plan().scheduled(WORK).equals(THU),"clear only acknowledged change");
        check(DiaryPresentation.spread(state,MON).days.get(3).get(0).id.equals(WORK)&&DiaryPresentation.spread(state,MON).personals.get(1).get(0).id.equals(PERSONAL),"week has placed commitments and independent personal text");
        state.plan().schedule(WORK,THU,null);
        check(state.plan().scheduled(WORK)==null&&state.plannedDate(WORK).equals(MON.plusDays(6)),"unplan does not delete or move deadline");
        PlanState.Personal checked=custom.toggle().move(THU);
        state.plan().personal(PERSONAL,custom,checked);
        check(state.plan().personal(PERSONAL).done&&state.plan().personal(PERSONAL).date.equals(THU),"personal completion survives moving");
        state.plan().personal(PERSONAL,checked,null);
        check(state.plan().personal(PERSONAL)==null&&state.plan().pending().getJSONObject("personal/"+PERSONAL).isNull("task"),"personal deletion staged as explicit null");
        check(state.find(WORK)!=null,"unplanning never deletes canonical diary row");
        System.out.println("PASS: v2 deadline isolation, offline planner restore, move/remove, version route, CAS conflict/ACK, personal completion");
    }
}
