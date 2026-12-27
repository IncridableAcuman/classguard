package uz.classguard.organization.internal.web;

import jakarta.servlet.http.HttpServletRequest;
import java.io.IOException;
import java.io.InputStream;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import uz.classguard.organization.internal.OnlinePayments;
import uz.classguard.platform.api.ApiError;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.RequestNumber;

/**
 * Map 17.7 online payment of invoices (D-245).
 * <ul>
 * <li>{@code GET /api/v1/subscription/payment-providers}: owner; {@code providers}, the configured ones of
 * {@code payme} and {@code click}.</li>
 * <li>{@code GET /api/v1/subscription/invoices/{id}/payment-link?provider=&language=}: owner; {@code url} of the
 * provider's payment page. 404 {@code not_found} ({@code invoice}, {@code provider}); 409 {@code invoice_not_open}.
 * A read: an organization whose subscription has ended can still pay.</li>
 * <li>{@code POST /payment/payme}: the Payme Merchant API (JSON-RPC, always 200; the login and key in
 * {@code Authorization}).</li>
 * <li>{@code POST /payment/click/prepare}, {@code POST /payment/click/complete}: CLICK SHOP-API (form fields,
 * JSON answer; the MD5 signature with the secret key).</li>
 * </ul>
 * The provider routes are outside {@code /api/}: they come from the provider's servers, without a console origin, and
 * answer 404 while the provider is not configured.
 */
@RestController
class PaymentController {

    private static final JsonMapper JSON = JsonMapper.builder().build();

    /** A Merchant API call is small; a larger body is refused unread. */
    static final int MAX_BODY = 64 * 1024;

    private final OnlinePayments payments;

    PaymentController(OnlinePayments payments) {
        this.payments = payments;
    }

    @GetMapping(path = "/api/v1/subscription/payment-providers", produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> providers(@AuthenticationPrincipal ConsolePrincipal user) {
        if (user == null || user.organization() == null) {
            return notFound("organization");
        }
        return ResponseEntity.ok(Map.of("providers", payments.providers()));
    }

    @GetMapping(path = "/api/v1/subscription/invoices/{id}/payment-link", produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> link(@PathVariable("id") String id,
            @RequestParam(name = "provider", required = false) String provider,
            @RequestParam(name = "language", required = false) String language,
            @AuthenticationPrincipal ConsolePrincipal user) {
        if (user == null || user.organization() == null) {
            return notFound("organization");
        }
        UUID invoice;
        try {
            invoice = UUID.fromString(id);
        } catch (IllegalArgumentException e) {
            return notFound("invoice");
        }
        return switch (payments.link(user.organization(), invoice, provider, language)) {
            case OnlinePayments.Link.Ready ready -> ResponseEntity.ok().cacheControl(CacheControl.noStore())
                    .body(Map.of("url", ready.url()));
            case OnlinePayments.Link.NotFound nf -> notFound("invoice");
            case OnlinePayments.Link.ProviderOff off -> notFound("provider");
            case OnlinePayments.Link.NotPayable np -> ResponseEntity.status(HttpStatus.CONFLICT).body(new ApiError(
                    "invoice_not_open", "The invoice is not open for payment.", "invoice", RequestNumber.current()));
        };
    }

    @PostMapping(path = "/payment/payme", produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> payme(HttpServletRequest request) throws IOException {
        if (!payments.paymeOn()) {
            return ResponseEntity.notFound().build();
        }
        if (request.getContentLengthLong() > MAX_BODY) {
            return ResponseEntity.ok(OnlinePayments.paymeRequestError(-32600, null));
        }
        byte[] body;
        try (InputStream in = request.getInputStream()) {
            body = in.readNBytes(MAX_BODY + 1);
        }
        if (body.length > MAX_BODY) {
            return ResponseEntity.ok(OnlinePayments.paymeRequestError(-32600, null));
        }
        JsonNode tree;
        try {
            tree = JSON.readTree(body);
        } catch (RuntimeException e) {
            return ResponseEntity.ok(OnlinePayments.paymeRequestError(-32700, null));
        }
        if (tree == null || !tree.isObject()) {
            return ResponseEntity.ok(OnlinePayments.paymeRequestError(-32600, null));
        }
        return ResponseEntity.ok(payments.payme(request.getHeader("Authorization"), tree));
    }

    @PostMapping(path = "/payment/click/prepare", produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> clickPrepare(HttpServletRequest request) {
        if (!payments.clickOn()) {
            return ResponseEntity.notFound().build();
        }
        return ResponseEntity.ok(payments.clickPrepare(fields(request)));
    }

    @PostMapping(path = "/payment/click/complete", produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> clickComplete(HttpServletRequest request) {
        if (!payments.clickOn()) {
            return ResponseEntity.notFound().build();
        }
        return ResponseEntity.ok(payments.clickComplete(fields(request)));
    }

    /** The form's fields, each once; a field sent twice counts as missing. */
    private static Map<String, String> fields(HttpServletRequest request) {
        Map<String, String> out = new LinkedHashMap<>();
        for (Map.Entry<String, String[]> e : request.getParameterMap().entrySet()) {
            if (e.getValue().length == 1 && e.getValue()[0].length() <= 200) {
                out.put(e.getKey(), e.getValue()[0]);
            }
        }
        return out;
    }

    private static ResponseEntity<ApiError> notFound(String what) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(new ApiError("not_found", "Not found.", what,
                RequestNumber.current()));
    }
}
