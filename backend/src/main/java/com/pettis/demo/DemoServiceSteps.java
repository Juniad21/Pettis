// Demo rows for bookings, rides, vets, shop, blood and rescue.
// Feature: Demo data.
package com.pettis.demo;

import com.pettis.auth.model.User;
import com.pettis.blooddonors.model.BloodDonorProfile;
import com.pettis.blooddonors.model.BloodRequest;
import com.pettis.blooddonors.model.BloodRequestStatus;
import com.pettis.blooddonors.model.BloodResponse;
import com.pettis.blooddonors.model.BloodResponseStatus;
import com.pettis.blooddonors.model.BloodSpecies;
import com.pettis.blooddonors.model.BloodUrgency;
import com.pettis.blooddonors.service.BloodRules;
import com.pettis.bookings.model.Booking;
import com.pettis.bookings.model.BookingStatus;
import com.pettis.bookings.model.ProviderReview;
import com.pettis.bookings.model.ServiceOffering;
import com.pettis.bookings.model.ServiceProvider;
import com.pettis.demo.DemoContent.Area;
import com.pettis.demo.DemoDataSeeder.Tally;
import com.pettis.marketplace.model.CartItem;
import com.pettis.marketplace.model.OrderLine;
import com.pettis.marketplace.model.OrderStatus;
import com.pettis.marketplace.model.Product;
import com.pettis.marketplace.model.ShopOrder;
import com.pettis.petid.model.Pet;
import com.pettis.refill.model.RefillHistory;
import com.pettis.refill.model.RefillMode;
import com.pettis.refill.model.RefillPlan;
import com.pettis.refill.model.RefillStatus;
import com.pettis.rescue.model.FosterOffer;
import com.pettis.rescue.model.FosterOfferStatus;
import com.pettis.rescue.model.FosterRequest;
import com.pettis.rescue.model.FosterStatus;
import com.pettis.rescue.model.PetRescueConsent;
import com.pettis.rescue.model.RescueAccessLog;
import com.pettis.rescue.model.RescueCase;
import com.pettis.rescue.model.RescueResolution;
import com.pettis.rescue.model.RescueSource;
import com.pettis.rescue.model.RescueStatus;
import com.pettis.rescue.model.RescueUpdate;
import com.pettis.rescue.model.VolunteerProfile;
import com.pettis.sos.model.SosUrgency;
import com.pettis.televet.model.Consultation;
import com.pettis.televet.model.ConsultationMessage;
import com.pettis.televet.model.ConsultationRating;
import com.pettis.televet.model.ConsultationStatus;
import com.pettis.televet.model.VetProfile;
import com.pettis.transport.model.TransportRequest;
import com.pettis.transport.model.TransportStatus;
import com.pettis.transport.model.VehiclePreference;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

/** Demo rows for bookings, rides, vet consultations, the shop, refills, blood donors, rescue and foster care. */
class DemoServiceSteps extends DemoSeedSteps {

    private static final List<String> PROVIDERS = DemoDataSeeder.PROVIDER_EMAILS;

    DemoServiceSteps(DemoSeedStore store, People people, Instant now, LocalDate today) {
        super(store, people, now, today);
    }

    void run(BiConsumer<String, Consumer<Tally>> step) {
        step.accept("Bookings and reviews", this::bookings);
        step.accept("Pet transport", this::transport);
        step.accept("Vet consultations", this::consultations);
        step.accept("Orders and carts", this::orders);
        step.accept("Smart refills", this::refills);
        step.accept("Blood donors and requests", this::blood);
        step.accept("Rescue cases", this::rescue);
        step.accept("Foster care", this::foster);
    }

    private static Area area(int i) {
        return DemoContent.AREAS.get(i % DemoContent.AREAS.size());
    }

    private static String phone(User u) {
        return u.getPhone() == null ? "01700-000000" : u.getPhone();
    }

    private ServiceProvider provider(int i) {
        return store.findUserByEmail(PROVIDERS.get(i))
                .flatMap(u -> store.findOne(ServiceProvider.class, key("user", u))).orElse(null);
    }

    // ---------- Bookings ----------

    /** hours: when the visit is, from now (negative: in the past). stars 0: no review. */
    private record BookingSeed(int owner, int pet, int provider, String offering, BookingStatus status, int hours,
                               String notes, int stars, String review) {}

