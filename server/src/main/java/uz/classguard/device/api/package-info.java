/**
 * Public API of device. {@link uz.classguard.device.api.GroupReach} lets policy (approved arrow policy → device)
 * check static groups and count their devices inside its own transaction. Enrollment (FR-DEV-002) will create devices
 * through this API once its decision is made (BACKEND_ARCHITECTURE §2).
 */
package uz.classguard.device.api;
