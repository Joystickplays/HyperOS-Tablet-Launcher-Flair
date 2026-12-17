package dev.flair.launcher;

/** Pref keys and stock defaults, shared by the settings screen and the hooks. */
final class Prefs {
    static final String PKG = "dev.flair.launcher";
    static final String FILE = "flair";
    static final String URI = "content://dev.flair.launcher.prefs";

    // Toggles: some of the code they affect only runs when the launcher starts.
    static final String ALWAYS_ON = "always_on_flyin";
    static final String FULL_ANIM = "full_app_anims";
    static final String BLUR = "blur_and_zoom";
    // Live: re-read on unlock and on return to home.
    static final String DOCK = "dock_slide";

    static final String DAMPING = "flyin_damping";       // stock 0.85
    static final String RESPONSE = "flyin_response";     // stock 0.6 s
    static final String DEPTH = "flyin_depth";           // multiplier on stock depth
    static final String STAGGER = "flyin_stagger";       // multiplier on Xiaomi's unused per-icon delay; 0 = stock
    static final String APP_RESPONSE = "app_response";   // persist.sys.gesture_anim_magic_speed, stock 1.2
    static final String TRANSITION = "transition_ratio"; // DeviceLevelUtils.sDeviceLevelTransitionAnimRatio, 0.8 on Lite

    static final float D_DAMPING = 0.85f, D_RESPONSE = 0.6f, D_DEPTH = 1f, D_STAGGER = 0f;
    static final float D_APP_RESPONSE = 1.2f, D_TRANSITION = 1f; // 1.0 = stock pacing; Lite gave 0.8

    private Prefs() {}
}
