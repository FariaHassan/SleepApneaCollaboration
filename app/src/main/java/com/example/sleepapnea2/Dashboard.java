package com.example.sleepapnea2;

import android.animation.ObjectAnimator;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.view.GestureDetectorCompat;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;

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

    // ---- Dashboard content views (new — nothing above was touched) ----
    private TextView tvGreeting, tvTodayDate;
    private TextView tvStatSleep, tvStatMood, tvStatQuality;
    private View cardEmptyState, contentGroup;
    private TextView tvBedtimeTarget, tvBedtimeCountdown, tvBedtimeHint, tvCaffeineCutoff;
    private TextView tvGoalTarget, tvGoalSummary, tvSleepDebt, tvSleepDebtNote, tvDebtPayoff;
    private SleepGoalWeekView sleepGoalWeek;
    private TextView tvWeekNights, tvChipSleep, tvChipStress, tvChipQuality, tvWeekCompareNote;
    private TextView tvDragFactor, tvDragDetail, tvConsistencyLabel, tvConsistencyDetail;
    private TextView tvHeatmapSummary;
    private MonthHeatmapView monthHeatmap;
    private TextView tvBadgeCount, tvBadge1, tvBadge2, tvBadge3, tvBadge4;
    private TextView tvBadge1Label, tvBadge2Label, tvBadge3Label, tvBadge4Label;
    private ProfileCompletionRingView profileRing;
    private ProfileAvatarView profileAvatar;
    private TextView tvProfilePercent, tvProfileMissing;
    private TextView tvVitalsDate, tvVitalsEmpty, tvVitalHeart, tvVitalSteps, tvVitalBp;
    private View vitalsRow;

    /** Re-renders the bedtime countdown while the dashboard is on screen. */
    private final Handler bedtimeTicker = new Handler(Looper.getMainLooper());

    /** The model, and this dashboard, both work on a 7-day window. */
    private static final int WINDOW_DAYS = 7;
    /** Used when the user hasn't set a sleep goal in their profile yet. */
    private static final float DEFAULT_GOAL_HOURS = 8f;
    /** How long after the target time we still call it "past your bedtime". */
    private static final long PAST_BEDTIME_WINDOW_MS = 6L * 60 * 60 * 1000;
    /** Caffeine's half-life means the last cup wants roughly this much room. */
    private static final int CAFFEINE_CUTOFF_HOURS = 6;
    /** More than this in one night wrecks the following night's timing. */
    private static final float MAX_ONE_NIGHT_CATCHUP = 2f;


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
        findViewById(R.id.btnInsomnia).setOnClickListener(v ->{
            setActiveNav(1);
            startActivity(new Intent(this, insomnia_front_page.class));
        });
        findViewById(R.id.btnSleepApnea).setOnClickListener(v -> {
            setActiveNav(2);
            startActivity(new Intent(this, sleep_apnea_start.class));
        });
        findViewById(R.id.btnUser).setOnClickListener(v -> {
            setActiveNav(3);
            startActivity(new Intent(this, UserProfileActivity.class));
        });

        // ---- new dashboard content ----
        bindDashboardContent();
    }

    /**
     * Refreshes on every return to the dashboard, so logging a night and
     * coming back shows the new water level straight away.
     */
    @Override
    protected void onResume() {
        super.onResume();
        refreshDashboardContent();
        startBedtimeTicker();
    }

    @Override
    protected void onPause() {
        super.onPause();
        bedtimeTicker.removeCallbacksAndMessages(null);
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

    // ══════════════════════════════════════════════════════════════
    //  DASHBOARD CONTENT
    //  Everything below is new. It reads from what the app already
    //  stores — UserPrefs, GoalPrefs, SleepPrefs and the two Room
    //  tables — so nothing here is placeholder data.
    // ══════════════════════════════════════════════════════════════

    private void bindDashboardContent() {
        tvGreeting         = findViewById(R.id.tvGreeting);
        tvTodayDate        = findViewById(R.id.tvTodayDate);
        tvStatSleep        = findViewById(R.id.tvStatSleep);
        tvStatMood         = findViewById(R.id.tvStatMood);
        tvStatQuality      = findViewById(R.id.tvStatQuality);

        cardEmptyState     = findViewById(R.id.cardEmptyState);
        contentGroup       = findViewById(R.id.contentGroup);

        tvBedtimeTarget    = findViewById(R.id.tvBedtimeTarget);
        tvBedtimeCountdown = findViewById(R.id.tvBedtimeCountdown);
        tvBedtimeHint      = findViewById(R.id.tvBedtimeHint);
        tvCaffeineCutoff   = findViewById(R.id.tvCaffeineCutoff);

        tvGoalTarget       = findViewById(R.id.tvGoalTarget);
        tvGoalSummary      = findViewById(R.id.tvGoalSummary);
        tvSleepDebt        = findViewById(R.id.tvSleepDebt);
        tvSleepDebtNote    = findViewById(R.id.tvSleepDebtNote);
        tvDebtPayoff       = findViewById(R.id.tvDebtPayoff);
        sleepGoalWeek      = findViewById(R.id.sleepGoalWeek);

        tvWeekNights       = findViewById(R.id.tvWeekNights);
        tvChipSleep        = findViewById(R.id.tvChipSleep);
        tvChipStress       = findViewById(R.id.tvChipStress);
        tvChipQuality      = findViewById(R.id.tvChipQuality);
        tvWeekCompareNote  = findViewById(R.id.tvWeekCompareNote);
        tvDragFactor       = findViewById(R.id.tvDragFactor);
        tvDragDetail       = findViewById(R.id.tvDragDetail);
        tvConsistencyLabel = findViewById(R.id.tvConsistencyLabel);
        tvConsistencyDetail= findViewById(R.id.tvConsistencyDetail);

        tvHeatmapSummary   = findViewById(R.id.tvHeatmapSummary);
        monthHeatmap       = findViewById(R.id.monthHeatmap);

        tvBadgeCount       = findViewById(R.id.tvBadgeCount);
        tvBadge1           = findViewById(R.id.tvBadge1);
        tvBadge2           = findViewById(R.id.tvBadge2);
        tvBadge3           = findViewById(R.id.tvBadge3);
        tvBadge4           = findViewById(R.id.tvBadge4);
        tvBadge1Label      = findViewById(R.id.tvBadge1Label);
        tvBadge2Label      = findViewById(R.id.tvBadge2Label);
        tvBadge3Label      = findViewById(R.id.tvBadge3Label);
        tvBadge4Label      = findViewById(R.id.tvBadge4Label);

        profileRing        = findViewById(R.id.profileRing);
        profileAvatar      = findViewById(R.id.profileAvatar);
        tvProfilePercent   = findViewById(R.id.tvProfilePercent);
        tvProfileMissing   = findViewById(R.id.tvProfileMissing);

        tvVitalsDate       = findViewById(R.id.tvVitalsDate);
        tvVitalsEmpty      = findViewById(R.id.tvVitalsEmpty);
        vitalsRow          = findViewById(R.id.vitalsRow);
        tvVitalHeart       = findViewById(R.id.tvVitalHeart);
        tvVitalSteps       = findViewById(R.id.tvVitalSteps);
        tvVitalBp          = findViewById(R.id.tvVitalBp);

        findViewById(R.id.btnLogToday).setOnClickListener(v ->
                startActivity(new Intent(this, Insomnia_input.class)));

        findViewById(R.id.btnEmptyStart).setOnClickListener(v ->
                startActivity(new Intent(this, Insomnia_input.class)));

        // No bedtime set yet? Tapping the card takes them where they set it.
        findViewById(R.id.cardBedtime).setOnClickListener(v -> {
            String bedtime = getSharedPreferences("GoalPrefs", MODE_PRIVATE)
                    .getString("GOAL_BEDTIME", "");
            if (bedtime == null || bedtime.trim().isEmpty()) {
                startActivity(new Intent(this, UserProfileActivity.class));
            }
        });

        findViewById(R.id.btnSeeAllBadges).setOnClickListener(v ->
                showAllMilestonesDialog());

        findViewById(R.id.cardProfile).setOnClickListener(v ->
                startActivity(new Intent(this, UserProfileActivity.class)));

        findViewById(R.id.cardVitals).setOnClickListener(v ->
                startActivity(new Intent(this, sleep_apnea_start.class)));
    }

    private void refreshDashboardContent() {
        if (tvGreeting == null) return;      // not bound yet

        List<InsomniaRecord> all = allRecords();
        float goal = goalHours();

        showGreeting();
        showEmptyState(all);
        showSnapshot(all);
        showBedtime();
        showSleepGoals(all, goal);
        showThisWeek(all, goal);
        showHeatmap(all, goal);
        showMilestones(all, goal);
        showProfile();
        showVitals();
    }

    /**
     * With no entries at all, every card below would read "—", an empty ring
     * of circles and "Not set" — which looks broken rather than new. So the
     * whole stack is swapped for one card that explains what to do first.
     */
    private void showEmptyState(List<InsomniaRecord> all) {
        boolean empty = (all == null || all.isEmpty());
        cardEmptyState.setVisibility(empty ? View.VISIBLE : View.GONE);
        contentGroup.setVisibility(empty ? View.GONE : View.VISIBLE);
    }

    /** "Good morning, Faria" — greeting follows the clock, name follows prefs. */
    private void showGreeting() {
        String name = getSharedPreferences("UserPrefs", MODE_PRIVATE)
                .getString("SAVED_NAME", "");

        int hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        String part;
        if (hour >= 5 && hour < 12)       part = "Good morning";
        else if (hour >= 12 && hour < 17) part = "Good afternoon";
        else if (hour >= 17 && hour < 21) part = "Good evening";
        else                              part = "Good night";

        tvGreeting.setText(name.isEmpty() ? part : part + ", " + name);

        tvTodayDate.setText(new SimpleDateFormat("EEEE, d MMMM", Locale.getDefault())
                .format(new Date()));
    }

    /**
     * The three figures under the greeting: how long they slept, how they
     * felt, and how good they rated the night. All three come straight from
     * the most recent logged entry — no derived or inverted numbers.
     */
    private void showSnapshot(List<InsomniaRecord> all) {
        InsomniaRecord latest = (all == null || all.isEmpty()) ? null : all.get(0);

        String sleepText = null;
        if (latest != null && latest.getSleepDuration() != null
                && !latest.getSleepDuration().isEmpty()) {
            sleepText = latest.getSleepDuration();
        } else {
            float saved = getSharedPreferences("SleepPrefs", MODE_PRIVATE)
                    .getFloat("GLOBAL_SLEEP_DURATION", 0f);
            if (saved > 0f) sleepText = formatHoursMinutes(saved);
        }
        tvStatSleep.setText(sleepText != null ? sleepText : "—");

        tvStatMood.setText(latest != null ? moodFrom(latest.getStress()) : "—");

        String qualityText = "—";
        if (latest != null) {
            float q = parseToFloat(latest.getQuality(), -1f);
            if (q >= 0f) qualityText = Math.round(q) + "/10";
        }
        tvStatQuality.setText(qualityText);
    }

    // ══════════════════════════════════════════════════════════════
    //  BEDTIME COUNTDOWN + CAFFEINE CUTOFF
    // ══════════════════════════════════════════════════════════════

    /** Redraws the countdown every half minute while the screen is visible. */
    private void startBedtimeTicker() {
        bedtimeTicker.removeCallbacksAndMessages(null);
        bedtimeTicker.post(new Runnable() {
            @Override
            public void run() {
                showBedtime();
                bedtimeTicker.postDelayed(this, 30_000);
            }
        });
    }

    /**
     * "Bedtime in 2h 15m" before the target, "40m past your bedtime" after.
     *
     * The awkward case is the small hours: at 1 AM with an 11 PM bedtime, the
     * next 11 PM is 22 hours away, but the user is really 2 hours late for
     * last night's. So when today's target is still ahead, yesterday's is
     * checked too, and anything within PAST_BEDTIME_WINDOW_MS counts as late.
     */
    private void showBedtime() {
        if (tvBedtimeCountdown == null) return;

        String raw = getSharedPreferences("GoalPrefs", MODE_PRIVATE)
                .getString("GOAL_BEDTIME", "");
        int[] hm = parseBedtime(raw);

        if (hm == null) {
            tvBedtimeTarget.setText("Not set");
            tvBedtimeCountdown.setText("Set a bedtime");
            tvBedtimeCountdown.setTextColor(Color.parseColor("#9B92CE"));
            tvBedtimeHint.setText("Tap to add one in your profile");
            tvCaffeineCutoff.setText("Set a bedtime to get a caffeine cutoff time");
            return;
        }

        tvBedtimeTarget.setText(formatClock(hm[0], hm[1]));

        Calendar target = Calendar.getInstance();
        target.set(Calendar.HOUR_OF_DAY, hm[0]);
        target.set(Calendar.MINUTE, hm[1]);
        target.set(Calendar.SECOND, 0);
        target.set(Calendar.MILLISECOND, 0);

        long now = System.currentTimeMillis();
        long todayTarget = target.getTimeInMillis();
        long day = 24L * 60 * 60 * 1000;

        long untilNext;
        long pastBy;

        if (todayTarget > now) {
            pastBy = now - (todayTarget - day);      // how late for last night
            untilNext = todayTarget - now;
        } else {
            pastBy = now - todayTarget;
            untilNext = (todayTarget + day) - now;
        }

        if (pastBy >= 0 && pastBy <= PAST_BEDTIME_WINDOW_MS) {
            tvBedtimeCountdown.setText(formatDuration(pastBy) + " past your bedtime");
            tvBedtimeCountdown.setTextColor(Color.parseColor("#ff5768"));
            tvBedtimeHint.setText("Every hour past bedtime is an hour you can't get back");
        } else {
            tvBedtimeCountdown.setText("Bedtime in " + formatDuration(untilNext));
            tvBedtimeCountdown.setTextColor(Color.parseColor("#FFFFFF"));
            tvBedtimeHint.setText(untilNext <= 60L * 60 * 1000
                    ? "Time to wind down — screens away"
                    : "Put screens away 30 minutes before");
        }

        showCaffeineCutoff(hm);
    }

    /**
     * Caffeine has a half-life of roughly five to six hours, so a cup drunk
     * six hours before bed is still a quarter-strength cup at lights-out.
     * Six hours back from the bedtime goal is the practical cutoff.
     */
    private void showCaffeineCutoff(int[] hm) {
        Calendar cutoff = Calendar.getInstance();
        cutoff.set(Calendar.HOUR_OF_DAY, hm[0]);
        cutoff.set(Calendar.MINUTE, hm[1]);
        cutoff.set(Calendar.SECOND, 0);
        cutoff.add(Calendar.HOUR_OF_DAY, -CAFFEINE_CUTOFF_HOURS);

        String time = new SimpleDateFormat("h:mm a", Locale.getDefault())
                .format(cutoff.getTime());

        long now = System.currentTimeMillis();
        if (now > cutoff.getTimeInMillis()) {
            tvCaffeineCutoff.setText("Caffeine cutoff was " + time + " — skip the next cup");
        } else {
            tvCaffeineCutoff.setText("Last coffee by " + time);
        }
    }

    // ══════════════════════════════════════════════════════════════
    //  SLEEP GOALS + DEBT
    // ══════════════════════════════════════════════════════════════

    /**
     * Fills the seven wavy circles.
     *
     * Each circle is one logged night: water level = that night's sleep ÷ the
     * goal set in the profile. Slept 4 of 8 hours and the circle sits half
     * full. Days with no entry stay empty rather than being guessed at.
     */
    private void showSleepGoals(List<InsomniaRecord> all, float goal) {
        tvGoalTarget.setText(formatHoursMinutes(goal) + "/day");

        List<InsomniaRecord> week = slice(all, 0, WINDOW_DAYS);

        float[] fractions = new float[WINDOW_DAYS];
        boolean[] logged  = new boolean[WINDOW_DAYS];
        String[] labels   = new String[WINDOW_DAYS];
        for (int i = 0; i < WINDOW_DAYS; i++) labels[i] = "·";

        int reached = 0;
        for (int i = 0; i < week.size(); i++) {
            InsomniaRecord rec = week.get(i);
            // week is newest-first; lay it out oldest-left so the most recent
            // night sits at the right-hand end of the row
            int slot = WINDOW_DAYS - 1 - i;

            float hours = parseSleepHours(rec.getSleepDuration());
            fractions[slot] = hours / goal;
            logged[slot] = true;
            labels[slot] = dayInitial(rec.getDate(), slot);

            if (fractions[slot] >= 1f) reached++;
        }

        if (sleepGoalWeek != null) sleepGoalWeek.setWeek(fractions, logged, labels);

        if (week.isEmpty()) {
            tvGoalSummary.setText("No nights logged yet — log one to start the week");
        } else if (reached == 0) {
            tvGoalSummary.setText("Goal not reached yet this week");
        } else {
            tvGoalSummary.setText(reached + (reached == 1 ? " day" : " days")
                    + " reached your sleep goal");
        }

        showSleepDebt(week, goal);
    }

    /**
     * Sleep debt = the hours the goal asked for, minus the hours actually
     * slept, across the nights that were logged.
     *
     * Only logged nights count. Counting the gaps would invent a debt for
     * days the user never told us about, and a missing entry is not the same
     * thing as a missed night.
     */
    private void showSleepDebt(List<InsomniaRecord> week, float goal) {
        if (week.isEmpty()) {
            tvSleepDebt.setText("—");
            tvSleepDebt.setTextColor(Color.parseColor("#9B92CE"));
            tvSleepDebtNote.setText("log a night to start tracking");
            tvDebtPayoff.setText("");
            return;
        }

        int nights = week.size();
        float slept = 0f;
        for (InsomniaRecord rec : week) slept += parseSleepHours(rec.getSleepDuration());

        float debt = (goal * nights) - slept;      // positive = behind

        tvSleepDebtNote.setText("across " + nights + (nights == 1 ? " night" : " nights"));

        if (Math.abs(debt) < 0.05f) {
            tvSleepDebt.setText("On track");
            tvSleepDebt.setTextColor(Color.parseColor("#10B981"));
            tvDebtPayoff.setText("Keep doing what you're doing.");
        } else if (debt > 0f) {
            tvSleepDebt.setText("−" + formatHoursMinutes(debt));
            tvSleepDebt.setTextColor(Color.parseColor(debt >= goal ? "#ff5768" : "#ffbf65"));
            showDebtPayoff(debt, goal);
        } else {
            tvSleepDebt.setText("+" + formatHoursMinutes(-debt));
            tvSleepDebt.setTextColor(Color.parseColor("#10B981"));
            tvDebtPayoff.setText("You're ahead of your goal this week.");
        }
    }

    /**
     * Turns the debt figure into something the user can act on tonight.
     *
     * Debt bigger than about two hours is deliberately NOT presented as a
     * one-night fix. Sleeping eleven hours to "catch up" wrecks the next
     * night's timing, so past that point it's spread across several nights.
     */
    private void showDebtPayoff(float debt, float goal) {
        if (debt <= MAX_ONE_NIGHT_CATCHUP) {
            tvDebtPayoff.setText("Sleep " + formatHoursMinutes(goal + debt)
                    + " tonight to clear it");
        } else {
            int nights = (int) Math.ceil(debt / MAX_ONE_NIGHT_CATCHUP);
            float extraPerNight = debt / nights;
            tvDebtPayoff.setText("Too much to repay in one night — add "
                    + formatHoursMinutes(extraPerNight) + " a night for the next "
                    + nights + " nights");
        }
    }

    // ══════════════════════════════════════════════════════════════
    //  THIS WEEK: comparison, biggest drag, consistency
    // ══════════════════════════════════════════════════════════════

    private void showThisWeek(List<InsomniaRecord> all, float goal) {
        List<InsomniaRecord> thisWeek = slice(all, 0, WINDOW_DAYS);
        List<InsomniaRecord> lastWeek = slice(all, WINDOW_DAYS, WINDOW_DAYS * 2);

        tvWeekNights.setText(thisWeek.size()
                + (thisWeek.size() == 1 ? " night" : " nights"));

        showWeekComparison(thisWeek, lastWeek);
        showBiggestDrag(thisWeek);
        showConsistency(thisWeek);
    }

    /**
     * Three chips comparing this week's averages with last week's.
     *
     * Sleep and quality going up is good; stress going up is not — so the
     * arrow direction and the colour are decided separately per metric.
     */
    private void showWeekComparison(List<InsomniaRecord> thisWeek,
                                    List<InsomniaRecord> lastWeek) {
        float sleepNow   = avgSleep(thisWeek);
        float stressNow  = avgStress(thisWeek);
        float qualityNow = avgQuality(thisWeek);

        if (lastWeek.isEmpty()) {
            tvChipSleep.setText("Sleep " + formatHoursMinutes(sleepNow));
            tvChipStress.setText(String.format(Locale.US, "Stress %.1f", stressNow));
            tvChipQuality.setText(String.format(Locale.US, "Quality %.1f", qualityNow));
            setChipColor(tvChipSleep, 0);
            setChipColor(tvChipStress, 0);
            setChipColor(tvChipQuality, 0);
            tvWeekCompareNote.setText("Log another week to see week-over-week changes");
            return;
        }

        float sleepDiff   = sleepNow - avgSleep(lastWeek);
        float stressDiff  = stressNow - avgStress(lastWeek);
        float qualityDiff = qualityNow - avgQuality(lastWeek);

        tvChipSleep.setText("Sleep " + arrow(sleepDiff) + " "
                + formatHoursMinutes(Math.abs(sleepDiff)));
        tvChipStress.setText(String.format(Locale.US, "Stress %s %.1f",
                arrow(stressDiff), Math.abs(stressDiff)));
        tvChipQuality.setText(String.format(Locale.US, "Quality %s %.1f",
                arrow(qualityDiff), Math.abs(qualityDiff)));

        setChipColor(tvChipSleep, sleepDiff);        // more sleep = better
        setChipColor(tvChipStress, -stressDiff);     // less stress = better
        setChipColor(tvChipQuality, qualityDiff);    // higher rating = better

        tvWeekCompareNote.setText("compared with the 7 nights before");
    }

    private String arrow(float diff) {
        if (Math.abs(diff) < 0.01f) return "→";
        return diff > 0 ? "↑" : "↓";
    }

    /** @param goodness positive when the change is an improvement */
    private void setChipColor(TextView chip, float goodness) {
        if (Math.abs(goodness) < 0.01f) chip.setTextColor(Color.parseColor("#E6E1FF"));
        else if (goodness > 0)          chip.setTextColor(Color.parseColor("#6EE7B7"));
        else                            chip.setTextColor(Color.parseColor("#FCA5A5"));
    }

    /**
     * Which habit is costing this user the most sleep right now.
     *
     * The weights are the same buckets insomnia_result uses for its fallback
     * score, so the dashboard and the result screen never disagree about
     * which factor is the problem. Whichever bucket contributes the most
     * points to the week's averages is the one named here.
     */
    private void showBiggestDrag(List<InsomniaRecord> week) {
        if (week.size() < 2) {
            tvDragFactor.setText("—");
            tvDragDetail.setText("Log at least 2 nights to spot a pattern");
            return;
        }

        float sleep   = avgSleep(week);
        float quality = avgQuality(week);
        float stress  = avgStress(week);
        float caffeine = avgOf(week, FIELD_CAFFEINE);
        float screen   = avgOf(week, FIELD_SCREEN);
        float work     = avgOf(week, FIELD_WORK);

        String bestName = null;
        String bestDetail = null;
        float bestScore = 0f;

        float s;

        // sleep duration — max 25
        s = 0f;
        if      (sleep < 5.0f) s = 25f;
        else if (sleep < 6.0f) s = 20f;
        else if (sleep < 6.5f) s = 14f;
        else if (sleep < 7.0f) s = 8f;
        else if (sleep > 9.5f) s = 8f;
        else if (sleep > 9.0f) s = 5f;
        if (s > bestScore) {
            bestScore = s; bestName = "Sleep length";
            bestDetail = "Averaging " + formatHoursMinutes(sleep) + " a night this week";
        }

        // self-rated quality — max 22.5
        s = (10f - Math.min(10f, Math.max(1f, quality))) * 2.5f;
        if (s > bestScore) {
            bestScore = s; bestName = "Sleep quality";
            bestDetail = String.format(Locale.US,
                    "You're rating your nights %.1f out of 10", quality);
        }

        // stress — max 20
        s = Math.min(10f, Math.max(0f, stress)) * 2f;
        if (s > bestScore) {
            bestScore = s; bestName = "Stress";
            bestDetail = String.format(Locale.US, "Averaging %.1f out of 10", stress);
        }

        // caffeine — max 12
        s = 0f;
        if      (caffeine >= 400f) s = 12f;
        else if (caffeine >= 250f) s = 9f;
        else if (caffeine >= 150f) s = 6f;
        else if (caffeine >= 80f)  s = 3f;
        if (s > bestScore) {
            bestScore = s; bestName = "Caffeine";
            bestDetail = "Averaging " + Math.round(caffeine) + " mg a day";
        }

        // screen time — max 12
        s = 0f;
        if      (screen >= 120f) s = 12f;
        else if (screen >= 60f)  s = 8f;
        else if (screen >= 30f)  s = 5f;
        if (s > bestScore) {
            bestScore = s; bestName = "Screen time";
            bestDetail = "Averaging " + Math.round(screen) + " min before bed";
        }

        // work hours — max 8
        s = 0f;
        if      (work >= 12f) s = 8f;
        else if (work >= 10f) s = 5f;
        else if (work >= 9f)  s = 3f;
        if (s > bestScore) {
            bestScore = s; bestName = "Work hours";
            bestDetail = String.format(Locale.US, "Averaging %.1f hrs a day", work);
        }

        if (bestName == null || bestScore <= 0f) {
            tvDragFactor.setText("Nothing major");
            tvDragFactor.setTextColor(Color.parseColor("#10B981"));
            tvDragDetail.setText("None of your habits stand out as a problem this week");
        } else {
            tvDragFactor.setText(bestName);
            tvDragFactor.setTextColor(Color.parseColor("#ff96cf"));
            tvDragDetail.setText(bestDetail);
        }
    }

    /**
     * How steady the nights are, not how long they are.
     *
     * Two people can both average seven hours: one sleeps seven every night,
     * the other alternates four and ten. The second is far worse off, and an
     * average alone would never show it — so this reports the spread.
     */
    private void showConsistency(List<InsomniaRecord> week) {
        if (week.size() < 2) {
            tvConsistencyLabel.setText("—");
            tvConsistencyLabel.setTextColor(Color.parseColor("#9B92CE"));
            tvConsistencyDetail.setText("Log at least 2 nights to measure this");
            return;
        }

        float mean = avgSleep(week);
        float sumSq = 0f;
        for (InsomniaRecord rec : week) {
            float d = parseSleepHours(rec.getSleepDuration()) - mean;
            sumSq += d * d;
        }
        float sd = (float) Math.sqrt(sumSq / week.size());

        String label;
        int color;
        if (sd <= 0.5f)      { label = "Very consistent"; color = Color.parseColor("#10B981"); }
        else if (sd <= 1.0f) { label = "Fairly consistent"; color = Color.parseColor("#00E5FF"); }
        else if (sd <= 1.5f) { label = "A bit irregular";  color = Color.parseColor("#ffbf65"); }
        else                 { label = "Irregular";        color = Color.parseColor("#ff5768"); }

        tvConsistencyLabel.setText(label);
        tvConsistencyLabel.setTextColor(color);
        tvConsistencyDetail.setText("Your nights vary by about "
                + formatHoursMinutes(sd) + " either side of average");
    }

    // ══════════════════════════════════════════════════════════════
    //  FIVE-WEEK HEATMAP
    // ══════════════════════════════════════════════════════════════

    /**
     * Lays the last 35 calendar days onto a 5x7 grid, columns being weekdays.
     *
     * Entries are matched to real calendar days rather than just taken in
     * order, so a gap in logging shows up as a gap in the grid instead of
     * silently shifting every later night one square to the left.
     */
    private void showHeatmap(List<InsomniaRecord> all, float goal) {
        if (monthHeatmap == null) return;

        int cells = MonthHeatmapView.CELLS;
        float[] fractions = new float[cells];
        boolean[] logged = new boolean[cells];

        Calendar today = Calendar.getInstance();
        stripTime(today);
        // Sunday is column 0, matching the letters drawn above the grid
        int todayCol = today.get(Calendar.DAY_OF_WEEK) - 1;
        int todayCell = (MonthHeatmapView.WEEKS - 1) * MonthHeatmapView.COLS + todayCol;

        SimpleDateFormat parser = new SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault());
        int loggedCount = 0;

        if (all != null) {
            for (InsomniaRecord rec : all) {
                Calendar c = parseDay(rec.getDate(), parser);
                if (c == null) continue;

                long daysAgo = daysBetween(c, today);
                if (daysAgo < 0) continue;

                int cell = (int) (todayCell - daysAgo);
                if (cell < 0 || cell >= cells) continue;
                if (logged[cell]) continue;          // keep the newest entry for that day

                fractions[cell] = parseSleepHours(rec.getSleepDuration()) / goal;
                logged[cell] = true;
                loggedCount++;
            }
        }

        monthHeatmap.setMonth(fractions, logged, todayCell);
        tvHeatmapSummary.setText(loggedCount + (loggedCount == 1 ? " night" : " nights"));
    }

    // ══════════════════════════════════════════════════════════════
    //  MILESTONES
    // ══════════════════════════════════════════════════════════════

    /**
     * Badges rather than a streak.
     *
     * A streak punishes one missed night by resetting to zero, which tends to
     * make people abandon the app entirely. Badges only ever accumulate.
     *
     * The card shows the first four; the rest — the long-haul night counts and
     * the habit-based ones — live behind "See all milestones", so the card
     * stays readable but never runs out of things to earn.
     */
    private void showMilestones(List<InsomniaRecord> all, float goal) {
        List<Milestone> catalogue = buildMilestones(all, goal);

        TextView[] badges = {tvBadge1, tvBadge2, tvBadge3, tvBadge4};
        TextView[] labels = {tvBadge1Label, tvBadge2Label, tvBadge3Label, tvBadge4Label};

        for (int i = 0; i < badges.length && i < catalogue.size(); i++) {
            Milestone m = catalogue.get(i);
            badges[i].setText(m.symbol);
            labels[i].setText(m.shortName);
            setBadge(badges[i], labels[i], m.earned, m.color);
        }

        int earned = 0;
        for (Milestone m : catalogue) if (m.earned) earned++;
        tvBadgeCount.setText(earned + " of " + catalogue.size());
    }

    private void setBadge(TextView badge, TextView label, boolean earned, String color) {
        if (earned) {
            badge.setBackgroundTintList(android.content.res.ColorStateList.valueOf(
                    Color.parseColor(color)));
            badge.setTextColor(Color.parseColor("#141228"));
            label.setTextColor(Color.parseColor("#E6E1FF"));
        } else {
            badge.setBackgroundTintList(android.content.res.ColorStateList.valueOf(
                    Color.parseColor("#2E2757")));
            badge.setTextColor(Color.parseColor("#7E76B0"));
            label.setTextColor(Color.parseColor("#7E76B0"));
        }
    }

    /** One row of the milestone list. */
    private static class Milestone {
        final String symbol, shortName, name, detail, color;
        final boolean earned;

        Milestone(String symbol, String shortName, String name, String detail,
                  String color, boolean earned) {
            this.symbol = symbol;
            this.shortName = shortName;
            this.name = name;
            this.detail = detail;
            this.color = color;
            this.earned = earned;
        }
    }

    /**
     * The full catalogue, in the order they're meant to be earned.
     *
     * Two kinds: night counts, which just need persistence, and habit badges,
     * which need the sleep itself to be good. Mixing them means someone who
     * logs faithfully but sleeps badly still has something to chase, and vice
     * versa.
     */
    private List<Milestone> buildMilestones(List<InsomniaRecord> all, float goal) {
        int total = (all == null) ? 0 : all.size();

        int goalNights = 0;
        if (all != null) {
            for (InsomniaRecord rec : all) {
                if (parseSleepHours(rec.getSleepDuration()) >= goal) goalNights++;
            }
        }

        List<InsomniaRecord> week = slice(all, 0, WINDOW_DAYS);

        // perfect week — a full seven nights, every one of them at goal
        int weekGoalNights = 0;
        float weekSlept = 0f;
        for (InsomniaRecord rec : week) {
            float h = parseSleepHours(rec.getSleepDuration());
            weekSlept += h;
            if (h >= goal) weekGoalNights++;
        }
        boolean perfectWeek = week.size() >= WINDOW_DAYS && weekGoalNights >= WINDOW_DAYS;

        // debt-free week — the seven nights together met the goal
        boolean debtFree = week.size() >= WINDOW_DAYS && weekSlept >= goal * WINDOW_DAYS;

        // steady week — nights clustered tightly around their own average
        boolean steadyWeek = false;
        if (week.size() >= WINDOW_DAYS) {
            float mean = avgSleep(week);
            float sumSq = 0f;
            for (InsomniaRecord rec : week) {
                float d = parseSleepHours(rec.getSleepDuration()) - mean;
                sumSq += d * d;
            }
            steadyWeek = Math.sqrt(sumSq / week.size()) <= 0.5f;
        }

        List<Milestone> list = new ArrayList<>();

        // ── the four on the card ──
        list.add(new Milestone("1", "First night", "First night",
                "Log your first night", "#00E5FF", total >= 1));
        list.add(new Milestone("7", "First week", "First week",
                "Log 7 nights in total", "#A78BFA", total >= 7));
        list.add(new Milestone("30", "30 nights", "One month",
                "Log 30 nights in total", "#ffbf65", total >= 30));
        list.add(new Milestone("★", "Goal night", "Goal night",
                "Hit your sleep goal on any night", "#10B981", goalNights >= 1));

        // ── the long haul ──
        list.add(new Milestone("60", "60 nights", "Two months",
                "Log 60 nights in total", "#34D399", total >= 60));
        list.add(new Milestone("100", "100 nights", "One hundred",
                "Log 100 nights in total", "#FB923C", total >= 100));
        list.add(new Milestone("180", "180 nights", "Half a year",
                "Log 180 nights in total", "#F472B6", total >= 180));
        list.add(new Milestone("365", "365 nights", "Full year",
                "Log 365 nights in total", "#E879F9", total >= 365));

        // ── habit badges, harder than they look ──
        list.add(new Milestone("✓", "10 good", "Ten good nights",
                "Hit your sleep goal on 10 nights", "#22D3EE", goalNights >= 10));
        list.add(new Milestone("☾", "Perfect week", "Perfect week",
                "Hit your goal all 7 nights of a week", "#10B981", perfectWeek));
        list.add(new Milestone("≡", "Steady week", "Steady week",
                "Keep a week's nights within 30m of each other", "#60A5FA", steadyWeek));
        list.add(new Milestone("=", "Debt free", "Debt-free week",
                "End a week with no sleep debt", "#A3E635", debtFree));

        return list;
    }

    /**
     * The full list in a dialog. Built in code rather than a layout file
     * because it's a simple repeating row and the rest of the app's dialogs
     * are built the same way.
     */
    private void showAllMilestonesDialog() {
        List<Milestone> catalogue = buildMilestones(allRecords(), goalHours());

        int pad = dpToPx(20);

        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(pad, dpToPx(12), pad, dpToPx(12));

        for (Milestone m : catalogue) {
            content.addView(buildMilestoneRow(m));
        }

        android.widget.ScrollView scroller = new android.widget.ScrollView(this);
        scroller.addView(content);
        scroller.setBackgroundColor(Color.parseColor("#1E1B3A"));

        int earned = 0;
        for (Milestone m : catalogue) if (m.earned) earned++;

        new android.app.AlertDialog.Builder(this)
                .setTitle("Milestones — " + earned + " of " + catalogue.size())
                .setView(scroller)
                .setPositiveButton("Close", null)
                .show();
    }

    private View buildMilestoneRow(Milestone m) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(android.view.Gravity.CENTER_VERTICAL);
        row.setPadding(0, dpToPx(9), 0, dpToPx(9));

        TextView disc = new TextView(this);
        disc.setText(m.symbol);
        disc.setGravity(android.view.Gravity.CENTER);
        disc.setTypeface(null, android.graphics.Typeface.BOLD);
        disc.setTextSize(m.symbol.length() >= 3 ? 10f : 13f);
        disc.setBackgroundResource(R.drawable.badge_circle);
        disc.setBackgroundTintList(android.content.res.ColorStateList.valueOf(
                Color.parseColor(m.earned ? m.color : "#2E2757")));
        disc.setTextColor(Color.parseColor(m.earned ? "#141228" : "#7E76B0"));

        LinearLayout.LayoutParams discParams =
                new LinearLayout.LayoutParams(dpToPx(38), dpToPx(38));
        discParams.rightMargin = dpToPx(14);
        disc.setLayoutParams(discParams);
        row.addView(disc);

        LinearLayout text = new LinearLayout(this);
        text.setOrientation(LinearLayout.VERTICAL);
        text.setLayoutParams(new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        TextView name = new TextView(this);
        name.setText(m.name);
        name.setTextSize(13f);
        name.setTypeface(null, android.graphics.Typeface.BOLD);
        name.setTextColor(Color.parseColor(m.earned ? "#FFFFFF" : "#9B92CE"));

        TextView detail = new TextView(this);
        detail.setText(m.detail);
        detail.setTextSize(11f);
        detail.setTextColor(Color.parseColor("#7E76B0"));

        text.addView(name);
        text.addView(detail);
        row.addView(text);

        TextView status = new TextView(this);
        status.setText(m.earned ? "Earned" : "Locked");
        status.setTextSize(10f);
        status.setTypeface(null, android.graphics.Typeface.BOLD);
        status.setTextColor(Color.parseColor(m.earned ? "#10B981" : "#5B5480"));
        row.addView(status);

        return row;
    }

    private int dpToPx(int dp) {
        return Math.round(dp * getResources().getDisplayMetrics().density);
    }

    // ══════════════════════════════════════════════════════════════
    //  PROFILE COMPLETENESS
    // ══════════════════════════════════════════════════════════════

    /**
     * The ring is not decoration: BMI feeds the model and the sleep goal is
     * what the wavy circles measure against. An unfinished profile quietly
     * degrades both, so it's worth surfacing.
     */
    private void showProfile() {
        SharedPreferences user = getSharedPreferences("UserPrefs", MODE_PRIVATE);
        SharedPreferences goals = getSharedPreferences("GoalPrefs", MODE_PRIVATE);

        String name   = user.getString("SAVED_NAME", "");
        String gender = user.getString("SAVED_GENDER", "");
        String bmi    = user.getString("SAVED_BMI", "");
        int age       = user.getInt("SAVED_AGE", 0);
        float goalSleep = goals.getFloat("GOAL_SLEEP", 0f);
        String bedtime  = goals.getString("GOAL_BEDTIME", "");

        List<String> missing = new ArrayList<>();
        int filled = 0;

        if (notBlank(name))   filled++; else missing.add("your name");
        if (notBlank(gender)) filled++; else missing.add("gender");
        if (age > 0)          filled++; else missing.add("age");
        if (notBlank(bmi))    filled++; else missing.add("BMI");
        if (goalSleep > 0f)   filled++; else missing.add("a sleep goal");
        if (notBlank(bedtime))filled++; else missing.add("a bedtime");

        int totalFields = 6;
        int percent = Math.round(100f * filled / totalFields);

        if (profileRing != null) profileRing.setProgress((float) filled / totalFields);
        if (profileAvatar != null && notBlank(gender)) profileAvatar.setGender(gender);

        tvProfilePercent.setText("Profile " + percent + "% complete");

        if (missing.isEmpty()) {
            tvProfileMissing.setText("All set — your readings are using everything you've given us");
        } else {
            tvProfileMissing.setText("Add " + joinWithAnd(missing));
        }
    }

    // ══════════════════════════════════════════════════════════════
    //  LATEST VITALS (sleep apnea side)
    // ══════════════════════════════════════════════════════════════

    /**
     * The apnea table records heart rate, steps and blood pressure, none of
     * which appeared anywhere on this screen before. Tapping the card starts
     * a new apnea test.
     */
    private void showVitals() {
        HistoryRecord latest = null;
        try {
            List<HistoryRecord> apnea = AppDatabase.getInstance(this)
                    .historyDao().getAllRecords();       // DESC by id
            if (apnea != null && !apnea.isEmpty()) latest = apnea.get(0);
        } catch (Exception e) {
            Log.e("Dashboard", "could not read apnea history: " + e.getMessage());
        }

        if (latest == null) {
            tvVitalsEmpty.setVisibility(View.VISIBLE);
            vitalsRow.setVisibility(View.GONE);
            tvVitalsDate.setText("");
            return;
        }

        tvVitalsEmpty.setVisibility(View.GONE);
        vitalsRow.setVisibility(View.VISIBLE);

        tvVitalsDate.setText(shortDate(latest.getDate()));
        tvVitalHeart.setText(orDash(latest.getHeartRate()));
        tvVitalSteps.setText(orDash(latest.getSteps()));
        tvVitalBp.setText(orDash(latest.getBp()));
    }

    // ══════════════════════════════════════════════════════════════
    //  DATA HELPERS
    // ══════════════════════════════════════════════════════════════

    private List<InsomniaRecord> allRecords() {
        try {
            return AppDatabase.getInstance(this).insomniaDao().getAllRecords();
        } catch (Exception e) {
            Log.e("Dashboard", "could not read insomnia history: " + e.getMessage());
            return null;
        }
    }

    private float goalHours() {
        float goal = getSharedPreferences("GoalPrefs", MODE_PRIVATE)
                .getFloat("GOAL_SLEEP", 0f);
        return goal > 0f ? goal : DEFAULT_GOAL_HOURS;
    }

    /** Safe sublist — returns an empty list rather than throwing at the edges. */
    private List<InsomniaRecord> slice(List<InsomniaRecord> all, int from, int to) {
        List<InsomniaRecord> out = new ArrayList<>();
        if (all == null) return out;
        for (int i = from; i < to && i < all.size(); i++) out.add(all.get(i));
        return out;
    }

    private float avgSleep(List<InsomniaRecord> list) {
        if (list.isEmpty()) return 0f;
        float sum = 0f;
        for (InsomniaRecord r : list) sum += parseSleepHours(r.getSleepDuration());
        return sum / list.size();
    }

    private float avgQuality(List<InsomniaRecord> list) {
        if (list.isEmpty()) return 0f;
        float sum = 0f;
        for (InsomniaRecord r : list) sum += parseToFloat(r.getQuality(), 5f);
        return sum / list.size();
    }

    private float avgStress(List<InsomniaRecord> list) {
        if (list.isEmpty()) return 0f;
        float sum = 0f;
        for (InsomniaRecord r : list) sum += parseStressLevel(r.getStress());
        return sum / list.size();
    }

    private static final int FIELD_CAFFEINE = 0;
    private static final int FIELD_SCREEN   = 1;
    private static final int FIELD_WORK     = 2;

    private float avgOf(List<InsomniaRecord> list, int field) {
        if (list.isEmpty()) return 0f;
        float sum = 0f;
        for (InsomniaRecord r : list) {
            switch (field) {
                case FIELD_CAFFEINE: sum += parseToFloat(r.getCaffeine(), 0f); break;
                case FIELD_SCREEN:   sum += parseToFloat(r.getScreenTime(), 0f); break;
                default:             sum += parseToFloat(r.getWorkHours(), 8f); break;
            }
        }
        return sum / list.size();
    }

    /** "Anxious · 5/10" -> "Anxious". Falls back to a band off the number. */
    private String moodFrom(String stress) {
        if (stress == null || stress.isEmpty()) return "—";
        int dot = stress.indexOf('·');
        if (dot > 0) {
            String mood = stress.substring(0, dot).trim();
            if (!mood.isEmpty()) return mood;
        }
        float level = parseStressLevel(stress);
        if (level <= 3f) return "Calm";
        if (level <= 6f) return "Neutral";
        return "Tense";
    }

    /** Weekday initial from "12 Jul 2026, 09:14 PM"; index if it won't parse. */
    private String dayInitial(String date, int slot) {
        if (date == null || date.isEmpty()) return String.valueOf(slot + 1);
        try {
            SimpleDateFormat in = new SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault());
            Date d = in.parse(date);
            if (d == null) return String.valueOf(slot + 1);
            String full = new SimpleDateFormat("EEE", Locale.getDefault()).format(d);
            return full.substring(0, 1);
        } catch (Exception e) {
            return String.valueOf(slot + 1);
        }
    }

    /** "12 Jul 2026, 09:14 PM" -> "12 Jul" */
    private String shortDate(String date) {
        if (date == null || date.isEmpty()) return "";
        int comma = date.indexOf(',');
        String head = comma > 0 ? date.substring(0, comma) : date;
        // drop the year so it fits the header
        String[] bits = head.trim().split("\\s+");
        return bits.length >= 2 ? bits[0] + " " + bits[1] : head.trim();
    }

    /** Midnight-aligned Calendar for a stored date string, or null. */
    private Calendar parseDay(String date, SimpleDateFormat parser) {
        if (date == null || date.isEmpty()) return null;
        try {
            Date d = parser.parse(date);
            if (d == null) return null;
            Calendar c = Calendar.getInstance();
            c.setTime(d);
            stripTime(c);
            return c;
        } catch (Exception e) {
            return null;
        }
    }

    private void stripTime(Calendar c) {
        c.set(Calendar.HOUR_OF_DAY, 0);
        c.set(Calendar.MINUTE, 0);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
    }

    /** Whole days from `from` to `to`, both midnight-aligned. */
    private long daysBetween(Calendar from, Calendar to) {
        long diff = to.getTimeInMillis() - from.getTimeInMillis();
        return Math.round(diff / (24.0 * 60 * 60 * 1000));
    }

    /** Parses "7h 30m" into 7.5 hours. */
    private float parseSleepHours(String s) {
        if (s == null || s.trim().isEmpty()) return 0f;
        try {
            s = s.trim();
            int hIdx = s.indexOf('h');
            if (hIdx > 0) {
                float hours = Float.parseFloat(s.substring(0, hIdx).trim());
                float mins = 0f;
                int mIdx = s.indexOf('m', hIdx);
                if (mIdx > hIdx) {
                    String mPart = s.substring(hIdx + 1, mIdx).trim();
                    if (!mPart.isEmpty()) mins = Float.parseFloat(mPart);
                }
                return hours + mins / 60f;
            }
            return Float.parseFloat(s.replace("hrs", "").trim());
        } catch (Exception e) {
            return 0f;
        }
    }

    /** Pulls 5 out of "Anxious · 5/10" or "5/10". */
    private float parseStressLevel(String s) {
        if (s == null || s.isEmpty()) return 5f;
        try {
            int slash = s.indexOf('/');
            if (slash > 0) {
                String numPart = s.substring(0, slash).replaceAll("[^0-9]", " ").trim();
                String[] bits = numPart.split("\\s+");
                return Float.parseFloat(bits[bits.length - 1]);
            }
            return Float.parseFloat(s.trim());
        } catch (Exception e) {
            return 5f;
        }
    }

    private float parseToFloat(String val, float fallback) {
        try {
            return (val != null && !val.trim().isEmpty()) ? Float.parseFloat(val.trim()) : fallback;
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    /**
     * The bedtime goal is typed free-hand in the profile, so this accepts the
     * shapes people actually write: "11:00 PM", "11 pm", "23:00", "9:30pm".
     *
     * @return {hourOfDay, minute}, or null if it can't be read
     */
    private int[] parseBedtime(String raw) {
        if (raw == null) return null;
        String s = raw.trim().toUpperCase(Locale.US);
        if (s.isEmpty()) return null;

        boolean pm = s.contains("PM");
        boolean am = s.contains("AM");
        s = s.replace("AM", "").replace("PM", "").replace(".", "").trim();

        try {
            int hour, minute = 0;
            int colon = s.indexOf(':');
            if (colon > 0) {
                hour = Integer.parseInt(s.substring(0, colon).trim());
                minute = Integer.parseInt(s.substring(colon + 1).trim());
            } else {
                hour = Integer.parseInt(s);
            }

            if (pm && hour < 12) hour += 12;
            if (am && hour == 12) hour = 0;

            if (hour < 0 || hour > 23 || minute < 0 || minute > 59) return null;
            return new int[]{hour, minute};
        } catch (Exception e) {
            return null;
        }
    }

    // ── formatting ──

    private boolean notBlank(String s) { return s != null && !s.trim().isEmpty(); }

    private String orDash(String s) { return notBlank(s) ? s : "—"; }

    /** ["age","BMI","a bedtime"] -> "age, BMI and a bedtime" */
    private String joinWithAnd(List<String> items) {
        if (items.isEmpty()) return "";
        if (items.size() == 1) return items.get(0);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < items.size(); i++) {
            if (i == 0)                        sb.append(items.get(i));
            else if (i == items.size() - 1)    sb.append(" and ").append(items.get(i));
            else                               sb.append(", ").append(items.get(i));
        }
        return sb.toString();
    }

    /** 23:00 -> "11:00 PM" */
    private String formatClock(int hour, int minute) {
        Calendar c = Calendar.getInstance();
        c.set(Calendar.HOUR_OF_DAY, hour);
        c.set(Calendar.MINUTE, minute);
        return new SimpleDateFormat("h:mm a", Locale.getDefault()).format(c.getTime());
    }

    /** 8100000 ms -> "2h 15m" */
    private String formatDuration(long millis) {
        long totalMinutes = Math.max(0, millis / 60000L);
        long h = totalMinutes / 60;
        long m = totalMinutes % 60;
        if (h == 0) return m + "m";
        return h + "h " + m + "m";
    }

    /** 6.33 hours -> "6h 20m" */
    private String formatHoursMinutes(float hours) {
        int totalMinutes = Math.round(Math.abs(hours) * 60);
        int h = totalMinutes / 60;
        int m = totalMinutes % 60;
        if (h == 0) return m + "m";
        return h + "h " + m + "m";
    }
}