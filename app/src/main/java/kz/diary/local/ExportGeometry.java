package kz.diary.local;

final class ExportGeometry {
    static final class Size {
        final int width,height;final double scale;
        Size(int w,int h,double scale){width=w;height=h;this.scale=scale;}
    }
    static Size fit(int w,int h,long maxPixels,int maxSide){
        if(w<1||h<1||maxPixels<1||maxSide<1)throw new IllegalArgumentException("Здесь пока нечего сохранять.");
        double scale=Math.min(1d,Math.min((double)maxSide/Math.max(w,h),Math.sqrt(maxPixels/((double)w*h))));
        if(scale<.27)throw new IllegalArgumentException("Изображение слишком большое. Для таблицы выбери предмет или неделю.");
        return new Size(Math.max(1,(int)Math.ceil(w*scale)),Math.max(1,(int)Math.ceil(h*scale)),scale);
    }
    private ExportGeometry(){}
}
