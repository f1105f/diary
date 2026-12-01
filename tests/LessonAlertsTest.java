package kz.diary.local;
import java.util.*;
public final class LessonAlertsTest {
  private static final long M=60000, NOW=2000000000000L;
  static void check(boolean ok, String name) { if(!ok) throw new AssertionError(name); }
  public static void main(String[] args) {
    LessonAlerts.Occurrence a=new LessonAlerts.Occurrence("r1:d1",NOW+40*M,"Физика","101");
    LessonAlerts.Occurrence b=new LessonAlerts.Occurrence("r2:d1",NOW+35*M,"Математика","");
    List<LessonAlerts.Alarm> q=LessonAlerts.buildQueue(NOW,15,Arrays.asList(a,b,a),Collections.emptyList());
    check(q.size()==2&&q.get(0).event==b&&q.get(0).triggerMillis==NOW+20*M,"sorted and deduplicated");
    check(LessonAlerts.buildQueue(NOW+24*M,15,Arrays.asList(a,b),q).size()==2,"already-queued late alarm survives sync");
    List<LessonAlerts.Alarm> fired=Collections.singletonList(q.get(1));
    List<LessonAlerts.Alarm> noReplay=LessonAlerts.buildQueue(NOW+24*M,15,Arrays.asList(a,b),fired);
    check(noReplay.size()==1&&noReplay.get(0).event==a,"refresh after dispatch does not replay");
    List<LessonAlerts.Alarm> cancel=LessonAlerts.buildQueue(NOW+24*M,15,Collections.singletonList(a),q);
    check(cancel.size()==1&&cancel.get(0).event==a,"deleted or cancelled event removed");
    LessonAlerts.Occurrence moved=new LessonAlerts.Occurrence("r2:d1",NOW+50*M,"Математика","201");
    List<LessonAlerts.Alarm> schedule=LessonAlerts.buildQueue(NOW+24*M,15,Collections.singletonList(moved),q);
    check(schedule.size()==1&&schedule.get(0).triggerMillis==NOW+35*M&&schedule.get(0).event.room.equals("201"),"one-off move updates old time and room");
    check(LessonAlerts.buildQueue(NOW+50*M,15,Arrays.asList(a,b,moved),q).isEmpty(),"never keep alerts for already-started lessons");
    check(LessonAlerts.boundedLead(0)==1&&LessonAlerts.boundedLead(999)==180,"lead bound");
    System.out.println("LessonAlertsTest: 7 checks");
  }
}
