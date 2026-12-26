package com.example.lakbay;

import android.content.Context;

import org.json.JSONException;
import org.json.JSONObject;
import org.maplibre.android.offline.OfflineGeometryRegionDefinition;
import org.maplibre.android.offline.OfflineManager;
import org.maplibre.android.offline.OfflineRegion;
import org.maplibre.android.offline.OfflineRegionError;
import org.maplibre.android.offline.OfflineRegionStatus;
import org.maplibre.geojson.Geometry;
import org.maplibre.geojson.MultiPolygon;
import org.maplibre.geojson.Polygon;
import org.maplibre.geojson.gson.GeometryGeoJson;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

public final class LakbayOfflineMapManager {

    public static final String STYLE_URL =
            "https://tiles.openfreemap.org/styles/liberty";

    public static final String PROVIDER_NAME = "OpenFreeMap";

    public static final long MAX_ESTIMATED_TILES = 2500L;

    public static final long SAFETY_TILE_LIMIT = 2700L;

    public static final long SAFETY_SIZE_LIMIT =
            40L * 1024L * 1024L;

    public static final int DEFAULT_MIN_ZOOM = 6;

    public static final int DEFAULT_MAX_ZOOM = 13;

    public static final float DEFAULT_PIXEL_RATIO = 1.0f;

    private static final int MAX_ZOOM_ALLOWED = 22;

    private final Context appContext;

    private final Map<Long, OfflineRegion> regionCache =
            new ConcurrentHashMap<>();

    private final Map<Long, OfflineRegion.OfflineRegionObserver> observerCache =
            new ConcurrentHashMap<>();

    private final Map<Long, DownloadListener> listenerCache =
            new ConcurrentHashMap<>();

    private OfflineManager offlineManager;

    private boolean ready = false;

    public LakbayOfflineMapManager(
            Context context,
            InitializationCallback callback
    ) {

        appContext = context.getApplicationContext();

        LakbayMapInitializer.initialize(
                appContext,
                new LakbayMapInitializer.InitializationCallback() {

                    @Override
                    public void onReady(String storagePath) {

                        try {

                            offlineManager = OfflineManager.getInstance(
                                    appContext
                            );

                            ready = true;

                            if (callback != null) {
                                callback.onReady(storagePath);
                            }

                        } catch (Exception exception) {

                            ready = false;

                            if (callback != null) {
                                callback.onError(
                                        getErrorMessage(
                                                exception,
                                                "Unable to initialize OfflineManager."
                                        )
                                );
                            }
                        }
                    }

                    @Override
                    public void onError(String message) {

                        ready = false;

                        if (callback != null) {
                            callback.onError(message);
                        }
                    }
                }
        );
    }

    public interface InitializationCallback {
        void onReady(String storagePath);
        void onError(String message);
    }

    public interface DownloadListener {

        void onRegionCreated(
                long regionId,
                long estimatedTiles
        );

        void onProgress(DownloadProgress progress);

        void onCompleted(DownloadProgress progress);

        void onSafetyLimitReached(
                long regionId,
                String reason,
                DownloadProgress progress
        );

        void onProviderTileLimitExceeded(
                long regionId,
                long providerLimit
        );

        void onError(
                long regionId,
                String message
        );
    }

    public interface OperationCallback {
        void onSuccess();
        void onError(String message);
    }

    public interface RegionListCallback {
        void onRegions(List<RegionInfo> regions);
        void onError(String message);
    }

    public interface RegionStatusCallback {
        void onStatus(DownloadProgress progress);
        void onError(String message);
    }

    public static final class Bounds {

        public final double west;
        public final double south;
        public final double east;
        public final double north;

        public Bounds(
                double west,
                double south,
                double east,
                double north
        ) {
            this.west = west;
            this.south = south;
            this.east = east;
            this.north = north;
        }

        public boolean isValid() {

            return Double.isFinite(west)
                    && Double.isFinite(south)
                    && Double.isFinite(east)
                    && Double.isFinite(north)
                    && west >= -180.0
                    && east <= 180.0
                    && south >= -85.05112878
                    && north <= 85.05112878
                    && west < east
                    && south < north;
        }
    }

