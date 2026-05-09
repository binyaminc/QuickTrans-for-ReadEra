package com.example.quicktrans;

import android.content.SharedPreferences;
import android.os.Bundle;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.ProgressBar;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;
import androidx.appcompat.app.AppCompatActivity;

import com.google.mlkit.common.model.DownloadConditions;
import com.google.mlkit.common.model.RemoteModelManager;
import com.google.mlkit.nl.translate.TranslateRemoteModel;

public class SettingsActivity extends AppCompatActivity {

    private Spinner spinnerSource, spinnerTarget;
    private TextView tvStatus;
    private ProgressBar progressBar;
    private Button btnSave; // Promote to field

    // Expanded list including Hebrew and Chinese
    private final String[] languages = {
            "English", "French", "Hebrew", "Chinese (Simp)", "Spanish",
            "German", "Italian", "Japanese", "Arabic", "Dutch",
            "Hindi", "Korean", "Polish", "Portuguese", "Russian",
            "Turkish", "Vietnamese"
    };
    private final String[] codes = {
            "en", "fr", "he", "zh", "es",
            "de", "it", "ja", "ar", "nl",
            "hi", "ko", "pl", "pt", "ru",
            "tr", "vi"
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_settings);

        // 1. Initialize Views
        spinnerSource = findViewById(R.id.spinnerSource);
        spinnerTarget = findViewById(R.id.spinnerTarget);
        tvStatus = findViewById(R.id.tvDownloadStatus);
        progressBar = findViewById(R.id.downloadProgress);
        btnSave = findViewById(R.id.btnSave);

        // 2. Create the Adapter (This is what fills the list)
        ArrayAdapter<String> adapter = new ArrayAdapter<>(
                this,
                android.R.layout.simple_spinner_dropdown_item,
                languages
        );

        // 3. Attach the Adapter to both Spinners
        spinnerSource.setAdapter(adapter);
        spinnerTarget.setAdapter(adapter);

        // 4. Load Saved Preferences
        SharedPreferences prefs = getSharedPreferences("QuickTransPrefs", MODE_PRIVATE);
        String savedSrc = prefs.getString("src_lang", "fr");
        String savedTar = prefs.getString("tar_lang", "en");

        // 5. Set the Spinners to the saved values
        loadSelection(spinnerSource, savedSrc);
        loadSelection(spinnerTarget, savedTar);

        // 6. Setup the "Change" listener to update button text/status
        AdapterView.OnItemSelectedListener listener = new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> p, View v, int pos, long id) {
                checkModelStatus(); // Updates the button text (Save vs Download)
            }
            @Override
            public void onNothingSelected(AdapterView<?> p) {}
        };

        spinnerSource.setOnItemSelectedListener(listener);
        spinnerTarget.setOnItemSelectedListener(listener);

        // 7. Setup Save Button
        btnSave.setOnClickListener(v -> downloadAndSave());
    }

    /**
     * Helper to find the index of a code (like "fr") and set the spinner to it.
     */
    private void loadSelection(Spinner spinner, String code) {
        for (int i = 0; i < codes.length; i++) {
            if (codes[i].equals(code)) {
                spinner.setSelection(i);
                break;
            }
        }
    }

    private void checkModelStatus() {
        String src = codes[spinnerSource.getSelectedItemPosition()];
        String tar = codes[spinnerTarget.getSelectedItemPosition()];

        RemoteModelManager modelManager = RemoteModelManager.getInstance();

        // Disable button while checking to prevent clicks during state calculation
        btnSave.setEnabled(false);

        modelManager.isModelDownloaded(new TranslateRemoteModel.Builder(src).build())
                .addOnSuccessListener(srcDown -> {
                    modelManager.isModelDownloaded(new TranslateRemoteModel.Builder(tar).build())
                            .addOnSuccessListener(tarDown -> {
                                btnSave.setEnabled(true);
                                if (srcDown && tarDown) {
                                    tvStatus.setText("Both languages are available offline.");
                                    btnSave.setText("Save & Finish");
                                } else {
                                    int count = (srcDown ? 0 : 1) + (tarDown ? 0 : 1);
                                    tvStatus.setText("Download required: ~" + (count * 30) + "MB");
                                    btnSave.setText("Download & Save");
                                }
                            });
                });
    }

    private void downloadAndSave() {
        SharedPreferences prefs = getSharedPreferences("QuickTransPrefs", MODE_PRIVATE);
        String src = codes[spinnerSource.getSelectedItemPosition()];
        String tar = codes[spinnerTarget.getSelectedItemPosition()];

        progressBar.setVisibility(View.VISIBLE);
        progressBar.setIndeterminate(true);
        btnSave.setEnabled(false);

        RemoteModelManager modelManager = RemoteModelManager.getInstance();
        DownloadConditions conditions = new DownloadConditions.Builder().build();

        modelManager.download(new TranslateRemoteModel.Builder(src).build(), conditions)
                .addOnSuccessListener(v1 -> {
                    modelManager.download(new TranslateRemoteModel.Builder(tar).build(), conditions)
                            .addOnSuccessListener(v2 -> {
                                // Save to Disk
                                prefs.edit().putString("src_lang", src).putString("tar_lang", tar).apply();

                                // UI Feedback instead of closing
                                progressBar.setVisibility(View.GONE);
                                btnSave.setEnabled(true);
                                btnSave.setText("Saved!");
                                Toast.makeText(this, "Settings updated!", Toast.LENGTH_SHORT).show();

                                // Refresh status text
                                checkModelStatus();
                            })
                            .addOnFailureListener(this::handleError);
                })
                .addOnFailureListener(this::handleError);
    }

    private void handleError(Exception e) {
        progressBar.setVisibility(View.GONE);
        btnSave.setEnabled(true);
        tvStatus.setText("Error: Check internet connection.");
    }
}