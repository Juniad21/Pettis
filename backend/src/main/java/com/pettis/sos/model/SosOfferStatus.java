// Whether an offer is waiting, accepted or declined.
// Feature: Emergency SOS.
package com.pettis.sos.model;

/**
 * State of a community offer to help with an SOS request. PENDING and ACCEPTED count as active (one per helper
 * per request). The owner accepting one offer declines the other PENDING ones; a closed request declines them too.
 */
public enum SosOfferStatus {
    PENDING,
    ACCEPTED,
    DECLINED,
    WITHDRAWN
}
