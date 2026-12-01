package kz.diary.local;

import org.json.*;
import java.util.*;
import java.time.LocalDate;

final class DiaryState {
    static final String[] STATUSES = {"not_done","in_progress","done","submitted"};
    static final String[] LABELS = {"Не сдано","В процессе","Сделано, но не сдано","Сделано и сдано"};
    final JSONObject data;

    DiaryState() throws JSONException {
        data = new JSONObject().put("diary", new JSONObject().put("schemaVersion",1)
                .put("weeks",0).put("subjects",new JSONArray())).put("pending",new JSONObject());
    }
    DiaryState(JSONObject data) throws JSONException {
        this.data=data;
        data.getJSONObject("diary");data.getJSONObject("pending");
    }
    DiaryState copy() throws JSONException { return new DiaryState(new JSONObject(data.toString())); }
    JSONObject queue() throws JSONException { return data.getJSONObject("pending"); }
    PairSlots slots(){return new PairSlots(this);}
    LessonExceptions exceptions(){return new LessonExceptions(this);}
    Timetable timetable(){return new Timetable(this);}
    PlanState plan(){return new PlanState(this);}
    JSONObject diary() throws JSONException { return data.getJSONObject("diary"); }
    Pairing pairing() throws JSONException {
        JSONObject p=data.optJSONObject("pairing");
        return p==null?null:new Pairing(p.getString("host"),p.getInt("port"),p.getString("pin"),p.getString("token"));
    }
    void pair(Pairing p) throws JSONException {
        Pairing old=pairing();
        if (old!=null && !old.pin.equals(p.pin)) {
            if(queue().length()!=0||plan().pending().length()!=0||timetable().pending().length()!=0||exceptions().pending().length()!=0||slots().pending()!=null) throw new IllegalStateException("Есть несинхронизированные правки. Верни подключение к прежнему ПК и синхронизируй их перед сменой.");
            data.put("diary",new DiaryState().diary());data.remove("revision");data.remove("lastSync");data.remove("planning");data.remove(PlanState.QUEUE);data.remove(Timetable.QUEUE);data.remove(LessonExceptions.QUEUE);data.remove(PairSlots.QUEUE);
        }
        data.put("pairing",new JSONObject().put("host",p.host).put("port",p.port).put("pin",p.pin).put("token",p.token));
    }
    static final class Task {
        final String id,subject,row,rowKey,description,status,conflict;
        final int week,rowColor,subjectColor;
        final boolean pending;
        Task(JSONObject t,String subject,String row,String rowKey,int rowColor,int subjectColor,JSONObject edit) throws JSONException {
            this.id=t.getString("id").toLowerCase(Locale.ROOT);this.subject=subject;this.row=row;this.rowKey=rowKey;this.rowColor=rowColor;this.subjectColor=subjectColor;
            week=t.getInt("week");
            description=edit!=null&&edit.has("description")?edit.getString("description"):t.getString("description");
            status=edit!=null&&edit.has("status")?edit.getString("status"):t.getString("status");
            conflict=edit==null?"":edit.optString("issue","");pending=edit!=null;
        }
    }
    interface TaskVisitor { void read(JSONObject task,String subject,String row,String rowKey,int rowColor,int subjectColor) throws JSONException; }
    void each(TaskVisitor visitor) throws JSONException {
        JSONArray subjects=diary().getJSONArray("subjects");
        for (int i=0;i<subjects.length();i++) {
            JSONObject s=subjects.getJSONObject(i);
            JSONArray rows=s.optJSONArray("rows"); if (rows==null) continue;
            for (int j=0;j<rows.length();j++) {
                JSONObject r=rows.getJSONObject(j);
                JSONArray tasks=r.optJSONArray("tasks"); if (tasks==null) continue;
                for(int k=0;k<tasks.length();k++)
                    visitor.read(tasks.getJSONObject(k),s.getString("name"),r.getString("name"),s.optString("id","subject"+i)+"/"+r.optString("id","row"+j),r.optInt("colorArgb",0xff3167c9),s.optInt("colorArgb",0xff3167c9));
            }
        }
    }
    LinkedHashSet<String> subjects() throws JSONException {
        LinkedHashSet<String> names = new LinkedHashSet<>();
        JSONArray a=diary().getJSONArray("subjects");
        for(int i=0;i<a.length();i++) names.add(a.getJSONObject(i).getString("name"));
        return names;
    }
    List<Task> tasks() throws JSONException {
        ArrayList<Task> list=new ArrayList<>();
        JSONObject q=queue();
        each((t,s,r,key,color,subjectColor)->list.add(new Task(t,s,r,key,color,subjectColor,q.optJSONObject(t.getString("id").toLowerCase(Locale.ROOT)))));
        return list;
    }
    JSONObject find(String id) throws JSONException {
        final JSONObject[] one={null};
        each((t,s,r,key,color,subjectColor)->{if (id.equalsIgnoreCase(t.getString("id"))) one[0]=t;}); return one[0];
    }
    void edit(String id,String status,String description) throws JSONException {
        editSeen(id,status,description,null,null);
    }
    void editSeen(String id,String status,String description,String seenStatus,String seenDescription) throws JSONException {
        JSONObject source=find(id);
        if(source==null) throw new IllegalStateException("Этой работы больше нет на ПК.");
        JSONObject q=queue();
        JSONObject entry=q.optJSONObject(id);
        if(entry==null) entry=new JSONObject().put("id",id);
        if(entry.has("issue")) throw new IllegalStateException("Сначала разреши конфликт правок.");
        if(status!=null) {
            if(!Arrays.asList(STATUSES).contains(status)) throw new IllegalArgumentException("Неизвестный статус.");
            editField(entry,source,"status","baseStatus",status,seenStatus);
        }
        if(description!=null) {
            if(description.length()>2000) throw new IllegalArgumentException("Текст не должен превышать 2000 символов.");
            editField(entry,source,"description","baseDescription",description,seenDescription);
        }
        if(entry.has("status")||entry.has("description")) {
            if(!q.has(id)&&q.length()>=1000) throw new IllegalStateException("Нужно синхронизировать накопившиеся правки.");
            q.put(id,entry);
        } else q.remove(id);
    }
    private static void editField(JSONObject e,JSONObject latest,String field,String base,String value,String observed) throws JSONException {
        String original=e.has(base)?e.getString(base):(observed==null?latest.getString(field):observed);
        if(original.equals(value)) {e.remove(field);e.remove(base);}
        else e.put(field,value).put(base,original);
    }
    void resolve(String id,boolean keepPhone) throws JSONException {
        JSONObject q=queue(), edit=q.getJSONObject(id);
        if(!keepPhone){q.remove(id);return;}
        JSONObject latest=find(id);
        if (latest==null) throw new IllegalStateException("Работа удалена на ПК. Текст правки можно сохранить вручную, но отправить её нельзя.");
        String status=edit.has("status")?edit.getString("status"):null;
        String desc=edit.has("description")?edit.getString("description"):null;
        q.remove(id);edit(id,status,desc);
    }
    JSONArray batch() throws JSONException {
        JSONArray batch=new JSONArray();
        JSONObject q=queue();
        Iterator<String> ids=q.keys();
        while(ids.hasNext()&&batch.length()<50) {
            JSONObject edit=q.getJSONObject(ids.next());
            if(!edit.has("issue"))batch.put(new JSONObject(edit.toString()));
        }
        return batch;
    }
    void receive(JSONObject response,JSONArray sent) throws JSONException {
        String revision=response.getString("revision");
        if(!revision.matches("[0-9A-Fa-f]{64}")) throw new JSONException("Invalid revision");
        JSONObject diary=response.getJSONObject("diary");
        if(diary.getInt("schemaVersion")!=1 || diary.getInt("weeks")<0) throw new JSONException("Incompatible diary schema");
        diary.getJSONArray("subjects");
        if(sent!=null) {
            JSONArray results=response.getJSONArray("results");
            if(results.length()!=sent.length()) throw new JSONException("Incomplete results");
            HashSet<String> seen=new HashSet<>();
            for(int i=0;i<sent.length();i++)seen.add(sent.getJSONObject(i).getString("id"));
            for(int i=0;i<results.length();i++){
                JSONObject result=results.getJSONObject(i);
                String id=result.getString("id").toLowerCase(Locale.ROOT);
                if (!seen.remove(id))throw new JSONException("Unexpected edit result");
                switch(result.getString("status")){
                    case "applied": queue().remove(id);break;
                    case "conflict": case "missing": queue().getJSONObject(id).put("issue",result.getString("status"));break;
                    default: throw new JSONException("Unknown edit result");
                }
            }
        }
        data.put("diary",diary).put("revision",revision).put("lastSync",System.currentTimeMillis());
        JSONObject planning=response.optJSONObject("planning");
        if(planning!=null)data.put("planning",planning);else data.remove("planning");
        // Validate task structure before letting a bad response overwrite the durable cache.
        tasks();
    }
    private static LocalDate date(String value){
        if(value==null||!value.matches("[0-9]{4}-[0-9]{2}-[0-9]{2}"))return null;
        try{return LocalDate.parse(value);}catch(java.time.DateTimeException e){return null;}
    }
    int academicWeek(LocalDate today){
        return DiaryPresentation.week(startDate(),today);
    }
    LocalDate startDate(){
        JSONObject plan=data.optJSONObject("planning");
        return plan==null?null:date(plan.optString("startDate"));
    }
    LocalDate plannedDate(String id){
        JSONObject plan=data.optJSONObject("planning");
        JSONObject dates=plan==null?null:plan.optJSONObject("plannedDates");
        return dates==null?null:date(dates.optString(id));
    }
    static int statusIndex(String status){int i=Arrays.asList(STATUSES).indexOf(status);return Math.max(0,i);}
}
