// How close the next dose is.
// Feature: Vaccinations and reminders.
package com.pettis.vaccinations.model;

/** How close a vaccination's next due date is, relative to today in the app timezone. */
public enum DueStatus {
    /** No next due date recorded. */
    NONE,
    /** Due more than 30 days from today. */
    UPCOMING,
    /** Due today or within the next 30 days. */
    DUE_SOON,
    /** Due date is in the past. */
    OVERDUE
}
