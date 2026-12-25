package uz.classguard.platform.internal.config;

import java.nio.file.Path;

/**
 * One database account. It holds the path of the secret file, never the secret itself (D-105).
 * The server knows only the application account; the migration account belongs to the separate migration
 * program (D-93, D-94; P3-3 M-3).
 */
public record DatabaseAccount(String url, String username, Path passwordFile) {
}
