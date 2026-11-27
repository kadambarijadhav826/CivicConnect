package com.example.civicconnect.data;

import java.util.Locale;

/** Transparent keyword and geometry heuristics; not a trained ML model. */
public final class SmartTriage {
    private SmartTriage() { }
    public static String classify(String text) { String s=text.toLowerCase(Locale.ROOT); if(any(s,"pothole","road","pavement","asphalt"))return "Roads";if(any(s,"garbage","trash","waste","litter"))return "Garbage";if(any(s,"leak","water","pipe"))return "Water";if(any(s,"streetlight","street light","lamp","electricity"))return "Streetlight";if(any(s,"drain","sewer","flood"))return "Drainage";return "Other"; }
    public static String severity(String text,String category) { String s=text.toLowerCase(Locale.ROOT); if(any(s,"dangerous","injury","accident","flooding","exposed wire","urgent","blocked road"))return "HIGH";if("Water".equals(category)||"Drainage".equals(category)||"Streetlight".equals(category))return "MEDIUM";return "LOW"; }
    public static double similarity(String a,String b) { java.util.Set<String>x=new java.util.HashSet<>(java.util.Arrays.asList(a.toLowerCase(Locale.ROOT).split("\\W+"))),y=new java.util.HashSet<>(java.util.Arrays.asList(b.toLowerCase(Locale.ROOT).split("\\W+")));x.remove("");y.remove("");java.util.Set<String> in=new java.util.HashSet<>(x);in.retainAll(y);java.util.Set<String> all=new java.util.HashSet<>(x);all.addAll(y);return all.isEmpty()?0:(double)in.size()/all.size(); }
    public static boolean nearby(double lat,double lon,double otherLat,double otherLon) { if(lat==0||lon==0||otherLat==0||otherLon==0)return false;float[] r=new float[1];android.location.Location.distanceBetween(lat,lon,otherLat,otherLon,r);return r[0]<150; }
    private static boolean any(String s,String... terms){for(String t:terms)if(s.contains(t))return true;return false;}
}
