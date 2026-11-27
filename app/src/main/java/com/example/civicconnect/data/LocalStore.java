package com.example.civicconnect.data;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import java.util.ArrayList;
import java.util.List;

/** Durable complaint records and sync outbox. All outbox transitions are transactional. */
public class LocalStore extends SQLiteOpenHelper {
    private static final String DB_NAME="civicconnect.db";
    private static final int DB_VERSION=9;
    public LocalStore(Context context){super(context,DB_NAME,null,DB_VERSION);}

    @Override public void onCreate(SQLiteDatabase db){
        db.execSQL("CREATE TABLE complaints(id TEXT PRIMARY KEY,userId TEXT,title TEXT,description TEXT,category TEXT,imageUrl TEXT,imageUrls TEXT NOT NULL DEFAULT '',latitude REAL,longitude REAL,address TEXT,wardId TEXT NOT NULL DEFAULT '',wardName TEXT NOT NULL DEFAULT '',severity TEXT,priority TEXT NOT NULL DEFAULT '',priorityReason TEXT NOT NULL DEFAULT '',prioritySource TEXT NOT NULL DEFAULT '',priorityUpdatedBy TEXT NOT NULL DEFAULT '',priorityUpdatedAt INTEGER NOT NULL DEFAULT 0,department TEXT,assignedOfficerUid TEXT,assignedAdminUid TEXT NOT NULL DEFAULT '',departmentAssignedAt INTEGER NOT NULL DEFAULT 0,status TEXT,createdAt INTEGER,updatedAt INTEGER,localImagePath TEXT NOT NULL DEFAULT '',localImageMimeType TEXT NOT NULL DEFAULT '',localImagePaths TEXT NOT NULL DEFAULT '',localImageMimeTypes TEXT NOT NULL DEFAULT '',syncState TEXT NOT NULL DEFAULT 'PENDING',syncError TEXT NOT NULL DEFAULT '',rejectionReason TEXT NOT NULL DEFAULT '',resolutionRemarks TEXT NOT NULL DEFAULT '')");
        createOutbox(db);
    }

    @Override public void onUpgrade(SQLiteDatabase db,int oldVersion,int newVersion){
        if(oldVersion<2)db.execSQL("ALTER TABLE complaints ADD COLUMN assignedOfficerUid TEXT NOT NULL DEFAULT ''");
        if(oldVersion<3){
            db.execSQL("ALTER TABLE complaints ADD COLUMN localImagePath TEXT NOT NULL DEFAULT ''");
            db.execSQL("ALTER TABLE complaints ADD COLUMN syncState TEXT NOT NULL DEFAULT 'PENDING'");
            db.execSQL("ALTER TABLE complaints ADD COLUMN syncError TEXT NOT NULL DEFAULT ''");
            createOutbox(db);
            db.execSQL("INSERT INTO complaint_outbox(complaintId,state,attempts,lastError,updatedAt) SELECT id,'PENDING',0,'Migrated for background sync',updatedAt FROM complaints WHERE userId!='local-citizen'");
            db.execSQL("UPDATE complaints SET syncState='FAILED',syncError='Local-only report requires a Firebase account to sync' WHERE userId='local-citizen'");
        }
        if(oldVersion<4)db.execSQL("ALTER TABLE complaints ADD COLUMN localImageMimeType TEXT NOT NULL DEFAULT ''");
        if(oldVersion<5){db.execSQL("ALTER TABLE complaints ADD COLUMN rejectionReason TEXT NOT NULL DEFAULT ''");db.execSQL("ALTER TABLE complaints ADD COLUMN resolutionRemarks TEXT NOT NULL DEFAULT ''");}
        if(oldVersion<6){db.execSQL("ALTER TABLE complaints ADD COLUMN wardId TEXT NOT NULL DEFAULT ''");db.execSQL("ALTER TABLE complaints ADD COLUMN wardName TEXT NOT NULL DEFAULT ''");}
        if(oldVersion<7){db.execSQL("ALTER TABLE complaints ADD COLUMN imageUrls TEXT NOT NULL DEFAULT ''");db.execSQL("ALTER TABLE complaints ADD COLUMN localImagePaths TEXT NOT NULL DEFAULT ''");db.execSQL("ALTER TABLE complaints ADD COLUMN localImageMimeTypes TEXT NOT NULL DEFAULT ''");db.execSQL("UPDATE complaints SET localImagePaths=localImagePath,localImageMimeTypes=localImageMimeType,imageUrls=CASE WHEN imageUrl IS NULL THEN '' ELSE imageUrl END");}
        if(oldVersion<8){db.execSQL("ALTER TABLE complaints ADD COLUMN assignedAdminUid TEXT NOT NULL DEFAULT ''");db.execSQL("ALTER TABLE complaints ADD COLUMN departmentAssignedAt INTEGER NOT NULL DEFAULT 0");}
        if(oldVersion<9){db.execSQL("ALTER TABLE complaints ADD COLUMN priority TEXT NOT NULL DEFAULT ''");db.execSQL("ALTER TABLE complaints ADD COLUMN priorityReason TEXT NOT NULL DEFAULT ''");db.execSQL("ALTER TABLE complaints ADD COLUMN prioritySource TEXT NOT NULL DEFAULT ''");db.execSQL("ALTER TABLE complaints ADD COLUMN priorityUpdatedBy TEXT NOT NULL DEFAULT ''");db.execSQL("ALTER TABLE complaints ADD COLUMN priorityUpdatedAt INTEGER NOT NULL DEFAULT 0");}
    }

