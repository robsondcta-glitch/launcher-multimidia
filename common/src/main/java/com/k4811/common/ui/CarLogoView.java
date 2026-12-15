package com.k4811.common.ui;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.Build;
import android.util.AttributeSet;
import android.view.View;

import com.k4811.common.config.LauncherConfig;

/**
 * Vector car brand emblem drawn on Canvas (Chevrolet bowtie, Volkswagen badge, or custom bitmap),
 * crisp at any resolution (boot splash screen and Home screen badge module) with zero external
 * libraries.
 */
public class CarLogoView extends View {

    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glow = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint word = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path outerPath = new Path();
    private final Path innerPath = new Path();
    private final Path clipCircle = new Path();
    private final RectF rect = new RectF();

    private int brand = LauncherConfig.BOOT_LOGO_OFF;
    private Bitmap customBitmap;
    private boolean showWordmark = true;
    private float wordmarkAlpha = 1f;

    public CarLogoView(Context c) {
        this(c, null);
    }

    public CarLogoView(Context c, AttributeSet attrs) {
        super(c, attrs);
        fill.setStyle(Paint.Style.FILL);
        stroke.setStyle(Paint.Style.STROKE);
        word.setTextAlign(Paint.Align.CENTER);
        word.setTypeface(Ui.semiBold(c));
        if (Build.VERSION.SDK_INT >= 21) {
            word.setLetterSpacing(0.36f);
        }
    }

    public CarLogoView setBrand(int brand) {
        this.brand = brand;
        invalidate();
        return this;
    }

    public int getBrand() {
        return brand;
    }

    public CarLogoView setCustomBitmap(Bitmap bmp) {
        this.customBitmap = bmp;
        invalidate();
        return this;
    }

    public CarLogoView setShowWordmark(boolean show) {
        this.showWordmark = show;
        invalidate();
        return this;
    }

    public void setWordmarkAlpha(float alpha) {
        this.wordmarkAlpha = Math.max(0f, Math.min(1f, alpha));
        invalidate();
    }

    @Override
    protected void onDraw(Canvas c) {
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) return;