    public static final class DownloadProgress {

        public final long regionId;

        public final long completedTiles;

        public final long completedResources;

        public final long requiredResources;

        public final long downloadedBytes;

        public final boolean requiredCountPrecise;

        public final boolean complete;

        public final int progressPercent;

        public final int downloadState;

        public DownloadProgress(
                long regionId,
                long completedTiles,
                long completedResources,
                long requiredResources,
                long downloadedBytes,
                boolean requiredCountPrecise,
                boolean complete,
                int downloadState
        ) {

            this.regionId = regionId;
            this.completedTiles = completedTiles;
            this.completedResources = completedResources;
            this.requiredResources = requiredResources;
            this.downloadedBytes = downloadedBytes;
            this.requiredCountPrecise = requiredCountPrecise;
            this.complete = complete;
            this.downloadState = downloadState;

            if (complete) {

                progressPercent = 100;

            } else if (requiredCountPrecise
                    && requiredResources > 0) {

                progressPercent = (int) Math.min(
                        100,
                        completedResources * 100L / requiredResources
                );

            } else {

                progressPercent = -1;
            }
        }

        public String getFormattedSize() {

            if (downloadedBytes < 1024L) {
                return downloadedBytes + " B";
            }

            if (downloadedBytes < 1024L * 1024L) {
                return String.format(
                        java.util.Locale.US,
                        "%.2f KB",
                        downloadedBytes / 1024.0
                );
            }

            return String.format(
                    java.util.Locale.US,
                    "%.2f MB",
                    downloadedBytes / (1024.0 * 1024.0)
            );
        }
    }

    public static final class RegionInfo {

        public final long id;

        public final String name;

        public final String provider;

        public final String styleUrl;

        public final long createdAt;

        public final long estimatedTiles;

        public final double minZoom;

        public final double maxZoom;

        public final DownloadProgress progress;

        public RegionInfo(
                long id,
                String name,
                String provider,
                String styleUrl,
                long createdAt,
                long estimatedTiles,
                double minZoom,
                double maxZoom,
                DownloadProgress progress
        ) {

            this.id = id;
            this.name = name;
            this.provider = provider;
            this.styleUrl = styleUrl;
            this.createdAt = createdAt;
            this.estimatedTiles = estimatedTiles;
            this.minZoom = minZoom;
            this.maxZoom = maxZoom;
            this.progress = progress;
        }

        public boolean isComplete() {
            return progress != null && progress.complete;
        }

        public boolean isDownloading() {
            return progress != null
                    && progress.downloadState == OfflineRegion.STATE_ACTIVE;
        }
    }

    public boolean isReady() {
        return ready && offlineManager != null;
    }

    public String getStyleUrl() {
        return STYLE_URL;
    }

    public String getProviderName() {
        return PROVIDER_NAME;
    }

    public void downloadRegion(
            String regionName,
            String geometryJson,
            Bounds bounds,
            int minZoom,
            int maxZoom,
            DownloadListener listener
    ) {

        downloadRegion(
                regionName,
                geometryJson,
                bounds,
                minZoom,
                maxZoom,
                DEFAULT_PIXEL_RATIO,
                listener
        );
    }

