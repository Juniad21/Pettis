// Settings for the link between tag scans and lost reports.
// Feature: Lost and Found.
package com.pettis.lostfound.service;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * QR + Lost &amp; Found link settings (prefix "lostfound"). The follow-up cron itself is read by
 * LostFoundFollowUpScheduler's @Scheduled placeholder (lostfound.followup.cron).
 */
@Component
@ConfigurationProperties(prefix = "lostfound")
public class LostFoundLinkProperties {

    public static final String DEFAULT_SALT = "change-me-in-env";

    /** Server-side salt for hashing finder IPs. Blank falls back to the default (set a real one in .env). */
    private String ipSalt = DEFAULT_SALT;
    private final Followup followup = new Followup();

    public String getIpSalt() {
        return ipSalt;
    }

    public void setIpSalt(String ipSalt) {
        this.ipSalt = ipSalt == null || ipSalt.isBlank() ? DEFAULT_SALT : ipSalt;
    }

    public Followup getFollowup() {
        return followup;
    }

    public static class Followup {
        /** A reminder is sent after this many days without activity, and at most once per this many days. */
        private int days = 3;
        private String cron = "0 0 9 * * *";

        public int getDays() {
            return days;
        }

        public void setDays(int days) {
            this.days = Math.max(1, days);
        }

        public String getCron() {
            return cron;
        }

        public void setCron(String cron) {
            this.cron = cron;
        }
    }
}