    private void createOutbox(SQLiteDatabase db){
        db.execSQL("CREATE TABLE IF NOT EXISTS complaint_outbox(complaintId TEXT PRIMARY KEY,state TEXT NOT NULL,attempts INTEGER NOT NULL DEFAULT 0,lastError TEXT NOT NULL DEFAULT '',updatedAt INTEGER NOT NULL)");
        db.execSQL("CREATE INDEX IF NOT EXISTS index_outbox_state_updated ON complaint_outbox(state,updatedAt)");
    }

    /** Persist the report and enqueue it atomically before any network operation. */
    public synchronized String enqueue(Complaint complaint){
        SQLiteDatabase db=getWritableDatabase();db.beginTransaction();
        try{
            String previous=outboxState(db,complaint.id);
            if(SyncState.SYNCED.equals(previous)){complaint.syncState=SyncState.SYNCED;saveRecord(db,complaint);db.setTransactionSuccessful();return SyncState.SYNCED;}
            complaint.syncState=SyncState.PENDING;complaint.syncError="";saveRecord(db,complaint);
            ContentValues row=new ContentValues();row.put("complaintId",complaint.id);row.put("state",SyncState.PENDING);row.put("attempts",0);row.put("lastError","");row.put("updatedAt",System.currentTimeMillis());
            db.insertWithOnConflict("complaint_outbox",null,row,SQLiteDatabase.CONFLICT_REPLACE);
            db.setTransactionSuccessful();return SyncState.PENDING;
        }finally{db.endTransaction();}
    }

    /** Save a local-only or otherwise unsendable report without placing it in the cloud queue. */
    public synchronized void saveLocal(Complaint complaint,String error){
        complaint.syncState=SyncState.FAILED;complaint.syncError=error==null?"":error;
        SQLiteDatabase db=getWritableDatabase();ContentValues v=values(complaint);db.insertWithOnConflict("complaints",null,v,SQLiteDatabase.CONFLICT_REPLACE);
    }

    public synchronized void saveSynced(Complaint complaint){
        complaint.syncState=SyncState.SYNCED;complaint.syncError="";
        SQLiteDatabase db=getWritableDatabase();db.beginTransaction();
        try{try(Cursor old=db.query("complaints",new String[]{"localImagePath","localImageMimeType","localImagePaths","localImageMimeTypes","wardId","wardName"},"id=?",new String[]{complaint.id},null,null,null)){if(old.moveToFirst()){if(complaint.localImagePath.isEmpty())complaint.localImagePath=old.getString(0);if(complaint.localImageMimeType.isEmpty())complaint.localImageMimeType=old.getString(1);if(complaint.localImagePaths.isEmpty())complaint.localImagePaths.addAll(unpack(old.getString(2)));if(complaint.localImageMimeTypes.isEmpty())complaint.localImageMimeTypes.addAll(unpack(old.getString(3)));if(complaint.wardId.isEmpty())complaint.wardId=old.getString(4);if(complaint.wardName.isEmpty())complaint.wardName=old.getString(5);}}saveRecord(db,complaint);ContentValues v=new ContentValues();v.put("state",SyncState.SYNCED);v.put("lastError","");v.put("updatedAt",System.currentTimeMillis());db.update("complaint_outbox",v,"complaintId=?",new String[]{complaint.id});db.setTransactionSuccessful();}
        finally{db.endTransaction();}
    }

