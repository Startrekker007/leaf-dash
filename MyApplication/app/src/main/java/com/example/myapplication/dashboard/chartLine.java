package com.example.myapplication.dashboard;

import android.os.Handler;
import android.os.Looper;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Objects;

public class chartLine<E extends Number> {

    public interface LineChartUpdaters<T extends Number> {
        // Setup callback when fragment is loaded (configure axes, title, and initial data)
        void setupLineChart(List<T> values, List<Double> relativeSeconds);

        // Update callback after loading when new data is available
        void updateLineChart(List<T> values, List<Double> relativeSeconds);
    }

    private static final long WINDOW_DURATION_MS = 30_000L;

    private final String title;
    private final String unitLabel;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final Object lock = new Object();

    private final Deque<Sample<E>> samples = new ArrayDeque<>();
    private long startTimeMs = 0L;
    private boolean initialized = false;

    @Nullable
    private LineChartUpdaters<E> updaters;

    public chartLine(@NonNull String title, @NonNull String unitLabel) {
        this.title = title;
        this.unitLabel = unitLabel;
    }

    public String getTitle() {
        return title;
    }

    public String getUnitLabel() {
        return unitLabel;
    }

    /** Sets (or resets) the starting timestamp and clears any prior window data. */
    public void init() {
        synchronized (lock) {
            samples.clear();
            startTimeMs = android.os.SystemClock.elapsedRealtime();
            initialized = true;
        }
    }

    /** Appends a value at the current timestamp and prunes entries older than 30 seconds. */
    public void update(@NonNull E value) {
        Objects.requireNonNull(value, "value");

        List<E> valuesSnapshot;
        List<Double> secondsSnapshot;
        LineChartUpdaters<E> listenerCopy;

        synchronized (lock) {
            if (!initialized) {
                startTimeMs = android.os.SystemClock.elapsedRealtime();
                initialized = true;
            }

            long nowMs = android.os.SystemClock.elapsedRealtime();
            long cutoffMs = nowMs - WINDOW_DURATION_MS;

            samples.addLast(new Sample<>(nowMs, value));
            pruneLocked(cutoffMs);

            valuesSnapshot = new ArrayList<>(samples.size());
            secondsSnapshot = new ArrayList<>(samples.size());
            for (Sample<E> s : samples) {
                valuesSnapshot.add(s.value);
                secondsSnapshot.add((s.timestampMs - startTimeMs) / 1000.0);
            }

            listenerCopy = this.updaters;
        }

        if (listenerCopy != null) {
            final List<E> finalValues = valuesSnapshot;
            final List<Double> finalSeconds = secondsSnapshot;
            mainHandler.post(() -> listenerCopy.updateLineChart(finalValues, finalSeconds));
        }
    }

    /** Attaches the fragment's callbacks and pushes the current buffered window for setup. */
    public void onChartFragmentCreated(@Nullable LineChartUpdaters<E> updaters) {
        List<E> valuesSnapshot;
        List<Double> secondsSnapshot;

        synchronized (lock) {
            this.updaters = updaters;
            if (updaters == null) {
                return;
            }

            if (initialized) {
                long cutoffMs = android.os.SystemClock.elapsedRealtime() - WINDOW_DURATION_MS;
                pruneLocked(cutoffMs);
            }

            valuesSnapshot = new ArrayList<>(samples.size());
            secondsSnapshot = new ArrayList<>(samples.size());
            for (Sample<E> s : samples) {
                valuesSnapshot.add(s.value);
                secondsSnapshot.add((s.timestampMs - startTimeMs) / 1000.0);
            }
        }

        final List<E> finalValues = valuesSnapshot;
        final List<Double> finalSeconds = secondsSnapshot;
        mainHandler.post(() -> updaters.setupLineChart(finalValues, finalSeconds));
    }

    /** Detaches the fragment's callbacks so background updates do not leak or hit a dead view. */
    public void onChartFragmentDestroyed() {
        synchronized (lock) {
            this.updaters = null;
        }
    }

    private void pruneLocked(long cutoffMs) {
        while (!samples.isEmpty() && samples.peekFirst().timestampMs < cutoffMs) {
            samples.pollFirst();
        }
    }

    private static final class Sample<T> {
        final long timestampMs;
        final T value;

        Sample(long timestampMs, T value) {
            this.timestampMs = timestampMs;
            this.value = value;
        }
    }
}