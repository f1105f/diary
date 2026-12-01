package kz.diary.local;

import java.util.*;
import org.json.*;

/** Portable preference model; never included in shared diary data. */
final class CustomThemes {
    static final int PAPER=0,SURFACE=1,INK=2,MUTED=3,BORDER=4,ACCENT=5,COUNT=6;
    static final int[] LIGHT={0xfff7f5ef,0xffffffff,0xff26334a,0xff626c7f,0xffe4e0d8,0xff3167c9};
    static final int[] DARK={0xff152019,0xff1d2b21,0xffedf9ee,0xffb9cfc0,0xff4b6554,0xff92ebbb};
    final List<Theme> themes=new ArrayList<>();
    String active="";
    static final class Theme {
        final String id,name;
        private final int[] colors;
        Theme(String id,String name,int[] values){
            UUID.fromString(id);this.id=id;this.colors=values.clone();
            String clean=name.trim();
            for(int i=0;i<clean.length();i++)if(Character.isISOControl(clean.charAt(i)))
                throw new IllegalArgumentException("Название темы должно быть одной строкой.");
            this.name=clean.isEmpty()?"Без названия":clean;
            if(values.length!=COUNT)throw new IllegalArgumentException("Нужно задать шесть цветов.");
            for(int value:values)if((value>>>24)!=255)throw new IllegalArgumentException("Используй непрозрачные цвета.");
        }
        int color(int slot){return colors[slot];}
        int[] all(){return colors.clone();}
        boolean dark(){return luminance(color(PAPER))<.18;}
        JSONObject json()throws JSONException{
            JSONArray rows=new JSONArray();for(int color:colors)rows.put(hex(color));
            return new JSONObject().put("id",id).put("name",name).put("colors",rows);
        }
        static Theme read(JSONObject j)throws JSONException{
            JSONArray raw=j.getJSONArray("colors");if(raw.length()!=COUNT)throw new JSONException("Invalid theme colors");
            int[] colors=new int[COUNT];for(int i=0;i<COUNT;i++)colors[i]=parse(raw.getString(i));
            return new Theme(j.getString("id"),j.getString("name"),colors);
        }
    }
    static CustomThemes read(String value){
        CustomThemes out=new CustomThemes();
        if(value==null||value.isEmpty())return out;
        try{
            JSONObject j=new JSONObject(value);JSONArray saved=j.getJSONArray("themes");
            Set<String> ids=new HashSet<>();
            for(int i=0;i<saved.length();i++){
                try{Theme t=Theme.read(saved.getJSONObject(i));if(ids.add(t.id))out.themes.add(t);}
                catch(JSONException|IllegalArgumentException ignored){}
            }
            String id=j.optString("active","");if(out.find(id)!=null)out.active=id;
        }catch(JSONException ignored){}
        return out;
    }
    JSONObject json()throws JSONException{
        JSONArray data=new JSONArray();for(Theme t:themes)data.put(t.json());
        return new JSONObject().put("schema",1).put("active",active).put("themes",data);
    }
    Theme find(String id){for(Theme t:themes)if(t.id.equals(id))return t;return null;}
    Theme active(){return find(active);}
    void save(Theme theme){
        for(int i=0;i<themes.size();i++)if(themes.get(i).id.equals(theme.id)){themes.set(i,theme);return;}
        themes.add(theme);
    }
    void select(String id){
        if(!id.isEmpty()&&find(id)==null)throw new IllegalArgumentException("Тема не найдена.");
        active=id;
    }
    void remove(String id){
        themes.removeIf(t->t.id.equals(id));
        if(active.equals(id))active="";
    }
    static int parse(String text){
        String value=text.trim().replaceFirst("^#","");
        if(!value.matches("[0-9a-fA-F]{6}"))throw new IllegalArgumentException("Используй цвет вида #123ABC.");
        return (int)(0xff000000L|Long.parseLong(value,16));
    }
    static String hex(int color){return String.format(Locale.ROOT,"#%06X",color&0xffffff);}
    private static int channel(int c,int shift){return (c>>>shift)&255;}
    private static double linear(int x){double v=x/255d;return v<=.04045?v/12.92:Math.pow((v+.055)/1.055,2.4);}
    static double luminance(int c){return .2126*linear(channel(c,16))+.7152*linear(channel(c,8))+.0722*linear(channel(c,0));}
    static double contrast(int a,int b){double x=luminance(a),y=luminance(b);return(Math.max(x,y)+.05)/(Math.min(x,y)+.05);}
    static int readable(int preferred,int first,int second){
        if(Math.min(contrast(preferred,first),contrast(preferred,second))>=4.5)return preferred;
        int best=preferred;double score=Math.min(contrast(preferred,first),contrast(preferred,second));
        for(int gray=0;gray<=255;gray+=5){
            int candidate=0xff000000|(gray*0x010101);
            double next=Math.min(contrast(candidate,first),contrast(candidate,second));
            if(next>score){best=candidate;score=next;}
        }
        return best;
    }
    static int readableOn(int preferred,int background){return readable(preferred,background,background);}
    static int[] rendered(int[] colors){
        int[] value=colors.clone();
        for(int channel:new int[]{INK,MUTED,ACCENT})value[channel]=readable(colors[channel],colors[PAPER],colors[SURFACE]);
        return value;
    }
    static String problem(int[] x){
        if(x.length!=COUNT)return "Нужно задать шесть цветов.";
        if(contrast(x[BORDER],x[PAPER])<1.12||contrast(x[BORDER],x[SURFACE])<1.12)return "Границы могут быть незаметны на выбранном фоне.";
        if((luminance(x[PAPER])<.18)!=(luminance(x[SURFACE])<.18))return "На светлых и тёмных поверхностях не весь текст будет одинаково читаем.";
        for(int k:new int[]{INK,MUTED,ACCENT})for(int b:new int[]{PAPER,SURFACE})
            if(contrast(x[k],x[b])<4.5)return (k==INK?"Основному тексту":k==MUTED?"Дополнительному тексту":"Акценту")+" не хватает контраста. Приложение подберёт более читаемый цвет.";
        return null;
    }
    static int mix(int a,int b,float ratio){
        int out=0xff000000;
        for(int shift:new int[]{0,8,16})out|=Math.round(channel(a,shift)*(1-ratio)+channel(b,shift)*ratio)<<shift;
        return out;
    }
    /** Maintain text readability while tinting a surface for status or selection. */
    static int tint(int base,int seed,float ratio,int... text){
        for(float factor=ratio;factor>=0;factor-=.02f){
            int mixed=mix(base,seed,factor);
            boolean good=true;for(int color:text)if(contrast(mixed,color)<4.5){good=false;break;}
            if(good)return mixed;
        }
        return base;
    }
    static int alert(int paper,int surface){
        int seed=luminance(surface)<.18?0xffff8090:0xffac2333;
        int fallback=luminance(surface)<.18?0xffffffff:0xff000000;
        for(float ratio=0;ratio<=1.001f;ratio+=.04f){
            int value=mix(seed,fallback,ratio);
            if(contrast(value,paper)>=4.5&&contrast(value,surface)>=4.5)return value;
        }
        return readable(seed,paper,surface);
    }
}
