package uz.classguard.platform.api;

/**
 * The only way of a module to the database (B-STORE, P3-12 variant V2). Every call is one transaction
 * that this service starts and ends. The first statement of the transaction sets the context; the context
 * is local to the transaction and ends with commit or rollback. A module never sees a connection, and no
 * SQL can run outside a call. Calls may not be nested.
 */
public interface Storage {

    /** Runs the work in the context of one organization: row rules let only its rows through. */
    <T> T inOrganization(OrganizationId organization, Access access, Work<T> work);

    /** Runs the work in the platform context, without an organization. */
    <T> T inPlatform(Access access, Work<T> work);
}
