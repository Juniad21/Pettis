// Demo rows about pets: scans, vaccines, health, lost pets and SOS.
// Feature: Demo data.
package com.pettis.demo;

import com.pettis.assistant.model.ChatMessage;
import com.pettis.assistant.model.ChatRole;
import com.pettis.auth.model.User;
import com.pettis.demo.DemoContent.Area;
import com.pettis.demo.DemoContent.ChatTurn;
import com.pettis.demo.DemoContent.HealthSeed;
import com.pettis.demo.DemoContent.VaccineSeed;
import com.pettis.demo.DemoDataSeeder.Tally;
import com.pettis.education.model.EducationBookmark;
import com.pettis.education.model.EducationResource;
import com.pettis.healthrecords.model.HealthRecord;
import com.pettis.lostfound.model.LostFoundResolvedReason;
import com.pettis.lostfound.model.PetReport;
import com.pettis.lostfound.model.PetReportGender;
import com.pettis.lostfound.model.PetReportSize;
import com.pettis.lostfound.model.PetReportStatus;
import com.pettis.lostfound.model.PetReportType;
import com.pettis.lostfound.model.PetSighting;
import com.pettis.messaging.model.UserPresence;
import com.pettis.nearby.model.NearbySamplePlace;
import com.pettis.nearby.model.NearbySavedPlace;
import com.pettis.nearby.service.NearbyPlaceService;
import com.pettis.nearby.service.NearbySampleData;
import com.pettis.notifications.model.NotificationType;
import com.pettis.notifications.model.UserNotification;
import com.pettis.petid.model.AlertStatus;
import com.pettis.petid.model.Pet;
import com.pettis.petid.model.ScanAlert;
import com.pettis.sos.model.SosAssistanceType;
import com.pettis.sos.model.SosOffer;
import com.pettis.sos.model.SosOfferStatus;
import com.pettis.sos.model.SosRequest;
import com.pettis.sos.model.SosStatus;
import com.pettis.sos.model.SosUrgency;
import com.pettis.sos.service.SosPrivacy;
import com.pettis.vaccinations.model.Vaccination;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

/**
 * Demo rows about the pets themselves: tag scans, vaccinations, health records, lost and found, SOS, saved guides,
 * saved places, AI questions and notifications.
 */
class DemoCareSteps extends DemoSeedSteps {

    DemoCareSteps(DemoSeedStore store, People people, Instant now, LocalDate today) {
        super(store, people, now, today);
    }

    void run(BiConsumer<String, Consumer<Tally>> step) {
        step.accept("Tag scans", this::scans);
        step.accept("Vaccinations", this::vaccinations);
        step.accept("Health records", this::health);
        step.accept("Lost and found", this::lostFound);
        step.accept("SOS requests and offers", this::sos);
        step.accept("Saved guides and places", this::saved);
        step.accept("AI questions", this::assistant);
        step.accept("Notifications and presence", this::notifications);
    }

    private static Area area(int i) {
        return DemoContent.AREAS.get(i % DemoContent.AREAS.size());
    }

    private void scans(Tally t) {
        for (int i = 0; i < people.owners().size(); i++) {
            Pet pet = people.pet(i, 0);
            for (int k = 0; k < 2; k++) {
                Area a = area(i + k);
                int index = i * 2 + k;
                String agent = DemoDataSeeder.DEMO_SCAN_AGENT + a.name();
                findOrCreate(t, ScanAlert.class, key("pet", pet, "userAgent", agent), () -> {
                    ScanAlert s = new ScanAlert();
                    s.setPet(pet);
                    s.setScannedAt(hoursAgo(2 + index * 9L));
                    s.setLatitude(a.lat());
                    s.setLongitude(a.lng());
                    s.setStatus(index % 3 == 0 ? AlertStatus.NEW : index % 3 == 1 ? AlertStatus.SEEN : AlertStatus.RESOLVED);
                    s.setNotified(false);
                    s.setUserAgent(agent);
                    return s;
                });
            }
        }
    }

    private void vaccinations(Tally t) {
        for (List<Pet> own : people.pets()) {
            for (Pet pet : own) {
                for (VaccineSeed s : DemoContent.vaccinesFor(pet.getSpecies())) {
                    findOrCreate(t, Vaccination.class, key("pet", pet, "vaccineName", s.name()), () -> {
                        Vaccination v = new Vaccination();
                        v.setPet(pet);
                        v.setVaccineName(s.name());
                        v.setVaccinatedOn(today.minusDays(s.givenDaysAgo()));
                        v.setNextDueOn(s.dueInDays() == null ? null : today.plusDays(s.dueInDays()));
                        v.setNotes(s.notes());
                        v.setReminderEnabled(false);
                        v.setReminderDaysBefore(7);
                        return v;
                    });
                }
            }
        }
    }

