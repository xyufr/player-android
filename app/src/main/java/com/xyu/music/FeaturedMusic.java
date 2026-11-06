package com.xyu.music;

import android.content.Context;
import android.graphics.Bitmap;
import java.util.*;

/** Resolve real artwork off the UI thread, preferring a different song each rotation. */
final class FeaturedMusic {
    final Track track;
    final Bitmap artwork;
    FeaturedMusic(Track track,Bitmap artwork){this.track=track;this.artwork=artwork;}
    static ArrayList<FeaturedMusic> carousel(Context context,List<Track> library){
        ArrayList<Track> candidates=new ArrayList<>();for(Track t:library)if(t.isAppMusic(context))candidates.add(t);
        Collections.shuffle(candidates);ArrayList<FeaturedMusic> result=new ArrayList<>();
        for(Track t:candidates){if(Thread.currentThread().isInterrupted())break;Bitmap bitmap=t.artwork(context);if(bitmap!=null)result.add(new FeaturedMusic(t,bitmap));if(result.size()==5)break;}
        if(result.isEmpty())for(int i=0;i<Math.min(5,candidates.size());i++)result.add(new FeaturedMusic(candidates.get(i),null));
        return result;
    }
    static FeaturedMusic choose(Context context,List<Track> library,String previous){
        ArrayList<Track> candidates=new ArrayList<>();
        for(Track t:library)if(t.isAppMusic(context))candidates.add(t);
        Collections.shuffle(candidates);
        candidates.sort(Comparator.comparingInt(t->t.uri.equals(previous)?1:0));
        for(Track t:candidates){if(Thread.currentThread().isInterrupted())return null;Bitmap bitmap=t.artwork(context);if(bitmap!=null)return new FeaturedMusic(t,bitmap);}
        return null;
    }
}
