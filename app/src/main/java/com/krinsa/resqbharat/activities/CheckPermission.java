package com.krinsa.resqbharat.activities;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.util.Log;
import android.view.View;
import android.widget.LinearLayout;

import androidx.activity.EdgeToEdge;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.google.android.material.button.MaterialButton;
import com.krinsa.resqbharat.R;

public class CheckPermission extends AppCompatActivity {
    private LinearLayout bluetoothPermissionLayout, locationPermissionLayout, notificationPermissionLayout;
    private MaterialButton bluetoothPermissionBtn, locationPermissionBtn, notificationPermissionBtn;

    private final ActivityResultLauncher<String[]> permissionLauncher = registerForActivityResult(
            new ActivityResultContracts.RequestMultiplePermissions(),
            result -> refreshPermissionUI()
    );

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_check_permission);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });

        bluetoothPermissionLayout = findViewById(R.id.bluetoothPermission);
        locationPermissionLayout = findViewById(R.id.locationPermission);
        notificationPermissionLayout = findViewById(R.id.notificationPermission);
        bluetoothPermissionBtn = findViewById(R.id.bluetoothPermissionBtn);
        locationPermissionBtn = findViewById(R.id.locationPermissionBtn);
        notificationPermissionBtn = findViewById(R.id.notificationPermissionBtn);


        bluetoothPermissionBtn.setOnClickListener(v -> requestBluetoothPermission());
        locationPermissionBtn.setOnClickListener(v -> requestLocationPermissions());
        notificationPermissionBtn.setOnClickListener(v -> requestNotificationPermission());
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshPermissionUI();
    }

    private boolean hasLocationPermission() {
        return ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
                || ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED;
    }

    private boolean hasBluetoothPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            return ContextCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
                    && ContextCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_ADVERTISE) == PackageManager.PERMISSION_GRANTED
                    && ContextCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_SCAN) == PackageManager.PERMISSION_GRANTED;
        }
        return true;
    }

    private boolean hasNotificationPermission(){
        if(Build.VERSION.SDK_INT >= 33) {
            return ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED;
        }
        return true;
    }

    private void requestLocationPermissions() {
        if(hasLocationPermission()) return;
        Log.w("CheckPermission", "Location Permission called");
        permissionLauncher.launch(new String[]{
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION
        });
        refreshPermissionUI();
    }

    private void requestNotificationPermission() {
        if(hasNotificationPermission()) return;
        Log.w("CheckPermission", "Notification Permission called");
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            permissionLauncher.launch(new String[]{Manifest.permission.POST_NOTIFICATIONS});
        }
        requestBluetoothPermission();
    }

    private void requestBluetoothPermission(){
        if(hasBluetoothPermission()) return;
        Log.w("CheckPermission", "Bluetooth Permission called");
        if(Build.VERSION.SDK_INT >= Build.VERSION_CODES.S){
            permissionLauncher.launch(new String[]{
                    Manifest.permission.BLUETOOTH_CONNECT,
                    Manifest.permission.BLUETOOTH_ADVERTISE,
                    Manifest.permission.BLUETOOTH_SCAN
            });
            refreshPermissionUI();
        }
    }

    private void openServiceActivity() {
        Intent intent = new Intent(CheckPermission.this, EnableBleLoc.class);
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent);
        finish();
    }

    private void refreshPermissionUI() {
        boolean locationGranted = hasLocationPermission();
        boolean bluetoothGranted = hasBluetoothPermission();
        boolean notificationGranted = hasNotificationPermission();
        Log.w("CheckPermission", "Location Granted: " + locationGranted + " Bluetooth Granted: " + bluetoothGranted + " Notification Granted: " + notificationGranted);
        if (!locationGranted) {
            bluetoothPermissionLayout.setVisibility(View.GONE);
            notificationPermissionLayout.setVisibility(View.GONE);
            locationPermissionLayout.setVisibility(View.VISIBLE);
        } else if (!notificationGranted) {
            locationPermissionLayout.setVisibility(View.GONE);
            bluetoothPermissionLayout.setVisibility(View.GONE);
            notificationPermissionLayout.setVisibility(View.VISIBLE);
        } else if (!bluetoothGranted) {
            locationPermissionLayout.setVisibility(View.GONE);
            notificationPermissionLayout.setVisibility(View.GONE);
            bluetoothPermissionLayout.setVisibility(View.VISIBLE);
        } else {
            openServiceActivity();
        }
    }
}