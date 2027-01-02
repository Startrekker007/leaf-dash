package com.example.myapplication.elm327;

import android.os.Handler;
import android.os.Looper;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.ReentrantLock;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;

import android.bluetooth.BluetoothDevice;
import android.util.Log;

import com.example.myapplication.BluetoothSerial;

import com.example.myapplication.dashboard.chartLine;
import com.example.myapplication.ui.RecyclerAdaptor;

public class ELM327 {

    public interface TerminalListener {
        void onTerminalLinesReady(List<String> snapshot);
        void onTerminalLineAppended(String line);
    }

    private final List<String> _terminalLog = new ArrayList<>();
    private final Object _logLock = new Object();
    private TerminalListener _terminalListener;

    public void onTerminalFragmentCreated(TerminalListener listener) {
        List<String> snapshot;
        synchronized (_logLock) {
            _terminalListener = listener;
            snapshot = new ArrayList<>(_terminalLog);
        }
        if (listener != null) {
            _mainHandler.post(() -> listener.onTerminalLinesReady(snapshot));
        }
    }

    public void onTerminalFragmentDestroyed() {
        synchronized (_logLock) {
            _terminalListener = null;
        }
    }

    private void appendTerminalLine(String line) {
        TerminalListener listenerCopy;
        synchronized (_logLock) {
            _terminalLog.add(line);
            listenerCopy = _terminalListener;
        }
        if (listenerCopy != null) {
            _mainHandler.post(() -> listenerCopy.onTerminalLineAppended(line));
        }
    }

    // BT Worker threading
    private volatile boolean _destroyRequested = false;
    private ExecutorService _executor;
    private Handler _mainHandler;
    private ReentrantLock _lock;
    private BlockingQueue<String> _ATCommandQueue;

    private BluetoothDevice _btdev = null;
    private volatile boolean _device_selected = false;
    private volatile boolean _device_connected = false;
    private BluetoothSerial _btSerialManager;

    // UI items
    private RecyclerAdaptor _terminalAdaptor;
    private ArrayList<String> _terminalData;
    private volatile boolean _isFragmentActive = false;
    public ELM327(BluetoothSerial btserial){
        _executor = Executors.newSingleThreadExecutor();
        _mainHandler = new Handler(Looper.getMainLooper());
        _lock = new ReentrantLock();
        _ATCommandQueue = new LinkedBlockingQueue<>();
        _btSerialManager = btserial;
        _terminalData = new ArrayList<>();
        _terminalAdaptor = new RecyclerAdaptor(_terminalData);
    }

    public boolean selectDevice(BluetoothDevice device){
        try {
            if (!_lock.tryLock(1000, TimeUnit.MILLISECONDS)) {
                return false;
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        }

        try {
            _btdev = device;
            _device_selected = true;
            return true;
        } finally {
            _lock.unlock();
        }
    }

    public void startMonitoringThreads(chartLine<Float> chart){
        appendTerminalLine("SYS> ELM327 Console Started");
        Log.d("DEBUG", "startMonitoringThreads: ");

        _executor.execute(() -> {
            Float ctr = -10.0f;
            while(!_destroyRequested && !Thread.currentThread().isInterrupted()){
                ctr += 0.5f;
                if(ctr >= 10.0f){ctr = -10.0f;}
                chart.update(ctr);
                // First check if a device is actually conneced
                if(!_device_connected){
                    // Check if a BT device has been selected
                    if(!_device_selected){
                        // Sleep then continue
                        try{Thread.sleep(50);}catch(InterruptedException e){e.printStackTrace(); break;}
                        continue;
                    }
                    // Bluetooth device selected. Attempt to open a serial socket
                    if(!_btSerialManager.serialConnect(_btdev, 1000, TimeUnit.MILLISECONDS)){
                        _device_selected = false;
                        _device_connected = false;
                        try {
                            appendTerminalLine("SYS> Failed to connect to " + _btdev.getName());
                        }catch(SecurityException e){e.printStackTrace();}
                        continue;
                    }

                    // Consume all initial characters and attempt to identify
                    while(_btSerialManager.serialReceive(1) > 0){}
                    // Send ATZ to reset (ensure \r is sent if serialSend doesn't add it)
                    _btSerialManager.serialSend("ATZ\r");

                    // Wait longer for reset; ideally read until '>' prompt if your helper supports it
                    String resp = _btSerialManager.serialReceiveUntil(256, '>', 2000, TimeUnit.MILLISECONDS);
                    if (resp == null || resp.trim().isEmpty()) {
                        appendTerminalLine("SYS> ATZ timed out / empty response");
                        _device_selected = false;
                        _device_connected = false;
                        continue;
                    }

                    String normalized = resp.replace("\r", "\n").trim();
                    appendTerminalLine("RX> " + normalized);

                    if (normalized.contains("ELM327")) {
                        _device_selected = false;
                        _device_connected = true;
                        appendTerminalLine("SYS> Connected");
                        // Optional next step: _btSerialManager.serialSend("ATE0\r");
                    } else {
                        appendTerminalLine("SYS> Unexpected ATZ banner, retrying...");
                        _device_selected = false;
                        _device_connected = false;
                        continue;
                    }
                }

                // Connected loop:
                String cmd = null;
                try {
                    cmd = _ATCommandQueue.poll(50, TimeUnit.MILLISECONDS);
                }
                catch(InterruptedException e){
                    // Shutdown requested
                    e.printStackTrace();
                    break;
                }
                if(cmd != null){
                    if(!handleELM327Command(cmd)){
                        Log.d("BTERR", "Invalid AT command");
                    }
                }
            }
        });
    }

    private boolean handleELM327Command(String cmd){
        return false;
    }

}
