package uz.classguard.device.internal.web;

import jakarta.servlet.http.HttpServletRequest;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import uz.classguard.device.internal.DeviceInventory;
import uz.classguard.platform.api.ApiError;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.DeviceKeys;
import uz.classguard.platform.api.RequestNumber;

/**
 * Inventory routes (FR-INV-001, FR-INV-003; SRS §6.3, §7.3). {@code PUT /agent/v1/inventory}: only on the agent TLS
 * name with the device key in TLS, like the heartbeat; 200 {@code stored} or {@code confirmed}; 409
 * {@code inventory_needed} (send the full report), 409 {@code device_not_active}; 401, 403, 422, 400 as the heartbeat.
 * {@code GET /api/v1/devices/{id}/inventory} ({@code device.read}): the stored values, or 200 with {@code null}
 * inventory while none was reported; 404 for a foreign or unreached device.
 */
@RestController
class AgentInventoryController {

    /** What the agent sends; any other field is refused by the strict reader (FR-INV-003/2). */
    record InventoryBody(String collectedAt, Boolean unchanged, String hostName, String manufacturer, String model,
            String serialNumber, String processor, Integer processorCores, Long memoryBytes, Long diskBytes,
            Long diskFreeBytes, String systemName, String systemVersion, String systemBuild, String architecture,
            Map<String, String> unknown, List<ProgramBody> software, ProtectionBody protection,
            List<AdapterBody> networks) {
    }

    /** One network adapter (map 5.17, D-273). */
    record AdapterBody(String name, String mac, List<String> ipv4) {
    }

    /** The protection state (FR-INV-002, FR-INV-004, D-239); any other field is refused as well. */
    record ProtectionBody(String diskEncryption, String firewall, String screenLock, Integer updatesMissing,
            String updatesCheckedAt, Map<String, String> unknown) {
    }

    /** One installed program (AC-07.2). */
    record ProgramBody(String name, String version, String publisher) {
    }

    private final DeviceInventory inventory;

    AgentInventoryController(DeviceInventory inventory) {
        this.inventory = inventory;
    }

