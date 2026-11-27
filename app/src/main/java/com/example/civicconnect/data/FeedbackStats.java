package com.example.civicconnect.data;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

public final class FeedbackStats {
    public final int count;
    public final double average;
    public final int[] distribution;
    public final List<CitizenFeedback> recent;
    private FeedbackStats(int count,double average,int[] distribution,List<CitizenFeedback> recent){this.count=count;this.average=average;this.distribution=distribution;this.recent=recent;}

    public static FeedbackStats summarize(List<CitizenFeedback> source,String category,String department){
        List<CitizenFeedback> filtered=new ArrayList<>();
        if(source!=null)for(CitizenFeedback feedback:source){
            if(feedback==null||feedback.rating<1||feedback.rating>5)continue;
            if(category!=null&&!"All categories".equals(category)&&!category.equalsIgnoreCase(feedback.category))continue;
            if(department!=null&&!"All departments".equals(department)&&!department.equalsIgnoreCase(feedback.department))continue;
            filtered.add(feedback);
        }
        Collections.sort(filtered,(a,b)->Long.compare(b.submittedAt,a.submittedAt));
        int[] counts=new int[6];long sum=0;
        for(CitizenFeedback feedback:filtered){counts[feedback.rating]++;sum+=feedback.rating;}
        List<CitizenFeedback> recent=new ArrayList<>(filtered.subList(0,Math.min(5,filtered.size())));
        return new FeedbackStats(filtered.size(),filtered.isEmpty()?0.0:(double)sum/filtered.size(),counts,Collections.unmodifiableList(recent));
    }
    public String averageLabel(){return count==0?"—":String.format(Locale.ROOT,"%.1f",average);}
}
