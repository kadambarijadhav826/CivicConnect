package com.example.civicconnect.data;

import java.util.HashMap;
import java.util.Map;

/** Firestore schema adapter for PreventiveMaintenanceTasks; all dates are epoch milliseconds. */
public final class MaintenanceTask {
    public static final String PLANNED="Planned", IN_PROGRESS="In Progress", COMPLETED="Completed";
    public String id="", title="", description="", area="", category="Other", department="", status=PLANNED;
    public String beforePhotoPath="", afterPhotoPath="", createdBy="", hotspotId="";
    public boolean published;
    public double latitude, longitude;
    public long scheduledDate, expectedCompletionDate, createdAt, updatedAt;
    public boolean isValid() { return title.trim().length()>=4 && title.trim().length()<=90 && description.trim().length()>=10 && description.trim().length()<=1000 && area.trim().length()>=2 && area.trim().length()<=120 && isCategory(category) && isDepartment(department) && scheduledDate>0 && expectedCompletionDate>=scheduledDate && isStatus(status); }
    public static boolean isStatus(String value) { return PLANNED.equals(value)||IN_PROGRESS.equals(value)||COMPLETED.equals(value); }
    public static String nextStatus(String value){if(PLANNED.equals(value))return IN_PROGRESS;if(IN_PROGRESS.equals(value))return COMPLETED;return "";}
    public static boolean isCategory(String value){return "Roads".equals(value)||"Garbage".equals(value)||"Water".equals(value)||"Streetlight".equals(value)||"Drainage".equals(value)||"Other".equals(value);}
    public static boolean isDepartment(String value){return "Roads Department".equals(value)||"Sanitation Department".equals(value)||"Water Supply Department".equals(value)||"Electricity Department".equals(value)||"Drainage Department".equals(value)||"Municipal Services".equals(value);}
    public Map<String,Object> toMap() { Map<String,Object> m=new HashMap<>();m.put("taskId",id);m.put("title",title.trim());m.put("description",description.trim());m.put("details",description.trim());m.put("areaLabel",area.trim());m.put("category",category);m.put("department",department);m.put("scheduledDate",scheduledDate);m.put("expectedCompletionDate",expectedCompletionDate);m.put("status",status);m.put("isPublished",published);m.put("beforePhotoPath",beforePhotoPath);m.put("afterPhotoPath",afterPhotoPath);m.put("createdBy",createdBy);m.put("createdAt",createdAt);m.put("updatedAt",updatedAt);m.put("latitude",latitude);m.put("longitude",longitude);m.put("hotspotId",hotspotId);return m; }
    public static MaintenanceTask from(String id,Map<String,Object> m) { MaintenanceTask t=new MaintenanceTask();t.id=id;t.title=s(m,"title");t.description=s(m,"description");if(t.description.isEmpty())t.description=s(m,"details");t.area=s(m,"areaLabel");t.category=s(m,"category");t.department=s(m,"department");t.status=s(m,"status");if("Scheduled".equals(t.status))t.status=PLANNED;t.published=Boolean.TRUE.equals(m.get("isPublished"));t.beforePhotoPath=s(m,"beforePhotoPath");t.afterPhotoPath=s(m,"afterPhotoPath");t.createdBy=s(m,"createdBy");t.hotspotId=s(m,"hotspotId");t.latitude=n(m,"latitude");t.longitude=n(m,"longitude");t.scheduledDate=l(m,"scheduledDate");t.expectedCompletionDate=l(m,"expectedCompletionDate");t.createdAt=l(m,"createdAt");t.updatedAt=l(m,"updatedAt");return t; }
    private static String s(Map<String,Object> m,String k){Object x=m.get(k);return x==null?"":String.valueOf(x);}private static long l(Map<String,Object> m,String k){Object x=m.get(k);return x instanceof Number?((Number)x).longValue():0;}private static double n(Map<String,Object> m,String k){Object x=m.get(k);return x instanceof Number?((Number)x).doubleValue():0;}
}
