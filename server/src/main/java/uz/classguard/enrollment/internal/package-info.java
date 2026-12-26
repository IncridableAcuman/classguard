/**
 * Enrollment tokens (FR-DEV-001, M4-0, D-155 conditionally approved for M4-0 only): create, list and cancel, with an
 * audit record in the same transaction (enrollment → audit, D-155). Arrows: audit, platform. Nothing here redeems a
 * token, creates a device or issues a credential (D-110); {@code NoEnrollmentBypassTest} and the database rights
 * enforce that.
 */
package uz.classguard.enrollment.internal;
