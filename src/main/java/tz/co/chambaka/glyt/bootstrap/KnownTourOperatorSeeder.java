package tz.co.chambaka.glyt.bootstrap;

import org.springframework.boot.CommandLineRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import tz.co.chambaka.glyt.domain.KnownTourOperator;
import tz.co.chambaka.glyt.repo.KnownTourOperatorRepository;

/**
 * Seeds major Tanzania tour operators for booking dropdowns.
 * Runs when the known_tour_operators table is empty.
 * Names drawn from well-known operators and TATO member listings.
 */
@Component
@Order(27)
public class KnownTourOperatorSeeder implements CommandLineRunner {

    private final KnownTourOperatorRepository operators;

    public KnownTourOperatorSeeder(KnownTourOperatorRepository operators) {
        this.operators = operators;
    }

    @Override
    public void run(String... args) {
        if (operators.count() > 0) {
            return;
        }
        int order = 10;
        // Established / widely known
        order = add("Roy Safaris", "Arusha", order);
        order = add("Leopard Tours", "Arusha", order);
        order = add("Ranger Safaris", "Arusha", order);
        order = add("Easy Travel Tanzania", "Arusha", order);
        order = add("Safari Makers Ltd", "Arusha", order);
        order = add("Asilia Africa", "Arusha", order);
        order = add("Nomad Tanzania", "Arusha", order);
        order = add("Thomson Safaris", "Arusha", order);
        order = add("&Beyond", "Arusha", order);
        order = add("Abercrombie & Kent", "Arusha", order);
        order = add("Tanzania Odyssey", "Arusha", order);
        // TATO / mainland operators
        order = add("Nile Safaris & Tours", "Arusha", order);
        order = add("Wander Beyond Boundaries", "Arusha", order);
        order = add("Chasing Dreams Safaris", "Arusha", order);
        order = add("Tanzania Journeys", "Moshi", order);
        order = add("Tanzania Inside Safari", "Moshi", order);
        order = add("Tanzania Wildlife Adventures", "Moshi", order);
        order = add("27 Africa Bucket List Wonders", "Marangu", order);
        order = add("Fondness Vacations", "Arusha", order);
        order = add("Tanzania Timeless Safaris", "Arusha", order);
        order = add("Eddy Tours and Safaris", "Arusha", order);
        order = add("Infinity Safari Adventures", "Dar es Salaam", order);
        order = add("Usari Safaris & Tours", "Arusha", order);
        order = add("Rom & Dace Safaris", "Dar es Salaam", order);
        order = add("Savanna Towers", "Arusha", order);
        order = add("Ifude Tours & Safaris", "Mto wa Mbu", order);
        order = add("Fantastic Time Travel Tanzania", "Arusha", order);
        order = add("Blue Escapes", "Mafia", order);
        order = add("The East Azure Dragon", "Arusha", order);
        order = add("Hadra Africa Safaris", "Arusha", order);
        order = add("Valhalla Estate", "Arusha", order);
        order = add("WildGreen Safaris", "Arusha", order);
        order = add("East Safaris", "Arusha", order);
        order = add("Imana Yawiza Explorers", "Karatu", order);
        order = add("Kilimanjaro Adventure Safari Club", "Arusha", order);
        order = add("Follow Alice Tours", "Moshi", order);
        order = add("Avocet Tanzania Safaris", "Arusha", order);
        order = add("Crosscountry Limited", "Arusha", order);
        order = add("Safari Goats Adventure", "Arusha", order);
        order = add("Nuru Escapes", "Moshi", order);
        order = add("Mateys Wild Tours", "Arusha", order);
        order = add("African Dream Holiday & Photographic Safaris", "Arusha", order);
        order = add("Woman King Adventures", "Arusha", order);
        order = add("King Mufasa Expeditions", "Arusha", order);
        order = add("Ludaliko Tours", "Arusha", order);
        order = add("Dreamond Tours", "Dar es Salaam", order);
        order = add("RYDER Signature", "Moshi", order);
        order = add("Kilimanjaro Lifetime Adventures & Safaris", "Moshi", order);
        order = add("K&K Safaris", "Arusha", order);
        order = add("Habitat Adventures Travel", "Arusha", order);
        order = add("Stavo Adventures", "Arusha", order);
        order = add("Lamai Africa Safaris", "Arusha", order);
        order = add("West Wild Adventure", "Moshi", order);
        order = add("Afrika Roots Safari Company", "Arusha", order);
        order = add("EWA Safari Outfitters", "Arusha", order);
        order = add("Topguides Africa", "Arusha", order);
        order = add("Travelling Monkey Safari", "Arusha", order);
        order = add("Stan Safaris", "Dar es Salaam", order);
        order = add("D & G Guest Safari", "Moshi", order);
        order = add("Makini Tanzania", "Arusha", order);
        order = add("Big Time Adventures", "Arusha", order);
        order = add("Gosheni Safaris", "Arusha", order);
        order = add("Magic of Wild Adventure Safaris", "Arusha", order);
        order = add("Not travelling with a tour operator", null, order);
        add("Other / not listed", null, order);
    }

    private int add(String name, String area, int sortOrder) {
        KnownTourOperator row = new KnownTourOperator();
        row.setName(name);
        row.setArea(area);
        row.setActive(true);
        row.setSortOrder(sortOrder);
        operators.save(row);
        return sortOrder + 10;
    }
}
