package kz.diary.local;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;

final class DiaryAppearance {
    private static final String PREFS = "diary_appearance_v1";
    private static final String PAPER_KEY="paper", ACCENT_KEY="accent", TEXT_KEY="text",
        SPACE_KEY="spacing", PARITY_KEY="parity", STARTUP_KEY="startup", ABBR_KEY="abbrev_cells";
    private static final String[] PAPERS={"Бумага","Снег","Шалфей","Лаванда"};
    private static final String[] ACCENTS={"Синий","Зелёный","Фиолетовый","Терракотовый","Графитовый"};
    private static final String[] SIZES={"Мелкий","Обычный","Крупный"};
    private static final String[] SPACING={"Компактно","Обычно","Свободно"};
    private static final int[][] COLORS={
        // Background, surface, text, secondary text, border.
        {0xfff7f5ef,0xffffffff,0xff26334a,0xff626c7f,0xffe4e0d8},
        {0xfff1f5f9,0xffffffff,0xff24324a,0xff5f6d80,0xffd9e2eb},
        {0xffeef3ed,0xfffafff9,0xff23382d,0xff4e665b,0xffd5e0d6},
        {0xfff2eff8,0xfffffbff,0xff322747,0xff655b78,0xffe1d9ed}
    };
    private static final int[] ACCENT_COLORS={0xff3167c9,0xff0e704e,0xff6848a7,0xffa6472e,0xff455a73};
    private static final float[] TEXT_SCALE={.90f,1f,1.12f};
    private static final float[] SPACE_SCALE={.82f,1f,1.20f};
    private static volatile float currentText=1f, currentSpace=1f;
    private static SharedPreferences prefs(Context c){return c.getSharedPreferences(PREFS,Context.MODE_PRIVATE);}
    private static int index(int value,int length,int defaultValue){return value>=0&&value<length?value:defaultValue;}
    static float textScale(){return currentText;}
    /** Scale noncritical layout spacing only; never shrink the actual touch target. */
    static int spacing(Context c,int amount){
        return Math.round(c.getResources().getDisplayMetrics().density*amount*currentSpace);
    }
    static int startup(Context c){return index(prefs(c).getInt(STARTUP_KEY,0),DiaryPresentation.MODES.length,0);}
    static boolean abbreviatedCells(Context c){return prefs(c).getBoolean(ABBR_KEY,false);}
    static boolean showParity(Context c){return prefs(c).getBoolean(PARITY_KEY,false);}
    static boolean usingDark(Context c){CustomThemes.Theme t=ThemePanel.load(c).active();return t!=null&&t.dark();}
    static void apply(Context c){
        SharedPreferences p=prefs(c);
        int[] palette=COLORS[index(p.getInt(PAPER_KEY,0),COLORS.length,0)];
        int accent=ACCENT_COLORS[index(p.getInt(ACCENT_KEY,0),ACCENT_COLORS.length,0)];
        CustomThemes.Theme custom=ThemePanel.load(c).active();
        if(custom!=null){
            int[] value=CustomThemes.rendered(custom.all());
            palette=new int[]{value[0],value[1],value[2],value[3],value[4]};accent=value[5];
        }
        DiaryContent.PAPER=palette[0];
        DiaryContent.WHITE=palette[1];
        DiaryContent.INK=palette[2];
        DiaryContent.MUTE=palette[3];
        DiaryContent.BORDER=palette[4];
        DiaryContent.BLUE=accent;
        DiaryContent.updateStatusColors(custom!=null);
        currentText=TEXT_SCALE[index(p.getInt(TEXT_KEY,1),TEXT_SCALE.length,1)];
        currentSpace=SPACE_SCALE[index(p.getInt(SPACE_KEY,1),SPACE_SCALE.length,1)];
    }
    private static int dp(Context c,int value){return Math.round(c.getResources().getDisplayMetrics().density*value);}
    private static TextView text(Activity a,String value,int size,int color,boolean bold){
        TextView view=new TextView(a);view.setText(value);view.setTextSize(size);view.setTextColor(color);
        if(bold)view.setTypeface(null,Typeface.BOLD);
        return view;
    }
    private static GradientDrawable bg(Activity a,int fill,int stroke,int radius){
        GradientDrawable d=new GradientDrawable();
        d.setColor(fill);d.setCornerRadius(dp(a,radius));d.setStroke(dp(a,1),stroke);return d;
    }
    private static Spinner select(Activity a,LinearLayout root,String caption,String[] values,int value){
        TextView label=text(a,caption,13,DiaryContent.MUTE,true);
        LinearLayout.LayoutParams title=new LinearLayout.LayoutParams(-1,-2);
        title.topMargin=dp(a,10);root.addView(label,title);
        Spinner spinner=new Spinner(a);
        ArrayAdapter<String> adapter=new ArrayAdapter<>(a,android.R.layout.simple_spinner_item,values);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinner.setAdapter(adapter);spinner.setSelection(value);spinner.setContentDescription(caption);
        spinner.setMinimumHeight(dp(a,48));
        root.addView(spinner,new LinearLayout.LayoutParams(-1,-2));return spinner;
    }
    static void show(Activity a,Runnable changed,Runnable alerts,Runnable slots){
        SharedPreferences p=prefs(a);
        LinearLayout page=new LinearLayout(a);page.setOrientation(LinearLayout.VERTICAL);page.setBackgroundColor(DiaryContent.WHITE);
        page.setPadding(dp(a,21),dp(a,5),dp(a,21),dp(a,14));
        TextView intro=text(a,"Настройки сохраняются на этом телефоне.",13,DiaryContent.MUTE,false);
        page.addView(intro);
        CustomThemes.Theme active=ThemePanel.load(a).active();
        Button themes=new Button(a);
        themes.setAllCaps(false);themes.setText(active==null?"Мои темы":"Мои темы · "+active.name);
        themes.setOnClickListener(v->ThemePanel.show(a,changed));page.addView(themes);
        if(active!=null)page.addView(text(a,"Свой фон и акцент действуют поверх встроенных.",12,DiaryContent.MUTE,false));
        Spinner startup=select(a,page,"Основной экран при запуске",DiaryPresentation.MODES,startup(a));
        CheckBox abbreviations=new CheckBox(a);abbreviations.setText("Сокращать предметы только внутри ячеек таблицы");
        abbreviations.setTextColor(DiaryContent.INK);abbreviations.setChecked(abbreviatedCells(a));abbreviations.setMinHeight(dp(a,48));page.addView(abbreviations);
        if(slots!=null){
            Button pairTimes=new Button(a);pairTimes.setAllCaps(false);pairTimes.setText("Время пар");
            pairTimes.setOnClickListener(v->slots.run());page.addView(pairTimes);
        }
        Spinner paper=select(a,page,"Фон",PAPERS,index(p.getInt(PAPER_KEY,0),COLORS.length,0));
        Spinner accent=select(a,page,"Цвет выделения",ACCENTS,index(p.getInt(ACCENT_KEY,0),ACCENT_COLORS.length,0));
        Spinner size=select(a,page,"Размер текста",SIZES,index(p.getInt(TEXT_KEY,1),TEXT_SCALE.length,1));
        Spinner space=select(a,page,"Плотность карточек",SPACING,index(p.getInt(SPACE_KEY,1),SPACE_SCALE.length,1));
        LinearLayout preview=new LinearLayout(a);preview.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams previewParams=new LinearLayout.LayoutParams(-1,-2);
        previewParams.topMargin=dp(a,10);page.addView(preview,previewParams);
        TextView example=text(a,"Предпросмотр · Расписание",16,DiaryContent.BLUE,true);
        TextView sample=text(a,"09:00–10:30  ·  Ауд. 205",13,DiaryContent.INK,false);
        TextView spare=text(a,"Следующая пара",12,DiaryContent.MUTE,false);
        preview.addView(example);preview.addView(sample);preview.addView(spare);
        Runnable update=()->{
            int[] pal=COLORS[index(paper.getSelectedItemPosition(),COLORS.length,0)];
            int ac=ACCENT_COLORS[index(accent.getSelectedItemPosition(),ACCENT_COLORS.length,0)];
            float scale=TEXT_SCALE[index(size.getSelectedItemPosition(),TEXT_SCALE.length,1)], spaceScale=SPACE_SCALE[index(space.getSelectedItemPosition(),SPACE_SCALE.length,1)];
            preview.setBackground(bg(a,pal[0],pal[4],12));
            int padding=dp(a,Math.round(12f*spaceScale));
            preview.setPadding(padding,padding,padding,padding);
            example.setTextColor(ac);example.setTextSize(16*scale);
            sample.setTextColor(pal[2]);sample.setTextSize(13*scale);
            spare.setTextColor(pal[3]);spare.setTextSize(12*scale);
        };
        android.widget.AdapterView.OnItemSelectedListener listener=new android.widget.AdapterView.OnItemSelectedListener(){
            public void onItemSelected(android.widget.AdapterView<?> list,View view,int n,long id){update.run();}
            public void onNothingSelected(android.widget.AdapterView<?> list){}
        };
        paper.setOnItemSelectedListener(listener);accent.setOnItemSelectedListener(listener);
        size.setOnItemSelectedListener(listener);space.setOnItemSelectedListener(listener);
        update.run();
        CheckBox parity=new CheckBox(a);parity.setText("Показывать чётность недели в расписании");
        parity.setTextColor(DiaryContent.INK);parity.setChecked(showParity(a));parity.setMinHeight(dp(a,48));page.addView(parity);
        Button reset=new Button(a,null,android.R.attr.borderlessButtonStyle);
        reset.setAllCaps(false);reset.setTextColor(DiaryContent.BLUE);reset.setText("Сбросить к исходным");
        boolean[] resetTheme={false};
        reset.setOnClickListener(v->{resetTheme[0]=true;paper.setSelection(0);accent.setSelection(0);size.setSelection(1);
            space.setSelection(1);parity.setChecked(false);startup.setSelection(0);abbreviations.setChecked(false);update.run();});
        page.addView(reset);
        ScrollView scroll=new ScrollView(a);scroll.addView(page);
        AlertDialog.Builder builder=new AlertDialog.Builder(a).setTitle("Настройки").setView(scroll)
            .setNegativeButton("Отмена",null).setPositiveButton("Сохранить",(d,w)->{
                if(resetTheme[0])try{ThemePanel.clearSelection(a);}catch(IllegalStateException e){android.widget.Toast.makeText(a,e.getMessage(),android.widget.Toast.LENGTH_SHORT).show();return;}
                p.edit().putInt(PAPER_KEY,paper.getSelectedItemPosition()).putInt(ACCENT_KEY,accent.getSelectedItemPosition())
                    .putInt(TEXT_KEY,size.getSelectedItemPosition()).putInt(SPACE_KEY,space.getSelectedItemPosition())
                    .putBoolean(PARITY_KEY,parity.isChecked()).putInt(STARTUP_KEY,startup.getSelectedItemPosition())
                    .putBoolean(ABBR_KEY,abbreviations.isChecked()).apply();
                apply(a);if(changed!=null)changed.run();
            });
        if(alerts!=null)builder.setNeutralButton("Напоминания",(d,w)->alerts.run());
        builder.show();
    }
    private DiaryAppearance(){}
}
