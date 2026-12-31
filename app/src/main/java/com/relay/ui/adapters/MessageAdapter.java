package com.relay.ui.adapters;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.relay.R;
import com.relay.models.Message;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Signal / WhatsApp style chat bubble adapter with right-aligned outgoing
 * and left-aligned incoming messages plus delivery checkmarks.
 */
public class MessageAdapter extends RecyclerView.Adapter<MessageAdapter.ViewHolder> {

    public interface OnMessageClickListener {
        void onMessageClick(Message message);
    }

    private static final int VIEW_TYPE_SENT = 1;
    private static final int VIEW_TYPE_RECEIVED = 2;

    private final List<Message> messages = new ArrayList<>();
    private final SimpleDateFormat timeFormat = new SimpleDateFormat("HH:mm", Locale.getDefault());
    private OnMessageClickListener clickListener;

    public void setOnMessageClickListener(OnMessageClickListener listener) {
        this.clickListener = listener;
    }

    public void setMessages(List<Message> newMessages) {
        messages.clear();
        if (newMessages != null) {
            messages.addAll(newMessages);
        }
        notifyDataSetChanged();
    }

    public void addMessage(Message message) {
        messages.add(message);
        notifyItemInserted(messages.size() - 1);
    }

    @Override
    public int getItemViewType(int position) {
        return messages.get(position).isOutgoing() ? VIEW_TYPE_SENT : VIEW_TYPE_RECEIVED;
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        int layoutId = viewType == VIEW_TYPE_SENT
                ? R.layout.item_message_sent
                : R.layout.item_message_received;
        View view = LayoutInflater.from(parent.getContext()).inflate(layoutId, parent, false);
        return new ViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        Message msg = messages.get(position);
        holder.body.setText(msg.getContent());
        holder.time.setText(msg.getTimestamp() > 0
                ? timeFormat.format(new Date(msg.getTimestamp()))
                : "");

        if (holder.status != null) {
            holder.status.setText(statusSymbol(msg.getStatus()));
            int colorRes = msg.getStatus() == Message.STATUS_DELIVERED
                    ? R.color.relay_check_gold
                    : R.color.relay_text_secondary;
            holder.status.setTextColor(holder.itemView.getContext().getColor(colorRes));
        }
        holder.itemView.setOnClickListener(v -> {
            if (clickListener != null) {
                clickListener.onMessageClick(msg);
            }
        });
    }

    private String statusSymbol(int status) {
        switch (status) {
            case Message.STATUS_DELIVERED:
                return "✓✓";
            case Message.STATUS_SENT:
                return "✓";
            case Message.STATUS_FAILED:
                return "Tap to retry";
            default:
                return "◷";
        }
    }

    @Override
    public int getItemCount() {
        return messages.size();
    }

    static class ViewHolder extends RecyclerView.ViewHolder {
        final TextView body;
        final TextView time;
        final TextView status;

        ViewHolder(@NonNull View itemView) {
            super(itemView);
            body = itemView.findViewById(R.id.txtMessageBody);
            time = itemView.findViewById(R.id.txtMessageTime);
            status = itemView.findViewById(R.id.txtMessageStatus);
        }
    }
}
