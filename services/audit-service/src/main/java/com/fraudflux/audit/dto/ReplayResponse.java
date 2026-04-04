package com.fraudflux.audit.dto;

/**
 * Result of an event replay request.
 *
 * @param transactionId the transaction that was replayed
 * @param eventsFound   number of stored audit events for that transaction
 * @param republishedTo topic the original event was republished onto
 * @param message       human-readable outcome
 */
public record ReplayResponse(String transactionId,
                             int eventsFound,
                             String republishedTo,
                             String message) {
}
