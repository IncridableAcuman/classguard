package uz.classguard.policy.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** The timetable rule without a database (classroom track C-3). */
class TimetablesTest {

    private static final Timetables.Ref LESSON = new Timetables.Ref(UUID.randomUUID(), "Lessons only");
    private static final Timetables.Ref BREAK = new Timetables.Ref(UUID.randomUUID(), "No games");
    private static final UUID FIRST = UUID.randomUUID();
    private static final UUID SECOND = UUID.randomUUID();
    // Monday 08:30-09:15 and 09:20-10:05.
    private static final List<Timetables.Lesson> MONDAY = List.of(
            new Timetables.Lesson(FIRST, 1, LocalTime.of(8, 30), LocalTime.of(9, 15), LESSON),
            new Timetables.Lesson(SECOND, 1, LocalTime.of(9, 20), LocalTime.of(10, 5), LESSON));

    private static ZonedDateTime at(int day, int hour, int minute) {
        // 2026-12-28 is a Monday.
        return ZonedDateTime.of(2026, 12, 27 + day, hour, minute, 0, 0, ZoneId.of("Asia/Tashkent"));
    }

    @Test
    void duringALessonItsRuleSetAppliesUntilItsEnd() {
        assertThat(Timetables.now(MONDAY, BREAK, at(1, 8, 30))).isEqualTo(new Timetables.Now(LESSON, FIRST,
                LocalTime.of(9, 15)));
        assertThat(Timetables.now(MONDAY, BREAK, at(1, 10, 4))).isEqualTo(new Timetables.Now(LESSON, SECOND,
                LocalTime.of(10, 5)));
    }

    @Test
    void outsideLessonsTheRoomRuleSetAppliesUntilTheNextLesson() {
        // The end of a lesson belongs to the break.
        assertThat(Timetables.now(MONDAY, BREAK, at(1, 9, 15))).isEqualTo(new Timetables.Now(BREAK, null,
                LocalTime.of(9, 20)));
        assertThat(Timetables.now(MONDAY, BREAK, at(1, 7, 0))).isEqualTo(new Timetables.Now(BREAK, null,
                LocalTime.of(8, 30)));
        assertThat(Timetables.now(MONDAY, null, at(1, 11, 0))).isEqualTo(new Timetables.Now(null, null, null));
        // Tuesday has no lessons.
        assertThat(Timetables.now(MONDAY, BREAK, at(2, 8, 45))).isEqualTo(new Timetables.Now(BREAK, null, null));
    }

    @Test
    void lessonsAreCheckedAndSorted() {
        UUID set = UUID.randomUUID();
        List<Timetables.Checked> sorted = Timetables.check(List.of(new Timetables.NewLesson(2, "08:30", "09:15", set),
                new Timetables.NewLesson(1, "09:15", "10:00", set), new Timetables.NewLesson(1, "08:30", "09:15", set)));
        assertThat(sorted).extracting(Timetables.Checked::position).containsExactly(3, 2, 1);
        refused(List.of(new Timetables.NewLesson(0, "08:30", "09:15", set)), "lessons[1].weekday");
        refused(List.of(new Timetables.NewLesson(1, "8:30", "09:15", set)), "lessons[1].start");
        refused(List.of(new Timetables.NewLesson(1, "08:30", "24:00", set)), "lessons[1].end");
        refused(List.of(new Timetables.NewLesson(1, "09:15", "09:15", set)), "lessons[1].end");
        refused(List.of(new Timetables.NewLesson(1, "08:30", "09:15", null)), "lessons[1].ruleSetId");
        refused(List.of(new Timetables.NewLesson(3, "08:30", "09:15", set),
                new Timetables.NewLesson(3, "09:00", "09:45", set)), "lessons[2]");
    }

    @Test
    void onlyKnownTimeZones() {
        assertThat(Timetables.zone("Asia/Samarkand")).isEqualTo("Asia/Samarkand");
        for (String bad : new String[] {"", "Asia/Nowhere", "+05:00", "../etc", "asia tashkent"}) {
            assertThatThrownBy(() -> Timetables.zone(bad)).as(bad).isInstanceOf(PolicyInvalid.class);
        }
    }

    private static void refused(List<Timetables.NewLesson> lessons, String field) {
        assertThatThrownBy(() -> Timetables.check(lessons)).isInstanceOf(PolicyInvalid.class).extracting("field")
                .isEqualTo(field);
    }
}
