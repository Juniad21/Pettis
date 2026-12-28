// Whether the owner was told about a scan.
// Feature: Smart Pet ID and scan alerts.
package com.pettis.petid.model;

// MODIFY: a new value also needs a label in STATUS of ScanAlertsPanel.js, and the old check rule removed once in the database:
//   alter table scan_alerts drop constraint if exists scan_alerts_status_check;
public enum AlertStatus {
    NEW, SEEN, RESOLVED
}
