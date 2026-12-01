package kz.diary.local;

import android.app.Activity;
import android.app.AlertDialog;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.widget.*;
import java.text.DateFormat;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.LocalDateTime;
import android.Manifest;
import android.content.ClipData;
import android.view.DragEvent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import javax.net.ssl.SSLException;
import org.json.*;

public final class DiaryActivity extends Activity {
    private int INK, SECONDARY, BLUE, BACK;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final AtomicBoolean polling = new AtomicBoolean();
    private final Runnable ticker = new Runnable(){public void run(){refresh(false);handler.postDelayed(this,18000);}};
    private DiaryStore store;
    private DiaryState shown;
    private LinearLayout cards,scheduleBar;
    private TextView info;
    private ScrollView scroll;
    private Button exportButton;
    private final LinearLayout[] modeTabs=new LinearLayout[4];
    private final TextView[] modeLabels=new TextView[4];
    private final DockIcon[] dockIcons=new DockIcon[4];
    private LinearLayout controls,footer,dragTargets;
    private HorizontalScrollView horizontal;
    private int mode=0,metric=0;
    private LocalDate journalDate=LocalDate.now(),timetableDate=LocalDate.now();
    private int timetableSpan=0;
    private int savedScheduleX=0;
    private boolean scheduleAutoJump=true;
    private boolean timetableEditing;
    private List<String[]> scheduleCopy=Collections.emptyList();
    private static final int DAY_SPAN=3;
    private LocalDate nearbySchedule(LocalDate date,int direction,boolean include){
        try{return shown==null?date.plusDays(include?0:direction):ScheduleDay.visibleDay(shown,date,direction,timetableEditing,include);}
        catch(JSONException ex){return date.plusDays(include?0:direction);}
    }
    private static final String[] DAY_LABELS={"Понедельник","Вторник","Среда","Четверг","Пятница","Суббота","Воскресенье"};
    private String contentKey="";
    private boolean jumpCurrent=true, exporting=false,dragging=false;
    private int poolLimit=18;
    private static final int LEGACY_EXPORT_PERMISSION=70,NOTIFICATION_PERMISSION=71;
    private int pendingLead=15;
    private String alertSnapshot="";
    private final DiaryContent.Actions actions=new DiaryContent.Actions(){
        public void task(DiaryState.Task task){if(task.conflict.isEmpty())editDialog(task);else conflictDialog(task);}
        public void quick(DiaryState.Task task){saveEdit(task,"done".equals(task.status)?"not_done":"done",null);}
        public void removed(String id,JSONObject edit){removedDialog(id,edit);}
        public void day(LocalDate date){dayActions(date);}
        public void scheduled(DiaryState.Task task,LocalDate date){scheduledActions(task,date);}
        public void personal(PlanState.Personal item){personalActions(item);}
        public void chooseDay(DiaryState.Task task){pickDay("Запланировать работу",day->schedule(task,null,day));}
        public boolean drag(View source,DiaryState.Task task){return beginDrag(source,task);}
        public void dropTarget(View view,LocalDate date){configureDrop(view,date);}
        public void more(){poolLimit+=24;contentKey="";render();}
        public void allWorks(){showCatalog(null);}
        public void planConflict(JSONObject edit){planConflictActions(edit);}
        public void lesson(Timetable.Lesson l){if(ScheduleAccess.tap(timetableEditing,false,true)==ScheduleAccess.Tap.EDIT)lessonActions(l);else lessonDetails(l,null);}
        public void occurrence(Timetable.Occurrence o){if(ScheduleAccess.tap(timetableEditing,false,true)==ScheduleAccess.Tap.EDIT)occurrenceActions(o);else lessonDetails(o.lesson,o);}
        public void scheduleDay(LocalDate date){openScheduleListAt(date);}
        public boolean copyScheduleDay(LocalDate date){return copyScheduleDayFields(date);}
        public void addLesson(LocalDate date){if(timetableEditing)editLesson(null,date);}
        public void addLessonAt(LocalDate date,LocalTime start,LocalTime end){if(timetableEditing)editLesson(null,date,start,end);}
        public void pairSlots(){if(timetableEditing)managePairSlots();}
        public void timetableConflict(JSONObject e){if(timetableEditing)timetableConflictActions(e);}
        public void exceptionConflict(JSONObject e){if(timetableEditing)exceptionConflictActions(e);}
    };
    private String filterSubject=null;
    private int filterWeek=0;
    private boolean onlyOpen=false, active=false;
    private String syncError="";
    private volatile long nextAutomaticAttempt;

