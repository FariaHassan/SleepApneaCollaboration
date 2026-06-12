package com.example.sleepapnea2;

import android.app.AlertDialog;
import android.os.Bundle;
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

public class HistoryActivity extends AppCompatActivity {

    private RecyclerView rvHistory;
    private HistoryAdapter adapter;
    private AppDatabase db;
    private List<HistoryRecord> recordList;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_history);

        rvHistory = findViewById(R.id.rvHistory);
        rvHistory.setLayoutManager(new LinearLayoutManager(this));

        db = AppDatabase.getInstance(this);
        loadHistoryData();
    }

    private void loadHistoryData() {
        recordList = db.historyDao().getAllRecords();
        adapter = new HistoryAdapter(recordList);
        rvHistory.setAdapter(adapter);
    }

    private class HistoryAdapter extends RecyclerView.Adapter<HistoryAdapter.HistoryViewHolder> {
        private final List<HistoryRecord> items;

        HistoryAdapter(List<HistoryRecord> items) { this.items = items; }

        @NonNull
        @Override
        public HistoryViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View view = LayoutInflater.from(parent.getContext()).inflate(android.R.layout.simple_list_item_2, parent, false);
            return new HistoryViewHolder(view);
        }

        @Override
        public void onBindViewHolder(@NonNull HistoryViewHolder holder, int position) {
            HistoryRecord record = items.get(position);

            holder.text1.setText("Date: " + record.getDate() + "  |  Score: " + record.getRiskScore());
            holder.text2.setText("BMI: " + record.getBmi() + " | BP: " + record.getBp() + " | Sleep: " + record.getSleepDuration() + " hrs\nHeart: " + record.getHeartRate() + " BPM | Steps: " + record.getSteps());

            holder.text1.setTextColor(android.graphics.Color.WHITE);
            holder.text2.setTextColor(android.graphics.Color.LTGRAY);

            holder.itemView.setOnLongClickListener(v -> {
                showOptionsDialog(record, position);
                return true;
            });
        }

        @Override
        public int getItemCount() { return items.size(); }

        class HistoryViewHolder extends RecyclerView.ViewHolder {
            TextView text1, text2;
            HistoryViewHolder(View v) { super(v); text1 = v.findViewById(android.R.id.text1); text2 = v.findViewById(android.R.id.text2); }
        }
    }

    private void showOptionsDialog(HistoryRecord record, int position) {
        CharSequence[] options = {"Edit Record", "Delete Record"};
        AlertDialog.Builder builder = new AlertDialog.Builder(this);
        builder.setTitle("Select Action");
        builder.setItems(options, (dialog, which) -> {
            if (which == 0) {
                showEditDialog(record, position);
            } else if (which == 1) {
                db.historyDao().deleteRecord(record);
                recordList.remove(position);
                adapter.notifyItemRemoved(position);
                Toast.makeText(HistoryActivity.this, "Record Deleted", Toast.LENGTH_SHORT).show();
            }
        });
        builder.show();
    }

    private void showEditDialog(HistoryRecord record, int position) {
        AlertDialog.Builder builder = new AlertDialog.Builder(this);
        builder.setTitle("Edit History Parameters");

        android.widget.LinearLayout layout = new android.widget.LinearLayout(this);
        layout.setOrientation(android.widget.LinearLayout.VERTICAL);
        layout.setPadding(40, 20, 40, 20);

        final EditText etDate = createEditText("Date/Time", record.getDate());
        final EditText etBmi = createEditText("BMI", record.getBmi());
        final EditText etBp = createEditText("Blood Pressure", record.getBp());
        final EditText etSleep = createEditText("Sleep Duration", record.getSleepDuration());
        final EditText etHeart = createEditText("Heart Rate", record.getHeartRate());
        final EditText etSteps = createEditText("Daily Steps", record.getSteps());
        final EditText etScore = createEditText("Risk Score", record.getRiskScore());

        layout.addView(etDate);
        layout.addView(etBmi);
        layout.addView(etBp);
        layout.addView(etSleep);
        layout.addView(etHeart);
        layout.addView(etSteps);
        layout.addView(etScore);

        builder.setView(layout);

        builder.setPositiveButton("Update", (dialog, which) -> {
            record.setDate(etDate.getText().toString());
            record.setBmi(etBmi.getText().toString());
            record.setBp(etBp.getText().toString());
            record.setSleepDuration(etSleep.getText().toString());
            record.setHeartRate(etHeart.getText().toString());
            record.setSteps(etSteps.getText().toString());
            record.setRiskScore(etScore.getText().toString());

            db.historyDao().updateRecord(record);
            adapter.notifyItemChanged(position);
            Toast.makeText(HistoryActivity.this, "Record Updated Successfully", Toast.LENGTH_SHORT).show();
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