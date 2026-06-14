package com.example.sleepapnea2;

import android.animation.ObjectAnimator;
import android.content.Intent;
import android.os.Bundle;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.view.GestureDetectorCompat;
import com.example.sleepapnea2.NotchedNavBar;

public class Dashboard extends AppCompatActivity {

    private LinearLayout smartSidebar;
    private LinearLayout sidebarTabContainer;
    private View sidebarOverlay;
    private View sidebarTab;
    private boolean isSidebarOpen = false;
    private GestureDetectorCompat gestureDetector;

    // Nav bubble views
    private View bubbleHome, bubbleInsomnia, bubbleSleepApnea, bubbleUser;
    private View iconHome, iconInsomnia, iconSleepApnea, iconUser;
    private NotchedNavBar notchedNavBar;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_dashboard);

        smartSidebar       = findViewById(R.id.smartSidebar);
        sidebarOverlay     = findViewById(R.id.sidebarOverlay);
        sidebarTab         = findViewById(R.id.sidebarTab);
        sidebarTabContainer = findViewById(R.id.sidebarTabContainer);

        // Setup GestureDetector for reliable swipe detection
        gestureDetector = new GestureDetectorCompat(this,
                new GestureDetector.SimpleOnGestureListener() {

                    private static final int SWIPE_MIN_DISTANCE = 80;
                    private static final int SWIPE_MIN_VELOCITY = 100;

                    @Override
                    public boolean onFling(MotionEvent e1, MotionEvent e2,
                                           float velocityX, float velocityY) {
                        if (e1 == null || e2 == null) return false;

                        float deltaX = e2.getX() - e1.getX();
                        float deltaY = Math.abs(e2.getY() - e1.getY());

                        // Ignore mostly-vertical swipes
                        if (deltaY > Math.abs(deltaX)) return false;

                        // Swipe RIGHT from left edge → open
                        if (!isSidebarOpen
                                && deltaX > SWIPE_MIN_DISTANCE
                                && Math.abs(velocityX) > SWIPE_MIN_VELOCITY
                                && e1.getX() < 120) {
                            openSidebar();
                            return true;
                        }

                        // Swipe LEFT while open → close
                        if (isSidebarOpen
                                && deltaX < -SWIPE_MIN_DISTANCE
                                && Math.abs(velocityX) > SWIPE_MIN_VELOCITY) {
                            closeSidebar();
                            return true;
                        }

                        return false;
                    }
                });

        // Tap the tab to open
        sidebarTab.setOnClickListener(v -> openSidebar());

        // Tap overlay to close
        sidebarOverlay.setOnClickListener(v -> closeSidebar());

        // Sidebar: Track Your Sleep
        findViewById(R.id.btnSidebarTrackSleep).setOnClickListener(v -> {
            closeSidebar();
            startActivity(new Intent(Dashboard.this, SleepDurationActivity.class));
        });

        // Sidebar: Count Your BMI
        findViewById(R.id.btnSidebarBMI).setOnClickListener(v -> {
            closeSidebar();
            // Replace BMIActivity.class with your actual BMI activity name
            startActivity(new Intent(Dashboard.this, BMICalculatorActivity.class));
        });

        // Nav bubble references
        bubbleHome       = findViewById(R.id.bubbleHome);
        bubbleInsomnia   = findViewById(R.id.bubbleInsomnia);
        bubbleSleepApnea = findViewById(R.id.bubbleSleepApnea);
        bubbleUser       = findViewById(R.id.bubbleUser);
        iconHome         = findViewById(R.id.iconHome);
        iconInsomnia     = findViewById(R.id.iconInsomnia);
        iconSleepApnea   = findViewById(R.id.iconSleepApnea);
        iconUser         = findViewById(R.id.iconUser);
        notchedNavBar    = findViewById(R.id.notchedNavBar);

        // Bottom Navigation
        findViewById(R.id.btnHome).setOnClickListener(v -> setActiveNav(0));
        findViewById(R.id.btnInsomnia).setOnClickListener(v -> setActiveNav(1));
        findViewById(R.id.btnSleepApnea).setOnClickListener(v -> {
            setActiveNav(2);
            startActivity(new Intent(this, sleep_apnea_start.class));
        });
        findViewById(R.id.btnUser).setOnClickListener(v -> setActiveNav(3));


    }

    // Route ALL touch events through GestureDetector
    @Override
    public boolean dispatchTouchEvent(MotionEvent event) {
        gestureDetector.onTouchEvent(event);
        return super.dispatchTouchEvent(event);
    }

    private void openSidebar() {
        if (isSidebarOpen) return;
        isSidebarOpen = true;

        sidebarTabContainer.setVisibility(View.GONE);
        smartSidebar.setVisibility(View.VISIBLE);
        sidebarOverlay.setVisibility(View.VISIBLE);

        smartSidebar.post(() -> {
            smartSidebar.setTranslationX(-smartSidebar.getWidth());
            ObjectAnimator slideIn = ObjectAnimator.ofFloat(
                    smartSidebar, "translationX", 0f);
            slideIn.setDuration(300);
            slideIn.setInterpolator(new DecelerateInterpolator());
            slideIn.start();
        });

        sidebarOverlay.setAlpha(0f);
        sidebarOverlay.animate().alpha(1f).setDuration(300).start();
    }

    private void setActiveNav(int index) {
        View[] bubbles = {bubbleHome, bubbleInsomnia, bubbleSleepApnea, bubbleUser};
        View[] icons   = {iconHome, iconInsomnia, iconSleepApnea, iconUser};
        for (int i = 0; i < bubbles.length; i++) {
            bubbles[i].setVisibility(i == index ? View.VISIBLE : View.GONE);
            icons[i].setVisibility(i == index ? View.GONE : View.VISIBLE);
        }
        // Animate the notch to the new tab
        if (notchedNavBar != null) notchedNavBar.setActiveIndex(index);

        // Move the active bubble to the correct slot horizontally
        moveBubbleToSlot(bubbles[index], index);
    }

    private void moveBubbleToSlot(View bubble, int index) {
        // Bubble position is handled by layout weight — no extra work needed
        // The FrameLayout slots handle centering automatically
    }

    private void closeSidebar() {
        if (!isSidebarOpen) return;
        isSidebarOpen = false;

        int sidebarWidth = smartSidebar.getWidth();
        ObjectAnimator slideOut = ObjectAnimator.ofFloat(
                smartSidebar, "translationX", -sidebarWidth);
        slideOut.setDuration(300);
        slideOut.setInterpolator(new DecelerateInterpolator());
        slideOut.start();

        sidebarOverlay.animate().alpha(0f).setDuration(300).withEndAction(() -> {
            smartSidebar.setVisibility(View.GONE);
            sidebarOverlay.setVisibility(View.GONE);
            sidebarTabContainer.setVisibility(View.VISIBLE);
        }).start();
    }
}