    @Override public void onCreate(Bundle state){
        DiaryAppearance.apply(this);
        final boolean dark=DiaryAppearance.usingDark(this);
        if(dark)setTheme(android.R.style.Theme_Material_NoActionBar);
        super.onCreate(state);INK=DiaryContent.INK;SECONDARY=DiaryContent.MUTE;BLUE=DiaryContent.BLUE;BACK=DiaryContent.PAPER;
        store=new DiaryStore(this);
        mode=DiaryAppearance.startup(this);
        if(state!=null){
            mode=state.getInt("mode");metric=state.getInt("metric");filterWeek=state.getInt("filterWeek");
            filterSubject=state.getString("filterSubject");onlyOpen=state.getBoolean("onlyOpen");
            String day=state.getString("journalDate");if(day!=null)journalDate=LocalDate.parse(day);
            String timetableDay=state.getString("timetableDate");if(timetableDay!=null)timetableDate=LocalDate.parse(timetableDay);
            timetableSpan=state.getInt("timetableSpan",0);savedScheduleX=state.getInt("scheduleX",0);timetableEditing=mode==3&&state.getBoolean("timetableEditing");
        }
        getWindow().setStatusBarColor(BACK);
        getWindow().setNavigationBarColor(BACK);
        getWindow().getDecorView().setSystemUiVisibility(dark?0:View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        LinearLayout root=column();root.setBackgroundColor(BACK);
        root.setOnApplyWindowInsetsListener((v,insets)->{
            if(android.os.Build.VERSION.SDK_INT>=30){
                android.graphics.Insets top=insets.getInsets(WindowInsets.Type.statusBars()|WindowInsets.Type.displayCutout());
                android.graphics.Insets bottom=insets.getInsets(WindowInsets.Type.navigationBars()|WindowInsets.Type.ime());
                v.setPadding(top.left,top.top,top.right,bottom.bottom);
            } else v.setPadding(insets.getSystemWindowInsetLeft(),insets.getSystemWindowInsetTop(),insets.getSystemWindowInsetRight(),insets.getSystemWindowInsetBottom());
            return insets;
        });
        setContentView(root);
        LinearLayout header=column();header.setPadding(dp(16),dp(15),dp(16),dp(8));root.addView(header);
        info=text("Читаю записи на телефоне…",12,SECONDARY,false);header.addView(info);
        scheduleBar=column();scheduleBar.setPadding(dp(10),0,dp(10),dp(4));scheduleBar.setVisibility(View.GONE);root.addView(scheduleBar);
        scroll=new ScrollView(this);scroll.setFillViewport(true);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        cards=column();cards.setPadding(dp(10),dp(4),dp(10),dp(15));scroll.addView(cards);
        footer=column();footer.setPadding(dp(10),dp(3),dp(10),dp(4));footer.setBackgroundColor(BACK);root.addView(footer);

        dragTargets=new LinearLayout(this);dragTargets.setVisibility(View.GONE);footer.addView(dragTargets);
        controls=new LinearLayout(this);controls.setGravity(Gravity.CENTER_VERTICAL);footer.addView(controls);
        LinearLayout modes=new LinearLayout(this);modes.setGravity(Gravity.CENTER_VERTICAL);modes.setPadding(dp(3),dp(2),dp(3),dp(2));
        modes.setBackground(back(DiaryContent.WHITE,15));footer.addView(modes);
        for(int i=0;i<4;i++){
            final int index=i;
            LinearLayout item=column();item.setGravity(Gravity.CENTER);item.setContentDescription(DiaryPresentation.MODES[i]);item.setFocusable(true);
            DockIcon glyph=new DockIcon(i);item.addView(glyph,new LinearLayout.LayoutParams(dp(22),dp(20)));
            TextView label=text(DiaryPresentation.MODES[i],11,INK,true);label.setGravity(Gravity.CENTER);item.addView(label);
            item.setOnClickListener(v->{
                if(mode==index)return;
                mode=index;timetableEditing=false;contentKey="";horizontal=null;
                if(mode==3){timetableDate=LocalDate.now();timetableSpan=0;scheduleAutoJump=true;savedScheduleX=0;}
                scroll.scrollTo(0,0);render();
            });
            modeTabs[i]=item;modeLabels[i]=label;dockIcons[i]=glyph;
            LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,dp(48),1);p.leftMargin=dp(2);p.rightMargin=dp(2);modes.addView(item,p);
        }
        header.setPadding(dp(12),dp(6),dp(12),dp(4));
        loadCached();
    }
    @Override protected void onSaveInstanceState(Bundle out){
        super.onSaveInstanceState(out);out.putInt("mode",mode);out.putInt("metric",metric);out.putInt("filterWeek",filterWeek);
        out.putString("filterSubject",filterSubject);out.putBoolean("onlyOpen",onlyOpen);out.putString("journalDate",journalDate.toString());out.putString("timetableDate",timetableDate.toString());out.putInt("timetableSpan",timetableSpan);out.putInt("scheduleX",mode==3&&horizontal!=null?horizontal.getScrollX():savedScheduleX);out.putBoolean("timetableEditing",timetableEditing);
    }
    @Override public void onStart(){super.onStart();active=true;LessonAlerts.rearm(this);handler.post(ticker);}
    @Override public void onStop(){active=false;handler.removeCallbacks(ticker);super.onStop();}
    private LinearLayout column(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);return l;}
    private int dp(int n){return Math.round(getResources().getDisplayMetrics().density*n);}
    private TextView text(String value,int size,int color,boolean bold){
        TextView result=new TextView(this); result.setText(value);result.setTextSize(size*DiaryAppearance.textScale());result.setTextColor(color);
        if(bold)result.setTypeface(null,Typeface.BOLD);
        return result;
    }
    private Button button(String value,View.OnClickListener onClick){
        Button button=new Button(this,null,android.R.attr.borderlessButtonStyle);
        button.setAllCaps(false);button.setText(value);button.setTextColor(BLUE);button.setTextSize(13);
        button.setPadding(dp(8),0,dp(8),0);button.setSingleLine(true);button.setEllipsize(android.text.TextUtils.TruncateAt.END);
        button.setOnClickListener(onClick);return button;
    }
    private int accentTint(){return DiaryContent.accentFill();}
    private GradientDrawable back(int color,int radius){
        GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));return d;
    }
    private void loadCached(){
        DiaryStore.IO.execute(()->{
            try{deliver(store.read(),null);}catch(Exception e){deliver(null,"Не удалось прочитать записи на телефоне.");}
        });
    }
    private void deliver(DiaryState state,String error){
        handler.post(()->{if(isDestroyed())return;if(state!=null)shown=state;if(error!=null)syncError=error;render();if(state!=null)refreshLessonAlerts(false);});
    }
    private void refresh(boolean manual){
        if(!manual && android.os.SystemClock.elapsedRealtime()<nextAutomaticAttempt)return;
        if(!polling.compareAndSet(false,true)){if(manual)toast("Синхронизация уже выполняется.");return;}
        if(manual){syncError="Синхронизация…";render();}
        DiaryStore.IO.execute(()->{
            try{
                DiaryState s=store.read();
                if(s.pairing()==null){deliver(s,"");return;}
                deliver(store.sync(),"");nextAutomaticAttempt=0;
            } catch(Exception e){
                nextAutomaticAttempt=android.os.SystemClock.elapsedRealtime()+10000;
                try{deliver(store.read(),friendly(e));}catch(Exception ignored){deliver(null,"Не удалось прочитать сохранённую копию.");}
            }finally{polling.set(false);}
        });
    }
    private String friendly(Exception e){
        if(e instanceof SSLException)return "Не совпал отпечаток ПК или не удалось установить защищённое соединение.";
        if(e instanceof java.net.SocketTimeoutException || e instanceof java.net.ConnectException || e instanceof java.net.NoRouteToHostException)
            return "ПК недоступен. Правки остаются на телефоне.";
        if(e instanceof JSONException)return "ПК вернул данные в неизвестном формате.";
        if(e instanceof java.io.IOException && e.getMessage()!=null &&
                (e.getMessage().startsWith("ПК ")||e.getMessage().startsWith("Нет ")||e.getMessage().startsWith("Дневник")||e.getMessage().startsWith("Несовместимая")))return e.getMessage();
        if(e instanceof IllegalStateException || e instanceof IllegalArgumentException)return e.getMessage();
        return "Не удалось подключиться или сохранить данные.";
    }
    private void toast(String t){Toast.makeText(this,t,Toast.LENGTH_SHORT).show();}
    private void render(){
        for(int i=0;i<modeTabs.length;i++){
            modeTabs[i].setBackground(back(mode==i?accentTint():DiaryContent.WHITE,12));
            modeLabels[i].setTextColor(mode==i?BLUE:SECONDARY);modeTabs[i].setSelected(mode==i);
            dockIcons[i].active=mode==i;dockIcons[i].invalidate();
        }
        if(shown==null){if(!syncError.isEmpty())info.setText(syncError);return;}
        try{
            Pairing p=shown.pairing();long last=shown.data.optLong("lastSync");
            JSONObject pending=shown.queue(),planPending=shown.plan().pending(),timetablePending=shown.timetable().pending(),exceptionPending=shown.exceptions().pending();
            JSONObject slotPending=shown.slots().pending();int queued=0,conflicts=0;
            if(slotPending!=null){if(slotPending.has("issue"))conflicts++;else queued++;}
            for(JSONObject q:new JSONObject[]{pending,planPending,timetablePending,exceptionPending})for(Iterator<String> it=q.keys();it.hasNext();){
                if(q.getJSONObject(it.next()).has("issue"))conflicts++;else queued++;
            }
            String current=p==null?(mode==3?"Хранится на телефоне":"Подключи Windows по Wi‑Fi"):last>0?"Подтверждено ПК в "+DateFormat.getTimeInstance(DateFormat.SHORT).format(new Date(last)):"Пока не синхронизовано";
            int academicWeek=shown.academicWeek(LocalDate.now());
            if(academicWeek>0)current+="  ·  Учебная неделя "+academicWeek;
            else if(academicWeek==0)current+="  ·  До начала семестра";
            if(queued>0)current+="\nСохранено на телефоне, ждёт ПК: "+queued;
            if(conflicts>0)current+="\nТребуется решение: "+conflicts;
            if(planPending.length()>0&&!shown.plan().supported())current+="\nДля обмена ежедневником обнови «Дневник» на ПК.";
            if(((timetablePending.length()>0&&!shown.timetable().supported())||(exceptionPending.length()>0&&!shown.exceptions().supported()))&&p!=null)current+="\nДля обмена расписанием обнови «Дневник» на ПК.";
            if(slotPending!=null&&p!=null&&!shown.slots().supported())current+="\nДля обмена временем пар обнови «Дневник» на ПК.";
            if(slotPending!=null&&slotPending.has("issue"))current+="\nКонфликт времени пар: ⋯ → Настройки → Время пар.";
            info.setText(current+(syncError.isEmpty()?"":"\n"+syncError));
            if(exportButton!=null)exportButton.setEnabled((p!=null||mode==3)&&!exporting);
            String nextKey=mode+"|"+metric+"|"+filterWeek+"|"+onlyOpen+"|"+filterSubject+"|"+journalDate+"|"+LocalDate.now()+"|"+
                    shown.data.optString("revision")+"|"+shown.data.optString("planning")+"|"+pending+"|"+planPending+"|"+poolLimit
                    +(mode!=3?"":"|"+timetableDate+"|"+timetableSpan+"|"+timetableEditing+"|"+LocalTime.now().withSecond(0).withNano(0)+"|"+timetablePending+"|"+exceptionPending+"|"+slotPending);
            if(contentKey.equals(nextKey)||dragging)return;
            contentKey=nextKey;
            int x=horizontal==null?0:horizontal.getScrollX(),y=scroll.getScrollY();
            layoutControls();
            controls.setVisibility(p==null&&mode!=3?View.GONE:View.VISIBLE);
            cards.removeAllViews();horizontal=null;
            DiaryContent ui=new DiaryContent(this,false,actions);
            scheduleBar.setVisibility(mode==3?View.VISIBLE:View.GONE);
            if(mode==3){
                LocalDateTime scheduleNow=LocalDateTime.now();
                String navKey=timetableDate+"|"+timetableSpan+"|"+timetableEditing+"|"+scheduleNow.toLocalDate();
                if(!navKey.equals(scheduleBar.getTag())){
                    scheduleBar.removeAllViews();
                    scheduleBar.addView(scheduleNavigation(scheduleNow.toLocalDate()),new LinearLayout.LayoutParams(-1,-2));
                    scheduleBar.setTag(navKey);
                }
                cards.addView(ui.timetable(shown,timetableDate,timetableSpan,scheduleNow,timetableEditing),new LinearLayout.LayoutParams(-1,-2));
                horizontal=ui.timetableHorizontal;
                if(horizontal!=null){
                    final int keep=savedScheduleX!=0?savedScheduleX:x;savedScheduleX=0;
                    HorizontalScrollView h=horizontal;h.post(()->h.scrollTo(keep,0));
                }
            }
            else if(p==null){
                ui.empty(cards,"На ПК включи локальный доступ в «Дневнике», потом введи адрес, отпечаток и ключ на телефоне.");
                cards.addView(button("Подключить ПК",v->pairDialog()));
                cards.addView(button("Настройки",v->DiaryAppearance.show(this,this::recreate,this::reminderSettings,this::managePairSlots)));
            }else if(mode==0){
                horizontal=new HorizontalScrollView(this);horizontal.setFillViewport(false);horizontal.setHorizontalScrollBarEnabled(true);
                horizontal.setScrollbarFadingEnabled(false);
                int start=filterWeek==0?1:filterWeek,end=filterWeek==0?Math.max(1,shown.diary().getInt("weeks")):filterWeek;
                horizontal.addView(ui.table(shown,filterSubject,onlyOpen,start,end,academicWeek),new HorizontalScrollView.LayoutParams(-2,-2));
                cards.addView(horizontal,new LinearLayout.LayoutParams(-1,-2));
                if(maybeJump(academicWeek))x=dp(DiaryContent.LEFT+Math.max(0,academicWeek-2)*DiaryContent.COLUMN);
                final int keep=x;HorizontalScrollView h=horizontal;h.post(()->h.scrollTo(keep,0));
            }else if(mode==1)cards.addView(ui.chart(shown,metric),new LinearLayout.LayoutParams(-1,-2));
            else cards.addView(ui.journal(shown,journalDate,LocalDate.now(),poolLimit),new LinearLayout.LayoutParams(-1,-2));
            // Deleted tasks with unsent edits remain reachable in all interactive modes.
            for(Iterator<String> it=pending.keys();it.hasNext();){
                String id=it.next();if(shown.find(id)==null)ui.removed(cards,id,pending.getJSONObject(id));
            }
            if(mode==3&&timetableSpan==0&&scheduleAutoJump){
                scheduleAutoJump=false;
                final View target=ui.scheduleAnchor;
                // Measure after insertion, then scroll within the list while keeping its controls pinned.
                scroll.post(()->{
                    if(target==null||!target.isShown()||!hasScheduleTarget(target))return;
                    android.graphics.Rect bounds=new android.graphics.Rect();
                    target.getDrawingRect(bounds);scroll.offsetDescendantRectToMyCoords(target,bounds);
                    scroll.scrollTo(0,Math.max(0,bounds.top-dp(6)));
                });
            }else scroll.post(()->scroll.scrollTo(0,y));
        }catch(Exception e){contentKey="";info.setText("Не удалось показать копию дневника. Не удаляй приложение.");}
    }
    private boolean hasScheduleTarget(View target){
        android.view.ViewParent par=target.getParent();
        while(par!=null&&par!=scroll)par=par.getParent();
        return par==scroll&&mode==3&&timetableSpan==0;
    }
    private boolean maybeJump(int academicWeek){
        if(!jumpCurrent || filterWeek!=0 || academicWeek<1)return false;
        jumpCurrent=false;return true;
    }
    private final class DockIcon extends View {
        final int kind;
        final android.graphics.Paint p=new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        boolean active;
        DockIcon(int kind){super(DiaryActivity.this);this.kind=kind;setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);}
        @Override protected void onDraw(android.graphics.Canvas c){
            c.save();c.scale(getWidth()/24f,getHeight()/22f);
            p.setColor(active?BLUE:SECONDARY);p.setStrokeWidth(1.65f);p.setStrokeCap(android.graphics.Paint.Cap.ROUND);p.setStyle(android.graphics.Paint.Style.STROKE);
            if(kind==0){
                c.drawRoundRect(4,3,20,19,2,2,p);c.drawLine(4,8,20,8,p);c.drawLine(4,13,20,13,p);c.drawLine(10,8,10,19,p);c.drawLine(15,8,15,19,p);
            }else if(kind==1){
                c.drawLine(4,18,21,18,p);c.drawLine(7,15,7,11,p);c.drawLine(12,15,12,7,p);c.drawLine(17,15,17,4,p);
            }else if(kind==2){
                c.drawRoundRect(4,3,20,19,2,2,p);c.drawLine(4,8,20,8,p);c.drawLine(8,1.5f,8,5,p);c.drawLine(16,1.5f,16,5,p);
                c.drawLine(8,12,15,12,p);c.drawLine(8,15,13,15,p);
            }else{
                c.drawCircle(12,11,8,p);c.drawLine(12,11,12,6,p);c.drawLine(12,11,16,13,p);
            }
            c.restore();
        }
    }
    private void control(Button b,float weight){
        b.setMinWidth(0);b.setMinimumWidth(0);b.setMinHeight(dp(38));
        b.setPadding(dp(3),0,dp(3),0);b.setTextSize(12f);
        controls.addView(b,new LinearLayout.LayoutParams(0,dp(45),weight));
    }
    private void resetView(){contentKey="";scroll.scrollTo(0,0);render();}
    private void layoutControls(){
        controls.removeAllViews();
        Button local;
        if(mode==0){
            int active=(filterSubject==null?0:1)+(filterWeek==0?0:1)+(onlyOpen?1:0);
            local=button("≡  Фильтры"+(active==0?"":" · "+active),v->filterMenu());
        }else if(mode==1){
            local=button(DiaryPresentation.METRICS[metric]+"  ▾",v->new AlertDialog.Builder(this).setSingleChoiceItems(
                DiaryPresentation.METRICS,metric,(d,n)->{metric=n;d.dismiss();resetView();}).show());
        }else if(mode==3){
            local=button(timetableEditing?"Готово":"Редактор",v->{
                timetableEditing=!timetableEditing;
                if(timetableEditing)resetView();else{contentKey="";render();}
            });
        }else{
            local=button("⌕  Все работы",v->showCatalog(null));
            Button page=button("Неделя  ▾",v->new AlertDialog.Builder(this)
                .setTitle(DiaryPresentation.weekTitle(shown,DiaryPresentation.monday(journalDate)))
                .setItems(new String[]{"Предыдущая неделя","Эта неделя","Следующая неделя"},(d,n)->{
                    journalDate=n==1?LocalDate.now():journalDate.plusWeeks(n==0?-1:1);resetView();
                }).show());
            control(page,1.05f);
        }
        local.setBackground(back(accentTint(),11));control(local,1.45f);
        exportButton=button("↑ PNG",v->shareCurrent());exportButton.setContentDescription("Поделиться, сохранить PNG в галерею");
        exportButton.setEnabled(!exporting);control(exportButton,.75f);
        Button menu=button("⋯",v->new AlertDialog.Builder(this).setItems(mode==3?
                timetableEditing?new String[]{"Синхронизировать","Подключение ПК / Wi‑Fi","Настройки","Шаблон повторяющихся пар","Копировать пары дня"}:
                new String[]{"Синхронизировать","Подключение ПК / Wi‑Fi","Настройки","Шаблон повторяющихся пар"}:
                new String[]{"Синхронизировать","Подключение ПК / Wi‑Fi","Настройки"},(d,n)->{
            if(n==0)refresh(true);else if(n==1)pairDialog();else if(n==2)DiaryAppearance.show(this,this::recreate,this::reminderSettings,this::managePairSlots);
            else if(n==3)changeSchedule(timetableDate,2,true);else if(timetableEditing)copyScheduleDayFields(timetableDate);
        }).show());
        menu.setContentDescription("Ещё: синхронизация, подключение и настройки");control(menu,.55f);
    }
    private void changeSchedule(LocalDate date,int span,boolean resetHorizontal){
        if(date.equals(timetableDate)&&span==timetableSpan&&!scheduleAutoJump)return;
        timetableDate=date;timetableSpan=span;
        if(resetHorizontal){horizontal=null;savedScheduleX=0;}
        resetView();
    }
    private void openScheduleListAt(LocalDate date){
        scheduleAutoJump=true;
        changeSchedule(date,0,true);
    }
    private Button scheduleButton(String value,String description,boolean selected,View.OnClickListener click){
        Button b=button(value,click);
        b.setTextSize(13*DiaryAppearance.textScale());
        b.setTextColor(selected?BLUE:INK);b.setSelected(selected);
        b.setTypeface(null,selected?Typeface.BOLD:Typeface.NORMAL);
        b.setMinWidth(0);b.setMinimumWidth(0);b.setPadding(dp(2),0,dp(2),0);
        if(description!=null)b.setContentDescription(description);
        android.graphics.drawable.Drawable fill=back(selected?accentTint():DiaryContent.WHITE,11);
        android.content.res.ColorStateList ripple=android.content.res.ColorStateList.valueOf((BLUE&0x00ffffff)|0x22000000);
        b.setBackground(new android.graphics.drawable.RippleDrawable(ripple,fill,null));
        return b;
    }
    private void addScheduleControl(LinearLayout row,Button control,float weight){
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,dp(48),weight);
        p.leftMargin=dp(2);p.rightMargin=dp(2);row.addView(control,p);
    }
    private void pickScheduleDate(){
        LocalDate t=timetableDate;int span=timetableSpan==2?0:timetableSpan;
        new android.app.DatePickerDialog(this,(v,y,m,d)->{
            LocalDate picked=LocalDate.of(y,m+1,d);
            if(span==0)openScheduleListAt(picked);else changeSchedule(span==DAY_SPAN?nearbySchedule(picked,1,true):picked,span,true);
        },
            t.getYear(),t.getMonthValue()-1,t.getDayOfMonth()).show();
    }
    private LinearLayout scheduleNavigation(LocalDate today){
        LinearLayout top=column();top.setPadding(dp(4),dp(3),dp(4),0);
        LinearLayout titleRow=new LinearLayout(this);titleRow.setGravity(Gravity.CENTER_VERTICAL);
        TextView title=text("Расписание",24,INK,true);
        if(android.os.Build.VERSION.SDK_INT>=28)title.setAccessibilityHeading(true);
        titleRow.addView(title,new LinearLayout.LayoutParams(0,-2,1));
        Button dayButton=scheduleButton("День","Расписание одного дня",timetableSpan==DAY_SPAN,
            v->changeSchedule(nearbySchedule(today,1,true),DAY_SPAN,true));
        titleRow.addView(dayButton,new LinearLayout.LayoutParams(dp(92),dp(48)));top.addView(titleRow);
        LinearLayout modes=new LinearLayout(this);top.addView(modes);
        addScheduleControl(modes,scheduleButton("Список",null,timetableSpan==0,v->openScheduleListAt(timetableDate)),1);
        addScheduleControl(modes,scheduleButton("Сетка недели",null,timetableSpan==1,v->changeSchedule(timetableDate,1,true)),1);
        if(timetableSpan!=2){
            LinearLayout navigation=new LinearLayout(this);
            LinearLayout.LayoutParams space=new LinearLayout.LayoutParams(-1,-2);space.topMargin=dp(8);top.addView(navigation,space);
            boolean daily=timetableSpan==DAY_SPAN;
            navigation.addView(scheduleButton("‹",daily?"Предыдущий день":"Предыдущая неделя",false,
                v->changeSchedule(daily?nearbySchedule(timetableDate,-1,false):timetableDate.minusDays(7),timetableSpan,false)),new LinearLayout.LayoutParams(dp(48),dp(48)));
            LocalDate monday=ScheduleDay.monday(timetableDate);
            String date=daily?DAY_LABELS[timetableDate.getDayOfWeek().getValue()-1]+" · "+timetableDate.format(DiaryPresentation.SHORT):
                monday.format(DiaryPresentation.SHORT)+" – "+monday.plusDays(6).format(DiaryPresentation.SHORT);
            Button datePicker=scheduleButton(date,"Выбрать дату: "+date,false,v->pickScheduleDate());
            if(daily)datePicker.setTextSize(16*DiaryAppearance.textScale());
            addScheduleControl(navigation,datePicker,1);
            navigation.addView(scheduleButton("›",daily?"Следующий день":"Следующая неделя",false,
                v->changeSchedule(daily?nearbySchedule(timetableDate,1,false):timetableDate.plusDays(7),timetableSpan,false)),new LinearLayout.LayoutParams(dp(48),dp(48)));
        }else{
            TextView template=text("Шаблон повторяющихся пар",13,SECONDARY,true);
            template.setPadding(dp(6),dp(8),0,dp(4));top.addView(template);
        }
        if(timetableEditing){
            LinearLayout edit=new LinearLayout(this);
            LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.topMargin=dp(7);top.addView(edit,p);
            addScheduleControl(edit,scheduleButton("+ Пара","Добавить пару",true,v->editLesson(null,timetableDate)),1);
            addScheduleControl(edit,scheduleButton("Время пар",null,true,v->managePairSlots()),1);
        }
        return top;
    }
    private void lessonDetails(Timetable.Lesson lesson,Timetable.Occurrence occurrence){
        LinearLayout body=dialogBody();ScrollView scroll=new ScrollView(this);scroll.addView(body);
        String day=occurrence==null?DAY_LABELS[lesson.day-1]:occurrence.date.format(DiaryPresentation.DAY);
        String clock=occurrence==null?lesson.clock():occurrence.clock();
        body.addView(text(day+" · "+clock,15,INK,true));
        if(occurrence!=null&&occurrence.cancelled())body.addView(text("Отменено",13,DiaryContent.RED,true));
        if(occurrence!=null&&occurrence.change!=null&&!occurrence.cancelled())
            body.addView(text(ScheduleDay.movedAway(occurrence)?
                "Перенесено на "+occurrence.change.newDate.format(DiaryPresentation.DAY)+" · "+occurrence.change.start.format(Timetable.CLOCK):
                "Перенесено с "+occurrence.original.format(DiaryPresentation.DAY),13,BLUE,true));
        if(!lesson.room.isEmpty())body.addView(text("Аудитория: "+lesson.room,14,INK,false));
        if(!lesson.type.isEmpty())body.addView(text(lesson.type,14,INK,false));
        if(!lesson.teacher.isEmpty())body.addView(text("Преподаватель: "+lesson.teacher,14,INK,false));
        if(!lesson.notes.isEmpty())body.addView(text(lesson.notes,14,INK,false));
        if(DiaryAppearance.showParity(this))body.addView(text(lesson.cadence(),13,SECONDARY,false));
        new AlertDialog.Builder(this).setTitle(lesson.subject).setView(scroll).setPositiveButton("Закрыть",null).show();
    }
    private void occurrenceActions(Timetable.Occurrence o){
        boolean configurable=o.change!=null||"all".equals(o.lesson.repeat)||(shown!=null&&shown.academicWeek(o.original)>0);
        if(!configurable){lessonActions(o.lesson);return;}
        ArrayList<String> options=new ArrayList<>();
        options.add("Изменить повторяющееся занятие");
        if(!o.cancelled()&&!ScheduleDay.movedAway(o)){options.add("Перенести только эту пару");options.add("Отменить только эту пару");}
        if(o.change!=null)options.add("Вернуть по шаблону");
        new AlertDialog.Builder(this).setTitle(o.lesson.subject+" · "+o.original.format(DiaryPresentation.DAY))
            .setItems(options.toArray(new String[0]),(d,n)->{
                String action=options.get(n);
                if(n==0)lessonActions(o.lesson);
                else if(action.startsWith("Перенести"))moveOccurrence(o);
                else if(action.startsWith("Отменить")){
                    new AlertDialog.Builder(this).setMessage("Отменить только занятие "+o.original.format(DiaryPresentation.DAY)+"?")
                        .setNegativeButton("Назад",null).setPositiveButton("Отменить пару",(x,y)->userWrite(state->state.exceptions().stage(o.id(),o.change,
                            new LessonExceptions.Change(o.lesson.id,o.original,true,null,null,null)))).show();
                }else userWrite(state->state.exceptions().stage(o.id(),o.change,null));
            }).show();
    }
    private void moveOccurrence(Timetable.Occurrence o){
        LinearLayout col=dialogBody();LocalDate[] date={o.date};LocalTime[] time={o.start,o.end};
        Button day=button(date[0].format(DiaryPresentation.DAY),v->new android.app.DatePickerDialog(this,(dp,y,m,d)->{
            date[0]=LocalDate.of(y,m+1,d);((Button)v).setText(date[0].format(DiaryPresentation.DAY));
        },date[0].getYear(),date[0].getMonthValue()-1,date[0].getDayOfMonth()).show());col.addView(day);
        LinearLayout hours=new LinearLayout(this);col.addView(hours);
        Button from=button("",v->chooseLessonTime((Button)v,time,0)),until=button("",v->chooseLessonTime((Button)v,time,1));
        timeCaption(from,time[0],0);timeCaption(until,time[1],1);
        hours.addView(from,new LinearLayout.LayoutParams(0,-2,1));hours.addView(until,new LinearLayout.LayoutParams(0,-2,1));
        attachPairPreset(col,time,from,until);
        AlertDialog d=new AlertDialog.Builder(this).setTitle("Перенести только одну пару").setView(col)
            .setNegativeButton("Отмена",null).setPositiveButton("Сохранить",null).create();
        d.setOnShowListener(w->d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            try{
                LessonExceptions.Change value=new LessonExceptions.Change(o.lesson.id,o.original,false,date[0],time[0],time[1]);
                userWrite(state->state.exceptions().stage(o.id(),o.change,value));d.dismiss();
            }catch(IllegalArgumentException e){toast(e.getMessage());}
        }));d.show();
    }
    private void exceptionConflictActions(JSONObject e){
        String id=e.optString("id"),issue=e.optString("issue");
        AlertDialog.Builder d=new AlertDialog.Builder(this).setTitle("Разовое изменение")
            .setMessage("missing".equals(issue)?"Связанного занятия уже нет на ПК.":"На ПК эту дату тоже изменили.")
            .setNeutralButton("Позже",null).setNegativeButton("Оставить ПК",(v,w)->userWrite(s->s.exceptions().resolve(id,false)));
        if(!"missing".equals(issue))d.setPositiveButton("Отправить моё",(v,w)->userWrite(s->s.exceptions().resolve(id,true)));d.show();
    }
    private void attachPairPreset(LinearLayout parent,LocalTime[] times,Button start,Button end){
        if(shown==null)return;
        try{
            List<PairSlots.Slot> presets=shown.slots().entries();
            if(presets.isEmpty()){
                parent.addView(text("Своё время. Шаблоны можно задать в настройках.",12,SECONDARY,false));
                return;
            }
            String[] names=new String[presets.size()];for(int i=0;i<names.length;i++)names[i]=presets.get(i).label();
            parent.addView(button("Выбрать время пары  ▾",v->new AlertDialog.Builder(this).setTitle("Время пар").setItems(names,(d,n)->{
                PairSlots.Slot chosen=presets.get(n);times[0]=chosen.start;times[1]=chosen.end;
                timeCaption(start,times[0],0);timeCaption(end,times[1],1);
            }).show()));
        }catch(JSONException ignored){}
    }
    private void managePairSlots(){
        if(shown==null)return;
        try{
            JSONObject queued=shown.slots().pending();
            if(queued!=null&&queued.has("issue")){
                new AlertDialog.Builder(this).setTitle("Конфликт времени пар").setMessage("Телефон и компьютер изменили список. Какой оставить?")
                    .setNegativeButton("ПК",(d,n)->userWrite(s->s.slots().resolve(false)))
                    .setNeutralButton("Позже",null).setPositiveButton("Телефон",(d,n)->userWrite(s->s.slots().resolve(true))).show();return;
            }
            List<PairSlots.Slot> base=shown.slots().entries(),draft=new ArrayList<>(base);
            LinearLayout holder=dialogBody();holder.addView(text("Выбирай эти интервалы при добавлении пары. Старые занятия не изменятся.",13,SECONDARY,false));
            LinearLayout rows=column();holder.addView(rows);ScrollView scroll=new ScrollView(this);scroll.addView(holder);
            holder.addView(button("+ Время пары",v->slotEditor(draft,null,()->slotRows(rows,draft))));
            slotRows(rows,draft);
            new AlertDialog.Builder(this).setTitle("Время пар").setView(scroll)
                .setNeutralButton("Отмена",null).setPositiveButton("Сохранить",(d,n)->userWrite(s->s.slots().stage(base,draft))).show();
        }catch(JSONException e){toast("Не удалось открыть время пар.");}
    }
    private void slotRows(LinearLayout list,List<PairSlots.Slot> draft){
        list.removeAllViews();
        draft.sort(Comparator.comparingInt(value->value.number));
        if(draft.isEmpty())list.addView(text("Шаблонов пока нет",13,SECONDARY,false));
        for(PairSlots.Slot entry:draft){
            LinearLayout row=new LinearLayout(this);row.setGravity(Gravity.CENTER_VERTICAL);list.addView(row);
            Button label=button(entry.label(),v->slotEditor(draft,entry,()->slotRows(list,draft)));
            row.addView(label,new LinearLayout.LayoutParams(0,-2,1));
            Button delete=button("×",v->{draft.remove(entry);slotRows(list,draft);});
            delete.setContentDescription("Удалить "+entry.number+"-ю пару");row.addView(delete);
        }
    }
    private void slotEditor(List<PairSlots.Slot> draft,PairSlots.Slot old,Runnable changed){
        Set<Integer> taken=new HashSet<>();for(PairSlots.Slot x:draft)taken.add(x.number);
        int next=1;while(next<=99&&taken.contains(next))next++;
        if(old==null&&next>99){toast("Доступно не более 99 номеров.");return;}
        LinearLayout body=dialogBody();
        EditText number=field(body,"Номер пары",Integer.toString(old==null?next:old.number),InputType.TYPE_CLASS_NUMBER);
        LocalTime[] times={old==null?LocalTime.of(9,0):old.start,old==null?LocalTime.of(9,50):old.end};
        LinearLayout row=new LinearLayout(this);body.addView(row);
        Button start=button("",v->chooseLessonTime((Button)v,times,0)),end=button("",v->chooseLessonTime((Button)v,times,1));
        timeCaption(start,times[0],0);timeCaption(end,times[1],1);
        row.addView(start,new LinearLayout.LayoutParams(0,-2,1));row.addView(end,new LinearLayout.LayoutParams(0,-2,1));
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle(old==null?"Время пары":"Изменить время пары").setView(body)
            .setNegativeButton("Отмена",null).setPositiveButton("Сохранить",null).create();
        dialog.setOnShowListener(v->dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(b->{
            try{
                int n=Integer.parseInt(number.getText().toString());
                if(taken.contains(n)&&(old==null||old.number!=n)){number.setError("Этот номер уже занят.");return;}
                PairSlots.Slot edited=new PairSlots.Slot(old==null?UUID.randomUUID().toString():old.id,n,times[0],times[1]);
                if(old!=null)draft.remove(old);draft.add(edited);changed.run();dialog.dismiss();
            }catch(IllegalArgumentException e){toast("Номер от 1 до 99; окончание должно быть позже начала.");}
        }));dialog.show();
    }
    private void reminderSettings(){
        LinearLayout col=dialogBody();
        Switch enabled=new Switch(this);enabled.setText("Напоминать перед занятиями");enabled.setChecked(LessonAlerts.enabled(this));col.addView(enabled);
        int[] minutes={5,10,15,30,45,60};int initial=2;
        for(int i=0;i<minutes.length;i++)if(minutes[i]==LessonAlerts.leadMinutes(this))initial=i;
        col.addView(text("За сколько минут",12,SECONDARY,true));Spinner lead=dropdown(new String[]{"5","10","15","30","45","60"},initial);col.addView(lead);
        col.addView(text("Android может доставлять уведомления с задержкой. Уведомления работают только на этом устройстве.",13,SECONDARY,false));
        new AlertDialog.Builder(this).setTitle("Напоминания о занятиях").setView(col).setNegativeButton("Отмена",null)
            .setPositiveButton("Сохранить",(d,n)->{
                int leadTime=minutes[lead.getSelectedItemPosition()];
                if(!enabled.isChecked()){LessonAlerts.configure(this,false,leadTime);alertSnapshot="";return;}
                if(android.os.Build.VERSION.SDK_INT>=33&&checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED){
                    pendingLead=leadTime;requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},NOTIFICATION_PERMISSION);return;
                }
                LessonAlerts.configure(this,true,leadTime);refreshLessonAlerts(true);
                if(!LessonAlerts.canNotify(this))toast("Разреши уведомления для «Дневника» в системных настройках.");
            }).show();
    }
    private void refreshLessonAlerts(boolean force){
        if(shown==null||!LessonAlerts.enabled(this)||!LessonAlerts.canNotify(this))return;
        try{
            String key=LocalDate.now()+"|"+java.time.ZoneId.systemDefault()+"|"+shown.data.optString("planning")+"|"+shown.timetable().pending()+"|"+shown.exceptions().pending();
            if(!force&&key.equals(alertSnapshot))return;
            Timetable timetable=shown.timetable();List<Timetable.Lesson> lessons=timetable.entries();
            Map<String,LessonExceptions.Change> changes=shown.exceptions().entries();
            LocalDate today=LocalDate.now();List<LessonAlerts.Occurrence> upcoming=new ArrayList<>();
            for(int i=0;i<28&&upcoming.size()<256;i++)for(Timetable.Occurrence o:timetable.occurrences(lessons,changes,today.plusDays(i),false)){
                if(o.cancelled()||upcoming.size()>=256)continue;
                long when=o.date.atTime(o.start).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli();
                upcoming.add(new LessonAlerts.Occurrence(o.id(),when,o.lesson.subject,o.lesson.room));
            }
            LessonAlerts.refresh(this,upcoming);alertSnapshot=key;
        }catch(Exception ignored){}
    }
    private void lessonActions(Timetable.Lesson lesson){
        new AlertDialog.Builder(this).setTitle(lesson.subject)
            .setItems(new String[]{"Изменить занятие","Дублировать на этот день","Копировать данные без времени","Удалить из расписания"},(d,n)->{
                if(n==0)editLesson(lesson,timetableDate);
                else if(n==1)editLesson(null,timetableDate,lesson.start,lesson.end,lesson);
                else if(n==2){
                    scheduleCopy=Collections.singletonList(lessonFields(lesson));
                    toast("Данные скопированы. Открой нужную ячейку и нажми «Вставить».");
                }else new AlertDialog.Builder(this).setMessage("Удалить это повторяющееся занятие?")
                    .setNegativeButton("Отмена",null).setPositiveButton("Удалить",(x,y)->userWrite(s->s.timetable().stage(lesson.id,lesson,null))).show();
            }).show();
    }
    private String[] lessonFields(Timetable.Lesson lesson){
        return new String[]{lesson.subject,lesson.room,lesson.type,lesson.teacher,lesson.notes,lesson.repeat};
    }
    private boolean copyScheduleDayFields(LocalDate day){
        if(!timetableEditing||shown==null)return false;
        try{
            ArrayList<String[]> buffer=new ArrayList<>();
            for(Timetable.Occurrence o:new ScheduleDay(shown,day,LocalDateTime.now()).lessons)
                if(!o.cancelled()&&!ScheduleDay.movedAway(o))buffer.add(lessonFields(o.lesson));
            if(buffer.isEmpty())toast("В этот день нет пар для копирования");
            else{scheduleCopy=buffer;toast("Скопировано пар: "+buffer.size()+". Открой ячейку и нажми «Вставить».");}
            return true;
        }catch(JSONException ex){toast(friendly(ex));return true;}
    }
    private Spinner dropdown(String[] labels,int index){
        Spinner x=new Spinner(this);
        ArrayAdapter<String> a=new ArrayAdapter<>(this,android.R.layout.simple_spinner_item,labels);
        a.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);x.setAdapter(a);x.setSelection(index);return x;
    }
    private void editLesson(Timetable.Lesson old,LocalDate date){editLesson(old,date,null,null);}
    private void editLesson(Timetable.Lesson old,LocalDate date,LocalTime presetStart,LocalTime presetEnd){
        editLesson(old,date,presetStart,presetEnd,old);
    }
    private void editLesson(Timetable.Lesson old,LocalDate date,LocalTime presetStart,LocalTime presetEnd,Timetable.Lesson seed){
        LinearLayout col=dialogBody();ScrollView area=new ScrollView(this);area.addView(col);
        LinearLayout clipboardRow=new LinearLayout(this);col.addView(clipboardRow);
        AutoCompleteTextView subject=new AutoCompleteTextView(this);
        subject.setHint("Предмет *");subject.setSingleLine(true);subject.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(100)});
        try{
            LinkedHashSet<String> names=shown.subjects();
            for(Timetable.Lesson l:shown.timetable().entries())names.add(l.subject);
            subject.setAdapter(new ArrayAdapter<>(this,android.R.layout.simple_dropdown_item_1line,new ArrayList<>(names)));
            subject.setThreshold(1);
        }catch(Exception ignored){}
        if(seed!=null)subject.setText(seed.subject);col.addView(subject);
        col.addView(text("День недели",12,SECONDARY,true));
        Spinner day=dropdown(DAY_LABELS,seed==null?date.getDayOfWeek().getValue()-1:seed.day-1);col.addView(day);
        LocalTime[] slot={old==null?(presetStart==null?LocalTime.of(9,0):presetStart):old.start,old==null?(presetEnd==null?LocalTime.of(9,50):presetEnd):old.end};
        LinearLayout hours=new LinearLayout(this);col.addView(hours);
        Button start=button("",v->chooseLessonTime((Button)v,slot,0));
        Button end=button("",v->chooseLessonTime((Button)v,slot,1));
        timeCaption(start,slot[0],0);timeCaption(end,slot[1],1);
        hours.addView(start,new LinearLayout.LayoutParams(0,-2,1));hours.addView(end,new LinearLayout.LayoutParams(0,-2,1));
        attachPairPreset(col,slot,start,end);
        col.addView(text("Повтор",12,SECONDARY,true));
        Spinner repeat=dropdown(Timetable.REPEAT_LABELS,seed==null?0:Arrays.asList(Timetable.REPEATS).indexOf(seed.repeat));col.addView(repeat);
        EditText room=field(col,"Аудитория",seed==null?"":seed.room,InputType.TYPE_CLASS_TEXT);
        EditText type=field(col,"Тип: лекция, практика…",seed==null?"":seed.type,InputType.TYPE_CLASS_TEXT);
        EditText teacher=field(col,"Преподаватель",seed==null?"":seed.teacher,InputType.TYPE_CLASS_TEXT);
        EditText notes=new EditText(this);notes.setHint("Заметка");notes.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        notes.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(400)});if(seed!=null)notes.setText(seed.notes);col.addView(notes);
        Runnable copy=()->{
            if(subject.getText().toString().trim().isEmpty()){subject.setError("Введи предмет");return;}
            scheduleCopy=Collections.singletonList(new String[]{subject.getText().toString(),room.getText().toString(),type.getText().toString(),
                teacher.getText().toString(),notes.getText().toString(),Timetable.REPEATS[repeat.getSelectedItemPosition()]});
            toast("Скопировано без дня и времени");
        };
        java.util.function.Consumer<String[]> apply=value->{
            subject.setText(value[0],false);room.setText(value[1]);type.setText(value[2]);teacher.setText(value[3]);notes.setText(value[4]);
            repeat.setSelection(Arrays.asList(Timetable.REPEATS).indexOf(value[5]));toast("Данные вставлены, день и время сохранены");
        };
        Runnable paste=()->{
            List<String[]> buffer=scheduleCopy;
            if(buffer.isEmpty()){toast("Сначала скопируй данные пары");return;}
            if(buffer.size()==1){apply.accept(buffer.get(0));return;}
            String[] labels=new String[buffer.size()];
            for(int i=0;i<labels.length;i++){String[] v=buffer.get(i);labels[i]=(i+1)+". "+v[0]+(v[1].isEmpty()?"":" · ауд. "+v[1]);}
            new AlertDialog.Builder(this).setTitle("Какую пару вставить?").setItems(labels,(a,i)->apply.accept(buffer.get(i)))
                .setNegativeButton("Отмена",null).show();
        };
        clipboardRow.addView(button("Копировать",v->copy.run()),new LinearLayout.LayoutParams(0,-2,1));
        clipboardRow.addView(button("Вставить",v->paste.run()),new LinearLayout.LayoutParams(0,-2,1));
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle(old==null?(seed==null?"Добавить занятие":"Копия занятия"):"Изменить занятие").setView(area)
            .setOnKeyListener((d,key,event)->{
                View focused=area.findFocus();
                if(!event.isCtrlPressed()||event.getAction()!=android.view.KeyEvent.ACTION_DOWN||focused instanceof EditText)return false;
                if(key==android.view.KeyEvent.KEYCODE_C){copy.run();return true;}
                if(key==android.view.KeyEvent.KEYCODE_V){paste.run();return true;}
                return false;
            })
            .setNegativeButton("Отмена",null).setPositiveButton("Сохранить",null).create();
        dialog.setOnShowListener(d->dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            try{
                if(subject.getText().toString().trim().isEmpty()){subject.setError("Введи предмет");return;}
                String id=old==null?UUID.randomUUID().toString():old.id;
                Timetable.Lesson target=new Timetable.Lesson(id,day.getSelectedItemPosition()+1,slot[0],slot[1],subject.getText().toString(),
                    room.getText().toString(),type.getText().toString(),teacher.getText().toString(),notes.getText().toString(),
                    Timetable.REPEATS[repeat.getSelectedItemPosition()]);
                List<Timetable.Lesson> all=shown.timetable().entries();
                String clash=null;for(Timetable.Lesson item:all)if(Timetable.overlaps(target,item)){clash=item.subject;break;}
                Runnable accept=()->{dialog.dismiss();userWrite(state->state.timetable().stage(id,old,target));};
                if(clash==null)accept.run();
                else new AlertDialog.Builder(this).setTitle("Пересечение по времени")
                    .setMessage("Это занятие пересекается с «"+clash+"». Сохранить всё равно?")
                    .setNegativeButton("Исправить",null).setPositiveButton("Сохранить",(x,y)->accept.run()).show();
            }catch(Exception ex){toast(friendly(ex));}
        }));
        dialog.show();
    }
    private void timeCaption(Button b,LocalTime t,int index){b.setText((index==0?"Начало ":"Конец ")+t.format(Timetable.CLOCK));}
    private void chooseLessonTime(Button button,LocalTime[] slot,int i){
        LocalTime t=slot[i];
        new android.app.TimePickerDialog(this,(v,h,m)->{slot[i]=LocalTime.of(h,m);timeCaption(button,slot[i],i);},t.getHour(),t.getMinute(),true).show();
    }
    private void timetableConflictActions(JSONObject e){
        String id=e.optString("id");JSONObject value=e.optJSONObject("lesson");
        String text=value==null?"Удаление занятия":value.optString("subject","Занятие");
        new AlertDialog.Builder(this).setTitle(text).setMessage("На ПК это занятие тоже изменили.")
            .setNeutralButton("Позже",null).setNegativeButton("Оставить ПК",(d,n)->userWrite(s->s.timetable().resolve(id,false)))
            .setPositiveButton("Отправить моё",(d,n)->userWrite(s->s.timetable().resolve(id,true))).show();
    }
    private void filterMenu(){
        String[] items={filterSubject==null?"Предмет: все":"Предмет: "+filterSubject,filterWeek==0?"Недели: все":"Неделя "+filterWeek,
            onlyOpen?"Статус: не сданные":"Статус: все","Сбросить фильтры"};
        new AlertDialog.Builder(this).setTitle("Фильтры таблицы").setItems(items,(d,n)->{
            if(n==0)chooseSubject();else if(n==1)chooseWeek();
            else if(n==2){onlyOpen=!onlyOpen;resetView();}
            else{filterSubject=null;filterWeek=0;onlyOpen=false;jumpCurrent=true;resetView();}
        }).show();
    }
    private void shareCurrent(){
        if(shown==null||exporting)return;
        if(android.os.Build.VERSION.SDK_INT<29 && checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE)!=PackageManager.PERMISSION_GRANTED){
            requestPermissions(new String[]{Manifest.permission.WRITE_EXTERNAL_STORAGE},LEGACY_EXPORT_PERMISSION);return;
        }
        Bitmap snapshot;
        String contextName=DiaryPresentation.MODES[mode];
        try{
            DiaryContent export=new DiaryContent(this,true,null);
            View view;int width;
            if(mode==0){
                int start=filterWeek==0?1:filterWeek,end=filterWeek==0?Math.max(1,shown.diary().getInt("weeks")):filterWeek;
                width=dp(DiaryContent.LEFT+(end-start+1)*DiaryContent.COLUMN+28);
                if(width>60000)throw new IllegalArgumentException("Таблица слишком широкая. Выбери одну неделю.");
                view=export.table(shown,filterSubject,onlyOpen,start,end,shown.academicWeek(LocalDate.now()));
            }else if(mode==1){width=dp(408);view=export.chart(shown,metric);}
            else if(mode==3){width=dp(timetableSpan==0||timetableSpan==DAY_SPAN?408:DiaryContent.SCHEDULE_RAIL+7*DiaryContent.SCHEDULE_DAY+28);view=export.timetable(shown,timetableDate,timetableSpan,LocalDateTime.now(),false);}
            else{width=dp(408);view=export.journal(shown,journalDate,LocalDate.now(),0);}
            snapshot=GalleryExport.capture(view,width);
        }catch(OutOfMemoryError e){toast("Не хватило памяти для всего изображения. Выбери более узкий набор.");return;}
        catch(Exception e){toast(e instanceof IllegalArgumentException?e.getMessage():"Не удалось подготовить изображение.");return;}
        exporting=true;exportButton.setEnabled(false);
        android.content.Context app=getApplicationContext();
        GalleryExport.WRITER.execute(()->{
            String result;
            try{GalleryExport.save(app,snapshot,contextName);result="Сохранено в галерею · Дневник";}
            catch(Exception e){result=e.getMessage()!=null&&e.getMessage().startsWith("PNG сохранён")?e.getMessage():"Не удалось сохранить изображение в галерею.";}
            finally{snapshot.recycle();}
            final String message=result;handler.post(()->{exporting=false;if(!isDestroyed()){exportButton.setEnabled(true);toast(message);}});
        });
    }
    @Override public void onRequestPermissionsResult(int request,String[] permissions,int[] grants){
        super.onRequestPermissionsResult(request,permissions,grants);
        if(request==NOTIFICATION_PERMISSION){
            if(grants.length>0&&grants[0]==PackageManager.PERMISSION_GRANTED){
                LessonAlerts.configure(this,true,pendingLead);refreshLessonAlerts(true);
            }else toast("Уведомления не включены.");
        }
        if(request==LEGACY_EXPORT_PERMISSION){
            if(grants.length>0&&grants[0]==PackageManager.PERMISSION_GRANTED)shareCurrent();
            else toast("Без разрешения Android 8–9 не даёт сохранить PNG в галерею.");
        }
    }
    private void chooseSubject(){
        if(shown==null)return;try{
            ArrayList<String> options=new ArrayList<>();options.add("Все предметы");options.addAll(shown.subjects());
            new AlertDialog.Builder(this).setTitle("Предмет").setItems(options.toArray(new String[0]),(d,n)->{filterSubject=n==0?null:options.get(n);resetView();}).show();
        }catch(JSONException ignored){}
    }
    private void chooseWeek(){
        if(shown==null)return;try{
            int max=Math.min(1000,shown.diary().getInt("weeks"));String[] options=new String[max+1];options[0]="Все недели";
            for(int i=1;i<=max;i++)options[i]="Неделя "+i;
            new AlertDialog.Builder(this).setTitle("Неделя").setItems(options,(d,i)->{filterWeek=i;if(horizontal!=null)horizontal.scrollTo(0,0);resetView();}).show();
        }catch(JSONException ignored){}
    }
    private LinearLayout dialogBody(){LinearLayout c=column();if(DiaryContent.custom)c.setBackgroundColor(DiaryContent.WHITE);c.setPadding(dp(22),dp(6),dp(22),dp(6));return c;}
    private void editDialog(DiaryState.Task task){
        LocalDate scheduled=null;
        try{if(shown!=null)scheduled=shown.plan().scheduled(task.id);}catch(JSONException ignored){}
        if(task.description.trim().isEmpty()&&scheduled==null&&(shown==null||shown.plannedDate(task.id)==null)){
            new AlertDialog.Builder(this).setItems(DiaryState.LABELS,(d,i)->saveEdit(task,DiaryState.STATUSES[i],null)).show();
            return;
        }
        LinearLayout body=dialogBody();
        LocalDate deadline=shown==null?null:shown.plannedDate(task.id);
        if(deadline!=null)body.addView(text("Отдельный срок: "+deadline.format(DiaryPresentation.DAY),13,SECONDARY,false));
        if(scheduled!=null)body.addView(text("В личном плане: "+scheduled.format(DiaryPresentation.DAY),13,SECONDARY,false));
        Spinner status=new Spinner(this);
        ArrayAdapter<String> items=new ArrayAdapter<>(this,android.R.layout.simple_spinner_item,DiaryState.LABELS);items.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        status.setAdapter(items);status.setSelection(DiaryState.statusIndex(task.status));body.addView(status);
        EditText description=new EditText(this);description.setHint("Описание");description.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        description.setMinLines(3);description.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(2000)});
        description.setText(task.description);body.addView(description);
        new AlertDialog.Builder(this).setTitle(task.row).setView(body).setNegativeButton("Отмена",null).setPositiveButton("Сохранить",(d,w)->{
            String next=DiaryState.STATUSES[status.getSelectedItemPosition()], desc=description.getText().toString();
            saveEdit(task,next.equals(task.status)?null:next,desc.equals(task.description)?null:desc);
        }).show();
    }
    private interface DayChoice{void choose(LocalDate date);}
    private void pickDay(String title,DayChoice choose){
        LocalDate start=DiaryPresentation.monday(journalDate);
        String[] days=new String[7];
        for(int i=0;i<7;i++){LocalDate date=start.plusDays(i);days[i]=date.format(DiaryPresentation.DAY_NAME)+" · "+date.format(DiaryPresentation.DAY);}
        new AlertDialog.Builder(this).setTitle(title).setItems(days,(d,n)->choose.choose(start.plusDays(n)))
            .setNeutralButton("Другая дата",(d,n)->{
                LocalDate current=journalDate;
                new android.app.DatePickerDialog(this,(v,y,m,day)->choose.choose(LocalDate.of(y,m+1,day)),
                    current.getYear(),current.getMonthValue()-1,current.getDayOfMonth()).show();
            }).show();
    }
    private void dayActions(LocalDate date){
        new AlertDialog.Builder(this).setTitle(date.format(DiaryPresentation.DAY))
            .setItems(new String[]{"Написать личное дело","Выбрать из несданных"},(d,n)->{
                if(n==0)personalTitle(null,date);
                else chooseUnscheduled(date);
            }).show();
    }
    private void chooseUnscheduled(LocalDate target){showCatalog(target);}
    private void showCatalog(LocalDate target){
        if(shown==null)return;
        try{new CatalogPanel(this,shown,target,this::catalogDetails).show();}
        catch(JSONException e){toast("Не удалось открыть список работ.");}
    }
    private void catalogDetails(android.app.Dialog catalog,WorkCatalog.Entry entry,LocalDate target){
        DiaryState.Task task=entry.task;
        LinearLayout detail=dialogBody();
        detail.addView(text(task.subject+" · Учебная неделя "+task.week,13,BLUE,true));
        detail.addView(text(DiaryState.LABELS[DiaryState.statusIndex(task.status)],13,SECONDARY,true));
        if(entry.placed!=null)detail.addView(text("В личном плане: "+entry.placed.format(DiaryPresentation.DAY),13,SECONDARY,false));
        if(entry.deadline!=null)detail.addView(text("Отдельный срок: "+entry.deadline.format(DiaryPresentation.DAY),13,SECONDARY,false));
        if(!task.description.trim().isEmpty())detail.addView(text(task.description,15,INK,false));
        ScrollView readable=new ScrollView(this);readable.addView(detail);
        new AlertDialog.Builder(this).setTitle(entry.title()).setView(readable)
            .setNegativeButton("Назад",null).setPositiveButton(target==null?"Выбрать день":entry.placed==null?"Запланировать":"Перенести",(d,n)->{
                if(target==null)pickDay(entry.placed==null?"Запланировать работу":"Перенести работу",day->{
                    schedule(task,entry.placed,day);catalog.dismiss();
                });else{schedule(task,entry.placed,target);catalog.dismiss();}
            }).show();
    }
    private void schedule(DiaryState.Task task,LocalDate seen,LocalDate target){
        userWrite(s->s.plan().schedule(task.id,seen,target));
    }
    private void scheduledActions(DiaryState.Task task,LocalDate date){
        new AlertDialog.Builder(this).setTitle(task.subject+" · "+task.row)
            .setItems(new String[]{"Открыть работу","Перенести","Убрать из личного плана"},(d,n)->{
                if(n==0)actions.task(task);
                else if(n==1)pickDay("Перенести работу",when->schedule(task,date,when));
                else schedule(task,date,null);
            }).show();
    }
    private void personalTitle(PlanState.Personal old,LocalDate day){
        LinearLayout box=dialogBody();
        EditText input=new EditText(this);input.setHint("Что запланировать?");
        input.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        input.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(160)});box.addView(input);
        if(old!=null)input.setText(old.title);
        AlertDialog d=new AlertDialog.Builder(this).setTitle(old==null?"Личное дело · "+day.format(DiaryPresentation.DAY):"Изменить дело")
            .setView(box).setNegativeButton("Отмена",null).setPositiveButton("Сохранить",null).create();
        d.setOnShowListener(dialog->{
            input.requestFocus();
            d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
                String title=input.getText().toString().trim();
                if(title.isEmpty()){input.setError("Напиши название");return;}
                String id=old==null?UUID.randomUUID().toString():old.id;
                userWrite(s->s.plan().personal(id,old,new PlanState.Personal(id,day,title,old!=null&&old.done)));
                d.dismiss();
            });
        });
        d.getWindow().setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE);d.show();
    }
    private void personalActions(PlanState.Personal item){
        new AlertDialog.Builder(this).setTitle(item.title)
            .setItems(new String[]{item.done?"Снять отметку":"Отметить выполненным","Изменить текст","Перенести","Удалить из плана"},(d,n)->{
                if(n==0)userWrite(s->s.plan().personal(item.id,item,item.toggle()));
                else if(n==1)personalTitle(item,item.date);
                else if(n==2)pickDay("Перенести личное дело",day->userWrite(s->s.plan().personal(item.id,item,item.move(day))));
                else new AlertDialog.Builder(this).setMessage("Удалить это личное дело?")
                    .setNegativeButton("Отмена",null).setPositiveButton("Удалить",(x,y)->userWrite(s->s.plan().personal(item.id,item,null))).show();
            }).show();
    }
    private void planConflictActions(JSONObject edit){
        String kind=edit.optString("kind"),id=edit.optString("id"),issue=edit.optString("issue");
        AlertDialog.Builder dialog=new AlertDialog.Builder(this)
            .setTitle("Не удалось передать правку")
            .setMessage("missing".equals(issue)?"Связанной работы больше нет на ПК.":"На ПК эту запись тоже изменили.")
            .setNegativeButton("Оставить ПК",(d,n)->userWrite(s->s.plan().resolve(kind,id,false)))
            .setNeutralButton("Позже",null);
        if(!"missing".equals(issue))dialog.setPositiveButton("Отправить мою",(d,n)->userWrite(s->s.plan().resolve(kind,id,true)));
        dialog.show();
    }
    private boolean beginDrag(View source,DiaryState.Task task){
        if(dragging)return false;
        dragging=true;dragTargets.removeAllViews();dragTargets.setVisibility(View.VISIBLE);
        String[] mini={"Пн","Вт","Ср","Чт","Пт","Сб","Вс"};
        LocalDate monday=DiaryPresentation.monday(journalDate);
        for(int i=0;i<7;i++){
            LocalDate date=monday.plusDays(i);
            TextView zone=text(mini[i]+"\n"+date.getDayOfMonth(),12,INK,true);zone.setGravity(Gravity.CENTER);
            zone.setBackground(back(accentTint(),6));zone.setContentDescription(date.format(DiaryPresentation.DAY_NAME));
            LinearLayout.LayoutParams size=new LinearLayout.LayoutParams(0,dp(54),1);size.rightMargin=dp(2);
            dragTargets.addView(zone,size);configureDrop(zone,date);
        }
        // Wait for all day targets to have screen bounds before starting Android's local gesture.
        source.post(()->{
            if(!source.isAttachedToWindow()||!source.startDragAndDrop(ClipData.newPlainText("",""),new View.DragShadowBuilder(source),task,0))finishDrag();
        });
        return true;
    }
    private void configureDrop(View view,LocalDate date){
        view.setOnDragListener((v,e)->{
            Object local=e.getLocalState();if(!(local instanceof DiaryState.Task))return false;
            switch(e.getAction()){
            case DragEvent.ACTION_DRAG_STARTED:return true;
            case DragEvent.ACTION_DRAG_ENTERED:v.setAlpha(.65f);return true;
            case DragEvent.ACTION_DRAG_EXITED:v.setAlpha(1f);return true;
            case DragEvent.ACTION_DROP:v.setAlpha(1f);schedule((DiaryState.Task)local,null,date);return true;
            case DragEvent.ACTION_DRAG_ENDED:v.setAlpha(1f);finishDrag();return true;
            default:return true;
            }
        });
    }
    private void finishDrag(){
        if(!dragging)return;
        dragging=false;dragTargets.setVisibility(View.GONE);dragTargets.removeAllViews();render();
    }
    private void conflictDialog(DiaryState.Task task){
        try {
            JSONObject desktop=shown.find(task.id);if(desktop==null){removedDialog(task.id,shown.queue().getJSONObject(task.id));return;}
            String server=DiaryState.LABELS[DiaryState.statusIndex(desktop.getString("status"))]+"\n"+desktop.getString("description");
            String client=DiaryState.LABELS[DiaryState.statusIndex(task.status)]+"\n"+task.description;
            new AlertDialog.Builder(this).setTitle("Правки с двух устройств").setMessage("ПК: "+server+"\n\nТелефон: "+client)
                .setNeutralButton("Позже",null).setNegativeButton("Оставить ПК",(d,w)->resolve(task.id,false))
                .setPositiveButton("Отправить мою правку",(d,w)->resolve(task.id,true)).show();
        }catch(JSONException ignored){toast("Не удалось открыть правку.");}
    }
    private void removedDialog(String id,JSONObject edit){
        TextView details=text(edit.optString("description","Правка статуса: "+edit.optString("status","")),15,INK,false);
        details.setTextIsSelectable(true);LinearLayout box=dialogBody();box.addView(details);
        new AlertDialog.Builder(this).setTitle("Работа отсутствует на ПК").setView(box).setNegativeButton("Закрыть",null)
                .setPositiveButton("Удалить правку",(d,w)->resolve(id,false)).show();
    }
    private void resolve(String id,boolean phone){
        userWrite(s->s.resolve(id,phone));
    }
    private void saveEdit(DiaryState.Task task,String status,String description){
        if(status==null&&description==null)return;
        userWrite(s->s.editSeen(task.id,status,description,task.status,task.description));
    }
    interface Update { void write(DiaryState state) throws Exception; }
    private void userWrite(Update edit){
        DiaryStore.IO.execute(()->{
            try{
                DiaryState s=store.read();edit.write(s);store.save(s);deliver(s,null);
                handler.post(()->{if(active)refresh(false);});
            }catch(Exception e){handler.post(()->toast(friendly(e)));}
        });
    }
    private EditText field(LinearLayout box,String hint,String value,int type){
        EditText x=new EditText(this);x.setSingleLine();x.setInputType(type);x.setHint(hint);x.setText(value);box.addView(x);return x;
    }
    private void pairDialog(){
        Pairing old=null;try{if(shown!=null)old=shown.pairing();}catch(JSONException ignored){}
        LinearLayout box=dialogBody();
        box.addView(text("Адрес, отпечаток и ключ возьми из «Дневника» на ПК. Ключ — как пароль: никому его не пересылай.",14,SECONDARY,false));
        EditText code=field(box,"Строка подключения (или введи поля ниже)","",InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD);
        if(android.os.Build.VERSION.SDK_INT>=26)code.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        EditText host=field(box,"IP компьютера, например 192.168.1.10",old==null?"":old.host,InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_URI);
        EditText port=field(box,"Порт",old==null?"45831":Integer.toString(old.port),InputType.TYPE_CLASS_NUMBER);
        EditText pin=field(box,"Отпечаток SHA‑256",old==null?"":old.pin,InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        pin.setHorizontallyScrolling(true);
        EditText token=field(box,"Ключ (оставь пустым, чтобы не менять)","",InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD);
        if(old==null)token.setHint("Ключ подключения");
        if(android.os.Build.VERSION.SDK_INT>=26)token.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        Pairing previous=old;
        ScrollView fields=new ScrollView(this);fields.addView(box);
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle("Подключить ПК").setView(fields).setNegativeButton("Отмена",null).setPositiveButton("Проверить",null).create();
        dialog.setOnShowListener(ignored->dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            try{
                String key=token.getText().toString().trim();
                String pairingCode=code.getText().toString().trim();
                Pairing p=pairingCode.isEmpty()?new Pairing(host.getText().toString(),Integer.parseInt(port.getText().toString()),pin.getText().toString(),
                        key.isEmpty()&&previous!=null?previous.token:key):Pairing.parse(pairingCode);
                if(previous!=null&&!previous.pin.equals(p.pin)){
                    if(key.isEmpty()&&pairingCode.isEmpty()){token.setError("Введи ключ нового ПК.");return;}
                    new AlertDialog.Builder(this).setTitle("Это другой ПК?")
                        .setMessage("У ПК другой отпечаток. После проверки ключа копия на телефоне заменится, только если нет неотправленных правок. Записи на Windows не изменятся.")
                        .setNegativeButton("Отмена",null).setPositiveButton("Подключить",(d,w)->connect(p,dialog)).show();
                }else connect(p,dialog);
            } catch(IllegalArgumentException e){toast("Проверь строку подключения или четыре поля.");}
        }));
        dialog.show();
    }
    private void connect(Pairing p,AlertDialog dialog){
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(false);
        DiaryStore.IO.execute(()->{
            try{
                store.connect(p);nextAutomaticAttempt=0;
                deliver(store.read(),"");
                handler.post(()->{dialog.dismiss();if(active)refresh(false);});
            }catch(Exception e){
                handler.post(()->{toast(friendly(e));dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(true);});
            }
        });
    }
}
