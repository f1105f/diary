package kz.diary.local;

import android.app.*;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.text.*;
import android.view.*;
import android.widget.*;
import org.json.*;
import java.time.LocalDate;
import java.util.*;

final class CatalogPanel {
    interface Choose{void select(Dialog catalog,WorkCatalog.Entry item,LocalDate target);}
    final Activity activity;
    final DiaryContent ui;
    final DiaryState snapshot;
    final LocalDate target;
    final WorkCatalog.Filter filter=new WorkCatalog.Filter();
    final List<WorkCatalog.Entry> source;
    final Choose choose;
    final Dialog dialog;
    TextView count;
    EditText search;
    Button subject,week,status,placement;
    ScrollView scroll;
    LinearLayout results;
    int limit=24;

    CatalogPanel(Activity activity,DiaryState snapshot,LocalDate target,Choose choose)throws JSONException{
        this.activity=activity;this.snapshot=snapshot;this.target=target;this.choose=choose;this.source=WorkCatalog.all(snapshot);
        ui=new DiaryContent(activity,false,null);dialog=new Dialog(activity);
    }
    void show(){
        LinearLayout root=ui.column();
        root.setBackgroundColor(DiaryContent.PAPER);
        root.setPadding(ui.dp(15),ui.dp(10),ui.dp(15),ui.dp(9));root.setFocusableInTouchMode(true);root.requestFocus();
        LinearLayout heading=new LinearLayout(activity);heading.setGravity(Gravity.CENTER_VERTICAL);root.addView(heading);
        TextView title=ui.label("Все работы",28,DiaryContent.INK,true);title.setTypeface(Typeface.SERIF,Typeface.BOLD);
        heading.addView(title,new LinearLayout.LayoutParams(0,-2,1));
        Button close=ui.action("✕","Закрыть каталог",dialog::dismiss);heading.addView(close);
        if(target!=null){
            TextView targetChip=ui.label("План на "+target.format(DiaryPresentation.DAY),13,DiaryContent.BLUE,true);
            targetChip.setPadding(ui.dp(10),ui.dp(5),ui.dp(10),ui.dp(5));targetChip.setBackground(ui.rounded(DiaryContent.accentFill(),11,false));
            root.addView(targetChip,new LinearLayout.LayoutParams(-2,-2));
        }
        search=new EditText(activity);search.setSingleLine(true);search.setHint("⌕  Предмет, работа или описание");
        search.setTextSize(15);search.setPadding(ui.dp(12),0,ui.dp(12),0);
        search.setBackground(ui.rounded(DiaryContent.WHITE,12,true));search.setTextColor(DiaryContent.INK);search.setHintTextColor(DiaryContent.MUTE);
        search.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);
        LinearLayout.LayoutParams sb=new LinearLayout.LayoutParams(-1,ui.dp(46));sb.topMargin=ui.dp(9);sb.bottomMargin=ui.dp(5);root.addView(search,sb);
        search.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int st,int c,int a){}
            public void onTextChanged(CharSequence s,int st,int before,int c){filter.query=s.toString();resetPage();}
            public void afterTextChanged(Editable e){}
        });
        LinearLayout row=new LinearLayout(activity);root.addView(row);
        subject=chip(row,"Предмет",this::subjects);week=chip(row,"Неделя",this::weeks);
        LinearLayout row2=new LinearLayout(activity);root.addView(row2);
        status=chip(row2,"Статус",this::statuses);placement=chip(row2,"План",this::placements);
        LinearLayout summary=new LinearLayout(activity);summary.setGravity(Gravity.CENTER_VERTICAL);root.addView(summary);
        count=ui.label("",12,DiaryContent.MUTE,true);summary.addView(count,new LinearLayout.LayoutParams(0,-2,1));
        summary.addView(ui.action("Сбросить", "Сбросить все фильтры",()->{
            filter.subject=null;filter.week=0;filter.status=WorkCatalog.UNSUBMITTED;filter.placement=WorkCatalog.AVAILABLE;
            filter.query="";search.setText("");resetPage();
        }));
        scroll=new ScrollView(activity);scroll.setFillViewport(true);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        results=ui.column();scroll.addView(results);
        dialog.setContentView(root);
        dialog.getWindow().setBackgroundDrawable(new ColorDrawable(DiaryContent.PAPER));
        dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE|WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);
        dialog.show();dialog.getWindow().setLayout(-1,-1);
        root.requestFocus();
        render();
    }
    private Button chip(LinearLayout parent,String title,Runnable callback){
        Button b=ui.action(title,title,callback);b.setSingleLine(true);b.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams size=new LinearLayout.LayoutParams(0,ui.dp(42),1);
        size.setMargins(0,ui.dp(2),ui.dp(4),ui.dp(2));parent.addView(b,size);return b;
    }
    private void setChip(Button b,String text,boolean selected){
        b.setText(text+"  ▾");b.setContentDescription(text);
        b.setBackground(ui.rounded(selected?DiaryContent.accentFill():DiaryContent.WHITE,12,true));b.setTextColor(selected?DiaryContent.BLUE:DiaryContent.INK);
    }
    private void resetPage(){limit=24;if(results!=null){render();scroll.scrollTo(0,0);}}
    private void render(){
        setChip(subject,filter.subject==null?"Все предметы":filter.subject,filter.subject!=null);
        setChip(week,filter.week==0?"Все недели":"Неделя "+filter.week,filter.week!=0);
        setChip(status,statusName(),filter.status!=WorkCatalog.ALL);
        setChip(placement,placementName(),filter.placement!=WorkCatalog.ANY_PLACEMENT);
        List<WorkCatalog.Entry> matches=WorkCatalog.search(source,filter);
        count.setText("Найдено: "+matches.size()+" из "+source.size());
        results.removeAllViews();
        if(matches.isEmpty())ui.empty(results,"Ничего не найдено. Попробуй убрать один из фильтров или очистить поиск.");
        for(int i=0;i<Math.min(limit,matches.size());i++){
            WorkCatalog.Entry item=matches.get(i);ui.addCard(results,ui.catalogCard(item,()->choose.select(dialog,item,target)));
        }
        if(matches.size()>limit)results.addView(ui.action("Показать ещё  ·  "+(matches.size()-limit),"Показать следующие работы",()->{
            int y=scroll.getScrollY();limit+=24;render();scroll.post(()->scroll.scrollTo(0,y));
        }));
    }
    private String statusName(){
        if(filter.status==WorkCatalog.UNSUBMITTED)return "Не сданные";
        if(filter.status==WorkCatalog.ALL)return "Все статусы";
        return DiaryState.LABELS[filter.status];
    }
    private String placementName(){
        if(filter.placement==WorkCatalog.AVAILABLE)return "Без плана";
        if(filter.placement==WorkCatalog.PLACED)return "В плане";
        return "Любой план";
    }
    interface Selected {void at(int offset);}
    private void choices(String title,String[] values,int selected,Selected callback){
        new AlertDialog.Builder(activity).setTitle(title).setSingleChoiceItems(values,selected,(d,n)->{d.dismiss();callback.at(n);resetPage();}).show();
    }
    private void subjects(){
        ArrayList<String> labels=new ArrayList<>();labels.add("Все предметы");
        try{labels.addAll(snapshot.subjects());}catch(JSONException ignored){}
        choices("Предмет",labels.toArray(new String[0]),filter.subject==null?0:labels.indexOf(filter.subject),
            n->filter.subject=n==0?null:labels.get(n));
    }
    private void weeks(){
        int max=0;for(WorkCatalog.Entry e:source)max=Math.max(max,e.task.week);
        try{max=Math.max(max,snapshot.diary().getInt("weeks"));}catch(JSONException ignored){}
        max=Math.min(1000,max);
        String[] values=new String[max+1];values[0]="Все недели";
        for(int i=1;i<=max;i++)values[i]="Неделя "+i;
        choices("Учебная неделя",values,filter.week,n->filter.week=n);
    }
    private void statuses(){
        String[] values={"Не сданные","Все статусы",DiaryState.LABELS[0],DiaryState.LABELS[1],DiaryState.LABELS[2],DiaryState.LABELS[3]};
        choices("Статус",values,filter.status+2,n->filter.status=n-2);
    }
    private void placements(){
        choices("Личный план",new String[]{"Без плана","Любой план","В плане"},filter.placement,n->filter.placement=n);
    }
}
