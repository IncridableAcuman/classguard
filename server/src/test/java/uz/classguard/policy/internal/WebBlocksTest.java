package uz.classguard.policy.internal;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/** What an agent may send as block counts (map 8.14, D-262). */
class WebBlocksTest {

    private static final LocalDate TODAY = LocalDate.parse("2026-12-28");
    private static final String SET = "6f1c2d3e-0000-4000-8000-000000000001";

    private static Optional<String> check(WebBlocks.Count... counts) {
        return WebBlocks.check(List.of(counts), TODAY);
    }

    @Test
    void acceptsTheLastFourteenDaysAndTomorrow() {
        assertThat(check(new WebBlocks.Count("2026-12-14", SET, 1L), new WebBlocks.Count("2026-12-29", SET, 10L)))
                .isEmpty();
        assertThat(WebBlocks.check(List.of(), TODAY)).isEmpty();
    }

    @Test
    void refusesWhatIsNotACountOfADay() {
        assertThat(check(new WebBlocks.Count("2026-12-13", SET, 1L))).contains("day");
        assertThat(check(new WebBlocks.Count("2026-12-30", SET, 1L))).contains("day");
        assertThat(check(new WebBlocks.Count("28.12.2026", SET, 1L))).contains("day");
        assertThat(check(new WebBlocks.Count("2026-12-28", "games.example", 1L))).contains("ruleSetId");
        assertThat(check(new WebBlocks.Count("2026-12-28", SET, 0L))).contains("count");
        assertThat(check(new WebBlocks.Count("2026-12-28", SET, WebBlocks.MAX_COUNT + 1))).contains("count");
        assertThat(check(new WebBlocks.Count("2026-12-28", SET, 1L), new WebBlocks.Count("2026-12-28",
                SET.toUpperCase(), 2L))).contains("counts");
        assertThat(check(new WebBlocks.Count(null, SET, 1L))).contains("counts");
        assertThat(WebBlocks.check(null, TODAY)).contains("counts");
        List<WebBlocks.Count> many = new ArrayList<>(Collections.nCopies(WebBlocks.MAX_COUNTS + 1,
                new WebBlocks.Count("2026-12-28", SET, 1L)));
        assertThat(WebBlocks.check(many, TODAY)).contains("counts");
    }
}
