package com.relay.ui;

import android.content.Intent;
import android.os.Bundle;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import com.relay.R;
import com.relay.crypto.IdentityManager;

/**
 * Displays the logged-in contact identity, Ed25519 safety number, and QR verification payload.
 */
public class ProfileActivity extends AppCompatActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_profile);
        setTitle("Identity & QR");
        if (getSupportActionBar() != null) {
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
        }

        TextView txtUserId = findViewById(R.id.txtUserId);
        TextView txtFingerprint = findViewById(R.id.txtFingerprint);
        TextView txtQrPayload = findViewById(R.id.txtQrPayload);

        try {
            IdentityManager identityManager = new IdentityManager(this);
            txtUserId.setText(identityManager.getDisplayName() + "\n" + identityManager.getPhoneNumber());
            txtFingerprint.setText(identityManager.getIdentityFingerprint(identityManager.getPublicKeyBase64()));
            txtQrPayload.setText(identityManager.buildQrPayload());

            findViewById(R.id.btnLogout).setOnClickListener(v -> {
                identityManager.logout();
                Intent intent = new Intent(this, LoginActivity.class);
                intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(intent);
                finish();
            });
        } catch (Exception e) {
            txtUserId.setText("Failed to load identity: " + e.getMessage());
        }
    }

    @Override
    public boolean onSupportNavigateUp() {
        finish();
        return true;
    }
}
