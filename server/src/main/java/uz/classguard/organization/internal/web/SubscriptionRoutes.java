package uz.classguard.organization.internal.web;

import java.util.List;
import org.springframework.stereotype.Component;
import uz.classguard.platform.api.RouteRule;
import uz.classguard.platform.api.RouteRules;

/**
 * Map section 17, subscription and licensing (D-218 to D-221). Every user sees the state of the own subscription (the
 * warning in the console); the owner ({@code organization.manage}) sees its history and enters activation codes. The
 * Platform Operator ({@code org.manage}) keeps plans, sees every organization's subscription and usage, applies plans,
 * issues codes and records invoices and payments; the steps that change what a customer gets need a recent
 * verification.
 */
@Component
class SubscriptionRoutes implements RouteRules {

    @Override
    public List<RouteRule> rules() {
        return List.of(
                RouteRule.session("GET", "/api/v1/subscription"),
                RouteRule.permission("GET", "/api/v1/subscription/history", "organization.manage")
                        .wholeOrganization(),
                RouteRule.permission("POST", "/api/v1/subscription/activation", "organization.manage")
                        .wholeOrganization(),
                RouteRule.permission("GET", "/api/v1/subscription/payment-providers", "organization.manage")
                        .wholeOrganization(),
                // D-285: the owner orders computers for months and pays the invoice online.
                RouteRule.permission("GET", "/api/v1/subscription/quote", "organization.manage")
                        .wholeOrganization(),
                RouteRule.permission("POST", "/api/v1/subscription/invoices", "organization.manage")
                        .wholeOrganization(),
                RouteRule.permission("POST", "/api/v1/subscription/invoices/{id}/cancellation", "organization.manage")
                        .wholeOrganization(),
                RouteRule.permission("GET", "/api/v1/subscription/invoices/{id}/payment-link", "organization.manage")
                        .wholeOrganization(),
                RouteRule.open("POST", "/payment/payme"),
                RouteRule.open("POST", "/payment/click/prepare"),
                RouteRule.open("POST", "/payment/click/complete"),
                RouteRule.permission("GET", "/api/v1/subscription-plans", "org.manage"),
                RouteRule.verified("POST", "/api/v1/subscription-plans", "org.manage"),
                RouteRule.verified("PUT", "/api/v1/subscription-plans/{id}", "org.manage"),
                RouteRule.permission("GET", "/api/v1/subscriptions", "org.manage"),
                RouteRule.permission("GET", "/api/v1/organizations/{id}/subscription", "org.manage"),
                RouteRule.verified("POST", "/api/v1/organizations/{id}/subscription", "org.manage"),
                RouteRule.verified("POST", "/api/v1/organizations/{id}/activation-codes", "org.manage"),
                RouteRule.permission("DELETE", "/api/v1/organizations/{id}/activation-codes/{codeId}", "org.manage"),
                RouteRule.permission("POST", "/api/v1/organizations/{id}/invoices", "org.manage"),
                RouteRule.verified("POST", "/api/v1/organizations/{id}/invoices/{invoiceId}/payment", "org.manage"),
                RouteRule.permission("POST", "/api/v1/organizations/{id}/invoices/{invoiceId}/cancellation",
                        "org.manage"));
    }
}
