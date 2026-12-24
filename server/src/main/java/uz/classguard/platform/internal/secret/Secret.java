package uz.classguard.platform.internal.secret;

import java.nio.ByteBuffer;
import java.nio.CharBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

/**
 * A secret read from a file. It is never shown by {@link #toString()} and can be wiped with {@link #destroy()}.
 */
public final class Secret {

    private char[] value;

    private Secret(char[] value) {
        this.value = value;
    }

    static Secret ofBytes(String key, byte[] buffer, int length) {
        try {
            CharBuffer chars = StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(buffer, 0, length));
            char[] value = new char[chars.remaining()];
            chars.get(value);
            Arrays.fill(chars.array(), '\0');
            return new Secret(value);
        } catch (CharacterCodingException e) {
            throw new SecretFileException(key, "file is not valid UTF-8");
        } finally {
            Arrays.fill(buffer, (byte) 0);
        }
    }

    /** A copy of the value; the caller wipes it after use. */
    public char[] copyValue() {
        if (value == null) {
            throw new IllegalStateException("secret was destroyed");
        }
        return value.clone();
    }

    public boolean isDestroyed() {
        return value == null;
    }

    /** Overwrites the value in memory. */
    public void destroy() {
        if (value != null) {
            Arrays.fill(value, '\0');
            value = null;
        }
    }

    @Override
    public String toString() {
        return "Secret[hidden]";
    }
}
