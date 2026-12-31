package com.example.myapplication;

public class BluetoothDeviceItem {
    private final String name;
    private final String address;

    public BluetoothDeviceItem(String name, String address) {
        this.name = name;
        this.address = address;
    }

    public String getName() {
        return name;
    }

    public String getAddress() {
        return address;
    }
}