    public void downloadRegion(
            String regionName,
            String geometryJson,
            Bounds bounds,
            int minZoom,
            int maxZoom,
            float pixelRatio,
            DownloadListener listener
    ) {

        if (!checkReady(listener)) {
            return;
        }

        try {

            validateDownloadArguments(
                    regionName,
                    geometryJson,
                    bounds,
                    minZoom,
                    maxZoom,
                    pixelRatio
            );

            long estimatedTiles = estimateTileCount(
                    bounds,
                    minZoom,
                    maxZoom
            );

            if (estimatedTiles > MAX_ESTIMATED_TILES) {

                if (listener != null) {
                    listener.onError(
                            -1,
                            "Too large ang napiling area para sa isang "
                                    + "download. Estimated tiles: "
                                    + estimatedTiles
                                    + ". Pumili ng mas maliit na area "
                                    + "o bawasan ang maximum zoom."
                    );
                }

                return;
            }

            Geometry geometry = parseGeometry(geometryJson);

            JSONObject metadata = createMetadata(
                    regionName,
                    minZoom,
                    maxZoom,
                    pixelRatio,
                    estimatedTiles,
                    bounds
            );

            OfflineGeometryRegionDefinition definition =
                    new OfflineGeometryRegionDefinition(
                            STYLE_URL,
                            geometry,
                            (double) minZoom,
                            (double) maxZoom,
                            pixelRatio,
                            false
                    );

            offlineManager.createOfflineRegion(
                    definition,
                    metadata.toString().getBytes(
                            StandardCharsets.UTF_8
                    ),
                    new OfflineManager.CreateOfflineRegionCallback() {

                        @Override
                        public void onCreate(OfflineRegion region) {

                            long regionId = region.getId();

                            regionCache.put(regionId, region);

                            attachObserver(region, listener);

                            if (listener != null) {
                                listener.onRegionCreated(
                                        regionId,
                                        estimatedTiles
                                );
                            }

                            region.setDownloadState(
                                    OfflineRegion.STATE_ACTIVE
                            );
                        }

                        @Override
                        public void onError(String error) {

                            notifyDownloadError(
                                    listener,
                                    -1,
                                    error
                            );
                        }
                    }
            );

        } catch (Exception exception) {

            notifyDownloadError(
                    listener,
                    -1,
                    getErrorMessage(
                            exception,
                            "Unable to start offline map download."
                    )
            );
        }
    }

    private void attachObserver(
            OfflineRegion region,
            DownloadListener listener
    ) {

        long regionId = region.getId();

        AtomicBoolean safetyStopTriggered =
                new AtomicBoolean(false);

        AtomicBoolean completionNotified =
                new AtomicBoolean(false);

        OfflineRegion.OfflineRegionObserver observer =
                new OfflineRegion.OfflineRegionObserver() {

                    @Override
                    public void onStatusChanged(
                            OfflineRegionStatus status
                    ) {

                        if (status == null) {
                            return;
                        }

                        DownloadProgress progress =
                                createProgress(regionId, status);

                        boolean tileLimitReached =
                                status.getCompletedTileCount()
                                        >= SAFETY_TILE_LIMIT;

                        boolean sizeLimitReached =
                                status.getCompletedResourceSize()
                                        >= SAFETY_SIZE_LIMIT;

                        if ((tileLimitReached || sizeLimitReached)
                                && safetyStopTriggered.compareAndSet(
                                false,
                                true
                        )) {

                            region.setDownloadState(
                                    OfflineRegion.STATE_INACTIVE
                            );

                            if (listener != null) {

                                String reason;

                                if (tileLimitReached
                                        && sizeLimitReached) {

                                    reason = "The safety tile and storage "
                                            + "thresholds have been reached.";

                                } else if (tileLimitReached) {

                                    reason = "The tile safety threshold "
                                            + "has been reached.";

                                } else {

                                    reason = "The storage safety threshold "
                                            + "has been reached.";
                                }

                                listener.onSafetyLimitReached(
                                        regionId,
                                        reason,
                                        progress
                                );
                            }

                            return;
                        }

                        if (listener != null) {
                            listener.onProgress(progress);
                        }

                        if (status.isComplete()
                                && completionNotified.compareAndSet(
                                false,
                                true
                        )) {

                            if (listener != null) {
                                listener.onCompleted(progress);
                            }
                        }
                    }

                    @Override
                    public void onError(OfflineRegionError error) {

                        String message = error == null
                                ? "An offline map download error occurred."
                                : error.getMessage();

                        notifyDownloadError(
                                listener,
                                regionId,
                                message
                        );
                    }

                    @Override
                    public void mapboxTileCountLimitExceeded(
                            long limit
                    ) {

                        region.setDownloadState(
                                OfflineRegion.STATE_INACTIVE
                        );

                        if (listener != null) {
                            listener.onProviderTileLimitExceeded(
                                    regionId,
                                    limit
                            );
                        }
                    }
                };

        region.setDeliverInactiveMessages(true);
        region.setObserver(observer);

        observerCache.put(regionId, observer);

        if (listener != null) {
            listenerCache.put(regionId, listener);
        }
    }

