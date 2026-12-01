package kz.diary.local;

import java.time.*;
import java.util.*;
import org.json.*;

final class LessonExceptions {
    static final String QUEUE="exceptionPending";
    final DiaryState state;
    LessonExceptions(DiaryState s){state=s;}
    static final class Change{
        final String lessonId,id;
        final LocalDate date,newDate;
        final LocalTime start,end;
        final boolean cancelled;
        Change(String lessonId,LocalDate date,boolean cancelled,LocalDate newDate,LocalTime start,LocalTime end){
            this.lessonId=lessonId;this.date=date;this.id=lessonId+"@"+date;this.cancelled=cancelled;
            this.newDate=cancelled?null:newDate;this.start=cancelled?null:start;this.end=cancelled?null:end;
            if(date==null||date.getYear()<2000||date.getYear()>2099||(!cancelled&&(newDate==null
                ||newDate.getYear()<2000||newDate.getYear()>2099||start==null||end==null||!start.isBefore(end))))
                throw new IllegalArgumentException("Проверь дату и время окончания занятия.");
        }
        JSONObject json()throws JSONException{return new JSONObject().put("id",id).put("lessonId",lessonId).put("date",date.toString())
            .put("cancelled",cancelled).put("newDate",cancelled?"":newDate.toString())
            .put("start",cancelled?"":start.format(Timetable.CLOCK)).put("end",cancelled?"":end.format(Timetable.CLOCK));}
        static Change read(JSONObject x)throws JSONException{
            boolean canceled=x.getBoolean("cancelled");
            Change c=new Change(x.getString("lessonId"),LocalDate.parse(x.getString("date")),canceled,
                canceled?null:LocalDate.parse(x.getString("newDate")),canceled?null:LocalTime.parse(x.getString("start"),Timetable.CLOCK),
                canceled?null:LocalTime.parse(x.getString("end"),Timetable.CLOCK));
            if(!c.id.equals(x.getString("id")))throw new JSONException("Invalid occurrence ID");return c;
        }
    }
    private JSONArray raw(){
        JSONObject plan=state.data.optJSONObject("planning");return plan==null?null:plan.optJSONArray("timetableExceptions");
    }
    boolean supported(){return raw()!=null;}
    JSONObject pending()throws JSONException{
        JSONObject q=state.data.optJSONObject(QUEUE);
        if(q==null){q=new JSONObject();state.data.put(QUEUE,q);}
        return q;
    }
    Map<String,Change> canonical()throws JSONException{
        Map<String,Change> list=new LinkedHashMap<>();JSONArray records=raw();
        if(records!=null)for(int i=0;i<records.length();i++){Change c=Change.read(records.getJSONObject(i));list.put(c.id,c);}
        return list;
    }
    Map<String,Change> entries()throws JSONException{
        Map<String,Change> out=canonical();JSONObject q=pending();
        for(Iterator<String> i=q.keys();i.hasNext();){
            String k=i.next();JSONObject item=q.getJSONObject(k).optJSONObject("exception");
            if(item==null)out.remove(k);else out.put(k,Change.read(item));
        }
        return out;
    }
    void stage(String id,Change seen,Change target)throws JSONException{
        if((seen!=null&&!id.equals(seen.id))||(target!=null&&!id.equals(target.id)))throw new IllegalArgumentException("Не совпала дата занятия.");
        JSONObject q=pending(),previous=q.optJSONObject(id);
        if(previous!=null&&previous.has("issue"))throw new IllegalStateException("Сначала разреши конфликт разового изменения.");
        JSONObject b=previous==null?(seen==null?null:seen.json()):previous.optJSONObject("baseException");
        JSONObject value=target==null?null:target.json();
        if(equal(b,value))q.remove(id);
        else {
            if(previous==null&&q.length()>=1000)throw new IllegalStateException("Сначала синхронизируй сохранённые правки.");
            q.put(id,new JSONObject().put("id",id).put("baseException",b==null?JSONObject.NULL:b).put("exception",value==null?JSONObject.NULL:value));
        }
    }
    private static boolean equal(JSONObject a,JSONObject b)throws JSONException{
        if(a==null||b==null)return a==b;
        for(String k:new String[]{"id","lessonId","date","cancelled","newDate","start","end"})if(!Objects.equals(a.get(k),b.get(k)))return false;
        return true;
    }
    JSONArray batch()throws JSONException{
        JSONArray array=new JSONArray();JSONObject q=pending();
        for(Iterator<String> i=q.keys();i.hasNext()&&array.length()<50;){
            JSONObject item=q.getJSONObject(i.next());if(!item.has("issue"))array.put(new JSONObject(item.toString()));
        }
        return array;
    }
    void ack(JSONObject server,JSONArray sent)throws JSONException{
        JSONArray results=server.getJSONArray("results");if(results.length()!=sent.length())throw new JSONException("Incomplete exception results");
        JSONObject q=pending();Set<String> ids=new HashSet<>();for(int i=0;i<sent.length();i++)ids.add(sent.getJSONObject(i).getString("id"));
        for(int i=0;i<results.length();i++){
            JSONObject r=results.getJSONObject(i);String id=r.getString("id"),status=r.getString("status");
            if(!ids.remove(id))throw new JSONException("Unexpected exception result");
            if("applied".equals(status))q.remove(id);else if("conflict".equals(status)||"missing".equals(status))q.getJSONObject(id).put("issue",status);
            else throw new JSONException("Unknown exception result");
        }
    }
    void resolve(String id,boolean keep)throws JSONException{
        JSONObject q=pending(),e=q.getJSONObject(id);JSONObject desired=e.optJSONObject("exception");q.remove(id);
        if(keep)stage(id,canonical().get(id),desired==null?null:Change.read(desired));
    }
}
