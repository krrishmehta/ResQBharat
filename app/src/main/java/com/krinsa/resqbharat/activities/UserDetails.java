package com.krinsa.resqbharat.activities;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.util.Log;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import com.krinsa.resqbharat.R;
import com.krinsa.resqbharat.storage.UserDataManager;

import java.util.UUID;

public class UserDetails extends AppCompatActivity {
    TextInputLayout userNameLayout;
    TextInputEditText userNameET;
    MaterialButton continueBtn;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_user_details);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });

        userNameLayout = findViewById(R.id.UserNameTextLayout);
        userNameET = findViewById(R.id.UserNameTextField);
        continueBtn = findViewById(R.id.continueBtn);

        continueBtn.setOnClickListener(v -> {
            storeUserData();
        });
    }

    private void storeUserData(){
        String user_name = userNameET.getText().toString();

        if(user_name.isEmpty()){
            userNameLayout.setErrorEnabled(true);
            userNameLayout.setError("User Details is manditory");
            return;
        } else if(user_name.length() > 30){
            userNameLayout.setErrorEnabled(true);
            userNameLayout.setError("User Details is manditory");
            return;
        } else {
            userNameLayout.setErrorEnabled(false);
        }

        String device_id = UUID.randomUUID().toString().substring(0,8);
        String user_id = UUID.randomUUID().toString().substring(0,8);
        boolean isStored = UserDataManager.setUserData(UserDetails.this, user_name, user_id, device_id);

        if(isStored && hasRequiredPermissions()){
            Intent intent = new Intent(UserDetails.this, MainActivity.class);
            intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
            startActivity(intent);
            finish();
        } else if (isStored && !hasRequiredPermissions()){
            Intent intent = new Intent(UserDetails.this, CheckPermission.class);
            intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
            startActivity(intent);
            finish();
        } else {
            Toast.makeText(this, "Something went wrong!", Toast.LENGTH_SHORT).show();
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
        } else if(Build.VERSION.SDK_INT >= 33){
            return ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED;
        } else {
            return ContextCompat.checkSelfPermission(
                    this, Manifest.permission.ACCESS_FINE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED;
        }
    }
}