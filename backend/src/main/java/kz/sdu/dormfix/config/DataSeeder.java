package kz.sdu.dormfix.config;

import kz.sdu.dormfix.domain.*;
import kz.sdu.dormfix.repository.*;
import kz.sdu.dormfix.service.BookingRules;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.annotation.Order;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Set;

/**
 * Creates demo accounts and sample data on the first start (empty database).
 * All demo accounts use the password "password123". Disable with SEED_DEMO_DATA=false.
 */
@Component
@Order(10)
public class DataSeeder implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(DataSeeder.class);
    private static final String PASSWORD = "password123";

    private final UserRepository users;
    private final MaintenanceRequestRepository requests;
    private final RequestUpdateRepository updates;
    private final ChatMessageRepository chat;
    private final NoticeRepository notices;
    private final PasswordEncoder encoder;
    private final BookingRules rules;
    private final WorkerRatingRepository ratings;
    private final boolean enabled;

    public DataSeeder(UserRepository users, MaintenanceRequestRepository requests, RequestUpdateRepository updates,
                      ChatMessageRepository chat, NoticeRepository notices, PasswordEncoder encoder,
                      BookingRules rules, WorkerRatingRepository ratings,
                      @Value("${app.seed-demo-data}") boolean enabled) {
        this.ratings = ratings;
        this.users = users;
        this.requests = requests;
        this.updates = updates;
        this.chat = chat;
        this.notices = notices;
        this.encoder = encoder;
        this.rules = rules;
        this.enabled = enabled;
    }

    @Override
    @Transactional
    public void run(String... args) {
        if (enabled && users.count() == 0) seed();
        if (enabled) ensureHandyman();
        backfillRatings();
    }

    /** The general-purpose worker for requests of the category "Other" (also added to databases created earlier). */
    private void ensureHandyman() {
        String email = "marat.zhumabekov@sdu.edu.kz";
        if (users.findByEmailIgnoreCase(email).isPresent()) return;
        worker("Marat Zhumabekov", email, "Handyman (general repairs)", Category.OTHER);
    }

    /** Ratings given before ratings were stored separately keep counting: copy them once. */
    private void backfillRatings() {
        for (MaintenanceRequest r : requests.findAll()) {
            if (r.getRating() == null || r.getWorker() == null || ratings.existsByRequestId(r.getId())) continue;
            Instant at = r.getCompletedAt() != null ? r.getCompletedAt() : r.getUpdatedAt();
            ratings.save(new WorkerRating(r.getWorker(), r.getId(), "#" + (1000 + r.getId()), r.getRating(), at));
        }
    }

    private void seed() {

        User admin = user("Dana Lee", "admin@sdu.edu.kz", Role.ADMIN, null, null, null);

        User timur = worker("Timur Abenov", "timur.abenov@sdu.edu.kz", "Plumber", Category.PLUMBING);
        User erlan = worker("Erlan Sadykov", "erlan.sadykov@sdu.edu.kz", "Electrician", Category.ELECTRICITY);
        User daniel = worker("Daniel Kim", "daniel.kim@sdu.edu.kz", "IT & network", Category.WIFI);
        User priya = worker("Priya Nair", "priya.nair@sdu.edu.kz", "Carpenter", Category.FURNITURE, Category.DOORS);
        User alex = worker("Alex Morgan", "alex.morgan@sdu.edu.kz", "Heating engineer", Category.HEATING);
        User aigerim = worker("Aigerim Bekova", "aigerim.bekova@sdu.edu.kz", "Cleaning team lead", Category.CLEANING, Category.OTHER);

        User maya = user("Maya Chen", "maya.chen@sdu.edu.kz", Role.STUDENT, "A", "214", null);
        User yusuf = user("Yusuf Karim", "yusuf.karim@sdu.edu.kz", Role.STUDENT, "B", "108", null);
        User lina = user("Lina Park", "lina.park@sdu.edu.kz", Role.STUDENT, "B", "203", null);
        User noah = user("Noah Kim", "noah.kim@sdu.edu.kz", Role.STUDENT, "C", "112", null);

        LocalDate today = rules.today();
        request(maya, "Radiator not heating", "The radiator stays cold all day.", Category.HEATING, Priority.HIGH,
                RequestStatus.IN_PROGRESS, alex, today.plusDays(1), 10, 30, null);
        request(maya, "Wi-Fi keeps disconnecting", "Signal drops every few minutes in the evening.", Category.WIFI,
                Priority.MEDIUM, RequestStatus.NEW, null, null, null, 4, null);
        request(maya, "Loose desk leg", "The desk wobbles.", Category.FURNITURE, Priority.LOW,
                RequestStatus.COMPLETED, priya, today.minusDays(1), 11, 50, null);
        request(maya, "Light flickers in the room", "Ceiling light flickers.", Category.ELECTRICITY, Priority.MEDIUM,
                RequestStatus.CONFIRMED, erlan, today.minusDays(5), 15, 140, 5);
        request(yusuf, "Water leak under sink", "Water is pooling under the bathroom sink.", Category.PLUMBING,
                Priority.URGENT, RequestStatus.NEW, null, null, null, 2, null);
        request(yusuf, "Shower drain is blocked", "Water drains very slowly.", Category.PLUMBING, Priority.HIGH,
                RequestStatus.ASSIGNED, timur, today.plusDays(1), 9, 20, null);
        request(lina, "Door doesn't lock", "The key turns but the bolt doesn't move.", Category.DOORS, Priority.HIGH,
                RequestStatus.ASSIGNED, priya, today.plusDays(2), 14, 8, null);
        request(lina, "No internet in room", "Laptop sees the network but can't connect.", Category.WIFI,
                Priority.HIGH, RequestStatus.NEW, null, null, null, 3, null);
        request(noah, "Deep clean after move-out", "The room needs a full clean.", Category.CLEANING, Priority.LOW,
                RequestStatus.CONFIRMED, aigerim, today.minusDays(3), 16, 90, 4);
        request(noah, "Socket sparks when plugging in", "The socket next to the desk sparks.", Category.ELECTRICITY,
                Priority.URGENT, RequestStatus.ASSIGNED, erlan, today.plusDays(1), 12, 6, null);

        for (String block : new String[]{"A", "B", "C", "D"}) {
            message(admin, "Welcome to the chat of block " + block + "! Ask neighbours, share news and coordinate repairs.", 26, block);
        }
        message(lina, "Does anyone know if the laundry on floor 2 is working today?", 5, "B");
        message(yusuf, "Yes, machines 1–3 work, number 4 is out of order.", 4, "B");
        message(daniel, "Block B: router maintenance tonight, internet should be back by 19:00.", 3, "B");

        Notice n = new Notice();
        n.setTitle("Dorm B · Wi-Fi maintenance");
        n.setBody("Tonight 18:00–19:00. Brief interruptions are expected while IT upgrades the network.");
        notices.save(n);

        log.info("Demo data created. Sign in with admin@sdu.edu.kz / maya.chen@sdu.edu.kz / priya.nair@sdu.edu.kz, password: {}", PASSWORD);
    }

    private User user(String name, String email, Role role, String dorm, String room, String specialty) {
        User u = new User();
        u.setFullName(name);
        u.setEmail(email);
        u.setPasswordHash(encoder.encode(PASSWORD));
        u.setRole(role);
        u.setDorm(dorm);
        u.setRoom(room);
        u.setSpecialty(specialty);
        return users.save(u);
    }

    private User worker(String name, String email, String specialty, Category... categories) {
        User u = new User();
        u.setFullName(name);
        u.setEmail(email);
        u.setPasswordHash(encoder.encode(PASSWORD));
        u.setRole(Role.WORKER);
        u.setSpecialty(specialty);
        u.setCategories(new java.util.HashSet<>(Set.of(categories)));
        return users.save(u);
    }

    private void request(User reporter, String title, String description, Category category, Priority priority,
                         RequestStatus status, User worker, LocalDate visitDate, Integer visitHour,
                         int hoursAgo, Integer rating) {
        Instant created = Instant.now().minus(Duration.ofHours(hoursAgo));
        MaintenanceRequest r = new MaintenanceRequest();
        r.setTitle(title);
        r.setDescription(description);
        r.setCategory(category);
        r.setPriority(priority);
        r.setStatus(status);
        r.setDorm(reporter.getDorm());
        r.setRoom(reporter.getRoom());
        r.setReporter(reporter);
        r.setWorker(worker);
        r.setVisitDate(visitDate);
        r.setVisitHour(visitHour);
        r.setRating(rating);
        r.setCreatedAt(created);
        r.setUpdatedAt(created.plus(Duration.ofHours(1)));
        if (status.isResolved()) r.setCompletedAt(created.plus(Duration.ofHours(Math.max(2, hoursAgo / 3))));
        r = requests.save(r);

        RequestUpdate u = new RequestUpdate();
        u.setRequest(r);
        u.setAuthor(reporter);
        u.setType(UpdateType.STATUS);
        u.setText(worker == null ? "Request created. Dormitory staff will assign a worker."
                : "Request created and visit booked with " + worker.getFullName() + ".");
        u.setCreatedAt(created);
        updates.save(u);
    }

    private void message(User author, String text, int hoursAgo, String dorm) {
        ChatMessage m = new ChatMessage();
        m.setDorm(dorm);
        m.setAuthor(author);
        m.setText(text);
        m.setCreatedAt(Instant.now().minus(Duration.ofHours(hoursAgo)));
        chat.save(m);
    }
}
