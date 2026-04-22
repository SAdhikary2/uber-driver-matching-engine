package com.rideservice.locationservice.service;

import com.rideservice.locationservice.dto.DriverLocationRequest;
import com.rideservice.locationservice.dto.NearByDriverResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.geo.*;
import org.springframework.data.redis.connection.RedisGeoCommands;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.domain.geo.GeoLocation;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

@Service
@Slf4j
@RequiredArgsConstructor
public class LocationService {

    private final RedisTemplate<String, String> redisTemplate;

    //Redis key for all drivers locations
    public static final String DRIVERS_GEO_KEY = "drivers:locations";

    /**
     * Update driver location in redis
     * Called every 3s by driver phone
     * Maps to redis GEOADD commands
     */
    public void updateDriverLocation(DriverLocationRequest driverLocationRequest){
        log.info("Updating location for drivers: {}", driverLocationRequest.getDriverId());

        //IMPORTANT: Longitude FIRST, Latitude SECONDS - Geospatial Standard
        Point driverPoint = new Point(
                driverLocationRequest.getLongitude(),
                driverLocationRequest.getLatitude()
        );

        redisTemplate.opsForGeo().add(
                DRIVERS_GEO_KEY,
                driverPoint,
                driverLocationRequest.getDriverId()
        );
        log.info("Location updated for driver: {}", driverLocationRequest.getDriverId());
    }

    /**
     * Find nearby drivers within given radius
     * Called matching service on ride request
     * Map to Redis GEORADIUS command
     */

    public List<NearByDriverResponse> findNearByDrivers(
            double latitude, double longitude, double radiusInKm){
        log.info("Finding drivers near lat: {} long: {} within {}km", latitude, longitude, radiusInKm);

        Circle searchArea = new Circle(
                new Point(longitude, latitude),
                new Distance(radiusInKm, Metrics.KILOMETERS)
        );

        GeoResults<RedisGeoCommands.GeoLocation<String>> results =
                redisTemplate.opsForGeo().radius(
                        DRIVERS_GEO_KEY,
                        searchArea,
                        RedisGeoCommands.GeoRadiusCommandArgs.newGeoRadiusArgs()
                                .includeCoordinates()
                                .includeDistance()
                                .sortAscending()
                                .limit(10)
                );

        List<NearByDriverResponse> nearbyDrivers = new ArrayList<>();

        if (results != null){
            results.getContent().forEach(result -> {
                RedisGeoCommands.GeoLocation<String> location = result.getContent();
                nearbyDrivers.add(new NearByDriverResponse(
                        location.getName(),
                        location.getPoint().getY(),
                        location.getPoint().getX(),
                        result.getDistance().getValue()
                ));
            });
        }
        log.info("Found {} drivers nearby ", nearbyDrivers.size());
        return nearbyDrivers;
    }

    /**
     * Remove drivers when they go offline
     * Map to Redis ZREM commands
     */
    public void removeDriver(String driverId) {
        log.info("Removing driver: {}", driverId);
        redisTemplate.opsForGeo().remove(DRIVERS_GEO_KEY, driverId);
    }

}
