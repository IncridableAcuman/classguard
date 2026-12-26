package uz.classguard.device.internal;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Optional;
import org.junit.jupiter.api.Test;
import uz.classguard.device.api.DeviceRegistration;
import uz.classguard.device.api.DeviceRegistration.Facts;

/** The basic facts of enrollment have the limits of the device table (0014, 0018). */
class DeviceRegistrationFactsTest {

    private static Optional<String> check(String name, String os, String osVersion, String agent, String protection) {
        return DeviceRegistration.checkFacts(new Facts(name, os, osVersion, agent, protection));
    }

    @Test
    void validFactsPass() {
        assertThat(check("lab-pc-01", "linux", "Ubuntu 24.04.1 LTS", "0.1.0", "file")).isEmpty();
        assertThat(check("x".repeat(255), "linux", null, "0.1.0", "file")).isEmpty();
    }

    @Test
    void eachInvalidFieldIsNamed() {
        assertThat(check(null, "linux", null, "0.1.0", "file")).contains("name");
        assertThat(check("", "linux", null, "0.1.0", "file")).contains("name");
        assertThat(check("x".repeat(256), "linux", null, "0.1.0", "file")).contains("name");
        assertThat(check("pc\n1", "linux", null, "0.1.0", "file")).contains("name");
        assertThat(check(" pc", "linux", null, "0.1.0", "file")).contains("name");
        assertThat(check("pc", "android", null, "0.1.0", "file")).contains("os");
        assertThat(check("pc", "Linux", null, "0.1.0", "file")).contains("os");
        assertThat(check("pc", "linux", "v".repeat(101), "0.1.0", "file")).contains("osVersion");
        assertThat(check("pc", "linux", null, null, "file")).contains("agentVersion");
        assertThat(check("pc", "linux", null, "1".repeat(41), "file")).contains("agentVersion");
        assertThat(check("pc", "linux", null, "0.1.0", null)).contains("keyProtection");
        assertThat(check("pc", "linux", null, "0.1.0", "File")).contains("keyProtection");
    }
}
