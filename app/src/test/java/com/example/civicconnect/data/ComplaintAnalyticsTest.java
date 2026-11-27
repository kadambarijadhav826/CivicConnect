package com.example.civicconnect.data;

import org.junit.Test;
import java.util.Calendar;
import static org.junit.Assert.*;

public class ComplaintAnalyticsTest {
    @Test public void mapsStoredCategoriesIntoDashboardGroups(){
        assertEquals("Roads",ComplaintAnalytics.categoryLabel("Road Damage"));
        assertEquals("Water",ComplaintAnalytics.categoryLabel("Water Leakage"));
        assertEquals("Streetlights",ComplaintAnalytics.categoryLabel("Streetlight"));
        assertEquals("Garbage & sanitation",ComplaintAnalytics.categoryLabel("Drainage"));
        assertEquals("Garbage & sanitation",ComplaintAnalytics.categoryLabel("Garbage accumulation"));
        assertEquals("Other",ComplaintAnalytics.categoryLabel("Unmapped civic issue"));
    }

    @Test public void dateWindowsUseLocalCalendarDaysAndRejectMissingOrFutureDates(){
        Calendar now=Calendar.getInstance();now.set(2026,Calendar.NOVEMBER,27,15,30,0);now.set(Calendar.MILLISECOND,0);long time=now.getTimeInMillis();
        Calendar today=Calendar.getInstance();today.setTimeInMillis(time);today.set(Calendar.HOUR_OF_DAY,0);today.set(Calendar.MINUTE,0);today.set(Calendar.SECOND,0);today.set(Calendar.MILLISECOND,0);
        assertTrue(ComplaintAnalytics.withinDateRange(today.getTimeInMillis(),"Today",time));
        assertFalse(ComplaintAnalytics.withinDateRange(today.getTimeInMillis()-1,"Today",time));
        assertTrue(ComplaintAnalytics.withinDateRange(today.getTimeInMillis()-6L*24*60*60*1000,"Last 7 days",time));
        assertFalse(ComplaintAnalytics.withinDateRange(today.getTimeInMillis()-7L*24*60*60*1000,"Last 7 days",time));
        assertFalse(ComplaintAnalytics.withinDateRange(time+1,"Last 30 days",time));
        assertFalse(ComplaintAnalytics.withinDateRange(0,"Last 30 days",time));
        assertTrue(ComplaintAnalytics.withinDateRange(0,"All time",time));
    }

    @Test public void mapAndAreaGroupingUseOnlyValidStoredLocations(){
        assertTrue(ComplaintAnalytics.validCoordinate(12.9716,77.5946));
        assertFalse(ComplaintAnalytics.validCoordinate(0,0));assertFalse(ComplaintAnalytics.validCoordinate(91,181));
        Complaint report=new Complaint();report.latitude=12.9716;report.longitude=77.5946;
        assertEquals("Approx. GPS area 12.97, 77.59",ComplaintAnalytics.areaLabel(report));
        report.wardName="Ward 12";assertEquals("Ward 12",ComplaintAnalytics.areaLabel(report));
        report.wardName="";report.latitude=0;report.longitude=0;report.address="  Main  Street  ";assertEquals("Main Street",ComplaintAnalytics.areaLabel(report));
        report.address="";assertEquals("",ComplaintAnalytics.areaLabel(report));
    }
}
