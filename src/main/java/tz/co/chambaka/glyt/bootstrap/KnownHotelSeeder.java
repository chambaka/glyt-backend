package tz.co.chambaka.glyt.bootstrap;

import org.springframework.boot.CommandLineRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import tz.co.chambaka.glyt.domain.KnownHotel;
import tz.co.chambaka.glyt.repo.KnownHotelRepository;

/**
 * Seeds major Zanzibar hotels for booking dropdowns.
 * Runs when the known_hotels table is empty.
 */
@Component
@Order(26)
public class KnownHotelSeeder implements CommandLineRunner {

    private final KnownHotelRepository hotels;

    public KnownHotelSeeder(KnownHotelRepository hotels) {
        this.hotels = hotels;
    }

    @Override
    public void run(String... args) {
        if (hotels.count() > 0) {
            return;
        }
        int order = 10;
        // Stone Town
        order = add("Park Hyatt Zanzibar", "Stone Town", order);
        order = add("Serena Hotel Zanzibar", "Stone Town", order);
        order = add("Emerson Spice Hotel", "Stone Town", order);
        order = add("Emerson on Hurumzi", "Stone Town", order);
        order = add("Zanzibar Palace Hotel", "Stone Town", order);
        order = add("DoubleTree by Hilton Zanzibar - Stone Town", "Stone Town", order);
        order = add("Maru Maru Hotel", "Stone Town", order);
        order = add("Tembo House Hotel", "Stone Town", order);
        order = add("Dhow Palace Hotel", "Stone Town", order);
        order = add("Swahili House", "Stone Town", order);
        order = add("Kholle House", "Stone Town", order);
        order = add("Beyt al Salaam", "Stone Town", order);
        // Nungwi / Kendwa
        order = add("Zuri Zanzibar", "Nungwi", order);
        order = add("The Residence Zanzibar", "Kizimkazi", order);
        order = add("Essque Zalu Zanzibar", "Nungwi", order);
        order = add("Royal Zanzibar Beach Resort", "Nungwi", order);
        order = add("DoubleTree Resort by Hilton Hotel Zanzibar - Nungwi", "Nungwi", order);
        order = add("Nest Boutique Resort", "Nungwi", order);
        order = add("Meliá Zanzibar", "Kiwengwa", order);
        order = add("Gold Zanzibar Beach House & Spa", "Kendwa", order);
        order = add("Sunset Kendwa", "Kendwa", order);
        order = add("La Gemma Dell'Est", "Nungwi", order);
        order = add("My Blue Hotel", "Nungwi", order);
        order = add("Amaan Beach Bungalows", "Nungwi", order);
        // East coast
        order = add("Baraza Resort & Spa", "Bwejuu", order);
        order = add("Breezes Beach Club & Spa", "Bwejuu", order);
        order = add("Karafuu Beach Hotel", "Pingwe", order);
        order = add("Sultan Sands Island Resort", "Kiwengwa", order);
        order = add("Ocean Paradise Resort", "Kiwengwa", order);
        order = add("Bluebay Beach Resort & Spa", "Kiwengwa", order);
        order = add("Zanzibar White Sand Luxury Villas & Spa", "Paje", order);
        order = add("Next Paradise Boutique Resort", "Matemwe", order);
        order = add("Matemwe Lodge", "Matemwe", order);
        order = add("Zanbluu Beach Hotel", "Pwani Mchangani", order);
        // South / southwest
        order = add("Kasa Resort", "Michamvi", order);
        order = add("Unguja Lodge", "Kizimkazi", order);
        order = add("Karume Institute Villas", "Kizimkazi", order);
        // Airport / other
        order = add("AirBnB / private villa", "Island-wide", order);
        add("Other / not listed", null, order);
    }

    private int add(String name, String area, int sortOrder) {
        KnownHotel hotel = new KnownHotel();
        hotel.setName(name);
        hotel.setArea(area);
        hotel.setActive(true);
        hotel.setSortOrder(sortOrder);
        hotels.save(hotel);
        return sortOrder + 10;
    }
}
