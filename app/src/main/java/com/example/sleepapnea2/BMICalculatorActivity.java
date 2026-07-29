package com.example.sleepapnea2;

import android.animation.ArgbEvaluator;
import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.PorterDuff;
import android.os.Bundle;
import android.view.View;
import android.view.animation.AccelerateDecelerateInterpolator;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import java.util.Locale;

/**
 * BMI calculator.
 *
 * FIXED (insomnia pass): the result is now returned under TWO keys.
 *
 *   EXTRA_BMI   (float)  — what Insomnia_input listens for.
 *   BMI_RESULT  (String) — the original key, kept so UserInfoActivity keeps
 *                          working exactly as before.
 *
 * Previously only BMI_RESULT was sent, while Insomnia_input read
 * getFloatExtra("EXTRA_BMI", 0f) — key AND type both mismatched, so returning
 * from the calculator always dropped the BMI back to 0.0.
 *
 * The screen also accepts EXTRA_BMI on the way IN now, so when the insomnia
 * form already knows your BMI it is shown here instead of a blank screen.
 */
public class BMICalculatorActivity extends AppCompatActivity {

    /** Float, both directions. Read on entry (prefill), written on submit. */
    public static final String EXTRA_BMI = "EXTRA_BMI";
    /** Legacy String key used by UserInfoActivity. Still sent on submit. */
    public static final String BMI_RESULT = "BMI_RESULT";

