package dev.flair.launcher;

/** Run with java -ea: the easing curve must start at 0, settle at 1, and overshoot only when underdamped. */
public class SpringCheck {
    public static void main(String[] a) {
        for (float[] p : new float[][]{{0.85f, 0.6f}, {0.3f, 0.4f}, {1f, 1f}, {1.5f, 0.2f}}) {
            Spring s = new Spring(p[0], p[1]);
            assert Math.abs(s.getInterpolation(0)) < 1e-6 : "start " + p[0];
            assert Math.abs(s.getInterpolation(1) - 1) < 0.01 : "end " + p[0] + " " + s.getInterpolation(1);
            float max = 0;
            for (int i = 0; i <= 1000; i++) max = Math.max(max, s.getInterpolation(i / 1000f));
            assert (p[0] < 0.9f) == (max > 1.001f) : "overshoot " + p[0] + " " + max;
            assert s.durationMs > 0 && s.durationMs <= 3000;
        }
        System.out.println("SpringCheck ok");
    }
}
