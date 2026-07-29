package com.example.sleepapnea2;

import android.animation.ArgbEvaluator;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;
import android.view.animation.AccelerateDecelerateInterpolator;
import android.view.animation.LinearInterpolator;

/**
 * Draws a flat-vector illustrated male avatar (hair, ears, eyebrows, eyes,
 * nose, mouth, shirt/shoulders) in the style of modern flat-design avatar
 * illustrations - not a photoreal face, not an abstract emoji. The skin tone
 * and hairstyle stay fixed; eyebrows, eyes, mouth, blush and clothing color
 * morph per Mode so each option reads as clearly different at a glance.
 * Call setMode(Mode) to trigger the transition.
 */
public class AnimatedHumanView extends View {

    public enum Mode { NONE, ANXIETY, PTSD, BIPOLAR, DEPRESSION }
    private enum Effect { GLOW, PULSE, FLASH, SPLIT, RAIN }

    // ---- fixed-style paints (skin, hair, ears never change with mood) ----
    private static final int SKIN_COLOR = Color.parseColor("#F0C9A0");
    private static final int HAIR_COLOR = Color.parseColor("#3C2A21");
    private static final int LINE_COLOR = Color.parseColor("#2B2B2B");

    private final Paint paintSkin    = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint paintHair    = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint paintCloth   = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint paintBlush   = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint paintFeat    = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint paintHi      = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint paintEffect  = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final ArgbEvaluator argb = new ArgbEvaluator();

    // ---- current interpolated facial parameters ----
    private float browLift    = 0f;   // 0 resting, +1 raised/startled, -1 lowered
    private float browFurrow  = 0f;   // 0 flat, +1 worried V
    private float eyeOpen     = 1f;   // scale, 1 = normal
    private float eyeDroop    = 0f;   // 0 round-open, 1 = sleepy half-lidded arcs
    private float mouthCurve  = 0.55f;// -1 frown .. +1 smile
    private float mouthOpen   = 0f;   // 0 closed line/curve, 1 = small open "o"
    private float cheekBlush  = 0.55f;// 0..1 blush opacity
    private int   clothColor  = Color.parseColor("#5C9E6E");
    private float splitAmount = 0f;   // 0..1 bipolar clothing split strength
    private float accessory   = 0f;   // 0..1 strength of mode accessory (sweat/tear)

    // ---- transition bookkeeping ----
    private Mode currentMode = Mode.NONE;
    private Effect fromEffect = Effect.GLOW;
    private Effect toEffect = Effect.GLOW;
    private float transitionT = 1f;
    private ValueAnimator morphAnim;

    private float fBrowLift, fBrowFurrow, fEyeOpen, fEyeDroop, fMouthCurve, fMouthOpen, fSplit, fBlush, fAccessory;
    private int fClothColor;
    private float tBrowLift, tBrowFurrow, tEyeOpen, tEyeDroop, tMouthCurve, tMouthOpen, tSplit, tBlush, tAccessory;
    private int tClothColor;

    private float masterPhase = 0f;
    private ValueAnimator phaseAnim;

    public AnimatedHumanView(Context context) { super(context); init(); }
    public AnimatedHumanView(Context context, AttributeSet attrs) { super(context, attrs); init(); }

    private void init() {
        fBrowLift = tBrowLift = 0f;
        fBrowFurrow = tBrowFurrow = 0f;
        fEyeOpen = tEyeOpen = 1f;
        fEyeDroop = tEyeDroop = 0f;
        fMouthCurve = tMouthCurve = 0.55f;
        fMouthOpen = tMouthOpen = 0f;
        fSplit = tSplit = 0f;
        fBlush = tBlush = 0.55f;
        fAccessory = tAccessory = 0f;
        fClothColor = tClothColor = clothColor;
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        phaseAnim = ValueAnimator.ofFloat(0f, 1f);
        phaseAnim.setDuration(1600);
        phaseAnim.setRepeatCount(ValueAnimator.INFINITE);
        phaseAnim.setInterpolator(new LinearInterpolator());
        phaseAnim.addUpdateListener(a -> { masterPhase = (float) a.getAnimatedValue(); invalidate(); });
        phaseAnim.start();
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        if (phaseAnim != null) phaseAnim.cancel();
        if (morphAnim != null) morphAnim.cancel();
    }

