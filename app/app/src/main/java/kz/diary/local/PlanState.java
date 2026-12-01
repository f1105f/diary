package kz.diary.local;

import java.time.LocalDate;
import java.util.*;
import org.json.*;

final class PlanState {
    static final String SCHEDULE="schedule",PERSONAL="personal",QUEUE="planPending";
    final DiaryState state;
    PlanState(DiaryState state){this.state=state;}
    JSONObject pending() throws JSONException{
        JSONObject q=state.data.optJSONObject(QUEUE);
        if(q==null){q=new JSONObject();state.data.put(QUEUE,q);}
        return q;
    }
    boolean supported(){
        JSONObject p=state.data.optJSONObject("planning");
        return p!=null&&(p.optJSONObject("scheduledDates")!=null||p.optJSONArray("personalTasks")!=null);
    }
    private static String key(String kind,String id){return kind+"/"+id;}
    static final class Personal {
        final String id,title;
        final LocalDate date;
        final boolean done;
        Personal(String id,LocalDate date,String title,boolean done){
            this.id=canonical(id);this.date=date;this.title=title.trim();this.done=done;
            if(this.title.isEmpty()||this.title.length()>160)throw new IllegalArgumentException("Введи название до 160 символов.");
            if(date==null||date.getYear()<2000||date.getYear()>2099)throw new IllegalArgumentException("Дата за пределами 2000–2099.");
        }
        static Personal read(JSONObject task)throws JSONException{
            return new Personal(task.getString("id"),LocalDate.parse(task.getString("date")),task.getString("title"),task.getBoolean("done"));
        }
        JSONObject json()throws JSONException{return new JSONObject().put("id",id).put("date",date.toString()).put("title",title).put("done",done);}
        Personal move(LocalDate day){return new Personal(id,day,title,done);}
        Personal toggle(){return new Personal(id,date,title,!done);}
    }
    private static String canonical(String id){
        String lower=id.toLowerCase(Locale.ROOT);
        if(!lower.matches("[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}"))throw new IllegalArgumentException("Неизвестный идентификатор записи.");
        return lower;
    }
    private Map<String,Personal> rawPersonal()throws JSONException{
        LinkedHashMap<String,Personal> out=new LinkedHashMap<>();
        JSONObject p=state.data.optJSONObject("planning");
        JSONArray a=p==null?null:p.optJSONArray("personalTasks");
        if(a!=null)for(int i=0;i<a.length();i++){
            Personal item=Personal.read(a.getJSONObject(i));out.put(item.id,item);
        }
        return out;
    }
    List<Personal> personal()throws JSONException{
        Map<String,Personal> result=rawPersonal();JSONObject q=pending();
        for(Iterator<String> ids=q.keys();ids.hasNext();){
            JSONObject entry=q.getJSONObject(ids.next());
            if(!PERSONAL.equals(entry.getString("kind")))continue;
            String id=entry.getString("id");JSONObject desired=entry.optJSONObject("task");
            if(desired==null)result.remove(id);else result.put(id,Personal.read(desired));
        }
        return new ArrayList<>(result.values());
    }
    Personal personal(String id)throws JSONException{
        for(Personal task:personal())if(task.id.equals(id))return task;
        return null;
    }
    LocalDate scheduled(String id)throws JSONException{
        JSONObject staged=pending().optJSONObject(key(SCHEDULE,id));
        if(staged!=null)return date(staged.opt("date"));
        return date(rawSchedule(id));
    }
    private Object rawSchedule(String id){
        JSONObject p=state.data.optJSONObject("planning");JSONObject map=p==null?null:p.optJSONObject("scheduledDates");
        return map==null||map.isNull(id)?JSONObject.NULL:map.opt(id);
    }
    private static LocalDate date(Object value){return value instanceof String?LocalDate.parse((String)value):null;}
    private static Object dateValue(LocalDate date){
        if(date==null)return JSONObject.NULL;
        if(date.getYear()<2000||date.getYear()>2099)throw new IllegalArgumentException("Дата за пределами 2000–2099.");
        return date.toString();
    }
    void schedule(String id,LocalDate seen,LocalDate target)throws JSONException{
        id=canonical(id);
        if(state.find(id)==null)throw new IllegalStateException("Работы больше нет на ПК.");
        stage(SCHEDULE,id,"baseDate","date",dateValue(seen),dateValue(target));
    }
    void personal(String id,Personal seen,Personal target)throws JSONException{
        id=canonical(id);
        if((target!=null&&!id.equals(target.id))||(seen!=null&&!id.equals(seen.id)))throw new IllegalArgumentException("Не совпал идентификатор личного дела.");
        stage(PERSONAL,id,"baseTask","task",seen==null?JSONObject.NULL:seen.json(),target==null?JSONObject.NULL:target.json());
    }
    private void stage(String kind,String id,String baseKey,String valueKey,Object seen,Object desired)throws JSONException{
        JSONObject q=pending();String compound=key(kind,id);
        JSONObject previous=q.optJSONObject(compound);
        if(previous!=null&&previous.has("issue"))throw new IllegalStateException("Сначала разреши конфликт записи в ежедневнике.");
        Object base=previous==null?seen:previous.get(baseKey);
        if(same(base,desired))q.remove(compound);
        else {
            if(previous==null&&q.length()>=1000)throw new IllegalStateException("Сначала синхронизируй сохранённые правки.");
            q.put(compound,new JSONObject().put("id",id).put("kind",kind).put(baseKey,base).put(valueKey,desired));
        }
    }
    private static boolean same(Object a,Object b)throws JSONException{
        if(a instanceof JSONObject&&b instanceof JSONObject){
            Personal x=Personal.read((JSONObject)a),y=Personal.read((JSONObject)b);
            return x.id.equals(y.id)&&x.title.equals(y.title)&&x.date.equals(y.date)&&x.done==y.done;
        }
        return Objects.equals(a,b);
    }
    JSONArray batch()throws JSONException{
        JSONArray out=new JSONArray();JSONObject q=pending();HashSet<String> ids=new HashSet<>();
        for(Iterator<String> it=q.keys();it.hasNext()&&out.length()<50;){
            JSONObject e=q.getJSONObject(it.next());if(!e.has("issue")&&ids.add(e.getString("id")))out.put(new JSONObject(e.toString()));
        }
        return out;
    }
    void ack(JSONObject res,JSONArray sent)throws JSONException{
        JSONArray results=res.getJSONArray("results");
        if(results.length()!=sent.length())throw new JSONException("Incomplete plan results");
        Map<String,String> keys=new HashMap<>();
        for(int i=0;i<sent.length();i++){
            JSONObject e=sent.getJSONObject(i);String id=e.getString("id");keys.put(id,key(e.getString("kind"),id));
        }
        JSONObject q=pending();
        for(int i=0;i<results.length();i++){
            JSONObject r=results.getJSONObject(i);String id=canonical(r.getString("id")),k=keys.remove(id);
            if(k==null)throw new JSONException("Unexpected plan result");
            String status=r.getString("status");
            if("applied".equals(status))q.remove(k);
            else if("missing".equals(status)||"conflict".equals(status))q.getJSONObject(k).put("issue",status);
            else throw new JSONException("Unknown plan result");
        }
    }
    void resolve(String kind,String id,boolean keepPhone)throws JSONException{
        JSONObject q=pending();String k=key(kind,id);JSONObject e=q.getJSONObject(k);
        if(!keepPhone){q.remove(k);return;}
        if(SCHEDULE.equals(kind)){
            if(state.find(id)==null)throw new IllegalStateException("Работы больше нет на ПК.");
            q.remove(k);schedule(id,date(rawSchedule(id)),date(e.opt("date")));
        }else{
            Personal remote=rawPersonal().get(id);JSONObject local=e.optJSONObject("task");
            q.remove(k);personal(id,remote,local==null?null:Personal.read(local));
        }
    }
}