    private static final List<BookingSeed> BOOKINGS = List.of(
            new BookingSeed(0, 0, 0, "General check-up", BookingStatus.CONFIRMED, 22, "Yearly check after her adventure.", 0, null),
            new BookingSeed(1, 0, 4, "Behaviour assessment", BookingStatus.REQUESTED, 50, "He pulls on the leash.", 0, null),
            new BookingSeed(2, 0, 2, "Full groom", BookingStatus.COMPLETED, -70, "Long coat with knots.", 5,
                    "So gentle with Minu. She even slept."),
            new BookingSeed(3, 0, 0, "Vaccination visit", BookingStatus.COMPLETED, -120, "Rabies booster.", 5,
                    "Quick, clean and kind."),
            new BookingSeed(4, 0, 3, "Home bath", BookingStatus.CONFIRMED, 30, "Please bring a big towel.", 0, null),
            new BookingSeed(5, 0, 1, "Blood test panel", BookingStatus.COMPLETED, -200, null, 4,
                    "Good lab. The wait was a little long."),
            new BookingSeed(6, 1, 1, "Consultation", BookingStatus.REQUESTED, 26, "She stopped eating for a day.", 0, null),
            new BookingSeed(7, 0, 4, "Puppy basics session", BookingStatus.COMPLETED, -300, "First lesson.", 5,
                    "Zorro learned sit and stay in one week."),
            new BookingSeed(7, 1, 2, "Nail trim", BookingStatus.CANCELLED, -20, null, 0, null),
            new BookingSeed(2, 0, 5, "Cat behaviour visit", BookingStatus.DECLINED, -40, "Scratches the sofa.", 0, null));

    private void bookings(Tally t) {
        for (BookingSeed s : BOOKINGS) {
            ServiceProvider provider = provider(s.provider());
            ServiceOffering offering = provider == null ? null : store.findOne(ServiceOffering.class,
                    key("provider", provider, "name", s.offering())).orElse(null);
            if (offering == null) {
                continue;
            }
            User owner = people.owner(s.owner());
            Pet pet = people.pet(s.owner(), s.pet());
            boolean accepted = s.status() == BookingStatus.CONFIRMED || s.status() == BookingStatus.COMPLETED;
            Booking booking = findOrCreate(t, Booking.class, key("owner", owner, "offering", offering, "pet", pet), () -> {
                Booking b = new Booking();
                b.setOwner(owner);
                b.setProvider(provider);
                b.setOffering(offering);
                b.setPet(pet);
                b.setPreferredTime(inHours(s.hours()));
                b.setNotes(s.notes());
                b.setStatus(s.status());
                b.setPriceQuoted(offering.getPrice());
                b.setCreatedAt(inHours(Math.min(-3, s.hours() - 30)));
                if (accepted) {
                    b.setConfirmedTime(inHours(s.hours()));
                    b.setProviderNote("Please come ten minutes early.");
                } else if (s.status() == BookingStatus.DECLINED) {
                    b.setProviderNote("We are full this week. Please try Sunday.");
                }
                return b;
            });
            if (s.stars() == 0) {
                continue;
            }
            findOrCreate(t, ProviderReview.class, key("booking", booking), () -> {
                ProviderReview r = new ProviderReview();
                r.setBooking(booking);
                r.setProvider(provider);
                r.setOwner(owner);
                r.setStars(s.stars());
                r.setComment(s.review());
                r.setCreatedAt(inHours(s.hours() + 8));
                return r;
            });
            double[] rating = stars(ProviderReview.class, "provider", provider);
            provider.setAverageRating(rating[0]);
            provider.setRatingCount((int) rating[1]);
            store.save(provider);
        }
    }

    // ---------- Transport ----------

    private record RideSeed(int owner, int pet, int from, String pickup, int to, String destination,
                            TransportStatus status, int hours, VehiclePreference vehicle, int budget, int provider) {}

    private static final List<RideSeed> RIDES = List.of(
            new RideSeed(0, 1, 0, "Road 5, Dhanmondi", 1, "Feline clinic, Gulshan 2", TransportStatus.REQUESTED, 6,
                    VehiclePreference.AC, 500, -1),
            new RideSeed(1, 0, 2, "Section 10, Mirpur", 0, "PawCare Clinic, Dhanmondi", TransportStatus.ACCEPTED, 20,
                    VehiclePreference.VAN, 700, 7),
            new RideSeed(2, 0, 3, "Sector 4, Uttara", 1, "Fluffy Grooming, Gulshan 1", TransportStatus.COMPLETED, -72,
                    VehiclePreference.AC, 650, 6),
            new RideSeed(3, 0, 4, "Mohammadpur bus stand", 0, "PawCare Clinic, Dhanmondi", TransportStatus.COMPLETED,
                    -122, VehiclePreference.ANY, 300, 6),
            new RideSeed(4, 1, 5, "Road 11, Banani", 3, "Uttara Pet Hospital", TransportStatus.REQUESTED, 28,
                    VehiclePreference.AC, 800, -1),
            new RideSeed(6, 0, 4, "Block C, Khilgaon", 1, "Airport cargo gate", TransportStatus.ACCEPTED, 48,
                    VehiclePreference.AC, 1500, 6),
            new RideSeed(7, 0, 1, "Road 130, Gulshan 1", 2, "Training ground, Mirpur 10", TransportStatus.CANCELLED,
                    -10, VehiclePreference.OPEN, 400, -1));

