package com.example.civicconnect.data;

import java.util.Locale;

/** Explainable civic-priority rules. This is not a trained AI/ML model. */
public final class ComplaintPriorityEngine {
    public static final String HIGH="HIGH", MEDIUM="MEDIUM", LOW="LOW", SOURCE="rule_based_v1";
    private ComplaintPriorityEngine() { }

    public static final class Assessment {
        public final String priority, reason, source;
        private Assessment(String priority,String reason){this.priority=priority;this.reason=reason;this.source=SOURCE;}
    }

    public static Assessment assess(Complaint complaint){
        if(complaint==null)return new Assessment(LOW,"No complaint details were available; defaulted to Low for review.");
        return assess(complaint.category,complaint.title,complaint.description,complaint.severity,
                complaint.address,complaint.wardName);
    }

    public static Assessment assess(String category,String title,String description,String reportedSeverity,
                                    String address,String wardName){
        String combined=clean(title)+" "+clean(description);
        String place=clean(address)+" "+clean(wardName);
        String cat=clean(category);

        if("HIGH".equalsIgnoreCase(clean(reportedSeverity)))
            return new Assessment(HIGH,"High impact was selected by the reporter.");

        String critical=findSignal(combined,
                "injury","injured","accident","exposed wire","live wire","sparking","fire",
                "flooding","flash flood","burst pipe","water main burst","sewage overflow",
                "road collapse","sinkhole","blocked road","traffic blocked","impassable",
                "contaminated water","electric shock","life threatening","emergency");
        if(critical!=null)return new Assessment(HIGH,"High priority: description includes “"+critical+"”.");

        String major=findSignal(combined,
                "major road damage","deep pothole","large pothole","affecting traffic","traffic disruption",
                "multiple streets","entire block","no water supply","bursting continuously","overflowing",
                "large accumulation","spreading rapidly","community affected","multiple streetlights",
                "severe damage","major leak");
        if(major!=null)return new Assessment(HIGH,"High priority: reported impact includes “"+major+"”.");

        String impactPlace=findSignal(place,"school","hospital","clinic","highway","main road","intersection","bus stop","market");
        if(impactPlace!=null)return new Assessment(HIGH,"High priority: the reported area is near “"+impactPlace+"”; staff should verify the impact.");

        String minor=findSignal(combined,"minor","small drip","slow drip","single bulb","one light","small pothole","not dangerous","limited impact");
        if(minor!=null)return new Assessment(LOW,"Low priority: limited issue signal: "+minor+".");

        if("LOW".equalsIgnoreCase(clean(reportedSeverity)))
            return new Assessment(LOW,"Routine impact was selected by the reporter; no critical or community-impact signal matched.");

        if("MEDIUM".equalsIgnoreCase(clean(reportedSeverity)))
            return new Assessment(MEDIUM,"Medium impact was selected by the reporter; no critical safety signal matched.");

        String elevated=findSignal(combined,"significant","ongoing","persistent","large leak","blocked drain","heavy leakage","strong smell");
        if(elevated!=null)return new Assessment(MEDIUM,"Medium priority: description reports “"+elevated+"”; review the issue promptly.");

        if(containsAny(cat,"water","drain","road","streetlight","electricity"))
            return new Assessment(MEDIUM,"Medium priority: this category normally needs timely inspection; no high-risk or minor-impact signal matched.");
        if(containsAny(cat,"garbage","waste","sanitation"))
            return new Assessment(LOW,"Low priority: routine sanitation follow-up; no high-risk or large-impact signal matched.");
        return new Assessment(LOW,"Low priority: no high-risk signal matched; staff can review the report routinely.");
    }

    public static int rank(String priority){
        if(HIGH.equalsIgnoreCase(priority))return 3;
        if(MEDIUM.equalsIgnoreCase(priority))return 2;
        return 1;
    }

    public static String effectivePriority(Complaint complaint){
        if(complaint!=null&&(HIGH.equals(complaint.priority)||MEDIUM.equals(complaint.priority)||LOW.equals(complaint.priority)))return complaint.priority;
        return assess(complaint).priority;
    }

    public static boolean isValidOverride(String priority,String reason){
        if(!(HIGH.equals(priority)||MEDIUM.equals(priority)||LOW.equals(priority))||reason==null)return false;
        String value=reason.trim();return value.length()>=5&&value.length()<=300;
    }

    public static void sortByPriority(java.util.List<Complaint> complaints){
        if(complaints==null)return;
        java.util.Collections.sort(complaints,(first,second)->{
            int byPriority=Integer.compare(rank(effectivePriority(second)),rank(effectivePriority(first)));
            return byPriority!=0?byPriority:Long.compare(second==null?0:second.createdAt,first==null?0:first.createdAt);
        });
    }

    private static String findSignal(String text,String... signals){
        for(String signal:signals){
            int at=text.indexOf(signal);
            while(at>=0){
                String before=text.substring(Math.max(0,at-8),at).trim();
                if(!before.endsWith("no")&&!before.endsWith("not")&&!before.endsWith("without")&&!before.endsWith("never"))return signal;
                at=text.indexOf(signal,at+signal.length());
            }
        }
        return null;
    }
    private static boolean containsAny(String text,String... tokens){for(String token:tokens)if(text.contains(token))return true;return false;}
    private static String clean(String value){return value==null?"":value.toLowerCase(Locale.ROOT).trim().replaceAll("\\s+"," ");}
}
