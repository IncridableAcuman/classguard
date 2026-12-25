package uz.classguard.platform.api;

import java.util.List;

/** The permission entries of the routes of one module (FR-IAM-007/2). Each module with routes provides one bean. */
public interface RouteRules {

    List<RouteRule> rules();
}
