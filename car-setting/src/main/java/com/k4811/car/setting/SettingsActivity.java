package com.k4811.car.setting;

import android.app.Activity;
import android.app.Dialog;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.Typeface;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import com.k4811.common.Apps;
import com.k4811.common.audio.AudioGains;
import com.k4811.car.setting.audio.AudioPanel;
import com.k4811.car.setting.home.AppCatalog;
import com.k4811.common.config.LauncherConfig;
import com.k4811.common.home.HomeImage;
import com.k4811.common.system.BottomBar;
import com.k4811.common.system.CrashLog;
import com.k4811.common.system.DevMode;
import com.k4811.common.system.ExternalApps;
import com.k4811.common.system.NwdSettings;
import com.k4811.car.setting.system.PlatformCompat;
import com.k4811.common.system.SystemProps;
import com.k4811.common.ui.BootSplash;
import com.k4811.common.ui.IconView;
import com.k4811.common.ui.Palette;
import com.k4811.car.setting.ui.InputDialog;
import com.k4811.car.setting.ui.OptionList;
import com.k4811.car.setting.ui.ThemeSwatches;
import com.k4811.car.setting.ui.WallpaperPickerDialog;
import com.k4811.common.ui.Touch;
import com.k4811.common.ui.Ui;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Configurações abertas pela engrenagem. Opções da suíte (conexões, idioma, aparência, home, dock,
 * assistências de navegação/câmera de ré, tela, som e sistema) mais um atalho para o Config.
 * Veículo de fábrica quando disponível.
 */
public class SettingsActivity extends Activity {

    private static final String ADVANCED_PASSWORD = "1234";
    private static final String KEY_FACTORY_FEATURE = "factory_feature";
    private static final String ACTION_BACKCAR_SETUP = "com.android.action_update_backcar_setup";

    private static final int PANEL_MAIN = 0;
    private static final int PANEL_CUSTOMIZE = 1;
    private static final int PANEL_ASSISTS = 2;
    private static final int PANEL_SYSTEM = 3;
    private static final int PANEL_AUDIO = 4;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final ExecutorService loader = Executors.newSingleThreadExecutor();
    private final LinearLayout[] panels = new LinearLayout[5];
    private final TextView[] tabs = new TextView[5];
    private List<AppCatalog.Entry> navApps = new ArrayList<>();
    private AudioPanel audio;
    private OptionList list;
    private OptionList.Row navAppRow;
    private OptionList.Row wallpaperRow;
    private OptionList.Row customLogoRow;
    private OptionList.Row defaultLauncherRow;
    private int activePanel = PANEL_MAIN;
    private Dialog dialog;

