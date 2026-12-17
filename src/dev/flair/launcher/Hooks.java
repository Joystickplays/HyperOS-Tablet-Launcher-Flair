package dev.flair.launcher;

import android.animation.ValueAnimator;
import android.app.Application;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.view.View;

import java.lang.reflect.Constructor;
import java.lang.reflect.Member;
import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;

import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XC_MethodReplacement;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

/** Hook points come from MiuiHome RELEASE-4.50.0.1183 (HyperOS, Redmi Pad SE 8.7 "dizi"). */
public class Hooks implements IXposedHookLoadPackage {
    private static final String TAG = "LauncherFlair: ";
    private static final String L = "com.miui.home.launcher.";
    private static final String R = "com.miui.home.recents.";

    private static ClassLoader cl;
    private static Context ctx;
    private static volatile boolean dock = true, alwaysOn = true, fullAnim = true, blur = true;
    private static volatile float damping = Prefs.D_DAMPING, response = Prefs.D_RESPONSE, depth = Prefs.D_DEPTH,
            stagger = Prefs.D_STAGGER, appResponse = -1, transition = -1;
    private static float appliedTransition = -1;
    private static boolean dockHidden;
    private static float dockRestY;
    private static ValueAnimator dockAnim;

    @Override
    public void handleLoadPackage(XC_LoadPackage.LoadPackageParam lp) {
        boolean wallpaper = "com.miui.miwallpaper".equals(lp.packageName) && "com.miui.miwallpaper".equals(lp.processName);
        if (!wallpaper && (!"com.miui.home".equals(lp.packageName) || !"com.miui.home".equals(lp.processName))) return;
        cl = lp.classLoader;
        // Settings come from the module app's PrefsProvider, which needs a Context: load them once the app attaches.
        safe("prefs", () -> {
            try {
                XposedBridge.hookMethod(Application.class.getDeclaredMethod("attach", Context.class), new XC_MethodHook() {
                    @Override protected void afterHookedMethod(MethodHookParam p) { ctx = (Context) p.thisObject; reload(); }
                });
            } catch (NoSuchMethodException e) {
                throw new IllegalStateException(e);
            }
        });
        if (wallpaper) {
            safe("wallpaper zoom", this::hookWallpaperZoom);
            XposedBridge.log(TAG + "loaded in wallpaper");
            return;
        }
        // Toggles are checked when the hooked code runs; some of it only runs at launcher start, hence "restart launcher".
        safe("fly-in springs", this::hookFlyIn);
        safe("dock slide", this::hookDock);
        safe("speeds", this::hookSpeeds);
        safe("always-on", this::hookAlwaysOn);
        safe("full anims", this::hookFullAnims);
        safe("blur", this::hookBlur);
        XposedBridge.log(TAG + "loaded");
    }

    private static void reload() {
        if (ctx == null) {
            try { ctx = (Context) Class.forName("android.app.ActivityThread").getMethod("currentApplication").invoke(null); }
            catch (Throwable ignored) {}
            if (ctx == null) return;
        }
        Map<String, String> m = new HashMap<>();
        try (Cursor c = ctx.getContentResolver().query(Uri.parse(Prefs.URI), null, null, null, null)) {
            if (c == null) return; // module app missing or storage still locked: keep current values
            while (c.moveToNext()) m.put(c.getString(0), c.getString(1));
        } catch (Throwable t) {
            XposedBridge.log(TAG + "prefs unavailable: " + t);
            return;
        }
        dock = bool(m, Prefs.DOCK); alwaysOn = bool(m, Prefs.ALWAYS_ON); fullAnim = bool(m, Prefs.FULL_ANIM); blur = bool(m, Prefs.BLUR);
        damping = num(m, Prefs.DAMPING, Prefs.D_DAMPING);
        response = num(m, Prefs.RESPONSE, Prefs.D_RESPONSE);
        depth = num(m, Prefs.DEPTH, Prefs.D_DEPTH);
        stagger = num(m, Prefs.STAGGER, Prefs.D_STAGGER);
        appResponse = num(m, Prefs.APP_RESPONSE, -1); // -1 = leave the launcher's own value alone
        transition = num(m, Prefs.TRANSITION, Prefs.D_TRANSITION);
        XposedBridge.log(TAG + "prefs " + m);
    }