    private void health(Tally t) {
        for (List<Pet> own : people.pets()) {
            for (Pet pet : own) {
                for (HealthSeed s : DemoContent.healthFor(pet.getSpecies(), "Puchi".equals(pet.getName()))) {
                    findOrCreate(t, HealthRecord.class, key("pet", pet, "title", s.title()), () -> {
                        HealthRecord r = new HealthRecord();
                        r.setPet(pet);
                        r.setType(s.type());
                        r.setTitle(s.title());
                        r.setRecordDate(today.minusDays(s.daysAgo()));
                        r.setDetails(s.details());
                        r.setSeverity(s.severity());
                        r.setDiagnosis(s.diagnosis());
                        r.setTreatment(s.treatment());
                        r.setMedication(s.medication());
                        r.setFollowUpDate(s.followUpInDays() == null ? null : today.plusDays(s.followUpInDays()));
                        r.setFollowUpDone(false);
                        return r;
                    });
                }
            }
        }
    }

    // ---------- Lost and found ----------

    /** pet -1: a found animal that is not one of the reporter's own pets. */
    private record LostSeed(int owner, int pet, String species, String breed, String color, PetReportSize size,
                            String text, String marks, int area, String place, int daysAgo, boolean solved) {}

    private static final List<LostSeed> LOST = List.of(
            new LostSeed(0, 0, null, null, "Light brown", PetReportSize.MEDIUM,
                    "Ran off when a truck honked near the gate. Comes when you call Shera.", "Green collar with a tag", 0,
                    "Dhanmondi 27, near the school", 1, false),
            new LostSeed(3, -1, "Dog", "Deshi mix", "Light brown", PetReportSize.MEDIUM,
                    "Scared light brown dog with a green collar resting beside our shop.", "Green collar", 0,
                    "Dhanmondi 28, beside the pharmacy", 1, false),
            new LostSeed(2, 0, null, null, "Grey and white", PetReportSize.SMALL,
                    "Minu slipped out during a delivery. She hides under cars.", "Long coat, one white paw", 3,
                    "Uttara Sector 4, Road 12", 2, false),
            new LostSeed(5, -1, "Cat", "Persian mix", "Grey and white", PetReportSize.SMALL,
                    "Long-haired cat meowing on our stairs. Eating well and safe with us.", "One white paw", 3,
                    "Uttara Sector 6", 1, false),
            new LostSeed(6, 0, null, null, "Green", PetReportSize.SMALL,
                    "Mithu flew from the balcony. He says his own name.", "Red ring on the beak", 4,
                    "Khilgaon, Block C", 3, false),
            new LostSeed(1, -1, "Rabbit", "Dutch", "Black and white", PetReportSize.SMALL,
                    "Found a tame rabbit in the park near the swings.", "Black ears", 2, "Mirpur 2, the park", 4, false),
            new LostSeed(7, 1, null, null, "Black and white", PetReportSize.SMALL,
                    "Oreo was lost for a night and came home for breakfast.", "White nose", 1,
                    "Gulshan 1, Road 130", 8, true),
            new LostSeed(4, 0, null, null, "Golden", PetReportSize.LARGE,
                    "Bella followed another dog from the lake walk. A kind family kept her safe.", "Blue harness", 5,
                    "Banani Lake walkway", 12, true));

    private void lostFound(Tally t) {
        for (LostSeed s : LOST) {
            User reporter = people.owner(s.owner());
            Pet pet = s.pet() < 0 ? null : people.pet(s.owner(), s.pet());
            Area a = area(s.area());
            PetReport report = findOrCreate(t, PetReport.class, key("reporter", reporter, "description", s.text()), () -> {
                PetReport r = new PetReport();
                r.setReporter(reporter);
                r.setType(pet == null ? PetReportType.FOUND : PetReportType.MISSING);
                r.setPetId(pet == null ? null : pet.getId());
                r.setPetName(pet == null ? null : pet.getName());
                r.setSpecies(pet == null ? s.species() : pet.getSpecies());
                r.setBreed(pet == null ? s.breed() : pet.getBreed());
                r.setColor(s.color());
                r.setSizeLabel(s.size());
                r.setGender(PetReportGender.UNKNOWN);
                r.setDescription(s.text());
                r.setDistinguishingMarks(s.marks());
                r.setEventDate(today.minusDays(s.daysAgo()));
                r.setLocationText(s.place() + ", Dhaka");
                r.setLatitude(a.lat());
                r.setLongitude(a.lng());
                r.setContactName(reporter.getFullName());
                r.setContactPhone(reporter.getPhone() == null ? DemoContent.DEMO_PHONE : reporter.getPhone());
                if (s.solved()) {
                    r.setStatus(PetReportStatus.RESOLVED);
                    r.setResolvedAt(daysAgo(Math.max(1, s.daysAgo() - 2L)));
                    r.setResolvedReason(LostFoundResolvedReason.FOUND_OTHER_WAY);
                    r.setResolvedNote("Home again. Thank you to everyone who looked!");
                }
                return r;
            });
            if (pet == null || s.solved()) {
                continue;
            }
            String message = "I think I saw " + pet.getName() + " near here about an hour ago.";
            findOrCreate(t, PetSighting.class, key("reportId", report.getId(), "message", message), () -> {
                PetSighting x = new PetSighting();
                x.setPetId(pet.getId());
                x.setReportId(report.getId());
                x.setTagCode(pet.getTagCode());
                x.setFinderName("A kind neighbour");
                x.setMessage(message);
                x.setLatitude(a.lat() + 0.003);
                x.setLongitude(a.lng() + 0.002);
                x.setLocationText("Close to " + s.place());
                x.setCreatedAt(hoursAgo(5 + s.owner()));
                return x;
            });
        }
    }

