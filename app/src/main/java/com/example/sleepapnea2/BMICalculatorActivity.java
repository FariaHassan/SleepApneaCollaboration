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

public class BMICalculatorActivity extends AppCompatActivity {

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

        // Calculate Button Listener
        calculateBtn.setOnClickListener(v -> calculateBMI());

        // Submit Button Listener (UserInfo-te data pathanor jonno)
        btnSubmit.setOnClickListener(v -> {
            if (calculatedBmiStr.isEmpty()) {
                Toast.makeText(this, "Please calculate BMI first!", Toast.LENGTH_SHORT).show();
            } else {
                // SharedPreferences-e permanent BMI save/update kora holo
                getSharedPreferences("UserPrefs", MODE_PRIVATE)
                        .edit()
                        .putString("SAVED_BMI", calculatedBmiStr)
                        .apply();

                Intent intent = new Intent();
                intent.putExtra("BMI_RESULT", calculatedBmiStr);
                setResult(RESULT_OK, intent);
                finish(); // UserInfoActivity-te fire jabe
            }
        });
    }

    private void calculateBMI() {
        String wStr = weightInput.getText().toString();
        String fStr = feetInput.getText().toString();
        String iStr = inchInput.getText().toString();

        if (wStr.isEmpty() || fStr.isEmpty() || iStr.isEmpty()) {
            Toast.makeText(this, "Please enter all values!", Toast.LENGTH_SHORT).show();
            return;
        }

        float weight = Float.parseFloat(wStr);
        int feet = Integer.parseInt(fStr);
        int inch = Integer.parseInt(iStr);

        // Conversion: Feet/Inch to Meters
        double heightInMeters = (feet * 0.3048) + (inch * 0.0254);
        float bmi = (float) (weight / (heightInMeters * heightInMeters));

        calculatedBmiStr = String.format("%.1f", bmi); // String format-e save kora holo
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