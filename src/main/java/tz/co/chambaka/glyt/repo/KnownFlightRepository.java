package tz.co.chambaka.glyt.repo;

import org.springframework.data.jpa.repository.JpaRepository;
import tz.co.chambaka.glyt.domain.KnownFlight;
import tz.co.chambaka.glyt.domain.enums.FlightCorridor;

import java.util.List;
import java.util.Optional;

public interface KnownFlightRepository extends JpaRepository<KnownFlight, Long> {

    Optional<KnownFlight> findByCorridorAndCodeIgnoreCase(FlightCorridor corridor, String code);

    List<KnownFlight> findByCorridorOrderBySortOrderAscCodeAsc(FlightCorridor corridor);

    List<KnownFlight> findByCorridorAndActiveTrueOrderBySortOrderAscCodeAsc(FlightCorridor corridor);

    List<KnownFlight> findAllByOrderByCorridorAscSortOrderAscCodeAsc();

    List<KnownFlight> findByActiveTrueOrderByCorridorAscSortOrderAscCodeAsc();
}