    public void pauseRegion(
            long regionId,
            OperationCallback callback
    ) {

        getRegion(
                regionId,
                new OfflineManager.GetOfflineRegionCallback() {

                    @Override
                    public void onRegion(OfflineRegion region) {

                        try {

                            region.setDownloadState(
                                    OfflineRegion.STATE_INACTIVE
                            );

                            if (callback != null) {
                                callback.onSuccess();
                            }

                        } catch (Exception exception) {

                            notifyOperationError(
                                    callback,
                                    getErrorMessage(
                                            exception,
                                            "Unable to pause offline map."
                                    )
                            );
                        }
                    }

                    @Override
                    public void onRegionNotFound() {

                        notifyOperationError(
                                callback,
                                "Offline map region not found."
                        );
                    }

                    @Override
                    public void onError(String error) {

                        notifyOperationError(callback, error);
                    }
                }
        );
    }

    public void resumeRegion(
            long regionId,
            DownloadListener listener,
            OperationCallback callback
    ) {

        getRegion(
                regionId,
                new OfflineManager.GetOfflineRegionCallback() {

                    @Override
                    public void onRegion(OfflineRegion region) {

                        try {

                            regionCache.put(regionId, region);

                            attachObserver(region, listener);

                            region.setDownloadState(
                                    OfflineRegion.STATE_ACTIVE
                            );

                            if (callback != null) {
                                callback.onSuccess();
                            }

                        } catch (Exception exception) {

                            notifyOperationError(
                                    callback,
                                    getErrorMessage(
                                            exception,
                                            "Unable to resume offline map."
                                    )
                            );
                        }
                    }

                    @Override
                    public void onRegionNotFound() {

                        notifyOperationError(
                                callback,
                                "Offline map region not found."
                        );
                    }

                    @Override
                    public void onError(String error) {

                        notifyOperationError(callback, error);
                    }
                }
        );
    }

    public void deleteRegion(
            long regionId,
            OperationCallback callback
    ) {

        getRegion(
                regionId,
                new OfflineManager.GetOfflineRegionCallback() {

                    @Override
                    public void onRegion(OfflineRegion region) {

                        region.setDownloadState(
                                OfflineRegion.STATE_INACTIVE
                        );

                        region.delete(
                                new OfflineRegion.OfflineRegionDeleteCallback() {

                                    @Override
                                    public void onDelete() {

                                        regionCache.remove(regionId);
                                        observerCache.remove(regionId);
                                        listenerCache.remove(regionId);

                                        if (callback != null) {
                                            callback.onSuccess();
                                        }
                                    }

                                    @Override
                                    public void onError(String error) {

                                        notifyOperationError(
                                                callback,
                                                error
                                        );
                                    }
                                }
                        );
                    }

                    @Override
                    public void onRegionNotFound() {

                        notifyOperationError(
                                callback,
                                "Offline map region not found."
                        );
                    }

                    @Override
                    public void onError(String error) {

                        notifyOperationError(callback, error);
                    }
                }
        );
    }

    public void listRegions(RegionListCallback callback) {

        if (!checkReady(callback)) {
            return;
        }

        offlineManager.listOfflineRegions(
                new OfflineManager.ListOfflineRegionsCallback() {

                    @Override
                    public void onList(OfflineRegion[] regions) {

                        if (regions == null || regions.length == 0) {

                            if (callback != null) {
                                callback.onRegions(
                                        Collections.emptyList()
                                );
                            }

                            return;
                        }

                        List<RegionInfo> results =
                                Collections.synchronizedList(
                                        new ArrayList<>()
                                );

                        AtomicInteger pending =
                                new AtomicInteger(regions.length);

                        for (OfflineRegion region : regions) {

                            if (region == null) {
                                if (pending.decrementAndGet() == 0) {
                                    finishRegionList(results, callback);
                                }
                                continue;
                            }

                            regionCache.put(region.getId(), region);

                            region.getStatus(
                                    new OfflineRegion.OfflineRegionStatusCallback() {

                                        @Override
                                        public void onStatus(
                                                OfflineRegionStatus status
                                        ) {

                                            if (status != null) {

                                                RegionInfo info =
                                                        createRegionInfo(
                                                                region,
                                                                status
                                                        );

                                                results.add(info);

                                            } else {

                                                results.add(
                                                        createRegionInfo(
                                                                region,
                                                                null
                                                        )
                                                );
                                            }

                                            if (pending.decrementAndGet() == 0) {
                                                finishRegionList(
                                                        results,
                                                        callback
                                                );
                                            }
                                        }

                                        @Override
                                        public void onError(String error) {

                                            results.add(
                                                    createRegionInfo(
                                                            region,
                                                            null
                                                    )
                                            );

                                            if (pending.decrementAndGet() == 0) {
                                                finishRegionList(
                                                        results,
                                                        callback
                                                );
                                            }
                                        }
                                    }
                            );
                        }
                    }

                    @Override
                    public void onError(String error) {

                        if (callback != null) {
                            callback.onError(error);
                        }
                    }
                }
        );
    }

