package kz.diary.local;

import android.app.*;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.*;
import android.view.Gravity;
import android.widget.*;
import org.json.*;
import java.util.*;

final class ThemePanel {
    private static final String PREFS="diary_custom_themes_v1", RECORD="record";
    private static final String[] LABELS={"Фон приложения","Карточки","Основной текст","Вторичный текст","Границы","Акцент"};
    static CustomThemes load(Context context){return CustomThemes.read(prefs(context).getString(RECORD,""));}
    private static SharedPreferences prefs(Context c){return c.getSharedPreferences(PREFS,Context.MODE_PRIVATE);}
    static void clearSelection(Context c){
        CustomThemes themes=load(c);themes.select("");persist(c,themes);
    }
    private static void persist(Context c,CustomThemes themes){
        try{
            if(!prefs(c).edit().putString(RECORD,themes.json().toString()).commit())
                throw new IllegalStateException("Не удалось сохранить тему.");
        }catch(JSONException e){throw new IllegalStateException("Не удалось сохранить тему.");}
    }
    private static int dp(Context c,int n){return Math.round(c.getResources().getDisplayMetrics().density*n);}
    private static LinearLayout column(Context c){
        LinearLayout l=new LinearLayout(c);l.setOrientation(LinearLayout.VERTICAL);return l;
    }
    private static TextView text(Context c,String value,int size,int color,boolean bold){
        TextView t=new TextView(c);t.setText(value);t.setTextSize(size);t.setTextColor(color);if(bold)t.setTypeface(null,Typeface.BOLD);return t;
    }
    private static GradientDrawable bg(Context c,int fill,int edge,int radius){
        GradientDrawable d=new GradientDrawable();d.setColor(fill);d.setStroke(dp(c,1),edge);d.setCornerRadius(dp(c,radius));return d;
    }
    private static Button button(Activity a,String label,Runnable click){
        Button b=new Button(a,null,android.R.attr.borderlessButtonStyle);b.setAllCaps(false);b.setText(label);
        b.setTextColor(CustomThemes.readableOn(DiaryContent.BLUE,DiaryContent.WHITE));b.setMinimumHeight(dp(a,48));b.setOnClickListener(v->click.run());return b;
    }
    private static void toast(Activity a,String s){Toast.makeText(a,s,Toast.LENGTH_SHORT).show();}
    static void show(Activity a,Runnable applied){
        CustomThemes themes=load(a);
        LinearLayout root=column(a);root.setBackgroundColor(DiaryContent.WHITE);
        root.setPadding(dp(a,18),dp(a,10),dp(a,18),dp(a,10));
        root.addView(text(a,"Темы хранятся только на этом устройстве.",13,DiaryContent.MUTE,false));
        ScrollView scroll=new ScrollView(a);scroll.addView(root);
        AlertDialog list=new AlertDialog.Builder(a).setTitle("Мои темы").setView(scroll).setNegativeButton("Закрыть",null).create();
        if(themes.active()!=null)root.addView(button(a,"Вернуть встроенное оформление",()->{
            try{clearSelection(a);list.dismiss();applied.run();}catch(IllegalStateException e){toast(a,e.getMessage());}
        }));
        root.addView(button(a,"+ Создать тему",()->edit(a,null,null,()->{list.dismiss();applied.run();})));
        if(themes.themes.isEmpty())root.addView(text(a,"Своих тем пока нет. Можно начать со светлой или тёмной основы.",13,DiaryContent.MUTE,false));
        for(CustomThemes.Theme theme:themes.themes){
            int[] colors=theme.all();
            LinearLayout row=column(a);row.setPadding(dp(a,12),dp(a,10),dp(a,12),dp(a,9));
            row.setBackground(bg(a,colors[CustomThemes.SURFACE],colors[CustomThemes.BORDER],11));
            row.addView(text(a,theme.name+(theme.id.equals(themes.active)?"  ·  Активна":""),16,CustomThemes.readableOn(colors[CustomThemes.INK],colors[CustomThemes.SURFACE]),true));
            row.addView(text(a,"Фон  •  Карточка  •  Акцент",12,CustomThemes.readableOn(colors[CustomThemes.MUTED],colors[CustomThemes.SURFACE]),false));
            LinearLayout stamps=new LinearLayout(a);stamps.setGravity(Gravity.CENTER_VERTICAL);
            for(int k:new int[]{CustomThemes.PAPER,CustomThemes.SURFACE,CustomThemes.ACCENT,CustomThemes.INK}){
                android.view.View stamp=new android.view.View(a);stamp.setBackground(bg(a,colors[k],colors[CustomThemes.BORDER],5));
                LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(dp(a,27),dp(a,14));p.rightMargin=dp(a,4);stamps.addView(stamp,p);
            }
            row.addView(stamps);
            LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.topMargin=dp(a,8);root.addView(row,p);
            row.setFocusable(true);
            row.setOnClickListener(v->new AlertDialog.Builder(a).setTitle(theme.name).setItems(new String[]{"Применить","Изменить","Создать копию","Удалить"},(d,n)->{
                if(n==0){
                    try{CustomThemes current=load(a);current.select(theme.id);persist(a,current);list.dismiss();applied.run();}
                    catch(IllegalArgumentException|IllegalStateException e){toast(a,e.getMessage());}
                }else if(n==1)edit(a,theme,null,()->{list.dismiss();applied.run();});
                else if(n==2)edit(a,null,theme,()->{list.dismiss();applied.run();});
                else new AlertDialog.Builder(a).setMessage("Удалить тему «"+theme.name+"»?")
                    .setNegativeButton("Отмена",null).setPositiveButton("Удалить",(x,y)->{
                        try{
                            CustomThemes current=load(a);boolean active=theme.id.equals(current.active);
                            current.remove(theme.id);persist(a,current);list.dismiss();
                            if(active)applied.run();else show(a,applied);
                        }catch(IllegalStateException e){toast(a,e.getMessage());}
                    }).show();
            }).show());
        }
        list.show();
    }
    private static void edit(Activity a,CustomThemes.Theme old,CustomThemes.Theme copy,Runnable applied){
        LinearLayout page=column(a);page.setBackgroundColor(DiaryContent.WHITE);page.setPadding(dp(a,18),dp(a,9),dp(a,18),dp(a,12));
        EditText name=new EditText(a);name.setHint("Название темы");name.setSingleLine(true);
        name.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        if(old!=null)name.setText(old.name);
        else if(copy!=null)name.setText(copy.name+" (копия)");
        page.addView(name);
        LinearLayout preview=column(a);page.addView(preview,new LinearLayout.LayoutParams(-1,-2));
        LinearLayout sample=column(a);preview.addView(sample,new LinearLayout.LayoutParams(-1,-2));
        TextView sampleTitle=text(a,"Расписание",18,DiaryContent.INK,true),sampleDetail=text(a,"09:00–09:50  ·  Ауд. 210",13,DiaryContent.MUTE,false);
        TextView sampleChip=text(a,"Следующая пара",12,DiaryContent.BLUE,true);
        sample.addView(sampleTitle);sample.addView(sampleDetail);sample.addView(sampleChip);
        TextView hint=text(a,"",12,DiaryContent.MUTE,true);page.addView(hint);
        LinearLayout presets=new LinearLayout(a);page.addView(presets);
        EditText[] color=new EditText[CustomThemes.COUNT];
        Runnable light=()->fill(color,CustomThemes.LIGHT),dark=()->fill(color,CustomThemes.DARK);
        presets.addView(button(a,"Светлая основа",light),new LinearLayout.LayoutParams(0,-2,1));
        presets.addView(button(a,"Тёмная основа",dark),new LinearLayout.LayoutParams(0,-2,1));
        android.view.View[] swatches=new android.view.View[color.length];
        for(int i=0;i<color.length;i++){
            LinearLayout line=new LinearLayout(a);line.setGravity(Gravity.CENTER_VERTICAL);page.addView(line);
            line.addView(text(a,LABELS[i],13,DiaryContent.INK,false),new LinearLayout.LayoutParams(0,-2,1));
            swatches[i]=new android.view.View(a);line.addView(swatches[i],new LinearLayout.LayoutParams(dp(a,24),dp(a,24)));
            EditText field=new EditText(a);field.setSingleLine(true);field.setHint("#RRGGBB");field.setTextSize(14);
            field.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
            field.setContentDescription(LABELS[i]);field.setFilters(new InputFilter[]{new InputFilter.LengthFilter(7)});
            color[i]=field;line.addView(field,new LinearLayout.LayoutParams(dp(a,104),-2));
        }
        int[] current={DiaryContent.PAPER,DiaryContent.WHITE,DiaryContent.INK,DiaryContent.MUTE,DiaryContent.BORDER,DiaryContent.BLUE};
        fill(color,old!=null?old.all():copy!=null?copy.all():current);
        ScrollView scroll=new ScrollView(a);scroll.addView(page);
        AlertDialog editor=new AlertDialog.Builder(a).setTitle(old==null?"Новая тема":"Изменить тему").setView(scroll)
            .setNegativeButton("Отмена",null).setPositiveButton("Сохранить",null).create();
        Runnable update=()->{
            int[] palette=new int[color.length];String issue=null;
            for(int i=0;i<color.length;i++)try{
                palette[i]=CustomThemes.parse(color[i].getText().toString());
                swatches[i].setBackground(bg(a,palette[i],DiaryContent.BORDER,5));
            }catch(IllegalArgumentException e){issue="Введи шесть шестизначных HEX-цветов.";swatches[i].setBackground(bg(a,DiaryContent.EMPTY,DiaryContent.BORDER,5));}
            if(issue==null){
                int pad=dp(a,10);preview.setPadding(pad,pad,pad,pad);sample.setPadding(pad,pad,pad,pad);
                preview.setBackground(bg(a,palette[0],palette[4],12));sample.setBackground(bg(a,palette[1],palette[4],10));
                int[] rendered=CustomThemes.rendered(palette);
                sampleTitle.setTextColor(rendered[2]);sampleDetail.setTextColor(rendered[3]);sampleChip.setTextColor(rendered[5]);
            }
            String warning=issue==null?CustomThemes.problem(palette):null;
            hint.setText(issue!=null?issue:warning!=null?warning+" Сохранить всё равно можно.":"✓  Цвета читаемы");
            hint.setTextColor(CustomThemes.readableOn(issue==null&&warning==null?DiaryContent.BLUE:DiaryContent.RED,DiaryContent.WHITE));
            Button save=editor.getButton(AlertDialog.BUTTON_POSITIVE);if(save!=null)save.setEnabled(issue==null);
        };
        TextWatcher watcher=new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            public void onTextChanged(CharSequence s,int start,int before,int count){update.run();}
            public void afterTextChanged(Editable s){}
        };
        for(EditText field:color)field.addTextChangedListener(watcher);
        editor.setOnShowListener(d->{
            update.run();
            editor.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
                try{
                    int[] palette=new int[color.length];for(int i=0;i<color.length;i++)palette[i]=CustomThemes.parse(color[i].getText().toString());
                    CustomThemes currentThemes=load(a);
                    CustomThemes.Theme t=new CustomThemes.Theme(old==null?UUID.randomUUID().toString():old.id,name.getText().toString(),palette);
                    currentThemes.save(t);currentThemes.select(t.id);persist(a,currentThemes);editor.dismiss();applied.run();
                }catch(IllegalArgumentException|IllegalStateException e){toast(a,e.getMessage());}
            });
        });editor.show();
    }
    private static void fill(EditText[] fields,int[] colors){
        for(int i=0;i<fields.length;i++)if(fields[i]!=null)fields[i].setText(CustomThemes.hex(colors[i]));
    }
    private ThemePanel(){}
}