    private final android.database.ContentObserver observer = new android.database.ContentObserver(handler) {
        @Override
        public void onChange(boolean selfChange) {
            handler.removeCallbacks(rerender);
            handler.postDelayed(rerender, 200);
        }
    };
    private final Runnable rerender = this::renderAll;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        Ui.applyDesignDensity(this);
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_settings);
        Ui.applyFont(findViewById(R.id.settings_root));
        ((TextView) findViewById(R.id.settings_title)).setTypeface(Ui.semiBold(this));
        IconView back = (IconView) findViewById(R.id.settings_back);
        back.set(IconView.Icon.CHEVRON_LEFT, IconView.Style.NONE);
        back.setOnClickListener(v -> finish());

        LinearLayout content = (LinearLayout) findViewById(R.id.settings_content);
        for (int i = 0; i < panels.length; i++) {
            panels[i] = new LinearLayout(this);
            panels[i].setOrientation(LinearLayout.VERTICAL);
            content.addView(panels[i]);
        }
        list = new OptionList(this, panels[PANEL_MAIN]);
        showCompatAlert();
        buildConnections();
        buildLanguage();
        buildMainHome();

        list.into(panels[PANEL_CUSTOMIZE]);
        buildAppearance();
        buildCarBrand();
        buildHomeScreen();

        list.into(panels[PANEL_ASSISTS]);
        buildNavigation();
        buildReverseCamera();

        list.into(panels[PANEL_SYSTEM]);
        buildScreenAndSound();
        buildDevice();
        buildAbout();
        showLastCrash();

        if (AudioGains.ENABLED) {
            list.into(panels[PANEL_AUDIO]);
            audio = new AudioPanel(this, list);
            audio.build();
        }
        list.setAfterRender(this::refreshDynamicSubtitles);
        renderAll();
        setUpTabs();

        getContentResolver().registerContentObserver(Settings.System.CONTENT_URI, true, observer);
        Touch.install(findViewById(android.R.id.content));
    }

    private void renderAll() {
        if (!isFinishing()) list.renderAll();
    }

    private void refreshDynamicSubtitles() {
        if (navAppRow != null) {
            String pkg = ExternalApps.resolveNavigationPackage(this);
            String name = appLabel(pkg);
            navAppRow.setSubtitle(name != null ? name : getString(R.string.settings_nav_app_hint));
        }
        if (wallpaperRow != null) {
            wallpaperRow.setSubtitle(WallpaperPickerDialog.summary(this));
        }
        if (customLogoRow != null) {
            String path = LauncherConfig.bootLogoImage(this);
            File f = path == null ? null : new File(path);
            customLogoRow.setSubtitle(f != null && f.isFile()
                ? HomeImage.displayName(f) : getString(R.string.settings_home_no_image));
        }
        if (defaultLauncherRow != null && nwd()) {
            String cur = SystemProps.get(SystemProps.PROP_DEFAULT_LAUNCHER, "").trim();
            String shown = cur.isEmpty() ? getString(R.string.settings_launcher_unset)
                : LauncherConfig.ORIGINAL_LAUNCHER.equals(cur) ? getString(R.string.settings_launcher_original)
                : Apps.LAUNCHER.equals(cur) ? "K4811" : cur;
            defaultLauncherRow.setSubtitle(getString(R.string.settings_launcher_current, shown));
        }
    }

    private String appLabel(String pkg) {
        if (pkg == null || pkg.isEmpty()) return null;
        try {
            PackageManager pm = getPackageManager();
            ApplicationInfo info = pm.getApplicationInfo(pkg, 0);
            CharSequence label = pm.getApplicationLabel(info);
            return label == null ? pkg : label.toString().trim();
        } catch (Exception e) {
            return null;
        }
    }

    private void setUpTabs() {
        findViewById(R.id.settings_sidebar).setVisibility(View.VISIBLE);
        int[] ids = {
            R.id.settings_tab_main,
            R.id.settings_tab_customize,
            R.id.settings_tab_assists,
            R.id.settings_tab_system,
            R.id.settings_tab_audio
        };
        for (int i = 0; i < tabs.length; i++) {
            int panel = i;
            tabs[i] = (TextView) findViewById(ids[i]);
            tabs[i].setVisibility(View.VISIBLE);
            tabs[i].setTypeface(Ui.medium(this));
            tabs[i].setOnClickListener(v -> showPanel(panel));
        }
        tabs[PANEL_AUDIO].setVisibility(AudioGains.ENABLED ? View.VISIBLE : View.GONE);
        TextView advanced = (TextView) findViewById(R.id.settings_tab_advanced);
        advanced.setVisibility(DevMode.enabled() ? View.VISIBLE : View.GONE);
        advanced.setTypeface(Ui.medium(this));
        advanced.setOnClickListener(v -> askAdvancedPassword());
        TextView carSettings = (TextView) findViewById(R.id.settings_tab_car_settings);
        carSettings.setVisibility(ExternalApps.installed(this, ExternalApps.PKG_CAR_SETTING)
            ? View.VISIBLE : View.GONE);
        carSettings.setTypeface(Ui.medium(this));
        carSettings.setOnClickListener(v -> ExternalApps.openCarSettings(this, null));
        int initial = getIntent() != null ? getIntent().getIntExtra("panel", PANEL_MAIN) : PANEL_MAIN;
        if (initial < 0 || initial >= panels.length || tabs[initial].getVisibility() != View.VISIBLE) {
            initial = PANEL_MAIN;
        }
        showPanel(initial);
    }

    private void showPanel(int panel) {
        activePanel = panel;
        for (int i = 0; i < panels.length; i++) {
            panels[i].setVisibility(i == panel ? View.VISIBLE : View.GONE);
            tabs[i].setActivated(i == panel);
        }
        findViewById(R.id.settings_scroll).scrollTo(0, 0);
        Touch.fadeIn(panels[panel]);
    }

    private void showCompatAlert() {
        PlatformCompat.Verdict v = PlatformCompat.verdict(this);
        String text = PlatformCompat.alert(this, v);
        TextView alert = (TextView) findViewById(R.id.settings_alert);
        if (text == null) return;
        alert.setText(text);
        alert.setTextColor(v == PlatformCompat.Verdict.UNTESTED ? Ui.WARNING : Ui.DANGER);
        alert.setVisibility(View.VISIBLE);
    }

    // ------------------------------------------------------------------ main

    private void buildConnections() {
        String open = getString(R.string.settings_open);
        list.section(getString(R.string.settings_connections_section));
        list.action(getString(R.string.settings_wifi), getString(R.string.settings_wifi_hint),
            open, () -> ExternalApps.openWifiSettings(this));
        list.action(getString(R.string.settings_bluetooth), getString(R.string.settings_bluetooth_hint),
            open, () -> ExternalApps.openBluetoothSettings(this));
        list.action(getString(R.string.settings_carplay_auto), getString(R.string.settings_carplay_auto_hint),
            open, () -> ExternalApps.openZlink(this))
            .visibleWhen(() -> ExternalApps.hasZlink(this));
    }

    private void buildLanguage() {
        list.section(getString(R.string.settings_language_section));
        int[] values = new int[LauncherConfig.LANGUAGES.length];
        for (int i = 0; i < values.length; i++) values[i] = i;
        list.choice(getString(R.string.settings_language), getString(R.string.settings_language_hint),
            LauncherConfig.LANGUAGE_NAMES, values,
            () -> {
                String tag = LauncherConfig.language(this);
                for (int i = 0; i < LauncherConfig.LANGUAGES.length; i++) {
                    if (LauncherConfig.LANGUAGES[i].equals(tag)) return i;
                }
                return -1;
            },
            i -> {
                if (LauncherConfig.LANGUAGES[i].equals(LauncherConfig.language(this))) return;
                LauncherConfig.setLanguage(this, LauncherConfig.LANGUAGES[i]);
                restartScreens();
            }).local().help(getString(R.string.settings_help_language));
    }

    private void buildMainHome() {
        list.section(getString(R.string.settings_home_section));
        list.toggle(getString(R.string.settings_show_day_night),
            getString(R.string.settings_show_day_night_hint),
            () -> LauncherConfig.showDayNight(this),
            on -> LauncherConfig.setShowDayNight(this, on))
            .local().help(getString(R.string.settings_help_day_night));
        list.toggle(getString(R.string.settings_show_voltmeter),
            getString(R.string.settings_show_voltmeter_hint),
            () -> LauncherConfig.showVoltmeter(this),
            on -> LauncherConfig.setShowVoltmeter(this, on))
            .local().help(getString(R.string.settings_help_voltmeter));
        list.toggle(getString(R.string.settings_volume_overlay),
            getString(R.string.settings_volume_overlay_hint),
            () -> LauncherConfig.showVolumeOverlay(this),
            on -> LauncherConfig.setShowVolumeOverlay(this, on))
            .local().help(getString(R.string.settings_help_volume_overlay));
        String[] sides = {getString(R.string.settings_edge_menu_off), getString(R.string.settings_edge_menu_bottom),
            getString(R.string.settings_edge_menu_left), getString(R.string.settings_edge_menu_right)};
        list.choice(getString(R.string.settings_edge_menu), getString(R.string.settings_edge_menu_hint),
            sides, LauncherConfig.EDGE_MENU_SIDES,
            () -> LauncherConfig.edgeMenuSide(this),
            side -> LauncherConfig.setEdgeMenuSide(this, side))
            .local().help(getString(R.string.settings_help_edge_menu));
        int[] values = LauncherConfig.SCREEN_OFF_AFTER;
        String[] labels = new String[values.length];
        for (int i = 0; i < values.length; i++) {
            labels[i] = values[i] == 0 ? getString(R.string.settings_screen_off_never) : values[i] + " s";
        }
        list.choice(getString(R.string.settings_screen_off_after), getString(R.string.settings_screen_off_after_hint),
            labels, values,
            () -> LauncherConfig.screenOffAfter(this),
            seconds -> LauncherConfig.setScreenOffAfter(this, seconds))
            .local().help(getString(R.string.settings_help_screen_off_after));
    }

    // ------------------------------------------------------------------ customize

    private void buildAppearance() {
        list.section(getString(R.string.settings_appearance_section));
        list.toggle(getString(R.string.settings_dark_mode), getString(R.string.settings_dark_mode_hint),
            () -> LauncherConfig.darkMode(this),
            on -> {
                if (on == LauncherConfig.darkMode(this)) return;
                LauncherConfig.setDarkMode(this, on);
                restartScreens();
            }).local().help(getString(R.string.settings_help_dark_mode));
        int theme = LauncherConfig.theme(this);
        list.custom(getString(R.string.settings_theme_color), getString(R.string.settings_theme_color_hint),
            new ThemeSwatches(this, theme, this::pickTheme))
            .help(getString(R.string.settings_help_theme_color));
        wallpaperRow = list.action(getString(R.string.settings_wallpaper),
            WallpaperPickerDialog.summary(this),
            getString(R.string.settings_choose), this::pickWallpaper)
            .help(getString(R.string.settings_help_wallpaper));
        int[] values = new int[LauncherConfig.FONTS.length];
        for (int i = 0; i < values.length; i++) values[i] = i;
        list.choice(getString(R.string.settings_font), getString(R.string.settings_font_hint),
            LauncherConfig.FONT_NAMES, values,
            () -> {
                String id = LauncherConfig.font(this);
                for (int i = 0; i < LauncherConfig.FONTS.length; i++) {
                    if (LauncherConfig.FONTS[i].equals(id)) return i;
                }
                return -1;
            },
            i -> {
                if (LauncherConfig.FONTS[i].equals(LauncherConfig.font(this))) return;
                LauncherConfig.setFont(this, LauncherConfig.FONTS[i]);
                restartScreens();
            }).local().help(getString(R.string.settings_help_font));
    }

    private void pickTheme(int theme) {
        if (theme == LauncherConfig.theme(this)) return;
        LauncherConfig.setTheme(this, theme);
        restartScreens();
    }

    private void pickWallpaper() {
        if (dialog != null) dialog.dismiss();
        dialog = WallpaperPickerDialog.show(this, loader, this::renderAll);
    }

    private void restartScreens() {
        Ui.applyLanguage(this);
        Intent again = new Intent(this, SettingsActivity.class);
        again.putExtra("panel", activePanel);
        again.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(again);
        finish();
        overridePendingTransition(0, 0);
    }

    private void buildCarBrand() {
        list.section(getString(R.string.settings_brand_section));
        OptionList.Row preset = list.plain(getString(R.string.settings_brand_preset),
            getString(R.string.settings_brand_preset_hint));
        preset.addButton(getString(R.string.settings_boot_logo_chevrolet),
            () -> applyBrandPreset(LauncherConfig.BOOT_LOGO_CHEVROLET, Palette.THEME_CHEVY_GOLD));
        preset.addButton(getString(R.string.settings_boot_logo_volkswagen),
            () -> applyBrandPreset(LauncherConfig.BOOT_LOGO_VOLKSWAGEN, Palette.THEME_VW_ICE));

        String[] logoLabels = {
            getString(R.string.settings_boot_logo_off),
            getString(R.string.settings_boot_logo_chevrolet),
            getString(R.string.settings_boot_logo_volkswagen),
            getString(R.string.settings_boot_logo_custom),
        };
        list.choice(getString(R.string.settings_boot_logo), getString(R.string.settings_boot_logo_hint),
            logoLabels, LauncherConfig.BOOT_LOGOS,
            () -> LauncherConfig.bootLogo(this),
            logo -> LauncherConfig.setBootLogo(this, logo)).local();

        customLogoRow = list.action(getString(R.string.settings_boot_logo_pick),
            getString(R.string.settings_home_no_image),
            getString(R.string.settings_choose), this::pickCustomLogoImage)
            .visibleWhen(() -> LauncherConfig.bootLogo(this) == LauncherConfig.BOOT_LOGO_CUSTOM);

        int[] durValues = LauncherConfig.BOOT_LOGO_DURATIONS;
        String[] durLabels = new String[durValues.length];
        for (int i = 0; i < durValues.length; i++) durLabels[i] = durValues[i] + " s";
        list.choice(getString(R.string.settings_boot_logo_duration), getString(R.string.settings_boot_logo_duration_hint),
            durLabels, durValues,
            () -> LauncherConfig.bootLogoSeconds(this),
            sec -> LauncherConfig.setBootLogoSeconds(this, sec))
            .local()
            .visibleWhen(() -> LauncherConfig.bootLogo(this) != LauncherConfig.BOOT_LOGO_OFF);

        list.action(getString(R.string.settings_boot_logo_preview), getString(R.string.settings_boot_logo_preview_hint),
            getString(R.string.settings_open), () -> BootSplash.showIfConfigured(this))
            .visibleWhen(() -> LauncherConfig.bootLogo(this) != LauncherConfig.BOOT_LOGO_OFF);
    }

    private void applyBrandPreset(int logo, int theme) {
        LauncherConfig.setBootLogo(this, logo);
        LauncherConfig.setDarkMode(this, true);
        LauncherConfig.setTheme(this, theme);
        restartScreens();
    }

    private void pickCustomLogoImage() {
        loader.execute(() -> {
            final List<File> files = HomeImage.list();
            handler.post(() -> {
                if (isFinishing()) return;
                if (files.isEmpty()) {
                    List<File> roots = HomeImage.roots();
                    String where = roots.isEmpty() ? "K4811/" : roots.get(roots.size() - 1).getAbsolutePath();
                    Toast.makeText(this, getString(R.string.settings_home_images_empty, where),
                        Toast.LENGTH_LONG).show();
                    return;
                }
                String current = LauncherConfig.bootLogoImage(this);
                String[] labels = new String[files.size()];
                int selected = -1;
                for (int i = 0; i < files.size(); i++) {
                    File f = files.get(i);
                    labels[i] = HomeImage.displayName(f);
                    if (f.getAbsolutePath().equals(current)) selected = i;
                }
                list.showChoices(getString(R.string.settings_boot_logo_pick), labels, null, selected, i -> {
                    LauncherConfig.setBootLogoImage(this, files.get(i).getAbsolutePath());
                    renderAll();
                });
            });
        });
    }

    private void buildHomeScreen() {
        list.section(getString(R.string.settings_home_section));
        list.action(getString(R.string.settings_customize_home), getString(R.string.settings_customize_home_hint),
            getString(R.string.settings_open), () -> startActivity(new Intent(this, HomeSettingsActivity.class)))
            .help(getString(R.string.settings_help_customize_home));
        list.action(getString(R.string.settings_customize_dock), getString(R.string.settings_customize_dock_hint),
            getString(R.string.settings_open), () -> startActivity(new Intent(this, DockSettingsActivity.class)))
            .help(getString(R.string.settings_help_customize_dock));
    }

    // ------------------------------------------------------------------ assists (navigation & reverse camera)

    private void buildNavigation() {
        list.section(getString(R.string.settings_nav_section));
        navAppRow = list.action(getString(R.string.settings_nav_app),
            getString(R.string.settings_nav_app_hint),
            getString(R.string.settings_choose), this::pickNavigationApp);
        list.action(getString(R.string.settings_open_nav), getString(R.string.settings_open_nav_hint),
            getString(R.string.settings_open), () -> ExternalApps.openNavigation(this));
        list.toggle(getString(R.string.settings_nav_ducking), getString(R.string.settings_nav_ducking_hint),
            () -> NwdSettings.has(this, "mcu_gps_prompt_volume_way")
                ? NwdSettings.getInt(this, "mcu_gps_prompt_volume_way", 1) == 1 : null,
            on -> NwdSettings.setGpsPromptVolumeWay(on ? 1 : 2));
        list.stepper(getString(R.string.settings_duck_amount), getString(R.string.settings_duck_amount_hint),
            () -> 0, () -> 10,
            () -> NwdSettings.has(this, "mcu_mixed_ratio") ? NwdSettings.getInt(this, "mcu_mixed_ratio", 5) : null,
            NwdSettings::setMixedRatio,
            String::valueOf);
    }

    private void pickNavigationApp() {
        final int iconPx = Math.round(Ui.dp(this, 44));
        loader.execute(() -> {
            final List<AppCatalog.Entry> loaded = AppCatalog.load(getApplicationContext(), iconPx);
            handler.post(() -> {
                if (isFinishing()) {
                    AppCatalog.recycle(loaded);
                    return;
                }
                AppCatalog.recycle(navApps);
                navApps = loaded;
                if (loaded.isEmpty()) return;
                String currentPkg = ExternalApps.resolveNavigationPackage(this);
                String[] labels = new String[loaded.size()];
                Bitmap[] icons = new Bitmap[loaded.size()];
                int selected = -1;
                for (int i = 0; i < loaded.size(); i++) {
                    AppCatalog.Entry e = loaded.get(i);
                    labels[i] = e.label;
                    icons[i] = e.icon;
                    if (e.packageName.equals(currentPkg)) selected = i;
                }
                list.showChoices(getString(R.string.settings_nav_app), labels, icons, selected, index -> {
                    AppCatalog.Entry chosen = loaded.get(index);
                    LauncherConfig.setNavPackage(this, chosen.packageName);
                    NwdSettings.putString(this, "navigation_packagename", chosen.packageName);
                    NwdSettings.putString(this, "navigation_classname", chosen.className);
                    NwdSettings.putString(this, "navigation_appname", chosen.label);
                    renderAll();
                });
            });
        });
    }

    private void buildReverseCamera() {
        list.section(getString(R.string.settings_reverse_section));
        list.action(getString(R.string.settings_open_camera), getString(R.string.settings_open_camera_hint),
            getString(R.string.settings_open), () -> ExternalApps.openCamera(this))
            .visibleWhen(() -> ExternalApps.hasCamera(this));
        list.toggle(getString(R.string.settings_reverse_mute), getString(R.string.settings_reverse_mute_hint),
            () -> {
                Boolean keep = NwdSettings.systemBit(this, NwdSettings.BIT_REVERSE_KEEP_SOUND);
                return keep == null ? null : !keep;
            },
            mute -> NwdSettings.setSystemFeature(NwdSettings.FEATURE_REVERSE_KEEP_SOUND, mute ? 0 : 1));
        list.toggle(getString(R.string.settings_reverse_mirror), getString(R.string.settings_reverse_mirror_hint),
            () -> NwdSettings.systemBit(this, NwdSettings.BIT_MIRROR_REVERSE),
            on -> NwdSettings.setSystemFeature(NwdSettings.FEATURE_MIRROR_REVERSE, on ? 1 : 0));
        backcarToggle(getString(R.string.adv_backcar_track), "factory_backcar_track_switch");
        backcarToggle(getString(R.string.adv_backcar_assist), "factory_backcar_assist_line_switch");
    }

    private void backcarToggle(String title, String key) {
        list.toggle(title, getString(R.string.adv_backcar_sub),
            () -> NwdSettings.has(this, key) ? NwdSettings.getInt(this, key, 0) == 1 : null,
            on -> {
                NwdSettings.putInt(this, key, on ? 1 : 0);
                sendBroadcast(new Intent(ACTION_BACKCAR_SETUP));
            });
    }

    // ------------------------------------------------------------------ system (display, sound, device, about)

    private void buildScreenAndSound() {
        String open = getString(R.string.settings_open);
        list.section(getString(R.string.settings_screen_section));
        list.stepper(getString(R.string.settings_brightness), null,
            () -> 1, () -> 10,
            this::readBrightnessStep,
            this::writeBrightnessStep,
            v -> (v * 10) + "%").local();
        list.toggle(getString(R.string.settings_dim_headlights), getString(R.string.settings_dim_headlights_hint),
            () -> NwdSettings.systemBit(this, NwdSettings.BIT_ILL_DIMMER),
            on -> NwdSettings.setSystemFeature(NwdSettings.FEATURE_ILL_DIMMER, on ? 1 : 0));
        list.action(getString(R.string.settings_android_display), getString(R.string.settings_android_display_hint),
            open, () -> ExternalApps.openDisplaySettings(this));

        list.section(getString(R.string.settings_sound_section));
        list.action(getString(R.string.settings_android_sound), getString(R.string.settings_android_sound_hint),
            open, () -> ExternalApps.openEq(this));
        list.toggle(getString(R.string.settings_beep), getString(R.string.settings_beep_hint),
            () -> {
                Boolean nwdBeep = NwdSettings.systemBit(this, NwdSettings.BIT_BEEP);
                if (nwdBeep != null) return nwdBeep;
                return Settings.System.getInt(getContentResolver(), Settings.System.SOUND_EFFECTS_ENABLED, 0) != 0;
            },
            on -> {
                if (NwdSettings.systemBit(this, NwdSettings.BIT_BEEP) != null) {
                    NwdSettings.setSystemFeature(NwdSettings.FEATURE_BEEP, on ? 1 : 0);
                } else {
                    NwdSettings.putInt(this, Settings.System.SOUND_EFFECTS_ENABLED, on ? 1 : 0);
                }
            }).local();
        list.stepper(getString(R.string.settings_startup_volume), getString(R.string.settings_startup_volume_hint),
            () -> 1, () -> 30,
            () -> NwdSettings.has(this, "mcu_default_volume") ? NwdSettings.getInt(this, "mcu_default_volume", 10) : null,
            NwdSettings::setDefaultVolume,
            String::valueOf);
    }

    private Integer readBrightnessStep() {
        try {
            int raw = Settings.System.getInt(getContentResolver(), Settings.System.SCREEN_BRIGHTNESS, 180);
            int step = Math.round(raw * 10f / 255f);
            return Math.max(1, Math.min(10, step));
        } catch (Exception e) {
            return 7;
        }
    }

    private void writeBrightnessStep(int step) {
        int clamped = Math.max(1, Math.min(10, step));
        int raw = Math.round(clamped * 255f / 10f);
        try {
            Settings.System.putInt(getContentResolver(),
                Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL);
            Settings.System.putInt(getContentResolver(), Settings.System.SCREEN_BRIGHTNESS, raw);
        } catch (Exception ignored) {
        }
        if (nwd()) NwdSettings.setDayBackLight(clamped * 10);
    }

    private boolean nwd() {
        return NwdSettings.isInstalled(this);
    }

    private void buildDevice() {
        list.section(getString(R.string.settings_device_section));
        defaultLauncherRow = list.plain(getString(R.string.settings_default_launcher), null);
        defaultLauncherRow.addButton(getString(R.string.settings_use_ours), () -> setDefaultLauncher(true));
        if (nwd() && ExternalApps.installed(this, LauncherConfig.ORIGINAL_LAUNCHER)) {
            defaultLauncherRow.addButton(getString(R.string.settings_use_original), () -> setDefaultLauncher(false));
        }

        list.toggle(getString(R.string.settings_hide_bottom_bar), getString(R.string.settings_hide_bottom_bar_hint),
            () -> LauncherConfig.hideBottomBar(this),
            on -> BottomBar.setEnabled(this, on))
            .local()
            .visibleWhen(() -> BottomBar.available(this))
            .help(getString(R.string.settings_help_hide_bottom_bar));

        list.action(getString(R.string.settings_android_all), getString(R.string.settings_android_all_hint),
            getString(R.string.settings_open), () -> ExternalApps.openAndroidSettings(this));
    }

    private void setDefaultLauncher(boolean ours) {
        LauncherConfig.setAskDefaultLauncher(this, ours);
        if (nwd()) {
            String target = ours ? Apps.LAUNCHER : LauncherConfig.ORIGINAL_LAUNCHER;
            SystemProps.requestSet(this, SystemProps.PROP_DEFAULT_LAUNCHER, target);
            defaultLauncherRow.setNote(getString(R.string.settings_applying), false);
            handler.postDelayed(() -> {
                if (isFinishing()) return;
                String now = SystemProps.get(SystemProps.PROP_DEFAULT_LAUNCHER, "").trim();
                if (target.equals(now)) {
                    defaultLauncherRow.setNote(getString(R.string.settings_check_mark), false);
                } else {
                    defaultLauncherRow.setNote(getString(R.string.settings_system_not_applied,
                        "adb shell setprop " + SystemProps.PROP_DEFAULT_LAUNCHER + " " + target), true);
                }
                renderAll();
            }, OptionList.VERIFY_MS);
            return;
        }
        try {
            Intent home = new Intent(Intent.ACTION_MAIN);
            home.addCategory(Intent.CATEGORY_HOME);
            home.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(Intent.createChooser(home, getString(R.string.settings_default_launcher)));
        } catch (Exception e) {
            Toast.makeText(this, R.string.settings_not_applied, Toast.LENGTH_SHORT).show();
        }
    }

    private String yesNo(boolean v) {
        return getString(v ? R.string.settings_yes : R.string.settings_no);
    }

    private static String orDash(String s) {
        return s == null || s.trim().isEmpty() ? "—" : s.trim();
    }

    private void buildAbout() {
        list.section(getString(R.string.settings_about_section));
        list.info(getString(R.string.settings_compat), () -> PlatformCompat.label(this, PlatformCompat.verdict(this)));
        list.info("Firmware", () -> orDash(SystemProps.get(PlatformCompat.PROP_FIRMWARE, "")));
        list.info("Android", () -> Build.VERSION.RELEASE + " (API " + Build.VERSION.SDK_INT + ")");
        if (DevMode.enabled()) {
            list.info(getString(R.string.settings_nwd_platform), () -> getString(R.string.settings_platform_value,
                orDash(PlatformCompat.platform()), orDash(PlatformCompat.family())));
            list.info("SoC", () -> orDash(SystemProps.get(PlatformCompat.PROP_SOC, "")));
            list.info("DSP", () -> yesNo("1".equals(SystemProps.get("sys.nwd.hw.has.dsp", "").trim())));
            list.info(getString(R.string.settings_setting_service), () -> yesNo(nwd()));
            list.info(getString(R.string.settings_bt_service), () -> yesNo(PlatformCompat.hasBtService(this)));
            list.info(getString(R.string.settings_factory_features), this::factoryFeatures);
            list.info(getString(R.string.settings_reverse_camera), () -> orDash(SystemProps.get("persist.sys.nwd.hacamera.ctrl", ""))
                + " · " + orDash(SystemProps.get("persist.vendor.sensor.back.mode", "")));
            list.info(getString(R.string.settings_avm), () -> getString(ExternalApps.hasAvm(this)
                ? R.string.settings_installed : R.string.settings_not_installed));
        }
        list.info(getString(R.string.settings_locale_tz), () -> Locale.getDefault().toString() + " · " + TimeZone.getDefault().getID());
        list.info(getString(R.string.app_name), this::appVersion);
    }

    private String factoryFeatures() {
        if (!NwdSettings.has(this, KEY_FACTORY_FEATURE)) return "—";
        int f = NwdSettings.getInt(this, KEY_FACTORY_FEATURE, 0);
        StringBuilder sb = new StringBuilder();
        if ((f & 262144) != 0) sb.append("CarPlay, ");
        if ((f & 16) != 0) sb.append("360, ");
        if ((f & (512 | 1024 | 32768)) != 0) sb.append("DVR, ");
        if ((f & 8) != 0) sb.append("Phone Connected, ");
        return sb.length() == 0 ? getString(R.string.settings_none) : sb.substring(0, sb.length() - 2);
    }

    private String appVersion() {
        try {
            PackageInfo p = getPackageManager().getPackageInfo(getPackageName(), 0);
            return p.versionName + " (" + p.versionCode + ")";
        } catch (Exception e) {
            return "—";
        }
    }

    private void askAdvancedPassword() {
        if (dialog != null) dialog.dismiss();
        dialog = InputDialog.show(this, getString(R.string.settings_advanced), getString(R.string.settings_enter_password), "", true,
            getString(R.string.settings_sign_in),
            text -> {
                if (!ADVANCED_PASSWORD.equals(text.trim())) return getString(R.string.settings_wrong_password);
                startActivity(new Intent(this, AdvancedActivity.class));
                return null;
            });
    }

    private void showLastCrash() {
        String crash = CrashLog.read(this);
        View box = findViewById(R.id.crash_box);
        if (crash == null || !DevMode.enabled()) {
            box.setVisibility(View.GONE);
            return;
        }
        TextView text = (TextView) findViewById(R.id.crash_text);
        text.setTypeface(Typeface.MONOSPACE);
        text.setText(crash);
        box.setVisibility(View.VISIBLE);
        findViewById(R.id.crash_clear).setOnClickListener(v -> {
            CrashLog.clear(this);
            box.setVisibility(View.GONE);
        });
    }

    @Override
    protected void onDestroy() {
        getContentResolver().unregisterContentObserver(observer);
        handler.removeCallbacksAndMessages(null);
        loader.shutdownNow();
        AppCatalog.recycle(navApps);
        navApps.clear();
        list.release();
        if (audio != null) audio.release();
        if (dialog != null) dialog.dismiss();
        super.onDestroy();
    }

    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        Ui.applyDesignDensity(this);
    }

    @Override
    protected void onResume() {
        super.onResume();
        Ui.hideSystemBars(getWindow());
        renderAll();
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) Ui.hideSystemBars(getWindow());
    }
}