    public void setMode(Mode mode) {
        if (mode == currentMode) return;
        currentMode = mode;

        fBrowLift = browLift; fBrowFurrow = browFurrow; fEyeOpen = eyeOpen; fEyeDroop = eyeDroop;
        fMouthCurve = mouthCurve; fMouthOpen = mouthOpen; fClothColor = clothColor; fSplit = splitAmount;
        fBlush = cheekBlush; fAccessory = accessory;
        fromEffect = toEffect;

        switch (mode) {
            case ANXIETY:
                tBrowLift = 0.25f; tBrowFurrow = 0.5f; tEyeOpen = 1.4f; tEyeDroop = 0f;
                tMouthCurve = -0.15f; tMouthOpen = 0.3f; tClothColor = Color.parseColor("#8B6DC2");
                tSplit = 0f; tBlush = 0.2f; tAccessory = 1f; toEffect = Effect.PULSE;
                break;
            case PTSD:
                tBrowLift = 0.8f; tBrowFurrow = 0f; tEyeOpen = 1.65f; tEyeDroop = 0f;
                tMouthCurve = -0.3f; tMouthOpen = 0.6f; tClothColor = Color.parseColor("#5F7E93");
                tSplit = 0f; tBlush = 0.1f; tAccessory = 0f; toEffect = Effect.FLASH;
                break;
            case BIPOLAR:
                tBrowLift = 0f; tBrowFurrow = 0f; tEyeOpen = 1.05f; tEyeDroop = 0f;
                tMouthCurve = 0f; tMouthOpen = 0f; tClothColor = Color.parseColor("#C2A23A");
                tSplit = 1f; tBlush = 0.4f; tAccessory = 0f; toEffect = Effect.SPLIT;
                break;
            case DEPRESSION:
                tBrowLift = -0.4f; tBrowFurrow = 0.2f; tEyeOpen = 0.5f; tEyeDroop = 1f;
                tMouthCurve = -0.7f; tMouthOpen = 0f; tClothColor = Color.parseColor("#748A96");
                tSplit = 0f; tBlush = 0.05f; tAccessory = 1f; toEffect = Effect.RAIN;
                break;
            case NONE:
            default:
                tBrowLift = 0f; tBrowFurrow = 0f; tEyeOpen = 1f; tEyeDroop = 0f;
                tMouthCurve = 0.6f; tMouthOpen = 0f; tClothColor = Color.parseColor("#5C9E6E");
                tSplit = 0f; tBlush = 0.55f; tAccessory = 0f; toEffect = Effect.GLOW;
                break;
        }

        if (morphAnim != null) morphAnim.cancel();
        morphAnim = ValueAnimator.ofFloat(0f, 1f);
        morphAnim.setDuration(480);
        morphAnim.setInterpolator(new AccelerateDecelerateInterpolator());
        morphAnim.addUpdateListener(a -> {
            transitionT = (float) a.getAnimatedValue();
            browLift    = lerp(fBrowLift, tBrowLift, transitionT);
            browFurrow  = lerp(fBrowFurrow, tBrowFurrow, transitionT);
            eyeOpen     = lerp(fEyeOpen, tEyeOpen, transitionT);
            eyeDroop    = lerp(fEyeDroop, tEyeDroop, transitionT);
            mouthCurve  = lerp(fMouthCurve, tMouthCurve, transitionT);
            mouthOpen   = lerp(fMouthOpen, tMouthOpen, transitionT);
            splitAmount = lerp(fSplit, tSplit, transitionT);
            cheekBlush  = lerp(fBlush, tBlush, transitionT);
            accessory   = lerp(fAccessory, tAccessory, transitionT);
            clothColor  = (int) argb.evaluate(transitionT, fClothColor, tClothColor);
            invalidate();
        });
        morphAnim.start();
    }