    private EditText weightInput, feetInput, inchInput;
    private Button calculateBtn, btnSubmit;
    private TextView resultText, categoryText;
    private ImageView characterImage, indicatorArrow;
    private View bmiScaleBar;
    private String calculatedBmiStr = ""; // Result store korar jonno

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_bmi_calculator);

        // UI Initialization
        weightInput = findViewById(R.id.weightInput);
        feetInput = findViewById(R.id.feetInput);
        inchInput = findViewById(R.id.inchInput);
        calculateBtn = findViewById(R.id.calculateBtn);
        btnSubmit = findViewById(R.id.btnSubmit); // Submit Button
        resultText = findViewById(R.id.resultText);
        categoryText = findViewById(R.id.categoryText);
        characterImage = findViewById(R.id.characterImage);
        indicatorArrow = findViewById(R.id.indicatorArrow);
        bmiScaleBar = findViewById(R.id.bmiScaleBar);

        prefillFromCaller();

        // Calculate Button Listener
        calculateBtn.setOnClickListener(v -> calculateBMI());

        // Submit Button Listener (data ferot pathanor jonno)
        btnSubmit.setOnClickListener(v -> {
            if (calculatedBmiStr.isEmpty()) {
                Toast.makeText(this, "Please calculate BMI first!", Toast.LENGTH_SHORT).show();
                return;
            }

            float bmiValue;
            try {
                bmiValue = Float.parseFloat(calculatedBmiStr);
            } catch (NumberFormatException e) {
                Toast.makeText(this, "Please calculate BMI first!", Toast.LENGTH_SHORT).show();
                return;
            }

            // SharedPreferences-e permanent BMI save/update kora holo.
            // Locale.US so "22.5" never becomes "22,5" and breaks parsing later.
            getSharedPreferences("UserPrefs", MODE_PRIVATE)
                    .edit()
                    .putString("SAVED_BMI", String.format(Locale.US, "%.1f", bmiValue))
                    .apply();

            Intent intent = new Intent();
            intent.putExtra(EXTRA_BMI, bmiValue);                                   // for Insomnia_input
            intent.putExtra(BMI_RESULT, String.format(Locale.US, "%.1f", bmiValue)); // for UserInfoActivity
            setResult(RESULT_OK, intent);
            finish();
        });
    }

    /**
     * If the caller already has a BMI (the insomnia form does), show it so the
     * user can either confirm it straight away or recalculate from scratch.
     */
    private void prefillFromCaller() {
        float incoming = getIntent().getFloatExtra(EXTRA_BMI, 0f);
        if (incoming <= 0f) {
            // Fall back to whatever is stored in the profile.
            String saved = getSharedPreferences("UserPrefs", MODE_PRIVATE)
                    .getString("SAVED_BMI", "");
            if (saved != null && !saved.isEmpty()) {
                try { incoming = Float.parseFloat(saved.replace(',', '.')); }
                catch (NumberFormatException ignored) { }
            }
        }

        if (incoming >= 10f && incoming <= 60f) {
            calculatedBmiStr = String.format(Locale.US, "%.1f", incoming);
            animateResult(incoming);
        }
    }

    private void calculateBMI() {
        String wStr = weightInput.getText().toString().trim();
        String fStr = feetInput.getText().toString().trim();
        String iStr = inchInput.getText().toString().trim();

        if (wStr.isEmpty() || fStr.isEmpty() || iStr.isEmpty()) {
            Toast.makeText(this, "Please enter all values!", Toast.LENGTH_SHORT).show();
            return;
        }

        float weight;
        int feet, inch;
        try {
            weight = Float.parseFloat(wStr.replace(',', '.'));
            feet   = Integer.parseInt(fStr);
            inch   = Integer.parseInt(iStr);
        } catch (NumberFormatException e) {
            Toast.makeText(this, "Please enter valid numbers!", Toast.LENGTH_SHORT).show();
            return;
        }

        if (weight <= 0f || (feet <= 0 && inch <= 0)) {
            Toast.makeText(this, "Weight and height must be greater than zero!", Toast.LENGTH_SHORT).show();
            return;
        }

        // Conversion: Feet/Inch to Meters
        double heightInMeters = (feet * 0.3048) + (inch * 0.0254);
        if (heightInMeters <= 0) {
            Toast.makeText(this, "Please enter a valid height!", Toast.LENGTH_SHORT).show();
            return;
        }

        float bmi = (float) (weight / (heightInMeters * heightInMeters));

        calculatedBmiStr = String.format(Locale.US, "%.1f", bmi);
        animateResult(bmi);
    }

    private void animateResult(float bmi) {
        resultText.setText("BMI: " + calculatedBmiStr);

        float targetScale;
        int targetColor;
        String category;
        int imageResId;

        if (bmi < 18.5) {
            category = "Underweight";
            targetScale = 1.0f;
            targetColor = Color.parseColor("#0096c7");
            imageResId = R.drawable.ic_slim;
        } else if (bmi < 25) {
            category = "Normal Weight";
            targetScale = 1.5f;
            targetColor = Color.parseColor("#20b2aa");
            imageResId = R.drawable.ic_normal;
        } else if (bmi < 30) {
            category = "Overweight";
            targetScale = 2.0f;
            targetColor = Color.parseColor("#2ecc71");
            imageResId = R.drawable.ic_overweight;
        } else if (bmi < 40) {
            category = "Obesity";
            targetScale = 2.3f;
            targetColor = Color.parseColor("#8B0000");
            imageResId = R.drawable.ic_obese;
        } else {
            category = "Morbid Obesity";
            targetScale = 2.6f;
            targetColor = Color.RED;
            imageResId = R.drawable.ic_morbid;
        }

        characterImage.setImageResource(imageResId);
        categoryText.setText(category);
        categoryText.setTextColor(targetColor);

        // Character Animation
        ObjectAnimator.ofFloat(characterImage, "scaleX", targetScale).setDuration(800).start();
        ObjectAnimator.ofFloat(characterImage, "scaleY", targetScale).setDuration(800).start();

        // Color Animation
        ValueAnimator colorAnim = ValueAnimator.ofObject(new ArgbEvaluator(), Color.GRAY, targetColor);
        colorAnim.setDuration(800);
        colorAnim.addUpdateListener(animator ->
                characterImage.setColorFilter((int) animator.getAnimatedValue(), PorterDuff.Mode.SRC_ATOP)
        );
        colorAnim.start();

        // Arrow Animation Logic
        final float minScaleBmi = 10f;
        final float maxScaleBmi = 50f;
        float tempNormalized = (bmi - minScaleBmi) / (maxScaleBmi - minScaleBmi);
        if (tempNormalized < 0) tempNormalized = 0;
        if (tempNormalized > 1) tempNormalized = 1;
        final float normalizedBmi = tempNormalized;

        bmiScaleBar.post(() -> {
            float barWidth = bmiScaleBar.getWidth();
            float targetX = normalizedBmi * barWidth;
            ObjectAnimator arrowAnim = ObjectAnimator.ofFloat(indicatorArrow, "translationX",
                    targetX - (indicatorArrow.getWidth() / 2f));
            arrowAnim.setDuration(1200);
            arrowAnim.setInterpolator(new AccelerateDecelerateInterpolator());
            arrowAnim.start();
        });
    }
}