    // ---------- SOS ----------

    private record SosSeed(int owner, int pet, SosAssistanceType type, SosUrgency urgency, String text, int area,
                           String address, String landmark, SosStatus status, int helper, String offer, int hoursAgo) {}

    private static final List<SosSeed> SOS = List.of(
            new SosSeed(1, 0, SosAssistanceType.EMERGENCY_VET, SosUrgency.CRITICAL,
                    "Tommy ate something in the park and cannot stand up. We need a vet who is open now.", 2,
                    "Section 10, Mirpur, Dhaka", "Near the roundabout", SosStatus.OPEN, 3,
                    "A clinic in Section 11 is open. I can meet you there.", 1),
            new SosSeed(5, 0, SosAssistanceType.RESCUE_OR_TRANSPORT, SosUrgency.HIGH,
                    "Leo is stuck on the third-floor ledge and will not move.", 6,
                    "Block D, Bashundhara R/A, Dhaka", "Opposite the mosque", SosStatus.OPEN, 7,
                    "I have a long net and a ladder. On my way.", 2),
            new SosSeed(6, 1, SosAssistanceType.EMERGENCY_VET, SosUrgency.HIGH,
                    "Chini has not eaten since last night and sits in a corner.", 4, "Khilgaon, Dhaka",
                    "Behind the kitchen market", SosStatus.ACKNOWLEDGED, 2,
                    "I keep rabbits too. I can bring critical care food and drive you.", 5),
            new SosSeed(3, 0, SosAssistanceType.INJURY_FIRST_AID, SosUrgency.HIGH,
                    "A bike hit Laalu's back leg. He can stand but he cries.", 4, "Mohammadpur, Dhaka",
                    "Near the bus stand", SosStatus.ACKNOWLEDGED, 0, "I have a first-aid kit, ten minutes away.", 8),
            new SosSeed(4, 1, SosAssistanceType.POISONING, SosUrgency.CRITICAL,
                    "Tulu chewed a houseplant and is drooling.", 5, "Road 11, Banani, Dhaka", "Next to the bakery",
                    SosStatus.RESOLVED, 7, "My neighbour is a vet. Bring Tulu to Road 12.", 30),
            new SosSeed(0, 1, SosAssistanceType.RESCUE_OR_TRANSPORT, SosUrgency.MEDIUM,
                    "Puchi needs a ride to the clinic. No ride app will take a cat today.", 0,
                    "Road 5, Dhanmondi, Dhaka", "Lake side", SosStatus.RESOLVED, 1,
                    "I have a car and a carrier. See you in 20 minutes.", 50));

