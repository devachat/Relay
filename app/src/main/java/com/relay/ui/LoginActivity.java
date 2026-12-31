package com.relay.ui;

import android.content.Intent;
import android.os.Bundle;
import android.widget.EditText;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.relay.R;
import com.relay.crypto.IdentityManager;

/**
 * Simple name-based offline onboarding screen.
 */
public class LoginActivity extends AppCompatActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_login);
        setTitle("Relay Setup");

        EditText editName = findViewById(R.id.editLoginName);

        findViewById(R.id.btnLoginContinue).setOnClickListener(v -> {
            String name = editName.getText().toString().trim();
            if (name.isEmpty()) {
                Toast.makeText(this, "Please enter your name", Toast.LENGTH_SHORT).show();
                return;
            }
            try {
                IdentityManager identityManager = new IdentityManager(this);
                identityManager.login(name);
                Intent intent = new Intent(this, MainActivity.class);
                intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(intent);
                finish();
            } catch (Exception e) {
                Toast.makeText(this, "Setup failed: " + e.getMessage(), Toast.LENGTH_SHORT).show();
            }
        });
    }
}