    private void transport(Tally t) {
        for (RideSeed s : RIDES) {
            User owner = people.owner(s.owner());
            Pet pet = people.pet(s.owner(), s.pet());
            ServiceProvider driver = s.provider() < 0 ? null : provider(s.provider());
            if (s.provider() >= 0 && driver == null) {
                continue;
            }
            String from = s.pickup() + ", Dhaka";
            String to = s.destination() + ", Dhaka";
            findOrCreate(t, TransportRequest.class, key("owner", owner, "pickupAddress", from, "destinationAddress", to),
                    () -> {
                        TransportRequest r = new TransportRequest();
                        r.setOwner(owner);
                        r.setPet(pet);
                        r.setPickupAddress(from);
                        r.setPickupLat(area(s.from()).lat());
                        r.setPickupLng(area(s.from()).lng());
                        r.setDestinationAddress(to);
                        r.setDestinationLat(area(s.to()).lat());
                        r.setDestinationLng(area(s.to()).lng());
                        r.setPickupTime(inHours(s.hours()));
                        r.setVehiclePreference(s.vehicle());
                        r.setNeedsCarrier(!"Dog".equals(pet.getSpecies()));
                        r.setOwnerRidesAlong(true);
                        r.setPetWeightKg("Dog".equals(pet.getSpecies()) ? 26.0 : 3.5);
                        r.setSpecialNeeds("Please drive slowly, " + pet.getName() + " gets nervous.");
                        r.setBudgetAmount(BigDecimal.valueOf(s.budget()));
                        r.setContactPhone(phone(owner));
                        r.setStatus(s.status());
                        r.setCreatedAt(inHours(Math.min(-2, s.hours() - 20)));
                        if (driver != null) {
                            r.setAcceptedBy(driver);
                            r.setQuotedPrice(BigDecimal.valueOf(s.budget() - 50L));
                            r.setProviderNote("I will call when I am at the gate.");
                        }
                        return r;
                    });
        }
    }

    // ---------- Vet consultations ----------

    private record ConsultSeed(int owner, int pet, int vet, ConsultationStatus status, int hours, String concern,
                               String answer, int stars, String review) {}

    private static final List<ConsultSeed> CONSULTS = List.of(
            new ConsultSeed(0, 0, 0, ConsultationStatus.ACCEPTED, 18, "Shera licks one paw all day since she came home.",
                    "Please send a photo of the paw. Keep it clean and dry until we talk.", 0, null),
            new ConsultSeed(1, 0, 4, ConsultationStatus.COMPLETED, -60, "Tommy stopped losing weight. What can I change?",
                    "Weigh each meal, split it in three and swap treats for cucumber.", 5, "A clear plan at last."),
            new ConsultSeed(2, 1, 3, ConsultationStatus.COMPLETED, -90, "Tweety lost a few feathers on her neck.",
                    "This looks like a normal moult. Offer egg food and check again in two weeks.", 5,
                    "Very patient with my questions."),
            new ConsultSeed(4, 1, 3, ConsultationStatus.REQUESTED, 30, "Tulu's front teeth look long.", null, 0, null),
            new ConsultSeed(5, 0, 2, ConsultationStatus.COMPLETED, -150, "Leo has small bald spots near the ears.",
                    "It may be a fungus. Visit a clinic for a quick lamp test and wash his bed in hot water.", 4,
                    "She found the cause fast."),
            new ConsultSeed(7, 1, 2, ConsultationStatus.REQUESTED, 44, "Oreo sneezes a lot at night.", null, 0, null));

    private void consultations(Tally t) {
        if (people.vets().size() < 5) {
            t.note = "skipped: the demo vets are turned off (app.care-demo.enabled)";
            return;
        }
        for (ConsultSeed s : CONSULTS) {
            User owner = people.owner(s.owner());
            User vet = people.vets().get(s.vet());
            Pet pet = people.pet(s.owner(), s.pet());
            boolean done = s.status() == ConsultationStatus.COMPLETED;
            Consultation c = findOrCreate(t, Consultation.class, key("owner", owner, "vet", vet, "concern", s.concern()),
                    () -> {
                        Consultation x = new Consultation();
                        x.setOwner(owner);
                        x.setVet(vet);
                        x.setPet(pet);
                        x.setConcern(s.concern());
                        x.setPreferredTime(inHours(s.hours()));
                        x.setStatus(s.status());
                        x.setCreatedAt(inHours(Math.min(-4, s.hours() - 24)));
                        if (done) {
                            x.setAdvice(s.answer());
                            x.setCompletedAt(inHours(s.hours() + 1));
                        }
                        return x;
                    });
            if (s.answer() == null) {
                continue;
            }
            message(t, c, owner, "Hello doctor. " + s.concern(), inHours(Math.min(-3, s.hours())));
            message(t, c, vet, done ? "Thank you. I wrote my advice in the summary." : s.answer(),
                    inHours(Math.min(-2, s.hours() + 1)));
            if (s.stars() > 0) {
                findOrCreate(t, ConsultationRating.class, key("consultation", c), () -> {
                    ConsultationRating r = new ConsultationRating();
                    r.setConsultation(c);
                    r.setVet(vet);
                    r.setOwner(owner);
                    r.setStars(s.stars());
                    r.setReview(s.review());
                    return r;
                });
                store.findOne(VetProfile.class, key("user", vet)).ifPresent(p -> {
                    double[] rating = stars(ConsultationRating.class, "vet", vet);
                    p.setAverageRating(rating[0]);
                    p.setRatingCount((int) rating[1]);
                    store.save(p);
                });
            }
        }
    }

