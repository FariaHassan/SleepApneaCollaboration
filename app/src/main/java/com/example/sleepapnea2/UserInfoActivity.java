package com.example.sleepapnea2;

import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.Spinner;
import android.widget.TextView;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;

public class UserInfoActivity extends AppCompatActivity {

    private EditText etName, etAge, etBMI;
    private Spinner spGender,spOccupation;
    private Button btnBMICalculator, btnSubmit;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_user_info);

        etName = findViewById(R.id.etName);
        etAge = findViewById(R.id.etAge);
        etBMI = findViewById(R.id.etBMI);
        spGender = findViewById(R.id.spGender);
        spOccupation = findViewById(R.id.etOccupation);
        btnBMICalculator = findViewById(R.id.btnBMICalculator);
        btnSubmit = findViewById(R.id.btnSubmit);

        String[] genders = {"Select Gender", "Male", "Female"};
        ArrayAdapter<String> adapter = new ArrayAdapter<String>(this, R.layout.spinner_item, genders) {
            @Override
            public boolean isEnabled(int position) {

                return position != 0;
            }

            @Override
            public View getView(int position, View convertView, ViewGroup parent) {
                View v = super.getView(position, convertView, parent);
                TextView tv = (TextView) v;
                if (position == 0) {
                    tv.setTextColor(Color.parseColor("#BBBBBB"));
                } else {
                    tv.setTextColor(Color.BLACK);
                }
                return v;
            }

            @Override
            public View getDropDownView(int position, View convertView, ViewGroup parent) {
                View view = super.getDropDownView(position, convertView, parent);
                TextView tv = (TextView) view;

                if (position == 0) {
                    tv.setTextColor(Color.GRAY);
                } else {
                    tv.setTextColor(Color.BLACK);
                }
                view.setBackgroundColor(Color.WHITE);
                return view;
            }
        };

        // Eita oboshoy set korte hobe
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spGender.setAdapter(adapter);

        String[] occupations = {
                "Select Occupation",
                "Accountant and Manager",
                "Doctor and Nurse",
                "Engineer and Software Engineer",
                "Lawyer",
                "Scientist and Teacher",
                "Sales Representative and Salesperson"
        };

        ArrayAdapter<String> occupationAdapter = new ArrayAdapter<String>(this, R.layout.spinner_item, occupations) {
            @Override
            public boolean isEnabled(int position) {

                return position != 0;
            }

            @Override
            public View getView(int position, View convertView, ViewGroup parent) {
                View v = super.getView(position, convertView, parent);
                TextView tv = (TextView) v;
                if (position == 0) {
                    tv.setTextColor(Color.parseColor("#BBBBBB"));
                } else {
                    tv.setTextColor(Color.BLACK);
                }
                return v;
            }

            @Override
            public View getDropDownView(int position, View convertView, ViewGroup parent) {
                View view = super.getDropDownView(position, convertView, parent);
                TextView tv = (TextView) view;

                if (position == 0) {
                    tv.setTextColor(Color.GRAY);
                } else {
                    tv.setTextColor(Color.BLACK);
                }
                view.setBackgroundColor(Color.WHITE);
                return view;
            }
        };

        occupationAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spOccupation.setAdapter(occupationAdapter);


        btnBMICalculator.setOnClickListener(v -> {
            Intent intent = new Intent(this, BMICalculatorActivity.class);
            startActivityForResult(intent, 100);
        });

        btnSubmit.setOnClickListener(v -> {

            if(spGender.getSelectedItemPosition() == 0){
                ((TextView)spGender.getSelectedView()).setError("Please select gender");
                return;
            }

            getSharedPreferences("UserPrefs", MODE_PRIVATE)
                    .edit()
                    .putBoolean("isInfoSubmitted", true)
                    .apply();

            startActivity(new Intent(this, Dashboard.class));
            finish();
        });



        btnBMICalculator.setOnClickListener(v -> {
            Intent intent = new Intent(this, BMICalculatorActivity.class);
            startActivityForResult(intent, 100);
        });

        btnSubmit.setOnClickListener(v ->{
            String userBmi = etBMI.getText().toString().trim();
            String userOccupation = spOccupation.getSelectedItem().toString();
            String userAgeStr = etAge.getText().toString().trim();
            String userName = etName.getText().toString().trim();
            String userGender = (spGender.getSelectedItemPosition() > 0)
                    ? spGender.getSelectedItem().toString() : "";

            SharedPreferences.Editor editor = getSharedPreferences("UserPrefs", MODE_PRIVATE)
                    .edit()
                    .putBoolean("isInfoSubmitted", true)
                    .putString("SAVED_BMI", userBmi)
                    .putString("SAVED_OCCUPATION", userOccupation)
                    .putString("SAVED_NAME", userName)
                    .putString("SAVED_GENDER", userGender);

            if (!userAgeStr.isEmpty()) {
                try {
                    editor.putInt("SAVED_AGE", Integer.parseInt(userAgeStr));
                } catch (NumberFormatException ignored) { }
            }
            editor.apply();

            startActivity(new Intent(this, SleepDurationActivity.class));
            finish();
        });
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, @Nullable Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == 100 && resultCode == RESULT_OK && data != null) {
            String result = data.getStringExtra("BMI_RESULT");
            etBMI.setText(result);
        }
    }
}