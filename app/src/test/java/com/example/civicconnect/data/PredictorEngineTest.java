package com.example.civicconnect.data;

import org.junit.Test;
import java.util.ArrayList;
import java.util.List;
import static org.junit.Assert.*;

public class PredictorEngineTest {
    private static final long DAY=24L*60*60*1000;
    private static final long NOW=1_800_000_000_000L;

    @Test public void requiresSufficientHistoryAndLocation() {
        PredictorEngine.Analysis empty=PredictorEngine.analyze(new ArrayList<>(),NOW);
        assertTrue(empty.insufficientData);
        assertTrue(empty.message.startsWith("Insufficient Data"));
        List<Complaint> missingLocation=new ArrayList<>();
        for(int i=0;i<6;i++)missingLocation.add(report("m"+i,"Water",NOW-i*DAY,0,0));
        assertTrue(PredictorEngine.analyze(missingLocation,NOW).insufficientData);
    }

    @Test public void reportsInSameAreaAcrossMonthsCreateExplainableSignal() {
        List<Complaint> reports=new ArrayList<>();
        for(int i=0;i<6;i++)reports.add(report("r"+i,"Roads",NOW-(i%3==0?10:45+i*3)*DAY,12.9716+i*.0001,77.5946+i*.0001));
        PredictorEngine.Analysis result=PredictorEngine.analyze(reports,NOW);
        assertFalse(result.insufficientData);
        assertEquals(1,result.hotspots.size());
        CivicHotspot h=result.hotspots.get(0);
        assertEquals("Road damage",h.category);
        assertEquals(6,h.complaintCount);
        assertEquals("MEDIUM",h.riskLevel);
        assertEquals(2,h.distinctMonths);
    }

    @Test public void highRiskRequiresRecentRecurrenceAndThreshold() {
        assertEquals("HIGH",PredictorEngine.riskLevel(8,2));
        assertEquals("MEDIUM",PredictorEngine.riskLevel(8,1));
        assertEquals("LOW",PredictorEngine.riskLevel(4,4));
    }

    @Test public void rejectedAndUnknownCategoryReportsAreExcluded() {
        List<Complaint> reports=new ArrayList<>();
        for(int i=0;i<6;i++){
            Complaint c=report("x"+i,"Roads",NOW-(i%2==0?10:45)*DAY,12.9716,77.5946);
            c.status=i<3?ComplaintWorkflow.REJECTED:ComplaintWorkflow.SUBMITTED;
            reports.add(c);
        }
        assertTrue(PredictorEngine.analyze(reports,NOW).hotspots.isEmpty());
        assertEquals("",PredictorEngine.normalizeCategory("Other","noise complaint"));
    }

    private static Complaint report(String id,String category,long created,double lat,double lon){
        Complaint c=new Complaint();c.id=id;c.category=category;c.description="reported public issue";c.createdAt=created;c.latitude=lat;c.longitude=lon;c.status=ComplaintWorkflow.SUBMITTED;return c;
    }
}
