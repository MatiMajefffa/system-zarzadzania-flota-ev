package com.evfleet.systemzarzadzaniaflotaev.service;

import com.evfleet.systemzarzadzaniaflotaev.dto.ChargingStationDto;
import com.evfleet.systemzarzadzaniaflotaev.model.ChargingStation;
import com.evfleet.systemzarzadzaniaflotaev.model.StationStatus;
import com.evfleet.systemzarzadzaniaflotaev.repository.ChargingStationRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

/** Odczyt stacji ładowania. */
@Service
@RequiredArgsConstructor
public class ChargingStationService {

    /** Repozytorium stacji. */
    private final ChargingStationRepository stationRepository;

    /**
     * Zwraca wszystkie stacje.
     *
     * @return wszystkie stacje
     */
    public List<ChargingStationDto> getAllStations() {
        return stationRepository.findAll().stream()
                .map(this::convertToDto)
                .collect(Collectors.toList());
    }

    /**
     * Zwraca stację po ID.
     *
     * @param id ID stacji
     * @return stacja albo pusty wynik
     */
    public Optional<ChargingStationDto> getStationById(Long id) {
        return stationRepository.findById(id).map(this::convertToDto);
    }

    /**
     * Zwraca stacje w promieniu od punktu.
     *
     * @param latitude szerokość geograficzna
     * @param longitude długość geograficzna
     * @param radiusKm promień w km
     * @return stacje w promieniu
     */
    public List<ChargingStationDto> getStationsNearby(Double latitude, Double longitude, Double radiusKm) {
        Double radiusInMeters = radiusKm * 1000.0;
        return stationRepository.findStationsWithinRadius(latitude, longitude, radiusInMeters).stream()
                .map(this::convertToDto)
                .collect(Collectors.toList());
    }

    /**
     * Zamienia stację na DTO.
     *
     * @param station stacja
     * @return stacja dla frontendu
     */
    private ChargingStationDto convertToDto(ChargingStation station) {
        ChargingStationDto dto = new ChargingStationDto();
        dto.setId(station.getId());
        dto.setName(station.getName());
        dto.setPowerKW(station.getPowerKW());
        dto.setIsAvailable(station.getIsAvailable());
        dto.setStatus(station.getStatus() != null ? station.getStatus().name() : StationStatus.BRAK_DANYCH.name());
        dto.setFreePoints(station.getFreePoints());
        dto.setTotalPoints(station.getTotalPoints());
        dto.setStatusUpdatedAt(station.getStatusUpdatedAt());
        dto.setPricePerKWh(station.getPricePerKWh());
        dto.setSource(sourceOf(station.getExternalId()));

        if (station.getLocation() != null) {
            dto.setLongitude(station.getLocation().getX());
            dto.setLatitude(station.getLocation().getY());
        }
        return dto;
    }

    /**
     * Zwraca źródło danych stacji.
     *
     * @param externalId zewnętrzne ID stacji
     * @return nazwa źródła danych
     */
    private static String sourceOf(String externalId) {
        if (externalId == null) return "TEST";
        if (externalId.startsWith(ChargingStation.EIPA_PREFIX)) return "EIPA";
        if (externalId.startsWith(ChargingStation.OCM_PREFIX)) return "OCM";
        return "TEST";
    }
}