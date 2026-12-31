package com.example.myapplication;
import android.Manifest;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothClass;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothManager;
import android.bluetooth.BluetoothSocket;
import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.ParcelUuid;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.locks.Condition;
import java.util.concurrent.locks.ReentrantLock;

import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

public class BluetoothSerial {

    private static final String TAG = "BluetoothSerial";

    public static final UUID SPP_UUID =
            UUID.fromString("00001101-0000-1000-8000-00805F9B34FB");

    private static final int MAX_BUFFER_CHARS = 65536;
    private static final int READ_CHUNK_BYTES = 1024;

    private final Context appContext;
    @Nullable
    private final BluetoothAdapter bluetoothAdapter;

    private final ReentrantLock stateLock = new ReentrantLock();
    private final ReentrantLock ioLock = new ReentrantLock();
    private final ReentrantLock bufferLock = new ReentrantLock();
    private final Condition dataAvailable = bufferLock.newCondition();

    private final Deque<Character> rxBuffer = new ArrayDeque<>();

    @Nullable
    private BluetoothSocket socket;
    @Nullable
    private InputStream inputStream;
    @Nullable
    private OutputStream outputStream;
    @Nullable
    private Thread readerThread;

    private volatile boolean connected = false;
    private volatile boolean disconnectRequested = false;

    private static final long DEFAULT_CONNECT_TIMEOUT_MS = 10_000L;

