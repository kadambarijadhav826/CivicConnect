package com.example.civicconnect.data;

import android.content.Context;
import android.net.Uri;
import androidx.annotation.NonNull;
import androidx.work.Worker;
import androidx.work.WorkerParameters;
import androidx.work.Data;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.FirebaseApp;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.FirebaseFirestoreException;
import com.google.firebase.firestore.WriteBatch;
import com.google.firebase.storage.StorageException;
import com.google.firebase.storage.StorageMetadata;
import com.google.firebase.storage.StorageReference;
import com.google.firebase.storage.UploadTask;
import java.io.File;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;

/** Durable at-least-once sync. Complaint IDs and image paths make retries idempotent. */
public class SyncWorker extends Worker {
    private static final long TASK_TIMEOUT_SECONDS=60;
    private final LocalStore local;

    public SyncWorker(@NonNull Context context,@NonNull WorkerParameters params){
        super(context,params);local=new LocalStore(context.getApplicationContext());
    }

    @NonNull @Override public Result doWork(){
        local.resetInterruptedUploads();
        if(FirebaseApp.getApps(getApplicationContext()).isEmpty())
            return Result.retry();
        FirebaseUser user;
        try{user=FirebaseAuth.getInstance().getCurrentUser();}
        catch(IllegalStateException error){return Result.retry();}
        // Auth can still be restoring after a process restart. Keep durable outbox rows
        // pending; never turn them into an unretryable local-only failure here.
        if(user==null)return Result.retry();
        if(SyncRetryPolicy.shouldDeferForNetwork(NetworkMonitor.hasInternet(getApplicationContext())))return Result.retry();

        List<Complaint> pending=local.pendingForUser(user.getUid());
        if(pending.isEmpty())return Result.success();
        boolean retry=false,permanentFailure=false;
        for(Complaint queued:pending){
            Complaint complaint=local.claim(queued.id,user.getUid());
            if(complaint==null)continue;
            setProgressAsync(new Data.Builder().putString("complaintId",complaint.id).putString("syncState",SyncState.UPLOADING).build());
            try{
                syncOne(complaint,user.getUid());
            }catch(Exception error){
                Throwable cause=rootCause(error);String message=safeMessage(cause);
                SyncRetryPolicy.FailureKind kind=isPermanent(cause)
                        ?SyncRetryPolicy.FailureKind.PERMANENT:SyncRetryPolicy.FailureKind.TRANSIENT;
                if(SyncRetryPolicy.shouldRetry(kind,complaint.syncAttempts)){
                    local.markPending(complaint.id,message);retry=true;
                }else{
                    local.markFailed(complaint.id,message);permanentFailure=true;
                }
            }
        }
        if(retry)return Result.retry();
        if(permanentFailure)return Result.failure();
        if(local.hasPending(user.getUid()))return Result.retry();
        return Result.success();
    }

    private void syncOne(Complaint complaint,String uid)throws Exception{
        if(!uid.equals(complaint.userId))throw new PermanentSyncException("Complaint owner does not match the signed-in account.");
        FirebaseFirestore db=FirebaseFirestore.getInstance();
        DocumentReference doc=db.collection("Complaints").document(complaint.id);
        DocumentSnapshot remote=Tasks.await(doc.get(com.google.firebase.firestore.Source.SERVER),TASK_TIMEOUT_SECONDS,TimeUnit.SECONDS);
        if(remote.exists()){
            if(!uid.equals(remote.getString("userId")))throw new PermanentSyncException("A cloud record with this complaint ID belongs to another account.");
            String remoteImage=remote.getString("imageUrl");
            List<String> remoteImages=stringList(remote.get("imageUrls"));
            if(remoteImages.isEmpty()&&remoteImage!=null&&!remoteImage.isEmpty())remoteImages.add(remoteImage);
            if(remoteImages.isEmpty()&&!localPaths(complaint).isEmpty()){
                List<String> uploaded=uploadImages(complaint,uid);
                Map<String,Object> attachment=new HashMap<>();attachment.put("imageUrl",uploaded.isEmpty()?"":uploaded.get(0));attachment.put("imageUrls",uploaded);attachment.put("updatedAt",System.currentTimeMillis());
                Tasks.await(doc.update(attachment),TASK_TIMEOUT_SECONDS,TimeUnit.SECONDS);
                remoteImages=uploaded;remoteImage=uploaded.isEmpty()?"":uploaded.get(0);
            }
            if(remoteImages.isEmpty()&&remoteImage!=null&&!remoteImage.isEmpty())remoteImages.add(remoteImage);
            local.markSynced(complaint.id,remoteImages);
            return;
        }

        if(!ComplaintWorkflow.SUBMITTED.equals(complaint.status))
            throw new PermanentSyncException("Only a newly submitted report can be created in the cloud.");
        List<String> imageUrls=complaint.imageUrls.isEmpty()?new java.util.ArrayList<>():new java.util.ArrayList<>(complaint.imageUrls);
        if(!localPaths(complaint).isEmpty())imageUrls=uploadImages(complaint,uid);
        String imageUrl=imageUrls.isEmpty()?complaint.imageUrl:imageUrls.get(0);
        Map<String,Object> data=new HashMap<>(complaint.toMap());data.put("imageUrl",imageUrl==null?"":imageUrl);data.put("imageUrls",imageUrls);
        WriteBatch batch=db.batch();batch.set(doc,data);
        DocumentReference history=db.collection("ComplaintStatusHistory").document("submitted_"+complaint.id);
        batch.set(history,ComplaintRepository.history(complaint.id,"",ComplaintWorkflow.SUBMITTED,uid,"Report created"));
        Tasks.await(batch.commit(),TASK_TIMEOUT_SECONDS,TimeUnit.SECONDS);
        local.markSynced(complaint.id,imageUrls);
    }

