package com.k4811.common.ui;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;

import com.k4811.common.config.LauncherConfig;
import com.k4811.common.home.HomeImage;

import java.io.File;

/**
 * Full-screen animated car brand boot splash overlay (Chevrolet, Volkswagen or a custom image from
 * {@code K4811/}). Shown once when the launcher starts up (and on-demand from Settings preview).
 * Tapping anywhere skips the splash immediately so the driver is never blocked.
 */
public final class BootSplash {
    private BootSplash() {
    }

    /** Shows the configured boot logo over {@code activity} if enabled; returns true if shown. */
    public static boolean showIfConfigured(Activity activity) {
        int brand = LauncherConfig.bootLogo(activity);
        if (brand == LauncherConfig.BOOT_LOGO_OFF) return false;
        show(activity, brand, LauncherConfig.bootLogoSeconds(activity) * 1000L);
        return true;
    }

    /** Shows the boot splash animation for {@code brand} over {@code activity}'s root window. */
    public static void show(final Activity activity, final int brand, final long durationMs) {
        if (brand == LauncherConfig.BOOT_LOGO_OFF || activity.isFinishing()) return;
        final ViewGroup content = (ViewGroup) activity.findViewById(android.R.id.content);
        if (content == null) return;

        final FrameLayout overlay = new FrameLayout(activity);
        overlay.setBackgroundColor(Color.BLACK);
        overlay.setClickable(true);
        overlay.setFocusable(true);

        final CarLogoView logo = new CarLogoView(activity);
        logo.setBrand(brand);
        logo.setShowWordmark(true);
        logo.setWordmarkAlpha(0f);
        logo.setAlpha(0f);
        logo.setScaleX(0.86f);
        logo.setScaleY(0.86f);
        overlay.addView(logo, new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT, Gravity.CENTER));

        content.addView(overlay, new ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        overlay.bringToFront();

        final Handler handler = new Handler(Looper.getMainLooper());
        final boolean[] dismissed = {false};

        if (brand == LauncherConfig.BOOT_LOGO_CUSTOM) {
            final String path = LauncherConfig.bootLogoImage(activity);
            final File file = path != null ? new File(path) : HomeImage.file(activity);
            final int w = Math.round(Ui.dp(activity, 800));
            final int h = Math.round(Ui.dp(activity, 450));
            new Thread(() -> {
                final Bitmap bmp = HomeImage.load(file, w, h);
                handler.post(() -> {
                    if (dismissed[0] || activity.isFinishing()) {
                        if (bmp != null && !bmp.isRecycled()) bmp.recycle();
                        return;
                    }
                    logo.setCustomBitmap(bmp);
                });
            }).start();
        }

        // Emblem entrance: smooth fade + scale up.
        logo.animate()
            .alpha(1f)
            .scaleX(1f)
            .scaleY(1f)
            .setDuration(680)
            .setInterpolator(new DecelerateInterpolator(1.6f))
            .start();

        // Wordmark fades in slightly after the emblem.
        final ValueAnimator wordAnim = ValueAnimator.ofFloat(0f, 1f);
        wordAnim.setStartDelay(340);
        wordAnim.setDuration(620);
        wordAnim.addUpdateListener(a -> logo.setWordmarkAlpha((Float) a.getAnimatedValue()));
        wordAnim.start();

        final Runnable finish = () -> {
            if (dismissed[0]) return;
            dismissed[0] = true;
            wordAnim.cancel();
            handler.removeCallbacksAndMessages(overlay);
            logo.animate().scaleX(1.04f).scaleY(1.04f).setDuration(380).start();
            overlay.animate()
                .alpha(0f)
                .setDuration(400)
                .setInterpolator(new DecelerateInterpolator())
                .withEndAction(() -> {
                    ViewGroup parent = (ViewGroup) overlay.getParent();
                    if (parent != null) parent.removeView(overlay);
                })
                .start();
        };

        // Any tap dismisses immediately so the driver is never locked out.
        overlay.setOnClickListener(v -> finish.run());
        handler.postAtTime(finish, overlay, android.os.SystemClock.uptimeMillis() + Math.max(1200L, durationMs));
    }
}
