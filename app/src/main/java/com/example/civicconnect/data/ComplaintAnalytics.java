package com.example.civicconnect.data;

import java.util.Calendar;
import java.util.Locale;

/** Deterministic helpers for grouping only stored complaint data in the Admin analytics UI. */
public final class ComplaintAnalytics {
    private ComplaintAnalytics() { }

    public static String categoryLabel(String category){
        if(category==null||category.trim().isEmpty())return "Other";
        String value=category.toLowerCase(Locale.ROOT);
        if(value.contains("road")||value.contains("pothole"))return "Roads";
        if(value.contains("water")||value.contains("leak"))return "Water";
        if(value.contains("streetlight")||value.contains("street light")||value.contains("electric"))return "Streetlights";
        if(value.contains("garbage")||value.contains("waste")||value.contains("sanitation")||value.contains("drain")||value.contains("sewer"))return "Garbage & sanitation";
        return "Other";
    }

    public static boolean validCoordinate(double latitude,double longitude){return (latitude!=0||longitude!=0)&&latitude>=-90&&latitude<=90&&longitude>=-180&&longitude<=180;}

    public static String areaLabel(Complaint complaint){
        if(complaint==null)return "";
        if(complaint.wardName!=null&&!complaint.wardName.trim().isEmpty())return complaint.wardName.trim();
        if(validCoordinate(complaint.latitude,complaint.longitude))return String.format(Locale.ROOT,"Approx. GPS area %.2f, %.2f",complaint.latitude,complaint.longitude);
        if(complaint.address!=null&&!complaint.address.trim().isEmpty())return complaint.address.trim().replaceAll("\\s+"," ");
        return "";
    }

    public static boolean withinDateRange(long createdAt,String range,long now){
        if("All time".equals(range))return true;
        if(createdAt<=0)return false;
        Calendar start=Calendar.getInstance();start.setTimeInMillis(now);start.set(Calendar.HOUR_OF_DAY,0);start.set(Calendar.MINUTE,0);start.set(Calendar.SECOND,0);start.set(Calendar.MILLISECOND,0);
        if("Last 7 days".equals(range))start.add(Calendar.DAY_OF_YEAR,-6);
        else if("Last 30 days".equals(range))start.add(Calendar.DAY_OF_YEAR,-29);
        else if(!"Today".equals(range))return false;
        return createdAt>=start.getTimeInMillis()&&createdAt<=now;
    }
}
