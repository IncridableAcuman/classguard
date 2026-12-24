package uz.classguard.platform.internal.storage;

import javax.sql.DataSource;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;
import uz.classguard.platform.api.Access;
import uz.classguard.platform.api.OrganizationId;
import uz.classguard.platform.api.Storage;
import uz.classguard.platform.api.Work;

/**
 * B-STORE (P3-12 V2). Each call is one transaction; its first statement sets both context values with
 * {@code is_local = true}, so that they end with the transaction and can never reach a later user of the
 * pooled connection (§B8.1).
 */
public final class JdbcStorage implements Storage {

    /** Name of the organization setting read by the row rules. */
    public static final String ORGANIZATION_SETTING = "classguard.organization_id";
    /** Name of the context mark: {@code organization} or {@code platform}. */
    public static final String CONTEXT_SETTING = "classguard.context";

    private static final String SET_CONTEXT = "SELECT set_config('" + ORGANIZATION_SETTING + "', ?, true), "
            + "set_config('" + CONTEXT_SETTING + "', ?, true)";

    private final JdbcClient jdbc;
    private final TransactionTemplate readWrite;
    private final TransactionTemplate readOnly;

    public JdbcStorage(DataSource dataSource, PlatformTransactionManager transactions, PoolSettings settings) {
        this.jdbc = JdbcClient.create(dataSource);
        this.readWrite = template(transactions, settings, false);
        this.readOnly = template(transactions, settings, true);
    }

    @Override
    public <T> T inOrganization(OrganizationId organization, Access access, Work<T> work) {
        java.util.Objects.requireNonNull(organization, "organization");
        return run(organization, access, work);
    }

    @Override
    public <T> T inPlatform(Access access, Work<T> work) {
        return run(null, access, work);
    }

    private <T> T run(OrganizationId organization, Access access, Work<T> work) {
        java.util.Objects.requireNonNull(access, "access");
        java.util.Objects.requireNonNull(work, "work");
        if (TransactionSynchronizationManager.isActualTransactionActive()) {
            throw new IllegalStateException("storage calls may not be nested");
        }
        TransactionTemplate template = access == Access.READ_ONLY ? readOnly : readWrite;
        try {
            return template.execute(status -> {
                jdbc.sql(SET_CONTEXT)
                        .param(organization == null ? "" : organization.value().toString())
                        .param(organization == null ? "platform" : "organization")
                        .query().singleRow();
                JdbcSession session = new JdbcSession(jdbc, status, organization);
                try {
                    return work.run(session);
                } finally {
                    session.close();
                }
            });
        } catch (IllegalStateException | IllegalArgumentException e) {
            throw e;
        } catch (RuntimeException e) {
            throw ErrorMapping.map(e);
        }
    }

    private static TransactionTemplate template(PlatformTransactionManager transactions, PoolSettings settings,
            boolean readOnly) {
        TransactionTemplate template = new TransactionTemplate(transactions);
        template.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRED);
        template.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);
        template.setTimeout(Math.toIntExact(settings.transactionTimeout().toSeconds()));
        template.setReadOnly(readOnly);
        return template;
    }
}
