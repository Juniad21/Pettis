package com.pettis;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.pettis.common.exception.ApiException;
import com.pettis.common.ratelimit.SosOfferRateLimiter;
import com.pettis.sos.dto.SosBoardDtos.CreateOfferRequest;
import com.pettis.sos.dto.SosBoardDtos.MyOfferItem;
import com.pettis.sos.dto.SosBoardDtos.SosBoardDetail;
import com.pettis.sos.dto.SosBoardDtos.SosBoardItem;
import com.pettis.sos.dto.SosBoardDtos.SosBoardPage;
import com.pettis.sos.dto.SosBoardDtos.SosOfferView;
import com.pettis.sos.dto.SosBoardDtos.ThankYouRequest;
import com.pettis.sos.dto.SosDtos.CreateSosRequest;
import com.pettis.sos.dto.SosDtos.SosResponse;
import com.pettis.sos.dto.SosDtos.SosStatusUpdateRequest;
import com.pettis.sos.model.SosAssistanceType;
import com.pettis.sos.model.SosOfferStatus;
import com.pettis.sos.model.SosRequest;
import com.pettis.sos.model.SosStatus;
import com.pettis.sos.model.SosUrgency;
import com.pettis.sos.service.SosBoardService;
import com.pettis.sos.service.SosPrivacy;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

/** Community SOS board unit tests - plain JUnit with the in-memory SosFakes, no Spring, no database. */
class SosBoardUnitTests {

