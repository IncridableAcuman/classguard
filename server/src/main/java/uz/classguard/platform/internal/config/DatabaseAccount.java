package uz.classguard.platform.internal.config;

import java.nio.file.Path;

/**
 * One database account. It holds the path of the secret file, never the secret itself (D-105).
 * The application account and the migration account are separate (D-93, D-94).
 */
public record DatabaseAccount(String url, String username, Path passwordFile) {
}
