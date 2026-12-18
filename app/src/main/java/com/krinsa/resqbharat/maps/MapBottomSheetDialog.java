package com.krinsa.resqbharat.maps;

import static org.maplibre.android.style.layers.PropertyFactory.circleColor;
import static org.maplibre.android.style.layers.PropertyFactory.circleRadius;
import static org.maplibre.android.style.layers.PropertyFactory.circleStrokeColor;
import static org.maplibre.android.style.layers.PropertyFactory.circleStrokeWidth;

import android.os.Bundle;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.bottomsheet.BottomSheetDialogFragment;
import com.krinsa.resqbharat.R;

import org.maplibre.android.MapLibre;
import org.maplibre.android.camera.CameraPosition;
import org.maplibre.android.geometry.LatLng;
import org.maplibre.android.maps.MapLibreMap;
import org.maplibre.android.maps.MapView;
import org.maplibre.android.maps.Style;
import org.maplibre.android.style.layers.CircleLayer;
import org.maplibre.android.style.sources.GeoJsonSource;
import org.maplibre.geojson.Feature;
import org.maplibre.geojson.FeatureCollection;
import org.maplibre.geojson.Point;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public class MapBottomSheetDialog extends BottomSheetDialogFragment {

    private static final String TAG = "OFFLINE_MAP";
    private static final String ARG_REGION_ID = "region_id";
    private static final String PEER_SOURCE = "mesh-peer-source";
    private static final String PEER_LAYER = "mesh-peer-layer";
    private static final String DEVICE_SOURCE = "device-source";
    private static final String DEVICE_LAYER = "device-markers";

    // Replace this in your assets/style.json with the exact placeholder you use
    private static final String MBTILES_PLACEHOLDER = "__MBTILES_PATH__";

    private MapView mapView;
    private MapLibreMap mapLibreMap;
    private TextView mapStatus;
    private GeoJsonSource peerSource;
    private String regionId;

    private final Map<String, LatLng> peerLocations = new ConcurrentHashMap<>();

    public static MapBottomSheetDialog newInstance(@NonNull String regionId) {
        MapBottomSheetDialog fragment = new MapBottomSheetDialog();
        Bundle bundle = new Bundle();
        bundle.putString(ARG_REGION_ID, regionId);
        fragment.setArguments(bundle);
        return fragment;
    }

    @Nullable
    @Override
    public View onCreateView(
            @NonNull LayoutInflater inflater,
            @Nullable ViewGroup container,
            @Nullable Bundle savedInstanceState) {

        MapLibre.getInstance(requireContext().getApplicationContext());

        View view = inflater.inflate(
                R.layout.fragment_map_bottom_sheet_dialog,
                container,
                false
        );

        mapView = view.findViewById(R.id.mapView);
        mapStatus = view.findViewById(R.id.mapStatus);

        Bundle args = getArguments();
        regionId = (args != null) ? args.getString(ARG_REGION_ID) : null;

        mapView.onCreate(savedInstanceState);
        mapView.getMapAsync(map -> {
            if (!isAdded() || getView() == null) return;
            mapLibreMap = map;
            initializeRegion();
        });

        return view;
    }

    private void initializeRegion() {
        if (regionId == null || regionId.trim().isEmpty()) {
            mapStatus.setText("Invalid region");
            Log.e(TAG, "regionId is null or empty");
            return;
        }

        OfflineMapManager manager = new OfflineMapManager(requireContext());
        File mbtilesFile = manager.getRegionMap(regionId);

        if (!manager.isRegionDownloaded(regionId) || mbtilesFile == null || !mbtilesFile.exists()) {
            mapStatus.setText("Map not downloaded");
            Log.e(TAG, "Missing map: " + mbtilesFile);
            return;
        }

        mapStatus.setText("Loading " + regionId);
        Log.d(TAG, "MBTiles: " + mbtilesFile.getAbsolutePath());

        loadStyle(mbtilesFile);
    }

    private void loadStyle(@NonNull File mbtilesFile) {
        try {
            String styleJson = readAssetText("style.json");

            styleJson = styleJson.replaceAll(
                    "\"text-font\"\\s*:\\s*\\[[^\\]]*\\]",
                    "\"text-font\": [\"Noto Sans Medium\"]"
            );
            styleJson = styleJson
                    .replace("Metropolis Regular", "Noto Sans Medium")
                    .replace("Metropolis Medium Italic", "Noto Sans Medium")
                    .replace("Metropolis Light", "Noto Sans Medium")
                    .replace("Noto Sans Regular", "Noto Sans Medium")
                    .replace("Noto Sans Italic", "Noto Sans Medium");

            if (styleJson.contains(MBTILES_PLACEHOLDER)) {
                String mbtilesUri = "mbtiles://" + mbtilesFile.getAbsolutePath();
                styleJson = styleJson.replace(MBTILES_PLACEHOLDER, mbtilesUri);
            }

            mapLibreMap.setStyle(
                    new Style.Builder().fromJson(styleJson),
                    style -> {
                        if (!isAdded() || getView() == null || mapLibreMap == null) return;

                        addPeerLayer(style);
                        addStaticMarkers(style);

                        mapLibreMap.setCameraPosition(
                                new CameraPosition.Builder()
                                        .target(new LatLng(18.46374, 73.86834))
                                        .zoom(14)
                                        .build()
                        );

                        mapStatus.setText(regionId);
                    }
            );

        } catch (Exception e) {
            Log.e(TAG, "Style loading error", e);
            if (mapStatus != null) {
                mapStatus.setText("Map loading failed");
            }
        }
    }

    private String readAssetText(@NonNull String fileName) throws IOException {
        try (InputStream input = requireContext().getAssets().open(fileName);
             ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[4096];
            int bytesRead;
            while ((bytesRead = input.read(buffer)) != -1) {
                output.write(buffer, 0, bytesRead);
            }
            return output.toString(StandardCharsets.UTF_8.name());
        }
    }

    private void addPeerLayer(@NonNull Style style) {
        try {
            peerSource = new GeoJsonSource(
                    PEER_SOURCE,
                    FeatureCollection.fromFeatures(new ArrayList<>())
            );
            style.addSource(peerSource);

            CircleLayer layer = new CircleLayer(PEER_LAYER, PEER_SOURCE);
            layer.setProperties(
                    circleRadius(8f),
                    circleColor("#00E676"),
                    circleStrokeColor("#FFFFFF"),
                    circleStrokeWidth(2f)
            );
            style.addLayer(layer);

            updatePeerMarkers();
        } catch (Exception e) {
            Log.e(TAG, "Peer layer error", e);
        }
    }

    public void setPeerLocations(@Nullable Map<String, LatLng> locations) {
        peerLocations.clear();
        if (locations != null) {
            peerLocations.putAll(locations);
        }

        if (mapView != null) {
            mapView.post(() -> {
                if (isAdded() && getView() != null) {
                    updatePeerMarkers();
                }
            });
        }
    }

    private void updatePeerMarkers() {
        if (peerSource == null) return;

        try {
            List<Feature> features = new ArrayList<>();
            for (Map.Entry<String, LatLng> entry : peerLocations.entrySet()) {
                LatLng pos = entry.getValue();
                if (pos == null) continue;

                Feature feature = Feature.fromGeometry(
                        Point.fromLngLat(pos.getLongitude(), pos.getLatitude())
                );
                feature.addStringProperty("deviceId", entry.getKey());
                features.add(feature);
            }

            peerSource.setGeoJson(FeatureCollection.fromFeatures(features));
        } catch (Exception e) {
            Log.e(TAG, "Marker update failed", e);
        }
    }

    private void addStaticMarkers(@NonNull Style style) {
        try {
            Feature[] features = new Feature[]{
                    // Pune
                    Feature.fromGeometry(Point.fromLngLat(73.8567, 18.5204)),
                    // Mumbai
                    Feature.fromGeometry(Point.fromLngLat(72.8777, 19.0760)),
                    // Nashik
                    Feature.fromGeometry(Point.fromLngLat(73.7898, 19.9975))
            };

            GeoJsonSource source = new GeoJsonSource(
                    DEVICE_SOURCE,
                    FeatureCollection.fromFeatures(features)
            );
            style.addSource(source);

            CircleLayer layer = new CircleLayer(DEVICE_LAYER, DEVICE_SOURCE);
            layer.setProperties(
                    circleRadius(8f),
                    circleColor("#00E676"),
                    circleStrokeWidth(2f),
                    circleStrokeColor("#FFFFFF")
            );
            style.addLayer(layer);
        } catch (Exception e) {
            Log.e(TAG, "Static marker error", e);
        }
    }

    @Override
    public void onStart() {
        super.onStart();
        if (getDialog() instanceof BottomSheetDialog) {
            BottomSheetDialog dialog = (BottomSheetDialog) getDialog();
            FrameLayout bottomSheet = dialog.findViewById(
                    com.google.android.material.R.id.design_bottom_sheet
            );
            if (bottomSheet != null) {
                BottomSheetBehavior<FrameLayout> behavior = BottomSheetBehavior.from(bottomSheet);
                behavior.setDraggable(false);
            }
        }
        if (mapView != null) mapView.onStart();
    }

    @Override
    public void onResume() {
        super.onResume();
        if (mapView != null) mapView.onResume();
    }

    @Override
    public void onPause() {
        if (mapView != null) mapView.onPause();
        super.onPause();
    }

    @Override
    public void onStop() {
        if (mapView != null) mapView.onStop();
        super.onStop();
    }

    @Override
    public void onLowMemory() {
        super.onLowMemory();
        if (mapView != null) mapView.onLowMemory();
    }

    @Override
    public void onDestroyView() {
        if (mapView != null) {
            mapView.onDestroy();
            mapView = null;
        }
        peerSource = null;
        mapLibreMap = null;
        mapStatus = null;
        super.onDestroyView();
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        if (mapView != null) {
            mapView.onSaveInstanceState(outState);
        }
    }
}