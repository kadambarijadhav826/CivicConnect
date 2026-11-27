package com.example.civicconnect.data;

import android.content.Context;
import android.database.sqlite.SQLiteDatabase;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import java.io.File;
import java.util.List;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=35)
public class LocalStoreOutboxTest {
    private Context context;
    @Before public void setUp(){context=RuntimeEnvironment.getApplication();context.deleteDatabase("civicconnect.db");}
    @After public void tearDown(){if(context!=null)context.deleteDatabase("civicconnect.db");}

    @Test public void pendingReportAndImagePathSurviveStoreReopenAndInterruptedUploadRecovery(){
        Complaint report=report();report.localImagePath=new File(context.getFilesDir(),"report.jpg").getAbsolutePath();report.localImageMimeType="image/jpeg";
        LocalStore first=new LocalStore(context);assertEquals(SyncState.PENDING,first.enqueue(report));
        Complaint claimed=first.claim(report.id,report.userId);assertNotNull(claimed);assertEquals(SyncState.UPLOADING,claimed.syncState);assertEquals(1,claimed.syncAttempts);first.close();
        LocalStore reopened=new LocalStore(context);reopened.resetInterruptedUploads();
        List<Complaint> pending=reopened.pendingForUser(report.userId);
        assertEquals(1,pending.size());assertEquals(report.localImagePath,pending.get(0).localImagePath);assertEquals(SyncState.PENDING,pending.get(0).syncState);
        reopened.close();
    }

    @Test public void confirmedSyncRetainsLocalComplaintAndFailedItemsCanBeRetried(){
        Complaint report=report();report.localImagePath=new File(context.getFilesDir(),"private.jpg").getAbsolutePath();
        LocalStore store=new LocalStore(context);store.enqueue(report);store.markFailed(report.id,"temporary upload error");
        Complaint failed=store.all(report.userId).get(0);assertEquals(SyncState.FAILED,failed.syncState);assertTrue(failed.syncRetryable);
        assertFalse(store.retryFailed(report.id,"different-user"));assertTrue(store.retryFailed(report.id,report.userId));
        assertTrue(store.pendingForUser(report.userId).size()==1);
        Complaint uploading=store.claim(report.id,report.userId);assertNotNull(uploading);store.markSynced(report.id,"https://example.invalid/photo");
        Complaint synced=store.all(report.userId).get(0);assertEquals(SyncState.SYNCED,synced.syncState);assertEquals(report.localImagePath,synced.localImagePath);assertEquals("https://example.invalid/photo",synced.imageUrl);
        store.close();
    }

    @Test public void pendingOfflineReportCanBeRetriedWithoutLosingComplaintOrPhotos(){
        Complaint report=report();report.localImagePath=new File(context.getFilesDir(),"pending.jpg").getAbsolutePath();report.localImageMimeType="image/jpeg";
        LocalStore store=new LocalStore(context);store.enqueue(report);
        Complaint claimed=store.claim(report.id,report.userId);assertNotNull(claimed);store.markPending(report.id,"Firestore client is offline");
        Complaint pending=store.getById(report.id,report.userId);assertEquals(SyncState.PENDING,pending.syncState);assertEquals("Firestore client is offline",pending.syncError);assertEquals(report.localImagePath,pending.localImagePath);
        assertFalse(store.retryPending(report.id,"different-user"));assertTrue(store.retryPending(report.id,report.userId));
        Complaint requeued=store.getById(report.id,report.userId);assertEquals(SyncState.PENDING,requeued.syncState);assertEquals("",requeued.syncError);assertEquals(report.localImagePath,requeued.localImagePath);
        assertEquals(0,store.pendingForUser(report.userId).get(0).syncAttempts);
        store.close();
    }

    @Test public void multiplePrivatePhotosAndCloudUrlsSurviveOutboxPersistence(){
        Complaint report=report();report.localImagePaths.add(new File(context.getFilesDir(),"one.jpg").getAbsolutePath());report.localImagePaths.add(new File(context.getFilesDir(),"two.png").getAbsolutePath());report.localImageMimeTypes.add("image/jpeg");report.localImageMimeTypes.add("image/png");report.localImagePath=report.localImagePaths.get(0);report.localImageMimeType=report.localImageMimeTypes.get(0);
        LocalStore first=new LocalStore(context);first.enqueue(report);first.close();
        LocalStore reopened=new LocalStore(context);Complaint stored=reopened.getById(report.id,report.userId);assertNotNull(stored);assertEquals(2,stored.localImagePaths.size());assertEquals(report.localImagePaths,stored.localImagePaths);assertEquals(report.localImageMimeTypes,stored.localImageMimeTypes);
        List<String> urls=java.util.Arrays.asList("https://storage.invalid/one","https://storage.invalid/two");reopened.markSynced(report.id,urls);Complaint synced=reopened.getById(report.id,report.userId);assertEquals(urls,synced.imageUrls);assertEquals(urls.get(0),synced.imageUrl);assertEquals(SyncState.SYNCED,synced.syncState);reopened.close();
    }

