package com.relay.ui;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.os.Bundle;
import android.os.IBinder;
import android.widget.EditText;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.relay.R;
import com.relay.models.Chat;
import com.relay.models.User;
import com.relay.services.RelayService;
import com.relay.ui.adapters.DeviceAdapter;
import com.relay.utils.ThreadManager;

/**
 * Contact & nearby peer discovery screen.
 * Allows starting a chat by phone number/name or connecting to nearby Bluetooth/Wi-Fi Direct peers.
 */
public class DiscoveryActivity extends AppCompatActivity {

    private RelayService relayService;
    private boolean bound = false;
    private DeviceAdapter deviceAdapter;

    private final ServiceConnection serviceConnection = new ServiceConnection() {
        @Override
        public void onServiceConnected(ComponentName name, IBinder service) {
            RelayService.RelayBinder binder = (RelayService.RelayBinder) service;
            relayService = binder.getService();
            bound = true;
            refreshPeers();
        }

        @Override
        public void onServiceDisconnected(ComponentName name) {
            bound = false;
            relayService = null;
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_discovery);
        setTitle("New Chat & Peers");
        if (getSupportActionBar() != null) {
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
        }

        EditText editContactName = findViewById(R.id.editContactName);
        EditText editContactPhone = findViewById(R.id.editContactPhone);

        findViewById(R.id.btnAddContact).setOnClickListener(v -> {
            String name = editContactName.getText().toString().trim();
            String phone = editContactPhone.getText().toString().trim();
            String normalizedPhone = phone.replaceAll("[^+0-9]", "");
            if (normalizedPhone.isEmpty()) {
                Toast.makeText(this, "Enter a valid phone number", Toast.LENGTH_SHORT).show();
                return;
            }
            String displayName = name.isEmpty() ? phone : name;
            if (bound && relayService != null) {
                ThreadManager.io().execute(() -> {
                    relayService.getUserRepository().saveUserSync(
                            new User(normalizedPhone, displayName, "", "")
                    );
                    Chat chat = relayService.getChatRepository().getOrCreateChatSync(normalizedPhone, displayName);
                    chat.setPeerName(displayName);
                    relayService.getChatRepository().updateChatSync(chat);
                    runOnUiThread(() -> openChat(normalizedPhone, chat.getChatId(), displayName));
                });
            } else {
                openChat(normalizedPhone, "chat_" + normalizedPhone, displayName);
            }
        });

        RecyclerView recyclerPeers = findViewById(R.id.recyclerPeers);
        recyclerPeers.setLayoutManager(new LinearLayoutManager(this));
        deviceAdapter = new DeviceAdapter(peer -> {
            if (bound && relayService != null) {
                if (peer.isConnected()) {
                    openChat(peer.getPeerId(), "chat_" + peer.getPeerId(), peer.getDeviceName());
                } else {
                    relayService.getNetworkManager().connectToPeer(peer);
                    Toast.makeText(this, "Connecting to " + peer.getDeviceName(), Toast.LENGTH_SHORT).show();
                }
            }
        });
        recyclerPeers.setAdapter(deviceAdapter);

        findViewById(R.id.btnScanPeers).setOnClickListener(v -> {
            if (bound && relayService != null) {
                relayService.getNetworkManager().startDiscoveryOnly();
                refreshPeers();
            }
        });

        bindService(new Intent(this, RelayService.class), serviceConnection, Context.BIND_AUTO_CREATE);
    }

    private void openChat(String peerId, String chatId, String peerName) {
        Intent chatIntent = new Intent(this, ChatActivity.class);
        chatIntent.putExtra("peer_id", peerId);
        chatIntent.putExtra("chat_id", chatId);
        chatIntent.putExtra("peer_name", peerName);
        startActivity(chatIntent);
        finish();
    }

    private void refreshPeers() {
        if (bound && relayService != null) {
            deviceAdapter.setPeers(relayService.getMeshManager().getPeerRegistry().getAllPeers());
        }
    }

    @Override
    public boolean onSupportNavigateUp() {
        finish();
        return true;
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (bound) {
            unbindService(serviceConnection);
            bound = false;
        }
    }
}
