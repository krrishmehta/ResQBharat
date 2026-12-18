package com.krinsa.resqbharat.activities;

import android.Manifest;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothManager;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.ServiceConnection;
import android.content.pm.PackageManager;
import android.location.LocationManager;
import android.os.Build;
import android.os.Bundle;
import android.os.IBinder;
import android.util.Log;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.krinsa.resqbharat.R;
import com.krinsa.resqbharat.adapters.MessageAdapter;
import com.krinsa.resqbharat.maps.MapBottomSheetDialog;
import com.krinsa.resqbharat.maps.MapDownloadBS;
import com.krinsa.resqbharat.maps.MapZoneIDs;
import com.krinsa.resqbharat.models.MeshRepository;
import com.krinsa.resqbharat.models.viewmodel.MessageViewModel;
import com.krinsa.resqbharat.services.MeshNetworkService;
import com.krinsa.resqbharat.storage.UserDataManager;

import java.io.File;

public class MainActivity extends AppCompatActivity {
    private static final String TAG = "resqbharat";
    private BluetoothAdapter bluetoothAdapter;
    private MeshNetworkService meshNetworkService;
    private MessageViewModel messageViewModel;
    private MessageAdapter messageAdapter;
    private ActivityResultLauncher<Intent> bluetoothLauncher;
    private String[] regionIds;

    private boolean serviceBound = false;

    TextView statusBarUserNameId, peerCount;
    RecyclerView messageRV;
    EditText messageField;
    ImageView attachBtn, sendBtn, mapOpenBtn;

    private final ServiceConnection serviceConnection = new ServiceConnection() {
        @Override
        public void onServiceConnected(ComponentName componentName, IBinder iBinder) {
            MeshNetworkService.LocalBinder binder = (MeshNetworkService.LocalBinder) iBinder;
            meshNetworkService = binder.getService();
            serviceBound = true;

            meshNetworkService.setMessageListener(message -> {
                runOnUiThread(() -> {
                    messageViewModel.addMessage(message.getMessage(), message.getUsername(), message.getSenderId(), message.getTtl(), message.isSentByMe());
                });
            });
        }

        @Override
        public void onServiceDisconnected(ComponentName componentName) {
            meshNetworkService = null;
            serviceBound = false;
        }
    };

