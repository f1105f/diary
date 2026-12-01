package kz.diary.local;

import java.time.LocalTime;
import java.util.*;
import org.json.*;

final class PairSlots {
    static final String QUEUE="slotEdit",KEY="timetableSlots";
    final DiaryState state;
    PairSlots(DiaryState state){this.state=state;}
    static final class Slot{
        final String id;final int number;final LocalTime start,end;
        Slot(String id,int number,LocalTime start,LocalTime end){
            this.id=id.toLowerCase(Locale.ROOT);this.number=number;this.start=start;this.end=end;
            if(!this.id.matches("[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}")||number<1||number>99||start==null||end==null||!start.isBefore(end)
                ||start.getSecond()!=0||end.getSecond()!=0||start.getNano()!=0||end.getNano()!=0)
                throw new IllegalArgumentException("Номер от 1 до 99; окончание должно быть позже начала.");
        }
        String label(){return number+"-я пара · "+start.format(Timetable.CLOCK)+" – "+end.format(Timetable.CLOCK);}
        JSONObject json()throws JSONException{return new JSONObject().put("id",id).put("number",number).put("start",start.format(Timetable.CLOCK)).put("end",end.format(Timetable.CLOCK));}
        static Slot read(JSONObject j)throws JSONException{
            return new Slot(j.getString("id"),j.getInt("number"),LocalTime.parse(j.getString("start"),Timetable.CLOCK),LocalTime.parse(j.getString("end"),Timetable.CLOCK));
        }
    }
    private JSONArray raw(){JSONObject p=state.data.optJSONObject("planning");return p==null?null:p.optJSONArray(KEY);}
    boolean supported(){return raw()!=null;}
    JSONObject pending(){return state.data.optJSONObject(QUEUE);}
    List<Slot> canonical()throws JSONException{return list(raw());}
    List<Slot> entries()throws JSONException{
        JSONObject p=pending();return p==null?canonical():list(p.getJSONArray("slots"));
    }
    private static List<Slot> list(JSONArray a)throws JSONException{
        List<Slot> out=new ArrayList<>();
        if(a!=null)for(int i=0;i<a.length();i++)out.add(Slot.read(a.getJSONObject(i)));
        return sorted(out);
    }
    private static List<Slot> sorted(List<Slot> input){
        List<Slot> list=new ArrayList<>(input);list.sort(Comparator.comparingInt(s->s.number));
        Set<Integer> numbers=new HashSet<>();Set<String> ids=new HashSet<>();
        for(Slot s:list)if(!numbers.add(s.number)||!ids.add(s.id))throw new IllegalArgumentException("У каждой пары должен быть свой номер.");
        return list;
    }
    private static JSONArray json(List<Slot> input)throws JSONException{
        JSONArray arr=new JSONArray();for(Slot s:sorted(input))arr.put(s.json());return arr;
    }
    private static boolean same(JSONArray a,JSONArray b)throws JSONException{
        List<Slot> left=list(a),right=list(b);if(left.size()!=right.size())return false;
        for(int i=0;i<left.size();i++){
            Slot x=left.get(i),y=right.get(i);
            if(!x.id.equals(y.id)||x.number!=y.number||!x.start.equals(y.start)||!x.end.equals(y.end))return false;
        }
        return true;
    }
    void stage(List<Slot> seen,List<Slot> desired)throws JSONException{
        JSONObject previous=pending();
        if(previous!=null&&previous.has("issue"))throw new IllegalStateException("Сначала разреши конфликт времени пар.");
        if(previous!=null&&!same(previous.getJSONArray("slots"),json(seen)))
            throw new IllegalStateException("Время пар изменилось. Открой список заново.");
        JSONArray base=previous==null?json(seen):previous.getJSONArray("baseSlots"), value=json(desired);
        if(same(base,value))state.data.remove(QUEUE);
        else state.data.put(QUEUE,new JSONObject().put("baseSlots",base).put("slots",value));
    }
    JSONObject request()throws JSONException{
        JSONObject p=pending();return p==null||p.has("issue")?null:new JSONObject(p.toString());
    }
    void ack(JSONObject r)throws JSONException{
        JSONObject p=pending();JSONArray a=r.getJSONArray("results");
        if(p==null||a.length()!=1)throw new JSONException("Incomplete slots response");
        JSONObject first=a.getJSONObject(0);if(!"slots".equals(first.getString("id")))throw new JSONException("Unexpected slots response");
        String status=first.getString("status");
        if("applied".equals(status))state.data.remove(QUEUE);
        else if("conflict".equals(status))p.put("issue","conflict");
        else throw new JSONException("Unknown slots result");
    }
    void resolve(boolean keepPhone)throws JSONException{
        List<Slot> local=entries();state.data.remove(QUEUE);
        if(keepPhone)stage(canonical(),local);
    }
}