    private void message(Tally t, Consultation c, User sender, String body, Instant at) {
        findOrCreate(t, ConsultationMessage.class, key("consultation", c, "sender", sender, "body", body), () -> {
            ConsultationMessage m = new ConsultationMessage();
            m.setConsultation(c);
            m.setSender(sender);
            m.setBody(body);
            m.setCreatedAt(at);
            return m;
        });
    }

    // ---------- Shop ----------

    /** items: product name, quantity, product name, quantity... The note is the natural key of an order. */
    private record OrderSeed(int owner, String address, String note, OrderStatus status, int daysAgo, Object... items) {}

    private static final List<OrderSeed> ORDERS = List.of(
            new OrderSeed(0, "House 12, Road 5, Dhanmondi", "Please call before you come.", OrderStatus.PLACED, 0,
                    "Adult Dog Dry Food", 1, "Chicken Jerky Dog Treats", 2),
            new OrderSeed(1, "House 4, Section 10, Mirpur", "Leave it with the guard.", OrderStatus.CONFIRMED, 1,
                    "Dental Chew Sticks", 2, "Senior Dog Dry Food", 1),
            new OrderSeed(2, "House 31, Sector 4, Uttara", "Third floor, no lift.", OrderStatus.DELIVERED, 92,
                    "Adult Cat Dry Food", 1),
            new OrderSeed(2, "House 31, Sector 4, Uttara", "Ring the bell twice, please.", OrderStatus.DELIVERED, 63,
                    "Adult Cat Dry Food", 1, "Creamy Cat Treat Tubes", 1),
            new OrderSeed(2, "House 31, Sector 4, Uttara", "Evening delivery is best.", OrderStatus.DELIVERED, 33,
                    "Adult Cat Dry Food", 1),
            new OrderSeed(3, "Block B, Mohammadpur", "Gate 2, blue door.", OrderStatus.DELIVERED, 12,
                    "Adult Dog Dry Food", 1),
            new OrderSeed(4, "House 8, Road 11, Banani", "Please bring change for 1,000 taka.", OrderStatus.CONFIRMED, 1,
                    "Rabbit Pellets with Timothy Hay", 2),
            new OrderSeed(5, "Block D, Bashundhara R/A", "Wrong size, I will order again.", OrderStatus.CANCELLED, 6,
                    "Adult Cat Wet Food Cans", 2),
            new OrderSeed(6, "Block C, Khilgaon", "Call after 5 pm.", OrderStatus.DELIVERED, 9,
                    "Budgie Seed Mix", 1, "Rabbit Pellets with Timothy Hay", 1),
            new OrderSeed(7, "House 2, Road 130, Gulshan 1", "Two bags, both heavy.", OrderStatus.PLACED, 0,
                    "Puppy Dry Food", 2));

