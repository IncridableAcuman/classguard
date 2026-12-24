package uz.classguard.platform.api;

import java.util.Objects;
import java.util.UUID;

/** Identifier of an organization, the unit of data separation (D-109: a type of platform.api). */
public record OrganizationId(UUID value) {

    public OrganizationId {
        Objects.requireNonNull(value, "value");
    }

    @Override
    public String toString() {
        return value.toString();
    }
}
