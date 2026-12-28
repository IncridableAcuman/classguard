package uz.classguard.organization.internal.web;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/** D-285: while the subscription is blocked, only signing in and out, the own account and the subscription stay. */
class BlockedSubscriptionTest {

    @Test
    void onlyTheSessionTheOwnAccountAndTheSubscriptionStayOpen() {
        for (String open : new String[] {"/api/v1/session", "/api/v1/session/factor", "/api/v1/me",
                "/api/v1/me/password", "/api/v1/subscription", "/api/v1/subscription/quote",
                "/api/v1/subscription/invoices", "/api/v1/subscription/invoices/x/payment-link",
                "/api/v1/subscription/activation"}) {
            assertThat(BlockedSubscription.allowed(open)).as(open).isTrue();
        }
        for (String closed : new String[] {"/api/v1/devices", "/api/v1/rooms", "/api/v1/subscriptions",
                "/api/v1/subscription-plans", "/api/v1/meetings", "/api/v1/sessions", "/api/v1/organization"}) {
            assertThat(BlockedSubscription.allowed(closed)).as(closed).isFalse();
        }
    }
}
