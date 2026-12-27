package uz.classguard.platform.internal.config;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import uz.classguard.platform.api.PaymentAccounts;
import uz.classguard.platform.internal.secret.Secret;
import uz.classguard.platform.internal.secret.SecretFilePolicy;

/**
 * Map 17.7 (D-245): the Payme and CLICK merchant accounts from optional settings. A provider is configured only when
 * all its settings are present; a partly set provider refuses the start, so a typing error is not a silent "no
 * payment". The Payme key and the CLICK secret key are read from files like the other secrets.
 */
@Configuration(proxyBeanMethods = false)
class FilePaymentAccounts {

    static final String PAYME_MERCHANT_ID = "classguard.payment.payme.merchant-id";
    static final String PAYME_KEY_FILE = "classguard.payment.payme.key-file";
    static final String PAYME_LOGIN = "classguard.payment.payme.login";
    static final String PAYME_CHECKOUT_URL = "classguard.payment.payme.checkout-url";
    static final String CLICK_SERVICE_ID = "classguard.payment.click.service-id";
    static final String CLICK_MERCHANT_ID = "classguard.payment.click.merchant-id";
    static final String CLICK_SECRET_KEY_FILE = "classguard.payment.click.secret-key-file";
    static final String RETURN_URL = "classguard.payment.return-url";

    @Bean
    PaymentAccounts paymentAccounts(Environment environment) {
        List<String> problems = new ArrayList<>();
        Optional<PaymentAccounts.Payme> payme = payme(environment, problems);
        Optional<PaymentAccounts.Click> click = click(environment, problems);
        Optional<String> returnUrl = Optional.ofNullable(text(environment, RETURN_URL));
        returnUrl.ifPresent(url -> {
            if (!url.matches("https://[^\\s;?#]+(\\?[^\\s;#]*)?")) {
                problems.add(RETURN_URL + ": an https address without ';' or '#'");
            }
        });
        if (!problems.isEmpty()) {
            throw new ConfigurationException(problems);
        }
        return new PaymentAccounts() {
            @Override
            public Optional<Payme> payme() {
                return payme;
            }

            @Override
            public Optional<Click> click() {
                return click;
            }

            @Override
            public Optional<String> returnUrl() {
                return returnUrl;
            }
        };
    }

    private static Optional<PaymentAccounts.Payme> payme(Environment environment, List<String> problems) {
        String merchant = text(environment, PAYME_MERCHANT_ID);
        String keyFile = text(environment, PAYME_KEY_FILE);
        if (merchant == null && keyFile == null) {
            return Optional.empty();
        }
        if (merchant == null || keyFile == null) {
            problems.add("Payme needs both " + PAYME_MERCHANT_ID + " and " + PAYME_KEY_FILE);
            return Optional.empty();
        }
        if (!merchant.matches("[0-9A-Za-z_-]{1,64}")) {
            problems.add(PAYME_MERCHANT_ID + ": letters, digits, '_' or '-'");
        }
        String login = Optional.ofNullable(text(environment, PAYME_LOGIN)).orElse("Paycom");
        String checkout = Optional.ofNullable(text(environment, PAYME_CHECKOUT_URL)).orElse("https://checkout.paycom.uz");
        if (!checkout.matches("https://[A-Za-z0-9.-]+")) {
            problems.add(PAYME_CHECKOUT_URL + ": an https host such as https://checkout.paycom.uz");
        }
        byte[] key = read(PAYME_KEY_FILE, keyFile);
        if (key.length < 16) {
            problems.add(PAYME_KEY_FILE + ": the key is too short");
        }
        // Only the hash of the expected header is kept.
        byte[] expected = sha256(("Basic " + Base64.getEncoder().encodeToString(
                concat((login + ":").getBytes(StandardCharsets.UTF_8), key))).getBytes(StandardCharsets.UTF_8));
        Arrays.fill(key, (byte) 0);
        return Optional.of(new PaymentAccounts.Payme() {
            @Override
            public String merchantId() {
                return merchant;
            }

            @Override
            public String checkoutUrl() {
                return checkout;
            }

            @Override
            public boolean authorized(String header) {
                return header != null && MessageDigest.isEqual(expected,
                        sha256(header.strip().getBytes(StandardCharsets.UTF_8)));
            }
        });
    }

    private static Optional<PaymentAccounts.Click> click(Environment environment, List<String> problems) {
        String service = text(environment, CLICK_SERVICE_ID);
        String merchant = text(environment, CLICK_MERCHANT_ID);
        String keyFile = text(environment, CLICK_SECRET_KEY_FILE);
        if (service == null && merchant == null && keyFile == null) {
            return Optional.empty();
        }
        if (service == null || merchant == null || keyFile == null) {
            problems.add("CLICK needs " + CLICK_SERVICE_ID + ", " + CLICK_MERCHANT_ID + " and " + CLICK_SECRET_KEY_FILE);
            return Optional.empty();
        }
        if (!service.matches("[0-9]{1,20}") || !merchant.matches("[0-9]{1,20}")) {
            problems.add(CLICK_SERVICE_ID + " and " + CLICK_MERCHANT_ID + ": digits");
        }
        byte[] secret = read(CLICK_SECRET_KEY_FILE, keyFile);
        if (secret.length < 8) {
            problems.add(CLICK_SECRET_KEY_FILE + ": the key is too short");
        }
        String key = new String(secret, StandardCharsets.UTF_8);
        Arrays.fill(secret, (byte) 0);
        return Optional.of(new PaymentAccounts.Click() {
            @Override
            public String serviceId() {
                return service;
            }

            @Override
            public String merchantId() {
                return merchant;
            }

            @Override
            public boolean signed(String clickTransId, String serviceId, String merchantTransId,
                    String merchantPrepareId, String amount, String action, String signTime, String sign) {
                if (sign == null) {
                    return false;
                }
                String text = nz(clickTransId) + nz(serviceId) + key + nz(merchantTransId) + nz(merchantPrepareId)
                        + nz(amount) + nz(action) + nz(signTime);
                byte[] mine = HexFormat.of().formatHex(md5(text.getBytes(StandardCharsets.UTF_8)))
                        .getBytes(StandardCharsets.US_ASCII);
                return MessageDigest.isEqual(mine, sign.strip().toLowerCase(java.util.Locale.ROOT)
                        .getBytes(StandardCharsets.US_ASCII));
            }
        });
    }

    private static String nz(String value) {
        return value == null ? "" : value;
    }

    private static String text(Environment environment, String key) {
        String value = environment.getProperty(key);
        return value == null || value.isBlank() ? null : value.strip();
    }

    private static byte[] read(String key, String path) {
        Secret secret = new SecretFilePolicy().read(key, path);
        char[] value = secret.copyValue();
        try {
            return new String(value).strip().getBytes(StandardCharsets.UTF_8);
        } finally {
            Arrays.fill(value, '\0');
            secret.destroy();
        }
    }

    private static byte[] concat(byte[] a, byte[] b) {
        byte[] out = Arrays.copyOf(a, a.length + b.length);
        System.arraycopy(b, 0, out, a.length, b.length);
        return out;
    }

    private static byte[] sha256(byte[] value) {
        return FileServerKeys.sha256(value);
    }

    private static byte[] md5(byte[] value) {
        try {
            // CLICK's protocol prescribes MD5 for the request signature; it is not used for anything else.
            return MessageDigest.getInstance("MD5").digest(value);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("MD5 not available", e);
        }
    }
}
