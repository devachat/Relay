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
import com.relay.messaging.MessageManager;
import com.relay.models.Message;
import com.relay.services.RelayService;
import com.relay.ui.adapters.MessageAdapter;

/**
 * Minimal 1-to-1 encrypted chat screen stub.
 * Frontend XML in res/layout/activity_chat.xml can be redesigned manually in Android Studio.
 */
public class ChatActivity extends AppCompatActivity implements MessageManager.MessageListener {

    private String peerId;
    private String chatId;
    private RelayService relayService;
    private boolean bound = false;
    private MessageAdapter messageAdapter;
    private EditText editMessage;

    private final ServiceConnection serviceConnection = new ServiceConnection() {
        @Override
        public void onServiceConnected(ComponentName name, IBinder service) {
            RelayService.RelayBinder binder = (RelayService.RelayBinder) service;
            relayService = binder.getService();
            bound = true;
            relayService.getMessageManager().addListener(ChatActivity.this);
            loadMessages();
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
        setContentView(R.layout.activity_chat);

        peerId = getIntent().getStringExtra("peer_id");
        chatId = getIntent().getStringExtra("chat_id");
        String peerName = getIntent().getStringExtra("peer_name");
        if (chatId == null && peerId != null) {
            chatId = "chat_" + peerId;
        }
        setTitle(peerName != null ? peerName : (peerId != null ? peerId : "Chat"));
        if (getSupportActionBar() != null) {
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
        }

        RecyclerView recyclerMessages = findViewById(R.id.recyclerMessages);
        recyclerMessages.setLayoutManager(new LinearLayoutManager(this));
        messageAdapter = new MessageAdapter();
        messageAdapter.setOnMessageClickListener(message -> {
            if (bound && relayService != null && message.isOutgoing()
                    && (message.getStatus() == Message.STATUS_FAILED || message.getStatus() == Message.STATUS_PENDING)) {
                relayService.getMessageManager().resendMessage(message);
                Toast.makeText(this, "Resending message...", Toast.LENGTH_SHORT).show();
            }
        });
        recyclerMessages.setAdapter(messageAdapter);

        editMessage = findViewById(R.id.editMessage);
        findViewById(R.id.btnSend).setOnClickListener(v -> sendCurrentMessage());

        bindService(new Intent(this, RelayService.class), serviceConnection, Context.BIND_AUTO_CREATE);
    }

    private void loadMessages() {
        if (bound && relayService != null && chatId != null) {
            relayService.getMessageRepository().getMessagesForChat(chatId, messages ->
                    messageAdapter.setMessages(messages));
            relayService.getChatRepository().clearUnreadCount(chatId);
        }
    }

    private void sendCurrentMessage() {
        String text = editMessage.getText().toString().trim();
        if (text.isEmpty() || !bound || relayService == null || peerId == null) {
            return;
        }
        try {
            Message sent = relayService.getMessageManager().sendMessage(peerId, text);
            messageAdapter.addMessage(sent);
            editMessage.setText("");
        } catch (Exception e) {
            Toast.makeText(this, "Failed to send: " + e.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    public void onMessageReceived(Message message) {
        if (peerId != null && peerId.equals(message.getSenderId())) {
            runOnUiThread(() -> messageAdapter.addMessage(message));
        }
    }

    @Override
    public void onMessageStatusUpdated(String messageId, int status) {
        runOnUiThread(this::loadMessages);
    }

    @Override
    public void onPeerSessionEstablished(String establishedPeerId) {
    }

    @Override
    public boolean onSupportNavigateUp() {
        finish();
        return true;
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (bound && relayService != null) {
            relayService.getMessageManager().removeListener(this);
            unbindService(serviceConnection);
            bound = false;
        }
    }
}
