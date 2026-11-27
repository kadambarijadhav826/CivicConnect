package com.example.civicconnect.data;

import org.junit.Test;
import java.util.Arrays;
import java.util.Collections;
import static org.junit.Assert.*;

public class FeedbackStatsTest {
    private CitizenFeedback entry(String id,int rating,String category,String department,long time,String comment){
        return new CitizenFeedback(id,"citizen",rating,comment,"",time,department,category,"Title");
    }

    @Test public void calculatesActualAverageDistributionAndRecentComments(){
        FeedbackStats stats=FeedbackStats.summarize(Arrays.asList(entry("a",5,"Roads","Road Maintenance",100,"Fixed"),entry("b",3,"Water","Water Supply",200,"Slow")),"All categories","All departments");
        assertEquals(2,stats.count);assertEquals(4.0,stats.average,0.001);assertEquals(1,stats.distribution[3]);assertEquals(1,stats.distribution[5]);
        assertEquals("Slow",stats.recent.get(0).comment);assertEquals("4.0",stats.averageLabel());
    }

    @Test public void filtersByActualCategoryAndDepartmentAndHasHonestEmptyState(){
        FeedbackStats filtered=FeedbackStats.summarize(Arrays.asList(entry("a",5,"Roads","Road Maintenance",100,""),entry("b",3,"Water","Water Supply",200,"")),"Roads","Road Maintenance");
        assertEquals(1,filtered.count);assertEquals(5.0,filtered.average,0.001);
        FeedbackStats empty=FeedbackStats.summarize(Collections.emptyList(),"All categories","All departments");
        assertEquals(0,empty.count);assertEquals("—",empty.averageLabel());assertEquals(0,empty.recent.size());
    }
}
