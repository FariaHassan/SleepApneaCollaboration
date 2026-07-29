package com.example.sleepapnea2;

import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.text.InputType;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.SwitchCompat;

import java.util.List;
import java.util.Locale;

/**
 * User profile / account screen opened from the Dashboard "User" tab.
 *
 * Pulls together everything the app already knows about the user:
 *   • Profile   – name, age, occupation, gender (drives the animated avatar)
 *   • Goals     – target BMI, target sleep hours, target bedtime (editable)
 *   • Summary   – last sleep, total tests, average BMI/sleep, last score/entry
 *   • Actions   – shortcuts to history / BMI / sleep screens
 *   • Settings  – dark theme + notification toggles, clear data, reset onboarding
 */
public class UserProfileActivity extends AppCompatActivity {

    private static final String USER_PREFS  = "UserPrefs";
    private static final String SLEEP_PREFS = "SleepPrefs";
    private static final String GOAL_PREFS  = "GoalPrefs";

    private ProfileAvatarView avatarView;
    private TextView tvName, tvSubInfo;
    private TextView tvGoalBmi, tvGoalSleep, tvGoalBedtime;
    private TextView tvStatLastSleep, tvStatTotalTests, tvStatAvgBmi,
            tvStatAvgSleep, tvStatLastScore, tvStatLastEntry;
    private SwitchCompat switchKeepAwake, switchNotify;

    private AppDatabase db;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        // Apply the saved "keep screen awake" preference to this window
        boolean keepAwake = getSharedPreferences(GOAL_PREFS, MODE_PRIVATE)
                .getBoolean("KEEP_AWAKE", false);
        applyKeepAwake(keepAwake);

        setContentView(R.layout.activity_user_profile);

        db = AppDatabase.getInstance(this);

        bindViews();
        loadProfile();
        loadGoals();
        loadStats();
        setupActions();
        setupSettings();

