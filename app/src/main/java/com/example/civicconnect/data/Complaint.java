package com.example.civicconnect.data;

import java.util.HashMap;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public class Complaint {
    public String id="", userId="", title="", description="", category="Other", imageUrl="", address="", wardId="", wardName="", severity="MEDIUM", priority="", priorityReason="", prioritySource="", priorityUpdatedBy="", department="", assignedOfficerUid="", assignedAdminUid="", status="Submitted", rejectionReason="", resolutionRemarks="", escalationStatus="", localImagePath="", localImageMimeType="", syncState=SyncState.PENDING, syncError="";
    public final List<String> imageUrls=new ArrayList<>(),localImagePaths=new ArrayList<>(),localImageMimeTypes=new ArrayList<>();
    public int syncAttempts;
    public boolean syncRetryable;
    public double latitude, longitude;
    public long createdAt=System.currentTimeMillis(), updatedAt=createdAt, departmentAssignedAt, priorityUpdatedAt;
    public long resolutionDeadlineAt, lastEscalationAt, escalationUpdatedAt;
    public int escalationLevel;
    public Complaint() { }
    public Map<String,Object> toMap() { Map<String,Object> m=new HashMap<>(); m.put("complaintId",id);m.put("userId",userId);m.put("title",title);m.put("description",description);m.put("category",category);m.put("imageUrl",imageUrl);m.put("imageUrls",new ArrayList<>(imageUrls));m.put("latitude",latitude);m.put("longitude",longitude);m.put("address",address);m.put("wardId",wardId);m.put("wardName",wardName);m.put("severity",severity);m.put("priority",priority);m.put("priorityReason",priorityReason);m.put("prioritySource",prioritySource);m.put("priorityUpdatedBy",priorityUpdatedBy);m.put("priorityUpdatedAt",priorityUpdatedAt);m.put("assignedDepartment",department);m.put("assignedOfficerUid",assignedOfficerUid);m.put("currentStatus",status);m.put("rejectionReason",rejectionReason);m.put("resolutionRemarks",resolutionRemarks);m.put("createdAt",createdAt);m.put("updatedAt",updatedAt);return m; }
    public static Complaint fromMap(Map<String,Object> m) { Complaint c=new Complaint();c.id=s(m,"complaintId");c.userId=s(m,"userId");c.title=s(m,"title");c.description=s(m,"description");c.category=s(m,"category");c.imageUrl=s(m,"imageUrl");Object urls=m.get("imageUrls");if(urls instanceof List)for(Object url:(List<?>)urls)if(url instanceof String&&!((String)url).isEmpty())c.imageUrls.add((String)url);if(c.imageUrls.isEmpty()&&!c.imageUrl.isEmpty())c.imageUrls.add(c.imageUrl);c.address=s(m,"address");c.wardId=s(m,"wardId");c.wardName=s(m,"wardName");c.severity=s(m,"severity");c.priority=s(m,"priority");c.priorityReason=s(m,"priorityReason");c.prioritySource=s(m,"prioritySource");c.priorityUpdatedBy=s(m,"priorityUpdatedBy");c.priorityUpdatedAt=l(m,"priorityUpdatedAt");c.department=s(m,"assignedDepartment");c.assignedOfficerUid=s(m,"assignedOfficerUid");c.assignedAdminUid=s(m,"assignedAdminUid");c.departmentAssignedAt=l(m,"departmentAssignedAt");c.status=s(m,"currentStatus");c.rejectionReason=s(m,"rejectionReason");c.resolutionRemarks=s(m,"resolutionRemarks");c.resolutionDeadlineAt=l(m,"resolutionDeadlineAt");c.escalationLevel=(int)l(m,"escalationLevel");c.escalationStatus=s(m,"escalationStatus");c.lastEscalationAt=l(m,"lastEscalationAt");c.escalationUpdatedAt=l(m,"escalationUpdatedAt");c.latitude=n(m,"latitude");c.longitude=n(m,"longitude");c.createdAt=l(m,"createdAt");c.updatedAt=l(m,"updatedAt");c.syncState=SyncState.SYNCED;c.syncError="";return c; }
    private static String s(Map<String,Object> m,String k){Object v=m.get(k);return v==null?"":String.valueOf(v);} private static double n(Map<String,Object> m,String k){Object v=m.get(k);return v instanceof Number?((Number)v).doubleValue():0;} private static long l(Map<String,Object> m,String k){Object v=m.get(k);if(v instanceof Number)return ((Number)v).longValue();if(v instanceof com.google.firebase.Timestamp)return ((com.google.firebase.Timestamp)v).toDate().getTime();return 0;}
}