    private void sos(Tally t) {
        for (SosSeed s : SOS) {
            User owner = people.owner(s.owner());
            User helper = people.owner(s.helper());
            Pet pet = people.pet(s.owner(), s.pet());
            Area a = area(s.area());
            boolean accepted = s.status() != SosStatus.OPEN;
            SosRequest request = findOrCreate(t, SosRequest.class, key("owner", owner, "description", s.text()), () -> {
                SosRequest r = new SosRequest();
                r.setOwner(owner);
                r.setPet(pet);
                r.setPetName(pet.getName());
                r.setSpecies(pet.getSpecies());
                r.setBreed(pet.getBreed());
                r.setAgeYears(pet.getAgeYears());
                r.setAssistanceType(s.type());
                r.setUrgency(s.urgency());
                r.setDescription(s.text());
                r.setIncidentAddress(s.address());
                r.setLatitude(a.lat());
                r.setLongitude(a.lng());
                r.setLandmark(s.landmark());
                r.setContactPhone(owner.getPhone() == null ? DemoContent.DEMO_PHONE : owner.getPhone());
                r.setContactName(owner.getFullName());
                r.setStatus(s.status());
                r.setApproxArea(SosPrivacy.approximateArea(s.address()));
                r.setCreatedAt(hoursAgo(s.hoursAgo()));
                if (accepted) {
                    r.setRespondingUser(helper);
                    r.setAcceptedAt(hoursAgo(s.hoursAgo()).plus(Duration.ofMinutes(12)));
                }
                if (s.status() == SosStatus.RESOLVED) {
                    r.setResolvedAt(hoursAgo(s.hoursAgo() - 2L));
                    r.setThankYouNote("Thank you for coming so fast. All is well now!");
                }
                return r;
            });
            findOrCreate(t, SosOffer.class, key("sosRequest", request, "helper", helper), () -> {
                SosOffer o = new SosOffer();
                o.setSosRequest(request);
                o.setHelper(helper);
                o.setMessage(s.offer());
                o.setEtaMinutes(10 + 5 * (s.helper() % 4));
                o.setStatus(accepted ? SosOfferStatus.ACCEPTED : SosOfferStatus.PENDING);
                o.setCreatedAt(hoursAgo(s.hoursAgo()).plus(Duration.ofMinutes(6)));
                return o;
            });
        }
    }

    // ---------- Saved guides and places, AI questions, notifications ----------

    private void saved(Tally t) {
        for (int i = 0; i < people.owners().size(); i++) {
            User u = people.owner(i);
            String title = DemoContent.RESOURCES.get(i % DemoContent.RESOURCES.size()).title();
            store.findOne(EducationResource.class, key("title", title)).ifPresent(r ->
                    findOrCreate(t, EducationBookmark.class, key("user", u, "resourceId", r.getId()), () -> {
                        EducationBookmark b = new EducationBookmark();
                        b.setUser(u);
                        b.setResourceId(r.getId());
                        return b;
                    }));
            String place = NearbySampleData.ENTRIES.get(i % NearbySampleData.ENTRIES.size()).name();
            store.findOne(NearbySamplePlace.class, key("name", place)).ifPresent(p -> {
                String placeId = NearbyPlaceService.SAMPLE_PREFIX + p.getId();
                findOrCreate(t, NearbySavedPlace.class, key("user", u, "placeId", placeId), () -> {
                    NearbySavedPlace s = new NearbySavedPlace();
                    s.setUser(u);
                    s.setPlaceId(placeId);
                    s.setName(p.getName());
                    s.setCategory(p.getCategory());
                    return s;
                });
            });
        }
    }

    private void assistant(Tally t) {
        for (int i = 0; i < 6; i++) {
            User u = people.owner(i);
            Pet pet = people.pet(i, 0);
            for (ChatTurn turn : DemoContent.ASSISTANT_CHATS.get(i % DemoContent.ASSISTANT_CHATS.size())) {
                findOrCreate(t, ChatMessage.class, key("user", u, "content", turn.question()),
                        () -> DemoDataSeeder.chatMessage(u, ChatRole.USER, turn.question(), pet));
                findOrCreate(t, ChatMessage.class, key("user", u, "content", turn.answer()),
                        () -> DemoDataSeeder.chatMessage(u, ChatRole.ASSISTANT, turn.answer(), pet));
            }
        }
    }

    private void notifications(Tally t) {
        for (int i = 0; i < people.owners().size(); i++) {
            User u = people.owner(i);
            Pet pet = people.pet(i, 0);
            int index = i;
            findOrCreate(t, UserNotification.class, key("user", u, "title", pet.getName() + "'s tag was scanned"),
                    () -> notification(u, NotificationType.PET_SCANNED, pet.getName() + "'s tag was scanned",
                            "Someone opened the tag page near " + area(index).name() + ".", "/dashboard", 2 + index, false));
            findOrCreate(t, UserNotification.class, key("user", u, "title", "Welcome to Pettis"),
                    () -> notification(u, NotificationType.WELCOME, "Welcome to Pettis",
                            "Add your pets, print their tags and say hello in a community.", "/dashboard", 70 + index, true));
            findOrCreate(t, UserPresence.class, key("userId", u.getId()), () -> {
                UserPresence p = new UserPresence();
                p.setUserId(u.getId());
                p.setOnline(false);
                p.setLastSeenAt(now.minus(Duration.ofMinutes(10 + 35L * index)));
                return p;
            });
        }
    }

    private UserNotification notification(User u, NotificationType type, String title, String body, String link,
                                          long hours, boolean read) {
        UserNotification n = new UserNotification();
        n.setUser(u);
        n.setType(type);
        n.setTitle(title);
        n.setBody(body);
        n.setLink(link);
        n.setCount(1);
        n.setCreatedAt(hoursAgo(hours));
        n.setReadAt(read ? hoursAgo(hours - 1) : null);
        return n;
    }
}
