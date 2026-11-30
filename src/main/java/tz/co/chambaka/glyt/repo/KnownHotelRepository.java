package tz.co.chambaka.glyt.repo;

import org.springframework.data.jpa.repository.JpaRepository;
import tz.co.chambaka.glyt.domain.KnownHotel;

import java.util.List;
import java.util.Optional;

public interface KnownHotelRepository extends JpaRepository<KnownHotel, Long> {

    Optional<KnownHotel> findByNameIgnoreCase(String name);

    List<KnownHotel> findByActiveTrueOrderBySortOrderAscNameAsc();

    List<KnownHotel> findAllByOrderBySortOrderAscNameAsc();
}
