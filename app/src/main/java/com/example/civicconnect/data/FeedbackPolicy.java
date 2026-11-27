package com.example.civicconnect.data;

public final class FeedbackPolicy {
    private FeedbackPolicy() { }
    public static boolean canSubmit(Complaint complaint,String signedInUid,String role) {
        return complaint!=null&&complaint.id!=null&&!complaint.id.trim().isEmpty()
                &&ComplaintWorkflow.CITIZEN.equals(role)
                &&ComplaintWorkflow.RESOLVED.equals(complaint.status)
                &&signedInUid!=null&&!signedInUid.trim().isEmpty()&&signedInUid.equals(complaint.userId);
    }
    public static boolean isValid(int rating,String comment,String satisfaction) {
        if(rating<1||rating>5||comment==null||comment.trim().length()>1000)return false;
        return satisfaction==null||satisfaction.isEmpty()||"Very satisfied".equals(satisfaction)
                ||"Satisfied".equals(satisfaction)||"Neutral".equals(satisfaction)
                ||"Dissatisfied".equals(satisfaction)||"Very dissatisfied".equals(satisfaction);
    }
}
