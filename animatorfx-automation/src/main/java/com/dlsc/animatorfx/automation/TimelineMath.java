package com.dlsc.animatorfx.automation;

/** Time quantization shared by timeline editing and document operations. */
public final class TimelineMath {

    private static final double FALLBACK_FRAME_RATE = 60;

    public static double snap(double time, double frameRate) {
        return frameRate > 0 ? Math.max(0, Math.round(time * frameRate) / frameRate) : time;
    }

    public static double frame(double frameRate) {
        return 1 / (frameRate > 0 ? frameRate : FALLBACK_FRAME_RATE);
    }

    private TimelineMath() {
    }
}
