package kz.diary.local;

import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import org.json.*;

final class Timetable {
    static final String QUEUE="timetablePending";
    static final String[] REPEATS={"all","odd","even"}, REPEAT_LABELS={"Каждую неделю","По нечётным неделям","По чётным неделям"};
    static final DateTimeFormatter CLOCK=DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT).withResolverStyle(java.time.format.ResolverStyle.STRICT);
    final DiaryState diary;
    Timetable(DiaryState diary){this.diary=diary;}
    JSONObject pending()throws JSONException{
        JSONObject q=diary.data.optJSONObject(QUEUE);
        if(q==null){q=new JSONObject();diary.data.put(QUEUE,q);}
        return q;
    }
    private JSONArray raw(){
        JSONObject planning=diary.data.optJSONObject("planning");return planning==null?null:planning.optJSONArray("timetable");
    }
    boolean supported(){return raw()!=null;}
    static final class Lesson {
        final String id,subject,room,type,teacher,notes,repeat;
        final int day;
        final LocalTime start,end;
        Lesson(String id,int day,LocalTime start,LocalTime end,String subject,String room,String type,String teacher,String notes,String repeat){
            this.id=key(id);this.day=day;this.start=start;this.end=end;
            this.subject=clean(subject,100);this.room=clean(room,80);this.type=clean(type,80);this.teacher=clean(teacher,100);
            this.notes=clean(notes.replace("\r\n","\n").replace('\r','\n'),400);this.repeat=repeat;
            if(day<1||day>7||start==null||end==null||!start.isBefore(end)||this.subject.isEmpty()||!Arrays.asList(REPEATS).contains(repeat)
                ||start.getSecond()!=0||end.getSecond()!=0||start.getNano()!=0||end.getNano()!=0)
                throw new IllegalArgumentException("Укажи предмет, день и время окончания позже начала.");
        }
        static Lesson read(JSONObject l)throws JSONException{
            return new Lesson(l.getString("id"),l.getInt("day"),LocalTime.parse(l.getString("start"),CLOCK),LocalTime.parse(l.getString("end"),CLOCK),
                l.getString("subject"),l.optString("room"),l.optString("type"),l.optString("teacher"),l.optString("notes"),l.getString("repeat"));
        }
        JSONObject json()throws JSONException{return new JSONObject().put("id",id).put("day",day).put("start",start.format(CLOCK)).put("end",end.format(CLOCK))
            .put("subject",subject).put("room",room).put("type",type).put("teacher",teacher).put("notes",notes).put("repeat",repeat);}
        boolean occurs(LocalDate date,int week){return day==date.getDayOfWeek().getValue()&&("all".equals(repeat)||(week>0&&("odd".equals(repeat)==(week%2==1))));}
        String clock(){return start.format(CLOCK)+" – "+end.format(CLOCK);}
        String cadence(){return REPEAT_LABELS[Arrays.asList(REPEATS).indexOf(repeat)];}
    }
    private static String clean(String text,int max){
        String s=text.trim();if(s.length()>max)throw new IllegalArgumentException("Одно из полей слишком длинное.");return s;
    }
    private static String key(String id){
        String value=id.toLowerCase(Locale.ROOT);
        if(!value.matches("[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}"))throw new IllegalArgumentException("Неверная запись расписания.");
        return value;
    }
    private Map<String,Lesson> canonical()throws JSONException{
        Map<String,Lesson> records=new LinkedHashMap<>();JSONArray a=raw();
        if(a!=null)for(int i=0;i<a.length();i++){Lesson l=Lesson.read(a.getJSONObject(i));records.put(l.id,l);}
        return records;
    }
    List<Lesson> entries()throws JSONException{
        Map<String,Lesson> items=canonical();JSONObject q=pending();
        for(Iterator<String> ids=q.keys();ids.hasNext();){
            String id=ids.next();JSONObject v=q.getJSONObject(id).optJSONObject("lesson");
            if(v==null)items.remove(id);else items.put(id,Lesson.read(v));
        }
        List<Lesson> out=new ArrayList<>(items.values());
        out.sort(Comparator.comparingInt((Lesson l)->l.day).thenComparing(l->l.start).thenComparing(l->l.subject).thenComparing(l->l.id));
        return out;
    }
    List<Lesson> forDate(List<Lesson> all,LocalDate date,boolean includeUnknownParity)throws JSONException{
        int week=diary.academicWeek(date);List<Lesson> out=new ArrayList<>();
        if(week==0||week>diary.diary().optInt("weeks"))return out;
        for(Lesson l:all)if(l.occurs(date,week)||(includeUnknownParity&&week<=0&&l.day==date.getDayOfWeek().getValue()))out.add(l);
        return out;
    }
    static boolean overlaps(Lesson a,Lesson b){
        return !a.id.equals(b.id)&&a.day==b.day&&a.start.isBefore(b.end)&&b.start.isBefore(a.end)&&
            ("all".equals(a.repeat)||"all".equals(b.repeat)||a.repeat.equals(b.repeat));
    }
    static final class Occurrence {
        final Lesson lesson;final LocalDate date,original;
        final LocalTime start,end;
        final LessonExceptions.Change change;
        Occurrence(Lesson lesson,LocalDate date){this(lesson,date,date,lesson.start,lesson.end,null);}
        Occurrence(Lesson lesson,LocalDate date,LocalDate original,LocalTime start,LocalTime end,LessonExceptions.Change change){
            this.lesson=lesson;this.date=date;this.original=original;this.start=start;this.end=end;this.change=change;
        }
        boolean cancelled(){return change!=null&&change.cancelled;}
        String id(){return lesson.id+"@"+original;}
        String clock(){return start.format(CLOCK)+" – "+end.format(CLOCK);}
    }
    List<Occurrence> occurrences(List<Lesson> all,Map<String,LessonExceptions.Change> changes,LocalDate date,boolean includeUnknownParity)throws JSONException{
        List<Occurrence> out=new ArrayList<>();
        for(Lesson l:forDate(all,date,includeUnknownParity)){
            LessonExceptions.Change c=changes.get(l.id+"@"+date);
            if(c==null)out.add(new Occurrence(l,date));
            else if(c.cancelled)out.add(new Occurrence(l,date,date,l.start,l.end,c));
        }
        for(LessonExceptions.Change c:changes.values()){
            if(c.cancelled||!date.equals(c.newDate))continue;
            for(Lesson l:all)if(l.id.equals(c.lessonId)){
                out.add(new Occurrence(l,date,c.date,c.start,c.end,c));break;
            }
        }
        out.sort(Comparator.comparing((Occurrence o)->o.start).thenComparing(o->o.lesson.subject).thenComparing(Occurrence::id));
        return out;
    }
    Occurrence next(List<Lesson> all,LocalDateTime now)throws JSONException{
        return next(all,diary.exceptions().entries(),now);
    }
    Occurrence next(List<Lesson> all,Map<String,LessonExceptions.Change> changes,LocalDateTime now)throws JSONException{
        for(int day=0;day<=14;day++){
            LocalDate date=now.toLocalDate().plusDays(day);
            for(Occurrence o:occurrences(all,changes,date,false))if(!o.cancelled()&&date.atTime(o.start).isAfter(now))return o;
        }
        return null;
    }
    static final class Gap {
        final LocalTime from,until;
        Gap(LocalTime from,LocalTime until){this.from=from;this.until=until;}
        long minutes(){return java.time.temporal.ChronoUnit.MINUTES.between(from,until);}
    }
    static Map<String,Gap> gaps(List<Occurrence> sorted){
        Map<String,Gap> result=new LinkedHashMap<>();LocalTime latestEnd=null;
        for(Occurrence o:sorted){
            if(o.cancelled())continue;
            if(latestEnd!=null&&latestEnd.isBefore(o.start))result.put(o.id(),new Gap(latestEnd,o.start));
            if(latestEnd==null||latestEnd.isBefore(o.end))latestEnd=o.end;
        }
        return result;
    }
    private static boolean same(JSONObject a,JSONObject b)throws JSONException{
        if(a==null||b==null)return a==b;
        for(String k:new String[]{"id","day","start","end","subject","room","type","teacher","notes","repeat"})
            if(!Objects.equals(a.get(k),b.get(k)))return false;
        return true;
    }
    void stage(String id,Lesson seen,Lesson target)throws JSONException{
        id=key(id);if((seen!=null&&!seen.id.equals(id))||(target!=null&&!target.id.equals(id)))throw new IllegalArgumentException("Неверная запись расписания.");
        JSONObject q=pending(),existing=q.optJSONObject(id);
        if(existing!=null&&existing.has("issue"))throw new IllegalStateException("Сначала разреши конфликт занятия.");
        JSONObject base=existing==null?(seen==null?null:seen.json()):existing.optJSONObject("baseLesson");
        JSONObject value=target==null?null:target.json();
        if(same(base,value))q.remove(id);
        else{
            if(existing==null&&q.length()>=1000)throw new IllegalStateException("Сначала синхронизируй сохранённые правки.");
            q.put(id,new JSONObject().put("id",id).put("baseLesson",base==null?JSONObject.NULL:base).put("lesson",value==null?JSONObject.NULL:value));
        }
    }
    JSONArray batch()throws JSONException{
        JSONArray out=new JSONArray();JSONObject q=pending();
        for(Iterator<String> ids=q.keys();ids.hasNext()&&out.length()<50;){
            JSONObject e=q.getJSONObject(ids.next());if(!e.has("issue"))out.put(new JSONObject(e.toString()));
        }
        return out;
    }
    void ack(JSONObject response,JSONArray sent)throws JSONException{
        JSONArray results=response.getJSONArray("results");
        if(results.length()!=sent.length())throw new JSONException("Incomplete timetable results");
        Set<String> remaining=new HashSet<>();for(int i=0;i<sent.length();i++)remaining.add(sent.getJSONObject(i).getString("id"));
        JSONObject q=pending();
        for(int i=0;i<results.length();i++){
            JSONObject r=results.getJSONObject(i);String id=key(r.getString("id"));
            if(!remaining.remove(id))throw new JSONException("Unexpected timetable result");
            String status=r.getString("status");
            if("applied".equals(status))q.remove(id);
            else if("conflict".equals(status))q.getJSONObject(id).put("issue",status);
            else throw new JSONException("Unknown timetable result");
        }
    }
    void resolve(String id,boolean keep)throws JSONException{
        JSONObject q=pending(),e=q.getJSONObject(id);JSONObject desired=e.optJSONObject("lesson");q.remove(id);
        if(keep)stage(id,canonical().get(id),desired==null?null:Lesson.read(desired));
    }
}
