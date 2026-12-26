package uz.classguard.organization.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import uz.classguard.audit.internal.TestAuditLogs;
import uz.classguard.organization.api.InvalidInput;
import uz.classguard.organization.api.OperatorActor;
import uz.classguard.platform.api.Access;
import uz.classguard.platform.api.OrganizationId;
import uz.classguard.platform.api.Storage;
import uz.classguard.support.TestDatabase;
import uz.classguard.support.TestMaterial;
import uz.classguard.support.TestStorage;

/** Inquiries of the landing page against PostgreSQL: storing, the operator's list and handling, and who sees them. */
class InquiryDatabaseTest {

    private static TestMaterial material;
    private static TestDatabase database;
    private static TestStorage testStorage;
    private static Storage storage;
    private static InquiryService inquiries;
    private static final Instant NOW = Instant.parse("2026-12-26T12:00:00Z");

    @BeforeAll
    static void start() {
        material = TestMaterial.create();
        database = TestDatabase.dedicated("localhost");
        testStorage = new TestStorage(database, material);
        storage = testStorage.storage();
        inquiries = new InquiryService(storage, TestAuditLogs.real(), Clock.fixed(NOW, ZoneOffset.UTC));
    }

    @AfterAll
    static void stop() {
        testStorage.close();
        database.close();
        material.close();
    }

    private static InquiryService.NewInquiry inquiry(String name) {
        return new InquiryService.NewInquiry("  " + name + " ", "School 12", "+998 50 702 21 71", 30,
                "Two rooms,\nthirty computers.", "ru");
    }

    @Test
    void anInquiryIsStoredListedHandledAndAudited() {
        UUID first = inquiries.submit(inquiry("Aziza"));
        UUID second = inquiries.submit(new InquiryService.NewInquiry("Bek", " ", "998901234567", null, null, null));

        InquiryService.Page all = inquiries.list(null, null, null);
        assertThat(all.items()).extracting(InquiryService.Inquiry::id).contains(first, second);
        InquiryService.Inquiry stored = all.items().stream().filter(i -> i.id().equals(first)).findFirst()
                .orElseThrow();
        assertThat(stored.name()).isEqualTo("Aziza");
        assertThat(stored.organization()).isEqualTo("School 12");
        assertThat(stored.message()).isEqualTo("Two rooms,\nthirty computers.");
        assertThat(stored.language()).isEqualTo("ru");
        assertThat(stored.state()).isEqualTo("new");
        assertThat(stored.revision()).isEqualTo(1);
        InquiryService.Inquiry bare = all.items().stream().filter(i -> i.id().equals(second)).findFirst()
                .orElseThrow();
        assertThat(bare.organization()).isNull();
        assertThat(bare.computers()).isNull();
        assertThat(bare.language()).isEqualTo("uz");
        long open = all.open();

        OperatorActor actor = new OperatorActor(UUID.randomUUID(), "First Operator", "127.0.0.1", "req-inquiry");
        assertThat(inquiries.changeState(first, "contacted", 7, actor))
                .isEqualTo(new InquiryService.StateChange.Stale(1));
        InquiryService.StateChange changed = inquiries.changeState(first, "contacted", 1, actor);
        assertThat(changed).isInstanceOfSatisfying(InquiryService.StateChange.Changed.class, c -> {
            assertThat(c.inquiry().state()).isEqualTo("contacted");
            assertThat(c.inquiry().revision()).isEqualTo(2);
            assertThat(c.inquiry().changedByName()).isEqualTo("First Operator");
        });
        assertThat(inquiries.changeState(UUID.randomUUID(), "closed", 1, actor))
                .isEqualTo(new InquiryService.StateChange.NotFound());

        assertThat(inquiries.list(null, null, null).open()).isEqualTo(open - 1);
        assertThat(inquiries.list("contacted", null, null).items()).extracting(InquiryService.Inquiry::id)
                .containsExactly(first);
        assertThat(database.admin("classguard", "SELECT count(*) FROM audit.platform_record"
                + " WHERE action = 'inquiry.state_changed' AND target_id = '" + first + "'")).isEqualTo("1");
    }

    @Test
    void pagesFollowTheCursor() {
        for (int i = 0; i < 5; i++) {
            inquiries.submit(inquiry("Page " + i));
        }
        InquiryService.Page one = inquiries.list(null, null, 2);
        assertThat(one.items()).hasSize(2);
        assertThat(one.next()).isNotNull();
        InquiryService.Page two = inquiries.list(null, one.next(), 2);
        assertThat(two.items()).hasSize(2).doesNotContainAnyElementsOf(one.items());
        assertThatThrownBy(() -> inquiries.list(null, "nonsense", 2)).isInstanceOf(InvalidInput.class);
    }

    @Test
    void badValuesAreRefusedWithTheField() {
        List<Object[]> cases = List.of(
                new Object[] {new InquiryService.NewInquiry(" ", null, "+998507022171", null, null, "uz"), "name"},
                new Object[] {new InquiryService.NewInquiry("A", null, "call me", null, null, "uz"), "phone"},
                new Object[] {new InquiryService.NewInquiry("A", null, "12-34", null, null, "uz"), "phone"},
                new Object[] {new InquiryService.NewInquiry("A", null, "+998507022171", 0, null, "uz"), "computers"},
                new Object[] {new InquiryService.NewInquiry("A", null, "+998507022171", null, "x".repeat(2001), "uz"),
                        "message"},
                new Object[] {new InquiryService.NewInquiry("A\u0000", null, "+998507022171", null, null, "uz"),
                        "name"},
                new Object[] {new InquiryService.NewInquiry("A", null, "+998507022171", null, null, "de"),
                        "language"});
        for (Object[] c : cases) {
            assertThatThrownBy(() -> inquiries.submit((InquiryService.NewInquiry) c[0]))
                    .isInstanceOfSatisfying(InvalidInput.class, e -> assertThat(e.field()).isEqualTo(c[1]));
        }
    }

    @Test
    void anOrganizationNeverSeesInquiries() {
        inquiries.submit(inquiry("Hidden"));
        OrganizationId organization = new OrganizationId(UUID.randomUUID());
        List<?> rows = storage.inOrganization(organization, Access.READ_ONLY,
                s -> s.query("SELECT 1 AS one FROM app.inquiry"));
        assertThat(rows).isEmpty();
    }
}