    private void orders(Tally t) {
        for (OrderSeed s : ORDERS) {
            User owner = people.owner(s.owner());
            List<OrderLine> lines = new ArrayList<>();
            BigDecimal total = BigDecimal.ZERO;
            for (int i = 0; i + 1 < s.items().length; i += 2) {
                Product p = product((String) s.items()[i]);
                if (p == null) {
                    continue;
                }
                int quantity = (Integer) s.items()[i + 1];
                OrderLine line = new OrderLine();
                line.setProductId(p.getId());
                line.setProductName(p.getName());
                line.setUnitPrice(p.getPrice());
                line.setQuantity(quantity);
                line.setLineTotal(p.getPrice().multiply(BigDecimal.valueOf(quantity)));
                total = total.add(line.getLineTotal());
                lines.add(line);
            }
            if (lines.isEmpty()) {
                t.note = "some orders skipped: the catalogue products were not found";
                continue;
            }
            BigDecimal sum = total;
            findOrCreate(t, ShopOrder.class, key("user", owner, "note", s.note()), () -> {
                ShopOrder o = new ShopOrder();
                o.setUser(owner);
                o.setStatus(s.status());
                o.setDeliveryName(owner.getFullName());
                o.setDeliveryPhone(phone(owner));
                o.setDeliveryAddress(s.address());
                o.setCity("Dhaka");
                o.setNote(s.note());
                o.setTotalAmount(sum);
                o.setCreatedAt(daysAgo(s.daysAgo()).minus(Duration.ofHours(2)));
                o.setDeliveredAt(s.status() == OrderStatus.DELIVERED ? daysAgo(s.daysAgo() - 2L) : null);
                for (OrderLine line : lines) {
                    line.setOrder(o);
                    o.getLines().add(line);
                }
                return o;
            });
        }
        String[] carts = {"Dog Wet Food Trays", "Dental Chew Sticks", "Kitten Wet Food Pouches", "Puppy Dry Food",
                "Rabbit Pellets with Timothy Hay", "Creamy Cat Treat Tubes"};
        for (int i = 0; i < carts.length; i++) {
            User owner = people.owner(i);
            Product p = product(carts[i]);
            if (p == null) {
                continue;
            }
            int quantity = 1 + i % 2;
            findOrCreate(t, CartItem.class, key("user", owner, "product", p), () -> {
                CartItem c = new CartItem();
                c.setUser(owner);
                c.setProduct(p);
                c.setQuantity(quantity);
                return c;
            });
        }
    }

    private Product product(String name) {
        return store.findOne(Product.class, key("name", name)).orElse(null);
    }

    // ---------- Refills ----------

    private record PlanSeed(int owner, int pet, String product, RefillMode mode, int everyDays, String dailyUsage,
                            int dueInDays, RefillStatus status) {}

    private static final List<PlanSeed> PLANS = List.of(
            new PlanSeed(0, 0, "Adult Dog Dry Food", RefillMode.FIXED, 30, null, 12, RefillStatus.ACTIVE),
            new PlanSeed(1, 0, "Dental Chew Sticks", RefillMode.FIXED, 28, null, -2, RefillStatus.ACTIVE),
            new PlanSeed(2, 0, "Adult Cat Dry Food", RefillMode.SMART, 30, "1.00", 1, RefillStatus.ACTIVE),
            new PlanSeed(3, 0, "Adult Dog Dry Food", RefillMode.SMART, 20, "1.50", 8, RefillStatus.ACTIVE),
            new PlanSeed(4, 1, "Rabbit Pellets with Timothy Hay", RefillMode.FIXED, 40, null, 3, RefillStatus.ACTIVE),
            new PlanSeed(6, 0, "Budgie Seed Mix", RefillMode.FIXED, 60, null, 50, RefillStatus.ACTIVE),
            new PlanSeed(7, 1, "Kitten Wet Food Pouches", RefillMode.SMART, 12, "1.00", 5, RefillStatus.PAUSED));

    private void refills(Tally t) {
        for (PlanSeed s : PLANS) {
            User owner = people.owner(s.owner());
            Pet pet = people.pet(s.owner(), s.pet());
            Product p = product(s.product());
            if (p == null) {
                continue;
            }
            RefillPlan plan = findOrCreate(t, RefillPlan.class, key("user", owner, "product", p, "petId", pet.getId()), () -> {
                RefillPlan r = new RefillPlan();
                r.setUser(owner);
                r.setProduct(p);
                r.setPetId(pet.getId());
                r.setQuantity(1);
                r.setMode(s.mode());
                r.setIntervalDays(s.everyDays());
                r.setDailyUsage(s.dailyUsage() == null ? null : new BigDecimal(s.dailyUsage()));
                r.setStatus(s.status());
                r.setRemindDaysBefore(3);
                r.setLastOrderedAt(daysAgo(Math.max(1, s.everyDays() - s.dueInDays())));
                r.setNextDueDate(today.plusDays(s.dueInDays()));
                return r;
            });
            // Every delivered order with this product teaches the smart plan how long a pack lasts
            for (OrderSeed o : ORDERS) {
                if (o.owner() != s.owner() || o.status() != OrderStatus.DELIVERED || !List.of(o.items()).contains(s.product())) {
                    continue;
                }
                store.findOne(ShopOrder.class, key("user", owner, "note", o.note())).ifPresent(order ->
                        findOrCreate(t, RefillHistory.class, key("plan", plan, "orderId", order.getId()), () -> {
                            RefillHistory h = new RefillHistory();
                            h.setPlan(plan);
                            h.setOrderId(order.getId());
                            h.setDeliveredAt(order.getDeliveredAt());
                            return h;
                        }));
            }
        }
    }

    // ---------- Blood ----------