    private float lerp(float a, float b, float t) { return a + (b - a) * t; }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth(), h = getHeight();
        float cx = w / 2f;
        float headR = Math.min(w, h) * 0.23f;
        float headCy = h * 0.36f;

        drawEffectBehindHead(canvas, cx, headCy, headR, fromEffect, 1f - transitionT);
        drawEffectBehindHead(canvas, cx, headCy, headR, toEffect, transitionT);

        drawClothing(canvas, cx, h, headR, headCy);
        drawEars(canvas, cx, headCy, headR);
        drawFaceBase(canvas, cx, headCy, headR);
        drawHair(canvas, cx, headCy, headR);
        drawFeatures(canvas, cx, headCy, headR);
        drawAccessories(canvas, cx, headCy, headR, currentMode, accessory);

        drawEffectFrontHead(canvas, cx, headCy, headR, fromEffect, 1f - transitionT);
        drawEffectFrontHead(canvas, cx, headCy, headR, toEffect, transitionT);
    }

    private void drawClothing(Canvas canvas, float cx, float h, float headR, float headCy) {
        float top = headCy + headR * 1.05f;
        float half = headR * 1.9f;

        Path shirt = new Path();
        shirt.moveTo(cx - half * 0.4f, top);
        shirt.quadTo(cx - half, top, cx - half, top + headR * 0.7f);
        shirt.lineTo(cx - half, h);
        shirt.lineTo(cx + half, h);
        shirt.lineTo(cx + half, top + headR * 0.7f);
        shirt.quadTo(cx + half, top, cx + half * 0.4f, top);
        shirt.quadTo(cx, top - headR * 0.15f, cx - half * 0.4f, top);
        shirt.close();

        if (splitAmount > 0f) {
            canvas.save();
            canvas.clipPath(shirt);
            paintCloth.setStyle(Paint.Style.FILL);
            paintCloth.setColor(Color.parseColor("#C2A23A"));
            canvas.drawRect(cx - half, top - headR, cx, h, paintCloth);
            paintCloth.setColor(Color.parseColor("#4E6B8C"));
            canvas.drawRect(cx, top - headR, cx + half, h, paintCloth);
            canvas.restore();
        } else {
            paintCloth.setStyle(Paint.Style.FILL);
            paintCloth.setColor(clothColor);
            canvas.drawPath(shirt, paintCloth);
        }
    }

    private void drawEars(Canvas canvas, float cx, float cy, float r) {
        paintSkin.setStyle(Paint.Style.FILL);
        paintSkin.setColor(SKIN_COLOR);
        canvas.drawCircle(cx - r * 0.98f, cy + r * 0.08f, r * 0.16f, paintSkin);
        canvas.drawCircle(cx + r * 0.98f, cy + r * 0.08f, r * 0.16f, paintSkin);
    }

    private void drawFaceBase(Canvas canvas, float cx, float cy, float r) {
        paintSkin.setStyle(Paint.Style.FILL);
        paintSkin.setColor(SKIN_COLOR);
        canvas.drawCircle(cx, cy, r, paintSkin);

        if (cheekBlush > 0f) {
            paintBlush.setStyle(Paint.Style.FILL);
            paintBlush.setColor(Color.parseColor("#F0857A"));
            paintBlush.setAlpha((int) (cheekBlush * 110));
            canvas.drawCircle(cx - r * 0.52f, cy + r * 0.22f, r * 0.14f, paintBlush);
            canvas.drawCircle(cx + r * 0.52f, cy + r * 0.22f, r * 0.14f, paintBlush);
        }
    }

    private void drawHair(Canvas canvas, float cx, float cy, float r) {
        paintHair.setStyle(Paint.Style.FILL);
        paintHair.setColor(HAIR_COLOR);

        // Solid base cap: covers the entire top of the head, ear to ear, down
        // past the hairline. This is a full, closed shape (unlike the old
        // wavy-fringe outline) so no scalp/bald patch is visible underneath.
        Path cap = new Path();
        cap.moveTo(cx - r * 1.02f, cy - r * 0.02f);
        cap.cubicTo(cx - r * 1.10f, cy - r * 0.75f, cx - r * 0.85f, cy - r * 1.18f, cx - r * 0.42f, cy - r * 1.20f);
        cap.cubicTo(cx - r * 0.18f, cy - r * 1.24f, cx + r * 0.18f, cy - r * 1.24f, cx + r * 0.42f, cy - r * 1.20f);
        cap.cubicTo(cx + r * 0.85f, cy - r * 1.18f, cx + r * 1.10f, cy - r * 0.75f, cx + r * 1.02f, cy - r * 0.02f);
        cap.cubicTo(cx + r * 0.98f, cy + r * 0.08f, cx + r * 0.92f, cy - r * 0.02f, cx + r * 0.86f, cy - r * 0.18f);
        cap.cubicTo(cx + r * 0.60f, cy - r * 0.40f, cx + r * 0.30f, cy - r * 0.28f, cx, cy - r * 0.32f);
        cap.cubicTo(cx - r * 0.30f, cy - r * 0.28f, cx - r * 0.60f, cy - r * 0.40f, cx - r * 0.86f, cy - r * 0.18f);
        cap.cubicTo(cx - r * 0.92f, cy - r * 0.02f, cx - r * 0.98f, cy + r * 0.08f, cx - r * 1.02f, cy - r * 0.02f);
        cap.close();
        canvas.drawPath(cap, paintHair);

        // Curly texture: overlapping bumps along the crown and front hairline
        // so the hairstyle reads as curly rather than a flat, plain cap.
        drawCurlRow(canvas, cx, cy - r * 1.18f, r, -0.60f, 0.60f, r * 0.20f, 6);
        drawCurlRow(canvas, cx, cy - r * 0.95f, r, -0.90f, 0.90f, r * 0.17f, 4);
        drawCurlRow(canvas, cx, cy - r * 0.26f, r, -0.80f, 0.80f, r * 0.15f, 6);
    }

    private void drawCurlRow(Canvas canvas, float cx, float baseY, float r, float xStartFrac, float xEndFrac, float curlR, int count) {
        for (int i = 0; i < count; i++) {
            float t = count == 1 ? 0.5f : (float) i / (count - 1);
            float x = cx + (xStartFrac + (xEndFrac - xStartFrac) * t) * r;
            float wobble = (float) Math.sin(t * Math.PI * 3) * curlR * 0.25f;
            canvas.drawCircle(x, baseY + wobble, curlR, paintHair);
        }
    }

    private void drawFeatures(Canvas canvas, float cx, float cy, float r) {
        // Eyebrows
        paintFeat.setColor(LINE_COLOR);
        paintFeat.setStyle(Paint.Style.STROKE);
        paintFeat.setStrokeWidth(r * 0.055f);
        paintFeat.setStrokeCap(Paint.Cap.ROUND);
        float lift = browLift * r * 0.20f;
        float furrow = browFurrow * r * 0.12f;
        Path browL = new Path();
        browL.moveTo(cx - r * 0.42f, cy - r * 0.16f - lift + furrow);
        browL.quadTo(cx - r * 0.28f, cy - r * 0.24f - lift, cx - r * 0.14f, cy - r * 0.18f - lift);
        canvas.drawPath(browL, paintFeat);
        Path browR = new Path();
        browR.moveTo(cx + r * 0.14f, cy - r * 0.18f - lift);
        browR.quadTo(cx + r * 0.28f, cy - r * 0.24f - lift, cx + r * 0.42f, cy - r * 0.16f - lift + furrow);
        canvas.drawPath(browR, paintFeat);

        // Eyes
        float eyeCy = cy - r * 0.02f;
        float eyeDx = r * 0.28f;
        float eyeR = r * 0.11f * Math.max(0.3f, eyeOpen);
        drawOneEye(canvas, cx - eyeDx, eyeCy, eyeR, eyeDroop);
        drawOneEye(canvas, cx + eyeDx, eyeCy, eyeR, eyeDroop);

        // Nose - small simple line
        paintFeat.setStyle(Paint.Style.STROKE);
        paintFeat.setStrokeWidth(r * 0.035f);
        paintFeat.setColor(Color.parseColor("#C79A6B"));
        canvas.drawLine(cx, cy + r * 0.06f, cx - r * 0.05f, cy + r * 0.18f, paintFeat);

        // Mouth
        paintFeat.setColor(Color.parseColor("#8B4A3D"));
        paintFeat.setStyle(Paint.Style.STROKE);
        paintFeat.setStrokeWidth(r * 0.05f);
        paintFeat.setStrokeCap(Paint.Cap.ROUND);
        float mw = r * 0.26f;
        float my = cy + r * 0.42f;
        if (mouthOpen > 0.05f) {
            paintFeat.setStyle(Paint.Style.FILL);
            RectF oval = new RectF(cx - r * 0.10f, my - r * 0.06f * mouthOpen, cx + r * 0.10f, my + r * 0.14f * mouthOpen);
            canvas.drawOval(oval, paintFeat);
        } else {
            Path mouth = new Path();
            mouth.moveTo(cx - mw, my);
            mouth.quadTo(cx, my + mouthCurve * r * 0.36f, cx + mw, my);
            canvas.drawPath(mouth, paintFeat);
        }
    }

    private void drawOneEye(Canvas canvas, float ex, float ey, float eyeR, float droop) {
        if (droop < 0.98f) {
            paintFeat.setStyle(Paint.Style.FILL);
            paintFeat.setColor(LINE_COLOR);
            paintFeat.setAlpha((int) (255 * (1f - droop)));
            canvas.drawCircle(ex, ey, eyeR, paintFeat);

            paintHi.setStyle(Paint.Style.FILL);
            paintHi.setColor(Color.WHITE);
            paintHi.setAlpha((int) (220 * (1f - droop)));
            canvas.drawCircle(ex - eyeR * 0.3f, ey - eyeR * 0.3f, eyeR * 0.28f, paintHi);
            paintFeat.setAlpha(255);
        }
        if (droop > 0.02f) {
            paintFeat.setStyle(Paint.Style.STROKE);
            paintFeat.setColor(LINE_COLOR);
            paintFeat.setStrokeWidth(eyeR * 0.32f);
            paintFeat.setStrokeCap(Paint.Cap.ROUND);
            paintFeat.setAlpha((int) (255 * droop));
            RectF arc = new RectF(ex - eyeR, ey - eyeR * 0.55f, ex + eyeR, ey + eyeR * 0.55f);
            canvas.drawArc(arc, 15, 150, false, paintFeat);
            paintFeat.setAlpha(255);
        }
    }

    private void drawAccessories(Canvas canvas, float cx, float cy, float r, Mode mode, float strength) {
        if (strength <= 0.02f) return;

        if (mode == Mode.ANXIETY) {
            paintEffect.setStyle(Paint.Style.FILL);
            paintEffect.setColor(Color.parseColor("#81D4FA"));
            paintEffect.setAlpha((int) (strength * 230));
            float dx = cx + r * 0.85f;
            float dy = cy - r * 0.50f + (float) Math.sin(masterPhase * Math.PI * 2) * r * 0.03f;
            drawTeardrop(canvas, dx, dy, r * 0.14f, paintEffect);

        } else if (mode == Mode.DEPRESSION) {
            float t = masterPhase;
            float dx = cx - r * 0.28f;
            float dy = cy + r * 0.10f + t * r * 0.5f;
            float dropAlpha = strength * (1f - t) * 220f;
            paintEffect.setStyle(Paint.Style.FILL);
            paintEffect.setColor(Color.parseColor("#4FC3F7"));
            paintEffect.setAlpha((int) Math.max(0, dropAlpha));
            drawTeardrop(canvas, dx, dy, r * 0.09f, paintEffect);
        }
    }

    private void drawTeardrop(Canvas canvas, float x, float y, float size, Paint paint) {
        Path drop = new Path();
        drop.moveTo(x, y - size);
        drop.quadTo(x + size, y + size * 0.2f, x, y + size * 1.1f);
        drop.quadTo(x - size, y + size * 0.2f, x, y - size);
        drop.close();
        canvas.drawPath(drop, paint);
    }

    private void drawEffectBehindHead(Canvas canvas, float cx, float headCy, float r, Effect effect, float alpha) {
        if (alpha <= 0.01f) return;
        if (effect == Effect.RAIN) {
            paintEffect.setStyle(Paint.Style.FILL);
            paintEffect.setColor(Color.parseColor("#90A4AE"));
            paintEffect.setAlpha((int) (alpha * 200));
            float top = headCy - r - r * 0.75f;
            canvas.drawCircle(cx, top, r * 0.30f, paintEffect);
            canvas.drawCircle(cx - r * 0.24f, top + r * 0.06f, r * 0.22f, paintEffect);
            canvas.drawCircle(cx + r * 0.24f, top + r * 0.06f, r * 0.22f, paintEffect);
            RectF fill = new RectF(cx - r * 0.44f, top, cx + r * 0.44f, top + r * 0.26f);
            canvas.drawRect(fill, paintEffect);

            paintEffect.setStyle(Paint.Style.STROKE);
            paintEffect.setStrokeWidth(2.2f);
            paintEffect.setStrokeCap(Paint.Cap.ROUND);
            paintEffect.setColor(Color.parseColor("#78909C"));
            paintEffect.setAlpha((int) (alpha * 180));
            float[] offsets = { 0f, 0.33f, 0.66f };
            float[] dx = { -r * 0.24f, 0f, r * 0.24f };
            for (int i = 0; i < offsets.length; i++) {
                float t = (masterPhase + offsets[i]) % 1f;
                float y1 = top + r * 0.32f + t * r * 0.55f;
                canvas.drawLine(cx + dx[i], y1, cx + dx[i], y1 + r * 0.14f, paintEffect);
            }
        }
    }

    private void drawEffectFrontHead(Canvas canvas, float cx, float headCy, float r, Effect effect, float alpha) {
        if (alpha <= 0.01f) return;

        if (effect == Effect.GLOW) {
            paintEffect.setStyle(Paint.Style.STROKE);
            paintEffect.setStrokeWidth(4f);
            paintEffect.setColor(Color.parseColor("#5C9E6E"));
            paintEffect.setAlpha((int) (alpha * 140));
            canvas.drawCircle(cx, headCy, r + 12f, paintEffect);

        } else if (effect == Effect.PULSE) {
            paintEffect.setStyle(Paint.Style.STROKE);
            paintEffect.setStrokeWidth(2.4f);
            paintEffect.setColor(Color.parseColor("#8B6DC2"));
            drawPulseRing(canvas, cx, headCy, r, masterPhase, alpha);
            drawPulseRing(canvas, cx, headCy, r, (masterPhase + 0.5f) % 1f, alpha);

        } else if (effect == Effect.FLASH) {
            float flicker = (float) Math.abs(Math.sin(masterPhase * Math.PI * 5));
            paintEffect.setStyle(Paint.Style.FILL);
            paintEffect.setColor(Color.WHITE);
            paintEffect.setAlpha((int) (alpha * flicker * 100));
            canvas.drawCircle(cx, headCy, r, paintEffect);
        }
        // SPLIT and RAIN are drawn inline in drawClothing()/drawEffectBehindHead()
    }

    private void drawPulseRing(Canvas canvas, float cx, float cy, float baseR, float t, float alphaScale) {
        float ringR = baseR + t * baseR * 0.55f;
        paintEffect.setAlpha((int) ((1f - t) * 190 * alphaScale));
        canvas.drawCircle(cx, cy, ringR, paintEffect);
    }
}