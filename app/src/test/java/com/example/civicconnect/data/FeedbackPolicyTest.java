package com.example.civicconnect.data;

import org.junit.Test;
import static org.junit.Assert.*;

public class FeedbackPolicyTest {
    @Test public void onlyResolvedComplaintOwnerWithCitizenRoleCanSubmit() {
        Complaint complaint=new Complaint();complaint.id="c-1";complaint.userId="citizen-1";complaint.status=ComplaintWorkflow.RESOLVED;
        assertTrue(FeedbackPolicy.canSubmit(complaint,"citizen-1",ComplaintWorkflow.CITIZEN));
        assertFalse(FeedbackPolicy.canSubmit(complaint,"other",ComplaintWorkflow.CITIZEN));
        assertFalse(FeedbackPolicy.canSubmit(complaint,"citizen-1",ComplaintWorkflow.ADMIN));
        complaint.status=ComplaintWorkflow.IN_PROGRESS;
        assertFalse(FeedbackPolicy.canSubmit(complaint,"citizen-1",ComplaintWorkflow.CITIZEN));
    }

    @Test public void requiresOneToFiveStarsAndLimitsComment() {
        assertFalse(FeedbackPolicy.isValid(0,"",""));
        assertFalse(FeedbackPolicy.isValid(6,"",""));
        assertTrue(FeedbackPolicy.isValid(5,"Service was completed","Very satisfied"));
        assertFalse(FeedbackPolicy.isValid(4,repeat('x',1001),"Satisfied"));
        assertFalse(FeedbackPolicy.isValid(4,"","Excellent++"));
    }

    private String repeat(char value,int count){StringBuilder result=new StringBuilder();for(int i=0;i<count;i++)result.append(value);return result.toString();}
}
