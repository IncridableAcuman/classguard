package uz.classguard.organization.api;

/**
 * Creation of an organization (FR-ORG-001, SRS §7.5, DATABASE_ARCHITECTURE §3 way 7). One transaction writes the
 * organization, its first owner invitation, the start of its audit chain and its audit record, then, in the platform
 * context, the platform record. If one of them cannot be stored, nothing is created and the failure is thrown.
 */
public interface OrganizationCreation {

    CreationResult create(NewOrganization input, OperatorActor actor);
}
