package com.example.sleepapnea2;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.view.animation.OvershootInterpolator;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

public class DisorderActivity extends AppCompatActivity {

    /** Intent extra key: pass the currently-selected mode name in, get the chosen mode name back. */
    public static final String EXTRA_MODE = "com.example.mentalhealth.EXTRA_MODE";

    private AnimatedHumanView humanView;
    private LinearLayout rowAnxiety, rowPTSD, rowBipolar, rowDepression, rowNone;
    private Button btnContinue;

    private AnimatedHumanView.Mode selectedMode = null;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_disorder);

        initViews();
        setupRows();
        setupContinueButton();
        animateEntrance();
        restorePreviousSelection();
    }

    private void restorePreviousSelection() {
        String previous = getIntent().getStringExtra(EXTRA_MODE);
        if (previous != null) {
            try {
                selectMode(AnimatedHumanView.Mode.valueOf(previous));
            } catch (IllegalArgumentException ignored) {
                // unknown value in the extra, just start fresh
            }
        }
    }

    private void initViews() {
        humanView      = findViewById(R.id.humanView);
        rowAnxiety     = findViewById(R.id.rowAnxiety);
        rowPTSD        = findViewById(R.id.rowPTSD);
        rowBipolar     = findViewById(R.id.rowBipolar);
        rowDepression  = findViewById(R.id.rowDepression);
        rowNone        = findViewById(R.id.rowNone);
        btnContinue    = findViewById(R.id.btnContinue);
    }

    private void setupRows() {
        rowAnxiety.setOnClickListener(v -> selectMode(AnimatedHumanView.Mode.ANXIETY));
        rowPTSD.setOnClickListener(v -> selectMode(AnimatedHumanView.Mode.PTSD));
        rowBipolar.setOnClickListener(v -> selectMode(AnimatedHumanView.Mode.BIPOLAR));
        rowDepression.setOnClickListener(v -> selectMode(AnimatedHumanView.Mode.DEPRESSION));
        rowNone.setOnClickListener(v -> selectMode(AnimatedHumanView.Mode.NONE));
    }

    private void selectMode(AnimatedHumanView.Mode mode) {
        if (selectedMode == mode) return;
        selectedMode = mode;

        humanView.setMode(mode);

        rowAnxiety.setBackgroundResource(mode == AnimatedHumanView.Mode.ANXIETY ? R.drawable.card_selected : R.drawable.card_unselected);
        rowPTSD.setBackgroundResource(mode == AnimatedHumanView.Mode.PTSD ? R.drawable.card_selected : R.drawable.card_unselected);
        rowBipolar.setBackgroundResource(mode == AnimatedHumanView.Mode.BIPOLAR ? R.drawable.card_selected : R.drawable.card_unselected);
        rowDepression.setBackgroundResource(mode == AnimatedHumanView.Mode.DEPRESSION ? R.drawable.card_selected : R.drawable.card_unselected);
        rowNone.setBackgroundResource(mode == AnimatedHumanView.Mode.NONE ? R.drawable.card_selected : R.drawable.card_unselected);
    }

    private void setupContinueButton() {
        btnContinue.setOnClickListener(v -> {
            if (selectedMode == null) {
                Toast.makeText(this, "Please select an option to continue", Toast.LENGTH_SHORT).show();
                shakeView(btnContinue);
                return;
            }

            btnContinue.animate()
                    .scaleX(0.94f).scaleY(0.94f).setDuration(80)
                    .withEndAction(() ->
                            btnContinue.animate()
                                    .scaleX(1f).scaleY(1f)
                                    .setInterpolator(new OvershootInterpolator(3f))
                                    .setDuration(180)
                                    .withEndAction(this::returnResult)
                                    .start())
                    .start();
        });
    }

    private void returnResult() {
        Intent result = new Intent();
        result.putExtra(EXTRA_MODE, selectedMode.name());
        setResult(RESULT_OK, result);
        finish();
    }

    private void shakeView(View v) {
        android.animation.ObjectAnimator shaker = android.animation.ObjectAnimator.ofFloat(
                v, "translationX", 0f, -14f, 14f, -10f, 10f, -6f, 6f, 0f);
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