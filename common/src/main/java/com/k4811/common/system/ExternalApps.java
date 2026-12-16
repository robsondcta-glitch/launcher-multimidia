package com.k4811.common.system;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.media.audiofx.AudioEffect;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.widget.Toast;

import com.k4811.common.Apps;
import com.k4811.common.R;
import com.k4811.common.config.LauncherConfig;

/**
 * Head-unit and multimedia apps launched by the suite, with hybrid support: uses NWD services and
 * suite apps first when present, and falls back to native head-unit apps or standard Android
 * actions on other Android head units.
 */
public final class ExternalApps {
    private ExternalApps() {
    }

    public static final String PKG_AUX = "com.nwd.auxin";
    public static final String PKG_VIDEO = "com.nwd.android.video.ui";
    public static final String PKG_AVM = "com.ivicar.avm";
    public static final String PKG_CARKIT_360 = "com.nwd.carkit360camera";
    public static final String PKG_CAR_SETTING = "com.android.car.setting";
    public static final String PKG_FACTORY = "com.nwd.factory.setting";
    /** Z-Link: wired/wireless CarPlay and Android Auto on NWD units. */
    public static final String PKG_ZLINK = "com.zjinnova.zlink";
    public static final String PKG_ZLINK5 = "com.zjinnova.zlink5";
    public static final String PKG_ANDROID_AUTO = "com.google.android.projection.gearhead";

    private static final String ACTION_BT_SERVICE = "com.bt.ACTION_START_SERVICE";

    private static final String[] RADIO_FALLBACKS = {
        "com.ts.main.radio", "com.syu.radio", "com.xyauto.radio", "com.tw.radio",
        "com.autochips.fmradio", "com.fyt.radio", "com.hzbhd.radio", "com.ankai.radio",
        "com.android.fmradio", "com.caf.fmradio", "com.mediatek.fmradio"
    };

    private static final String[] PHONE_FALLBACKS = {
        "com.ts.bt", "com.syu.bt", "com.xyauto.bt", "com.autochips.bluetooth",
        "com.tw.bt", "com.hzbhd.bt", "com.ankai.bluetooth", "com.android.dialer"
    };

    private static final String[] BT_MUSIC_FALLBACKS = {
        "com.syu.btmusic", "com.xyauto.btmusic", "com.autochips.btmusic",
        "com.ts.bt", "com.syu.bt", "com.xyauto.bt", "com.autochips.bluetooth", "com.hzbhd.bt"
    };

    private static final String[] EQ_FALLBACKS = {
        "com.ts.main.eq", "com.syu.eq", "com.xyauto.eq", "com.autochips.eq",
        "com.hzbhd.eq"
    };

    private static final String[] CARPLAY_PACKAGES = {
        PKG_ZLINK, PKG_ZLINK5,
        "com.dingwei.tlink", "com.thunk.tlink", "com.carlink.tlink", "com.zjinnova.tlink",
        "com.suding.speedplay", "com.carletter.car",
        "cn.manstep.phonemirrorBox", "com.carlinkit.autokit",
        "com.syu.carlink", "com.ts.carplay",
        "com.baony.avm.carplay", "net.easyconn", "gb.xxy.hr",
        PKG_ANDROID_AUTO
    };

    private static final String[] CAMERA_PACKAGES = {
        PKG_AVM, PKG_CARKIT_360,
        "com.nwd.camera.app", "com.ts.backcar", "com.ts.main.cmmb",
        "com.syu.camera360", "com.syu.av", "com.xyauto.backcar",
        "com.autochips.backcar", "com.autochips.av", "com.hzbhd.camera",
        "com.android.camera2", "com.android.camera"
    };

    private static final String[] VIDEO_PACKAGES = {
        PKG_VIDEO, "com.ts.main.video", "com.syu.video", "com.xyauto.video",
        "com.autochips.video", "org.videolan.vlc", "com.mxtech.videoplayer.ad"
    };

    private static final String[] AUX_PACKAGES = {
        PKG_AUX, "com.nwd.auxin.rear", "com.ts.main.avin", "com.syu.av", "com.autochips.av"
    };

    private static final String[] NAV_PACKAGES = {
        "com.google.android.apps.maps", "com.google.android.apps.mapslite",
        "com.waze", "com.here.app.maps", "net.osmand", "com.sygic.aura"
    };

