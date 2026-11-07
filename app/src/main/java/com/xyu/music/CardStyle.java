package com.xyu.music;

import android.animation.*;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.*;
import android.os.Build;
import android.view.View;

/** Shared borderless surfaces: soft light at the top, rounded silhouette and quiet depth. */
final class CardStyle {
    static int mix(int a,int b,float amount){return Color.rgb(Math.round(Color.red(a)*(1-amount)+Color.red(b)*amount),Math.round(Color.green(a)*(1-amount)+Color.green(b)*amount),Math.round(Color.blue(a)*(1-amount)+Color.blue(b)*amount));}
    static GradientDrawable background(int base,float radius){if(Color.red(base)>200&&Color.green(base)>200&&Color.blue(base)>200){GradientDrawable flat=new GradientDrawable();flat.setColor(base);flat.setCornerRadius(radius);return flat;}GradientDrawable drawable=new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,new int[]{mix(base,Color.WHITE,.075f),base,mix(base,Color.BLACK,.10f)});drawable.setCornerRadius(radius);return drawable;}
    static void apply(View view,int base,int accent,int radius){
        float density=view.getResources().getDisplayMetrics().density;
        decorate(view,background(base,radius*density),accent,3,0x60000000,0x70000000);
    }
    static void applyBalanced(View view,int page,int panel,int accent,int radius){
        float density=view.getResources().getDisplayMetrics().density;
        int base=mix(page,panel,.58f);
        GradientDrawable fill=new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
            new int[]{mix(base,Color.WHITE,.010f),base,mix(base,Color.BLACK,.03f)});
        fill.setCornerRadius(radius*density);
        decorate(view,fill,accent,1,0x18000000,0x24000000);
    }
    private static void decorate(View view,GradientDrawable surface,int accent,int elevation,int ambient,int spot){
        float density=view.getResources().getDisplayMetrics().density;
        view.setBackground(new RippleDrawable(ColorStateList.valueOf((accent&0x00FFFFFF)|0x22000000),surface,null));view.setClipToOutline(true);view.setElevation(elevation*density);
        if(Build.VERSION.SDK_INT>=28){view.setOutlineAmbientShadowColor(ambient);view.setOutlineSpotShadowColor(spot);}
        StateListAnimator states=new StateListAnimator();ObjectAnimator pressed=ObjectAnimator.ofFloat(view,"translationZ",-density);pressed.setDuration(120);states.addState(new int[]{android.R.attr.state_pressed},pressed);ObjectAnimator normal=ObjectAnimator.ofFloat(view,"translationZ",0);normal.setDuration(180);states.addState(new int[]{},normal);view.setStateListAnimator(states);
    }
}