        findViewById(R.id.btnBack).setOnClickListener(v -> finish());
    }

    private void bindViews() {
        avatarView       = findViewById(R.id.avatarView);
        tvName           = findViewById(R.id.tvName);
        tvSubInfo        = findViewById(R.id.tvSubInfo);
        tvGoalBmi        = findViewById(R.id.tvGoalBmi);
        tvGoalSleep      = findViewById(R.id.tvGoalSleep);
        tvGoalBedtime    = findViewById(R.id.tvGoalBedtime);
        tvStatLastSleep  = findViewById(R.id.tvStatLastSleep);
        tvStatTotalTests = findViewById(R.id.tvStatTotalTests);
        tvStatAvgBmi     = findViewById(R.id.tvStatAvgBmi);
        tvStatAvgSleep   = findViewById(R.id.tvStatAvgSleep);
        tvStatLastScore  = findViewById(R.id.tvStatLastScore);
        tvStatLastEntry  = findViewById(R.id.tvStatLastEntry);
        switchKeepAwake  = findViewById(R.id.switchKeepAwake);
        switchNotify     = findViewById(R.id.switchNotify);
    }

    // ─────────────────────────────────────────────── PROFILE ──
    private void loadProfile() {
        SharedPreferences p = getSharedPreferences(USER_PREFS, MODE_PRIVATE);
        String name    = p.getString("SAVED_NAME", "User");
        int    age     = p.getInt("SAVED_AGE", -1);
        String occ     = p.getString("SAVED_OCCUPATION", "");
        String gender  = p.getString("SAVED_GENDER", "male");

        tvName.setText((name == null || name.trim().isEmpty()) ? "User" : name);

        StringBuilder sub = new StringBuilder();
        sub.append("Age ").append(age > 0 ? String.valueOf(age) : "—");
        if (occ != null && !occ.isEmpty() && !occ.equalsIgnoreCase("Select Occupation")) {
            sub.append("  ·  ").append(occ);
        }
        tvSubInfo.setText(sub.toString());

        avatarView.setGender(gender);

        findViewById(R.id.btnGenderMale).setOnClickListener(v -> saveGender("male"));
        findViewById(R.id.btnGenderFemale).setOnClickListener(v -> saveGender("female"));
        findViewById(R.id.btnEditName).setOnClickListener(v -> showEditNameDialog());
    }

    private void saveGender(String gender) {
        getSharedPreferences(USER_PREFS, MODE_PRIVATE).edit()
                .putString("SAVED_GENDER", gender).apply();
        avatarView.setGender(gender);
        Toast.makeText(this, "Avatar updated", Toast.LENGTH_SHORT).show();
    }

    private void showEditNameDialog() {
        final EditText input = new EditText(this);
        input.setHint("Your name");
        input.setText(tvName.getText().toString().equals("User") ? "" : tvName.getText().toString());

        new AlertDialog.Builder(this)
                .setTitle("Edit Name")
                .setView(wrap(input))
                .setPositiveButton("Save", (d, w) -> {
                    String name = input.getText().toString().trim();
                    getSharedPreferences(USER_PREFS, MODE_PRIVATE).edit()
                            .putString("SAVED_NAME", name).apply();
                    tvName.setText(name.isEmpty() ? "User" : name);
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    // ─────────────────────────────────────────────── GOALS ──
    private void loadGoals() {
        SharedPreferences g = getSharedPreferences(GOAL_PREFS, MODE_PRIVATE);
        float goalBmi   = g.getFloat("GOAL_BMI", 0f);
        float goalSleep = g.getFloat("GOAL_SLEEP", 0f);
        String bedtime  = g.getString("GOAL_BEDTIME", "");

        // Current BMI (for a "now → goal" hint)
        String curBmi = getSharedPreferences(USER_PREFS, MODE_PRIVATE)
                .getString("SAVED_BMI", "");

        tvGoalBmi.setText(goalBmi > 0
                ? String.format(Locale.getDefault(), "%.1f", goalBmi)
                + (curBmi.isEmpty() ? "" : "  (now " + curBmi + ")")
                : "Not set");
        tvGoalSleep.setText(goalSleep > 0
                ? String.format(Locale.getDefault(), "%.1f h", goalSleep) : "Not set");
        tvGoalBedtime.setText(bedtime.isEmpty() ? "Not set" : bedtime);

        findViewById(R.id.btnEditGoals).setOnClickListener(v -> showEditGoalsDialog());
    }

    private void showEditGoalsDialog() {
        SharedPreferences g = getSharedPreferences(GOAL_PREFS, MODE_PRIVATE);

        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(50, 20, 50, 10);

        final EditText etBmi = new EditText(this);
        etBmi.setHint("Target BMI (e.g. 22.0)");
        etBmi.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        float gb = g.getFloat("GOAL_BMI", 0f);
        if (gb > 0) etBmi.setText(String.valueOf(gb));

        final EditText etSleep = new EditText(this);
        etSleep.setHint("Target sleep hours (e.g. 8)");
        etSleep.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        float gs = g.getFloat("GOAL_SLEEP", 0f);
        if (gs > 0) etSleep.setText(String.valueOf(gs));

        final EditText etBed = new EditText(this);
        etBed.setHint("Target bedtime (e.g. 11:00 PM)");
        etBed.setText(g.getString("GOAL_BEDTIME", ""));

        layout.addView(etBmi);
        layout.addView(etSleep);
        layout.addView(etBed);

        new AlertDialog.Builder(this)
                .setTitle("Set / Edit Goals")
                .setView(layout)
                .setPositiveButton("Save", (d, w) -> {
                    SharedPreferences.Editor e = g.edit();
                    e.putFloat("GOAL_BMI",   parseFloatSafe(etBmi.getText().toString(), 0f));
                    e.putFloat("GOAL_SLEEP", parseFloatSafe(etSleep.getText().toString(), 0f));
                    e.putString("GOAL_BEDTIME", etBed.getText().toString().trim());
                    e.apply();
                    loadGoals();
                    Toast.makeText(this, "Goals saved", Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    // ─────────────────────────────────────────────── STATS ──
    private void loadStats() {
        // Last saved sleep duration
        float lastSleep = getSharedPreferences(SLEEP_PREFS, MODE_PRIVATE)
                .getFloat("GLOBAL_SLEEP_DURATION", 0f);
        tvStatLastSleep.setText(lastSleep > 0
                ? String.format(Locale.getDefault(), "%.1f hrs", lastSleep) : "— hrs");

        List<HistoryRecord>  apnea    = db.historyDao().getAllRecords();     // DESC by id
        List<InsomniaRecord> insomnia = db.insomniaDao().getAllRecords();    // DESC by id

        int total = apnea.size() + insomnia.size();
        tvStatTotalTests.setText(String.valueOf(total));

        // Average BMI across both tables
        float bmiSum = 0f; int bmiCount = 0;
        for (HistoryRecord r : apnea)    { Float b = num(r.getBmi()); if (b != null) { bmiSum += b; bmiCount++; } }
        for (InsomniaRecord r : insomnia){ Float b = num(r.getBmi()); if (b != null) { bmiSum += b; bmiCount++; } }
        tvStatAvgBmi.setText(bmiCount > 0
                ? String.format(Locale.getDefault(), "%.1f", bmiSum / bmiCount) : "—");

        // Average sleep across both tables
        float slSum = 0f; int slCount = 0;
        for (HistoryRecord r : apnea)    { Float s = sleepHours(r.getSleepDuration()); if (s != null) { slSum += s; slCount++; } }
        for (InsomniaRecord r : insomnia){ Float s = sleepHours(r.getSleepDuration()); if (s != null) { slSum += s; slCount++; } }
        tvStatAvgSleep.setText(slCount > 0
                ? String.format(Locale.getDefault(), "%.1f hrs", slSum / slCount) : "— hrs");

        // Last risk score (sleep apnea only — insomnia has no score)
        tvStatLastScore.setText(!apnea.isEmpty()
                ? apnea.get(0).getRiskScore() + "%" : "—");

        // Last entry date — newest across both tables
        String lastEntry = "—";
        if (!apnea.isEmpty())    lastEntry = apnea.get(0).getDate();
        if (!insomnia.isEmpty()) {
            String insDate = insomnia.get(0).getDate();
            if (apnea.isEmpty() || isNewer(insDate, apnea.get(0).getDate())) lastEntry = insDate;
        }
        tvStatLastEntry.setText(lastEntry);
    }

    // ─────────────────────────────────────────────── ACTIONS ──
    private void setupActions() {
        findViewById(R.id.btnApneaHistory).setOnClickListener(v ->
                startActivity(new Intent(this, HistoryActivity.class)));
        findViewById(R.id.btnInsomniaHistory).setOnClickListener(v ->
                startActivity(new Intent(this, InsomniaHistoryActivity.class)));
        findViewById(R.id.btnRecalcBmi).setOnClickListener(v ->
                startActivity(new Intent(this, BMICalculatorActivity.class)));
        findViewById(R.id.btnUpdateSleep).setOnClickListener(v ->
                startActivity(new Intent(this, SleepDurationActivity.class)));
    }

    // ─────────────────────────────────────────────── SETTINGS ──
    private void setupSettings() {
        SharedPreferences g = getSharedPreferences(GOAL_PREFS, MODE_PRIVATE);

        switchKeepAwake.setChecked(g.getBoolean("KEEP_AWAKE", false));
        switchKeepAwake.setOnCheckedChangeListener((btn, checked) -> {
            g.edit().putBoolean("KEEP_AWAKE", checked).apply();
            applyKeepAwake(checked);
            Toast.makeText(this, checked ? "Screen will stay awake" : "Screen can sleep normally",
                    Toast.LENGTH_SHORT).show();
        });

        switchNotify.setChecked(g.getBoolean("NOTIFY", true));
        switchNotify.setOnCheckedChangeListener((btn, checked) -> {
            g.edit().putBoolean("NOTIFY", checked).apply();
            Toast.makeText(this, checked ? "Notifications on" : "Notifications off",
                    Toast.LENGTH_SHORT).show();
        });

        findViewById(R.id.btnClearData).setOnClickListener(v -> confirmClearData());
        findViewById(R.id.btnResetOnboarding).setOnClickListener(v -> confirmResetOnboarding());
    }

    private void confirmClearData() {
        new AlertDialog.Builder(this)
                .setTitle("Clear All Data?")
                .setMessage("This deletes all saved history, goals and profile info. This cannot be undone.")
                .setPositiveButton("Delete", (d, w) -> {
                    // Wipe Room tables
                    for (HistoryRecord r : db.historyDao().getAllRecords())  db.historyDao().deleteRecord(r);
                    for (InsomniaRecord r : db.insomniaDao().getAllRecords()) db.insomniaDao().deleteRecord(r);
                    // Wipe prefs
                    getSharedPreferences(USER_PREFS, MODE_PRIVATE).edit().clear().apply();
                    getSharedPreferences(SLEEP_PREFS, MODE_PRIVATE).edit().clear().apply();
                    getSharedPreferences(GOAL_PREFS, MODE_PRIVATE).edit().clear().apply();
                    Toast.makeText(this, "All data cleared", Toast.LENGTH_SHORT).show();
                    // Refresh screen
                    recreate();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void confirmResetOnboarding() {
        new AlertDialog.Builder(this)
                .setTitle("Reset Onboarding?")
                .setMessage("You'll be taken back to the initial setup screen.")
                .setPositiveButton("Reset", (d, w) -> {
                    getSharedPreferences(USER_PREFS, MODE_PRIVATE).edit()
                            .putBoolean("isInfoSubmitted", false).apply();
                    Intent i = new Intent(this, UserInfoActivity.class);
                    i.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                    startActivity(i);
                    finish();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    // ─────────────────────────────────────────────── HELPERS ──
    /** Adds/removes the window flag that stops the screen from dimming/sleeping. */
    private void applyKeepAwake(boolean on) {
        if (on) {
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        } else {
            getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        }
    }

    private LinearLayout wrap(EditText input) {
        LinearLayout l = new LinearLayout(this);
        l.setPadding(50, 20, 50, 10);
        l.addView(input);
        return l;
    }

    private float parseFloatSafe(String s, float fallback) {
        try { return Float.parseFloat(s.trim()); }
        catch (Exception e) { return fallback; }
    }

    /** Parse a numeric string to Float, or null if not a number. */
    private Float num(String s) {
        if (s == null) return null;
        try { return Float.parseFloat(s.trim().replace(',', '.')); }
        catch (Exception e) { return null; }
    }

    /** Handles both "7h 30m" (insomnia) and plain "7.0" (apnea) sleep strings. */
    private Float sleepHours(String s) {
        if (s == null || s.trim().isEmpty()) return null;
        s = s.trim();
        try {
            if (s.contains("h")) {
                int hIdx = s.indexOf('h');
                float hours = Float.parseFloat(s.substring(0, hIdx).trim());
                float mins = 0f;
                int mIdx = s.indexOf('m');
                if (mIdx > hIdx) {
                    String mPart = s.substring(hIdx + 1, mIdx).trim();
                    if (!mPart.isEmpty()) mins = Float.parseFloat(mPart);
                }
                return hours + mins / 60f;
            }
            return Float.parseFloat(s.replace("hrs", "").replace(',', '.').trim());
        } catch (Exception e) {
            return null;
        }
    }

    /** true if date string a is newer than b (same "dd MMM yyyy, hh:mm a" format). */
    private boolean isNewer(String a, String b) {
        try {
            java.text.SimpleDateFormat f =
                    new java.text.SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault());
            return f.parse(a).after(f.parse(b));
        } catch (Exception e) {
            return false;
        }
    }
}