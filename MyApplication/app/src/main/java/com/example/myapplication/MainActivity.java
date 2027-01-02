package com.example.myapplication;

import android.annotation.SuppressLint;
import android.bluetooth.BluetoothDevice;
import android.os.Bundle;
import android.util.Log;
import android.view.MenuItem;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.appcompat.widget.Toolbar;

import com.example.myapplication.ui.BluetoothPickerBottomSheet;
import com.example.myapplication.elm327.ELM327;
import com.example.myapplication.dashboard.chartLine;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

public class MainActivity extends AppCompatActivity {

    BluetoothSerial _btSer;
    private ELM327 _obd2;
    private chartLine<Float> _kwChart;

    @SuppressLint("MissingInflatedId")
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        WindowCompat.enableEdgeToEdge(getWindow());
        setContentView(R.layout.activity_main);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });


        _kwChart = new chartLine<>("Battery KW", "KW");
        _kwChart.init();
        _kwChart.update(0.0f);
        _btSer = new BluetoothSerial(this);
        _obd2 = new ELM327(_btSer);
        // Start the obd2 worker thread
        _obd2.startMonitoringThreads(_kwChart);
        // Initialize bluetooth handler
        ArrayList<BluetoothDevice> devices = _btSer.getPairedDevices();

        Toolbar toolbar = findViewById(R.id.toolbar);
        toolbar.setOnMenuItemClickListener(new Toolbar.OnMenuItemClickListener() {
            @Override
            public boolean onMenuItemClick(MenuItem item) {
                String id = item.getTitle().toString();
                if(id.equals("Dash")){
                    getSupportFragmentManager().beginTransaction()
                            .replace(R.id.main_fragment_view, new dash())
                            .setReorderingAllowed(true)
                            .addToBackStack(null)
                            .commit();
                    toolbar.setTitle("Dashboard");
                }
                if(id.equals("ELM327 Console")){
                    getSupportFragmentManager().beginTransaction()
                            .replace(R.id.main_fragment_view, new elm327console())
                            .setReorderingAllowed(true)
                            .addToBackStack(null)
                            .commit();
                    toolbar.setTitle("ELM327 AT Console");
                }
                if(id.equals("Settings")){
                    getSupportFragmentManager().beginTransaction()
                            .replace(R.id.main_fragment_view, new settings())
                            .setReorderingAllowed(true)
                            .addToBackStack(null)
                            .commit();
                    toolbar.setTitle("Settings");
                }
                if(id.equals("Connect")){
                    List<BluetoothDeviceItem> sampleDevices = new ArrayList<>();
                    for(int i = 0;i<devices.size();i++){
                        try {
                            String addr = devices.get(i).getAddress();
                            String name = devices.get(i).getName();
                            sampleDevices.add(new BluetoothDeviceItem(name,addr));
                        }catch(SecurityException e){e.printStackTrace();}

                    }
                    BluetoothPickerBottomSheet sheet = BluetoothPickerBottomSheet.newInstance(sampleDevices);
                    sheet.setOnDeviceSelectedListener((device, position) -> {
                        // Handle the selected device (e.g., toast or dismiss)
                        for (BluetoothDevice dev : _btSer.getPairedDevices()){
                            if(dev.getAddress().equals(device.getAddress())){
                                if(!_obd2.selectDevice(dev)){
                                    try {
                                        Log.d("MAIN", "Failed to select bt device " + dev.getName());
                                    }catch(SecurityException e){e.printStackTrace();}
                                }
                            }
                        }
                    });
                    sheet.show(getSupportFragmentManager(), "bluetooth_picker");
                }
                return false;
            }
        });

    }

    public ELM327 getOBD2(){
        return _obd2;
    }
    public chartLine<Float> getKWChart(){return _kwChart;}

}