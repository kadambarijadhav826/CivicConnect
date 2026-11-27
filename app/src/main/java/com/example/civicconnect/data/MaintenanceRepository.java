package com.example.civicconnect.data;

import android.content.ContentResolver;
import android.content.Context;
import android.net.Uri;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.storage.StorageMetadata;
import java.util.List;
import java.util.Map;

/** Uses the existing PreventiveMaintenanceTasks collection; Firebase rules enforce roles independently. */
public final class MaintenanceRepository {
    public interface Completion { void done(boolean success,String message); }
    private static final String COLLECTION="PreventiveMaintenanceTasks";
    private MaintenanceRepository() { }

    public static void create(Context context,MaintenanceTask task,Uri before,Uri after,Completion completion) {
        if(!task.isValid()){completion.done(false,"Check title, description, area, category, department and dates.");return;}
        upload(context,task,before,0,completion,()->upload(context,task,after,1,completion,()->{
            task.createdAt=System.currentTimeMillis();task.updatedAt=task.createdAt;
            FirebaseFirestore.getInstance().collection(COLLECTION).document(task.id).set(task.toMap())
                    .addOnSuccessListener(v->completion.done(true,"Maintenance task saved."))
                    .addOnFailureListener(e->completion.done(false,"Task could not be saved. Check admin authorization and connection."));
        }));
    }
    private static void upload(Context context,MaintenanceTask task,Uri uri,int which,Completion completion,Runnable next) {
        if(uri==null){next.run();return;}
        ContentResolver resolver=context.getContentResolver();String mime=resolver.getType(uri);
        if(!allowed(mime)){completion.done(false,"Maintenance photos must be JPEG, PNG or WebP images.");return;}
        String name=which==0?"before":"after";String ext="image/png".equals(mime)?".png":"image/webp".equals(mime)?".webp":".jpg";
        com.google.firebase.storage.StorageReference ref=com.google.firebase.storage.FirebaseStorage.getInstance().getReference().child("maintenance/"+task.id+"/"+name+ext);
        StorageMetadata metadata=new StorageMetadata.Builder().setContentType(mime).build();
        ref.putFile(uri,metadata).addOnSuccessListener(snapshot->{if(which==0)task.beforePhotoPath=ref.getPath();else task.afterPhotoPath=ref.getPath();next.run();})
                .addOnFailureListener(e->completion.done(false,"Photo upload failed. The task was not published; retry the creation."));
    }
    private static boolean allowed(String mime){return "image/jpeg".equals(mime)||"image/png".equals(mime)||"image/webp".equals(mime);}
    public static void uploadAfterPhoto(Context context,String id,Uri photo,Completion completion){MaintenanceTask holder=new MaintenanceTask();holder.id=id;upload(context,holder,photo,1,completion,()->FirebaseFirestore.getInstance().collection(COLLECTION).document(id).update("afterPhotoPath",holder.afterPhotoPath,"updatedAt",System.currentTimeMillis(),"updatedBy",com.google.firebase.auth.FirebaseAuth.getInstance().getCurrentUser().getUid()).addOnSuccessListener(v->completion.done(true,"Completion photo uploaded.")).addOnFailureListener(e->completion.done(false,"Photo is uploaded, but its task record could not be updated.")));}
    public static void update(String id,Map<String,Object> updates,Completion completion){
        if(updates.containsKey("status")&&!MaintenanceTask.isStatus(String.valueOf(updates.get("status")))){completion.done(false,"Choose Planned, In Progress, or Completed.");return;}
        updates.put("updatedAt",System.currentTimeMillis());FirebaseFirestore.getInstance().collection(COLLECTION).document(id).update(updates).addOnSuccessListener(v->completion.done(true,"Maintenance update saved.")).addOnFailureListener(e->completion.done(false,"Update failed. Verify Admin access and connection."));
    }
    public static void read(boolean admin,java.util.function.Consumer<List<MaintenanceTask>> success,java.util.function.Consumer<String> failure){
        com.google.firebase.firestore.Query query=FirebaseFirestore.getInstance().collection(COLLECTION);if(!admin)query=query.whereEqualTo("isPublished",true);
        query.get(com.google.firebase.firestore.Source.SERVER).addOnSuccessListener(snapshot->{java.util.List<MaintenanceTask> list=new java.util.ArrayList<>();for(com.google.firebase.firestore.DocumentSnapshot d:snapshot){Map<String,Object> data=d.getData();if(data!=null)list.add(MaintenanceTask.from(d.getId(),data));}success.accept(list);}).addOnFailureListener(e->failure.accept("Maintenance updates could not be loaded. Check your connection and access."));
    }
}
