package com.relay.ui.adapters;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.relay.R;
import com.relay.models.Peer;

import java.util.ArrayList;
import java.util.List;

/**
 * Signal / WhatsApp style nearby peer card adapter.
 */
public class DeviceAdapter extends RecyclerView.Adapter<DeviceAdapter.ViewHolder> {

    public interface OnPeerClickListener {
        void onPeerClick(Peer peer);
    }

    private final List<Peer> peers = new ArrayList<>();
    private final OnPeerClickListener listener;

    public DeviceAdapter(OnPeerClickListener listener) {
        this.listener = listener;
    }

    public void setPeers(List<Peer> newPeers) {
        peers.clear();
        if (newPeers != null) {
            peers.addAll(newPeers);
        }
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_peer, parent, false);
        return new ViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        Peer peer = peers.get(position);
        String name = peer.getDeviceName() != null && !peer.getDeviceName().isEmpty()
                ? peer.getDeviceName()
                : peer.getPeerId();

        holder.avatar.setText(name != null && !name.isEmpty()
                ? String.valueOf(Character.toUpperCase(name.charAt(0)))
                : "P");
        holder.name.setText(name);
        holder.transport.setText(peer.getTransportType().name().replace('_', ' '));
        holder.status.setText(peer.isConnected() ? "Chat" : "Connect");

        holder.itemView.setOnClickListener(v -> {
            if (listener != null) {
                listener.onPeerClick(peer);
            }
        });
    }

    @Override
    public int getItemCount() {
        return peers.size();
    }

    static class ViewHolder extends RecyclerView.ViewHolder {
        final TextView avatar;
        final TextView name;
        final TextView transport;
        final TextView status;

        ViewHolder(@NonNull View itemView) {
            super(itemView);
            avatar = itemView.findViewById(R.id.txtPeerAvatar);
            name = itemView.findViewById(R.id.txtDeviceName);
            transport = itemView.findViewById(R.id.txtDeviceTransport);
            status = itemView.findViewById(R.id.txtDeviceStatus);
        }
    }
}