    private static final String[] SPOTIFY_PACKAGES = {
        "com.spotify.music", "com.spotify.lite"
    };

    private static final String[] YOUTUBE_PACKAGES = {
        "com.google.android.youtube", "com.teamsmart.videomanager.tv",
        "app.revanced.android.youtube", "com.google.android.youtube.tv"
    };

    private static final String[] YT_MUSIC_PACKAGES = {
        "com.google.android.apps.youtube.music",
        "app.revanced.android.apps.youtube.music",
        "com.vanced.android.apps.youtube.music",
        "com.zionhuang.music", "it.vfsfitvnm.vimusic"
    };

    private static final String HOME_HORIZONTAL = ".home_horizontalActivity";
    private static final String ZLINK_MAIN = "com.zjinnova.android.zlink.features.main.MainActivity";
    private static final String AVM_MAIN = "com.ivicar.modules.main.view.MainNowadaActivity";
    private static final String AVM_SETTINGS = "com.ivicar.modules.setting.view.SettingActivity";
    private static final String AVM_CALIBRATE = "com.ivicar.modules.calibrate.view.CalibrateActivity";

    /** Opens the 360 without changing the view (extra_view = -1). Dynamic receiver: the AVM process must be alive. */
    private static final String ACTION_360_IN = "com.nwd.action.360.activity.in";
    private static final String EXTRA_VIEW = "extra_view";
    /** If the screen doesn't leave the foreground within this time, the broadcast was not handled. */
    private static final long AVM_FALLBACK_MS = 1200;

    /** Default factory menu password; {@code Settings.System nwd_factory_password} takes precedence. */
    private static final String FACTORY_PASSWORD = "1617";

    public static boolean installed(Context c, String pkg) {
        if (pkg == null || pkg.isEmpty()) return false;
        try {
            c.getPackageManager().getPackageInfo(pkg, 0);
            return true;
        } catch (PackageManager.NameNotFoundException e) {
            return false;
        }
    }

    public static String firstInstalled(Context c, String... pkgs) {
        for (String p : pkgs) {
            if (installed(c, p)) return p;
        }
        return null;
    }

    public static String firstLaunchable(Context c, String... pkgs) {
        PackageManager pm = c.getPackageManager();
        for (String p : pkgs) {
            if (installed(c, p)) {
                try {
                    if (pm.getLaunchIntentForPackage(p) != null) return p;
                } catch (Exception ignored) {
                }
            }
        }
        return null;
    }

    private static boolean launchFirstInstalled(Context c, String... pkgs) {
        for (String p : pkgs) {
            if (installed(c, p) && launchPackage(c, p)) return true;
        }
        return false;
    }

    public static boolean hasNwdRadioService(Context c) {
        try {
            return !c.getPackageManager().queryIntentServices(
                new Intent(NwdConstants.ACTION_RADIO_SERVICE), 0).isEmpty();
        } catch (Exception e) {
            return false;
        }
    }

    public static boolean hasNwdBtService(Context c) {
        try {
            return !c.getPackageManager().queryIntentServices(
                new Intent(ACTION_BT_SERVICE), 0).isEmpty();
        } catch (Exception e) {
            return false;
        }
    }

    public static boolean hasAux(Context c) {
        return firstInstalled(c, AUX_PACKAGES) != null;
    }

    public static boolean hasVideo(Context c) {
        return firstInstalled(c, VIDEO_PACKAGES) != null;
    }

    public static boolean hasZlink(Context c) {
        return firstInstalled(c, CARPLAY_PACKAGES) != null;
    }

    public static boolean hasAvm(Context c) {
        return installed(c, PKG_AVM);
    }

    public static boolean has360(Context c) {
        return hasAvm(c) || installed(c, PKG_CARKIT_360);
    }

    public static boolean hasCamera(Context c) {
        return firstInstalled(c, CAMERA_PACKAGES) != null;
    }

    public static boolean hasSpotify(Context c) {
        return firstInstalled(c, SPOTIFY_PACKAGES) != null;
    }

    public static boolean hasYoutube(Context c) {
        return firstInstalled(c, YOUTUBE_PACKAGES) != null;
    }

