package kz.diary.local;

import android.content.*;
import android.graphics.*;
import android.media.MediaScannerConnection;
import android.net.Uri;
import android.os.*;
import android.provider.MediaStore;
import android.view.View;
import java.io.*;
import java.util.Locale;
import java.util.concurrent.*;

final class GalleryExport {
    static final ExecutorService WRITER=Executors.newSingleThreadExecutor();
    static Bitmap capture(View full,int targetWidth){
        int width=Math.max(1,targetWidth);
        full.measure(View.MeasureSpec.makeMeasureSpec(width,View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(0,View.MeasureSpec.UNSPECIFIED));
        int w=full.getMeasuredWidth(),h=full.getMeasuredHeight();
        // Bound bitmap memory, but do not crop.
        ExportGeometry.Size size=ExportGeometry.fit(w,h,Math.min(18_000_000L,Runtime.getRuntime().maxMemory()/24L),8192);
        full.layout(0,0,w,h);
        Bitmap b=Bitmap.createBitmap(size.width,size.height,Bitmap.Config.ARGB_8888);
        try{
            Canvas canvas=new Canvas(b);canvas.drawColor(DiaryContent.PAPER);canvas.scale((float)size.scale,(float)size.scale);
            full.draw(canvas);return b;
        }catch(RuntimeException|Error err){b.recycle();throw err;}
    }
    static void save(Context context,Bitmap b,String mode)throws Exception{
        String name="Дневник-"+mode+"-"+new java.text.SimpleDateFormat("yyyyMMdd-HHmmss-SSS",Locale.ROOT).format(new java.util.Date())+".png";
        if(Build.VERSION.SDK_INT>=29){
            ContentResolver r=context.getContentResolver();ContentValues v=new ContentValues();
            v.put(MediaStore.Images.Media.DISPLAY_NAME,name);v.put(MediaStore.Images.Media.MIME_TYPE,"image/png");
            v.put(MediaStore.Images.Media.RELATIVE_PATH,Environment.DIRECTORY_PICTURES+"/Дневник");
            v.put(MediaStore.Images.Media.IS_PENDING,1);
            Uri out=r.insert(MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY),v);
            if(out==null)throw new IOException("Не удалось создать изображение в галерее.");
            boolean published=false;
            try{
                try(OutputStream data=r.openOutputStream(out,"w")){
                    if(data==null||!b.compress(Bitmap.CompressFormat.PNG,100,data))throw new IOException("Не удалось записать PNG.");
                }
                ContentValues done=new ContentValues();done.put(MediaStore.Images.Media.IS_PENDING,0);
                if(r.update(out,done,null,null)!=1)throw new IOException("Галерея не приняла изображение.");
                published=true;
            }finally{
                if(!published)try{r.delete(out,null,null);}catch(RuntimeException ignored){}
            }
        }else{
            File dir=new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES),"Дневник");
            if(!dir.isDirectory()&&!dir.mkdirs())throw new IOException("Не удалось создать папку галереи.");
            File path=new File(dir,name);
            if(!path.createNewFile())throw new IOException("Изображение с таким именем уже существует.");
            boolean complete=false;
            try{
                try(FileOutputStream stream=new FileOutputStream(path)){
                    if(!b.compress(Bitmap.CompressFormat.PNG,100,stream))throw new IOException("Не удалось записать PNG.");
                    stream.getFD().sync();
                }
                complete=true;
            }finally{if(!complete)path.delete();}
            CountDownLatch indexed=new CountDownLatch(1);
            java.util.concurrent.atomic.AtomicBoolean visible=new java.util.concurrent.atomic.AtomicBoolean(false);
            MediaScannerConnection.scanFile(context,new String[]{path.toString()},new String[]{"image/png"},
                    (filename,uri)->{visible.set(uri!=null);indexed.countDown();});
            if(!indexed.await(8,TimeUnit.SECONDS)||!visible.get())throw new IOException("PNG сохранён в Pictures/Дневник, но галерея ещё не обновилась.");
        }
    }
    private GalleryExport(){}
}
