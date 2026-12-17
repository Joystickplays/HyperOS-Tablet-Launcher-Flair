package dev.flair.launcher;

/** Damped spring (damping ratio + response period, like the launcher's SpringAnimator) as a 0..1 easing curve. */
final class Spring {
    final double zeta, w0;
    final long durationMs;

    Spring(float damping, float response) {
        zeta = Math.max(damping, 0.05);
        w0 = 2 * Math.PI / Math.max(response, 0.05);
        // Time for the envelope to decay to 0.1%.
        durationMs = (long) Math.min(3000, 1000 * Math.log(1000) / (Math.min(zeta, 1) * w0));
    }

    float getInterpolation(float fraction) {
        double t = fraction * durationMs / 1000.0;
        if (zeta < 1) {
            double wd = w0 * Math.sqrt(1 - zeta * zeta);
            return (float) (1 - Math.exp(-zeta * w0 * t) * (Math.cos(wd * t) + zeta * w0 / wd * Math.sin(wd * t)));
        }
        // shortcut: treats overdamped as critically damped, fine for an easing curve.
        return (float) (1 - Math.exp(-w0 * t) * (1 + w0 * t));
    }
}