    public static boolean hasYoutubeMusic(Context c) {
        return firstInstalled(c, YT_MUSIC_PACKAGES) != null;
    }

    public static String resolveRadioPackage(Context c) {
        if (hasNwdRadioService(c) && installed(c, Apps.RADIO)) return Apps.RADIO;
        String nativeRadio = firstInstalled(c, RADIO_FALLBACKS);
        if (nativeRadio != null) return nativeRadio;
        return installed(c, Apps.RADIO) ? Apps.RADIO : null;
    }

    public static void openRadio(Context c) {
        String pkg = resolveRadioPackage(c);
        if (pkg != null && launchPackage(c, pkg)) return;
        Toast.makeText(c, c.getString(R.string.screen_app_missing, "Radio"), Toast.LENGTH_LONG).show();
    }

    public static String resolvePhonePackage(Context c) {
        if (hasNwdBtService(c) && installed(c, Apps.PHONE)) return Apps.PHONE;
        String nativePhone = firstInstalled(c, PHONE_FALLBACKS);
        if (nativePhone != null) return nativePhone;
        return installed(c, Apps.PHONE) ? Apps.PHONE : null;
    }

    public static void openPhone(Context c) {
        String pkg = resolvePhonePackage(c);
        if (pkg != null && launchPackage(c, pkg)) return;
        openBluetoothSettings(c);
    }

    public static String resolveBtMusicPackage(Context c) {
        if (hasNwdBtService(c) && installed(c, Apps.BT_MUSIC)) return Apps.BT_MUSIC;
        String nativeBt = firstInstalled(c, BT_MUSIC_FALLBACKS);
        if (nativeBt != null) return nativeBt;
        return installed(c, Apps.BT_MUSIC) ? Apps.BT_MUSIC : null;
    }

    public static void openBtMusic(Context c) {
        String pkg = resolveBtMusicPackage(c);
        if (pkg != null && launchPackage(c, pkg)) return;
        openBluetoothSettings(c);
    }

    public static String resolveEqPackage(Context c) {
        if (NwdSettings.isInstalled(c) && installed(c, Apps.EQ)) return Apps.EQ;
        String nativeEq = firstLaunchable(c, EQ_FALLBACKS);
        if (nativeEq != null) return nativeEq;
        return installed(c, Apps.EQ) ? Apps.EQ : null;
    }

    public static void openEq(Context c) {
        String pkg = resolveEqPackage(c);
        if (pkg != null && launchPackage(c, pkg)) return;
        if (c instanceof Activity) {
            try {
                Intent fx = new Intent(AudioEffect.ACTION_DISPLAY_AUDIO_EFFECT_CONTROL_PANEL);
                fx.putExtra(AudioEffect.EXTRA_PACKAGE_NAME, c.getPackageName());
                fx.putExtra(AudioEffect.EXTRA_AUDIO_SESSION, 0);
                fx.putExtra(AudioEffect.EXTRA_CONTENT_TYPE, AudioEffect.CONTENT_TYPE_MUSIC);
                if (fx.resolveActivity(c.getPackageManager()) != null) {
                    ((Activity) c).startActivityForResult(fx, 0);
                    return;
                }
            } catch (Exception ignored) {
            }
        }
        openSoundSettings(c);
    }

    public static void openAux(Context c) {
        if (installed(c, PKG_AUX)) {
            open(c, PKG_AUX, PKG_AUX + HOME_HORIZONTAL);
            return;
        }
        String pkg = firstInstalled(c, AUX_PACKAGES);
        if (pkg != null && launchPackage(c, pkg)) return;
        Toast.makeText(c, c.getString(R.string.adv_toast_app_missing, PKG_AUX), Toast.LENGTH_LONG).show();
    }

    public static void openVideo(Context c) {
        if (installed(c, PKG_VIDEO)) {
            open(c, PKG_VIDEO, PKG_VIDEO + HOME_HORIZONTAL);
            return;
        }
        String pkg = firstInstalled(c, VIDEO_PACKAGES);
        if (pkg != null && launchPackage(c, pkg)) return;
        Toast.makeText(c, c.getString(R.string.adv_toast_app_missing, PKG_VIDEO), Toast.LENGTH_LONG).show();
    }

