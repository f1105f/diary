package kz.diary.local;

import android.content.Context;
import android.util.AtomicFile;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.*;
import java.util.Arrays;
import org.json.*;

final class DiaryStore {
    // One serialized worker: a refresh cannot roll back an edit made while a request is in flight.
    static final ExecutorService IO=Executors.newSingleThreadExecutor();
    private final AtomicFile file;
    private final Context app;
    DiaryStore(Context context){app=context.getApplicationContext();file=new AtomicFile(new File(app.getNoBackupFilesDir(),"diary-state.json"));}
    DiaryState read() throws Exception{
        try {return new DiaryState(new JSONObject(new String(file.readFully(),StandardCharsets.UTF_8)));}
        catch(FileNotFoundException e){if(file.getBaseFile().exists())throw e;return new DiaryState();}
    }
    void save(DiaryState state) throws IOException {
        byte[] bytes=state.data.toString().getBytes(StandardCharsets.UTF_8);
        FileOutputStream stream=file.startWrite();
        try{stream.write(bytes);file.finishWrite(stream);}
        catch(IOException|RuntimeException e){file.failWrite(stream);throw e;}
        if(!Arrays.equals(bytes,file.readFully()))throw new IOException("Не удалось сохранить копию на телефоне.");
    }
    DiaryState sync() throws Exception {
        DiaryState s=read();
        Pairing p=s.pairing();
        if(p==null)return s;
        // Save each fully acknowledged batch. The same bases are safely retried on a lost response.
        for(int i=0;i<20;i++){
            JSONArray batch=s.batch();
            if(batch.length()==0)break;
            JSONObject response=LanClient.request(app,p,"/v1/edits",new JSONObject().put("edits",batch));
            s.receive(response,batch);save(s);
        }
        if(!s.plan().supported() || (s.plan().batch().length()==0&&s.batch().length()==0)){
            s.receive(LanClient.request(app,p,"/v1/diary",null),null);save(s);
        }
        if(s.plan().supported()){
            for(int i=0;i<20;i++){
                JSONArray plan=s.plan().batch();
                if(plan.length()==0)break;
                JSONObject response=LanClient.request(app,p,"/v1/plan",new JSONObject().put("edits",plan));
                s.receive(response,null);s.plan().ack(response,plan);save(s);
            }
        }
        if(s.timetable().supported()){
            for(int i=0;i<20;i++){
                JSONArray sent=s.timetable().batch();if(sent.length()==0)break;
                JSONObject result=LanClient.request(app,p,"/v1/timetable",new JSONObject().put("edits",sent));
                s.receive(result,null);s.timetable().ack(result,sent);save(s);
            }
        }
        if(s.exceptions().supported()){
            for(int i=0;i<20;i++){
                JSONArray sent=s.exceptions().batch();if(sent.length()==0)break;
                JSONObject result=LanClient.request(app,p,"/v1/timetable-exceptions",new JSONObject().put("edits",sent));
                s.receive(result,null);s.exceptions().ack(result,sent);save(s);
            }
        }
        if(s.slots().supported()){
            JSONObject request=s.slots().request();
            if(request!=null){
                JSONObject result=LanClient.request(app,p,"/v1/timetable-slots",request);
                s.receive(result,null);s.slots().ack(result);save(s);
            }
        }
        return s;
    }
    void connect(Pairing p) throws Exception{
        DiaryState next=read().copy();next.pair(p);
        JSONObject health=LanClient.request(app,p,"/v1/health",null);
        if(health.getInt("version")!=1)throw new IOException("Несовместимая версия приложения на ПК.");
        next.receive(LanClient.request(app,p,"/v1/diary",null),null);
        save(next);
    }
}
