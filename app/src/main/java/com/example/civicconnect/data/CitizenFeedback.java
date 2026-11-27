package com.example.civicconnect.data;

import com.google.firebase.firestore.DocumentSnapshot;
import java.util.HashMap;
import java.util.Map;

/** Citizen feedback for one resolved complaint. Document ID is the complaint ID (one submission max). */
public final class CitizenFeedback {
    public final String complaintId, citizenUid, comment, satisfaction, department, category, complaintTitle;
    public final int rating;
    public final long submittedAt;

    public CitizenFeedback(String complaintId,String citizenUid,int rating,String comment,String satisfaction,
                           long submittedAt,String department,String category,String complaintTitle) {
        this.complaintId=clean(complaintId);this.citizenUid=clean(citizenUid);this.rating=rating;
        this.comment=clean(comment);this.satisfaction=clean(satisfaction);this.submittedAt=submittedAt;
        this.department=clean(department);this.category=clean(category);this.complaintTitle=clean(complaintTitle);
    }

    public Map<String,Object> toMap() {
        Map<String,Object> data=new HashMap<>();
        data.put("complaintId",complaintId);data.put("citizenUid",citizenUid);data.put("rating",rating);
        data.put("comment",comment);data.put("satisfaction",satisfaction);data.put("submittedAt",submittedAt);
        data.put("assignedDepartment",department);data.put("category",category);data.put("complaintTitle",complaintTitle);
        return data;
    }

    public static CitizenFeedback from(DocumentSnapshot snapshot) {
        if(snapshot==null||!snapshot.exists())return null;
        Long stars=snapshot.getLong("rating"),time=snapshot.getLong("submittedAt");
        return new CitizenFeedback(text(snapshot,"complaintId"),text(snapshot,"citizenUid"),stars==null?0:stars.intValue(),
                text(snapshot,"comment"),text(snapshot,"satisfaction"),time==null?0:time,
                text(snapshot,"assignedDepartment"),text(snapshot,"category"),text(snapshot,"complaintTitle"));
    }

    private static String text(DocumentSnapshot s,String key){String value=s.getString(key);return value==null?"":value;}
    private static String clean(String value){return value==null?"":value.trim();}
}
