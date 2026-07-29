package com.example.sleepapnea2;

import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.MotionEvent;
import android.view.View;
import android.view.animation.Animation;
import android.view.animation.AnimationUtils;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;

import java.util.Random;

/**
 * Insomnia landing page.
 *
 * Two actions:
 *   • Data Entry   → opens the insomnia input form (Insomnia_input)
 *   • View History → opens the history log (Room database backed)
 *
 * Visually / animation-wise this mirrors sleep_apnea_start: floating moon,
 * twinkling stars, orbiting dots, drifting waves, shimmering buttons and
 * randomly firing shooting stars.
 */
public class insomnia_front_page extends AppCompatActivity {

    private Button dataEntryBtn, historyBtn;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Random random = new Random();

    // ── Shooting star state ───────────────────────────────────────
    private ImageView ivShootingStar1, ivShootingStar2;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_insomnia_front_page);

        // ── Bind views ────────────────────────────────────────────
        dataEntryBtn = findViewById(R.id.dataEntryBtn);
        historyBtn   = findViewById(R.id.historyBtn);

        ImageView ivMoon        = findViewById(R.id.ivMoon);
        ImageView ivStar1       = findViewById(R.id.ivStar1);
        ImageView ivStar2       = findViewById(R.id.ivStar2);
        ImageView ivBreathIcon  = findViewById(R.id.ivBreathIcon);
        TextView  tvTitle       = findViewById(R.id.tvTitle);
        TextView  tvSubtitle    = findViewById(R.id.tvSubtitle);
        FrameLayout orbitRingA  = findViewById(R.id.orbitRingA);
        FrameLayout orbitRingB  = findViewById(R.id.orbitRingB);
        ImageView ivWave1       = findViewById(R.id.ivWave1);
        ImageView ivWave2       = findViewById(R.id.ivWave2);
        View shimmerDataEntry   = findViewById(R.id.shimmerDataEntry);
        View shimmerHistory     = findViewById(R.id.shimmerHistory);

        ivShootingStar1 = findViewById(R.id.ivShootingStar1);
        ivShootingStar2 = findViewById(R.id.ivShootingStar2);

        // ── Load animation resources (reused from sleep apnea screen) ──
        Animation floatAnim    = AnimationUtils.loadAnimation(this, R.anim.float_vertical);
        Animation twinkle1     = AnimationUtils.loadAnimation(this, R.anim.twinkle);
        Animation twinkle2     = AnimationUtils.loadAnimation(this, R.anim.twinkle);
        Animation pulseAnim    = AnimationUtils.loadAnimation(this, R.anim.pulse_scale);
        Animation orbitA       = AnimationUtils.loadAnimation(this, R.anim.orbit_rotate);
        Animation orbitB       = AnimationUtils.loadAnimation(this, R.anim.orbit_rotate);
        Animation waveDrift1   = AnimationUtils.loadAnimation(this, R.anim.wave_drift);
        Animation waveDrift2   = AnimationUtils.loadAnimation(this, R.anim.wave_drift);
        Animation shimmerAnim1 = AnimationUtils.loadAnimation(this, R.anim.shimmer_sweep);
        Animation shimmerAnim2 = AnimationUtils.loadAnimation(this, R.anim.shimmer_sweep);

        // ── Staggered slide-up entry ──────────────────────────────
        int[] delays = {100, 220, 340, 480, 620};
        View[] entryViews = {ivBreathIcon, tvTitle, tvSubtitle, dataEntryBtn, historyBtn};
        for (int i = 0; i < entryViews.length; i++) {
            Animation anim = AnimationUtils.loadAnimation(this, R.anim.slide_up_fade_in);
            anim.setStartOffset(delays[i]);
            entryViews[i].startAnimation(anim);
        }

        // ── Moon & star animations ────────────────────────────────
        ivMoon.startAnimation(floatAnim);
        twinkle2.setStartOffset(700);
        ivStar1.startAnimation(twinkle1);
        ivStar2.startAnimation(twinkle2);

        // ── Breathing pulse (after slide-in finishes) ─────────────
        ivBreathIcon.postDelayed(() -> ivBreathIcon.startAnimation(pulseAnim), 900);

        // ── Orbiting dots around centre icon ─────────────────────
        orbitB.setStartOffset(3000);
        orbitRingA.startAnimation(orbitA);
        orbitRingB.startAnimation(orbitB);

        // ── Wave drift ────────────────────────────────────────────
        waveDrift2.setStartOffset(1200);
        ivWave1.startAnimation(waveDrift1);
        ivWave2.startAnimation(waveDrift2);

        // ── Shimmer sweeps on buttons (staggered) ─────────────────
        shimmerAnim1.setStartOffset(1200);
        shimmerAnim2.setStartOffset(2000);
        shimmerDataEntry.startAnimation(shimmerAnim1);
        shimmerHistory.startAnimation(shimmerAnim2);

        // ── Shooting stars (scheduled randomly, every 4–9 s) ──────
        scheduleShootingStar(ivShootingStar1, 2500);
        scheduleShootingStar(ivShootingStar2, 6000);

        // ── Button press scale animation on touch ─────────────────
        attachPressAnimation(dataEntryBtn);
        attachPressAnimation(historyBtn);

        // ── Click listeners ───────────────────────────────────────
        dataEntryBtn.setOnClickListener(v -> {
            Toast.makeText(this, "Opening Insomnia Data Entry...", Toast.LENGTH_SHORT).show();
            startActivity(new Intent(this, Insomnia_input.class));
        });

        historyBtn.setOnClickListener(v -> {
            Toast.makeText(this, "Opening Insomnia History...", Toast.LENGTH_SHORT).show();
            startActivity(new Intent(this, InsomniaHistoryActivity.class));
        });
    }

    // ─────────────────────────────────────────────────────────────────────
    // Schedules the first fire of a shooting star after initialDelay ms.
    // After each animation ends, it reschedules itself after 4–9 seconds.
    // ─────────────────────────────────────────────────────────────────────
    private void scheduleShootingStar(ImageView iv, long initialDelay) {
        handler.postDelayed(() -> fireShootingStar(iv), initialDelay);
    }

    private void fireShootingStar(ImageView iv) {
        iv.setVisibility(View.VISIBLE);

        Animation shoot = AnimationUtils.loadAnimation(this, R.anim.shooting_star);
        shoot.setAnimationListener(new Animation.AnimationListener() {
            @Override public void onAnimationStart(Animation a) {}
            @Override public void onAnimationRepeat(Animation a) {}
            @Override public void onAnimationEnd(Animation a) {
                iv.setVisibility(View.INVISIBLE);
                long nextDelay = 4000 + random.nextInt(5000);
                handler.postDelayed(() -> fireShootingStar(iv), nextDelay);
            }
        });
        iv.startAnimation(shoot);
    }

    // ─────────────────────────────────────────────────────────────────────
    // Attaches gentle press-down / bounce-up scale animation to a button.
    // ─────────────────────────────────────────────────────────────────────
    private void attachPressAnimation(View view) {
        Animation pressDown = AnimationUtils.loadAnimation(this, R.anim.btn_press_down);
        Animation pressUp   = AnimationUtils.loadAnimation(this, R.anim.btn_press_up);
        pressDown.setFillAfter(true);

        view.setOnTouchListener((v, event) -> {
            switch (event.getAction()) {
                case MotionEvent.ACTION_DOWN:
                    v.startAnimation(pressDown);
                    break;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    v.startAnimation(pressUp);
                    v.performClick();
                    break;
            }
            return true;
        });
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        // Cancel all pending shooting star callbacks to avoid memory leaks
        handler.removeCallbacksAndMessages(null);
    }
}