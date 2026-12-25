package uz.classguard.platform.api;

import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;

/**
 * "V" of SRS §6.1 (FR-IAM-005): whether the signed-in caller verified within the last 5 minutes. The normal program
 * has only the check of the stored verification time; verification itself needs the second factor, which is not built
 * yet, so every "V" route answers 403 {@code verification_required} in the normal program. Only the separate test
 * build replaces this check (FR-IAM-002/4, SECURITY_ARCHITECTURE §2.2).
 */
public interface RecentVerification {

    boolean isRecent(ConsolePrincipal principal);
}