    public void getRegionStatus(
            long regionId,
            RegionStatusCallback callback
    ) {

        if (!checkReady(callback)) {
            return;
        }

        getRegion(
                regionId,
                new OfflineManager.GetOfflineRegionCallback() {

                    @Override
                    public void onRegion(OfflineRegion region) {

                        region.getStatus(
                                new OfflineRegion.OfflineRegionStatusCallback() {

                                    @Override
                                    public void onStatus(
                                            OfflineRegionStatus status
                                    ) {

                                        if (status == null) {

                                            if (callback != null) {
                                                callback.onError(
                                                        "Unable to read offline map status."
                                                );
                                            }

                                            return;
                                        }

                                        if (callback != null) {
                                            callback.onStatus(
                                                    createProgress(
                                                            regionId,
                                                            status
                                                    )
                                            );
                                        }
                                    }

                                    @Override
                                    public void onError(String error) {

                                        if (callback != null) {
                                            callback.onError(error);
                                        }
                                    }
                                }
                        );
                    }

                    @Override
                    public void onRegionNotFound() {

                        if (callback != null) {
                            callback.onError(
                                    "Offline map region not found."
                            );
                        }
                    }

                    @Override
                    public void onError(String error) {

                        if (callback != null) {
                            callback.onError(error);
                        }
                    }
                }
        );
    }

    private void getRegion(
            long regionId,
            OfflineManager.GetOfflineRegionCallback callback
    ) {

        if (!ready || offlineManager == null) {

            callback.onError(
                    "Offline Map Manager is not initialized yet."
            );

            return;
        }

        OfflineRegion cached = regionCache.get(regionId);

        if (cached != null) {

            callback.onRegion(cached);
            return;
        }

        offlineManager.getOfflineRegion(
                regionId,
                new OfflineManager.GetOfflineRegionCallback() {

                    @Override
                    public void onRegion(OfflineRegion region) {

                        regionCache.put(regionId, region);
                        callback.onRegion(region);
                    }

                    @Override
                    public void onRegionNotFound() {

                        callback.onRegionNotFound();
                    }

                    @Override
                    public void onError(String error) {

                        callback.onError(error);
                    }
                }
        );
    }

    private RegionInfo createRegionInfo(
            OfflineRegion region,
            OfflineRegionStatus status
    ) {

        JSONObject metadata = readMetadata(region);

        DownloadProgress progress = status == null
                ? null
                : createProgress(region.getId(), status);

        return new RegionInfo(
                region.getId(),
                metadata.optString("name", "Offline Map"),
                metadata.optString("provider", PROVIDER_NAME),
                metadata.optString("styleUrl", STYLE_URL),
                metadata.optLong("createdAt", 0L),
                metadata.optLong("estimatedTiles", 0L),
                metadata.optDouble("minZoom", 0.0),
                metadata.optDouble("maxZoom", 0.0),
                progress
        );
    }

    private DownloadProgress createProgress(
            long regionId,
            OfflineRegionStatus status
    ) {

        return new DownloadProgress(
                regionId,
                status.getCompletedTileCount(),
                status.getCompletedResourceCount(),
                status.getRequiredResourceCount(),
                status.getCompletedResourceSize(),
                status.isRequiredResourceCountPrecise(),
                status.isComplete(),
                status.getDownloadState()
        );
    }

