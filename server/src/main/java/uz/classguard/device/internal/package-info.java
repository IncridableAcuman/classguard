/**
 * Device module, console side of M3 (SRS §6.3): device list and details, history, ownership type, revocation,
 * retirement, static groups. Devices are created only by enrollment, which waits for D-110; nothing here creates a
 * device. Agent routes (heartbeat, inventory) wait for B-11 (ADR-002 agent part, ADR-007, ADR-008, ADR-009).
 */
package uz.classguard.device.internal;