    private static final String ADDRESS = "House 12, Road 5, Dhanmondi, Dhaka";
    private static final String PHONE = "01711-555666";
    private static final String LANDMARK = "Opposite the blue mosque";
    private static final ObjectMapper JSON = new ObjectMapper().findAndRegisterModules()
            .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);

    // ---------- privacy ----------

    @Test
    void boardItemNeverContainsPhoneAddressLandmarkOrExactCoordinates() throws Exception {
        SosFakes f = new SosFakes();
        aliceSos(f, SosUrgency.CRITICAL);

        SosBoardPage page = f.board.board(f.bob, null, null, null, null, null, null);
        assertEquals(1, page.items().size());
        SosBoardItem item = page.items().get(0);
        assertEquals("Dhanmondi, Dhaka", item.area());
        assertEquals("Alice", item.ownerFirstName(), "first name only");
        assertEquals(23.75, item.approxLatitude());
        assertEquals(90.37, item.approxLongitude());

        String json = JSON.writeValueAsString(page);
        for (String secret : List.of(PHONE, "01711", "House 12", "Road 5", LANDMARK, "Rahman", "user1@example.com",
                "23.7461", "90.3742", "contactPhone", "contactName", "incidentAddress", "landmark")) {
            assertFalse(json.contains(secret), "board JSON leaks " + secret + ": " + json);
        }
    }

    @Test
    void boardDetailForAStrangerHasNoContact() throws Exception {
        SosFakes f = new SosFakes();
        Long id = aliceSos(f, SosUrgency.HIGH);
        SosBoardDetail d = f.board.detail(f.bob, id);
        assertEquals(SosBoardService.ROLE_VIEWER, d.viewerRole());
        assertNull(d.contact());
        assertTrue(d.canOffer());
        String json = JSON.writeValueAsString(d);
        for (String secret : List.of(PHONE, "House 12", "Road 5", LANDMARK, "23.7461")) {
            assertFalse(json.contains(secret), "detail JSON leaks " + secret);
        }
        assertTrue(d.firstAidTip().startsWith("General guidance only"));
    }

    @Test
    void approximateAreaKeepsOnlyTheLastPartsWithoutNumbers() {
        assertEquals("Dhanmondi, Dhaka", SosPrivacy.approximateArea("House 12, Road 5, Dhanmondi, Dhaka"));
        assertEquals("Dhaka", SosPrivacy.approximateArea("Mirpur 10, Dhaka"), "two parts: only the last");
        assertEquals("Dhaka", SosPrivacy.approximateArea("Dhanmondi Lake, Road 8 side, Dhaka"));
        assertEquals("Banani", SosPrivacy.approximateArea("Banani"));
        assertEquals(SosPrivacy.AREA_HIDDEN, SosPrivacy.approximateArea("12 Elm Street"));
        assertEquals(SosPrivacy.AREA_HIDDEN, SosPrivacy.approximateArea("Flat 4B, Dhaka-1205"));
        assertEquals(SosPrivacy.AREA_HIDDEN, SosPrivacy.approximateArea("  ,  "));
        assertEquals(SosPrivacy.AREA_HIDDEN, SosPrivacy.approximateArea(null));
        assertEquals("Gulshan, Dhaka", SosPrivacy.approximateArea("Flat 4B\nRoad 7\nGulshan\nDhaka"));
    }

    @Test
    void coordinatesAreRoundedToTwoDecimals() {
        assertEquals(23.75, SosPrivacy.roundCoordinate(23.7461));
        assertEquals(-0.12, SosPrivacy.roundCoordinate(-0.1249));
        assertNull(SosPrivacy.roundCoordinate(null));
    }

    @Test
    void searchMatchesTheAreaButNotTheExactAddress() {
        SosFakes f = new SosFakes();
        aliceSos(f, SosUrgency.HIGH);
        assertEquals(1, f.board.board(f.bob, null, null, null, "dhanmondi", null, null).items().size());
        assertTrue(f.board.board(f.bob, null, null, null, "House 12", null, null).items().isEmpty(),
                "searching the exact address must not find the request");
        assertTrue(f.board.board(f.bob, null, null, null, "100%", null, null).items().isEmpty());
    }

    @Test
    void likePatternEscapesWildcards() {
        assertEquals("%", SosBoardService.likePattern("  "));
        assertEquals("%dhaka%", SosBoardService.likePattern(" Dhaka "));
        assertEquals("%50\\%\\_off%", SosBoardService.likePattern("50%_off"));
    }

    // ---------- who sees what on the board ----------

    @Test
    void ownRequestsAreNotOnTheBoard() {
        SosFakes f = new SosFakes();
        aliceSos(f, SosUrgency.HIGH);
        assertTrue(f.board.board(f.alice, null, null, null, null, null, null).items().isEmpty());
        assertEquals(1, f.board.board(f.carol, null, null, null, null, null, null).items().size());
    }

    @Test
    void boardIsMostUrgentFirstThenNewest() {
        SosFakes f = new SosFakes();
        Long medium = aliceSos(f, SosUrgency.MEDIUM);
        Long critical = aliceSos(f, SosUrgency.CRITICAL);
        Long high = aliceSos(f, SosUrgency.HIGH);
        Long bobCritical = bobSos(f, SosUrgency.CRITICAL);
        assertEquals(List.of(bobCritical, critical, high, medium),
                f.board.board(f.carol, null, null, null, null, null, null).items().stream()
                        .map(SosBoardItem::id).toList());
    }

    @Test
    void boardFiltersAndPaging() {
        SosFakes f = new SosFakes();
        aliceSos(f, SosUrgency.CRITICAL);
        Long high = aliceSos(f, SosUrgency.HIGH);
        assertEquals(List.of(high), f.board.board(f.carol, null, SosUrgency.HIGH, null, null, null, null).items()
                .stream().map(SosBoardItem::id).toList());
        assertTrue(f.board.board(f.carol, SosAssistanceType.RESCUE_OR_TRANSPORT, null, null, null, null, null)
                .items().isEmpty());
        SosBoardPage first = f.board.board(f.carol, null, null, null, null, 0, 1);
        assertEquals(1, first.items().size());
        assertEquals(2, first.totalElements());
        assertEquals(2, first.totalPages());
    }

    @Test
    void boardRejectsClosedStatusFilterAndBadPaging() {
        SosFakes f = new SosFakes();
        assertEquals(HttpStatus.BAD_REQUEST, assertThrows(ApiException.class,
                () -> f.board.board(f.bob, null, null, SosStatus.RESOLVED, null, null, null)).getStatus());
        assertEquals(HttpStatus.BAD_REQUEST, assertThrows(ApiException.class,
                () -> f.board.board(f.bob, null, null, null, null, -1, null)).getStatus());
        assertEquals(HttpStatus.BAD_REQUEST, assertThrows(ApiException.class,
                () -> f.board.board(f.bob, null, null, null, null, 0, 51)).getStatus());
    }

    @Test
    void openRequestsOlderThan48HoursLeaveTheBoardButAreNotDeleted() {
        SosFakes f = new SosFakes();
        Long id = aliceSos(f, SosUrgency.CRITICAL);
        f.advance(Duration.ofHours(47));
        assertEquals(1, f.board.board(f.bob, null, null, null, null, null, null).items().size());

        f.advance(Duration.ofHours(2)); // now 49 hours old
        assertTrue(f.board.board(f.bob, null, null, null, null, null, null).items().isEmpty());
        assertNotFound(() -> f.board.detail(f.bob, id));
        assertNotFound(() -> f.board.offer(f.bob, id, offer("Coming")));
        assertEquals(SosStatus.OPEN, f.find(id).getStatus(), "data kept");
        assertEquals(1, f.sosService.list(f.alice, null).size(), "still in the owner's list");
    }

    @Test
    void isOnBoardRule() {
        Instant now = Instant.parse("2026-12-06T10:00:00Z");
        SosRequest s = new SosRequest();
        s.setStatus(SosStatus.OPEN);
        s.setCreatedAt(now.minus(Duration.ofHours(48)));
        assertTrue(SosBoardService.isOnBoard(s, now), "exactly 48 hours is still shown");
        s.setCreatedAt(now.minus(Duration.ofHours(48)).minusSeconds(1));
        assertFalse(SosBoardService.isOnBoard(s, now));
        s.setStatus(SosStatus.ACKNOWLEDGED);
        assertTrue(SosBoardService.isOnBoard(s, now), "acknowledged requests stay on the board");
        s.setStatus(SosStatus.RESOLVED);
        assertFalse(SosBoardService.isOnBoard(s, now));
        s.setStatus(SosStatus.CANCELLED);
        assertFalse(SosBoardService.isOnBoard(s, now));
    }

    @Test
    void resolvedOrCancelledRequestsLeaveTheBoard() {
        SosFakes f = new SosFakes();
        Long a = aliceSos(f, SosUrgency.HIGH);
        Long b = aliceSos(f, SosUrgency.HIGH);
        f.sosService.changeStatus(f.alice, a, new SosStatusUpdateRequest(SosStatus.RESOLVED, null));
        f.sosService.changeStatus(f.alice, b, new SosStatusUpdateRequest(SosStatus.CANCELLED, null));
        assertTrue(f.board.board(f.bob, null, null, null, null, null, null).items().isEmpty());
        assertNotFound(() -> f.board.detail(f.bob, a));
    }

    // ---------- offers ----------

    @Test
    void cannotOfferOnYourOwnRequest() {
        SosFakes f = new SosFakes();
        Long id = aliceSos(f, SosUrgency.HIGH);
        ApiException ex = assertThrows(ApiException.class, () -> f.board.offer(f.alice, id, offer("Me")));
        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatus());
        assertEquals("You cannot offer help on your own SOS request", ex.getMessage());
        assertTrue(f.offers.isEmpty());
    }

    @Test
    void offerIsSavedAndTheOwnerIsNotifiedWithoutPersonalDetails() {
        SosFakes f = new SosFakes();
        Long id = aliceSos(f, SosUrgency.HIGH);
        MyOfferItem made = f.board.offer(f.bob, id, new CreateOfferRequest("  I have a car  ", 15));
        assertEquals(SosOfferStatus.PENDING, made.offer().status());
        assertEquals("Bob", made.offer().helperFirstName());
        assertEquals("I have a car", made.offer().message());
        assertEquals(15, made.offer().etaMinutes());
        assertTrue(made.request().offeredByMe());
        assertEquals(1, made.request().offersCount());

        String last = f.sent.get(f.sent.size() - 1);
        assertTrue(last.startsWith("alice-topic|Pettis: help offered|Bob offered"), last);
        assertTrue(last.endsWith("http://localhost:3000/sos/" + id), last);
        assertFalse(last.contains("Karim"), "helper's surname is not sent");
    }

    @Test
    void offerWithAnEmptyBodyIsAllowed() {
        SosFakes f = new SosFakes();
        Long id = aliceSos(f, SosUrgency.HIGH);
        assertNull(f.board.offer(f.bob, id, null).offer().message());
    }

    @Test
    void oneActiveOfferPerHelperPerRequest() {
        SosFakes f = new SosFakes();
        Long id = aliceSos(f, SosUrgency.HIGH);
        Long first = f.board.offer(f.bob, id, offer("A")).offer().id();
        ApiException ex = assertThrows(ApiException.class, () -> f.board.offer(f.bob, id, offer("B")));
        assertEquals(HttpStatus.CONFLICT, ex.getStatus());
        assertEquals(1, f.offers.size());

        // Several different users may offer while it is OPEN
        f.board.offer(f.carol, id, offer("C"));
        assertEquals(2, f.offers.size());

        // After withdrawing, the helper may offer again
        f.board.withdraw(f.bob, id, first);
        f.board.offer(f.bob, id, offer("Again"));
        assertEquals(3, f.offers.size());
        assertEquals(2, f.board.board(f.carol, null, null, null, null, null, null).items().get(0).offersCount(),
                "withdrawn offers are not counted");
    }

    @Test
    void offersOnlyWhileOpen() {
        SosFakes f = new SosFakes();
        Long id = aliceSos(f, SosUrgency.HIGH);
        f.sosService.changeStatus(f.alice, id, new SosStatusUpdateRequest(SosStatus.ACKNOWLEDGED, null));
        ApiException ex = assertThrows(ApiException.class, () -> f.board.offer(f.bob, id, offer("Late")));
        assertEquals(HttpStatus.CONFLICT, ex.getStatus());
        assertFalse(f.board.detail(f.bob, id).canOffer());
    }

    @Test
    void offerValidation() {
        Validator v = Validation.byDefaultProvider().configure()
                .messageInterpolator(new org.hibernate.validator.messageinterpolation.ParameterMessageInterpolator())
                .buildValidatorFactory().getValidator();
        assertTrue(v.validate(new CreateOfferRequest(null, null)).isEmpty());
        assertEquals(2, v.validate(new CreateOfferRequest("x".repeat(301), 0)).size());
        assertEquals(1, v.validate(new CreateOfferRequest("ok", 601)).size());
    }

    @Test
    void elevenOffersInAnHourAreRefused() {
        AtomicReference<Instant> now = new AtomicReference<>(Instant.parse("2026-12-06T10:00:00Z"));
        SosOfferRateLimiter limiter = new SosOfferRateLimiter(now::get, SosOfferRateLimiter.PER_HOUR);
        for (int i = 0; i < 10; i++) {
            limiter.check(7L);
        }
        ApiException ex = assertThrows(ApiException.class, () -> limiter.check(7L));
        assertEquals(HttpStatus.TOO_MANY_REQUESTS, ex.getStatus());
        assertTrue(limiter.tryAcquire(8L), "per user");
        now.set(now.get().plus(Duration.ofMinutes(61)));
        assertTrue(limiter.tryAcquire(7L), "the window slides");
    }

    @Test
    void theServiceAppliesTheOfferLimit() {
        SosFakes f = new SosFakes();
        // Requests saved straight into the fake store, so Alice's 3-active limit does not get in the way
        for (int i = 0; i < 11; i++) {
            aliceSos(f, SosUrgency.HIGH);
            f.requests.get(f.requests.size() - 1).setOwner(i % 2 == 0 ? f.alice : f.carol);
        }
        List<Long> ids = f.requests.stream().map(SosRequest::getId).toList();
        for (int i = 0; i < 10; i++) {
            f.board.offer(f.bob, ids.get(i), offer("go"));
        }
        ApiException ex = assertThrows(ApiException.class, () -> f.board.offer(f.bob, ids.get(10), offer("go")));
        assertEquals(HttpStatus.TOO_MANY_REQUESTS, ex.getStatus());
        assertEquals(10, f.offers.size());
    }

    // ---------- accept ----------

    @Test
    void acceptFlow() {
        SosFakes f = new SosFakes();
        Long id = aliceSos(f, SosUrgency.CRITICAL);
        Long bobOffer = f.board.offer(f.bob, id, new CreateOfferRequest("5 minutes away with a carrier", 5))
                .offer().id();
        Long carolOffer = f.board.offer(f.carol, id, offer("I can drive")).offer().id();

        SosResponse r = f.board.accept(f.alice, id, bobOffer);

        assertEquals(SosStatus.ACKNOWLEDGED, r.status());
        assertEquals("Bob", r.responderFirstName());
        assertEquals("5 minutes away with a carrier", r.acceptedOffer().message());
        assertEquals(5, r.acceptedOffer().etaMinutes());
        assertNotNull(r.acceptedAt());
        assertFalse(r.canAcceptOffers());
        assertEquals(SosOfferStatus.ACCEPTED, f.offer(bobOffer).getStatus());
        assertEquals(SosOfferStatus.DECLINED, f.offer(carolOffer).getStatus());
        assertEquals(f.bob.getId(), f.find(id).getRespondingUser().getId());
        assertEquals(2, r.offers().size());

        String last = f.sent.get(f.sent.size() - 1);
        assertTrue(last.startsWith("bob-topic|Pettis: your help was accepted|"), last);
        assertFalse(last.contains(PHONE) || last.contains("House 12"), "no address or phone in the push: " + last);

        // Acknowledged requests stay on the board, marked as help on the way, without new offers
        SosBoardItem item = f.board.board(f.carol, null, null, null, null, null, null).items().get(0);
        assertTrue(item.helpOnTheWay());
        assertEquals(1, item.offersCount());
    }

    @Test
    void onlyTheOwnerCanAccept() {
        SosFakes f = new SosFakes();
        Long id = aliceSos(f, SosUrgency.HIGH);
        Long bobOffer = f.board.offer(f.bob, id, offer("Here")).offer().id();
        assertNotFound(() -> f.board.accept(f.bob, id, bobOffer));
        assertNotFound(() -> f.board.accept(f.carol, id, bobOffer));
        assertEquals(SosStatus.OPEN, f.find(id).getStatus());
        assertEquals(SosOfferStatus.PENDING, f.offer(bobOffer).getStatus());
        assertNull(f.find(id).getRespondingUser());
    }

    @Test
    void acceptRules() {
        SosFakes f = new SosFakes();
        Long id = aliceSos(f, SosUrgency.HIGH);
        Long other = aliceSos(f, SosUrgency.HIGH);
        Long bobOffer = f.board.offer(f.bob, id, offer("Here")).offer().id();
        Long carolOffer = f.board.offer(f.carol, id, offer("Also here")).offer().id();

        assertNotFound(() -> f.board.accept(f.alice, other, bobOffer)); // offer of another request

        f.board.accept(f.alice, id, bobOffer);
        ApiException again = assertThrows(ApiException.class, () -> f.board.accept(f.alice, id, carolOffer));
        assertEquals(HttpStatus.CONFLICT, again.getStatus());
    }

    @Test
    void ownerCanStillAcceptAfterAcknowledgingByHand() {
        SosFakes f = new SosFakes();
        Long id = aliceSos(f, SosUrgency.HIGH);
        Long bobOffer = f.board.offer(f.bob, id, offer("Here")).offer().id();
        f.sosService.changeStatus(f.alice, id, new SosStatusUpdateRequest(SosStatus.ACKNOWLEDGED, null));
        assertEquals(SosStatus.ACKNOWLEDGED, f.board.accept(f.alice, id, bobOffer).status());
    }

    @Test
    void responderSeesTheExactContactOnlyAfterAcceptanceAndWhileActive() {
        SosFakes f = new SosFakes();
        Long id = aliceSos(f, SosUrgency.HIGH);
        Long bobOffer = f.board.offer(f.bob, id, offer("Here")).offer().id();
        f.board.offer(f.carol, id, offer("Me too"));

        assertNull(f.board.detail(f.bob, id).contact(), "an offer alone shows nothing private");

        f.board.accept(f.alice, id, bobOffer);
        SosBoardDetail bob = f.board.detail(f.bob, id);
        assertEquals(SosBoardService.ROLE_RESPONDER, bob.viewerRole());
        assertEquals(ADDRESS, bob.contact().incidentAddress());
        assertEquals(PHONE, bob.contact().contactPhone());
        assertEquals(LANDMARK, bob.contact().landmark());
        assertEquals(23.7461, bob.contact().latitude());
        assertEquals("Bob", bob.responderFirstName());

        SosBoardDetail carol = f.board.detail(f.carol, id);
        assertEquals(SosBoardService.ROLE_VIEWER, carol.viewerRole());
        assertNull(carol.contact(), "a declined helper sees nothing private");
        assertNull(carol.responderFirstName());
        assertEquals(SosOfferStatus.DECLINED, carol.myOffer().status());

        f.sosService.changeStatus(f.alice, id, new SosStatusUpdateRequest(SosStatus.RESOLVED, null));
        assertNull(f.board.detail(f.bob, id).contact(), "hidden again once the request is closed");
        assertEquals(SosStatus.RESOLVED, f.board.detail(f.bob, id).request().status(), "responder still sees it");
    }

    @Test
    void ownerSeesEverythingIncludingOffers() {
        SosFakes f = new SosFakes();
        Long id = aliceSos(f, SosUrgency.HIGH);
        f.board.offer(f.bob, id, new CreateOfferRequest("On my way", 10));
        SosResponse own = f.sosService.get(f.alice, id);
        assertEquals(1, own.offers().size());
        SosOfferView o = own.offers().get(0);
        assertEquals("Bob", o.helperFirstName());
        assertEquals("On my way", o.message());
        assertEquals(10, o.etaMinutes());
        assertEquals(1, own.pendingOffersCount());
        assertTrue(own.canAcceptOffers());
        assertEquals("Dhanmondi, Dhaka", own.publicArea());
        assertEquals(1, f.sosService.list(f.alice, null).get(0).pendingOffersCount());
        assertNull(f.sosService.list(f.alice, null).get(0).offers(), "the list carries only the count");

        SosBoardDetail d = f.board.detail(f.alice, id);
        assertEquals(SosBoardService.ROLE_OWNER, d.viewerRole());
        assertEquals(PHONE, d.contact().contactPhone());
        assertFalse(d.canOffer());
    }

    @Test
    void closingARequestDeclinesPendingOffers() {
        SosFakes f = new SosFakes();
        Long id = aliceSos(f, SosUrgency.HIGH);
        Long bobOffer = f.board.offer(f.bob, id, offer("Here")).offer().id();
        f.sosService.changeStatus(f.alice, id, new SosStatusUpdateRequest(SosStatus.CANCELLED, null));
        assertEquals(SosOfferStatus.DECLINED, f.offer(bobOffer).getStatus());
    }

    // ---------- withdraw ----------

    @Test
    void withdrawRules() {
        SosFakes f = new SosFakes();
        Long id = aliceSos(f, SosUrgency.HIGH);
        Long bobOffer = f.board.offer(f.bob, id, offer("Here")).offer().id();
        Long carolOffer = f.board.offer(f.carol, id, offer("Me")).offer().id();

        assertNotFound(() -> f.board.withdraw(f.carol, id, bobOffer)); // someone else's offer
        assertNotFound(() -> f.board.withdraw(f.alice, id, bobOffer)); // not even the owner

        assertEquals(SosOfferStatus.WITHDRAWN, f.board.withdraw(f.bob, id, bobOffer).status());
        assertEquals(HttpStatus.CONFLICT, assertThrows(ApiException.class,
                () -> f.board.withdraw(f.bob, id, bobOffer)).getStatus(), "twice");

        f.board.accept(f.alice, id, carolOffer);
        assertEquals(HttpStatus.CONFLICT, assertThrows(ApiException.class,
                () -> f.board.withdraw(f.carol, id, carolOffer)).getStatus(), "an accepted offer stays");
        assertEquals(HttpStatus.CONFLICT, assertThrows(ApiException.class,
                () -> f.board.accept(f.alice, id, bobOffer)).getStatus(), "a withdrawn offer cannot be accepted");
    }

    // ---------- my offers, thank-you ----------

    @Test
    void myOffersListsTheHelpersOffersWithStatus() {
        SosFakes f = new SosFakes();
        Long a = aliceSos(f, SosUrgency.HIGH);
        Long b = aliceSos(f, SosUrgency.CRITICAL);
        Long offerA = f.board.offer(f.bob, a, offer("A")).offer().id();
        f.board.offer(f.bob, b, offer("B"));
        f.board.accept(f.alice, a, offerA);

        List<MyOfferItem> mine = f.board.myOffers(f.bob);
        assertEquals(List.of(b, a), mine.stream().map(m -> m.request().id()).toList(), "newest first");
        assertEquals(SosOfferStatus.PENDING, mine.get(0).offer().status());
        assertEquals(SosOfferStatus.ACCEPTED, mine.get(1).offer().status());
        assertTrue(f.board.myOffers(f.carol).isEmpty());
        String json = assertDoesNotThrowJson(mine);
        assertFalse(json.contains(PHONE) || json.contains("House 12"), "my-offers uses the board version");
    }

    @Test
    void thankYouNoteOnlyAfterResolvedAndVisibleToTheResponder() {
        SosFakes f = new SosFakes();
        Long id = aliceSos(f, SosUrgency.HIGH);
        Long bobOffer = f.board.offer(f.bob, id, offer("Here")).offer().id();
        f.board.accept(f.alice, id, bobOffer);

        ApiException early = assertThrows(ApiException.class,
                () -> f.board.thankYou(f.alice, id, new ThankYouRequest("Thanks!")));
        assertEquals(HttpStatus.CONFLICT, early.getStatus());

        f.sosService.changeStatus(f.alice, id, new SosStatusUpdateRequest(SosStatus.RESOLVED, null));
        assertNotFound(() -> f.board.thankYou(f.bob, id, new ThankYouRequest("Not mine")));
        SosResponse r = f.board.thankYou(f.alice, id, new ThankYouRequest("  Thank you Bob, Luna is fine!  "));
        assertEquals("Thank you Bob, Luna is fine!", r.thankYouNote());
        assertEquals("Thank you Bob, Luna is fine!", f.board.detail(f.bob, id).thankYouNote());
    }

    @Test
    void notificationFailureNeverBlocksOffersOrAccepting() {
        SosFakes f = new SosFakes(true);
        Long id = aliceSos(f, SosUrgency.MEDIUM); // MEDIUM: creating sends nothing
        Long o = f.board.offer(f.bob, id, offer("Here")).offer().id();
        assertEquals(SosStatus.ACKNOWLEDGED, f.board.accept(f.alice, id, o).status());
    }

    @Test
    void unknownRequestOrOfferIsNotFound() {
        SosFakes f = new SosFakes();
        Long id = aliceSos(f, SosUrgency.HIGH);
        assertNotFound(() -> f.board.detail(f.bob, 9999L));
        assertNotFound(() -> f.board.offer(f.bob, 9999L, offer("x")));
        assertNotFound(() -> f.board.withdraw(f.bob, id, 9999L));
        assertNotFound(() -> f.board.accept(f.alice, id, 9999L));
    }

    // ---------- helpers ----------

    private static Long aliceSos(SosFakes f, SosUrgency urgency) {
        // Saved through the fake store directly (as SosService.create would) so tests can exceed the 3-active limit
        SosRequest s = new SosRequest();
        s.setOwner(f.alice);
        com.pettis.sos.service.SosService.copySnapshot(s, f.alicePet);
        s.setAssistanceType(SosAssistanceType.POISONING);
        s.setUrgency(urgency);
        s.setDescription("Ate chocolate, now shaking");
        s.setIncidentAddress(ADDRESS);
        s.setApproxArea(SosPrivacy.approximateArea(ADDRESS));
        s.setLatitude(23.7461);
        s.setLongitude(90.3742);
        s.setLandmark(LANDMARK);
        s.setContactPhone(PHONE);
        s.setContactName("Alice Rahman");
        s.setStatus(SosStatus.OPEN);
        return f.requestRepo.saveAndFlush(s).getId();
    }

    private static Long bobSos(SosFakes f, SosUrgency urgency) {
        SosResponse r = f.sosService.create(f.bob, new CreateSosRequest(f.bobPet.getId(),
                SosAssistanceType.EMERGENCY_VET, urgency, "Collapsed", "Road 2, Banani, Dhaka", null, null, null,
                "01811111111", null));
        return r.id();
    }

    private static CreateOfferRequest offer(String message) {
        return new CreateOfferRequest(message, null);
    }

    private static String assertDoesNotThrowJson(Object o) {
        try {
            return JSON.writeValueAsString(o);
        } catch (Exception e) {
            throw new AssertionError(e);
        }
    }

    private static void assertNotFound(org.junit.jupiter.api.function.Executable call) {
        ApiException ex = assertThrows(ApiException.class, call);
        assertEquals(HttpStatus.NOT_FOUND, ex.getStatus(), ex.getMessage());
    }
}
