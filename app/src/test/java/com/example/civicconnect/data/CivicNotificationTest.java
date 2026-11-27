package com.example.civicconnect.data;

import org.junit.Test;
import java.util.Map;
import static org.junit.Assert.*;

public class CivicNotificationTest {
    private Complaint complaint(){
        Complaint report=new Complaint();report.id="complaint-123";report.userId="citizen-456";report.title="Streetlight out";return report;
    }

    @Test public void statusNotificationTargetsOwnerAndLinksReport(){
        Map<String,Object> data=CivicNotification.forStatusChange("notification-1",complaint(),"admin-1","Resolved",1234L);
        assertEquals("citizen-456",data.get("userId"));assertEquals("complaint-123",data.get("complaintId"));
        assertEquals("status",data.get("type"));assertEquals("Resolved",data.get("value"));
        assertEquals(false,data.get("isRead"));assertEquals(1234L,data.get("createdAt"));
        assertTrue(((String)data.get("message")).contains("Streetlight out"));
    }

    @Test public void departmentNotificationDistinguishesFirstAssignmentFromChange(){
        Complaint report=complaint();
        assertEquals("Department assigned",CivicNotification.forDepartmentChange("n1",report,"admin-1","Electricity",99L).get("title"));
        report.department="Road Maintenance";
        Map<String,Object> changed=CivicNotification.forDepartmentChange("n2",report,"admin-1","Electricity",100L);
        assertEquals("Department assignment changed",changed.get("title"));
        assertEquals("department",changed.get("type"));assertEquals("Electricity",changed.get("value"));
    }
}