    private List<String> uploadImages(Complaint complaint,String uid)throws Exception{
        List<String> paths=localPaths(complaint),urls=new java.util.ArrayList<>();
        for(int i=0;i<paths.size();i++){
            String mime=i<complaint.localImageMimeTypes.size()?complaint.localImageMimeTypes.get(i):complaint.localImageMimeType;
            urls.add(uploadImage(complaint,uid,paths.get(i),mime,i));
        }
        return urls;
    }
    private List<String> localPaths(Complaint complaint){List<String> paths=new java.util.ArrayList<>(complaint.localImagePaths);if(paths.isEmpty()&&complaint.localImagePath!=null&&!complaint.localImagePath.isEmpty())paths.add(complaint.localImagePath);return paths;}
    private String uploadImage(Complaint complaint,String uid,String path,String mime,int index)throws Exception{
        File file=new File(path);
        if(!file.isFile()||file.length()==0)throw new PermanentSyncException("The saved complaint image is missing or empty.");
        if(file.length()>=8L*1024L*1024L)throw new PermanentSyncException("The saved image exceeds the 8 MiB upload limit.");
        String extension=extension(file.getName());
        StorageReference ref=com.google.firebase.storage.FirebaseStorage.getInstance()
                .getReference("complaint-images/"+uid+"/"+complaint.id+"/photo_"+index+extension);
        try{
            Tasks.await(ref.getMetadata(),TASK_TIMEOUT_SECONDS,TimeUnit.SECONDS);
            return Tasks.await(ref.getDownloadUrl(),TASK_TIMEOUT_SECONDS,TimeUnit.SECONDS).toString();
        }catch(Exception error){
            Throwable cause=rootCause(error);
            if(!(cause instanceof StorageException)||((StorageException)cause).getErrorCode()!=StorageException.ERROR_OBJECT_NOT_FOUND)throw error;
        }
        StorageMetadata metadata=new StorageMetadata.Builder().setContentType(mime==null||mime.isEmpty()?"image/jpeg":mime).build();
        Tasks.await(ref.putFile(Uri.fromFile(file),metadata),TASK_TIMEOUT_SECONDS,TimeUnit.SECONDS);
        return Tasks.await(ref.getDownloadUrl(),TASK_TIMEOUT_SECONDS,TimeUnit.SECONDS).toString();
    }
    private List<String> stringList(Object value){List<String> out=new java.util.ArrayList<>();if(value instanceof List)for(Object item:(List<?>)value)if(item instanceof String&&!((String)item).isEmpty())out.add((String)item);return out;}

    private String extension(String fileName){
        int dot=fileName.lastIndexOf('.');String ext=dot<0?".jpg":fileName.substring(dot).toLowerCase(java.util.Locale.ROOT);
        if(".png".equals(ext)||".webp".equals(ext))return ext;
        return ".jpg";
    }
    private boolean isPermanent(Throwable error){
        if(error instanceof PermanentSyncException)return true;
        if(error instanceof FirebaseFirestoreException){
            FirebaseFirestoreException.Code code=((FirebaseFirestoreException)error).getCode();
            return code==FirebaseFirestoreException.Code.PERMISSION_DENIED
                    ||code==FirebaseFirestoreException.Code.UNAUTHENTICATED
                    ||code==FirebaseFirestoreException.Code.INVALID_ARGUMENT
                    ||code==FirebaseFirestoreException.Code.FAILED_PRECONDITION
                    ||code==FirebaseFirestoreException.Code.NOT_FOUND;
        }
        if(error instanceof StorageException){
            int code=((StorageException)error).getErrorCode();
            return code==StorageException.ERROR_NOT_AUTHORIZED
                    ||code==StorageException.ERROR_INVALID_CHECKSUM;
        }
        return false;
    }
    private Throwable rootCause(Throwable error){
        Throwable current=error;
        while((current instanceof ExecutionException||current instanceof java.util.concurrent.CompletionException)&&current.getCause()!=null)current=current.getCause();
        if(current instanceof InterruptedException)Thread.currentThread().interrupt();
        return current;
    }
    private String safeMessage(Throwable error){String message=error.getLocalizedMessage();return message==null?error.getClass().getSimpleName():message;}
    private static final class PermanentSyncException extends Exception{PermanentSyncException(String message){super(message);}}
}
