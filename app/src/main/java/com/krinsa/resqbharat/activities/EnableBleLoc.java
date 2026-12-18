package com.krinsa.resqbharat.activities;

import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothManager;
import android.content.Context;
import android.content.Intent;
import android.location.LocationManager;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.View;
import android.widget.LinearLayout;

import androidx.activity.EdgeToEdge;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.google.android.material.button.MaterialButton;
import com.krinsa.resqbharat.R;

public class EnableBleLoc extends AppCompatActivity {
    private LinearLayout bluetoothEnableLayout, locationEnableLayout;
    private MaterialButton bluetoothEnableBtn, locationEnableBtn;

    private BluetoothAdapter bluetoothAdapter;
    private LocationManager locationManager;

    private ActivityResultLauncher<Intent> bluetoothLauncher;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_enable_ble_loc);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });

        BluetoothManager manager = getSystemService(BluetoothManager.class);
        bluetoothAdapter = (manager != null) ? manager.getAdapter() : null;

        locationManager = (LocationManager) getSystemService(Context.LOCATION_SERVICE);

        bluetoothEnableLayout = findViewById(R.id.bluetoothEnable);
        locationEnableLayout = findViewById(R.id.locationEnable);
        bluetoothEnableBtn = findViewById(R.id.bluetoothEnableBtn);
        locationEnableBtn = findViewById(R.id.locationEnableBtn);

        bluetoothLauncher = registerForActivityResult(
                new ActivityResultContracts.StartActivityForResult(),
                result -> {
                    refreshEnableUI();
                }
        );

        bluetoothEnableBtn.setOnClickListener(v -> requestBluetoothEnable());
        locationEnableBtn.setOnClickListener(v -> requestLocationService());
    }
    
    @Override
    protected void onResume(){
        super.onResume();
        refreshEnableUI();
    }

    private boolean isBluetoothEnable(){
        if(bluetoothAdapter == null) return false;
        return bluetoothAdapter.isEnabled();
    }

    private boolean isLocationEnable(){
        if(locationManager == null) return false;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            return locationManager.isLocationEnabled();
        } else {
            return locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER) || locationManager.isProviderEnabled(LocationManager.NETWORK_PROVIDER);
        }
    }

    private void refreshEnableUI() {
        boolean bluetoothEnable = isBluetoothEnable();
        boolean locationEnable = isLocationEnable();

        if(!bluetoothEnable){
            locationEnableLayout.setVisibility(View.GONE);
            bluetoothEnableLayout.setVisibility(View.VISIBLE);
        } else if(!locationEnable){
            bluetoothEnableLayout.setVisibility(View.GONE);
            locationEnableLayout.setVisibility(View.VISIBLE);
        } else {
            openMainActivity();
        }
    }

    private void requestBluetoothEnable(){
        Intent intent = new Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE);
        bluetoothLauncher.launch(intent);
        refreshEnableUI();
    }

    private void requestLocationService(){
        startActivity(new Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS));
        refreshEnableUI();
    }

    private void openMainActivity() {
        Intent intent = new Intent(EnableBleLoc.this, MainActivity.class);
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent);
        finish();
    }
}