    public static void openZlink(Context c) {
        if (installed(c, PKG_ZLINK)) {
            open(c, PKG_ZLINK, ZLINK_MAIN);
            return;
        }
        for (String pkg : CARPLAY_PACKAGES) {
            if (!installed(c, pkg)) continue;
            if (launchPackage(c, pkg)) return;
            if (PKG_ANDROID_AUTO.equals(pkg) && openAndroidAuto(c)) return;
        }
        Toast.makeText(c, c.getString(R.string.screen_app_missing, "CarPlay / Android Auto"), Toast.LENGTH_LONG).show();
    }

    /**
     * Android Auto on Android 10+ disables its LAUNCHER icon by default; fall back to its exported
     * phone-screen or connection settings activities.
     */
    private static boolean openAndroidAuto(Context c) {
        String[] actions = {
            "com.google.android.projection.gearhead.SETTINGS",
            Intent.ACTION_APPLICATION_PREFERENCES,
            "com.google.android.gearhead.LAUNCH_ANDROID_AUTO_PHONE"
        };
        for (String action : actions) {
            try {
                Intent i = new Intent(action);
                i.setPackage(PKG_ANDROID_AUTO);
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                if (i.resolveActivity(c.getPackageManager()) != null) {
                    c.startActivity(i);
                    return true;
                }
            } catch (Exception ignored) {
            }
        }
        return false;
    }

    /**
     * 360 / reverse camera: with the ivicar AVM, requests it via broadcast (opens on the last view).
     * Otherwise opens the installed 360, reverse or AV camera app on this head unit.
     */
    public static void open360(Activity from) {
        if (hasAvm(from)) {
            Intent in = new Intent(ACTION_360_IN);
            in.putExtra(EXTRA_VIEW, -1);
            from.sendBroadcast(in);
            new Handler(Looper.getMainLooper()).postDelayed(() -> {
                if (from.isFinishing() || !from.hasWindowFocus()) return;
                open(from, PKG_AVM, AVM_MAIN);
            }, AVM_FALLBACK_MS);
            return;
        }
        if (installed(from, PKG_CARKIT_360)) {
            open(from, PKG_CARKIT_360, PKG_CARKIT_360 + HOME_HORIZONTAL);
            return;
        }
        openCamera(from);
    }

    public static void openCamera(Context c) {
        if (c instanceof Activity && has360(c)) {
            open360((Activity) c);
            return;
        }
        String pkg = firstInstalled(c, CAMERA_PACKAGES);
        if (pkg != null && launchPackage(c, pkg)) return;
        Toast.makeText(c, c.getString(R.string.screen_app_missing, "Camera"), Toast.LENGTH_LONG).show();
    }

    public static String resolveNavigationPackage(Context c) {
        String chosen = LauncherConfig.navPackage(c);
        if (installed(c, chosen)) return chosen;
        String sys = NwdSettings.getString(c, "navigation_packagename");
        if (installed(c, sys)) return sys.trim();
        return firstInstalled(c, NAV_PACKAGES);
    }

    public static void openNavigation(Context c) {
        String pkg = resolveNavigationPackage(c);
        if (pkg != null && launchPackage(c, pkg)) return;
        try {
            Intent geo = new Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0"));
            geo.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            if (geo.resolveActivity(c.getPackageManager()) != null) {
                c.startActivity(geo);
                return;
            }
        } catch (Exception ignored) {
        }
        if (openUrl(c, "https://maps.google.com")) return;
        Toast.makeText(c, c.getString(R.string.screen_app_missing, "Google Maps"), Toast.LENGTH_LONG).show();
    }

    public static void openSpotify(Context c) {
        if (launchFirstInstalled(c, SPOTIFY_PACKAGES)) return;
        if (openUrl(c, "https://open.spotify.com")) return;
        Toast.makeText(c, c.getString(R.string.screen_app_missing, "Spotify"), Toast.LENGTH_LONG).show();
    }

    public static void openYoutube(Context c) {
        if (launchFirstInstalled(c, YOUTUBE_PACKAGES)) return;
        if (openUrl(c, "https://m.youtube.com")) return;
        Toast.makeText(c, c.getString(R.string.screen_app_missing, "YouTube"), Toast.LENGTH_LONG).show();
    }

