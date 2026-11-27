package com.example.civicconnect.data;

import org.junit.Test;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import static org.junit.Assert.*;

public class ComplaintPriorityEngineTest {
    @Test public void majorRoadDamageAffectingTrafficIsHigh(){
        ComplaintPriorityEngine.Assessment result=ComplaintPriorityEngine.assess("Roads","Road damaged","Major road damage affecting traffic", "LOW", "Main Street", "");
        assertEquals(ComplaintPriorityEngine.HIGH,result.priority);assertTrue(result.reason.contains("major road damage"));assertEquals("rule_based_v1",result.source);
    }
    @Test public void reportedImpactControlsWaterLeakageUnlessCriticalSignalsOverride(){
        assertEquals(ComplaintPriorityEngine.HIGH,ComplaintPriorityEngine.assess("Water","Leak","Water leakage", "HIGH", "", "").priority);
        assertEquals(ComplaintPriorityEngine.MEDIUM,ComplaintPriorityEngine.assess("Water","Leak","Water leakage", "MEDIUM", "", "").priority);
        assertEquals(ComplaintPriorityEngine.LOW,ComplaintPriorityEngine.assess("Water","Leak","Minor slow drip", "MEDIUM", "", "").priority);
    }
    @Test public void locationContextRaisesRiskAndMinorStreetlightCanBeLow(){
        assertEquals(ComplaintPriorityEngine.HIGH,ComplaintPriorityEngine.assess("Streetlight","Light out","One streetlight is out", "LOW", "Near the school crossing", "").priority);
        assertEquals(ComplaintPriorityEngine.LOW,ComplaintPriorityEngine.assess("Streetlight","Light out","Minor single bulb issue", "MEDIUM", "Residential lane", "").priority);
    }
    @Test public void highPrioritySortsBeforeLowerPriorityAndUsesStoredAdminOverrides(){
        Complaint low=complaint("LOW",1);Complaint medium=complaint("MEDIUM",2);Complaint high=complaint("HIGH",3);
        high.priority="LOW";high.prioritySource="admin_override";
        List<Complaint> values=new ArrayList<>(Arrays.asList(high,low,medium));ComplaintPriorityEngine.sortByPriority(values);
        assertSame(medium,values.get(0));assertSame(high,values.get(1));assertSame(low,values.get(2));
    }
    @Test public void adminOverrideRequiresRecognizedLevelAndReason(){
        assertTrue(ComplaintPriorityEngine.isValidOverride("HIGH","Verified traffic hazard"));
        assertFalse(ComplaintPriorityEngine.isValidOverride("URGENT","Verified traffic hazard"));
        assertFalse(ComplaintPriorityEngine.isValidOverride("LOW","No"));
        assertFalse(ComplaintPriorityEngine.isValidOverride("MEDIUM",null));
    }
    private Complaint complaint(String severity,long created){Complaint c=new Complaint();c.category="Other";c.severity=severity;c.createdAt=created;return c;}
}
