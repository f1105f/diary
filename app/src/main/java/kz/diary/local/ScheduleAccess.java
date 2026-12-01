package kz.diary.local;

final class ScheduleAccess {
    static boolean editing(boolean editing,boolean export){return editing&&!export;}
    enum Tap { NONE, DETAILS, EDIT, ADD }
    static Tap tap(boolean editing,boolean export,boolean occupied){
        if(export)return Tap.NONE;
        if(occupied)return editing?Tap.EDIT:Tap.DETAILS;
        return editing?Tap.ADD:Tap.NONE;
    }
    static boolean showEmptyAction(boolean editing,boolean export,boolean empty){return empty&&tap(editing,export,false)==Tap.ADD;}
    static int railWidth(int screenWidth,boolean export){
        return export||screenWidth>=340?89:76;
    }
    static int dayWidth(int screenWidth,boolean export){
        if(export)return 116;
        return Math.max(76,Math.min(116,screenWidth-railWidth(screenWidth,false)-64));
    }
    private ScheduleAccess(){}
}
