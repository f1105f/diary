package kz.diary.local;

import org.json.*;
import java.util.*;

public final class StateTest {
    static String a="aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa", b="bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb";
    static String rev=repeat("ab",32);
    static String repeat(String s,int n){return String.join("",Collections.nCopies(n,s));}
    static void check(boolean yes,String fact){if(!yes)throw new AssertionError(fact);}
    static JSONObject task(String id,String desc,String status){return new JSONObject().put("id",id).put("week",1).put("description",desc).put("status",status);}
    static JSONObject response(JSONObject...tasks){
        JSONObject row = new JSONObject().put("name","Практика").put("tasks",new JSONArray(Arrays.asList(tasks)));
        JSONObject subject = new JSONObject().put("name","Программирование").put("rows",new JSONArray().put(row));
        return new JSONObject().put("revision",rev).put("diary",
                new JSONObject().put("schemaVersion",1).put("weeks",16).put("subjects",new JSONArray().put(subject)));
    }
    static JSONObject result(String id,String status){return new JSONObject().put("id",id).put("status",status);}
    static Pairing pair(String ip,String hex){return new Pairing(ip,45831,repeat(hex,32),repeat("Y",43));}
    public static void main(String[] args){
        check(Pairing.privateIpv4("10.0.2.2")&&Pairing.privateIpv4("172.16.0.1")&&Pairing.privateIpv4("192.168.1.9"),"accept only usual LAN");
        check(!Pairing.privateIpv4("172.32.0.1")&&!Pairing.privateIpv4("192.168.01.9")&&!Pairing.privateIpv4("127.0.0.1")&&!Pairing.privateIpv4("8.8.8.8"),"public/ambiguous hosts rejected");
        Pairing imported=Pairing.parse(" diarylan://192.168.1.9:45831?pin="+repeat("AB",32)+"&token="+repeat("Y",43)+" ");
        check(imported.host.equals("192.168.1.9")&&imported.pin.equals(repeat("ab",32)),"pairing text imports exact host and SHA-256");
        boolean external=false;
        try{Pairing.parse("diarylan://8.8.8.8:45831?pin="+repeat("ab",32)+"&token="+repeat("Y",43));}
        catch(IllegalArgumentException expected){external=true;}
        check(external,"pairing text cannot bypass network restrictions");
        DiaryState s = new DiaryState();
        s.pair(pair("192.168.1.9","ab"));
        s.receive(response(task(a,"Локальная задача","not_done"),task(b,"Вторая","not_done")),null);
        s.editSeen(a,"done",null,"not_done",null);
        s.editSeen(a,null,"Правка с телефона",null,"Локальная задача");
        s.edit(b,"done",null);
        s = new DiaryState(new JSONObject(s.data.toString())); // simulate restart with network/PC down
        check(s.queue().length()==2 && s.tasks().get(0).description.equals("Правка с телефона") && s.tasks().get(0).status.equals("done"),"offline restart preserves view and queue");
        check(s.batch().length()==2&&s.batch().getJSONObject(0).has("id"),"batch contains both IDs");
        s.pair(pair("192.168.1.15","ab"));
        check(s.queue().length()==2,"DHCP IP change preserves edits");
        boolean refused=false;
        try{s.pair(pair("192.168.1.20","cd"));}catch(IllegalStateException expected){refused=true;}
        check(refused&&s.pairing().host.equals("192.168.1.15")&&s.queue().length()==2,"different certificate can't receive old edits");
        // PC changed description while phone changed status and description, but PC applied the other task.
        JSONArray sent=s.batch();
        s.receive(response(task(a,"Правка с ПК","not_done"),task(b,"Вторая","done"))
                .put("results",new JSONArray().put(result(b,"applied")).put(result(a,"conflict"))),sent);
        check(s.queue().length()==1 && s.batch().length()==0 && s.tasks().get(0).description.equals("Правка с телефона"),"applied edit cleared; conflict remains visible and unsent");
        s.resolve(a,true);
        JSONObject retry=s.batch().getJSONObject(0);
        check(retry.getString("baseDescription").equals("Правка с ПК")&&retry.getString("description").equals("Правка с телефона"),"explicit keep-phone rebases from reviewed PC value");
        s.receive(response(task(a,"Правка с телефона","done"),task(b,"Вторая","done"))
                .put("results",new JSONArray().put(result(a,"applied"))),s.batch());
        check(s.queue().length()==0 && s.tasks().get(0).status.equals("done"),"matched reply confirms local edit on PC");
        s.receive(response(task(a,"Новый текст ПК","done")),null);
        s.editSeen(a,null,"Другой текст",null,"Правка с телефона");
        check(s.batch().getJSONObject(0).getString("baseDescription").equals("Правка с телефона"),"stale editor doesn't silently use newer PC text as its base");
        s.receive(response().put("results",new JSONArray().put(result(a,"missing"))),s.batch());
        check(s.tasks().isEmpty() && s.queue().getJSONObject(a).getString("description").equals("Другой текст"),"deleted task keeps pending text for recovery");
        s.resolve(a,false);s.pair(pair("192.168.1.20","cd"));
        check(s.queue().length()==0&&s.diary().getInt("weeks")==0,"explicitly resolved cache can be re-paired");
        s.receive(response(task(a,"План", "done")).put("planning",new JSONObject().put("startDate","2026-09-01")
                .put("plannedDates",new JSONObject().put(a,"2026-09-12"))),null);
        check(s.academicWeek(java.time.LocalDate.parse("2026-08-31"))==0&&s.academicWeek(java.time.LocalDate.parse("2026-09-01"))==1
                &&s.academicWeek(java.time.LocalDate.parse("2026-09-07"))==2
                &&s.academicWeek(java.time.LocalDate.parse("2026-11-24"))==13
                &&s.academicWeek(java.time.LocalDate.parse("2026-11-30"))==14,"real academic weeks align to Monday; a late start does not begin early");
        check(s.plannedDate(a).equals(java.time.LocalDate.parse("2026-09-12")),"read-only plan metadata");
        s.receive(response(task(a,"План", "done")),null);
        check(s.academicWeek(java.time.LocalDate.now())==-1&&s.plannedDate(a)==null,"older Windows protocol still syncs safely");
        System.out.println("PASS: LAN filtering, offline restore, CAS, conflict/deletion, confirmation and re-pairing");
    }
}