    public synchronized List<Complaint> all(String uid){
        List<Complaint> out=new ArrayList<>();
        String sql="SELECT c.*,o.state AS outboxState FROM complaints c LEFT JOIN complaint_outbox o ON c.id=o.complaintId WHERE c.userId=? ORDER BY c.createdAt DESC";
        try(Cursor c=getReadableDatabase().rawQuery(sql,new String[]{uid})){
            while(c.moveToNext())out.add(read(c));
        }
        return out;
    }

    /** Reads one persisted complaint by its stable primary key. */
    public synchronized Complaint getById(String complaintId){
        try(Cursor c=getReadableDatabase().query("complaints",null,"id=?",new String[]{complaintId},null,null,null)){
            return c.moveToFirst()?read(c):null;
        }
    }

    /** Owner-scoped complaint lookup used by the citizen details flow. */
    public synchronized Complaint getById(String complaintId,String ownerUid){
        try(Cursor c=getReadableDatabase().query("complaints",null,"id=? AND userId=?",new String[]{complaintId,ownerUid},null,null,null)){
            return c.moveToFirst()?read(c):null;
        }
    }

    public synchronized List<Complaint> pendingForUser(String uid){
        List<Complaint> out=new ArrayList<>();
        String sql="SELECT c.* FROM complaints c JOIN complaint_outbox o ON c.id=o.complaintId WHERE c.userId=? AND o.state=? ORDER BY o.updatedAt ASC";
        try(Cursor c=getReadableDatabase().rawQuery(sql,new String[]{uid,SyncState.PENDING})) {while(c.moveToNext())out.add(read(c));}
        return out;
    }

    /** Atomically claims a pending report so another Worker cannot upload it concurrently. */
    public synchronized Complaint claim(String id,String uid){
        SQLiteDatabase db=getWritableDatabase();db.beginTransaction();
        try{
            db.execSQL("UPDATE complaint_outbox SET attempts=attempts+1,state=?,updatedAt=? WHERE complaintId=? AND state=? AND complaintId IN (SELECT id FROM complaints WHERE userId=?)",new Object[]{SyncState.UPLOADING,System.currentTimeMillis(),id,SyncState.PENDING,uid});
            int changed=android.database.DatabaseUtils.longForQuery(db,"SELECT changes()",null)>0?1:0;
            if(changed!=1){db.setTransactionSuccessful();return null;}
            ContentValues complaint=new ContentValues();complaint.put("syncState",SyncState.UPLOADING);complaint.put("syncError","");db.update("complaints",complaint,"id=?",new String[]{id});
            try(Cursor c=db.query("complaints",null,"id=? AND userId=?",new String[]{id,uid},null,null,null)){if(!c.moveToFirst())return null;Complaint result=read(c);try(Cursor o=db.query("complaint_outbox",new String[]{"attempts"},"complaintId=?",new String[]{id},null,null,null)){if(o.moveToFirst())result.syncAttempts=o.getInt(0);}db.setTransactionSuccessful();return result;}
        }finally{db.endTransaction();}
    }

    public synchronized void resetInterruptedUploads(){
        SQLiteDatabase db=getWritableDatabase();db.beginTransaction();
        try{ContentValues v=new ContentValues();v.put("state",SyncState.PENDING);v.put("updatedAt",System.currentTimeMillis());db.update("complaint_outbox",v,"state=?",new String[]{SyncState.UPLOADING});ContentValues c=new ContentValues();c.put("syncState",SyncState.PENDING);db.update("complaints",c,"syncState=?",new String[]{SyncState.UPLOADING});db.setTransactionSuccessful();}
        finally{db.endTransaction();}
    }

