package uz.classguard.platform.api;

import java.util.Optional;

/**
 * The merchant accounts for online payment of invoices (map 17.7, D-245), read once at the start from optional
 * settings; a provider without its settings is not offered. The keys never leave this object: callers only ask
 * whether a request is authentic.
 */
public interface PaymentAccounts {

    /** Payme Business, when {@code classguard.payment.payme.merchant-id} and {@code ...key-file} are set. */
    Optional<Payme> payme();

    /** CLICK, when {@code classguard.payment.click.service-id}, {@code ...merchant-id} and {@code ...secret-key-file} are set. */
    Optional<Click> click();

    /** Where the provider sends the payer back ({@code classguard.payment.return-url}), or empty. */
    Optional<String> returnUrl();

    interface Payme {

        /** The cash register (web cash) id for the checkout link. */
        String merchantId();

        /** {@code https://checkout.paycom.uz}, or the test host. */
        String checkoutUrl();

        /** Whether the {@code Authorization} header of a Merchant API call carries the login and key. */
        boolean authorized(String authorizationHeader);
    }

    interface Click {

        String serviceId();

        String merchantId();

        /**
         * Whether {@code sign} is the MD5 of click_trans_id, service_id, the secret key, merchant_trans_id,
         * merchant_prepare_id (empty in Prepare), amount, action and sign_time, in this order.
         */
        boolean signed(String clickTransId, String serviceId, String merchantTransId, String merchantPrepareId,
                String amount, String action, String signTime, String sign);
    }

    /** No online payment: both providers absent. */
    PaymentAccounts NONE = new PaymentAccounts() {
        @Override
        public Optional<Payme> payme() {
            return Optional.empty();
        }

        @Override
        public Optional<Click> click() {
            return Optional.empty();
        }

        @Override
        public Optional<String> returnUrl() {
            return Optional.empty();
        }
    };
}
