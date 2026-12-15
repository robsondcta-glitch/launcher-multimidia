package com.k4811.common.home;

import android.content.Context;
import android.content.res.AssetManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.util.Log;

import com.k4811.common.config.LauncherConfig;

import java.io.InputStream;
import java.util.Locale;

/**
 * Fundos integrados da tela inicial (assets/wallpapers/), separados para o tema escuro e para o
 * tema claro, já recortados e ajustados na proporção 1280×560 da área da tela inicial acima do dock.
 */
public final class HomeWallpaper {
    private HomeWallpaper() {
    }

    private static final String TAG = "K4811Home";
    private static final String DIR = "wallpapers/";

    /** Quantidade de fundos disponíveis em cada modo (light_01..31 e dark_01..31). */
    public static final int COUNT_LIGHT = 31;
    public static final int COUNT_DARK = 31;

    public static int count(boolean dark) {
        return dark ? COUNT_DARK : COUNT_LIGHT;
    }

    /** Índice atual (1..COUNT, ou 0 = sem imagem de fundo) de acordo com o modo claro/escuro ativo. */
    public static int current(Context c) {
        boolean dark = LauncherConfig.darkMode(c);
        return dark ? LauncherConfig.homeWallpaperDark(c) : LauncherConfig.homeWallpaperLight(c);
    }

    /** Caminho dentro de {@code assets/} para o índice {@code index} (1..COUNT), ou null se 0/inválido. */
    public static String assetPath(boolean dark, int index) {
        int max = count(dark);
        if (index < 1 || index > max) return null;
        return String.format(Locale.US, "%s%s_%02d.webp", DIR, dark ? "dark" : "light", index);
    }

    /**
     * Decodifica o fundo embutido reduzindo {@code inSampleSize} quando pedido em miniatura
     * (por exemplo, na grade de seleção das Configurações). Na tela cheia usa {@code ARGB_8888}
     * para evitar faixas de quantização (banding) nos degradês automotivos; em miniaturas usa
     * {@code RGB_565} para economizar memória na rolagem.
     */
    public static Bitmap load(Context c, boolean dark, int index, int reqWidth, int reqHeight) {
        String path = assetPath(dark, index);
        if (path == null) return null;
        AssetManager am = c.getApplicationContext().getAssets();
        try {
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            InputStream inBounds = am.open(path);
            try {
                BitmapFactory.decodeStream(inBounds, null, bounds);
            } finally {
                inBounds.close();
            }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null;

            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inSampleSize = 1;
            boolean thumbnail = reqWidth > 0 && reqWidth < 600;
            if (reqWidth > 0 && reqHeight > 0) {
                while (bounds.outWidth / (opts.inSampleSize * 2) >= reqWidth
                    && bounds.outHeight / (opts.inSampleSize * 2) >= reqHeight) {
                    opts.inSampleSize *= 2;
                }
            }
            opts.inPreferredConfig = thumbnail ? Bitmap.Config.RGB_565 : Bitmap.Config.ARGB_8888;
            opts.inDither = true;
            InputStream in = am.open(path);
            try {
                return BitmapFactory.decodeStream(in, null, opts);
            } finally {
                in.close();
            }
        } catch (Exception | OutOfMemoryError e) {
            Log.w(TAG, "Can't load wallpaper asset " + path, e);
            return null;
        }
    }
}