    private record DonorSeed(int owner, int pet, String type, double kg, int lastDonationDays) {}

    private static final List<DonorSeed> DONORS = List.of(
            new DonorSeed(0, 0, BloodRules.DOG_NEGATIVE, 26.0, 150), new DonorSeed(1, 0, BloodRules.DOG_POSITIVE, 34.5, 90),
            new DonorSeed(3, 0, BloodRules.DOG_NEGATIVE, 25.5, 20), new DonorSeed(4, 0, BloodRules.DOG_POSITIVE, 30.0, 200),
            new DonorSeed(7, 0, BloodRules.DOG_NEGATIVE, 33.0, 75), new DonorSeed(2, 0, "A", 4.4, 110),
            new DonorSeed(5, 0, "B", 5.1, 130));

    private record BloodSeed(int owner, int pet, BloodSpecies species, String type, BloodUrgency urgency, String clinic,
                             int area, int hours, int units, String note, BloodRequestStatus status, int donorOwner) {}

    private static final List<BloodSeed> BLOOD = List.of(
            new BloodSeed(1, 0, BloodSpecies.DOG, BloodRules.DOG_POSITIVE, BloodUrgency.CRITICAL, "Banani Animal Hospital",
                    5, 8, 1, "Tommy needs blood after surgery tonight.", BloodRequestStatus.OPEN, 4),
            new BloodSeed(3, 0, BloodSpecies.DOG, BloodRules.DOG_NEGATIVE, BloodUrgency.URGENT, "PawCare Clinic Dhanmondi",
                    0, 30, 1, "Laalu has tick fever and is very weak.", BloodRequestStatus.OPEN, 0),
            new BloodSeed(5, 0, BloodSpecies.CAT, "B", BloodUrgency.URGENT, "Gulshan Feline Clinic", 1, 40, 1,
                    "Leo needs a type B donor.", BloodRequestStatus.OPEN, -1),
            new BloodSeed(7, 1, BloodSpecies.CAT, "A", BloodUrgency.ROUTINE, "Gulshan Feline Clinic", 1, 90, 1,
                    "Planned surgery for Oreo next week.", BloodRequestStatus.OPEN, 2),
            new BloodSeed(0, 0, BloodSpecies.DOG, BloodRules.DOG_NEGATIVE, BloodUrgency.CRITICAL,
                    "PawCare Clinic Dhanmondi", 0, -100, 2, "Shera was hit by a bike.", BloodRequestStatus.FULFILLED, 7),
            new BloodSeed(4, 0, BloodSpecies.DOG, BloodRules.DOG_POSITIVE, BloodUrgency.URGENT, "Banani Animal Hospital",
                    5, -160, 1, "Bella lost blood after a cut.", BloodRequestStatus.FULFILLED, 1));

    private void blood(Tally t) {
        for (DonorSeed s : DONORS) {
            User owner = people.owner(s.owner());
            Pet pet = people.pet(s.owner(), s.pet());
            Area a = area(s.owner());
            findOrCreate(t, BloodDonorProfile.class, key("pet", pet), () -> {
                BloodDonorProfile d = new BloodDonorProfile();
                d.setPet(pet);
                d.setOwner(owner);
                d.setSpecies("Cat".equals(pet.getSpecies()) ? BloodSpecies.CAT : BloodSpecies.DOG);
                d.setBloodType(s.type());
                d.setWeightKg(s.kg());
                d.setAgeYears(pet.getAgeYears());
                d.setVaccinationUpToDate(true);
                d.setHealthyNoMedication(true);
                d.setLastDonationDate(today.minusDays(s.lastDonationDays()));
                d.setCity("Dhaka");
                d.setArea(a.name());
                d.setLatitude(a.lat());
                d.setLongitude(a.lng());
                d.setAvailable(true);
                d.setNotes("Calm at the clinic.");
                return d;
            });
        }
        for (BloodSeed s : BLOOD) {
            User owner = people.owner(s.owner());
            Area a = area(s.area());
            BloodRequest request = findOrCreate(t, BloodRequest.class, key("requester", owner, "note", s.note()), () -> {
                BloodRequest r = new BloodRequest();
                r.setRequester(owner);
                r.setPatientPetId(people.pet(s.owner(), s.pet()).getId());
                r.setSpecies(s.species());
                r.setBloodTypeNeeded(s.type());
                r.setUrgency(s.urgency());
                r.setClinicName(s.clinic());
                r.setCity("Dhaka");
                r.setArea(a.name());
                r.setLatitude(a.lat());
                r.setLongitude(a.lng());
                r.setNeededBy(inHours(s.hours()));
                r.setUnitsNeeded(s.units());
                r.setContactPhone(phone(owner));
                r.setNote(s.note());
                r.setStatus(s.status());
                r.setCreatedAt(inHours(Math.min(-2, s.hours() - 20)));
                return r;
            });
            if (s.donorOwner() < 0) {
                continue;
            }
            boolean done = s.status() == BloodRequestStatus.FULFILLED;
            store.findOne(BloodDonorProfile.class, key("pet", people.pet(s.donorOwner(), 0))).ifPresent(donor ->
                    findOrCreate(t, BloodResponse.class, key("request", request, "donorProfile", donor), () -> {
                        BloodResponse r = new BloodResponse();
                        r.setRequest(request);
                        r.setDonorProfile(donor);
                        r.setMessage("We live close by and can come to the clinic.");
                        r.setStatus(done ? BloodResponseStatus.ACCEPTED : BloodResponseStatus.OFFERED);
                        r.setCreatedAt(inHours(Math.min(-1, s.hours() - 18)));
                        return r;
                    }));
        }
    }