    public synchronized void markSynced(String id,String imageUrl){
        List<String> urls=new ArrayList<>();if(imageUrl!=null&&!imageUrl.isEmpty())urls.add(imageUrl);markSynced(id,urls);
    }
    public synchronized void markSynced(String id,List<String> imageUrls){
        SQLiteDatabase db=getWritableDatabase();db.beginTransaction();
        try{ContentValues c=new ContentValues();c.put("syncState",SyncState.SYNCED);c.put("syncError","");List<String> urls=imageUrls==null?new ArrayList<>():imageUrls;c.put("imageUrls",pack(urls));c.put("imageUrl",urls.isEmpty()?"":urls.get(0));db.update("complaints",c,"id=?",new String[]{id});ContentValues o=new ContentValues();o.put("state",SyncState.SYNCED);o.put("lastError","");o.put("updatedAt",System.currentTimeMillis());db.update("complaint_outbox",o,"complaintId=?",new String[]{id});db.setTransactionSuccessful();}
        finally{db.endTransaction();}
    }

    public synchronized void markPending(String id,String error){setSyncState(id,SyncState.PENDING,error);}
    public synchronized void markFailed(String id,String error){setSyncState(id,SyncState.FAILED,error);}
    private void setSyncState(String id,String state,String error){
        SQLiteDatabase db=getWritableDatabase();db.beginTransaction();
        try{String from=outboxState(db,id);if(!SyncState.canTransition(from,state)){db.setTransactionSuccessful();return;}ContentValues c=new ContentValues();c.put("syncState",state);c.put("syncError",error==null?"":error);db.update("complaints",c,"id=?",new String[]{id});ContentValues o=new ContentValues();o.put("state",state);o.put("lastError",error==null?"":error);o.put("updatedAt",System.currentTimeMillis());db.update("complaint_outbox",o,"complaintId=?",new String[]{id});db.setTransactionSuccessful();}
        finally{db.endTransaction();}
    }

    /** Requeues an owner-scoped PENDING or FAILED report without deleting its local record or photos. */
    public synchronized boolean retryPending(String id,String uid){
        SQLiteDatabase db=getWritableDatabase();db.beginTransaction();
        try{ContentValues o=new ContentValues();o.put("state",SyncState.PENDING);o.put("attempts",0);o.put("lastError","");o.put("updatedAt",System.currentTimeMillis());int n=db.update("complaint_outbox",o,"complaintId=? AND state IN (?,?) AND complaintId IN (SELECT id FROM complaints WHERE userId=?)",new String[]{id,SyncState.PENDING,SyncState.FAILED,uid});if(n==1){ContentValues c=new ContentValues();c.put("syncState",SyncState.PENDING);c.put("syncError","");db.update("complaints",c,"id=? AND userId=?",new String[]{id,uid});}db.setTransactionSuccessful();return n==1;}
        finally{db.endTransaction();}
    }

    /** Compatibility wrapper for callers and tests written before pending retries were supported. */
    public synchronized boolean retryFailed(String id,String uid){return retryPending(id,uid);}

    public synchronized boolean hasPending(String uid){
        try(Cursor c=getReadableDatabase().rawQuery("SELECT 1 FROM complaints c JOIN complaint_outbox o ON c.id=o.complaintId WHERE c.userId=? AND o.state=? LIMIT 1",new String[]{uid,SyncState.PENDING})){return c.moveToFirst();}
    }

    public synchronized void delete(String id){SQLiteDatabase db=getWritableDatabase();db.beginTransaction();try{db.delete("complaint_outbox","complaintId=?",new String[]{id});db.delete("complaints","id=?",new String[]{id});db.setTransactionSuccessful();}finally{db.endTransaction();}}

