package com.krinsa.resqbharat.storage;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.security.crypto.EncryptedSharedPreferences;
import androidx.security.crypto.MasterKey;

public class UserDataManager {
    private static final String FILE_NAME = "resqbharat_secure_storage";
    private static SharedPreferences getPrefs(Context context){
        try{
            MasterKey masterKey = new MasterKey.Builder(context).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build();
            return EncryptedSharedPreferences.create(context, FILE_NAME, masterKey, EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV, EncryptedSharedPreferences
                    .PrefValueEncryptionScheme.AES256_GCM);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    public static boolean setUserData(Context context, String name, String userId, String deviceId){
        try{
            getPrefs(context).edit().putString("name", name).apply();
            getPrefs(context).edit().putString("userId", userId).apply();
            getPrefs(context).edit().putString("deviceId", deviceId).apply();
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    public static String getUserName(Context context){
        try{
            return getPrefs(context).getString("name", "");
        } catch (Exception e) {
            return "";
        }
    }

    public static String getUserId(Context context){
        try{
            return getPrefs(context).getString("userId", "");
        } catch (Exception e) {
            return "";
        }
    }

    public static String getUserDeviceId(Context context){
        try{
            return getPrefs(context).getString("deviceId", "");
        } catch (Exception e) {
            return "";
        }
    }
}
