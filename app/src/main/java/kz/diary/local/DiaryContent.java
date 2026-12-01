package kz.diary.local;

import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.view.*;
import android.widget.*;
import org.json.*;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.*;

final class DiaryContent {
    static int PAPER=0xfff7f5ef,WHITE=0xffffffff,INK=0xff26334a, MUTE=0xff687286,
        BLUE=0xff3167c9,RED=0xffcc3949,BORDER=0xffe4e0d8,PINK=0xfffff0f2;
    static int WORK=0xffffedbf,DONE=0xffe1edfd,SUBMITTED=0xffdaf0e4,EMPTY=0xfff5f5f2;
    static boolean custom;
    static void updateStatusColors(boolean applies){
        custom=applies;
        if(!custom){WORK=0xffffedbf;DONE=0xffe1edfd;SUBMITTED=0xffdaf0e4;EMPTY=0xfff5f5f2;PINK=0xfffff0f2;RED=0xffcc3949;return;}
        RED=CustomThemes.alert(PAPER,WHITE);
        WORK=CustomThemes.tint(WHITE,0xffe8a92d,.20f,INK,MUTE,BLUE);
        DONE=CustomThemes.tint(WHITE,0xff4b86de,.20f,INK,MUTE,BLUE);
        SUBMITTED=CustomThemes.tint(WHITE,0xff42aa73,.20f,INK,MUTE,BLUE);
        EMPTY=CustomThemes.tint(WHITE,INK,.055f,INK,MUTE,BLUE);
        PINK=CustomThemes.tint(WHITE,RED,.11f,INK,RED,MUTE,BLUE);
    }
    static int accentFill(){
        return custom?CustomThemes.tint(WHITE,BLUE,.16f,BLUE,INK,MUTE,RED):CustomThemes.mix(0xffffffff,BLUE,.16f);
    }
    static final int LEFT=146,COLUMN=132;
    final Context context;
    final boolean export;
    HorizontalScrollView timetableHorizontal;
    View scheduleAnchor;
    static final int SCHEDULE_RAIL=89,SCHEDULE_DAY=116;
    interface Actions {
        void task(DiaryState.Task task);
        void quick(DiaryState.Task task);
        void removed(String id,JSONObject edit);
        void day(LocalDate date);
        void scheduled(DiaryState.Task task,LocalDate date);
        void personal(PlanState.Personal item);
        void chooseDay(DiaryState.Task task);
        boolean drag(View anchor,DiaryState.Task task);
        void dropTarget(View view,LocalDate date);
        void more();
        void allWorks();
        void planConflict(JSONObject edit);
        void lesson(Timetable.Lesson lesson);
        void occurrence(Timetable.Occurrence o);
        void scheduleDay(LocalDate date);
        boolean copyScheduleDay(LocalDate date);
        void addLesson(LocalDate date);
        void addLessonAt(LocalDate date,LocalTime start,LocalTime end);
        void pairSlots();
        void timetableConflict(JSONObject edit);
        void exceptionConflict(JSONObject edit);
    }
    final Actions actions;
    DiaryContent(Context context,boolean export,Actions actions){this.context=context;this.export=export;this.actions=actions;}
    int dp(int n){return Math.round(context.getResources().getDisplayMetrics().density*n);}
    LinearLayout column(){LinearLayout c=new LinearLayout(context);c.setOrientation(LinearLayout.VERTICAL);return c;}
    int fill(){return ViewGroup.LayoutParams.MATCH_PARENT;}
    TextView label(String s,int size,int color,boolean bold){
        TextView t=new TextView(context);t.setText(s);t.setTextSize(size*DiaryAppearance.textScale());t.setTextColor(color);
        if(bold)t.setTypeface(null,Typeface.BOLD);return t;
    }
    GradientDrawable rounded(int color,int radius,boolean outlined){
        GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));
        if(outlined)d.setStroke(dp(1),BORDER);return d;
    }
    LinearLayout paper(){
        LinearLayout box=column();box.setBackground(rounded(WHITE,15,true));box.setPadding(dp(14),DiaryAppearance.spacing(context,12),dp(14),DiaryAppearance.spacing(context,12));return box;
    }
    void addCard(LinearLayout parent,View view){
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(fill(),-2);p.bottomMargin=DiaryAppearance.spacing(context,10);parent.addView(view,p);
    }
    Button action(String label,String description,Runnable task){
        Button b=new Button(context,null,android.R.attr.borderlessButtonStyle);b.setText(label);b.setAllCaps(false);
        b.setTextColor(BLUE);b.setContentDescription(description);b.setTextSize(12);b.setMinHeight(dp(44));
        b.setPadding(dp(4),0,dp(4),0);b.setOnClickListener(v->task.run());return b;
    }
    static int bg(String status){
        if("submitted".equals(status))return SUBMITTED;
        if("done".equals(status))return DONE;
        if("in_progress".equals(status))return WORK;
        return EMPTY;
    }
    void intro(LinearLayout view,String title,String subtitle){
        if(export){
            TextView name=label("ДНЕВНИК",11,BLUE,true);name.setLetterSpacing(.12f);view.addView(name);
        }
        TextView headline=label(title,22,INK,true);
        if(export||title.startsWith("Неделя"))headline.setTypeface(Typeface.SERIF,Typeface.BOLD);
        view.addView(headline);if(!subtitle.isEmpty()){
            TextView sub=label(subtitle,13,MUTE,false);sub.setPadding(0,dp(3),0,dp(9));view.addView(sub);
        }
    }
    void empty(LinearLayout parent,String text){
        LinearLayout c=paper();c.addView(label(text,14,MUTE,false));addCard(parent,c);
    }
    private FrameLayout cell(LinearLayout row,int width,boolean current,boolean head,boolean left,int index){
        FrameLayout shell=new FrameLayout(context);
        final int base=current?(head?PINK:custom?PINK:0xfffff9f9):head||left?(custom?EMPTY:0xfff0eee8):index%2==0?WHITE:(custom?PAPER:0xfffcfbf7);
        shell.setBackground(new android.graphics.drawable.Drawable(){
            final Paint paint=new Paint();
            @Override public void draw(Canvas canvas){
                Rect b=getBounds();int d=dp(1);
                paint.setColor(base);canvas.drawRect(b,paint);
                paint.setColor(BORDER);
                canvas.drawRect(b.left,b.bottom-d,b.right,b.bottom,paint);
                if(head)canvas.drawRect(b.left,b.top,b.right,b.top+d,paint);
                canvas.drawRect(b.left,b.top,b.left+d,b.bottom,paint);
                if(row.getChildAt(row.getChildCount()-1)==shell)canvas.drawRect(b.right-d,b.top,b.right,b.bottom,paint);
                if(current){
                    paint.setColor(RED);
                    canvas.drawRect(b.left,b.top,b.left+d,b.bottom,paint);
                }
            }
            @Override public void setAlpha(int a){}
            @Override public void setColorFilter(ColorFilter f){}
            @Override public int getOpacity(){return PixelFormat.OPAQUE;}
        });
        row.addView(shell,new LinearLayout.LayoutParams(dp(width),fill()));
        return shell;
    }
    private LinearLayout inner(FrameLayout shell,int horizontal,boolean head){
        LinearLayout box=column();box.setPadding(dp(horizontal),dp(head?7:6),dp(horizontal),dp(head?7:6));box.setMinimumHeight(dp(head?44:55));
        shell.addView(box,new FrameLayout.LayoutParams(fill(),-2));return box;
    }
    View table(DiaryState state,String subject,boolean onlyOpen,int from,int to,int current)throws JSONException{
        List<DiaryPresentation.Row> rows=DiaryPresentation.rows(state,subject,onlyOpen);
        int n=Math.max(1,to-from+1), width=LEFT+n*COLUMN;
        LinearLayout full=column();
        if(export){
            full.setPadding(dp(14),dp(14),dp(14),dp(14));
            intro(full,"Таблица",subject==null?"Все предметы":subject);
        }
        LinearLayout grid=column();
        full.addView(grid,new LinearLayout.LayoutParams(dp(width),-2));
        LinearLayout h=new LinearLayout(context);grid.addView(h);
        inner(cell(h,LEFT,false,true,true,0),8,true).addView(label("Предмет / работа",13,INK,true));
        for(int w=from;w<=to;w++){
            LinearLayout header=inner(cell(h,COLUMN,w==current,true,false,0),8,true);
            TextView week=label("Неделя "+w,13,w==current?RED:INK,true);
            header.addView(week);if(w==current)header.addView(label("Текущая",10,RED,true));
        }
        int index=0;String previous=null;
        for(DiaryPresentation.Row rr:rows){
            LinearLayout row=new LinearLayout(context);grid.addView(row);
            LinearLayout rlabel=inner(cell(row,LEFT,false,false,true,index),8,false);
            if(!Objects.equals(previous,rr.subject)){rlabel.addView(label(rr.subject,13,BLUE,true));previous=rr.subject;}
            else rlabel.addView(label(rr.subject,11,MUTE,false));
            rlabel.addView(label(rr.name.isEmpty()?"Работа":rr.name,13,INK,true));
            for(int w=from;w<=to;w++){
                LinearLayout col=inner(cell(row,COLUMN,w==current,false,false,index),7,false);
                List<DiaryState.Task> tasks=rr.at(w);
                if(tasks.isEmpty())col.addView(label("—",15,MUTE,false));
                for(DiaryState.Task t:tasks){
                    LinearLayout item=column();item.setBackground(rounded(bg(t.status),7,false));item.setPadding(dp(6),dp(5),dp(6),dp(4));
                    addCard(col,item);
                    if(!export||DiaryAppearance.abbreviatedCells(context))
                        item.addView(label(SubjectShort.display(rr.subject,DiaryAppearance.abbreviatedCells(context))+
                            (export||rr.name.isEmpty()?"":" · "+rr.name),10,BLUE,true));
                    TextView stateLabel=label(DiaryState.LABELS[DiaryState.statusIndex(t.status)],11,INK,true);item.addView(stateLabel);
                    if(!t.description.isEmpty()){
                        TextView txt=label(t.description,12,INK,false);
                        if(!export){txt.setMaxLines(3);txt.setEllipsize(TextUtils.TruncateAt.END);}item.addView(txt);
                    }
                    if(actions!=null){
                        item.setOnClickListener(v->actions.task(t));
                        if(!"submitted".equals(t.status)&&t.conflict.isEmpty())item.setOnLongClickListener(v->{actions.quick(t);return true;});
                        item.setContentDescription(rr.subject+", "+rr.name+", "+t.description+", "+stateLabel.getText());
                    }
                    if(!t.conflict.isEmpty())item.addView(label("Конфликт правок",10,RED,true));
                    else if(t.pending&&!export)item.addView(label("Ждёт ПК",10,MUTE,true));
                }
            }
            index++;
        }
        if(rows.isEmpty()){LinearLayout message=column();message.setPadding(dp(10),dp(12),dp(10),dp(12));message.addView(label("Нет работ",14,MUTE,false));grid.addView(message);}
        return full;
    }
    LinearLayout chart(DiaryState state,int metric)throws JSONException{
        LinearLayout page=column();page.setPadding(dp(14),dp(8),dp(14),dp(14));
        List<DiaryPresentation.Bar> bars=DiaryPresentation.chart(DiaryPresentation.rows(state,null,false),metric);
        intro(page,export?"Диаграмма":"Прогресс по предметам",DiaryPresentation.METRICS[metric]+" · за весь семестр");
        for(DiaryPresentation.Bar bar:bars){
            LinearLayout c=paper();addCard(page,c);
            TextView title=label(bar.title+"  ·  "+percent(bar.percent),17,INK,true);c.addView(title);
            c.addView(label("Работ: "+bar.tasks,12,MUTE,false));
            View strip=new View(context){
                final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
                @Override protected void onDraw(Canvas canvas){
                    paint.setColor(EMPTY);canvas.drawRoundRect(0,0,getWidth(),getHeight(),dp(7),dp(7),paint);
                    Path clip=new Path();clip.addRoundRect(0,0,getWidth(),getHeight(),dp(7),dp(7),Path.Direction.CW);
                    canvas.save();canvas.clipPath(clip);float x=0;
                    for(DiaryPresentation.Segment s:bar.segments){
                        float next=(float)Math.min(getWidth(),x+getWidth()*s.percent/100d);
                        paint.setColor(s.color|0xff000000);canvas.drawRect(x,0,next,getHeight(),paint);x=next;
                    }
                    canvas.restore();
                }
            };
            LinearLayout.LayoutParams bp=new LinearLayout.LayoutParams(fill(),dp(14));bp.topMargin=dp(8);bp.bottomMargin=dp(7);c.addView(strip,bp);
            if(bar.segments.size()>1 || (!bar.segments.isEmpty()&& !"Общий".equals(bar.title))){
                for(DiaryPresentation.Segment s:bar.segments){
                    LinearLayout legend=new LinearLayout(context);legend.setGravity(Gravity.CENTER_VERTICAL);
                    View dot=new View(context);dot.setBackground(rounded(s.color|0xff000000,4,false));
                    LinearLayout.LayoutParams dotSize=new LinearLayout.LayoutParams(dp(9),dp(9));dotSize.rightMargin=dp(7);
                    legend.addView(dot,dotSize);
                    legend.addView(label(s.name+"  ·  "+percent(s.percent),13,MUTE,false));c.addView(legend);
                }
            }
        }
        return page;
    }
    static String percent(double p){return String.format(DiaryPresentation.RU,"%.1f%%",p).replace(",0%","%");}
    LinearLayout journal(DiaryState state,LocalDate selected,LocalDate today,int poolLimit)throws JSONException{
        DiaryPresentation.Spread weekly=DiaryPresentation.spread(state,selected);
        LinearLayout page=column();page.setPadding(dp(14),dp(8),dp(14),dp(14));
        intro(page,DiaryPresentation.weekTitle(state,weekly.monday),"Ежедневник  /  Личный план, не сроки сдачи");
        for(int i=0;i<7;i++){
            LocalDate date=weekly.monday.plusDays(i);boolean now=date.equals(today);
            LinearLayout day=paper();addCard(page,day);
            if(now){
                View rule=new View(context);rule.setBackgroundColor(RED);
                LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(fill(),dp(3));p.bottomMargin=dp(7);day.addView(rule,p);
            }
            String dayName=date.format(DiaryPresentation.DAY_NAME);
            TextView title=label(dayName.substring(0,1).toUpperCase(DiaryPresentation.RU)+dayName.substring(1),18,now?RED:INK,true);
            title.setTypeface(Typeface.SERIF,Typeface.BOLD);day.addView(title);
            day.addView(label(date.format(DiaryPresentation.DAY)+(now?"  ·  Сегодня":""),12,now?RED:MUTE,true));
            if(actions!=null){
                day.setOnClickListener(v->actions.day(date));
                actions.dropTarget(day,date);
            }
            if(weekly.days.get(i).isEmpty()&&weekly.personals.get(i).isEmpty()){
                TextView empty=label("Ничего не запланировано",13,MUTE,false);empty.setPadding(0,dp(9),0,0);day.addView(empty);
            }
            if(export){
                for(DiaryState.Task task:weekly.days.get(i))journalTask(day,task,date,true);
                for(PlanState.Personal task:weekly.personals.get(i))personalTask(day,task,true);
            }else{
                LinearLayout row=null;int count=0;
                for(DiaryState.Task task:weekly.days.get(i)){
                    if(count++%2==0)row=compactWorkRow(day);
                    compactWorkTile(row,journalTask(null,task,date,false));
                }
                for(PlanState.Personal task:weekly.personals.get(i)){
                    if(count++%2==0)row=compactWorkRow(day);
                    compactWorkTile(row,personalTask(null,task,false));
                }
                if(count%2!=0)compactWorkSpacer(row);
            }
            if(actions!=null)day.addView(action("＋ Добавить", "Добавить дело на "+date.format(DiaryPresentation.DAY),()->actions.day(date)));
        }
        if(actions!=null){
            LinearLayout free=paper();addCard(page,free);
            TextView section=label("Несданные без плана  ·  "+weekly.unplanned.size(),17,INK,true);section.setTypeface(Typeface.SERIF,Typeface.BOLD);free.addView(section);
            free.addView(action("⌕  Все работы и фильтры","Открыть каталог работ за весь семестр",actions::allWorks));
            if(weekly.unplanned.isEmpty())free.addView(label("Свободных работ нет.",13,MUTE,false));
            else free.addView(label("Работы всех недель. Нажми для выбора дня или удерживай, чтобы перетащить.",12,MUTE,false));
            int take=Math.min(poolLimit,weekly.unplanned.size());
            LinearLayout row=null;
            for(int i=0;i<take;i++){
                if(i%2==0)row=compactWorkRow(free);
                DiaryState.Task task=weekly.unplanned.get(i);
                poolTask(row,new WorkCatalog.Entry(task,null,state.plannedDate(task.id)));
            }
            if(take%2!=0)compactWorkSpacer(row);
            if(take<weekly.unplanned.size())free.addView(action("Показать ещё","Показать ещё несданные работы",actions::more));
            JSONObject pending=state.plan().pending();
            for(Iterator<String> ids=pending.keys();ids.hasNext();){
                JSONObject edit=pending.getJSONObject(ids.next());
                if(edit.has("issue"))page.addView(action("Разрешить конфликт в ежедневнике","Конфликт правок ежедневника",()->actions.planConflict(edit)));
            }
        }
        return page;
    }
    private LinearLayout journalCard(LinearLayout day,int color){
        LinearLayout item=column();item.setBackground(rounded(color,8,false));item.setPadding(dp(8),dp(8),dp(8),dp(8));
        if(day!=null){LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(fill(),-2);p.topMargin=dp(7);day.addView(item,p);}
        return item;
    }
    private LinearLayout journalTask(LinearLayout day,DiaryState.Task t,LocalDate date,boolean full){
        LinearLayout item=journalCard(day,bg(t.status));
        item.addView(label(t.subject+(t.row.isEmpty()?"":"  ·  "+t.row),12,BLUE,true));
        if(!t.description.isEmpty()){
            TextView description=label(t.description,full?14:12,INK,false);
            if(!full){description.setMaxLines(2);description.setEllipsize(TextUtils.TruncateAt.END);}
            item.addView(description);
        }
        item.addView(label(DiaryState.LABELS[DiaryState.statusIndex(t.status)],12,MUTE,true));
        if(t.pending&&!export&&t.conflict.isEmpty())item.addView(label("Сохранено на телефоне · ждёт ПК",11,MUTE,false));
        if(actions!=null){
            item.setOnClickListener(v->actions.scheduled(t,date));
            if(!t.conflict.isEmpty())item.addView(action("Конфликт правок","Разрешить конфликт",()->actions.task(t)));
        }
        return item;
    }
    private LinearLayout personalTask(LinearLayout day,PlanState.Personal task,boolean full){
        LinearLayout item=journalCard(day,task.done?SUBMITTED:accentFill());
        TextView title=label((task.done?"✓  ":"")+task.title,14,INK,true);
        if(task.done)title.setPaintFlags(title.getPaintFlags()|Paint.STRIKE_THRU_TEXT_FLAG);
        item.addView(title);
        item.addView(label(task.done?"Личное дело · выполнено":"Личное дело",12,MUTE,false));
        if(!full){title.setTextSize(13*DiaryAppearance.textScale());title.setMaxLines(2);title.setEllipsize(TextUtils.TruncateAt.END);}
        if(actions!=null)item.setOnClickListener(v->actions.personal(task));
        return item;
    }
    private LinearLayout compactWorkRow(LinearLayout parent){
        LinearLayout row=new LinearLayout(context);
        LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(-1,-2);params.topMargin=dp(6);
        parent.addView(row,params);return row;
    }
    private void compactWorkTile(LinearLayout row,LinearLayout tile){
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,-2,1);p.leftMargin=dp(3);p.rightMargin=dp(3);
        tile.setPadding(dp(7),dp(7),dp(7),dp(7));tile.setMinimumHeight(dp(52));row.addView(tile,p);
    }
    private void compactWorkSpacer(LinearLayout row){row.addView(new View(context),new LinearLayout.LayoutParams(0,0,1));}
    private void poolTask(LinearLayout day,WorkCatalog.Entry entry){
        DiaryState.Task t=entry.task;
        LinearLayout item=journalCard(null,bg(t.status));
        TextView title=label(entry.title(),13,INK,true);title.setMaxLines(2);title.setEllipsize(TextUtils.TruncateAt.END);item.addView(title);
        TextView subject=label(t.subject+" · Неделя "+t.week,11,MUTE,false);subject.setMaxLines(2);
        subject.setEllipsize(TextUtils.TruncateAt.END);item.addView(subject);
        item.setOnClickListener(v->actions.chooseDay(t));item.setFocusable(true);
        item.setContentDescription(entry.title()+" · "+t.subject+" · Неделя "+t.week);
        item.setOnLongClickListener(v->actions.drag(v,t));
        compactWorkTile(day,item);
    }
    LinearLayout catalogCard(WorkCatalog.Entry entry,Runnable choose){
        DiaryState.Task t=entry.task;
        LinearLayout card=paper();
        LinearLayout top=new LinearLayout(context);top.setGravity(Gravity.CENTER_VERTICAL);card.addView(top);
        TextView title=label(entry.title(),16,INK,true);top.addView(title,new LinearLayout.LayoutParams(0,-2,1));
        TextView arrow=label("›",22,BLUE,true);arrow.setPadding(dp(6),0,0,0);top.addView(arrow);
        TextView subject=tag(t.subject,subjectTint(t.subjectColor),INK);card.addView(subject,new LinearLayout.LayoutParams(-2,-2));
        if(!t.description.trim().isEmpty()){
            TextView summary=label(t.description.trim(),13,INK,false);
            summary.setMaxLines(2);summary.setEllipsize(TextUtils.TruncateAt.END);summary.setPadding(0,dp(4),0,0);
            card.addView(summary);
        }
        LinearLayout meta=new LinearLayout(context);meta.setGravity(Gravity.CENTER_VERTICAL);meta.setPadding(0,dp(6),0,0);card.addView(meta);
        meta.addView(tag("Неделя "+t.week,EMPTY,MUTE));
        LinearLayout.LayoutParams tail=new LinearLayout.LayoutParams(0,-2,1);tail.leftMargin=dp(5);
        meta.addView(tag(DiaryState.LABELS[DiaryState.statusIndex(t.status)],bg(t.status),INK),tail);
        if(entry.placed!=null||entry.deadline!=null){
            String stamp=(entry.placed==null?"":"В плане: "+entry.placed.format(DiaryPresentation.SHORT))+
                (entry.deadline==null?"":(entry.placed==null?"":"   ·   ")+"Срок: "+entry.deadline.format(DiaryPresentation.SHORT));
            TextView date=label(stamp,12,MUTE,true);date.setPadding(0,dp(5),0,0);card.addView(date);
        }
        card.setOnClickListener(v->choose.run());card.setFocusable(true);return card;
    }
    private static int subjectStripe(String name){
        int[] light={0xff164b9a,0xff8e3468,0xff00645d,0xff744313,0xff643ba5,0xffa83427,0xff4a6419,0xff075983,0xff87377e};
        int[] dark={0xff86baff,0xffffa1d7,0xff5bdacc,0xfff7bd73,0xffc0a1ff,0xffffa093,0xffb5d971,0xff72d1ff,0xffeba5ed};
        int i=Math.floorMod(name.trim().toLowerCase(Locale.ROOT).hashCode(),light.length);
        int shade=CustomThemes.contrast(WHITE,light[i])>=CustomThemes.contrast(WHITE,dark[i])?light[i]:dark[i];
        return shade;
    }
    private static int subjectTint(int color){
        return CustomThemes.tint(WHITE,color,.16f,INK);
    }
    private TextView tag(String value,int fill,int color){
        TextView t=label(value,11,color,true);t.setPadding(dp(7),dp(3),dp(7),dp(3));
        t.setBackground(rounded(fill,7,false));return t;
    }
    LinearLayout timetable(DiaryState state,LocalDate selected,int span,LocalDateTime now,boolean editing)throws JSONException{
        LinearLayout page=column();page.setPadding(dp(export?14:4),dp(6),dp(export?14:4),dp(14));
        LocalDate monday=ScheduleDay.monday(selected);
        boolean template=span==2;
        boolean daily=span==3;
        if(export)intro(page,"Расписание",template?"Шаблон повторяющихся занятий":daily?selected.format(DiaryPresentation.DAY):
            monday.format(DiaryPresentation.SHORT)+" – "+monday.plusDays(6).format(DiaryPresentation.SHORT));
        if(span==1||span==2)addScheduleMatrix(page,state,selected,template,now,editing);
        else addScheduleList(page,state,selected,monday,now,editing,daily);
        addTimetableConflicts(page,state,editing);
        return page;
    }
    private void addScheduleList(LinearLayout page,DiaryState state,LocalDate selected,LocalDate monday,LocalDateTime now,boolean editing,boolean daily)throws JSONException{
        Timetable.Occurrence focus=null;
        if(selected.equals(now.toLocalDate())&&!export&&!editing){
            focus=new ScheduleDay(state,selected,now).focus;
        }
        final Timetable.Occurrence target=focus;
        boolean targetInWeek=target!=null&&!target.date.isAfter(monday.plusDays(6));
        int week=state.academicWeek(selected);
        if(DiaryAppearance.showParity(context)&&week>0){
            TextView parity=label("Учебная неделя "+week+" · "+(week%2==0?"чётная":"нечётная"),12,MUTE,true);
            parity.setPadding(0,0,0,dp(8));page.addView(parity);
        }
        int displayed=0;
        for(int i=0;i<(daily?1:7);i++){
            LocalDate date=daily?selected:monday.plusDays(i);
            ScheduleDay day=new ScheduleDay(state,date,now);
            if(!daily&&!editing&&day.lessons.isEmpty())continue;
            displayed++;
            boolean today=date.equals(now.toLocalDate());
            LinearLayout divider=column();divider.setPadding(dp(11),dp(8),dp(11),dp(8));
            divider.setBackground(rounded(today?accentFill():EMPTY,12,false));
            String weekday=date.format(DiaryPresentation.DAY_NAME);
            weekday=weekday.substring(0,1).toUpperCase(DiaryPresentation.RU)+weekday.substring(1);
            TextView heading=label(weekday+" · "+date.format(DiaryPresentation.SHORT)+(today?" · Сегодня":""),daily?20:14,today?BLUE:INK,true);
            if(android.os.Build.VERSION.SDK_INT>=28)heading.setAccessibilityHeading(true);
            divider.addView(heading);addCard(page,divider);
            if(editing&&actions!=null)divider.setOnLongClickListener(v->actions.copyScheduleDay(date));
            if(date.equals(selected))scheduleAnchor=divider;
            if(today&&target!=null&&!targetInWeek){
                String nextText="Ближайшая: "+target.date.format(DiaryPresentation.SHORT)+" в "+target.start.format(Timetable.CLOCK)+" · "+target.lesson.subject;
                if(actions!=null){
                    Button link=action(nextText,"Ближайшая пара: "+nextText,()->actions.scheduleDay(target.date));
                    link.setMaxLines(2);page.addView(link,new LinearLayout.LayoutParams(-1,-2));
                }else page.addView(label(nextText,13,BLUE,true));
            }
            if(day.lessons.isEmpty()){
                TextView none=label("Пар нет",13,MUTE,false);
                none.setPadding(dp(11),0,0,dp(12));page.addView(none);
            }else for(Timetable.Occurrence o:day.lessons){
                Timetable.Gap gap=day.gaps.get(o.id());
                if(gap!=null){
                    long min=gap.minutes();
                    String duration=(min>=60?min/60+" ч":"")+(min%60==0?"":(min>=60?" ":"")+min%60+" мин");
                    TextView window=label("Окно · "+duration+"  |  "+gap.from.format(Timetable.CLOCK)+"–"+gap.until.format(Timetable.CLOCK),12,MUTE,true);
                    window.setPadding(dp(8),dp(2),dp(4),dp(9));page.addView(window);
                }
                boolean found=targetInWeek&&target.date.equals(o.date)&&target.id().equals(o.id());
                View tile=addScheduleLesson(page,day,o,found&&!o.date.equals(now.toLocalDate()),daily);
                if(found)scheduleAnchor=tile;
            }
        }
        if(displayed==0)empty(page,"На этой неделе нет пар.");
        // If the next class is a later day, its row may have been seen before a selected-date fallback.
        if(targetInWeek&&scheduleAnchor==null)scheduleAnchor=page;
    }
    private View addScheduleLesson(LinearLayout page,ScheduleDay day,Timetable.Occurrence o,boolean nextFromToday,boolean large){
        ScheduleDay.Status status=day.status(o);
        boolean movedAway=status==ScheduleDay.Status.MOVED_OUT;
        boolean cancelled=status==ScheduleDay.Status.CANCELLED,active=status==ScheduleDay.Status.LIVE,next=status==ScheduleDay.Status.NEXT||nextFromToday;
        boolean finished=status==ScheduleDay.Status.FINISHED;
        int mark=cancelled?RED:active&&!custom?0xff165a40:next||active?BLUE:BORDER;
        LinearLayout row=new LinearLayout(context);row.setGravity(Gravity.TOP);
        row.setPadding(dp(7),dp(large?14:10),dp(10),dp(large?14:10));row.setMinimumHeight(dp(large?92:66));
        row.setBackground(rounded(cancelled?PINK:active?SUBMITTED:next?accentFill():WHITE,14,true));
        View bar=new View(context);bar.setBackground(rounded(subjectStripe(o.lesson.subject),3,false));
        LinearLayout.LayoutParams bp=new LinearLayout.LayoutParams(dp(5),dp(large?54:38));bp.topMargin=dp(2);row.addView(bar,bp);
        LinearLayout time=column();time.setPadding(dp(7),0,dp(5),0);
        time.addView(label(o.start.format(Timetable.CLOCK),15,finished?MUTE:INK,true));
        time.addView(label(o.end.format(Timetable.CLOCK),12,MUTE,false));
        // Let the clock grow with the text setting instead of clipping digits at narrow widths.
        row.addView(time,new LinearLayout.LayoutParams(dp(DiaryAppearance.textScale()>1f?65:57),-2));
        LinearLayout details=column();row.addView(details,new LinearLayout.LayoutParams(0,-2,1));
        details.addView(label(o.lesson.subject,large?19:16,finished?MUTE:INK,true));
        String subtitle=o.lesson.room.isEmpty()?"":"Ауд. "+o.lesson.room;
        if(!o.lesson.type.isEmpty())subtitle+=(subtitle.isEmpty()?"":" · ")+o.lesson.type;
        if(!subtitle.isEmpty())details.addView(label(subtitle,13,MUTE,false));
        String badge=cancelled?"Отменено":movedAway?"Перенос на "+o.change.newDate.format(DiaryPresentation.SHORT)+" · "+o.change.start.format(Timetable.CLOCK):active?"Сейчас":next?"Следующая":status==ScheduleDay.Status.UNCERTAIN?"Чётность не определена":"";
        if(o.change!=null&&!cancelled&&!movedAway)badge+=(badge.isEmpty()?"":" · ")+"Перенесено с "+o.original.format(DiaryPresentation.SHORT);
        if(!badge.isEmpty())details.addView(label(badge,12,cancelled?RED:active||next?mark:MUTE,true));
        if(DiaryAppearance.showParity(context)&&!"all".equals(o.lesson.repeat))details.addView(label(o.lesson.cadence(),12,MUTE,false));
        if(export){
            if(!o.lesson.teacher.isEmpty())details.addView(label(o.lesson.teacher,12,MUTE,false));
            if(!o.lesson.notes.isEmpty())details.addView(label(o.lesson.notes,12,INK,false));
        }else if(actions!=null){
            row.setOnClickListener(v->actions.occurrence(o));row.setFocusable(true);
            row.setContentDescription(o.clock()+" · "+o.lesson.subject+(subtitle.isEmpty()?"":" · "+subtitle)+(badge.isEmpty()?"":" · "+badge));
        }
        addCard(page,row);return row;
    }
    private void addTimetableConflicts(LinearLayout page,DiaryState state,boolean editing)throws JSONException{
        if(actions!=null&&ScheduleAccess.editing(editing,export)){
            JSONObject q=state.timetable().pending();
            for(Iterator<String> keys=q.keys();keys.hasNext();){
                JSONObject e=q.getJSONObject(keys.next());
                if(e.has("issue"))page.addView(action("Разрешить конфликт расписания","Разрешить конфликт занятия",()->actions.timetableConflict(e)));
            }
            JSONObject exceptions=state.exceptions().pending();
            for(Iterator<String> keys=exceptions.keys();keys.hasNext();){
                JSONObject e=exceptions.getJSONObject(keys.next());
                if(e.has("issue"))page.addView(action("Конфликт разового изменения","Разрешить конфликт исключения",()->actions.exceptionConflict(e)));
            }
        }
    }
    private void addScheduleMatrix(LinearLayout page,DiaryState state,LocalDate selected,boolean template,LocalDateTime now,boolean editing)throws JSONException{
        TimetableMatrix grid=TimetableMatrix.build(state,selected,template);
        Timetable.Occurrence next=template?null:state.timetable().next(state.timetable().entries(),now);
        if(!export){
            boolean editable=ScheduleAccess.editing(editing,export);
            String hint=grid.slotCount==0?(editable?"Задай время пар, чтобы получить строки сетки.":"Время пар пока не задано."):
                editable?"Нажми «+» в ячейке, чтобы добавить пару.":template?"Повторяющиеся пары без привязки к дате. Листай дни вправо.":
                "Листай дни вправо. Нажми день в шапке, чтобы открыть его.";
            TextView tip=label(hint,12,MUTE,false);tip.setPadding(0,0,0,dp(8));page.addView(tip);

        }
        if(!template&&DiaryAppearance.showParity(context)&&state.academicWeek(selected)>0){
            int week=state.academicWeek(selected);page.addView(label("Учебная неделя "+week+" · "+(week%2==0?"чётная":"нечётная"),12,MUTE,true));
        }
        if(!template&&state.startDate()==null&&state.timetable().entries().stream().anyMatch(l->!"all".equals(l.repeat)))
            page.addView(label("Дата начала семестра не задана; пары с чередованием показаны вместе.",12,MUTE,false));
        int viewWidth=context.getResources().getConfiguration().screenWidthDp;
        int railWidth=ScheduleAccess.railWidth(viewWidth,export),dayWidth=ScheduleAccess.dayWidth(viewWidth,export);
        List<Integer> visibleDays=new ArrayList<>();
        for(int d=0;d<7;d++){
            int column=d;
            if(editing||grid.rows.stream().anyMatch(row->!row.cells.get(column).isEmpty()))visibleDays.add(d);
        }
        if(visibleDays.isEmpty()){empty(page,"Нет пар для показа.");return;}
        int weekWidth=visibleDays.size()*dayWidth;
        LinearLayout matrix=new LinearLayout(context);page.addView(matrix);
        LinearLayout rail=column();matrix.addView(rail,new LinearLayout.LayoutParams(dp(railWidth),-2));
        LinearLayout weekdayBody=column();
        if(export)matrix.addView(weekdayBody,new LinearLayout.LayoutParams(dp(weekWidth),-2));
        else{
            timetableHorizontal=new HorizontalScrollView(context);
            timetableHorizontal.setFillViewport(false);timetableHorizontal.setHorizontalScrollBarEnabled(true);
            timetableHorizontal.setScrollbarFadingEnabled(false);
            timetableHorizontal.addView(weekdayBody,new HorizontalScrollView.LayoutParams(-2,-2));
            matrix.addView(timetableHorizontal,new LinearLayout.LayoutParams(0,-2,1));
        }
        String[] days={"Пн","Вт","Ср","Чт","Пт","Сб","Вс"};
        LinearLayout header=new LinearLayout(context);
        for(int i:visibleDays){
            LocalDate date=grid.monday.plusDays(i);boolean isToday=!template&&date.equals(now.toLocalDate());
            LinearLayout cell=scheduleCell(isToday?accentFill():EMPTY);
            cell.addView(label(days[i]+(template?"":" · "+date.format(DiaryPresentation.SHORT)),13,isToday?BLUE:INK,true));
            if(isToday)cell.addView(label("Сегодня",10,BLUE,true));
            if(!template&&!export&&actions!=null){
                cell.setOnClickListener(v->actions.scheduleDay(date));cell.setFocusable(true);
                if(editing)cell.setOnLongClickListener(v->actions.copyScheduleDay(date));
                cell.setContentDescription("Открыть список с "+date.format(DiaryPresentation.DAY));
            }
            header.addView(cell,new LinearLayout.LayoutParams(dp(dayWidth),-1));
        }
        LinearLayout times=scheduleCell(EMPTY);times.addView(label("Время пар",12,INK,true));
        matrixRow(rail,weekdayBody,times,header,dp(52),railWidth,weekWidth);
        for(TimetableMatrix.Row row:grid.rows){
            LinearLayout week=new LinearLayout(context);
            for(int d:visibleDays){
                LocalDate date=grid.monday.plusDays(d);
                LinearLayout cell=scheduleCell(!template&&date.equals(now.toLocalDate())?accentFill():WHITE);
                week.addView(cell,new LinearLayout.LayoutParams(dp(dayWidth),-1));
                List<Timetable.Occurrence> classes=row.cells.get(d);
                if(classes.isEmpty()){
                    if(actions!=null&&ScheduleAccess.showEmptyAction(editing,export,true)){
                        TextView plus=label("+",24,BLUE,false);plus.setGravity(Gravity.CENTER);plus.setMinHeight(dp(38));
                        cell.addView(plus,new LinearLayout.LayoutParams(-1,-2));
                        TimetableMatrix.AddSelection value=grid.emptySelection(row,d);
                        cell.setOnClickListener(v->actions.addLessonAt(value.day,value.start,value.end));
                        cell.setFocusable(true);cell.setContentDescription("Добавить пару: "+days[d]+" "+row.clock());
                    }
                }else for(Timetable.Occurrence entry:classes){
                    boolean certain=entry.change!=null||entry.lesson.occurs(date,state.academicWeek(date));
                    boolean current=!template&&certain&&!entry.cancelled()&&!ScheduleDay.movedAway(entry)&&date.equals(now.toLocalDate())&&
                        !now.toLocalTime().isBefore(entry.start)&&now.toLocalTime().isBefore(entry.end);
                    boolean upcoming=next!=null&&entry.id().equals(next.id())&&date.equals(next.date);
                    LinearLayout lesson=column();lesson.setPadding(dp(4),dp(4),dp(4),dp(4));
                    lesson.setBackground(rounded(entry.cancelled()?PINK:current?SUBMITTED:upcoming?accentFill():EMPTY,7,false));
                    View stripe=new View(context);stripe.setBackground(rounded(subjectStripe(entry.lesson.subject),2,false));
                    LinearLayout.LayoutParams stroke=new LinearLayout.LayoutParams(-1,dp(4));stroke.bottomMargin=dp(4);lesson.addView(stripe,stroke);
                    TextView name=label(entry.lesson.subject,12,INK,true);
                    if(!export){name.setMaxLines(2);name.setEllipsize(TextUtils.TruncateAt.END);}lesson.addView(name);
                    if(!entry.lesson.room.isEmpty())lesson.addView(label("Ауд. "+entry.lesson.room,10,MUTE,false));
                    if(entry.cancelled())lesson.addView(label("Отменено",10,RED,true));
                    else if(ScheduleDay.movedAway(entry))lesson.addView(label("Перенос на "+entry.change.newDate.format(DiaryPresentation.SHORT),10,BLUE,true));
                    else if(current||upcoming||entry.change!=null)lesson.addView(label(current?"Сейчас":upcoming?"Следующая":"Перенос",10,BLUE,true));
                    if(DiaryAppearance.showParity(context)&&!"all".equals(entry.lesson.repeat))
                        lesson.addView(label("odd".equals(entry.lesson.repeat)?"Нечётные":"Чётные",10,MUTE,false));
                    LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.bottomMargin=dp(3);cell.addView(lesson,p);
                    if(actions!=null){
                        lesson.setOnClickListener(v->{if(template)actions.lesson(entry.lesson);else actions.occurrence(entry);});
                        lesson.setContentDescription(entry.lesson.subject+(entry.lesson.room.isEmpty()?"":" · "+entry.lesson.room)+" · "+entry.clock());
                        lesson.setFocusable(true);
                    }
                }
            }
            LinearLayout interval=scheduleCell(row.slot==null?(custom?WORK:0xfffff3e6):EMPTY);
            interval.addView(label(row.slot==null?"Вне сетки":row.slot.number+"-я пара",12,row.slot==null?MUTE:INK,true));
            interval.addView(label(row.clock(),10,MUTE,false));
            matrixRow(rail,weekdayBody,interval,week,dp(60),railWidth,weekWidth);
        }
        if(grid.rows.isEmpty())empty(page,"Нет занятий или интервалов.");
        if(actions!=null&&ScheduleAccess.editing(editing,export)&&(grid.slotCount==0||grid.rows.size()>grid.slotCount))
            page.addView(action("Настроить время пар","Изменить интервалы пар",actions::pairSlots));
    }
    private LinearLayout scheduleCell(int color){
        LinearLayout box=column();box.setPadding(dp(4),dp(5),dp(4),dp(5));box.setBackground(rounded(color,0,true));
        return box;
    }
    private void matrixRow(LinearLayout rail,LinearLayout body,LinearLayout left,LinearLayout right,int min,int railWidth,int weekWidth){
        int unspec=View.MeasureSpec.makeMeasureSpec(0,View.MeasureSpec.UNSPECIFIED);
        left.measure(View.MeasureSpec.makeMeasureSpec(dp(railWidth),View.MeasureSpec.EXACTLY),unspec);
        right.measure(View.MeasureSpec.makeMeasureSpec(dp(weekWidth),View.MeasureSpec.EXACTLY),unspec);
        int h=Math.max(min,Math.max(left.getMeasuredHeight(),right.getMeasuredHeight()));
        rail.addView(left,new LinearLayout.LayoutParams(dp(railWidth),h));
        body.addView(right,new LinearLayout.LayoutParams(dp(weekWidth),h));
    }
    void removed(LinearLayout parent,String id,JSONObject edit){
        LinearLayout c=paper();c.addView(label("Работа больше не отображается на ПК",15,RED,true));
        if(actions!=null)c.addView(action("Посмотреть правку","Показать несинхронизированную правку",()->actions.removed(id,edit)));
        addCard(parent,c);
    }
}
