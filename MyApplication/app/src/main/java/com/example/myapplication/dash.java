package com.example.myapplication;

import android.os.Bundle;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import android.graphics.Color;
import android.os.Bundle;
import androidx.appcompat.app.AppCompatActivity;

import com.example.myapplication.dashboard.chartLine;
import com.example.myapplication.elm327.ELM327;
import com.github.mikephil.charting.charts.LineChart;
import com.github.mikephil.charting.components.XAxis;
import com.github.mikephil.charting.data.Entry;
import com.github.mikephil.charting.data.LineData;
import com.github.mikephil.charting.data.LineDataSet;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;


/**
 * A simple {@link Fragment} subclass.
 * Use the {@link dash#newInstance} factory method to
 * create an instance of this fragment.
 */
public class dash extends Fragment {

    // TODO: Rename parameter arguments, choose names that match
    // the fragment initialization parameters, e.g. ARG_ITEM_NUMBER
    private static final String ARG_PARAM1 = "param1";
    private static final String ARG_PARAM2 = "param2";

    // TODO: Rename and change types of parameters
    private String mParam1;
    private String mParam2;

    public dash() {
        // Required empty public constructor
    }

    /**
     * Use this factory method to create a new instance of
     * this fragment using the provided parameters.
     *
     * @param param1 Parameter 1.
     * @param param2 Parameter 2.
     * @return A new instance of fragment dash.
     */
    // TODO: Rename and change types and number of parameters
    public static dash newInstance(String param1, String param2) {
        dash fragment = new dash();
        Bundle args = new Bundle();
        args.putString(ARG_PARAM1, param1);
        args.putString(ARG_PARAM2, param2);
        fragment.setArguments(args);
        return fragment;
    }

    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (getArguments() != null) {
            mParam1 = getArguments().getString(ARG_PARAM1);
            mParam2 = getArguments().getString(ARG_PARAM2);
        }
    }

    @Override
    public View onCreateView(LayoutInflater inflater, ViewGroup container,
                             Bundle savedInstanceState) {
        // Inflate the layout for this fragment
        return inflater.inflate(R.layout.fragment_dash, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        if (!(requireActivity() instanceof MainActivity)) {
            return;
        }

        chartLine<Float> chart = ((MainActivity) requireActivity()).getKWChart();
        if (chart == null) {
            return;
        }
        bindChart(view.findViewById(R.id.chart), chart);
    }

    @Override
    public void onDestroyView() {
        if (!(requireActivity() instanceof MainActivity)) {
            return;
        }

        chartLine<Float> chart = ((MainActivity) requireActivity()).getKWChart();
        if (chart == null) {
            return;
        }
        chart.onChartFragmentDestroyed();;
        super.onDestroyView();
    }

    private void bindChart(LineChart chart, chartLine<Float> controller) {
        controller.onChartFragmentCreated(new chartLine.LineChartUpdaters<Float>() {
            @Override
            public void setupLineChart(List<Float> values, List<Double> relativeSeconds) {
                if (!isAdded() || getView() == null) return;

                chart.getDescription().setText(controller.getTitle());
                chart.getDescription().setEnabled(true);

                XAxis xAxis = chart.getXAxis();
                xAxis.setPosition(XAxis.XAxisPosition.BOTTOM);
                xAxis.setGranularity(1f);

                chart.getAxisRight().setEnabled(false);
                applySeries(chart, values, relativeSeconds, controller.getUnitLabel());
            }

            @Override
            public void updateLineChart(List<Float> values, List<Double> relativeSeconds) {
                if (!isAdded() || getView() == null) return;

                applySeries(chart, values, relativeSeconds, controller.getUnitLabel());
            }
        });
    }

    private void applySeries(LineChart chart, List<Float> values, List<Double> relativeSeconds, String label) {
        List<Entry<Object>> entries = new ArrayList<>(values.size());
        for (int i = 0; i < values.size(); i++) {
            entries.add(new Entry(relativeSeconds.get(i).floatValue(), values.get(i), null, null));
        }

        LineDataSet<Object> dataSet = new LineDataSet(entries, label);
        dataSet.setDrawValuesEnabled(false);
        dataSet.setDrawCirclesEnabled(false);
        dataSet.setLineWidth(3.0f);
        LineData data = new LineData(dataSet);
        chart.setData(data);
        chart.invalidate();
    }

}