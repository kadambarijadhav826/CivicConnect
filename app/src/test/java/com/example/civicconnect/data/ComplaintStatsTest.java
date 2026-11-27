package com.example.civicconnect.data;

import org.junit.Test;
import java.util.Arrays;
import static org.junit.Assert.*;

public class ComplaintStatsTest {
    @Test public void rejectedComplaintsAreNotCountedAsInProgress() {
        Complaint a=new Complaint(); a.status="Submitted";
        Complaint b=new Complaint(); b.status="In Progress";
        Complaint c=new Complaint(); c.status="Resolved";
        Complaint d=new Complaint(); d.status="Rejected";
        ComplaintStats stats=ComplaintStats.from(Arrays.asList(a,b,c,d));
        assertEquals(4,stats.total); assertEquals(1,stats.pending);
        assertEquals(1,stats.inProgress); assertEquals(1,stats.resolved); assertEquals(1,stats.rejected);
    }
}
