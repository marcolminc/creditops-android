package com.marcolminc.creditopsv2.ui.connectionlost;

import android.os.Bundle;
import androidx.appcompat.app.AppCompatActivity;
import com.marcolminc.creditopsv2.R;
import com.google.android.material.button.MaterialButton;

public class ConnectionLostActivity extends AppCompatActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.screen_connection_lost);

        MaterialButton retryButton = findViewById(R.id.retryButton);
        MaterialButton saveExitButton = findViewById(R.id.saveExitButton);
        BlinkingStatusView searchingStatus = findViewById(R.id.searchingStatus);

        retryButton.setOnClickListener(v -> {
            retryButton.setEnabled(false);
            searchingStatus.setBaseText("Retrying connection");
            // Implement retry logic or finish with result
            setResult(RESULT_OK);
            // In a real app, you'd wait for the actual retry result
        });

        saveExitButton.setOnClickListener(v -> {
            // Implement save & exit logic
            setResult(RESULT_CANCELED);
            finish();
        });
    }
}