    @Test public void departmentAssignmentMetadataSurvivesLocalPersistenceAndFirestoreParsing(){
        Complaint report=report();report.department="Water Supply";report.assignedAdminUid="trusted-admin-uid";report.departmentAssignedAt=123456789L;
        LocalStore store=new LocalStore(context);store.enqueue(report);store.saveSynced(report);
        Complaint reopened=store.getById(report.id,report.userId);
        assertEquals("Water Supply",reopened.department);assertEquals("trusted-admin-uid",reopened.assignedAdminUid);assertEquals(123456789L,reopened.departmentAssignedAt);
        java.util.Map<String,Object> map=report.toMap();map.put("assignedDepartment",report.department);map.put("assignedAdminUid",report.assignedAdminUid);map.put("departmentAssignedAt",report.departmentAssignedAt);
        Complaint parsed=Complaint.fromMap(map);
        assertEquals(report.department,parsed.department);assertEquals(report.assignedAdminUid,parsed.assignedAdminUid);assertEquals(report.departmentAssignedAt,parsed.departmentAssignedAt);
        store.close();
    }

    @Test public void priorityAssessmentAndAdminOverrideMetadataSurviveLocalPersistence(){
        Complaint report=report();report.priority="HIGH";report.priorityReason="Admin verified traffic impact";report.prioritySource="admin_override";report.priorityUpdatedBy="trusted-admin-uid";report.priorityUpdatedAt=987654321L;
        LocalStore store=new LocalStore(context);store.enqueue(report);store.saveSynced(report);
        Complaint reopened=store.getById(report.id,report.userId);
        assertEquals(report.priority,reopened.priority);assertEquals(report.priorityReason,reopened.priorityReason);
        assertEquals(report.prioritySource,reopened.prioritySource);assertEquals(report.priorityUpdatedBy,reopened.priorityUpdatedBy);assertEquals(report.priorityUpdatedAt,reopened.priorityUpdatedAt);
        Complaint parsed=Complaint.fromMap(report.toMap());assertEquals(report.priority,parsed.priority);assertEquals(report.priorityReason,parsed.priorityReason);
        store.close();
    }

    @Test public void complaintFirestoreMapCarriesAllImageUrlsAndReadsLegacySingleUrl(){
        Complaint report=report();report.imageUrls.add("https://storage.invalid/one");report.imageUrls.add("https://storage.invalid/two");
        Complaint roundTrip=Complaint.fromMap(report.toMap());assertEquals(report.imageUrls,roundTrip.imageUrls);
        java.util.Map<String,Object> legacy=new java.util.HashMap<>();legacy.put("imageUrl","https://storage.invalid/legacy");Complaint old=Complaint.fromMap(legacy);assertEquals(1,old.imageUrls.size());assertEquals("https://storage.invalid/legacy",old.imageUrls.get(0));
    }

    @Test public void complaintCanBeReadFromSqliteByItsRealIdForDetailsScreen(){
        Complaint report=report();report.address="Main Street";report.status="In Progress";report.severity="HIGH";
        LocalStore store=new LocalStore(context);store.enqueue(report);
        Complaint loaded=store.getById(report.id);
        assertNotNull(loaded);assertEquals(report.id,loaded.id);assertEquals(report.title,loaded.title);
        assertEquals(report.description,loaded.description);assertEquals(report.category,loaded.category);
        assertEquals("Main Street",loaded.address);assertEquals("In Progress",loaded.status);assertEquals("HIGH",loaded.severity);
        assertNull(store.getById("missing-id"));assertNull(store.getById(report.id,"another-citizen"));
        assertNotNull(store.getById(report.id,report.userId));store.close();
    }

    @Test public void versionTwoComplaintsMigrateIntoDurableOutboxWithoutLoss(){
        File dbFile=context.getDatabasePath("civicconnect.db");File parent=dbFile.getParentFile();if(parent!=null&&!parent.exists())assertTrue(parent.mkdirs());
        SQLiteDatabase old=SQLiteDatabase.openOrCreateDatabase(dbFile,null);
        old.execSQL("CREATE TABLE complaints(id TEXT PRIMARY KEY,userId TEXT,title TEXT,description TEXT,category TEXT,imageUrl TEXT,latitude REAL,longitude REAL,address TEXT,severity TEXT,department TEXT,assignedOfficerUid TEXT,status TEXT,createdAt INTEGER,updatedAt INTEGER)");
        old.execSQL("INSERT INTO complaints(id,userId,title,description,category,status,createdAt,updatedAt) VALUES('legacy-1','citizen-1','Old report','A preserved report','Roads','Submitted',1,1)");old.setVersion(2);old.close();
        LocalStore upgraded=new LocalStore(context);List<Complaint> reports=upgraded.all("citizen-1");
        assertEquals(1,reports.size());assertEquals("legacy-1",reports.get(0).id);assertEquals(SyncState.PENDING,reports.get(0).syncState);
        assertEquals(1,upgraded.pendingForUser("citizen-1").size());upgraded.close();
    }

    private Complaint report(){Complaint c=new Complaint();c.id="CC-test-1";c.userId="citizen-1";c.title="Road issue";c.description="A damaged section of road";c.category="Roads";return c;}
}
