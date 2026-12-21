// Passes a bell notification on to the phone and the inbox.
// Feature: Shared code.
package com.pettis.common.notifications;

import com.pettis.auth.model.User;
import com.pettis.auth.repository.UserRepository;
import com.pettis.common.config.AppProperties;
import com.pettis.common.config.AsyncConfig;
import com.pettis.common.config.PublicLinks;
import com.pettis.messaging.service.PresenceService;
import com.pettis.notifications.external.MailService;
import com.pettis.notifications.external.NotificationService;
import com.pettis.notifications.model.NotificationType;
import java.util.EnumSet;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;

/**
 * Sends a bell notification on to the phone (ntfy) and the inbox (email). Only NotificationCenter calls it.
 * The two sets below decide which kinds of news leave the app. Every user can turn emails off in the settings.
 */
@Component
public class NotificationDelivery {

    private static final Logger log = LoggerFactory.getLogger(NotificationDelivery.class);

    /** Worth an email. A direct message is only emailed when the person is offline (see deliver). */
    private static final Set<NotificationType> EMAIL = EnumSet.of(
            NotificationType.PET_SCANNED, NotificationType.SOS_UPDATE, NotificationType.LOST_FOUND_UPDATE,
            NotificationType.BOOKING_REQUEST, NotificationType.BOOKING_UPDATE,
            NotificationType.TRANSPORT_REQUEST, NotificationType.TRANSPORT_UPDATE,
            NotificationType.ORDER_UPDATE, NotificationType.REFILL_DUE,
            NotificationType.BLOOD_REQUEST, NotificationType.BLOOD_RESPONSE,
            NotificationType.RESCUE_UPDATE, NotificationType.FOSTER_UPDATE, NotificationType.PET_SCAN_ACCESS,
            NotificationType.CONSULTATION_REQUEST, NotificationType.CONSULTATION_UPDATE,
            NotificationType.CONSULTATION_MESSAGE,
            NotificationType.ADOPTION_REQUEST, NotificationType.ADOPTION_UPDATE,
            NotificationType.MESSAGE, NotificationType.WELCOME);

    /** Worth a phone push. Chats and badges stay inside the app. */
    private static final Set<NotificationType> PUSH = EnumSet.of(
            NotificationType.BOOKING_REQUEST, NotificationType.BOOKING_UPDATE,
            NotificationType.TRANSPORT_REQUEST, NotificationType.TRANSPORT_UPDATE,
            NotificationType.ORDER_UPDATE, NotificationType.REFILL_DUE,
            NotificationType.BLOOD_REQUEST, NotificationType.BLOOD_RESPONSE,
            NotificationType.RESCUE_UPDATE, NotificationType.FOSTER_UPDATE, NotificationType.PET_SCAN_ACCESS,
            NotificationType.CONSULTATION_REQUEST, NotificationType.CONSULTATION_UPDATE,
            NotificationType.ADOPTION_REQUEST, NotificationType.ADOPTION_UPDATE);

    private final UserRepository users;
    private final NotificationService push;
    private final MailService mail;
    private final PresenceService presence;
    private final AppProperties props;

    public NotificationDelivery(UserRepository users, NotificationService push, MailService mail,
                                PresenceService presence, AppProperties props) {
        this.users = users;
        this.push = push;
        this.mail = mail;
        this.presence = presence;
        this.props = props;
    }

    // ===== IMPORTANT: notification fan-out, one bell entry becomes a phone push and an email =====

    /** Runs in the background and never throws. clickUrl may be a page of the app or a full address. */
    @Async(AsyncConfig.NOTIFY)
    public void deliver(Long userId, NotificationType type, String title, String body, String clickUrl,
                        boolean alreadyPushed) {
        try {
            boolean wantsPush = !alreadyPushed && PUSH.contains(type);
            boolean wantsMail = EMAIL.contains(type)
                    && !(type == NotificationType.MESSAGE && presence.isOnline(userId));
            if (!wantsPush && !wantsMail) {
                return;
            }
            User user = users.findById(userId).orElse(null);
            if (user == null) {
                return;
            }
            if (wantsPush) {
                // ntfy topics can be read by anyone who knows them, so the details stay in the app
                push.send(user.getNtfyTopic(), "Pettis", title + ". Tap to see the details.",
                        PublicLinks.page(props, clickUrl), "paw_prints");
            }
            if (wantsMail && user.wantsEmails()) {
                mail.sendNotification(user.getEmail(), user.getFullName(), title, body, clickUrl);
            }
        } catch (RuntimeException e) {
            log.warn("Notification could not be sent outside the app: {}", e.getClass().getSimpleName());
        }
    }

    /** A phone push whose result the caller wants to know ("owner notified"). */
    public boolean pushNow(String topic, String title, String message, String clickUrl, String tags) {
        return push.send(topic, title, message, PublicLinks.page(props, clickUrl), tags);
    }
}
