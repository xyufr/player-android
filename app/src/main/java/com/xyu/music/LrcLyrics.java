package com.xyu.music;

import java.util.*;
import java.util.regex.*;

/** Timestamped LRC; plain TXT remains untimed. Positive offsets advance lyrics. */
final class LrcLyrics {
    static final class Line {
        final long at; final String text;
        Line(long at,String text){this.at=at;this.text=text;}
    }
    static ArrayList<Line> parse(String input){
        Pattern time=Pattern.compile("\\[(\\d{1,6}):([0-5]\\d)(?:[.:](\\d{1,3}))?\\]");
        Matcher offsetMatcher=Pattern.compile("(?i)\\[offset:([+-]?\\d{1,9})\\]").matcher(input);
        long offset=0;while(offsetMatcher.find())offset=Long.parseLong(offsetMatcher.group(1));
        TreeMap<Long,String> lines=new TreeMap<>();
        for(String raw:input.replace("\uFEFF","").split("\\r?\\n")){
            Matcher matcher=time.matcher(raw);ArrayList<Long> stamps=new ArrayList<>();int end=0;
            while(matcher.find()){
                String fraction=matcher.group(3);long millis=fraction==null?0:Long.parseLong((fraction+"00").substring(0,3));
                stamps.add(Math.max(0,Long.parseLong(matcher.group(1))*60000+Long.parseLong(matcher.group(2))*1000+millis-offset));end=matcher.end();
            }
            String text=raw.substring(end).trim();
            for(long stamp:stamps)lines.merge(stamp,text,(a,b)->a.isEmpty()?b:b.isEmpty()?a:a+"\n"+b);
        }
        ArrayList<Line> out=new ArrayList<>();for(Map.Entry<Long,String> line:lines.entrySet())out.add(new Line(line.getKey(),line.getValue()));return out;
    }
    static int active(List<Line> lines,long position){int low=0,high=lines.size()-1,result=-1;while(low<=high){int mid=(low+high)>>>1;if(lines.get(mid).at<=position){result=mid;low=mid+1;}else high=mid-1;}return result;}
}
