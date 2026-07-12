package com.marcolminc.creditopsv2.ui.connectionlost;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.marcolminc.creditopsv2.R;
import com.google.android.material.button.MaterialButton;

public class ConnectionLostFragment extends Fragment {

    public interface ConnectionLostListener {
        void onRetry();
        void onSaveAndExit();
    }

    private ConnectionLostListener listener;

    public void setListener(ConnectionLostListener listener) {
        this.listener = listener;
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.screen_connection_lost, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        MaterialButton retryButton = view.findViewById(R.id.retryButton);
        MaterialButton saveExitButton = view.findViewById(R.id.saveExitButton);
        BlinkingStatusView searchingStatus = view.findViewById(R.id.searchingStatus);

        retryButton.setOnClickListener(v -> {
            if (listener != null) {
                retryButton.setEnabled(false);
                searchingStatus.setBaseText("Retrying connection");
                listener.onRetry();
            }
        });

        saveExitButton.setOnClickListener(v -> {
            if (listener != null) {
                listener.onSaveAndExit();
            }
        });
    }
}
