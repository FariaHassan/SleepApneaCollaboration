package com.example.sleepapnea2;

import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.os.Handler;
import android.view.animation.Animation;
import android.view.animation.AnimationUtils;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import com.airbnb.lottie.LottieAnimationView;

public class splash extends AppCompatActivity {

    private LottieAnimationView lottieView, load;
    private ImageView imageView;
    private TextView textView;
    private Animation imanim, teanim;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_splash);

        lottieView = findViewById(R.id.lottieView);
        load = findViewById(R.id.load);
        imageView = findViewById(R.id.imageView);
        textView = findViewById(R.id.textview);

        // Lottie animations
        lottieView.playAnimation();
        load.playAnimation();

        // Load fade + pop animations
        imanim = AnimationUtils.loadAnimation(this, R.anim.imageanim);
        teanim = AnimationUtils.loadAnimation(this, R.anim.textanim);

        // startAnimation is more reliable than setAnimation
        imageView.startAnimation(imanim);
        textView.startAnimation(teanim);

        // Navigate after 3s
        new Handler().postDelayed(() -> {
            SharedPreferences prefs = getSharedPreferences("UserPrefs", MODE_PRIVATE);
            boolean isSubmitted = prefs.getBoolean("isInfoSubmitted", false);

            Intent intent = isSubmitted
                    ? new Intent(splash.this, Dashboard.class)
                    : new Intent(splash.this, UserInfoActivity.class);
            startActivity(intent);
            finish();
        }, 3000);
    }
}