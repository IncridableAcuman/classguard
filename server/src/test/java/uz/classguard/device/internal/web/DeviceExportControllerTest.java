package uz.classguard.device.internal.web;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;
import org.junit.jupiter.api.Test;

/** CSV lines of the device export (FR-ADM-003, AC-14.3): device values may be hostile. */
class DeviceExportControllerTest {

    @Test
    void formulaLikeValuesStayTextAndSeparatorsAreQuoted() {
        assertThat(DeviceExportController.row(Arrays.asList("=HYPERLINK(\"x\")", "+1", "-2", "@SUM", "a,b", null,
                "Lab \"A\"", "plain"))).isEqualTo(
                "\"'=HYPERLINK(\"\"x\"\")\",\"'+1\",\"'-2\",\"'@SUM\",\"a,b\",,\"Lab \"\"A\"\"\",plain\r\n");
    }
}