    private static boolean bool(Map<String, String> m, String k) { return !"false".equals(m.get(k)); }

    private static float num(Map<String, String> m, String k, float def) {
        try { return m.containsKey(k) ? Float.parseFloat(m.get(k)) : def; } catch (NumberFormatException e) { return def; }
    }

    /** Before-hook that returns {@code value} while {@code on} is true, and leaves the method alone otherwise. */
    private static XC_MethodHook when(BooleanSupplier on, Object value) {
        return new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam p) { if (on.getAsBoolean()) p.setResult(value); }
        };
    }

    // --- Unlock fly-in: spring, depth, stagger -------------------------------------------------

    private void hookFlyIn() {
        String spring = L + "compat.UserPresentAnimationCompatV12Spring", base = L + "compat.UserPresentAnimationCompatV12Base";
        XposedBridge.hookAllMethods(cls(spring), "getDampingResponse", new XC_MethodReplacement() {
            @Override protected Object replaceHookedMethod(MethodHookParam p) { return new float[]{damping, response}; }
        });
        XposedBridge.hookAllMethods(cls(base), "getZPosition", new XC_MethodHook() {
            @Override protected void afterHookedMethod(MethodHookParam p) { p.setResult((Double) p.getResult() * depth); }
        });
        // The spring variant ignores the per-icon delay Xiaomi computes (distance from centre + jitter, 0..300 ms).
        XposedBridge.hookAllMethods(cls(spring), "showUserPresentAnimation", new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam p) {
                if (stagger <= 0 || p.args.length != 3) return;
                int delay = (Integer) p.args[1];
                if (delay <= 0) return;
                Member m = p.method; Object self = p.thisObject; Object[] args = p.args.clone();
                p.setResult(null);
                // The end listener calls the fly-in finished when this counter hits 0; count waiting icons too.
                bumpViewCount(self, 1);
                ((View) args[0]).postDelayed(() -> {
                    bumpViewCount(self, -1); // the original increments it again
                    try { XposedBridge.invokeOriginalMethod(m, self, args); } catch (Throwable t) { XposedBridge.log(TAG + t); }
                }, (long) (delay * stagger));
            }
        });
        deopt(spring, "showUserPresentAnimation");
        deopt(base, "prepareUserPresentAnimation");
    }

    private static void bumpViewCount(Object anim, int by) {
        XposedHelpers.setIntField(anim, "mAllAnimationViewNum", XposedHelpers.getIntField(anim, "mAllAnimationViewNum") + by);
    }

    // --- Dock slides up from the bottom on unlock ----------------------------------------------

    private void hookDock() {
        XposedBridge.hookMethod(lm("prepareAnimationForUnlock"), new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam p) { reload(); }
            @Override protected void afterHookedMethod(MethodHookParam p) {
                if (dock && Boolean.TRUE.equals(p.getResult())) hideDock(p.thisObject);
            }
        });
        XposedBridge.hookMethod(lm("showPresent"), new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam p) {
                revealDock(p.thisObject, (Boolean) call(p.thisObject, "shouldShowUserPresentAnimation"));
            }
        });
        // Paths that cancel the fly-in (config change, screen deleted, ...) end in resetAnimation or stopAnimation.
        XC_MethodHook snapBack = new XC_MethodHook() {
            @Override protected void afterHookedMethod(MethodHookParam p) { revealDock(XposedHelpers.getObjectField(p.thisObject, "mLauncher"), false); }
        };
        Class<?> complex = cls(L + "compat.UserPresentAnimationCompatComplex");
        XposedBridge.hookAllMethods(complex, "resetAnimation", snapBack);
        XposedBridge.hookAllMethods(complex, "stopAnimation", snapBack);
        // Last resort: the fly-in normally plays within ~400 ms of resume; never leave the dock off-screen.
        XposedBridge.hookMethod(lm("onResume"), new XC_MethodHook() {
            @Override protected void afterHookedMethod(MethodHookParam p) {
                Object l = p.thisObject;
                if (dockHidden) ((View) call(l, "getHotSeats")).postDelayed(() -> revealDock(l, false), 1500);
            }
        });
        deopt(L + "common.UnlockAnimationStateMachine", "setPrepare", "showAnimation");
        // HyperOS's own dock animator (dock v3) can still be mid-slide when the screen goes off and would bring the
        // dock back up behind the lock screen. While it is hidden for us, hold its moves and keep where it wanted to go.
        XposedBridge.hookAllMethods(cls(L + "dock.v3.view.DockAnimationRunner"), "applyTranslation", new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam p) {
                boolean sliding = dockAnim != null && dockAnim.isRunning();
                if (!dockHidden && !sliding) return;
                float toY = (Float) XposedHelpers.callMethod(p.args[1], "getToY");
                if (sliding && toY != dockRestY) { dockAnim.cancel(); return; } // dock wants elsewhere (e.g. app launched): let it
                dockRestY = toY;
                p.setResult(null);
            }
        });
    }

    private static void hideDock(Object launcher) {
        View hs = (View) call(launcher, "getHotSeats");
        if (hs == null || hs.getHeight() == 0 || dockHidden) return;
        if (dockAnim != null) dockAnim.cancel();
        dockRestY = hs.getTranslationY();
        int[] loc = new int[2];
        hs.getLocationOnScreen(loc);
        // Screen, not root view: on high-end mode the dock sits in its own short "Floating Dock" window.
        int screenH = hs.getContext().getSystemService(android.view.WindowManager.class).getMaximumWindowMetrics().getBounds().height();
        hs.setTranslationY(dockRestY + screenH - loc[1]); // just below the screen edge
        dockHidden = true;
        XposedBridge.log(TAG + "dock hidden for unlock, offset " + hs.getTranslationY());
    }

    private static void revealDock(Object launcher, boolean animate) {
        if (!dockHidden || launcher == null) return;
        View hs = (View) call(launcher, "getHotSeats");
        dockHidden = false;
        if (hs == null) return;
        if (dockAnim != null) dockAnim.cancel();
        XposedBridge.log(TAG + "dock reveal, animated=" + animate);
        if (!animate) { hs.setTranslationY(dockRestY); return; }
        Spring s = new Spring(damping, response);
        // HotSeats.setTranslationY keeps the dock shadow in sync, so animate through it, not ViewPropertyAnimator.
        dockAnim = ValueAnimator.ofFloat(hs.getTranslationY(), dockRestY);
        dockAnim.setDuration(s.durationMs);
        // The dock is the farthest item from the fly-in's pivot, so with stagger it lands last (Xiaomi caps delays at 300 ms).
        dockAnim.setStartDelay((long) (300 * stagger));
        dockAnim.setInterpolator(s::getInterpolation);
        dockAnim.addUpdateListener(a -> hs.setTranslationY((Float) a.getAnimatedValue()));
        dockAnim.start();
    }

    // --- App open/close spring and home transition speed (live) --------------------------------

    private void hookSpeeds() {
        XposedBridge.hookAllMethods(cls(R + "util.Utilities"), "getGestureAnimMagicSpeed", new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam p) { if (appResponse > 0) p.setResult(appResponse); }
        });
        deopt(R + "util.RectFSpringAnim", "setAnimParamByType");
        XposedBridge.hookMethod(lm("onResume"), new XC_MethodHook() {
            @Override protected void afterHookedMethod(MethodHookParam p) {
                reload();
                if (transition == appliedTransition) return;
                XposedHelpers.setStaticFloatField(cls(L + "common.DeviceLevelUtils"), "sDeviceLevelTransitionAnimRatio", transition);
                XposedHelpers.callMethod(XposedHelpers.callStaticMethod(cls(R + "TransitionAnimDurationHelper"), "getInstance"), "updateAnimDurationRatio");
                appliedTransition = transition;
            }
        });
    }

    // --- Restart-to-apply toggles --------------------------------------------------------------

    private void hookAlwaysOn() {
        XposedBridge.hookAllMethods(cls("com.miui.launcher.utils.MiuiSettingsUtils"), "isSystemAnimationOpen", when(() -> alwaysOn, true));
        deopt(L + "Launcher$34", "onChange");
    }

    private void hookFullAnims() {
        Class<?> dl = cls(L + "common.DeviceLevelUtils");
        XposedBridge.hookAllMethods(dl, "isUseSimpleAnim", when(() -> fullAnim, false));
        XposedBridge.hookAllMethods(dl, "isLowLevelOrLiteDevice", when(() -> fullAnim, false));
        // The dock's app enter/exit slide is high-end only, and dizi is hardcoded "middle level" (isMiddleLevelDeviceFromFolme).
        XposedBridge.hookAllMethods(cls(L + "dock.DockControllerImpl"), "isHighLevelDevice", when(() -> fullAnim, true));
        deopt(L + "dock.DockControllerImpl", "<init>", "initialize", "mTouchExplorationStateChangeListener$lambda$5", "registerTalkBackObserver");
        // Callers found in the decompiled launcher; AOT may have inlined the two tiny methods into them.
        deopt(L + "Application", "createApplication", "lambda$createApplication$0");
        deopt(L + "CellScreen", "isNeedShowPressBlackOnWithoutAnim");
        deopt(L + "DeviceConfig", "isRemoveFloatingIconAndBackToCenter");
        deoptExact(lm("isShouldBlur"));
        deopt(L + "Workspace", "setEditMode", "updateNormalEditProgress");
        deopt(L + "anim.NormalEditEnterAnim", "updateBlur");
        deopt(L + "common.BlurUtils", "getBlurType");
        deopt(L + "dock.DockControllerImpl", "isHighLevelDevice");
        deopt(R + "CloseShortcutIconUtils", "getCloseShortcutIcon");
        deopt(R + "FastLaunchData", "getUseTranslucentState");
        deopt(R + "GestureModeApp", "findClosingShortcutIcon", "findClosingWidgetView", "lambda$performAppToHome$24", "startAppToHomeAnim2");
        deopt(R + "GestureTouchEventTracker", "isTaskStartMove");
        deopt(R + "NavStubView", "findClosingShortcutIcon", "lambda$performAppToHome$18", "lambda$startAppToHomeInGestureThread$26",
                "needBreakOpenAnim", "resetLauncherAlphaScaleWhenUseSimpleAnim", "startAppToHomeAnim", "startAppToHomeInGestureThread");
        deopt(R + "QuickstepAppTransitionManagerImpl", "openAnimUpdate");
        deopt(R + "anim.FastLaunchUtils$Companion", "isSupportFastLaunch");
        deopt(R + "anim.FastLaunchWindowElement", "animTo", "getActivityOptions");
        deopt(R + "anim.HomeLayerElement", "<init>");
        deopt(R + "anim.ShortcutMenuLayerElement", "isNeedUpdateSurface");
        deopt(R + "anim.StateManager$AppState", "handleEvent");
        deopt(R + "anim.WindowAnimParamsProvider", "findClosingWidgetView", "getClosingShortcutIcon", "getClosingWindowAnimParams",
                "getOpeningWindowsAnimParams", "getOpeningWindowsFromElementAnimParams", "getQuickOpeningWindowsAnimParams");
        deopt(R + "anim.WindowElement", "animTo$lambda$29", "finishTransition", "getActivityOptions", "initFloatingIcon", "replaceFloatingIconViewContent");
        deopt(R + "util.ClipAnimationHelper", "calculateSurfaceParams");
        deopt(R + "util.RectFSpringAnim", "getGestureAnimRunningExecutor");
        deopt(R + "util.SpringAnimationUtils", "startFsEnterRecentsZoomAnim");
        deopt(R + "views.RecentsContainer", "<init>");
        deopt(R + "views.RecentsTopWindowCrop", "exit");
        deopt(R + "views.RecentsView", "onSplitScreenResizing");
    }

    private void hookBlur() {
        XposedBridge.hookAllMethods(cls(L + "common.DeviceLevelUtils"), "isDisableFolderBlur", when(() -> blur, false));
        Class<?> w = cls(R + "anim.WindowAnimParamsProvider");
        XposedBridge.hookAllMethods(w, "getUseWallpaperAnim", when(() -> blur, true));
        XposedBridge.hookAllMethods(w, "getUseRecentBlurAnim", when(() -> blur, true));
        deoptExact(lm("closeLauncherFolder", boolean.class));
        deoptExact(lm("lambda$openLauncherFolder$41", cls(L + "FolderInfo")));
        // The element also checks wallPaperEnable = !DeviceConfig.isMiuiLiteOrMiddleVersion() (false on dizi);
        // set the field directly instead of un-flagging the whole device.
        XposedBridge.hookAllConstructors(cls(R + "anim.BaseWallpaperElement"), new XC_MethodHook() {
            @Override protected void afterHookedMethod(MethodHookParam p) {
                if (!blur) return;
                XposedHelpers.setBooleanField(p.thisObject, "useWallpaperAnim", true);
                XposedHelpers.setBooleanField(p.thisObject, "wallPaperEnable", true);
            }
        });
        deopt(R + "anim.RecentBlurViewElement", "<init>");
    }

    // --- Wallpaper zoom (runs in com.miui.miwallpaper) -----------------------------------------

    private static final java.util.Set<Object> stoppingEngines = java.util.Collections.newSetFromMap(new java.util.WeakHashMap<>());

    /**
     * WallpaperOS3 refuses zoom on dizi by name (SystemBuildUtil.i) and on computility level < 4, so system_server's
     * zoom animation has no surface to scale. Opt the home engine back in.
     */
    private void hookWallpaperZoom() {
        String W = "com.miui.miwallpaper.wallpaperservice.";
        // Read by WallpaperService when the engine's surface is first created.
        XposedBridge.hookAllMethods(cls(W + "ImageWallpaper$DesktopEngine"), "shouldZoomOutWallpaper", when(() -> blur, true));
        Class<?> impl = cls(W + "impl.desktop.DesktopImageEngineImpl");
        // W(boolean) pushes the flag later on; keep it on unless the engine is shutting down or the
        // miui_home_animation_rate preset is "off" (that sets field N).
        XposedBridge.hookAllMethods(impl, "I", new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam p) { stoppingEngines.add(p.thisObject); }
            @Override protected void afterHookedMethod(MethodHookParam p) { stoppingEngines.remove(p.thisObject); }
        });
        XposedBridge.hookAllMethods(impl, "W", new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam p) {
                if (blur && !stoppingEngines.contains(p.thisObject) && !XposedHelpers.getBooleanField(p.thisObject, "N")) p.args[0] = true;
            }
        });
    }

    // --- Helpers -------------------------------------------------------------------------------

    private static Class<?> cls(String name) {
        Class<?> c = XposedHelpers.findClassIfExists(name, cl);
        if (c == null) throw new IllegalStateException("missing class " + name);
        return c;
    }

    /**
     * Launcher can't be listed with getDeclaredMethods (a signature references com.miui.newhome, an app that
     * isn't installed), so its methods are looked up one by one with exact parameter types.
     */
    private static Method lm(String name, Class<?>... params) {
        try {
            Method m = cls(L + "Launcher").getDeclaredMethod(name, params);
            m.setAccessible(true);
            return m;
        } catch (NoSuchMethodException e) {
            throw new IllegalStateException(e);
        }
    }

    private static Object call(Object launcher, String name) {
        try { return lm(name).invoke(launcher); } catch (ReflectiveOperationException e) { throw new IllegalStateException(e); }
    }

    private static Method deoptimizer;

    private static void deoptExact(Member m) {
        try {
            if (deoptimizer == null) deoptimizer = XposedBridge.class.getMethod("deoptimizeMethod", Member.class);
            deoptimizer.invoke(null, m);
        } catch (Throwable t) {
            XposedBridge.log(TAG + "deopt " + m + " failed: " + t);
        }
    }

    /** Force callers back to the interpreter so hooks on methods ART inlined into them still apply. */
    private static void deopt(String className, String... names) {
        Class<?> c = XposedHelpers.findClassIfExists(className, cl);
        if (c == null) { XposedBridge.log(TAG + "deopt: missing " + className); return; }
        List<String> want = Arrays.asList(names);
        try {
            if (deoptimizer == null) deoptimizer = XposedBridge.class.getMethod("deoptimizeMethod", Member.class);
            for (Method m : c.getDeclaredMethods()) if (want.contains(m.getName())) deoptimizer.invoke(null, m);
            if (want.contains("<init>")) for (Constructor<?> k : c.getDeclaredConstructors()) deoptimizer.invoke(null, k);
        } catch (Throwable t) {
            XposedBridge.log(TAG + "deopt " + className + " failed: " + t);
        }
    }

    private static void safe(String what, Runnable r) {
        try { r.run(); } catch (Throwable t) { XposedBridge.log(TAG + what + " not hooked: " + t); }
    }
}
