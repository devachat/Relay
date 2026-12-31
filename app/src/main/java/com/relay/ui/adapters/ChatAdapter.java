package com.relay.ui.adapters;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.relay.R;
import com.relay.models.Chat;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Signal / WhatsApp style conversation list adapter.
 */
public class ChatAdapter extends RecyclerView.Adapter<ChatAdapter.ViewHolder> {

    public interface OnChatClickListener {
        void onChatClick(Chat chat);
    }

    private final List<Chat> chats = new ArrayList<>();
    private final OnChatClickListener listener;
    private final SimpleDateFormat timeFormat = new SimpleDateFormat("HH:mm", Locale.getDefault());

    public ChatAdapter(OnChatClickListener listener) {
        this.listener = listener;
    }

    public void setChats(List<Chat> newChats) {
        chats.clear();
        if (newChats != null) {
            chats.addAll(newChats);
        }
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_chat, parent, false);
        return new ViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        Chat chat = chats.get(position);
        String name = chat.getPeerName() != null && !chat.getPeerName().isEmpty()
                ? chat.getPeerName()
                : chat.getPeerId();

        holder.peerName.setText(name);
        holder.avatar.setText(name != null && !name.isEmpty()
                ? String.valueOf(Character.toUpperCase(name.charAt(0)))
                : "R");
        holder.lastMessage.setText(chat.getLastMessagePreview() != null ? chat.getLastMessagePreview() : "");
        holder.timestamp.setText(chat.getLastMessageTimestamp() > 0
                ? timeFormat.format(new Date(chat.getLastMessageTimestamp()))
                : "");

        if (chat.getUnreadCount() > 0) {
            holder.unreadBadge.setVisibility(View.VISIBLE);
            holder.unreadBadge.setText(String.valueOf(chat.getUnreadCount()));
        } else {
            holder.unreadBadge.setVisibility(View.GONE);
        }

        holder.itemView.setOnClickListener(v -> {
            if (listener != null) {
                listener.onChatClick(chat);
            }
        });
    }

    @Override
    public int getItemCount() {
        return chats.size();
    }

    static class ViewHolder extends RecyclerView.ViewHolder {
        final TextView avatar;
        final TextView peerName;
        final TextView timestamp;
        final TextView lastMessage;
        final TextView unreadBadge;

        ViewHolder(@NonNull View itemView) {
            super(itemView);
            avatar = itemView.findViewById(R.id.txtAvatar);
            peerName = itemView.findViewById(R.id.txtPeerName);
            timestamp = itemView.findViewById(R.id.txtTimestamp);
            lastMessage = itemView.findViewById(R.id.txtLastMessage);
            unreadBadge = itemView.findViewById(R.id.txtUnreadBadge);
        }
    }
}
