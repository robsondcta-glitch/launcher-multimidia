package com.k4811.car.setting.ui;

import android.app.Activity;
import android.app.Dialog;
import android.graphics.Bitmap;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.k4811.car.setting.R;
import com.k4811.common.config.LauncherConfig;
import com.k4811.common.home.HomeWallpaper;
import com.k4811.common.ui.ThemeDrawables;
import com.k4811.common.ui.Touch;
import com.k4811.common.ui.Ui;

import java.util.concurrent.ExecutorService;

/**
 * Grade visual para escolher a imagem de fundo da tela inicial, filtrada automaticamente pelos
 * temas escuros ou claros conforme o modo ativo (com abas para alternar e já deixar configurado
 * o outro modo também).
 */
public final class WallpaperPickerDialog {
    private WallpaperPickerDialog() {
    }

    private static final int COLUMNS_LAND = 3;
    private static final int COLUMNS_PORT = 2;
    private static final int THUMB_W = 280;
    private static final int THUMB_H = 124;
    private static final int GAP = 16;

    public static Dialog show(final Activity activity, final ExecutorService loader, final Runnable onPicked) {
        final Dialog d = new Dialog(activity, R.style.OverlayDialog);
        final boolean portrait = Ui.isPortrait(activity);
        final int columns = portrait ? COLUMNS_PORT : COLUMNS_LAND;
        final int panelWidth = 56 + columns * THUMB_W + (columns - 1) * GAP;

        FrameLayout root = new FrameLayout(activity);
        root.setOnClickListener(v -> d.dismiss());

        LinearLayout panel = new LinearLayout(activity);
        panel.setOrientation(LinearLayout.VERTICAL);
        ThemeDrawables.setBackground(panel, R.drawable.panel);
        panel.setClickable(true);
        panel.setPadding(dp(activity, 28), dp(activity, 20), dp(activity, 28), dp(activity, 20));
        root.addView(panel, new FrameLayout.LayoutParams(
            dp(activity, panelWidth), ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER));

        // Cabeçalho: título à esquerda e filtro Escuro / Claro à direita.
        LinearLayout header = new LinearLayout(activity);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        panel.addView(header, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout titles = new LinearLayout(activity);
        titles.setOrientation(LinearLayout.VERTICAL);
        header.addView(titles, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView title = new TextView(activity);
        title.setText(R.string.settings_wallpaper);
        title.setTextColor(Ui.TEXT);
        title.setTextSize(26);
        title.setTypeface(Ui.semiBold(activity));
        titles.addView(title);

        final TextView subtitle = new TextView(activity);
        subtitle.setTextColor(Ui.TEXT_MUTED);
        subtitle.setTextSize(17);
        subtitle.setTypeface(Ui.regular(activity));
        subtitle.setPadding(0, dp(activity, 3), dp(activity, 12), 0);
        titles.addView(subtitle);

        final TextView tabDark = tabButton(activity, activity.getString(R.string.settings_wallpaper_mode_dark));
        final TextView tabLight = tabButton(activity, activity.getString(R.string.settings_wallpaper_mode_light));
        header.addView(tabDark);
        LinearLayout.LayoutParams lightLp = (LinearLayout.LayoutParams) tabLight.getLayoutParams();
        lightLp.leftMargin = dp(activity, 10);
        header.addView(tabLight, lightLp);

        final ScrollView scroll = new ScrollView(activity);
        LinearLayout.LayoutParams scrollLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(activity, portrait ? 560 : 410));
        scrollLp.topMargin = dp(activity, 14);
        panel.addView(scroll, scrollLp);

        final LinearLayout grid = new LinearLayout(activity);
        grid.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(grid);

        LinearLayout footer = new LinearLayout(activity);
        footer.setGravity(Gravity.RIGHT);
        footer.setPadding(0, dp(activity, 14), 0, 0);
        panel.addView(footer, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView cancel = (TextView) activity.getLayoutInflater().inflate(R.layout.option_button, footer, false);
        cancel.setText(R.string.settings_home_cancel);
        cancel.setTypeface(Ui.medium(activity));
        cancel.setOnClickListener(v -> d.dismiss());
        footer.addView(cancel);

        final boolean[] showingDark = {LauncherConfig.darkMode(activity)};
        final int[] gen = {0};

        final Runnable rebuild = () -> {
            final boolean dark = showingDark[0];
            final int currentGen = ++gen[0];
            tabDark.setActivated(dark);
            tabLight.setActivated(!dark);
            tabDark.setTextColor(dark ? Ui.TEXT : Ui.TEXT_MUTED);
            tabLight.setTextColor(!dark ? Ui.TEXT : Ui.TEXT_MUTED);
            subtitle.setText(dark ? R.string.settings_wallpaper_hint_dark : R.string.settings_wallpaper_hint_light);

            grid.removeAllViews();
            scroll.scrollTo(0, 0);

            int selected = dark ? LauncherConfig.homeWallpaperDark(activity)
                : LauncherConfig.homeWallpaperLight(activity);
            int total = HomeWallpaper.count(dark) + 1; // 0 = sem imagem + 1..COUNT

            LinearLayout row = null;
            for (int i = 0; i < total; i++) {
                if (i % columns == 0) {
                    row = new LinearLayout(activity);
                    LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                    if (i > 0) rowLp.topMargin = dp(activity, GAP);
                    grid.addView(row, rowLp);
                }
                View cell = buildCell(activity, d, loader, dark, i, i == selected, currentGen, gen, onPicked);
                LinearLayout.LayoutParams cellLp = new LinearLayout.LayoutParams(
                    dp(activity, THUMB_W), ViewGroup.LayoutParams.WRAP_CONTENT);
                if (i % columns > 0) cellLp.leftMargin = dp(activity, GAP);
                row.addView(cell, cellLp);
            }
            Touch.install(grid);
        };

        tabDark.setOnClickListener(v -> {
            if (!showingDark[0]) {
                showingDark[0] = true;
                rebuild.run();
            }
        });
        tabLight.setOnClickListener(v -> {
            if (showingDark[0]) {
                showingDark[0] = false;
                rebuild.run();
            }
        });

        rebuild.run();

        d.setContentView(root);
        d.getWindow().addFlags(WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
            | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS);
        Ui.hideSystemBars(d.getWindow());
        d.show();
        Touch.install(root);
        return d;
    }

    private static View buildCell(final Activity activity, final Dialog d, final ExecutorService loader,
                                  final boolean dark, final int index, boolean selected,
                                  final int cellGen, final int[] activeGen, final Runnable onPicked) {
        LinearLayout cell = new LinearLayout(activity);
        cell.setOrientation(LinearLayout.VERTICAL);
        cell.setClickable(true);
        cell.setOnClickListener(v -> {
            if (dark) {
                LauncherConfig.setHomeWallpaperDark(activity, index);
            } else {
                LauncherConfig.setHomeWallpaperLight(activity, index);
            }
            d.dismiss();
            if (onPicked != null) onPicked.run();
        });

        FrameLayout frame = new FrameLayout(activity);
        ThemeDrawables.setBackground(frame, selected ? R.drawable.pill : R.drawable.art_frame);
        frame.setActivated(selected);
        int pad = dp(activity, selected ? 3 : 1);
        frame.setPadding(pad, pad, pad, pad);

        if (index == 0) {
            TextView solid = new TextView(activity);
            solid.setBackgroundColor(dark ? 0xFF090A0C : 0xFFF2F4F7);
            solid.setText(R.string.settings_wallpaper_none);
            solid.setTextColor(dark ? 0xFF9AA0A8 : 0xFF4A5058);
            solid.setTextSize(18);
            solid.setTypeface(Ui.medium(activity));
            solid.setGravity(Gravity.CENTER);
            frame.addView(solid, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        } else {
            final ImageView image = new ImageView(activity);
            image.setScaleType(ImageView.ScaleType.CENTER_CROP);
            image.setBackgroundColor(dark ? 0xFF0B0E13 : 0xFFE6EAF0);
            frame.addView(image, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

            final int w = dp(activity, THUMB_W);
            final int h = dp(activity, THUMB_H);
            try {
                loader.execute(() -> {
                    final Bitmap bmp = HomeWallpaper.load(activity, dark, index, w, h);
                    activity.runOnUiThread(() -> {
                        if (activity.isFinishing() || !d.isShowing() || cellGen != activeGen[0]) return;
                        if (bmp != null) image.setImageBitmap(bmp);
                    });
                });
            } catch (Exception ignored) {
            }
        }
        cell.addView(frame, new LinearLayout.LayoutParams(dp(activity, THUMB_W), dp(activity, THUMB_H)));

        TextView label = new TextView(activity);
        String name = index == 0 ? activity.getString(R.string.settings_wallpaper_none)
            : activity.getString(R.string.settings_wallpaper_item, index);
        if (selected) name = name + "  " + activity.getString(R.string.settings_check_mark);
        label.setText(name);
        label.setTextColor(selected ? Ui.TEXT : Ui.TEXT_MUTED);
        label.setTextSize(15);
        label.setTypeface(selected ? Ui.semiBold(activity) : Ui.regular(activity));
        label.setSingleLine(true);
        label.setEllipsize(TextUtils.TruncateAt.END);
        label.setPadding(0, dp(activity, 5), 0, 0);
        cell.addView(label);

        return cell;
    }

    private static TextView tabButton(Activity activity, String text) {
        TextView b = new TextView(activity);
        ThemeDrawables.setBackground(b, R.drawable.pill);
        b.setText(text);
        b.setTextSize(18);
        b.setTypeface(Ui.medium(activity));
        b.setGravity(Gravity.CENTER);
        int hPad = dp(activity, 18);
        b.setPadding(hPad, 0, hPad, 0);
        b.setLayoutParams(new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, dp(activity, 48)));
        return b;
    }

    public static String summary(Activity activity) {
        boolean dark = LauncherConfig.darkMode(activity);
        int idx = HomeWallpaper.current(activity);
        String mode = activity.getString(dark ? R.string.settings_wallpaper_mode_dark
            : R.string.settings_wallpaper_mode_light);
        String item = idx <= 0 ? activity.getString(R.string.settings_wallpaper_none)
            : activity.getString(R.string.settings_wallpaper_item, idx);
        return mode + " · " + item;
    }

    private static int dp(Activity a, float v) {
        return Math.round(Ui.dp(a, v));
    }
}