        if (brand == LauncherConfig.BOOT_LOGO_CHEVROLET) {
            drawChevrolet(c, w, h);
        } else if (brand == LauncherConfig.BOOT_LOGO_VOLKSWAGEN) {
            drawVolkswagen(c, w, h);
        } else if (brand == LauncherConfig.BOOT_LOGO_CUSTOM && customBitmap != null && !customBitmap.isRecycled()) {
            drawCustom(c, w, h, customBitmap);
        }
    }

    // ------------------------------------------------------------------ Chevrolet

    private void drawChevrolet(Canvas c, float w, float h) {
        float cx = w / 2f;
        float cy = showWordmark ? h * 0.45f : h * 0.5f;
        float halfW = Math.min(w * 0.36f, h * (showWordmark ? 0.46f : 0.58f));

        // Soft warm gold ambient halo behind the emblem.
        float glowR = halfW * 1.25f;
        glow.setShader(new RadialGradient(cx, cy, Math.max(1f, glowR),
            new int[]{0x38E5B84B, 0x12E5B84B, 0x00000000},
            new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
        c.drawCircle(cx, cy, glowR, glow);

        c.save();
        c.translate(cx, cy);

        // Outer metallic chrome frame.
        buildBowtie(outerPath, halfW, 0f);
        fill.setShader(new LinearGradient(0, -halfW * 0.38f, 0, halfW * 0.38f,
            new int[]{0xFFF5F7FA, 0xFFBDC5CE, 0xFF6B737D, 0xFFE3E8EE},
            new float[]{0f, 0.45f, 0.56f, 1f}, Shader.TileMode.CLAMP));
        c.drawPath(outerPath, fill);

        stroke.setShader(null);
        stroke.setColor(0xCCFFFFFF);
        stroke.setStrokeWidth(Math.max(1.2f, halfW * 0.012f));
        stroke.setStrokeJoin(Paint.Join.MITER);
        c.drawPath(outerPath, stroke);

        // Inner recessed brushed-gold bowtie.
        float inset = halfW * 0.055f;
        buildBowtie(innerPath, halfW, inset);
        fill.setShader(new LinearGradient(-halfW * 0.7f, -halfW * 0.32f, halfW * 0.7f, halfW * 0.32f,
            new int[]{0xFFFBE38A, 0xFFD9A636, 0xFFA47516, 0xFFECC65A, 0xFFC59024},
            new float[]{0f, 0.35f, 0.55f, 0.8f, 1f}, Shader.TileMode.CLAMP));
        c.drawPath(innerPath, fill);

        // Subtle inner bevel outline.
        stroke.setColor(0x66543905);
        stroke.setStrokeWidth(Math.max(1f, halfW * 0.01f));
        c.drawPath(innerPath, stroke);

        c.restore();

        if (showWordmark && wordmarkAlpha > 0.01f) {
            float textSize = Math.max(14f, Math.min(34f, halfW * 0.145f));
            word.setTextSize(textSize);
            word.setColor(0xFFE6E9EF);
            word.setAlpha(Math.round(235 * wordmarkAlpha));
            String label = Build.VERSION.SDK_INT >= 21 ? "CHEVROLET" : "C H E V R O L E T";
            c.drawText(label, cx, cy + halfW * 0.56f + textSize, word);
        }
    }

    /**
     * 12-vertex Chevrolet bowtie polygon centered at (0, 0) with forward-leaning '/' outer ends.
     */
    private static void buildBowtie(Path p, float scale, float inset) {
        float w = scale - inset * 1.15f;
        float hb = scale * 0.175f - inset;
        float cw = scale * 0.275f - inset;
        float hc = scale * 0.335f - inset;
        float slant = scale * 0.145f;

        p.reset();
        p.moveTo(-cw, -hc);
        p.lineTo(cw, -hc);
        p.lineTo(cw, -hb);
        p.lineTo(w, -hb);
        p.lineTo(w - slant, hb);
        p.lineTo(cw, hb);
        p.lineTo(cw, hc);
        p.lineTo(-cw, hc);
        p.lineTo(-cw, hb);
        p.lineTo(-w, hb);
        p.lineTo(-w + slant, -hb);
        p.lineTo(-cw, -hb);
        p.close();
    }

    // ------------------------------------------------------------------ Volkswagen

    private void drawVolkswagen(Canvas c, float w, float h) {
        float cx = w / 2f;
        float cy = showWordmark ? h * 0.44f : h * 0.5f;
        float r = Math.min(w, h) * (showWordmark ? 0.25f : 0.36f);

        // Soft ice-blue radial ambient glow behind the badge.
        float glowR = r * 1.55f;
        glow.setShader(new RadialGradient(cx, cy, Math.max(1f, glowR),
            new int[]{0x403898EC, 0x161B5FA8, 0x00000000},
            new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
        c.drawCircle(cx, cy, glowR, glow);

        c.save();
        c.translate(cx, cy);

        // Deep automotive dark-navy inner disc.
        fill.setShader(new RadialGradient(0, -r * 0.25f, Math.max(1f, r),
            new int[]{0xFF13263E, 0xFF091322, 0xFF050A12},
            new float[]{0f, 0.65f, 1f}, Shader.TileMode.CLAMP));
        c.drawCircle(0, 0, r * 0.94f, fill);

        LinearGradient chrome = new LinearGradient(-r * 0.5f, -r, r * 0.5f, r,
            new int[]{0xFFFFFFFF, 0xFFDCE7F2, 0xFF9EB0C2, 0xFFF2F6FA},
            new float[]{0f, 0.42f, 0.62f, 1f}, Shader.TileMode.CLAMP);

        float barW = r * 0.118f;
        float innerR = r * 0.885f;

        // Clip V and W diagonals cleanly inside the inner circle.
        c.save();
        clipCircle.reset();
        clipCircle.addCircle(0, 0, innerR, Path.Direction.CW);
        c.clipPath(clipCircle);

        stroke.setShader(chrome);
        stroke.setStrokeWidth(barW);
        stroke.setStrokeCap(Paint.Cap.SQUARE);
        stroke.setStrokeJoin(Paint.Join.MITER);
        stroke.setStrokeMiter(6f);

        // Parallel 24° slope (~0.445 dx/dy) shared by both V and W legs.
        // Top V: converges right above the center gap.
        outerPath.reset();
        outerPath.moveTo(-r * 0.40f, -r * 0.95f);
        outerPath.lineTo(0f, -r * 0.045f);
        outerPath.lineTo(r * 0.40f, -r * 0.95f);
        c.drawPath(outerPath, stroke);

        // Bottom W: outer legs parallel to V, center peak right below the center gap.
        innerPath.reset();
        innerPath.moveTo(-r * 0.85f, -r * 0.58f);
        innerPath.lineTo(-r * 0.26f, r * 0.75f);
        innerPath.lineTo(0f, r * 0.155f);
        innerPath.lineTo(r * 0.26f, r * 0.75f);
        innerPath.lineTo(r * 0.85f, -r * 0.58f);
        c.drawPath(innerPath, stroke);

        // Signature thin horizontal gap separating the bottom tip of V and top peak of W.
        fill.setShader(null);
        fill.setColor(0xFF0A1626);
        rect.set(-r * 0.15f, r * 0.015f, r * 0.15f, r * 0.078f);
        c.drawRect(rect, fill);

        c.restore();

        // Outer circular chrome ring.
        stroke.setShader(chrome);
        stroke.setStrokeWidth(barW * 0.95f);
        c.drawCircle(0, 0, r * 0.91f, stroke);

        c.restore();

        if (showWordmark && wordmarkAlpha > 0.01f) {
            float textSize = Math.max(14f, Math.min(32f, r * 0.185f));
            word.setTextSize(textSize);
            word.setColor(0xFFE6ECF5);
            word.setAlpha(Math.round(235 * wordmarkAlpha));
            String label = Build.VERSION.SDK_INT >= 21 ? "VOLKSWAGEN" : "V O L K S W A G E N";
            c.drawText(label, cx, cy + r * 1.24f + textSize, word);
        }
    }

    // ------------------------------------------------------------------ Custom bitmap

    private void drawCustom(Canvas c, float w, float h, Bitmap bmp) {
        float maxW = w * 0.62f;
        float maxH = h * 0.62f;
        float bw = bmp.getWidth();
        float bh = bmp.getHeight();
        if (bw <= 0 || bh <= 0) return;
        float s = Math.min(maxW / bw, maxH / bh);
        float dw = bw * s;
        float dh = bh * s;
        float left = (w - dw) / 2f;
        float top = (h - dh) / 2f;
        rect.set(left, top, left + dw, top + dh);
        fill.setShader(null);
        fill.setFilterBitmap(true);
        c.drawBitmap(bmp, null, rect, fill);
    }
}
