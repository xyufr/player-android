package com.xyu.music;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Shader;

/** Layered flame artwork driven by playback time, sharing the wave's lifecycle scheduler. */
public final class FlameView extends PlaybackWaveView {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path flame = new Path();
    private final int accent, secondary;
    private Shader glow, outer, middle, core;

    public FlameView(Context context, int accent, int secondary) {
        super(context, accent);
        this.accent = accent;
        this.secondary = secondary;
    }

    @Override protected void onSizeChanged(int w, int h, int oldW, int oldH) {
        super.onSizeChanged(w, h, oldW, oldH);
        if (w <= 0 || h <= 0) return;
        glow = new RadialGradient(w * .5f, h * .65f, w * .48f,
                new int[]{(accent & 0x00ffffff) | 0x66000000, Color.TRANSPARENT},
                null, Shader.TileMode.CLAMP);
        outer = new LinearGradient(0, h, 0, 0,
                new int[]{secondary, accent, 0xFFFFB878}, null, Shader.TileMode.CLAMP);
        middle = new LinearGradient(0, h, 0, h * .3f,
                new int[]{accent, 0xFFFFAC54, 0xFFFFE8A5}, null, Shader.TileMode.CLAMP);
        core = new LinearGradient(0, h, 0, h * .6f,
                new int[]{0xFFFFB75D, 0xFFFFF4D5}, null, Shader.TileMode.CLAMP);
    }

    @Override protected void onDraw(Canvas canvas) {
        // Do not draw the base waveform: reuse only its playback clock and frame scheduling.
        if (outer == null) return;
        float w = getWidth(), h = getHeight();
        double time = animationTimeMs() / 1000.0;
        float sway = (float) Math.sin(time * 4.1) * w * .065f;
        float lick = (float) Math.sin(time * 5.7 + .8) * h * .045f;
        paint.setShader(glow);
        canvas.drawOval(0, h * .2f, w, h, paint);

        flame.rewind();
        flame.moveTo(w * .5f, h * .96f);
        flame.cubicTo(w * .04f, h * .98f, w * .04f, h * .62f, w * .24f, h * .41f + lick);
        flame.cubicTo(w * .21f, h * .62f, w * .37f, h * .6f, w * .34f, h * .39f);
        flame.cubicTo(w * .3f, h * .22f, w * .53f + sway, h * .15f, w * .51f + sway, h * .04f + lick);
        flame.cubicTo(w * .86f, h * .28f, w * .57f, h * .47f, w * .7f, h * .56f);
        flame.cubicTo(w * .82f, h * .52f, w * .78f, h * .43f, w * .79f, h * .36f - lick);
        flame.cubicTo(w * 1.03f, h * .66f, w * .91f, h * .97f, w * .5f, h * .96f);
        flame.close();
        paint.setShader(outer);
        canvas.drawPath(flame, paint);

        flame.rewind();
        flame.moveTo(w * .5f, h * .94f);
        flame.cubicTo(w * .22f, h * .94f, w * .23f, h * .7f, w * .39f, h * .57f);
        flame.cubicTo(w * .4f, h * .68f, w * .49f, h * .6f, w * .52f - sway * .5f, h * .34f - lick);
        flame.cubicTo(w * .82f, h * .6f, w * .82f, h * .92f, w * .5f, h * .94f);
        flame.close();
        paint.setShader(middle);
        canvas.drawPath(flame, paint);

        flame.rewind();
        flame.moveTo(w * .5f, h * .94f);
        flame.cubicTo(w * .34f, h * .92f, w * .39f, h * .75f, w * .52f + sway * .3f, h * .65f + lick);
        flame.cubicTo(w * .53f, h * .76f, w * .72f, h * .89f, w * .5f, h * .94f);
        flame.close();
        paint.setShader(core);
        canvas.drawPath(flame, paint);
    }
}
