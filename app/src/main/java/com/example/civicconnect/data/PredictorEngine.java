package com.example.civicconnect.data;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TimeZone;

/** Deterministic descriptive signal; this is not machine learning or a claim of future certainty. */
public final class PredictorEngine {
    public static final int ANALYSIS_WINDOW_DAYS=180;
    public static final int MIN_HISTORICAL_REPORTS=5;
    public static final int MIN_CLUSTER_REPORTS=3;
    public static final int MIN_DISTINCT_MONTHS=2;
    private static final long DAY_MS=24L*60L*60L*1000L;
    private PredictorEngine() { }

    public static Analysis analyze(List<Complaint> reports,long nowMillis){
        long start=nowMillis-ANALYSIS_WINDOW_DAYS*DAY_MS;
        long recentStart=nowMillis-30L*DAY_MS;
        Map<String,Cluster> clusters=new HashMap<>();
        Set<String> validReportIds=new HashSet<>();
        int located=0;
        if(reports!=null)for(Complaint report:reports){
            if(report==null||report.id==null||report.id.trim().isEmpty()||report.createdAt<start||report.createdAt>nowMillis
                    ||ComplaintWorkflow.REJECTED.equals(report.status))continue;
            String category=normalizeCategory(report.category,report.description);
            if(category.isEmpty())continue;
            validReportIds.add(report.id);
            if(!validCoordinates(report.latitude,report.longitude))continue;
            located++;
            String ward=clean(report.wardId);
            String areaKey=ward.isEmpty()?gridKey(report.latitude,report.longitude):"ward:"+ward;
            String clusterKey=areaKey+"|"+category;
            Cluster cluster=clusters.get(clusterKey);
            if(cluster==null){cluster=new Cluster(areaKey,category);clusters.put(clusterKey,cluster);}
            cluster.add(report,nowMillis,recentStart);
        }

        List<CivicHotspot> hotspots=new ArrayList<>();
        for(Cluster cluster:clusters.values()){
            if(cluster.ids.size()<MIN_CLUSTER_REPORTS||cluster.months.size()<MIN_DISTINCT_MONTHS)continue;
            CivicHotspot hotspot=new CivicHotspot();
            hotspot.areaKey=cluster.areaKey;hotspot.category=cluster.category;
            hotspot.wardId=cluster.wardId;hotspot.wardName=cluster.wardName;
            hotspot.areaLabel=cluster.wardName.isEmpty()?cluster.areaLabel:cluster.wardName+" ward";
            hotspot.complaintCount=cluster.ids.size();hotspot.distinctMonths=cluster.months.size();
            hotspot.recent30DayCount=cluster.recentCount;
            hotspot.latitude=cluster.latitudeTotal/cluster.ids.size();hotspot.longitude=cluster.longitudeTotal/cluster.ids.size();
            hotspot.riskLevel=riskLevel(hotspot.complaintCount,hotspot.recent30DayCount);
            hotspot.windowStartMillis=start;hotspot.windowEndMillis=nowMillis;hotspot.generatedAtMillis=nowMillis;
            hotspot.id=stableId(hotspot.areaKey+"|"+hotspot.category);
            hotspots.add(hotspot);
        }
        hotspots.sort((first,second)->{
            int risk=Integer.compare(riskScore(second.riskLevel),riskScore(first.riskLevel));
            if(risk!=0)return risk;
            return Integer.compare(second.complaintCount,first.complaintCount);
        });
        boolean insufficient=validReportIds.size()<MIN_HISTORICAL_REPORTS||located<MIN_CLUSTER_REPORTS;
        if(insufficient)hotspots.clear();
        String reason=insufficient
                ?"Insufficient Data: need at least "+MIN_HISTORICAL_REPORTS+" dated reports and "+MIN_CLUSTER_REPORTS+" with valid locations in the last "+ANALYSIS_WINDOW_DAYS+" days."
                :hotspots.isEmpty()?"No recurring hotspot meets the minimum report and two-month recurrence thresholds.":"Signals are based only on stored reports and the documented rule-based thresholds.";
        return new Analysis(validReportIds.size(),located,insufficient,reason,hotspots,start,nowMillis);
    }

