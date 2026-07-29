package com.example.sleepapnea2;

import android.animation.ObjectAnimator;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.os.Bundle;
import android.view.View;
import android.view.animation.OvershootInterpolator;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;

import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.List;

public class StressActivity extends AppCompatActivity {

    /** Intent extra keys: what this screen hands back to the caller. */
    public static final String EXTRA_STRESS_LEVEL = "com.example.sleepapnea2.EXTRA_STRESS_LEVEL"; // int 0..10
    public static final String EXTRA_STRESS_MOOD  = "com.example.sleepapnea2.EXTRA_STRESS_MOOD";  // Emotion name

    // ── Emotion States Enums ───────────────────────────────────────────────────
    public enum Emotion { GOOD, TENSE, STRESSED, HORRIBLE }
    private Emotion selectedEmotion = null;

    // ── Mood Tag Dataset Lists ────────────────────────────────────────────────
    private static final List<String> TAGS_GOOD     = Arrays.asList("Inspired", "Energized", "Happy", "Satisfied", "Calm");
    private static final List<String> TAGS_TENSE    = Arrays.asList("Rushed", "Anxious", "Sad", "Confused", "Tired");
    private static final List<String> TAGS_STRESSED = Arrays.asList("Angry", "Overloaded", "On edge", "Frustrated", "Burdened");
    private static final List<String> TAGS_HORRIBLE = Arrays.asList("Furious", "Burned out", "Devastated", "Hopeless", "Exhausted");

    // ── Views ──────────────────────────────────────────────────────────────────
    private StressIllustrationView stressIllustration;
    private SeekBar seekBar;
    private TextView tvSliderValue;
    private TextView tvSliderLabel;
    private Button btnContinue;

    private LinearLayout cardGood, cardTense, cardStressed, cardHorrible;
    private View iconGood, iconTense, iconStressed, iconHorrible;
    private ChipGroup chipGroup;

    private static final String[] STRESS_LABELS = {
            "Not stressed at all",  // 0
            "Barely noticeable",    // 1
            "A little tension",     // 2
            "Mildly stressed",      // 3
            "Somewhat stressed",    // 4
            "Noticeably stressed",  // 5
            "Quite stressed",       // 6
            "Very stressed",        // 7
            "Extremely strained",   // 8
            "Overwhelming anxiety", // 9
            "Unbearable crisis"     // 10
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_stress);

        initViews();
        setupSeekBar();
        setupMoodCards();
        setupContinueButton();

        // শুরুতে কারেন্ট প্রোগ্রেস (০) অনুযায়ী কার্ডগুলোর ভ্যালিডেশন স্টেট সেট করা
        validateMoodCardsByStress(seekBar.getProgress());