    public static void openYoutubeMusic(Context c) {
        if (launchFirstInstalled(c, YT_MUSIC_PACKAGES)) return;
        if (openUrl(c, "https://music.youtube.com")) return;
        Toast.makeText(c, c.getString(R.string.screen_app_missing, "YouTube Music"), Toast.LENGTH_LONG).show();
    }

    public static void openWifiSettings(Context c) {
        if (!openSystemAction(c, Settings.ACTION_WIFI_SETTINGS)) openAndroidSettings(c);
    }

    public static void openBluetoothSettings(Context c) {
        if (!openSystemAction(c, Settings.ACTION_BLUETOOTH_SETTINGS)) openAndroidSettings(c);
    }

    public static void openDisplaySettings(Context c) {
        if (!openSystemAction(c, Settings.ACTION_DISPLAY_SETTINGS)) openAndroidSettings(c);
    }

    public static void openSoundSettings(Context c) {
        if (!openSystemAction(c, Settings.ACTION_SOUND_SETTINGS)) openAndroidSettings(c);
    }

    public static void open360Settings(Context c) {
        open(c, PKG_AVM, AVM_SETTINGS);
    }

    public static void open360Calibration(Context c) {
        open(c, PKG_AVM, AVM_CALIBRATE);
    }

    /**
     * Config. Veículo de fábrica. {@code page} (opcional) vai no extra ref0, ex.: setNaviPath.
     * Se o app original ({@link #PKG_CAR_SETTING}) não estiver instalado, abre o das configurações
     * da suíte ({@link Apps#SETTINGS}).
     */
    public static void openCarSettings(Context c, String page) {
        if (installed(c, PKG_CAR_SETTING)) {
            Intent i = component(PKG_CAR_SETTING, PKG_CAR_SETTING + HOME_HORIZONTAL);
            if (page != null) i.putExtra("ref0", page);
            start(c, i, PKG_CAR_SETTING);
            return;
        }
        start(c, component(Apps.SETTINGS, "com.k4811.car.setting.SettingsActivity"), Apps.SETTINGS);
    }

    public static void openFactoryMenu(Context c) {
        open(c, PKG_FACTORY, PKG_FACTORY + ".LoginActivity");
    }

    public static String factoryPassword(Context c) {
        String custom = Settings.System.getString(c.getContentResolver(), "nwd_factory_password");
        return custom == null || custom.trim().isEmpty() ? FACTORY_PASSWORD : custom.trim();
    }

    public static void openAndroidSettings(Context c) {
        if (openSystemAction(c, Settings.ACTION_SETTINGS)) return;
        open(c, "com.android.settings", "com.android.settings.Settings");
    }

    public static boolean launchPackage(Context c, String pkg) {
        if (pkg == null) return false;
        try {
            Intent launch = c.getPackageManager().getLaunchIntentForPackage(pkg);
            if (launch == null) return false;
            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            c.startActivity(launch);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    private static boolean openSystemAction(Context c, String action) {
        try {
            Intent i = new Intent(action);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            c.startActivity(i);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    private static boolean openUrl(Context c, String url) {
        try {
            Intent web = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
            web.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            if (web.resolveActivity(c.getPackageManager()) == null) return false;
            c.startActivity(web);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    /** Opens the Activity; if it isn't exported or doesn't exist, falls back to the package's launcher Activity. */
    private static void open(Context c, String pkg, String cls) {
        start(c, component(pkg, cls), pkg);
    }

    private static Intent component(String pkg, String cls) {
        Intent i = new Intent(Intent.ACTION_MAIN);
        i.setComponent(new ComponentName(pkg, cls));
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        return i;
    }

    private static void start(Context c, Intent i, String pkg) {
        try {
            c.startActivity(i);
            return;
        } catch (Exception ignored) {
            // Activity not exported (e.g. internal AVM screens) or missing on this head unit.
        }
        Intent launch = c.getPackageManager().getLaunchIntentForPackage(pkg);
        if (launch != null) {
            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            try {
                c.startActivity(launch);
                Toast.makeText(c, c.getString(R.string.adv_toast_opened_launcher), Toast.LENGTH_LONG).show();
                return;
            } catch (Exception ignored) {
            }
        }
        Toast.makeText(c, c.getString(R.string.adv_toast_app_missing, pkg), Toast.LENGTH_LONG).show();
    }
}
