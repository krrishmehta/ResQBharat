package com.krinsa.resqbharat.maps;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;

import androidx.core.content.ContextCompat;

import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import com.google.android.material.bottomsheet.BottomSheetDialogFragment;
import com.krinsa.resqbharat.R;
import com.krinsa.resqbharat.services.FileDownloadService;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

public class MapDownloadBS extends BottomSheetDialogFragment {
    private int selectedRegion = -1;
    private LinearLayout[] regionCards;
    private TextView[] regionSelections;
    private Button mapDownloadBtn;
    private Context context;

    public MapDownloadBS(Context context) {
        this.context = context;
    }

    @Override
    public View onCreateView(LayoutInflater inflater, ViewGroup container,
                             Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_map_download_b_s, container, false);
        regionCards = new LinearLayout[]{
                view.findViewById(R.id.northCard),
                view.findViewById(R.id.southCard),
                view.findViewById(R.id.eastCard),
                view.findViewById(R.id.westCard),
                view.findViewById(R.id.centralCard),
                view.findViewById(R.id.northEastCard)
        };

        regionSelections = new TextView[]{
                view.findViewById(R.id.northSelection),
                view.findViewById(R.id.southSelection),
                view.findViewById(R.id.eastSelection),
                view.findViewById(R.id.westSelection),
                view.findViewById(R.id.centralSelection),
                view.findViewById(R.id.northEastSelection)
        };

        mapDownloadBtn = view.findViewById(R.id.mapDownloadButton);
        setClickListener();

        mapDownloadBtn.setOnClickListener(v -> {
            if(selectedRegion == -1){
                Toast.makeText(context.getApplicationContext(), "Select a region first", Toast.LENGTH_SHORT).show();
                return;
            }

            String url;
            switch (selectedRegion){
                case 0:
                    url = "https://drive.usercontent.google.com/download?id=" + MapZoneIDs.north + "&export=download&confirm=t";
                    launchDownloadService(url, MapZoneIDs.north+".mbtiles");
                    break;
                case 1:
                    url = "https://drive.usercontent.google.com/download?id=" + MapZoneIDs.south + "&export=download&confirm=t";
                    launchDownloadService(url, MapZoneIDs.south+".mbtiles");
                    break;
                case 2:
                    url = "https://drive.usercontent.google.com/download?id=" + MapZoneIDs.east + "&export=download&confirm=t";
                    launchDownloadService(url, MapZoneIDs.east+".mbtiles");
                    break;
                case 3:
                    url = "https://drive.usercontent.google.com/download?id=" + MapZoneIDs.west + "&export=download&confirm=t";
                    launchDownloadService(url, MapZoneIDs.west+".mbtiles");
                    break;
                case 4:
                    url = "https://drive.usercontent.google.com/download?id=" + MapZoneIDs.central + "&export=download&confirm=t";
                    launchDownloadService(url, MapZoneIDs.central+".mbtiles");
                    break;
                case 5:
                    url = "https://drive.usercontent.google.com/download?id=" + MapZoneIDs.northeast + "&export=download&confirm=t";
                    launchDownloadService(url, MapZoneIDs.northeast+".mbtiles");
                    break;
            }
        });
        return view;
    }

    private void selectRegion(int position){
        selectedRegion = position;
        for(int i=0; i<regionCards.length; i++){
            boolean selected = (i == position);
            regionCards[i].setSelected(selected);

            regionSelections[i].setText(
                    selected ? "●" : "○"
            );

            regionSelections[i].setTextColor(
                    selected ? 0xFF19F581 : 0xFF89978D
            );
        }
    }

    private void setClickListener(){
        for(int i=0; i<regionCards.length; i++){
            final int position = i;
            regionCards[i].setOnClickListener(v -> {
                selectRegion(position);
            });
        }
    }

    private void launchDownloadService(String url, String fileName) {
        Context context = requireContext();

        Intent serviceIntent = new Intent(context, FileDownloadService.class);
        serviceIntent.setAction(FileDownloadService.ACTION_START);
        serviceIntent.putExtra(FileDownloadService.EXTRA_URL, url);
        serviceIntent.putExtra(FileDownloadService.EXTRA_FILE_NAME, fileName);

        // Handles API 26+ startForegroundService() vs older startService() automatically
        ContextCompat.startForegroundService(context, serviceIntent);
        Toast.makeText(context, "Download started...", Toast.LENGTH_SHORT).show();
        dismiss();
    }
}