    private final ExecutorService connectExecutor = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "BluetoothSerial-Connect");
        t.setDaemon(true);
        return t;
    });

    public BluetoothSerial(@NonNull Context context) {
        this.appContext = context.getApplicationContext();
        BluetoothManager manager = appContext.getSystemService(BluetoothManager.class);
        this.bluetoothAdapter = manager != null ? manager.getAdapter() : null;
        if (this.bluetoothAdapter == null) {
            Log.w(TAG, "BluetoothAdapter is null; Bluetooth is unavailable on this device");
        }
    }

    public ArrayList<BluetoothDevice> getPairedDevices() {
        ArrayList<BluetoothDevice> result = new ArrayList<>();
        if (bluetoothAdapter == null) {
            Log.w(TAG, "getPairedDevices: BluetoothAdapter is null");
            return result;
        }
        if (!hasBluetoothConnectPermission()) {
            Log.e(TAG, "getPairedDevices: missing BLUETOOTH_CONNECT permission");
            return result;
        }
        Set<BluetoothDevice> bonded = null;
        try {
            bonded = bluetoothAdapter.getBondedDevices();
        }
        catch(SecurityException e){
            e.printStackTrace();
            return null;
        }
        if (bonded == null) {
            Log.w(TAG, "getPairedDevices: bondedDevices set is null");
            return result;
        }

        for (BluetoothDevice device : bonded) {
            if (isSerialProfileDevice(device)) {
                result.add(device);
            } else {
                Log.d(TAG, "getPairedDevices: skipping non-serial device " + safeDeviceLabel(device));
            }
        }
        Log.d(TAG, "getPairedDevices: returning " + result.size() + " serial-capable device(s)");
        return result;
    }


    public boolean serialConnect(@Nullable BluetoothDevice dev, long timeout, @NonNull TimeUnit unit) {
        if (dev == null) {
            Log.e(TAG, "serialConnect: device is null");
            return false;
        }
        if (timeout <= 0L) {
            Log.w(TAG, "serialConnect: timeout must be > 0, got " + timeout);
            return false;
        }
        if (bluetoothAdapter == null) {
            Log.e(TAG, "serialConnect: BluetoothAdapter is null");
            return false;
        }
        if (!hasBluetoothConnectPermission()) {
            Log.e(TAG, "serialConnect: missing BLUETOOTH_CONNECT permission");
            return false;
        }
        if (!isSerialProfileDevice(dev)) {
            Log.e(TAG, "serialConnect: rejected non-serial profile device " + safeDeviceLabel(dev));
            return false;
        }

        disconnect();

        stateLock.lock();
        BluetoothSocket candidateSocket = null;
        try {
            disconnectRequested = false;
            Log.d(TAG, "serialConnect: canceling discovery before connecting to " + safeDeviceLabel(dev));
            if (canCancelDiscovery() && bluetoothAdapter.isDiscovering()) {
                bluetoothAdapter.cancelDiscovery();
            }

            candidateSocket = dev.createRfcommSocketToServiceRecord(SPP_UUID);
            final BluetoothSocket socketToConnect = candidateSocket;

            long timeoutMs = Math.max(1L, unit.toMillis(timeout));
            Log.d(TAG, "serialConnect: calling socket.connect() with timeout=" + timeoutMs + "ms for " + safeDeviceLabel(dev));

            Callable<Void> connectTask = () -> {
                socketToConnect.connect();
                return null;
            };

            Future<Void> future = connectExecutor.submit(connectTask);
            try {
                future.get(timeout, unit);
            } catch (TimeoutException e) {
                Log.e(TAG, "serialConnect: timed out after " + timeoutMs + "ms for " + safeDeviceLabel(dev), e);
                future.cancel(true);
                closeCandidateSocketQuietly(socketToConnect);
                return false;
            } catch (InterruptedException e) {
                Log.w(TAG, "serialConnect: interrupted while connecting to " + safeDeviceLabel(dev), e);
                Thread.currentThread().interrupt();
                future.cancel(true);
                closeCandidateSocketQuietly(socketToConnect);
                return false;
            } catch (ExecutionException e) {
                Throwable cause = e.getCause();
                Log.e(TAG, "serialConnect: connect task failed for " + safeDeviceLabel(dev), cause != null ? cause : e);
                closeCandidateSocketQuietly(socketToConnect);
                return false;
            }

            InputStream in = candidateSocket.getInputStream();
            OutputStream out = candidateSocket.getOutputStream();

            socket = candidateSocket;
            inputStream = in;
            outputStream = out;
            connected = true;

            clearBufferLocked();

            Thread thread = new Thread(this::readerLoop, "BluetoothSerial-Reader");
            thread.setDaemon(true);
            readerThread = thread;
            thread.start();

            Log.d(TAG, "serialConnect: connected and reader thread started for " + safeDeviceLabel(dev));
            return true;
        } catch (IOException | SecurityException e) {
            Log.e(TAG, "serialConnect: failed for " + safeDeviceLabel(dev), e);
            closeCandidateSocketQuietly(candidateSocket);
            closeSocketQuietly();
            return false;
        } finally {
            stateLock.unlock();
        }
    }

    public boolean serialConnect(@Nullable BluetoothDevice dev) {
        return serialConnect(dev, DEFAULT_CONNECT_TIMEOUT_MS, TimeUnit.MILLISECONDS);
    }

    private void closeCandidateSocketQuietly(@Nullable BluetoothSocket candidate) {
        if (candidate == null) {
            return;
        }
        try {
            candidate.close();
        } catch (IOException e) {
            Log.d(TAG, "closeCandidateSocketQuietly: error closing candidate socket", e);
        }
    }

    public boolean serialSend(@Nullable String txdata) {
        if (txdata == null) {
            Log.w(TAG, "serialSend: txdata is null");
            return false;
        }
        if (!isConnected()) {
            Log.w(TAG, "serialSend: not connected");
            return false;
        }

        byte[] bytes = txdata.getBytes(StandardCharsets.UTF_8);
        ioLock.lock();
        try {
            OutputStream out = getOutputStreamSnapshot();
            if (out == null || !connected) {
                Log.w(TAG, "serialSend: outputStream unavailable");
                return false;
            }
            out.write(bytes);
            out.flush();
            Log.d(TAG, "serialSend: sent " + bytes.length + " byte(s)");
            return true;
        } catch (IOException e) {
            Log.e(TAG, "serialSend: write failed, disconnecting", e);
            disconnect();
            return false;
        } finally {
            ioLock.unlock();
        }
    }

    public int serialReceive(int numChars, long timeout, @NonNull TimeUnit unit) {
        if (numChars <= 0) {
            Log.w(TAG, "serialReceive: numChars must be > 0, got " + numChars);
            return 0;
        }
        if (timeout < 0L) {
            Log.w(TAG, "serialReceive: timeout must be >= 0, got " + timeout);
            return 0;
        }

        bufferLock.lock();
        try {
            if (rxBuffer.isEmpty() && timeout > 0L) {
                long remainingNanos = unit.toNanos(timeout);
                while (rxBuffer.isEmpty() && connected && !disconnectRequested && remainingNanos > 0L) {
                    remainingNanos = dataAvailable.awaitNanos(remainingNanos);
                }
            }

            int available = rxBuffer.size();
            int toRead = Math.min(numChars, available);
            for (int i = 0; i < toRead; i++) {
                rxBuffer.pollFirst();
            }
            Log.d(TAG, "serialReceive: requested=" + numChars + " consumed=" + toRead
                    + " remaining=" + rxBuffer.size() + " timeoutMs=" + unit.toMillis(timeout));
            return toRead;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            Log.w(TAG, "serialReceive: interrupted while waiting for data", e);
            return 0;
        } finally {
            bufferLock.unlock();
        }
    }

    @Nullable
    public String serialReceiveUntil(int maxChars, char terminator, long timeout, @NonNull TimeUnit unit) {
        if (maxChars <= 0) {
            Log.w(TAG, "serialReceiveUntil: maxChars must be > 0, got " + maxChars);
            return null;
        }
        if (timeout < 0L) {
            Log.w(TAG, "serialReceiveUntil: timeout must be >= 0, got " + timeout);
            return null;
        }

        bufferLock.lock();
        try {
            if (rxBuffer.isEmpty() && timeout > 0L) {
                long remainingNanos = unit.toNanos(timeout);
                while (rxBuffer.isEmpty() && connected && !disconnectRequested && remainingNanos > 0L) {
                    remainingNanos = dataAvailable.awaitNanos(remainingNanos);
                }
            }

            if (rxBuffer.isEmpty()) {
                Log.d(TAG, "serialReceiveUntil: no data within timeout, returning null");
                return null;
            }

            StringBuilder sb = new StringBuilder(Math.min(maxChars, rxBuffer.size()));
            int count = 0;
            boolean foundTerminator = false;

            while (count < maxChars && !rxBuffer.isEmpty()) {
                char c = rxBuffer.pollFirst();
                if (c == terminator) {
                    foundTerminator = true;
                    break;
                }
                sb.append(c);
                count++;
            }

            Log.d(TAG, "serialReceiveUntil: read=" + count + " foundTerminator=" + foundTerminator
                    + " remaining=" + rxBuffer.size());
            return sb.toString();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            Log.w(TAG, "serialReceiveUntil: interrupted while waiting for data", e);
            return null;
        } finally {
            bufferLock.unlock();
        }
    }

    public int serialReceive(int numChars) {
        return serialReceive(numChars, 0L, TimeUnit.MILLISECONDS);
    }

    @Nullable
    public String serialReceiveUntil(int maxChars, char terminator) {
        return serialReceiveUntil(maxChars, terminator, 0L, TimeUnit.MILLISECONDS);
    }

    public boolean isConnected() {
        stateLock.lock();
        try {
            boolean active = connected && socket != null && socket.isConnected();
            if (connected && !active) {
                Log.w(TAG, "isConnected: socket no longer connected");
                connected = false;
            }
            return active;
        } finally {
            stateLock.unlock();
        }
    }

    public void disconnect() {
        stateLock.lock();
        Thread threadToJoin;
        try {
            disconnectRequested = true;
            connected = false;
            threadToJoin = readerThread;
            readerThread = null;
            closeSocketQuietly();
            Log.d(TAG, "disconnect: socket and streams closed");
        } finally {
            stateLock.unlock();
        }

        if (threadToJoin != null && Thread.currentThread() != threadToJoin) {
            threadToJoin.interrupt();
            try {
                threadToJoin.join(1000L);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                Log.w(TAG, "disconnect: interrupted while waiting for reader thread", e);
            }
        }

        bufferLock.lock();
        try {
            dataAvailable.signalAll();
        } finally {
            bufferLock.unlock();
        }
    }

    private void readerLoop() {
        Log.d(TAG, "readerLoop: started");
        byte[] chunk = new byte[READ_CHUNK_BYTES];

        while (!disconnectRequested) {
            InputStream in = getInputStreamSnapshot();
            if (in == null) {
                Log.w(TAG, "readerLoop: inputStream is null, exiting");
                break;
            }

            try {
                int bytesRead = in.read(chunk);
                if (bytesRead == -1) {
                    Log.w(TAG, "readerLoop: EOF reached");
                    break;
                }
                if (bytesRead == 0) {
                    continue;
                }

                String decoded = new String(chunk, 0, bytesRead, StandardCharsets.UTF_8);
                appendToBuffer(decoded);
                Log.d(TAG, "readerLoop: read " + bytesRead + " byte(s)");
            } catch (IOException e) {
                if (!disconnectRequested) {
                    Log.e(TAG, "readerLoop: read error, marking disconnected", e);
                } else {
                    Log.d(TAG, "readerLoop: stopped during disconnect");
                }
                break;
            }
        }

        stateLock.lock();
        try {
            connected = false;
            closeSocketQuietly();
        } finally {
            stateLock.unlock();
        }

        bufferLock.lock();
        try {
            dataAvailable.signalAll();
        } finally {
            bufferLock.unlock();
        }

        Log.d(TAG, "readerLoop: exited");
    }

    private void appendToBuffer(@NonNull String text) {
        bufferLock.lock();
        try {
            for (int i = 0; i < text.length(); i++) {
                if (rxBuffer.size() >= MAX_BUFFER_CHARS) {
                    rxBuffer.pollFirst();
                }
                rxBuffer.addLast(text.charAt(i));
            }
            dataAvailable.signalAll();
        } finally {
            bufferLock.unlock();
        }
    }

    private void clearBufferLocked() {
        bufferLock.lock();
        try {
            rxBuffer.clear();
            dataAvailable.signalAll();
        } finally {
            bufferLock.unlock();
        }
    }

    @Nullable
    private InputStream getInputStreamSnapshot() {
        stateLock.lock();
        try {
            return inputStream;
        } finally {
            stateLock.unlock();
        }
    }

    @Nullable
    private OutputStream getOutputStreamSnapshot() {
        stateLock.lock();
        try {
            return outputStream;
        } finally {
            stateLock.unlock();
        }
    }

    private void closeSocketQuietly() {
        ioLock.lock();
        try {
            if (inputStream != null) {
                try {
                    inputStream.close();
                } catch (IOException e) {
                    Log.d(TAG, "closeSocketQuietly: inputStream close error", e);
                }
                inputStream = null;
            }
            if (outputStream != null) {
                try {
                    outputStream.close();
                } catch (IOException e) {
                    Log.d(TAG, "closeSocketQuietly: outputStream close error", e);
                }
                outputStream = null;
            }
            if (socket != null) {
                try {
                    socket.close();
                } catch (IOException e) {
                    Log.d(TAG, "closeSocketQuietly: socket close error", e);
                }
                socket = null;
            }
        } finally {
            ioLock.unlock();
        }
    }

    private boolean isSerialProfileDevice(@NonNull BluetoothDevice device) {
        try {
            ParcelUuid[] uuids = device.getUuids();
            if (uuids != null) {
                for (ParcelUuid uuid : uuids) {
                    if (SPP_UUID.equals(uuid.getUuid())) {
                        return true;
                    }
                }
                Log.d(TAG, "isSerialProfileDevice: UUIDs present without SPP for "
                        + safeDeviceLabel(device) + " -> " + Arrays.toString(uuids));
                return false;
            }

            // Fallback when SDP UUIDs haven't been cached yet (common on some bonded devices)
            BluetoothClass btClass = device.getBluetoothClass();
            if (btClass != null) {
                int major = btClass.getMajorDeviceClass();
                boolean classicSerialCandidate =
                        major == BluetoothClass.Device.Major.UNCATEGORIZED
                                || major == BluetoothClass.Device.Major.COMPUTER
                                || major == BluetoothClass.Device.Major.PHONE
                                || major == BluetoothClass.Device.Major.TOY;
                Log.d(TAG, "isSerialProfileDevice: no cached UUIDs, majorClass=" + major
                        + " candidate=" + classicSerialCandidate + " for " + safeDeviceLabel(device));
                return classicSerialCandidate;
            }
        } catch (SecurityException e) {
            Log.e(TAG, "isSerialProfileDevice: SecurityException inspecting device", e);
        }
        return false;
    }

    private boolean hasBluetoothConnectPermission() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            return true;
        }
        return ContextCompat.checkSelfPermission(appContext, Manifest.permission.BLUETOOTH_CONNECT)
                == PackageManager.PERMISSION_GRANTED;
    }

    private boolean canCancelDiscovery() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            return true;
        }
        return ContextCompat.checkSelfPermission(appContext, Manifest.permission.BLUETOOTH_SCAN)
                == PackageManager.PERMISSION_GRANTED;
    }

    @NonNull
    private String safeDeviceLabel(@NonNull BluetoothDevice device) {
        try {
            String name = hasBluetoothConnectPermission() ? device.getName() : null;
            return (name != null ? name : "unknown") + " [" + device.getAddress() + "]";
        } catch (SecurityException e) {
            return device.getAddress();
        }
    }
}