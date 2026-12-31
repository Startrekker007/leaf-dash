package com.example.myapplication;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import java.util.ArrayList;
import java.util.List;

public class BluetoothDeviceAdapter
        extends RecyclerView.Adapter<BluetoothDeviceAdapter.DeviceViewHolder> {

    public interface OnConnectClickListener {
        void onConnectClick(BluetoothDeviceItem device, int position);
    }

    private final List<BluetoothDeviceItem> devices = new ArrayList<>();
    private final OnConnectClickListener listener;

    public BluetoothDeviceAdapter(List<BluetoothDeviceItem> initialDevices,
                                  OnConnectClickListener listener) {
        if (initialDevices != null) {
            devices.addAll(initialDevices);
        }
        this.listener = listener;
    }

    @NonNull
    @Override
    public DeviceViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.bluetooth_device_layout, parent, false);
        return new DeviceViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull DeviceViewHolder holder, int position) {
        BluetoothDeviceItem device = devices.get(position);
        holder.tvDeviceName.setText(device.getName());
        holder.btnConnect.setOnClickListener(v -> {
            int adapterPos = holder.getBindingAdapterPosition();
            if (adapterPos != RecyclerView.NO_POSITION && listener != null) {
                listener.onConnectClick(devices.get(adapterPos), adapterPos);
            }
        });
    }

    @Override
    public int getItemCount() {
        return devices.size();
    }

    // Reuse this same adapter instance when the Bluetooth list changes
    public void setDevices(List<BluetoothDeviceItem> newDevices) {
        devices.clear();
        if (newDevices != null) {
            devices.addAll(newDevices);
        }
        notifyDataSetChanged();
    }

    public static class DeviceViewHolder extends RecyclerView.ViewHolder {
        final TextView tvDeviceName;
        final Button btnConnect;

        public DeviceViewHolder(@NonNull View itemView) {
            super(itemView);
            tvDeviceName = itemView.findViewById(R.id.tv_device_name);
            btnConnect = itemView.findViewById(R.id.btn_connect);
        }
    }
}
