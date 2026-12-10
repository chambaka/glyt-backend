package tz.co.chambaka.glyt.repo;

import org.springframework.data.jpa.repository.JpaRepository;
import tz.co.chambaka.glyt.domain.Booking;

import java.util.List;
import java.util.Optional;

public interface BookingRepository extends JpaRepository<Booking, Long> {
    List<Booking> findByCustomerIdOrderByCreatedAtDesc(Long customerId);

    List<Booking> findByPartnerIdOrderByCreatedAtDesc(Long partnerId);

    long countByPartnerId(Long partnerId);

    Optional<Booking> findByBookingNumberIgnoreCase(String bookingNumber);
}
