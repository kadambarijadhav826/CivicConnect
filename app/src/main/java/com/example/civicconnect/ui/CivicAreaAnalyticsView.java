package com.example.civicconnect.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import com.example.civicconnect.R;
import com.example.civicconnect.data.Complaint;
import com.example.civicconnect.data.ComplaintAnalytics;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Top location groups from actual complaint ward/address/GPS fields. */
public final class CivicAreaAnalyticsView extends View {
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Map<String,Integer> counts=new HashMap<>();
    private int locatedCount;
    public CivicAreaAnalyticsView(Context context,@Nullable AttributeSet attrs){super(context,attrs);setLayerType(View.LAYER_TYPE_SOFTWARE,null);}

    public void setComplaints(List<Complaint> complaints){
        counts.clear();locatedCount=0;
        if(complaints!=null)for(Complaint complaint:complaints){
            String area=ComplaintAnalytics.areaLabel(complaint);if(area.isEmpty())continue;
            counts.put(area,counts.containsKey(area)?counts.get(area)+1:1);locatedCount++;
        }
        List<Map.Entry<String,Integer>> sorted=sorted();StringBuilder description=new StringBuilder("Area complaint counts from ").append(locatedCount).append(" reports with location information.");
        for(int i=0;i<Math.min(5,sorted.size());i++)description.append(' ').append(sorted.get(i).getKey()).append(' ').append(sorted.get(i).getValue()).append('.');
        setContentDescription(description.toString());invalidate();
    }

    private List<Map.Entry<String,Integer>> sorted(){List<Map.Entry<String,Integer>> values=new ArrayList<>(counts.entrySet());values.sort(Comparator.comparingInt((Map.Entry<String,Integer> item)->item.getValue()).reversed().thenComparing(Map.Entry::getKey));return values;}

    @Override protected void onDraw(Canvas canvas){
        super.onDraw(canvas);float d=getResources().getDisplayMetrics().density,w=getWidth(),h=getHeight(),pad=16*d;
        paint.setStyle(Paint.Style.FILL);paint.setColor(ContextCompat.getColor(getContext(),R.color.command_surface));canvas.drawRoundRect(new RectF(0,0,w,h),20*d,20*d,paint);
        paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(d);paint.setColor(ContextCompat.getColor(getContext(),R.color.command_line));canvas.drawRoundRect(new RectF(.5f,.5f,w-.5f,h-.5f),20*d,20*d,paint);paint.setStyle(Paint.Style.FILL);
        List<Map.Entry<String,Integer>> values=sorted();
        if(values.isEmpty()){text(canvas,"No complaint locations available",pad,h*.55f,14*d,0xFFC8D6E4);return;}
        int rows=Math.min(5,values.size()),max=Math.max(1,values.get(0).getValue());float rowHeight=(h-2*pad)/rows;
        for(int i=0;i<rows;i++){
            Map.Entry<String,Integer> entry=values.get(i);float top=pad+i*rowHeight,baseline=top+17*d;
            String label=entry.getKey();float maxLabelWidth=w-2*pad-38*d;paint.setTextSize(12*d);paint.setTypeface(android.graphics.Typeface.DEFAULT);while(label.length()>3&&paint.measureText(label)>maxLabelWidth)label=label.substring(0,label.length()-2).trim()+"…";
            text(canvas,label,pad,baseline,12*d,0xFFF5F1E8);
            String value=String.valueOf(entry.getValue());paint.setTextSize(13*d);paint.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);float right=w-pad;canvas.drawText(value,right-paint.measureText(value),baseline,paint);
            float barTop=baseline+6*d,barRight=right-28*d,barHeight=6*d;paint.setColor(0xFF435C79);canvas.drawRoundRect(new RectF(pad,barTop,barRight,barTop+barHeight),barHeight,barHeight,paint);
            float fill=(barRight-pad)*entry.getValue()/(float)max;paint.setColor(0xFF83CFF4);canvas.drawRoundRect(new RectF(pad,barTop,pad+Math.max(4*d,fill),barTop+barHeight),barHeight,barHeight,paint);
        }
    }
    private void text(Canvas canvas,String value,float x,float y,float size,int color){paint.setColor(color);paint.setTextSize(size);paint.setTypeface(android.graphics.Typeface.DEFAULT);canvas.drawText(value,x,y,paint);}
}
