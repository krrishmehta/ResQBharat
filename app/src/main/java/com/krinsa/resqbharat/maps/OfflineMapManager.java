package com.krinsa.resqbharat.maps;

import android.content.Context;
import java.io.File;

public class OfflineMapManager {
    private final File mapDirectory;
    public OfflineMapManager(Context context) {
        mapDirectory = new File(
                context.getFilesDir(),
                "offline_maps"
        );
        if (!mapDirectory.exists()) {
            mapDirectory.mkdirs();
        }
    }

    public File getRegionMap(String regionId) {
        return new File(
                mapDirectory,
                regionId + ".mbtiles"
        );
    }

    public boolean isRegionDownloaded(String regionId) {
        File file = getRegionMap(regionId);
        return file.exists() && file.length() > 0;
    }

    public File[] getDownloadedMaps() {
        File[] files = mapDirectory.listFiles(
                (dir, name) -> name.endsWith(".mbtiles")
        );
        return files != null ? files : new File[0];
    }
}
