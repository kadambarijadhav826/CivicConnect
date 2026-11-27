package com.example.civicconnect.data;

import java.util.HashMap;
import java.util.Map;

/** Explainable recurring-issue signal derived from stored complaint records. */
public final class CivicHotspot {
    public String id="", areaKey="", areaLabel="", wardId="", wardName="", category="", riskLevel="LOW";
    public int complaintCount, distinctMonths, recent30DayCount;
    public double latitude, longitude;
    public long windowStartMillis, windowEndMillis, generatedAtMillis;
    public boolean published, active=true;

    public Map<String,Object> toMap(){
        Map<String,Object> map=new HashMap<>();
        map.put("hotspotId",id);map.put("areaKey",areaKey);map.put("areaLabel",areaLabel);
        map.put("wardId",wardId);map.put("wardName",wardName);map.put("category",category);
        map.put("riskLevel",riskLevel);map.put("complaintCount",complaintCount);
        map.put("distinctMonths",distinctMonths);map.put("recent30DayCount",recent30DayCount);
        map.put("latitude",latitude);map.put("longitude",longitude);
        map.put("windowStartMillis",windowStartMillis);map.put("windowEndMillis",windowEndMillis);
        map.put("generatedAtMillis",generatedAtMillis);map.put("algorithm","rule_based_recurring_v1");
        map.put("isPublished",published);map.put("isActive",active);map.put("verifiedRecurring",true);
        return map;
    }

    public static CivicHotspot fromMap(Map<String,Object> map){
        CivicHotspot hotspot=new CivicHotspot();
        hotspot.id=string(map,"hotspotId");hotspot.areaKey=string(map,"areaKey");
        hotspot.areaLabel=string(map,"areaLabel");hotspot.wardId=string(map,"wardId");
        hotspot.wardName=string(map,"wardName");hotspot.category=string(map,"category");
        hotspot.riskLevel=string(map,"riskLevel");hotspot.complaintCount=(int)number(map,"complaintCount");
        hotspot.distinctMonths=(int)number(map,"distinctMonths");hotspot.recent30DayCount=(int)number(map,"recent30DayCount");
        hotspot.latitude=decimal(map,"latitude");hotspot.longitude=decimal(map,"longitude");
        hotspot.windowStartMillis=number(map,"windowStartMillis");hotspot.windowEndMillis=number(map,"windowEndMillis");
        hotspot.generatedAtMillis=number(map,"generatedAtMillis");hotspot.published=Boolean.TRUE.equals(map.get("isPublished"));hotspot.active=!Boolean.FALSE.equals(map.get("isActive"));
        return hotspot;
    }

    private static String string(Map<String,Object> map,String key){Object value=map.get(key);return value==null?"":String.valueOf(value);}
    private static long number(Map<String,Object> map,String key){Object value=map.get(key);return value instanceof Number?((Number)value).longValue():0;}
    private static double decimal(Map<String,Object> map,String key){Object value=map.get(key);return value instanceof Number?((Number)value).doubleValue():0;}
}
