package com.relay.ui;

import android.Manifest;
import android.annotation.SuppressLint;
import android.bluetooth.BluetoothAdapter;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.os.Bundle;
import android.os.IBinder;
import android.provider.ContactsContract;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.relay.R;
import com.relay.crypto.IdentityManager;
import com.relay.messaging.MessageManager;
import com.relay.models.Chat;
import com.relay.models.Message;
import com.relay.models.User;
import com.relay.services.RelayService;
import com.relay.ui.adapters.ChatAdapter;
import com.relay.utils.PermissionHelper;
import com.relay.utils.ThreadManager;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Clean, simple home screen:
 * 1. Redirects to phone-number LoginActivity if not signed in.
 * 2. Shows phone contacts (highlighting Relay users) + recent chats.
 * 3. Tapping any contact opens encrypted ChatActivity.
 */
public class MainActivity extends AppCompatActivity {

    private RelayService relayService;
    private boolean bound = false;
    private ChatAdapter chatAdapter;
    private View emptyStateLayout;
    private RecyclerView recyclerChats;
    private final List<Chat> allEntries = new ArrayList<>();
    private String searchQuery = "";

    private final MessageManager.MessageListener messageListener = new MessageManager.MessageListener() {
        @Override
        public void onMessageReceived(Message message) {
            runOnUiThread(MainActivity.this::loadContactsAndChats);
        }

        @Override
        public void onMessageStatusUpdated(String messageId, int status) {
        }

        @Override
        public void onPeerSessionEstablished(String peerId) {
            runOnUiThread(MainActivity.this::loadContactsAndChats);
        }
    };