    // ---------- Rescue ----------

    private record CaseSeed(int reporter, String species, SosUrgency condition, String text, int area, String address,
                            RescueStatus status, int volunteer, RescueResolution result, int hoursAgo) {}

    private static final List<CaseSeed> CASES = List.of(
            new CaseSeed(0, "Dog", SosUrgency.CRITICAL, "Street dog hit by a car. Breathing but not moving.", 0,
                    "Mirpur Road, near Dhanmondi 27", RescueStatus.OPEN, -1, null, 1),
            new CaseSeed(2, "Cat", SosUrgency.MEDIUM, "Three kittens in a drain, the mother is gone.", 3,
                    "Sector 7, Uttara, beside the park", RescueStatus.CLAIMED, 1, null, 6),
            new CaseSeed(4, "Dog", SosUrgency.HIGH, "Dog with a rope stuck deep in its neck.", 5,
                    "Road 17, Banani", RescueStatus.IN_PROGRESS, 2, null, 14),
            new CaseSeed(5, "Bird", SosUrgency.MEDIUM, "Kite with a broken wing on our roof.", 6,
                    "Block D, Bashundhara R/A", RescueStatus.RESOLVED, 0, RescueResolution.VET_TREATED, 60),
            new CaseSeed(7, "Cat", SosUrgency.MEDIUM, "Friendly cat, very thin, crying at every door.", 1,
                    "Road 130, Gulshan 1", RescueStatus.RESOLVED, 1, RescueResolution.FOSTER_PLACED, 100),
            new CaseSeed(3, "Dog", SosUrgency.HIGH, "Puppy locked behind a shop shutter since last night.", 4,
                    "Krishi Market, Mohammadpur", RescueStatus.RESOLVED, 0, RescueResolution.REUNITED_WITH_OWNER, 150));

    private void rescue(Tally t) {
        for (CaseSeed s : CASES) {
            User reporter = people.owner(s.reporter());
            User helper = s.volunteer() < 0 || s.volunteer() >= people.volunteers().size() ? null
                    : people.volunteers().get(s.volunteer());
            if (s.volunteer() >= 0 && helper == null) {
                continue;
            }
            Area a = area(s.area());
            Instant at = hoursAgo(s.hoursAgo());
            RescueCase c = findOrCreate(t, RescueCase.class, key("reporter", reporter, "description", s.text()), () -> {
                RescueCase r = new RescueCase();
                r.setReporter(reporter);
                r.setSource(RescueSource.STRAY_REPORT);
                r.setSpecies(s.species());
                r.setDescription(s.text());
                r.setCondition(s.condition());
                r.setAddress(s.address() + ", Dhaka");
                r.setLatitude(a.lat());
                r.setLongitude(a.lng());
                r.setStatus(s.status());
                r.setResolution(s.result());
                r.setCreatedAt(at);
                if (helper != null) {
                    r.setClaimedBy(helper);
                    r.setClaimedAt(at.plus(Duration.ofMinutes(25)));
                }
                return r;
            });
            if (helper == null) {
                continue;
            }
            update(t, c, helper, "I am on my way with a carrier and water.", RescueStatus.CLAIMED,
                    at.plus(Duration.ofMinutes(25)));
            if (s.status() != RescueStatus.CLAIMED) {
                update(t, c, helper, "Safe in the car now. We are going to the clinic.", RescueStatus.IN_PROGRESS,
                        at.plus(Duration.ofMinutes(70)));
            }
            if (s.status() == RescueStatus.RESOLVED) {
                update(t, c, helper, "Good news: treated, fed and resting. Thank you for calling.",
                        RescueStatus.RESOLVED, at.plus(Duration.ofHours(5)));
            }
        }
        for (int i = 0; i < people.volunteers().size(); i++) {
            User volunteer = people.volunteers().get(i);
            User owner = people.owner(i);
            Pet pet = people.pet(i, 0);
            Area a = area(i);
            boolean shared = i != 1;
            findOrCreate(t, PetRescueConsent.class, key("petId", pet.getId()), () -> {
                PetRescueConsent p = new PetRescueConsent();
                p.setPetId(pet.getId());
                p.setOwner(owner);
                p.setShareMedicalWithVolunteers(shared);
                return p;
            });
            findOrCreate(t, RescueAccessLog.class, key("volunteer", volunteer, "petId", pet.getId()), () -> {
                RescueAccessLog l = new RescueAccessLog();
                l.setVolunteer(volunteer);
                l.setPetId(pet.getId());
                l.setTagCode(pet.getTagCode());
                l.setLatitude(a.lat());
                l.setLongitude(a.lng());
                l.setMedicalShown(shared);
                l.setCreatedAt(hoursAgo(9));
                return l;
            });
            int solved = (int) store.count(RescueCase.class, key("claimedBy", volunteer, "status", RescueStatus.RESOLVED));
            store.findOne(VolunteerProfile.class, key("user", volunteer)).ifPresent(p -> {
                if (p.getRescuesCompleted() < solved) {
                    p.setRescuesCompleted(solved);
                    store.save(p);
                }
            });
        }
    }