    private JSONObject createMetadata(
            String regionName,
            int minZoom,
            int maxZoom,
            float pixelRatio,
            long estimatedTiles,
            Bounds bounds
    ) throws JSONException {

        JSONObject metadata = new JSONObject();

        metadata.put("name", regionName.trim());
        metadata.put("provider", PROVIDER_NAME);
        metadata.put("styleUrl", STYLE_URL);
        metadata.put("createdAt", System.currentTimeMillis());
        metadata.put("estimatedTiles", estimatedTiles);
        metadata.put("minZoom", minZoom);
        metadata.put("maxZoom", maxZoom);
        metadata.put("pixelRatio", pixelRatio);

        metadata.put("west", bounds.west);
        metadata.put("south", bounds.south);
        metadata.put("east", bounds.east);
        metadata.put("north", bounds.north);

        metadata.put("metadataVersion", 1);

        return metadata;
    }

    private JSONObject readMetadata(OfflineRegion region) {

        try {

            byte[] bytes = region.getMetadata();

            if (bytes == null || bytes.length == 0) {
                return new JSONObject();
            }

            return new JSONObject(
                    new String(
                            bytes,
                            StandardCharsets.UTF_8
                    )
            );

        } catch (Exception exception) {

            return new JSONObject();
        }
    }

    private Geometry parseGeometry(String geometryJson)
            throws JSONException {

        JSONObject root = new JSONObject(geometryJson);

        String type = root.optString("type", "");

        String geometryString;

        if ("Feature".equals(type)) {

            JSONObject geometryObject =
                    root.optJSONObject("geometry");

            if (geometryObject == null) {
                throw new IllegalArgumentException(
                        "The GeoJSON Feature has no geometry."
                );
            }

            geometryString = geometryObject.toString();

        } else if ("FeatureCollection".equals(type)) {

            throw new IllegalArgumentException(
                    "Pass one Polygon or MultiPolygon geometry at a time, "
                            + "not a FeatureCollection."
            );

        } else {

            geometryString = root.toString();
        }

        Geometry geometry =
                GeometryGeoJson.fromJson(geometryString);

        if (!(geometry instanceof Polygon)
                && !(geometry instanceof MultiPolygon)) {

            throw new IllegalArgumentException(
                    "The selected map area must be a Polygon or MultiPolygon."
            );
        }

        return geometry;
    }

    private void validateDownloadArguments(
            String regionName,
            String geometryJson,
            Bounds bounds,
            int minZoom,
            int maxZoom,
            float pixelRatio
    ) {

        if (regionName == null || regionName.trim().isEmpty()) {
            throw new IllegalArgumentException(
                    "Map region name is required."
            );
        }

        if (regionName.trim().length() > 100) {
            throw new IllegalArgumentException(
                    "Map region name is too long."
            );
        }

        if (geometryJson == null || geometryJson.trim().isEmpty()) {
            throw new IllegalArgumentException(
                    "Map geometry is required."
            );
        }

        if (bounds == null || !bounds.isValid()) {
            throw new IllegalArgumentException(
                    "Invalid map area boundaries."
            );
        }

        if (minZoom < 0
                || maxZoom < minZoom
                || maxZoom > MAX_ZOOM_ALLOWED) {

            throw new IllegalArgumentException(
                    "Invalid map zoom range."
            );
        }

        if (!Float.isFinite(pixelRatio)
                || pixelRatio <= 0.0f
                || pixelRatio > 2.0f) {

            throw new IllegalArgumentException(
                    "Pixel ratio must be greater than 0 and at most 2."
            );
        }
    }