    public static String normalizeCategory(String category,String description){
        String text=(clean(category)+" "+clean(description)).toLowerCase(Locale.ROOT);
        if(contains(text,"water","leak","pipe burst","supply"))return "Water leakage";
        if(contains(text,"garbage","waste","dump","trash","litter"))return "Garbage accumulation";
        if(contains(text,"streetlight","street light","lamp","electric pole","light failure"))return "Streetlight failure";
        if(contains(text,"drain","sewer","flood","stagnant water"))return "Drainage problem";
        if(contains(text,"road","pothole","potholes","asphalt","pavement","surface damage"))return "Road damage";
        return "";
    }

    public static String riskLevel(int count,int recent30DayCount){
        if(count>=8&&recent30DayCount>=2)return "HIGH";
        if(count>=5)return "MEDIUM";
        return "LOW";
    }

    private static boolean validCoordinates(double latitude,double longitude){
        return !Double.isNaN(latitude)&&!Double.isInfinite(latitude)&&!Double.isNaN(longitude)&&!Double.isInfinite(longitude)&&latitude>=-90&&latitude<=90
                &&longitude>=-180&&longitude<=180&&!(latitude==0&&longitude==0);
    }
    private static String gridKey(double latitude,double longitude){
        // 0.01 degree cells are approximate map-grid areas, not municipal ward boundaries.
        return "grid:"+(int)Math.floor(latitude*100)+":"+(int)Math.floor(longitude*100);
    }
    private static int riskScore(String risk){return "HIGH".equals(risk)?3:"MEDIUM".equals(risk)?2:1;}
    private static String stableId(String key){
        try{
            byte[] digest=MessageDigest.getInstance("SHA-256").digest(key.getBytes(StandardCharsets.UTF_8));
            StringBuilder hex=new StringBuilder();for(byte value:digest)hex.append(String.format(Locale.ROOT,"%02x",value));
            return hex.toString();
        }catch(Exception ignored){return Integer.toHexString(key.hashCode());}
    }
    private static boolean contains(String value,String... terms){for(String term:terms)if(value.contains(term))return true;return false;}
    private static String clean(String value){return value==null?"":value.trim();}
    private static String month(long millis){
        Calendar calendar=Calendar.getInstance(TimeZone.getTimeZone("UTC"),Locale.ROOT);calendar.setTimeInMillis(millis);
        return calendar.get(Calendar.YEAR)+"-"+calendar.get(Calendar.MONTH);
    }

    public static final class Analysis {
        public final int historicalReports,locatedReports;
        public final boolean insufficientData;
        public final String message;
        public final List<CivicHotspot> hotspots;
        public final long windowStartMillis,windowEndMillis;
        Analysis(int historicalReports,int locatedReports,boolean insufficientData,String message,
                 List<CivicHotspot> hotspots,long start,long end){
            this.historicalReports=historicalReports;this.locatedReports=locatedReports;
            this.insufficientData=insufficientData;this.message=message;this.hotspots=hotspots;
            this.windowStartMillis=start;this.windowEndMillis=end;
        }
    }

    private static final class Cluster {
        final String areaKey,category;
        final Set<String> ids=new HashSet<>(),months=new HashSet<>();
        String wardId="",wardName="",areaLabel="";
        double latitudeTotal,longitudeTotal;
        int recentCount;
        Cluster(String areaKey,String category){this.areaKey=areaKey;this.category=category;}
        void add(Complaint report,long now,long recentStart){
            if(!ids.add(report.id))return;
            latitudeTotal+=report.latitude;longitudeTotal+=report.longitude;
            months.add(month(report.createdAt));
            if(report.createdAt>=recentStart)recentCount++;
            if(!clean(report.wardId).isEmpty()){
                wardId=report.wardId;wardName=clean(report.wardName);
            }else if(areaLabel.isEmpty())areaLabel=String.format(Locale.ROOT,"Approx. 1 km grid · %.3f, %.3f",report.latitude,report.longitude);
        }
    }
}
