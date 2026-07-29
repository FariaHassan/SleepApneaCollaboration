package com.example.sleepapnea2;

import android.app.AlertDialog;
import android.graphics.Color;
import android.os.Bundle;
import android.text.Spannable;
import android.text.SpannableString;
import android.text.style.ForegroundColorSpan;
import android.text.style.StyleSpan;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import java.util.List;
import java.util.Locale;

/**
 * Insomnia history screen.
 *
 * Reads InsomniaRecord rows from the Room database (via InsomniaDao) and shows
 * them in a RecyclerView. Long-press a row to edit or delete it — exactly the
 * same interaction pattern as the sleep apnea HistoryActivity.
 *
 * SCORE DISPLAY: the score column is written by insomnia_result once the model
 * has run. Rows saved before that fix existed (or rows where the save failed)
 * still hold the "-" placeholder; those are shown as "pending" rather than the
 * confusing "-%".
 *
 * The score is colour-coded with the same bands the result screen uses:
 *   < 40  LOW       green
 *   < 70  MODERATE  amber
 *   >= 70 HIGH      red
 */
public class InsomniaHistoryActivity extends AppCompatActivity {

    // Same thresholds as InsomniaOnnxModel.riskBand(), expressed as percentages.
    private static final float BAND_MODERATE = 40f;
    private static final float BAND_HIGH     = 70f;

    private static final int COLOR_LOW      = Color.parseColor("#34D399");
    private static final int COLOR_MODERATE = Color.parseColor("#FBBF24");
    private static final int COLOR_HIGH     = Color.parseColor("#F87171");
    private static final int COLOR_PENDING  = Color.parseColor("#9CA3AF");