    private final BroadcastReceiver closeAppReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if(MeshNetworkService.ACTION_STOP_MESH.equals(intent.getAction())){
                finishAndRemoveTask();
            }
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_main);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            Insets imeInsets = insets.getInsets(WindowInsetsCompat.Type.ime());
            int bottomPadding = Math.max(systemBars.bottom, imeInsets.bottom);
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, bottomPadding);
            return insets;
        });

        statusBarUserNameId = findViewById(R.id.statusBarUserNameId);
        peerCount = findViewById(R.id.connectedPeerCount);
        messageRV = findViewById(R.id.messageRV);
        messageField = findViewById(R.id.messageField);
        attachBtn = findViewById(R.id.attachFile);
        sendBtn = findViewById(R.id.sendMessage);
        mapOpenBtn = findViewById(R.id.mapOpenBtn);

        regionIds = new String[]{
                MapZoneIDs.central,
                MapZoneIDs.east,
                MapZoneIDs.north,
                MapZoneIDs.west,
                MapZoneIDs.south,
                MapZoneIDs.northeast
        };

        messageViewModel = new ViewModelProvider(this).get(MessageViewModel.class);
        messageAdapter = new MessageAdapter();

        LinearLayoutManager linearLayoutManager = new LinearLayoutManager(this);
        linearLayoutManager.setStackFromEnd(true);

        messageRV.setLayoutManager(linearLayoutManager);
        messageRV.setAdapter(messageAdapter);
        updateUi();

        BluetoothManager manager = getSystemService(BluetoothManager.class);
        bluetoothAdapter = manager.getAdapter();

        bluetoothLauncher = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(),
            result -> {
                checkBluetooth();
            }
        );

        sendBtn.setOnClickListener(v -> {
            sendMessage();
        });

        messageViewModel.getMessages().observe(this, list -> {
            messageAdapter.submitList(list, () -> {
                if(!list.isEmpty()){
                    messageRV.scrollToPosition(list.size() - 1);
                }
            });
        });

        MeshRepository.getPeerCount().observe(MainActivity.this, count -> {
            peerCount.setText(String.valueOf(count));
        });

        IntentFilter filter = new IntentFilter(MeshNetworkService.ACTION_STOP_MESH);
        ContextCompat.registerReceiver(
                MainActivity.this,
                closeAppReceiver,
                filter,
                ContextCompat.RECEIVER_NOT_EXPORTED
        );

        mapOpenBtn.setOnClickListener(v -> {
            boolean isAvail = false;
            String regionId = null;

            for(String id: regionIds){
                if(isMapAvailable(id)){
                    isAvail = true;
                    regionId = id;
                    break;
                }
            }

            if(!isAvail && regionId == null) {
                MapDownloadBS bottomSheet = new MapDownloadBS(MainActivity.this);
                bottomSheet.show(getSupportFragmentManager(), "MapBottomSheet");
            } else {
                //Render map with the given region id.
                MapBottomSheetDialog fragment = MapBottomSheetDialog.newInstance(regionId);
                fragment.show(getSupportFragmentManager(), "MAP_BOTTOM_SHEET");
            }
        });
    }

    private void updateUi(){
        String name = UserDataManager.getUserName(MainActivity.this);
        String userId = UserDataManager.getUserId(MainActivity.this);

        if(name == null || name.isEmpty()){
            startActivity(new Intent(MainActivity.this, UserDetails.class));
        }

        if(userId == null || userId.isEmpty()){
            Toast.makeText(MainActivity.this, "User Id not found", Toast.LENGTH_SHORT).show();
            return;
        }
        String statusBarName = name.split(" ")[0] + "/" + userId;
        statusBarUserNameId.setText(statusBarName);
    }

    private void checkBluetooth() {
        if(!hasRequiredPermissions()) {
            startActivity(new Intent(MainActivity.this, CheckPermission.class));
        }

        if(bluetoothAdapter == null){
            Toast.makeText(this, "BLE is not supported on this device", Toast.LENGTH_SHORT).show();
            return;
        }

        if(!bluetoothAdapter.isEnabled()){
            startActivity(new Intent(MainActivity.this, EnableBleLoc.class));
            finish();
        }
        checkLocationServices();
    }

    private void checkLocationServices() {
        // Devices with Android 12- require Location Service for this BLE use case.
        if(Build.VERSION.SDK_INT <= Build.VERSION_CODES.R){
            LocationManager locationManager = (LocationManager) getSystemService(LOCATION_SERVICE);
            boolean locationEnabled = locationManager.isLocationEnabled();

            if(!locationEnabled){
                Toast.makeText(this, "Please enable Location Services for BLE scanning", Toast.LENGTH_LONG).show();
                startActivity(new Intent(MainActivity.this, EnableBleLoc.class));
                finish();
                return;
            }
        }

        startResQBharat();
    }

    private void startResQBharat() {
        Log.d(TAG, "All prerequisites satisfied!");
        Intent intent = new Intent(MainActivity.this, MeshNetworkService.class);
        bindService(intent, serviceConnection, Context.BIND_AUTO_CREATE);
        if(Build.VERSION.SDK_INT >= Build.VERSION_CODES.O){
            startForegroundService(intent);
        } else {
            startService(intent);
        }
    }

    private boolean hasRequiredPermissions() {
        if(Build.VERSION.SDK_INT >= Build.VERSION_CODES.S){
            return ContextCompat.checkSelfPermission(
                    this, Manifest.permission.BLUETOOTH_SCAN
            ) == PackageManager.PERMISSION_GRANTED
                    &&
            ContextCompat.checkSelfPermission(
                    this, Manifest.permission.BLUETOOTH_CONNECT
            ) == PackageManager.PERMISSION_GRANTED
                    &&
            ContextCompat.checkSelfPermission(
                    this, Manifest.permission.BLUETOOTH_ADVERTISE
            ) == PackageManager.PERMISSION_GRANTED;
        } else {
            return ContextCompat.checkSelfPermission(
                    this, Manifest.permission.ACCESS_FINE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED;
        }
    }

    private void sendMessage(){
        String message = messageField.getText().toString().trim();

        if(message.isEmpty()){
            return;
        }

        if(!serviceBound || meshNetworkService == null){
            Log.e("CHAT", "Mesh Service not connected");
            return;
        }

        messageViewModel.addMessage(message, null, null, 10, true);
        meshNetworkService.sendMessageToPeers(message);
        messageField.setText("");
    }

    private boolean isMapAvailable(String regionId){
        File mapFile = new File(getFilesDir(), "offline_maps/" + regionId + ".mbtiles");
        return mapFile.exists() && mapFile.length() > 0;
    }

    private void stopResQBharat(){
        stopService(new Intent(MainActivity.this, MeshNetworkService.class));
    }

    @Override
    protected void onStart(){
        super.onStart();
        Intent intent = new Intent(MainActivity.this, MeshNetworkService.class);
        bindService(
                intent,
                serviceConnection,
                Context.BIND_AUTO_CREATE
        );
    }

    @Override
    protected void onResume(){
        super.onResume();
        // Recheck when user returns from Bluetooth/location settings.
        if(bluetoothAdapter != null && hasRequiredPermissions()){
            checkBluetooth();
        }
    }

    @Override
    protected void onStop(){
        super.onStop();
        if(serviceBound){
            unbindService(serviceConnection);
            serviceBound = false;
        }
    }

    @Override
    protected void onDestroy(){
        super.onDestroy();
        unregisterReceiver(closeAppReceiver);
    }
}