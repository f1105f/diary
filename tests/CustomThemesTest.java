package kz.diary.local;

import org.json.*;
import java.util.*;

public final class CustomThemesTest {
    static final String ONE="ab000000-0000-0000-0000-000000000000", TWO="cd000000-0000-0000-0000-000000000000";
    static void check(boolean b,String name){if(!b)throw new AssertionError(name);}
    public static void main(String[] args){
        CustomThemes current=CustomThemes.read("");
        check(current.active()==null&&current.themes.isEmpty(),"v0.8 with no theme store retains built-ins");
        check(CustomThemes.problem(CustomThemes.LIGHT)==null&&CustomThemes.problem(CustomThemes.DARK)==null,"both editor presets valid");
        DiaryState data=new DiaryState();data.receive(PresentationTest.response(),null);
        String before=data.data.toString();
        CustomThemes.Theme light=new CustomThemes.Theme(ONE,"Моя светлая",CustomThemes.LIGHT);
        CustomThemes.Theme dark=new CustomThemes.Theme(TWO,"Тёмная",CustomThemes.DARK);
        current.save(light);current.save(dark);current.select(TWO);
        current=CustomThemes.read(current.json().toString());
        check(current.active().dark()&&current.themes.size()==2,"save, apply and restart persist same theme");
        current.save(new CustomThemes.Theme(TWO,"Лес",CustomThemes.DARK));
        check(current.themes.size()==2&&"Лес".equals(current.active().name),"edit preserves ID and active state");
        current.save(new CustomThemes.Theme(TWO,light.name,CustomThemes.DARK));
        check(current.themes.size()==2&&current.find(ONE)!=null&&current.find(TWO)!=null&&
                current.find(ONE).name.equals(current.find(TWO).name),"duplicated names do not merge records");
        int[] bad=new int[CustomThemes.COUNT];Arrays.fill(bad,0xff557755);
        bad[CustomThemes.PAPER]=0xff141414;
        check(CustomThemes.problem(bad)!=null,"low contrast/mixed brightness still earns a warning");
        String longName=String.join("",Collections.nCopies(128,"Цвет 🎨 "));
        String longId=new UUID(1,2).toString(),blankId=new UUID(1,3).toString();
        current.save(new CustomThemes.Theme(longId,longName,bad));
        current.save(new CustomThemes.Theme(blankId,"   ",bad));
        for(int i=0;i<60;i++)current.save(new CustomThemes.Theme(new UUID(3,i).toString(),"Повтор",bad));
        current.select(longId);
        CustomThemes many=CustomThemes.read(current.json().toString());
        check(many.themes.size()==64&&many.active().name.equals(longName.trim())&&
                Arrays.equals(many.active().all(),bad)&&many.find(blankId).name.equals("Без названия"),
                "64 themes, long/empty names and unaltered low-contrast palette survive reload");
        int[] render=CustomThemes.rendered(bad);
        check(render[0]==bad[0]&&render[1]==bad[1]&&render[4]==bad[4]&&render[2]!=bad[2],
                "only visible text is adapted, no background, border or stored color is changed");
        int[] mono=new int[CustomThemes.COUNT];Arrays.fill(mono,0xffababab);
        int[] visible=CustomThemes.rendered(mono);
        for(int slot:new int[]{CustomThemes.INK,CustomThemes.MUTED,CustomThemes.ACCENT})
            check(CustomThemes.contrast(visible[slot],mono[0])>=4.5,"monochrome theme keeps controls legible");
        CustomThemes reduced=new CustomThemes();reduced.save(light);reduced.save(dark);current=reduced;
        for(int[] x:new int[][]{CustomThemes.LIGHT,CustomThemes.DARK}){
            int alert=CustomThemes.alert(x[0],x[1]);
            check(CustomThemes.contrast(alert,x[0])>=4.5&&CustomThemes.contrast(alert,x[1])>=4.5,"cancellation text remains visible");
            for(int seed:new int[]{0xff42aa73,0xffe8a92d,0xff4b86de,alert}){
                int selected=CustomThemes.tint(x[1],seed,.25f,x[2],x[3],x[5]);
                check(CustomThemes.contrast(selected,x[2])>=4.5&&CustomThemes.contrast(selected,x[3])>=4.5&&CustomThemes.contrast(selected,x[5])>=4.5,
                    "status plate contrast after applying theme");
            }
        }
        check(CustomThemes.hex(CustomThemes.parse("#afd103")).equals("#AFD103"),"hex roundtrip");
        current.select("");check(current.active()==null&&current.themes.size()==2,"reset selection preserves custom themes");
        current.select(TWO);current.remove(TWO);check(current.active()==null&&current.themes.size()==1,"delete active falls back safely");
        JSONObject corrupted=new JSONObject().put("active","garbage").put("themes",new JSONArray().put(new JSONObject()).put(light.json()));
        check(CustomThemes.read(corrupted.toString()).themes.size()==1&&CustomThemes.read(corrupted.toString()).active()==null,"corrupt preference entry isolated");
        check(data.data.toString().equals(before),"theme edits are isolated from Wi-Fi diary data");
        System.out.println("PASS: theme migration, create/edit/reset/delete/restart, non-blocking contrast warnings, data isolation");
    }
}