    private RecyclerView rvHistory;
    private InsomniaAdapter adapter;
    private AppDatabase db;
    private List<InsomniaRecord> recordList;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_insomnia_history);

        rvHistory = findViewById(R.id.rvInsomniaHistory);
        rvHistory.setLayoutManager(new LinearLayoutManager(this));

        db = AppDatabase.getInstance(this);
        loadHistoryData();
    }

    @Override
    protected void onResume() {
        super.onResume();
        // Coming back from the result screen? Pick up the score it just wrote.
        if (adapter != null) loadHistoryData();
    }

    private void loadHistoryData() {
        recordList = db.insomniaDao().getAllRecords();
        adapter = new InsomniaAdapter(recordList);
        rvHistory.setAdapter(adapter);
    }

    private class InsomniaAdapter extends RecyclerView.Adapter<InsomniaAdapter.InsomniaViewHolder> {
        private final List<InsomniaRecord> items;

        InsomniaAdapter(List<InsomniaRecord> items) { this.items = items; }

        @NonNull
        @Override
        public InsomniaViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View view = LayoutInflater.from(parent.getContext())
                    .inflate(android.R.layout.simple_list_item_2, parent, false);
            return new InsomniaViewHolder(view);
        }

        @Override
        public void onBindViewHolder(@NonNull InsomniaViewHolder holder, int position) {
            InsomniaRecord record = items.get(position);

            holder.text1.setText(buildTitleLine(record));
            holder.text1.setTextColor(Color.WHITE);

            holder.text2.setText("Sleep: " + record.getSleepDuration()
                    + " | Quality: " + record.getQuality()
                    + " | Stress: " + record.getStress()
                    + "\nBMI: " + record.getBmi()
                    + " | Caffeine: " + record.getCaffeine() + " mg"
                    + " | Screen: " + record.getScreenTime() + " min"
                    + "\nWork: " + record.getWorkHours() + " hrs"
                    + " | Daytime problems: " + record.getDaytimeDysfunction()
                    + "\nCondition: " + record.getCondition());
            holder.text2.setTextColor(Color.LTGRAY);

            // Resolve the position at CLICK time, not at bind time. The old code
            // captured `position`, so after deleting one row every later
            // long-press acted on the wrong entry.
            holder.itemView.setOnLongClickListener(v -> {
                int livePosition = holder.getAdapterPosition();
                if (livePosition == RecyclerView.NO_POSITION) return true;
                showOptionsDialog(items.get(livePosition), livePosition);
                return true;
            });
        }

        @Override
        public int getItemCount() { return items.size(); }

        class InsomniaViewHolder extends RecyclerView.ViewHolder {
            TextView text1, text2;
            InsomniaViewHolder(View v) {
                super(v);
                text1 = v.findViewById(android.R.id.text1);
                text2 = v.findViewById(android.R.id.text2);
            }
        }
    }

    // ══════════════════════════════════════════════════════════════
    //  SCORE FORMATTING
    // ══════════════════════════════════════════════════════════════

    /**
     * Builds "Date: 24 Jul 2026, 09:15 PM  |  62.4% MODERATE" with the score
     * part coloured and bold, so it reads at a glance down the list.
     */
    private CharSequence buildTitleLine(InsomniaRecord record) {
        String datePart = "Date: " + record.getDate() + "  |  ";
        Float score = parseScore(record.getInsomniaScore());

        String scorePart;
        int color;
        if (score == null) {
            scorePart = "pending";
            color = COLOR_PENDING;
        } else {
            scorePart = String.format(Locale.US, "%.1f%%  %s", score, bandFor(score));
            color = colorFor(score);
        }

        SpannableString out = new SpannableString(datePart + scorePart);
        int start = datePart.length();
        int end = out.length();
        out.setSpan(new ForegroundColorSpan(color), start, end, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
        out.setSpan(new StyleSpan(android.graphics.Typeface.BOLD), start, end,
                Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
        return out;
    }

    /** @return the stored score, or null when the row still holds a placeholder. */
    private Float parseScore(String raw) {
        if (raw == null) return null;
        String trimmed = raw.trim().replace("%", "").replace(',', '.');
        if (trimmed.isEmpty() || "-".equals(trimmed)) return null;
        try {
            return Float.parseFloat(trimmed);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private String bandFor(float score) {
        if (score >= BAND_HIGH)     return "HIGH";
        if (score >= BAND_MODERATE) return "MODERATE";
        return "LOW";
    }

    private int colorFor(float score) {
        if (score >= BAND_HIGH)     return COLOR_HIGH;
        if (score >= BAND_MODERATE) return COLOR_MODERATE;
        return COLOR_LOW;
    }

    // ══════════════════════════════════════════════════════════════
    //  EDIT / DELETE
    // ══════════════════════════════════════════════════════════════

    private void showOptionsDialog(InsomniaRecord record, int position) {
        CharSequence[] options = {"Edit Record", "Delete Record"};
        AlertDialog.Builder builder = new AlertDialog.Builder(this);
        builder.setTitle("Select Action");
        builder.setItems(options, (dialog, which) -> {
            if (which == 0) {
                showEditDialog(record, position);
            } else if (which == 1) {
                db.insomniaDao().deleteRecord(record);
                recordList.remove(position);
                adapter.notifyItemRemoved(position);
                // Rebind everything below so their positions are correct again.
                adapter.notifyItemRangeChanged(position, recordList.size() - position);
                Toast.makeText(InsomniaHistoryActivity.this, "Record Deleted", Toast.LENGTH_SHORT).show();
            }
        });
        builder.show();
    }

    private void showEditDialog(InsomniaRecord record, int position) {
        AlertDialog.Builder builder = new AlertDialog.Builder(this);
        builder.setTitle("Edit Insomnia Entry");

        android.widget.LinearLayout layout = new android.widget.LinearLayout(this);
        layout.setOrientation(android.widget.LinearLayout.VERTICAL);
        layout.setPadding(40, 20, 40, 20);

        final EditText etDate       = createEditText("Date/Time", record.getDate());
        final EditText etSleep      = createEditText("Sleep Duration", record.getSleepDuration());
        final EditText etQuality    = createEditText("Sleep Quality", record.getQuality());
        final EditText etStress     = createEditText("Stress", record.getStress());
        final EditText etBmi        = createEditText("BMI", record.getBmi());
        final EditText etCaffeine   = createEditText("Caffeine (mg)", record.getCaffeine());
        final EditText etScreen     = createEditText("Screen Time (min)", record.getScreenTime());
        final EditText etWork       = createEditText("Work Hours", record.getWorkHours());
        final EditText etDysfunction= createEditText("Daytime problems (Yes/No)", record.getDaytimeDysfunction());
        final EditText etCondition  = createEditText("Condition", record.getCondition());
        final EditText etScore      = createEditText("Insomnia Score", record.getInsomniaScore());

        layout.addView(etDate);
        layout.addView(etSleep);
        layout.addView(etQuality);
        layout.addView(etStress);
        layout.addView(etBmi);
        layout.addView(etCaffeine);
        layout.addView(etScreen);
        layout.addView(etWork);
        layout.addView(etDysfunction);
        layout.addView(etCondition);
        layout.addView(etScore);

        // Wrap in a scroll view so all fields are reachable on small screens
        android.widget.ScrollView scroll = new android.widget.ScrollView(this);
        scroll.addView(layout);
        builder.setView(scroll);

        builder.setPositiveButton("Update", (dialog, which) -> {
            record.setDate(etDate.getText().toString());
            record.setSleepDuration(etSleep.getText().toString());
            record.setQuality(etQuality.getText().toString());
            record.setStress(etStress.getText().toString());
            record.setBmi(etBmi.getText().toString());
            record.setCaffeine(etCaffeine.getText().toString());
            record.setScreenTime(etScreen.getText().toString());
            record.setWorkHours(etWork.getText().toString());
            record.setDaytimeDysfunction(etDysfunction.getText().toString());
            record.setCondition(etCondition.getText().toString());
            record.setInsomniaScore(etScore.getText().toString());

            db.insomniaDao().updateRecord(record);
            adapter.notifyItemChanged(position);
            Toast.makeText(InsomniaHistoryActivity.this, "Record Updated Successfully", Toast.LENGTH_SHORT).show();
        });

        builder.setNegativeButton("Cancel", null);
        builder.show();
    }

    private EditText createEditText(String hint, String value) {
        EditText editText = new EditText(this);
        editText.setHint(hint);
        editText.setText(value);
        return editText;
    }
}