    public static long estimateTileCount(
            Bounds bounds,
            int minZoom,
            int maxZoom
    ) {

        if (bounds == null || !bounds.isValid()) {
            throw new IllegalArgumentException(
                    "Invalid map boundaries."
            );
        }

        if (minZoom < 0
                || maxZoom < minZoom
                || maxZoom > MAX_ZOOM_ALLOWED) {

            throw new IllegalArgumentException(
                    "Invalid map zoom range."
            );
        }

        long totalTiles = 0L;

        for (int zoom = minZoom; zoom <= maxZoom; zoom++) {

            long westX = longitudeToTileX(
                    bounds.west,
                    zoom
            );

            long eastX = longitudeToTileX(
                    bounds.east,
                    zoom
            );

            long northY = latitudeToTileY(
                    bounds.north,
                    zoom
            );

            long southY = latitudeToTileY(
                    bounds.south,
                    zoom
            );

            long columns = Math.abs(eastX - westX) + 1L;
            long rows = Math.abs(southY - northY) + 1L;

            if (columns > Long.MAX_VALUE / rows) {
                throw new IllegalArgumentException(
                        "Estimated tile count is too large."
                );
            }

            long tilesAtZoom = columns * rows;

            if (Long.MAX_VALUE - totalTiles < tilesAtZoom) {
                throw new IllegalArgumentException(
                        "Estimated tile count exceeds supported range."
                );
            }

            totalTiles += tilesAtZoom;
        }

        return totalTiles;
    }

    private static long longitudeToTileX(
            double longitude,
            int zoom
    ) {

        long tileCount = 1L << zoom;

        double clampedLongitude = Math.max(
                -180.0,
                Math.min(180.0, longitude)
        );

        long tileX = (long) Math.floor(
                ((clampedLongitude + 180.0) / 360.0)
                        * tileCount
        );

        return Math.max(
                0L,
                Math.min(tileCount - 1L, tileX)
        );
    }

    private static long latitudeToTileY(
            double latitude,
            int zoom
    ) {

        long tileCount = 1L << zoom;

        double clampedLatitude = Math.max(
                -85.05112878,
                Math.min(85.05112878, latitude)
        );

        double latitudeRadians =
                Math.toRadians(clampedLatitude);

        double mercatorY = Math.log(
                Math.tan(
                        Math.PI / 4.0
                                + latitudeRadians / 2.0
                )
        );

        long tileY = (long) Math.floor(
                ((1.0 - mercatorY / Math.PI) / 2.0)
                        * tileCount
        );

        return Math.max(
                0L,
                Math.min(tileCount - 1L, tileY)
        );
    }

    private void finishRegionList(
            List<RegionInfo> results,
            RegionListCallback callback
    ) {

        if (callback == null) {
            return;
        }

        List<RegionInfo> sorted = new ArrayList<>(results);

        Collections.sort(
                sorted,
                Comparator.comparingLong(
                        (RegionInfo item) -> item.createdAt
                ).reversed()
        );

        callback.onRegions(
                Collections.unmodifiableList(sorted)
        );
    }

    private boolean checkReady(DownloadListener listener) {

        if (ready && offlineManager != null) {
            return true;
        }

        notifyDownloadError(
                listener,
                -1,
                "Offline Map Manager is not ready. "
                        + "Wait for its initialization callback."
        );

        return false;
    }

    private boolean checkReady(RegionListCallback callback) {

        if (ready && offlineManager != null) {
            return true;
        }

        if (callback != null) {
            callback.onError(
                    "Offline Map Manager is not ready yet."
            );
        }

        return false;
    }

    private boolean checkReady(RegionStatusCallback callback) {

        if (ready && offlineManager != null) {
            return true;
        }

        if (callback != null) {
            callback.onError(
                    "Offline Map Manager is not ready yet."
            );
        }

        return false;
    }

    private void notifyDownloadError(
            DownloadListener listener,
            long regionId,
            String message
    ) {

        if (listener != null) {
            listener.onError(
                    regionId,
                    message == null
                            ? "An unexpected offline map error occurred."
                            : message
            );
        }
    }

    private void notifyOperationError(
            OperationCallback callback,
            String message
    ) {

        if (callback != null) {
            callback.onError(
                    message == null
                            ? "Offline map operation failed."
                            : message
            );
        }
    }

    private static String getErrorMessage(
            Exception exception,
            String fallback
    ) {

        if (exception == null
                || exception.getMessage() == null
                || exception.getMessage().trim().isEmpty()) {

            return fallback;
        }

        return exception.getMessage();
    }
}