    private void update(Tally t, RescueCase c, User author, String text, RescueStatus after, Instant at) {
        findOrCreate(t, RescueUpdate.class, key("rescueCase", c, "text", text), () -> {
            RescueUpdate u = new RescueUpdate();
            u.setRescueCase(c);
            u.setAuthor(author);
            u.setText(text);
            u.setStatusAfter(after);
            u.setCreatedAt(at);
            return u;
        });
    }

    // ---------- Foster care ----------

    private record FosterSeed(int poster, String species, String animal, String care, int days, String area,
                              FosterStatus status, int volunteer, int daysAgo) {}

    private static final List<FosterSeed> FOSTER = List.of(
            new FosterSeed(2, "Cat", "Three kittens, about five weeks old. All eat wet food.",
                    "Feed four times a day and keep them warm.", 21, "Uttara", FosterStatus.OPEN, 1, 1),
            new FosterSeed(4, "Dog", "Young brown dog healing from a neck wound.", "Clean the wound once a day.", 14,
                    "Banani", FosterStatus.OPEN, 1, 1),
            new FosterSeed(7, "Cat", "Thin ginger cat who loves people.", "Small meals and a quiet corner.", 10,
                    "Gulshan", FosterStatus.MATCHED, 1, 4),
            new FosterSeed(0, "Dog", "Puppy found beside our building, two months old.", "Puppy food and short walks.",
                    14, "Dhanmondi", FosterStatus.COMPLETED, 1, 25),
            new FosterSeed(6, "Rabbit", "White rabbit left in a box at the market.", "Hay, water and a safe room.", 12,
                    "Khilgaon", FosterStatus.OPEN, -1, 2),
            new FosterSeed(3, "Dog", "Old street dog who cannot sleep outside in the rain.", "A dry place and soft food.",
                    30, "Mohammadpur", FosterStatus.OPEN, -1, 3));

    private void foster(Tally t) {
        for (FosterSeed s : FOSTER) {
            User poster = people.owner(s.poster());
            User volunteer = s.volunteer() < 0 || s.volunteer() >= people.volunteers().size() ? null
                    : people.volunteers().get(s.volunteer());
            boolean matched = volunteer != null
                    && (s.status() == FosterStatus.MATCHED || s.status() == FosterStatus.COMPLETED);
            FosterRequest request = findOrCreate(t, FosterRequest.class,
                    key("poster", poster, "animalDescription", s.animal()), () -> {
                        FosterRequest f = new FosterRequest();
                        f.setPoster(poster);
                        f.setSpecies(s.species());
                        f.setAnimalDescription(s.animal());
                        f.setCareNeeded(s.care());
                        f.setEstimatedDays(s.days());
                        f.setCity("Dhaka");
                        f.setArea(s.area());
                        f.setStatus(matched ? s.status() : FosterStatus.OPEN);
                        f.setMatchedVolunteer(matched ? volunteer : null);
                        f.setCreatedAt(daysAgo(s.daysAgo()));
                        return f;
                    });
            if (volunteer != null) {
                findOrCreate(t, FosterOffer.class, key("fosterRequest", request, "volunteer", volunteer), () -> {
                    FosterOffer o = new FosterOffer();
                    o.setFosterRequest(request);
                    o.setVolunteer(volunteer);
                    o.setMessage("I have a spare room and can start today.");
                    o.setStatus(matched ? FosterOfferStatus.ACCEPTED : FosterOfferStatus.OFFERED);
                    o.setCreatedAt(daysAgo(s.daysAgo()).plus(Duration.ofHours(4)));
                    return o;
                });
            }
        }
    }
}
