package com.example.myapplication.ui;
import com.example.myapplication.BluetoothDeviceAdapter;
import com.example.myapplication.BluetoothDeviceItem;
import com.example.myapplication.R;
import com.google.android.material.bottomsheet.BottomSheetDialogFragment;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import java.util.ArrayList;
import java.util.List;

public class BluetoothPickerBottomSheet extends BottomSheetDialogFragment{



    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater,
                             @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.bluetoothdevicesdialog, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        RecyclerView recyclerView = view.findViewById(R.id.rv_devices);
        recyclerView.setLayoutManager(new LinearLayoutManager(requireContext()));
        BluetoothDeviceAdapter adapter = new BluetoothDeviceAdapter(
                devices,
                (device, position) -> {
                    if (listener != null) {
                        listener.onDeviceSelected(device, position);
                    }
                    dismiss();
                }
        );
        recyclerView.setAdapter(adapter);
    }

    public interface OnDeviceSelectedListener {
        void onDeviceSelected(BluetoothDeviceItem device, int position);
    }

    private OnDeviceSelectedListener listener;
    private List<BluetoothDeviceItem> devices = new ArrayList<>();

    public static BluetoothPickerBottomSheet newInstance(List<BluetoothDeviceItem> devices) {
        BluetoothPickerBottomSheet fragment = new BluetoothPickerBottomSheet();
        fragment.devices = (devices != null) ? new ArrayList<>(devices) : new ArrayList<>();
        return fragment;
    }

    public void setOnDeviceSelectedListener(OnDeviceSelectedListener listener) {
        this.listener = listener;
    }
}