    @PutMapping(path = "/agent/v1/inventory", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> report(@RequestBody InventoryBody body, HttpServletRequest request) {
        if (body == null) {
            return malformed();
        }
        Instant collected;
        try {
            collected = body.collectedAt() == null ? null : Instant.parse(body.collectedAt());
        } catch (DateTimeParseException e) {
            collected = null;
        }
        if (collected == null) {
            return invalid("collectedAt");
        }
        boolean unchanged = Boolean.TRUE.equals(body.unchanged());
        boolean anyFact = body.hostName() != null || body.manufacturer() != null || body.model() != null
                || body.serialNumber() != null || body.processor() != null || body.processorCores() != null
                || body.memoryBytes() != null || body.diskBytes() != null || body.diskFreeBytes() != null
                || body.systemName() != null || body.systemVersion() != null || body.systemBuild() != null
                || body.architecture() != null || body.unknown() != null || body.software() != null
                || body.protection() != null || body.networks() != null;
        DeviceInventory.Facts facts = unchanged && !anyFact ? null : new DeviceInventory.Facts(body.hostName(),
                body.manufacturer(), body.model(), body.serialNumber(), body.processor(), body.processorCores(),
                body.memoryBytes(), body.diskBytes(), body.diskFreeBytes(), body.systemName(), body.systemVersion(),
                body.systemBuild(), body.architecture(), body.unknown());
        List<DeviceInventory.Program> software = body.software() == null ? null : body.software().stream()
                .map(p -> p == null ? null : new DeviceInventory.Program(p.name(), p.version(), p.publisher()))
                .toList();
        DeviceInventory.Protection protection = null;
        if (body.protection() != null) {
            ProtectionBody p = body.protection();
            Instant checked;
            try {
                checked = p.updatesCheckedAt() == null ? null : Instant.parse(p.updatesCheckedAt());
            } catch (DateTimeParseException e) {
                return invalid("protection.updatesCheckedAt");
            }
            protection = new DeviceInventory.Protection(p.diskEncryption(), p.firewall(), p.screenLock(),
                    p.updatesMissing(), checked, p.unknown());
        }
        List<DeviceInventory.Adapter> networks = body.networks() == null ? null : body.networks().stream()
                .map(a -> a == null ? null : new DeviceInventory.Adapter(a.name(), a.mac(), a.ipv4())).toList();
        DeviceInventory.Outcome outcome = inventory.report(new DeviceInventory.Report(collected, unchanged, facts,
                software, protection, networks),
                request.getAttribute(DeviceKeys.CERTIFICATE_ATTRIBUTE));
        return switch (outcome) {
            case DeviceInventory.Outcome.Stored s -> ResponseEntity.ok().cacheControl(CacheControl.noStore())
                    .body(Map.of("result", "stored"));
            case DeviceInventory.Outcome.Confirmed c -> ResponseEntity.ok().cacheControl(CacheControl.noStore())
                    .body(Map.of("result", "confirmed"));
            case DeviceInventory.Outcome.Needed n -> ResponseEntity.status(HttpStatus.CONFLICT)
                    .cacheControl(CacheControl.noStore())
                    .body(ApiError.of("inventory_needed", "The server has no inventory of this device yet."));
            case DeviceInventory.Outcome.NotActive n -> ResponseEntity.status(HttpStatus.CONFLICT)
                    .cacheControl(CacheControl.noStore())
                    .body(ApiError.of("device_not_active", "The device is not active."));
            case DeviceInventory.Outcome.Refused r -> ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .cacheControl(CacheControl.noStore())
                    .body(ApiError.of("credential_refused", "Credential refused."));
            case DeviceInventory.Outcome.Suspended s -> ResponseEntity.status(HttpStatus.FORBIDDEN)
                    .cacheControl(CacheControl.noStore())
                    .body(ApiError.of("organization_suspended", "The organization is suspended."));
            case DeviceInventory.Outcome.Invalid i -> invalid(i.field());
        };
    }

    @GetMapping(path = "/api/v1/devices/{id}/inventory", produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> read(@PathVariable("id") String id, @AuthenticationPrincipal ConsolePrincipal principal) {
        UUID device = DeviceAnswers.uuid(id);
        if (device == null) {
            return DeviceAnswers.notFound();
        }
        return inventory.read(principal, device).<ResponseEntity<?>>map(stored -> {
            Map<String, Object> answer = new LinkedHashMap<>();
            answer.put("inventory", stored.map(AgentInventoryController::inventory).orElse(null));
            return ResponseEntity.ok(answer);
        }).orElseGet(DeviceAnswers::notFound);
    }

    /** {@code GET /api/v1/devices/{id}/software}: {@code software} is null while no list was received. */
    @GetMapping(path = "/api/v1/devices/{id}/software", produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> software(@PathVariable("id") String id,
            @org.springframework.web.bind.annotation.RequestParam(name = "search", required = false) String search,
            @AuthenticationPrincipal ConsolePrincipal principal) {
        UUID device = DeviceAnswers.uuid(id);
        if (device == null) {
            return DeviceAnswers.notFound();
        }
        if (search != null && search.length() > 100) {
            return invalid("search");
        }
        return inventory.software(principal, device, search).<ResponseEntity<?>>map(stored -> {
            Map<String, Object> answer = new LinkedHashMap<>();
            answer.put("software", stored.map(sw -> {
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("collectedAt", sw.collectedAt().toString());
                m.put("total", sw.total());
                m.put("items", sw.items().stream().map(p -> {
                    Map<String, Object> item = new LinkedHashMap<>();
                    item.put("name", p.name());
                    item.put("version", p.version().isEmpty() ? null : p.version());
                    item.put("publisher", p.publisher());
                    return item;
                }).toList());
                return m;
            }).orElse(null));
            return ResponseEntity.ok(answer);
        }).orElseGet(DeviceAnswers::notFound);
    }

    private static Map<String, Object> inventory(DeviceInventory.Stored s) {
        DeviceInventory.Facts f = s.facts();
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("collectedAt", s.collectedAt().toString());
        m.put("receivedAt", s.receivedAt().toString());
        m.put("confirmedAt", s.confirmedAt().toString());
        m.put("hostName", f.hostName());
        m.put("manufacturer", f.manufacturer());
        m.put("model", f.model());
        m.put("serialNumber", f.serialNumber());
        m.put("processor", f.processor());
        m.put("processorCores", f.processorCores());
        m.put("memoryBytes", f.memoryBytes());
        m.put("diskBytes", f.diskBytes());
        m.put("diskFreeBytes", f.diskFreeBytes());
        m.put("systemName", f.systemName());
        m.put("systemVersion", f.systemVersion());
        m.put("systemBuild", f.systemBuild());
        m.put("architecture", f.architecture());
        m.put("unknown", f.unknown());
        DeviceInventory.Protection p = s.protection();
        if (p == null) {
            m.put("protection", null);
        } else {
            Map<String, Object> protection = new LinkedHashMap<>();
            protection.put("receivedAt", s.protectionAt().toString());
            protection.put("diskEncryption", p.diskEncryption());
            protection.put("firewall", p.firewall());
            protection.put("screenLock", p.screenLock());
            protection.put("updatesMissing", p.updatesMissing());
            protection.put("updatesCheckedAt", p.updatesCheckedAt() == null ? null : p.updatesCheckedAt().toString());
            protection.put("unknown", p.unknown());
            m.put("protection", protection);
        }
        m.put("networks", s.networks() == null ? null : s.networks().stream().map(a -> {
            Map<String, Object> n = new LinkedHashMap<>();
            n.put("name", a.name());
            n.put("mac", a.mac());
            n.put("ipv4", a.ipv4());
            return n;
        }).toList());
        return m;
    }

    private static ResponseEntity<ApiError> invalid(String field) {
        return ResponseEntity.unprocessableContent()
                .body(new ApiError("invalid_value", "Invalid value.", field, RequestNumber.current()));
    }

    private static ResponseEntity<ApiError> malformed() {
        return ResponseEntity.badRequest().body(ApiError.of("malformed", "Malformed request."));
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    ResponseEntity<ApiError> unreadable() {
        return malformed();
    }
}