    private String outboxState(SQLiteDatabase db,String id){try(Cursor c=db.query("complaint_outbox",new String[]{"state"},"complaintId=?",new String[]{id},null,null,null)){return c.moveToFirst()?c.getString(0):null;}}
    private void saveRecord(SQLiteDatabase db,Complaint complaint){db.insertWithOnConflict("complaints",null,values(complaint),SQLiteDatabase.CONFLICT_REPLACE);}
    private ContentValues values(Complaint c){ContentValues v=new ContentValues();v.put("id",c.id);v.put("userId",c.userId);v.put("title",c.title);v.put("description",c.description);v.put("category",c.category);v.put("imageUrl",c.imageUrl);v.put("imageUrls",pack(c.imageUrls));v.put("latitude",c.latitude);v.put("longitude",c.longitude);v.put("address",c.address);v.put("wardId",c.wardId);v.put("wardName",c.wardName);v.put("severity",c.severity);v.put("priority",c.priority);v.put("priorityReason",c.priorityReason);v.put("prioritySource",c.prioritySource);v.put("priorityUpdatedBy",c.priorityUpdatedBy);v.put("priorityUpdatedAt",c.priorityUpdatedAt);v.put("department",c.department);v.put("assignedOfficerUid",c.assignedOfficerUid);v.put("assignedAdminUid",c.assignedAdminUid);v.put("departmentAssignedAt",c.departmentAssignedAt);v.put("status",c.status);v.put("createdAt",c.createdAt);v.put("updatedAt",c.updatedAt);v.put("localImagePath",c.localImagePath);v.put("localImageMimeType",c.localImageMimeType);v.put("localImagePaths",pack(c.localImagePaths));v.put("localImageMimeTypes",pack(c.localImageMimeTypes));v.put("syncState",c.syncState);v.put("syncError",c.syncError);v.put("rejectionReason",c.rejectionReason);v.put("resolutionRemarks",c.resolutionRemarks);return v;}
    private Complaint read(Cursor c){Complaint x=new Complaint();x.id=string(c,"id");x.userId=string(c,"userId");x.title=string(c,"title");x.description=string(c,"description");x.category=string(c,"category");x.imageUrl=string(c,"imageUrl");x.imageUrls.addAll(unpack(string(c,"imageUrls")));if(x.imageUrls.isEmpty()&&!x.imageUrl.isEmpty())x.imageUrls.add(x.imageUrl);x.latitude=c.getDouble(c.getColumnIndexOrThrow("latitude"));x.longitude=c.getDouble(c.getColumnIndexOrThrow("longitude"));x.address=string(c,"address");x.wardId=string(c,"wardId");x.wardName=string(c,"wardName");x.severity=string(c,"severity");x.priority=string(c,"priority");x.priorityReason=string(c,"priorityReason");x.prioritySource=string(c,"prioritySource");x.priorityUpdatedBy=string(c,"priorityUpdatedBy");x.priorityUpdatedAt=c.getLong(c.getColumnIndexOrThrow("priorityUpdatedAt"));x.department=string(c,"department");x.assignedOfficerUid=string(c,"assignedOfficerUid");x.assignedAdminUid=string(c,"assignedAdminUid");x.departmentAssignedAt=c.getLong(c.getColumnIndexOrThrow("departmentAssignedAt"));x.status=string(c,"status");x.rejectionReason=string(c,"rejectionReason");x.resolutionRemarks=string(c,"resolutionRemarks");x.createdAt=c.getLong(c.getColumnIndexOrThrow("createdAt"));x.updatedAt=c.getLong(c.getColumnIndexOrThrow("updatedAt"));x.localImagePath=string(c,"localImagePath");x.localImageMimeType=string(c,"localImageMimeType");x.localImagePaths.addAll(unpack(string(c,"localImagePaths")));x.localImageMimeTypes.addAll(unpack(string(c,"localImageMimeTypes")));if(x.localImagePaths.isEmpty()&&!x.localImagePath.isEmpty())x.localImagePaths.add(x.localImagePath);if(x.localImageMimeTypes.isEmpty()&&!x.localImageMimeTypes.isEmpty())x.localImageMimeTypes.add(x.localImageMimeType);x.syncState=string(c,"syncState");x.syncError=string(c,"syncError");int outboxIndex=c.getColumnIndex("outboxState");x.syncRetryable=outboxIndex>=0&&SyncState.FAILED.equals(c.getString(outboxIndex));return x;}
    private String string(Cursor cursor,String column){int index=cursor.getColumnIndex(column);if(index<0)return "";String value=cursor.getString(index);return value==null?"":value;}
    private String pack(List<String> values){StringBuilder packed=new StringBuilder();for(String value:values){if(packed.length()>0)packed.append('\u001f');packed.append(value==null?"":value);}return packed.toString();}
    private List<String> unpack(String packed){List<String> values=new ArrayList<>();if(packed!=null&&!packed.isEmpty())for(String value:packed.split("\u001f"))if(!value.isEmpty())values.add(value);return values;}
}