        animateEntrance();
    }

    private void initViews() {
        stressIllustration = findViewById(R.id.stressIllustration);
        seekBar            = findViewById(R.id.seekBar);
        tvSliderValue      = findViewById(R.id.tvSliderValue);
        tvSliderLabel      = findViewById(R.id.tvSliderLabel);
        btnContinue        = findViewById(R.id.btnContinue);
        chipGroup          = findViewById(R.id.chipGroup);

        cardGood           = findViewById(R.id.cardGood);
        cardTense          = findViewById(R.id.cardTense);
        cardStressed       = findViewById(R.id.cardStressed);
        cardHorrible       = findViewById(R.id.cardHorrible);

        iconGood           = findViewById(R.id.iconGood);
        iconTense          = findViewById(R.id.iconTense);
        iconStressed       = findViewById(R.id.iconStressed);
        iconHorrible       = findViewById(R.id.iconHorrible);
    }

    private void setupSeekBar() {
        seekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                tvSliderValue.setText(String.valueOf(progress));
                if (progress >= 0 && progress < STRESS_LABELS.length) {
                    tvSliderLabel.setText(STRESS_LABELS[progress]);
                }
                if (stressIllustration != null) {
                    stressIllustration.setStressLevel(progress);
                }

                // স্লাইডার পরিবর্তনের সাথে সাথে মুড কার্ড লক বা আনলক করা
                validateMoodCardsByStress(progress);
            }

            @Override public void onStartTrackingTouch(SeekBar seekBar) {}
            @Override public void onStopTrackingTouch(SeekBar seekBar) {}
        });
    }

    /**
     * আসল বুদ্ধিমত্তার লজিক (UX Validation Logic)
     * স্ট্রেস লেভেলের ওপর ভিত্তি করে অমিল থাকা কার্ডগুলোকে লক ও ডিসেবল করে।
     */
    private void validateMoodCardsByStress(int stressLevel) {
        boolean allowGood     = true;
        boolean allowTense    = true;
        boolean allowStressed = true;
        boolean allowHorrible = true;

        // লজিক ১: স্ট্রেস লেভেল অতিরিক্ত বেশি হলে (৬ বা তার ওপরে) "GOOD" দেওয়া যাবে না।
        if (stressLevel >= 6) {
            allowGood = false;
            if (selectedEmotion == Emotion.GOOD) {
                resetEmotionSelection(); // আগের সিলেক্ট করা থাকলে তা বাতিল করবে
            }
        }
        // লজিক ২: স্ট্রেস লেভেল যদি একদমই না থাকে বা অতি সামান্য হয় (০ থেকে ২), তবে TENSE, STRESSED, HORRIBLE বেমানান।
        else if (stressLevel <= 2) {
            allowTense    = false;
            allowStressed = false;
            allowHorrible = false;
            if (selectedEmotion == Emotion.TENSE || selectedEmotion == Emotion.STRESSED || selectedEmotion == Emotion.HORRIBLE) {
                resetEmotionSelection();
            }
        }

        // কার্ডগুলোর ভিজ্যুয়াল স্টেট সেট করা (Enabled/Disabled ও Alpha এনভায়রনমেন্ট)
        setCardState(cardGood, allowGood);
        setCardState(cardTense, allowTense);
        setCardState(cardStressed, allowStressed);
        setCardState(cardHorrible, allowHorrible);
    }

    private void setCardState(LinearLayout card, boolean enable) {
        card.setEnabled(enable);
        card.setClickable(enable);
        card.setFocusable(enable);
        // ডিজেবল থাকলে কার্ডের উজ্জ্বলতা ৩৫% এ নেমে যাবে, আনলক থাকলে ১০০%
        card.setAlpha(enable ? 1.0f : 0.35f);
    }

    private void resetEmotionSelection() {
        selectedEmotion = null;
        updateCardBackgrounds();
        chipGroup.removeAllViews();
        // ইমোজি ভিউগুলোর সিলেক্টেড অ্যানিমেশন অফ করা
        setCustomFaceSelected(iconGood, false);
        setCustomFaceSelected(iconTense, false);
        setCustomFaceSelected(iconStressed, false);
        setCustomFaceSelected(iconHorrible, false);
    }

    private void setupMoodCards() {
        cardGood.setOnClickListener(v -> selectEmotionState(Emotion.GOOD));
        cardTense.setOnClickListener(v -> selectEmotionState(Emotion.TENSE));
        cardStressed.setOnClickListener(v -> selectEmotionState(Emotion.STRESSED));
        cardHorrible.setOnClickListener(v -> selectEmotionState(Emotion.HORRIBLE));
    }

    private void selectEmotionState(Emotion emotion) {
        if (selectedEmotion == emotion) return;
        this.selectedEmotion = emotion;

        updateCardBackgrounds();

        setCustomFaceSelected(iconGood,     emotion == Emotion.GOOD);
        setCustomFaceSelected(iconTense,    emotion == Emotion.TENSE);
        setCustomFaceSelected(iconStressed, emotion == Emotion.STRESSED);
        setCustomFaceSelected(iconHorrible, emotion == Emotion.HORRIBLE);

        switch (emotion) {
            case GOOD:     populateMoodTags(TAGS_GOOD,     "#FFC107", "#FFF8F0"); break;
            case TENSE:    populateMoodTags(TAGS_TENSE,    "#42A5F5", "#F0F7FF"); break;
            case STRESSED: populateMoodTags(TAGS_STRESSED, "#FF7043", "#FFF3E0"); break;
            case HORRIBLE: populateMoodTags(TAGS_HORRIBLE, "#78909C", "#ECEFF1"); break;
        }
    }

    private void updateCardBackgrounds() {
        cardGood.setBackgroundResource(selectedEmotion == Emotion.GOOD ? R.drawable.card_selected : R.drawable.card_unselected);
        cardTense.setBackgroundResource(selectedEmotion == Emotion.TENSE ? R.drawable.card_selected : R.drawable.card_unselected);
        cardStressed.setBackgroundResource(selectedEmotion == Emotion.STRESSED ? R.drawable.card_selected : R.drawable.card_unselected);
        cardHorrible.setBackgroundResource(selectedEmotion == Emotion.HORRIBLE ? R.drawable.card_selected : R.drawable.card_unselected);
    }

    private void setCustomFaceSelected(View faceView, boolean isSel) {
        if (faceView == null) return;
        try {
            Method setSelMethod = faceView.getClass().getMethod("setSelected", boolean.class);
            setSelMethod.invoke(faceView, isSel);
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private void populateMoodTags(List<String> optimalDataset, String strokeHex, String bgHex) {
        chipGroup.removeAllViews();

        int strokeColor = Color.parseColor(strokeHex);
        int bgColor     = Color.parseColor(bgHex);

        int[][] states = new int[][] {
                new int[] { android.R.attr.state_checked },
                new int[] { -android.R.attr.state_checked }
        };
        int[] bgColors = new int[] { bgColor, Color.parseColor("#F1F3F5") };
        int[] textColors = new int[] { strokeColor, Color.parseColor("#495057") };

        ColorStateList bgStateList   = new ColorStateList(states, bgColors);
        ColorStateList textStateList = new ColorStateList(states, textColors);

        for (String tagText : optimalDataset) {
            //AppCompat বা সাধারণ থিম কনফ্লিক্ট এড়াতে মেটেরিয়াল কনটেক্সট র‍্যাপার ব্যবহার করা হলো
            Chip contextChip = new Chip(new android.view.ContextThemeWrapper(this, com.google.android.material.R.style.Widget_MaterialComponents_Chip_Action), null, 0);
            contextChip.setText(tagText);
            contextChip.setCheckable(true);
            contextChip.setClickable(true);

            contextChip.setChipBackgroundColor(bgStateList);
            contextChip.setTextColor(textStateList);
            contextChip.setChipStrokeWidth(0f);

            chipGroup.addView(contextChip);
        }
    }

    private void setupContinueButton() {
        btnContinue.setOnClickListener(v -> {
            if (selectedEmotion == null) {
                Toast.makeText(this, "Please select how you're feeling to continue", Toast.LENGTH_SHORT).show();
                shakeView(btnContinue);
                return;
            }

            int registeredStress = seekBar.getProgress();

            btnContinue.animate()
                    .scaleX(0.94f).scaleY(0.94f).setDuration(80)
                    .withEndAction(() ->
                            btnContinue.animate()
                                    .scaleX(1f).scaleY(1f)
                                    .setInterpolator(new OvershootInterpolator(3f))
                                    .setDuration(180)
                                    .withEndAction(() -> returnResult(registeredStress))
                                    .start())
                    .start();
        });
    }

    private void returnResult(int stressLevel) {
        Intent result = new Intent();
        result.putExtra(EXTRA_STRESS_LEVEL, stressLevel);
        result.putExtra(EXTRA_STRESS_MOOD, selectedEmotion.name());
        setResult(RESULT_OK, result);
        finish();
    }

    private void shakeView(View v) {
        ObjectAnimator shaker = ObjectAnimator.ofFloat(v, "translationX", 0f, -14f, 14f, -10f, 10f, -6f, 6f, 0f);
        shaker.setDuration(400);
        shaker.start();
    }

    private void animateEntrance() {
        View rootLayout = findViewById(android.R.id.content);
        rootLayout.setAlpha(0f);
        rootLayout.setTranslationY(50f);
        rootLayout.animate()
                .alpha(1f)
                .translationY(0f)
                .setDuration(550)
                .setInterpolator(new OvershootInterpolator(0.8f))
                .start();
    }
}