    private final ServiceConnection serviceConnection = new ServiceConnection() {
        @Override
        public void onServiceConnected(ComponentName name, IBinder service) {
            RelayService.RelayBinder binder = (RelayService.RelayBinder) service;
            relayService = binder.getService();
            bound = true;
            relayService.getMessageManager().addListener(messageListener);
            loadContactsAndChats();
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

        String headerUserLabel = "";
        try {
            IdentityManager identityManager = new IdentityManager(this);
            if (!identityManager.isLoggedIn()) {
                startActivity(new Intent(this, LoginActivity.class));
                finish();
                return;
            }
            headerUserLabel = identityManager.getDisplayName();
        } catch (Exception ignored) {
        }

        setContentView(R.layout.activity_main);

        TextView txtHeaderUser = findViewById(R.id.txtHeaderUser);
        if (!headerUserLabel.isEmpty()) {
            txtHeaderUser.setText(headerUserLabel);
        }

        emptyStateLayout = findViewById(R.id.emptyStateLayout);
        recyclerChats = findViewById(R.id.recyclerChats);
        recyclerChats.setLayoutManager(new LinearLayoutManager(this));
        chatAdapter = new ChatAdapter(chat -> {
            Intent intent = new Intent(MainActivity.this, ChatActivity.class);
            intent.putExtra("peer_id", chat.getPeerId());
            intent.putExtra("chat_id", chat.getChatId());
            intent.putExtra("peer_name", chat.getPeerName());
            startActivity(intent);
        });
        recyclerChats.setAdapter(chatAdapter);

        EditText editSearch = findViewById(R.id.editSearchChats);
        editSearch.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                searchQuery = s != null ? s.toString().trim().toLowerCase() : "";
                applyFilter();
            }

            @Override
            public void afterTextChanged(Editable s) {
            }
        });

        findViewById(R.id.btnScanDevices).setOnClickListener(v -> {
            requestBluetoothDiscoverable();
            if (bound && relayService != null) {
                relayService.rescanPeers();
                Toast.makeText(this, "Scanning for new Relay devices...", Toast.LENGTH_SHORT).show();
            }
        });

        if (PermissionHelper.hasBluetoothPermissions(this) || PermissionHelper.hasWifiPermissions(this)) {
            startAndBindRelayService();
        }
        if (!PermissionHelper.hasAllPermissions(this)) {
            PermissionHelper.requestMissingPermissions(this);
        }
    }

    @SuppressLint("MissingPermission")
    private void requestBluetoothDiscoverable() {
        BluetoothAdapter adapter = BluetoothAdapter.getDefaultAdapter();
        if (adapter != null && adapter.isEnabled()
                && adapter.getScanMode() != BluetoothAdapter.SCAN_MODE_CONNECTABLE_DISCOVERABLE) {
            Intent discoverableIntent = new Intent(BluetoothAdapter.ACTION_REQUEST_DISCOVERABLE);
            discoverableIntent.putExtra(BluetoothAdapter.EXTRA_DISCOVERABLE_DURATION, 300);
            startActivity(discoverableIntent);
        }
    }

    private void startAndBindRelayService() {
        Intent serviceIntent = new Intent(this, RelayService.class);
        ContextCompat.startForegroundService(this, serviceIntent);
        bindService(serviceIntent, serviceConnection, Context.BIND_AUTO_CREATE);
    }

    private void loadContactsAndChats() {
        if (!bound || relayService == null) {
            return;
        }
        relayService.getChatRepository().getAllChats(existingChats ->
                relayService.getUserRepository().getAllUsers(knownUsers ->
                        ThreadManager.io().execute(() -> {
                            Map<String, Chat> merged = new LinkedHashMap<>();

                            if (existingChats != null) {
                                for (Chat chat : existingChats) {
                                    merged.put(chat.getPeerId(), chat);
                                }
                            }

                            Map<String, User> relayUserById = new LinkedHashMap<>();
                            Map<String, User> relayUserByName = new LinkedHashMap<>();
                            if (knownUsers != null) {
                                for (User u : knownUsers) {
                                    relayUserById.put(u.getUserId(), u);
                                    if (u.getDisplayName() != null) {
                                        relayUserByName.put(u.getDisplayName().trim().toLowerCase(), u);
                                    }
                                    if (!merged.containsKey(u.getUserId())) {
                                        Chat relayChat = new Chat("chat_" + u.getUserId(), u.getUserId(), u.getDisplayName());
                                        relayChat.setLastMessagePreview("On Relay · Tap to chat");
                                        relayChat.setLastMessageTimestamp(u.getLastSeenTimestamp());
                                        merged.put(u.getUserId(), relayChat);
                                    }
                                }
                            }

                            if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_CONTACTS)
                                    == PackageManager.PERMISSION_GRANTED) {
                                loadDeviceContactsIntoMap(merged, relayUserById, relayUserByName);
                            }

                            List<Chat> result = new ArrayList<>(merged.values());
                            runOnUiThread(() -> {
                                allEntries.clear();
                                allEntries.addAll(result);
                                applyFilter();
                            });
                        })
                )
        );
    }

    private void loadDeviceContactsIntoMap(Map<String, Chat> merged,
                                           Map<String, User> relayUserById,
                                           Map<String, User> relayUserByName) {
        String[] projection = {
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                ContactsContract.CommonDataKinds.Phone.NUMBER
        };
        try (Cursor cursor = getContentResolver().query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                projection,
                null,
                null,
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME + " ASC"
        )) {
            if (cursor == null) {
                return;
            }
            int nameIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME);
            int numIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER);
            while (cursor.moveToNext()) {
                String name = nameIdx >= 0 ? cursor.getString(nameIdx) : "Contact";
                String rawPhone = numIdx >= 0 ? cursor.getString(numIdx) : "";
                String normalized = rawPhone != null ? rawPhone.replaceAll("[^+0-9]", "") : "";
                if (normalized.isEmpty()) {
                    continue;
                }
                User matchedByName = name != null ? relayUserByName.get(name.trim().toLowerCase()) : null;
                String targetPeerId = matchedByName != null ? matchedByName.getUserId() : normalized;
                boolean onRelay = matchedByName != null
                        || relayUserById.containsKey(targetPeerId)
                        || relayService.getMeshManager().getPeerRegistry().getPeer(targetPeerId) != null;
                if (onRelay && !merged.containsKey(targetPeerId)) {
                    Chat contactEntry = new Chat("chat_" + targetPeerId, targetPeerId, name);
                    contactEntry.setLastMessagePreview("On Relay · " + rawPhone);
                    contactEntry.setLastMessageTimestamp(0L);
                    merged.put(targetPeerId, contactEntry);
                }
            }
        } catch (Exception ignored) {
        }
    }

    private void applyFilter() {
        List<Chat> filtered = new ArrayList<>();
        for (Chat chat : allEntries) {
            if (!searchQuery.isEmpty()) {
                String name = chat.getPeerName() != null ? chat.getPeerName().toLowerCase() : "";
                String id = chat.getPeerId().toLowerCase();
                if (!name.contains(searchQuery) && !id.contains(searchQuery)) {
                    continue;
                }
            }
            filtered.add(chat);
        }
        chatAdapter.setChats(filtered);
        if (emptyStateLayout != null) {
            emptyStateLayout.setVisibility(filtered.isEmpty() ? View.VISIBLE : View.GONE);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        loadContactsAndChats();
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == PermissionHelper.REQUEST_CODE_PERMISSIONS
                && (PermissionHelper.hasBluetoothPermissions(this) || PermissionHelper.hasWifiPermissions(this))) {
            startAndBindRelayService();
            loadContactsAndChats();
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (bound) {
            if (relayService != null) {
                relayService.getMessageManager().removeListener(messageListener);
            }
            unbindService(serviceConnection);
            bound = false;
        }
    }
}
