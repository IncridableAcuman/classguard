import { request } from './client';
import type {
  AccessRecovery,
  AccessRecoveryLost,
  AccessRecoveryOverview,
  RecoveryContact,
  StartedAccessRecovery,
  DeviceSettingResult,
  PolicyResults,
  SettingResult,
  Compliance,
  Dashboard,
  DashboardDay,
  DashboardWidget,
  DashboardWidgets,
  DeviceMetricSeries,
  MetricRange,
  DiskHistory,
  Monitoring,
  RuleLevelAssignment,
  RuleLevels,
  AssignmentAnswer,
  AuditEvent,
  ListedPolicy,
  Policy,
  PolicySettings,
  CreatedEnrollmentToken,
  CreatedRoomEnrollmentCode,
  RoomEnrollmentCode,
  Device,
  DeviceChange,
  DeviceDetails,
  DeviceEvent,
  DeviceInventory,
  DeviceSoftware,
  DeviceFilter,
  DeviceTagUse,
  EnrollmentToken,
  EnrollmentTokenState,
  Group,
  Branch,
  Building,
  Department,
  DepartmentDetails,
  Floor,
  MembershipChange,
  ListedOrganization,
  OrganizationKind,
  OrganizationSettings,
  Room,
  RoomDeviceChange,
  ListedSiteRules,
  NewLesson,
  EffectiveRules,
  RoomLive,
  Timetable,
  TimetableSettings,
  SiteRules,
  SiteRuleMode,
  AppMode,
  RoomRef,
  Me,
  MemberChange,
  Page,
  SignInAnswer,
  FactorRegistration,
  SecondStepAnswer,
  OwnFactor,
  SecurityNotice,
  SecurityEvents,
} from './types';

/** Every route the console uses, once (api/openapi.yaml). */
export const api = {
  signIn: (signInName: string, email: string, password: string) =>
    request<SignInAnswer>('/api/v1/session', { method: 'POST', body: { signInName, email, password } }),
  signOut: () => request<void>('/api/v1/session', { method: 'DELETE' }),
  operatorSignIn: (email: string, password: string) =>
    request<SignInAnswer>('/api/v1/operator-session', { method: 'POST', body: { email, password } }),
  // D-181: the second step; the pending step is an HttpOnly cookie the console never sees.
  startFactorRegistration: () => request<FactorRegistration>('/api/v1/session/factor/registration', { method: 'POST' }),
  completeSecondStep: (code: string) =>
    request<SecondStepAnswer>('/api/v1/session/factor', { method: 'POST', body: { code } }),
  verifySession: (code: string) => request<void>('/api/v1/session/verify', { method: 'POST', body: { code } }),
  ownFactor: (signal?: AbortSignal) => request<OwnFactor>('/api/v1/me/factor', { signal }),
  newRecoveryCodes: () =>
    request<{ recoveryCodes: string[] }>('/api/v1/me/factor/recovery-codes', { method: 'POST' }),
  ownNotices: () => request<{ items: SecurityNotice[]; unread: number }>('/api/v1/me/notices'),
  markNoticesRead: (ids?: string[]) =>
    request<{ marked: number }>('/api/v1/me/notices/read', { method: 'POST', body: ids ? { ids } : {} }),
  /** 204 at once (undefined), or 202 with effectiveAt when it waits 24 hours (FR-IAM-009/4). */
  resetUserFactor: (id: string, reason?: string) =>
    request<{ effectiveAt: string } | undefined>(`/api/v1/users/${encodeURIComponent(id)}/factor-reset`,
      { method: 'POST', body: { reason } }),
  me: (signal?: AbortSignal) => request<Me>('/api/v1/me', { signal }),

  devices: (filter: DeviceFilter, signal?: AbortSignal) =>
    request<Page<Device>>('/api/v1/devices', { query: { ...filter }, signal }),
  device: (id: string, signal?: AbortSignal) =>
    request<DeviceDetails>(`/api/v1/devices/${encodeURIComponent(id)}`, { signal }),
  deviceEvents: (id: string, query: { type?: string; cursor?: string; limit?: number }, signal?: AbortSignal) =>
    request<Page<DeviceEvent>>(`/api/v1/devices/${encodeURIComponent(id)}/events`, { query, signal }),
  deviceInventory: (id: string, signal?: AbortSignal) =>
    request<{ inventory: DeviceInventory | null }>(`/api/v1/devices/${encodeURIComponent(id)}/inventory`, { signal }),
  /** FR-INV-001 on request (D-239): a task of kind inventory; the agent reports within minutes while online. */
  requestInventory: (id: string) =>
    request<{ taskId: string }>(`/api/v1/devices/${encodeURIComponent(id)}/inventory-request`, { method: 'POST' }),
  deviceDiskHistory: (id: string, days: 30 | 90 | 365, signal?: AbortSignal) =>
    request<{ disks: DiskHistory[] }>(`/api/v1/devices/${encodeURIComponent(id)}/disk-history`, { query: { days: String(days) }, signal }),
  deviceMetrics: (id: string, range: MetricRange, signal?: AbortSignal) =>
    request<DeviceMetricSeries>(`/api/v1/devices/${encodeURIComponent(id)}/metrics`, { query: { range }, signal }),
  /** Map 20.2 (D-250): one branch or room; history, rule sets and assignments stay the whole organization. */
  dashboard: (place: { branchId?: string; roomId?: string } = {}, signal?: AbortSignal) =>
    request<Dashboard>('/api/v1/dashboard', { query: { ...place }, signal }),
  dashboardHistory: (days: number, signal?: AbortSignal) =>
    request<{ days: number; items: DashboardDay[] }>('/api/v1/dashboard/history', { query: { days }, signal }),
  dashboardWidgets: (signal?: AbortSignal) => request<DashboardWidgets>('/api/v1/me/dashboard-widgets', { signal }),
  saveDashboardWidgets: (widgets: DashboardWidget[], revision: number) =>
    request<DashboardWidgets>('/api/v1/me/dashboard-widgets', { method: 'PUT', body: { widgets, revision } }),
  monitoring: (filter: { branchId?: string; roomId?: string }, signal?: AbortSignal) =>
    request<Monitoring>('/api/v1/monitoring', { query: filter, signal }),
  deviceSoftware: (id: string, signal?: AbortSignal) =>
    request<{ software: DeviceSoftware | null }>(`/api/v1/devices/${encodeURIComponent(id)}/software`, { signal }),
  /** Map 5.16 (D-248): the tags of the reached devices, for the tag filter. */
  deviceTags: (signal?: AbortSignal) =>
    request<{ items: DeviceTagUse[] }>('/api/v1/device-tags', { signal }),
  /** Map 5.16 (D-248): replaces the device's tags (at most 10). */
  changeDeviceTags: (id: string, tags: string[], revision: number) =>
    request<DeviceDetails>(`/api/v1/devices/${encodeURIComponent(id)}`, {
      method: 'PATCH',
      body: { tags, revision },
    }),
  changeOwnership: (id: string, ownership: 'corporate', revision: number) =>
    request<DeviceDetails>(`/api/v1/devices/${encodeURIComponent(id)}`, {
      method: 'PATCH',
      body: { ownership, revision },
    }),
  revoke: (id: string, reason: string) =>
    request<DeviceChange>(`/api/v1/devices/${encodeURIComponent(id)}/revoke`, { method: 'POST', body: { reason } }),
  retire: (id: string, reason: string) =>
    request<DeviceChange>(`/api/v1/devices/${encodeURIComponent(id)}/retire`, { method: 'POST', body: { reason } }),

  groups: (cursor?: string, signal?: AbortSignal) =>
    request<Page<Group>>('/api/v1/groups', { query: { cursor, limit: 200 }, signal }),
  createGroup: (name: string) => request<Group>('/api/v1/groups', { method: 'POST', body: { name } }),
  renameGroup: (id: string, name: string, revision: number) =>
    request<Group>(`/api/v1/groups/${encodeURIComponent(id)}`, { method: 'PATCH', body: { name, revision } }),
  deleteGroup: (id: string, confirm = false) =>
    request<void>(`/api/v1/groups/${encodeURIComponent(id)}`, {
      method: 'DELETE',
      query: confirm ? { confirm: true } : undefined,
    }),
  changeMembers: (id: string, change: { add?: string[]; remove?: string[]; previewOnly?: boolean }) =>
    request<MemberChange>(`/api/v1/groups/${encodeURIComponent(id)}/members`, { method: 'POST', body: change }),

  branches: (signal?: AbortSignal) => request<{ items: Branch[] }>('/api/v1/branches', { signal }),
  createBranch: (name: string) => request<Branch>('/api/v1/branches', { method: 'POST', body: { name } }),
  renameBranch: (id: string, name: string, revision: number) =>
    request<Branch>(`/api/v1/branches/${encodeURIComponent(id)}`, { method: 'PATCH', body: { name, revision } }),
  deleteBranch: (id: string) => request<void>(`/api/v1/branches/${encodeURIComponent(id)}`, { method: 'DELETE' }),
  createRoom: (branchId: string, name: string) =>
    request<Room>(`/api/v1/branches/${encodeURIComponent(branchId)}/rooms`, { method: 'POST', body: { name } }),
  room: (id: string, signal?: AbortSignal) => request<Room>(`/api/v1/rooms/${encodeURIComponent(id)}`, { signal }),
  renameRoom: (id: string, name: string, revision: number) =>
    request<Room>(`/api/v1/rooms/${encodeURIComponent(id)}`, { method: 'PATCH', body: { name, revision } }),
  deleteRoom: (id: string) => request<void>(`/api/v1/rooms/${encodeURIComponent(id)}`, { method: 'DELETE' }),
  createBuilding: (branchId: string, name: string) =>
    request<Building>(`/api/v1/branches/${encodeURIComponent(branchId)}/buildings`, { method: 'POST', body: { name } }),
  renameBuilding: (id: string, name: string, revision: number) =>
    request<Building>(`/api/v1/buildings/${encodeURIComponent(id)}`, { method: 'PATCH', body: { name, revision } }),
  deleteBuilding: (id: string) => request<void>(`/api/v1/buildings/${encodeURIComponent(id)}`, { method: 'DELETE' }),
  createFloor: (buildingId: string, name: string, level: number) =>
    request<Floor>(`/api/v1/buildings/${encodeURIComponent(buildingId)}/floors`, { method: 'POST', body: { name, level } }),
  changeFloor: (id: string, name: string, level: number, revision: number) =>
    request<Floor>(`/api/v1/floors/${encodeURIComponent(id)}`, { method: 'PATCH', body: { name, level, revision } }),
  deleteFloor: (id: string) => request<void>(`/api/v1/floors/${encodeURIComponent(id)}`, { method: 'DELETE' }),
  placeRoom: (id: string, buildingId: string | null, floorId: string | null, revision: number) =>
    request<Room>(`/api/v1/rooms/${encodeURIComponent(id)}/place`, { method: 'PUT', body: { buildingId, floorId, revision } }),
  departments: (signal?: AbortSignal) => request<{ items: Department[] }>('/api/v1/departments', { signal }),
  department: (id: string, signal?: AbortSignal) =>
    request<DepartmentDetails>(`/api/v1/departments/${encodeURIComponent(id)}`, { signal }),
  createDepartment: (name: string, description: string) =>
    request<Department>('/api/v1/departments', { method: 'POST', body: { name, description } }),
  changeDepartment: (id: string, name: string, description: string, revision: number) =>
    request<Department>(`/api/v1/departments/${encodeURIComponent(id)}`, { method: 'PATCH', body: { name, description, revision } }),
  deleteDepartment: (id: string) => request<void>(`/api/v1/departments/${encodeURIComponent(id)}`, { method: 'DELETE' }),
  changeDepartmentRooms: (id: string, change: { add?: string[]; remove?: string[] }) =>
    request<MembershipChange>(`/api/v1/departments/${encodeURIComponent(id)}/rooms`, { method: 'POST', body: change }),
  changeDepartmentMembers: (id: string, change: { add?: string[]; remove?: string[] }) =>
    request<MembershipChange>(`/api/v1/departments/${encodeURIComponent(id)}/members`, { method: 'POST', body: change }),
  changeRoomDevices: (id: string, change: { add?: string[]; remove?: string[] }) =>
    request<RoomDeviceChange>(`/api/v1/rooms/${encodeURIComponent(id)}/devices`, { method: 'POST', body: change }),

  siteRules: (signal?: AbortSignal) => request<{ items: ListedSiteRules[] }>('/api/v1/site-rules', { signal }),
  siteRuleSet: (id: string, signal?: AbortSignal) =>
    request<SiteRules>(`/api/v1/site-rules/${encodeURIComponent(id)}`, { signal }),
  createSiteRules: (name: string, mode: SiteRuleMode, template?: string) =>
    request<SiteRules>('/api/v1/site-rules', { method: 'POST', body: template ? { name, mode, template } : { name, mode } }),
  alerts: (state: 'open' | 'closed', signal?: AbortSignal) =>
    request<{ items: DeviceAlert[]; fresh: number }>(`/api/v1/alerts?state=${state}`, { signal }),
  acknowledgeAlert: (id: string) =>
    request<void>(`/api/v1/alerts/${encodeURIComponent(id)}/acknowledge`, { method: 'POST' }),
  alertSettings: (signal?: AbortSignal) => request<AlertSettings>('/api/v1/alert-settings', { signal }),
  changeAlertSettings: (disabledKinds: AlertKind[], escalateAfterMinutes: number, revision: number) =>
    request<AlertSettings>('/api/v1/alert-settings', {
      method: 'PUT', body: { disabledKinds, escalateAfterMinutes, revision },
    }),
  alertPreferences: (signal?: AbortSignal) => request<AlertPreferences>('/api/v1/me/alert-preferences', { signal }),
  changeAlertPreferences: (mutedKinds: AlertKind[], email: boolean) =>
    request<AlertPreferences>('/api/v1/me/alert-preferences', { method: 'PUT', body: { mutedKinds, email } }),
  emailSettings: (signal?: AbortSignal) => request<EmailSettings>('/api/v1/email-settings', { signal }),
  changeEmailSettings: (change: EmailSettingsChange) =>
    request<EmailSettings>('/api/v1/email-settings', { method: 'PUT', body: change }),
  testEmail: () => request<EmailTestResult>('/api/v1/email-settings/test', { method: 'POST' }),
  emailMessages: (signal?: AbortSignal) =>
    request<{ items: EmailMessage[] }>('/api/v1/email-messages', { signal }),
  reports: (signal?: AbortSignal) =>
    request<{ items: ReportEntry[]; canExport: boolean; canSchedule: boolean }>('/api/v1/reports', { signal }),
  report: (id: string, period: { from?: string; to?: string }, signal?: AbortSignal) =>
    request<BuiltReport>(`/api/v1/reports/${encodeURIComponent(id)}`, { query: period, signal }),
  reportSchedules: (signal?: AbortSignal) =>
    request<{ items: ReportSchedule[] }>('/api/v1/report-schedules', { signal }),
  createReportSchedule: (reportId: string, frequency: 'daily' | 'weekly', periodDays?: number,
    recipients: string[] = []) =>
    request<ReportSchedule>('/api/v1/report-schedules', { method: 'POST',
      body: { reportId, frequency, ...(periodDays ? { periodDays } : {}),
        ...(recipients.length > 0 ? { recipients } : {}) } }),
  changeReportRecipients: (id: string, recipients: string[]) =>
    request<ReportSchedule>(`/api/v1/report-schedules/${encodeURIComponent(id)}`, { method: 'PATCH',
      body: { recipients } }),
  reportRecipients: (reportId: string, signal?: AbortSignal) =>
    request<ReportRecipientChoice>('/api/v1/report-recipients', { query: { reportId }, signal }),
  removeReportSchedule: (id: string) =>
    request<void>(`/api/v1/report-schedules/${encodeURIComponent(id)}`, { method: 'DELETE' }),
  reportRuns: (signal?: AbortSignal) => request<{ items: ReportRun[] }>('/api/v1/report-runs', { signal }),
  unwantedSoftware: (signal?: AbortSignal) =>
    request<{ items: UnwantedPattern[] }>('/api/v1/unwanted-software', { signal }),
  unwantedFindings: (signal?: AbortSignal) =>
    request<{ items: UnwantedFinding[]; truncated: boolean }>('/api/v1/unwanted-software/findings', { signal }),
  addUnwantedSoftware: (pattern: string, note: string | null) =>
    request<UnwantedPattern>('/api/v1/unwanted-software', { method: 'POST', body: note ? { pattern, note } : { pattern } }),
  removeUnwantedSoftware: (id: string) =>
    request<void>(`/api/v1/unwanted-software/${encodeURIComponent(id)}`, { method: 'DELETE' }),
  siteRuleTemplates: (signal?: AbortSignal) =>
    request<{ items: SiteRuleTemplate[] }>('/api/v1/site-rule-templates', { signal }),
  changeSiteRules: (id: string, change: { name?: string; mode?: SiteRuleMode; domains?: string[]; pages?: string[]; appMode?: AppMode; apps?: string[]; categories?: string[]; revision: number }) =>
    request<SiteRules>(`/api/v1/site-rules/${encodeURIComponent(id)}`, { method: 'PATCH', body: change }),
  publishSiteRules: (id: string, revision: number) =>
    request<{ version: number; revision: number }>(`/api/v1/site-rules/${encodeURIComponent(id)}/versions`, {
      method: 'POST',
      body: { revision },
    }),
  assignSiteRules: (id: string, roomIds: string[]) =>
    request<{ rooms: RoomRef[]; movedFromOtherSets: RoomRef[] }>(`/api/v1/site-rules/${encodeURIComponent(id)}/rooms`, {
      method: 'PUT',
      body: { roomIds },
    }),
  archiveSiteRules: (id: string) =>
    request<void>(`/api/v1/site-rules/${encodeURIComponent(id)}`, { method: 'DELETE' }),
  ruleLevels: (signal?: AbortSignal) => request<RuleLevels>('/api/v1/site-rule-levels', { signal }),
  /** Sets (or with ruleSetId null ends) the rule set of a level; 204 gives undefined. */
  assignRuleLevel: (level: 'organization' | 'branch' | 'group' | 'device', id: string | null, ruleSetId: string | null,
    priority?: number | null) => {
    const path = level === 'organization' ? '/api/v1/site-rule-levels/organization'
      : `/api/v1/${level === 'branch' ? 'branches' : level === 'group' ? 'groups' : 'devices'}/${encodeURIComponent(id ?? '')}/site-rules`;
    const body: { ruleSetId: string | null; priority?: number | null } = { ruleSetId };
    if (level === 'group') body.priority = ruleSetId === null ? null : priority ?? null;
    return request<RuleLevelAssignment | undefined>(path, { method: 'PUT', body });
  },
  compliance: (filter: { branchId?: string; roomId?: string }, signal?: AbortSignal) =>
    request<Compliance>('/api/v1/site-rule-compliance', { query: filter, signal }),

  timetable: (roomId: string, signal?: AbortSignal) =>
    request<Timetable>(`/api/v1/rooms/${encodeURIComponent(roomId)}/timetable`, { signal }),
  replaceTimetable: (roomId: string, lessons: NewLesson[], revision: number) =>
    request<Timetable>(`/api/v1/rooms/${encodeURIComponent(roomId)}/timetable`, {
      method: 'PUT',
      body: { lessons, revision },
    }),
  roomLive: (roomId: string, signal?: AbortSignal) =>
    request<RoomLive>(`/api/v1/rooms/${encodeURIComponent(roomId)}/live`, { signal }),
  effectiveRules: (deviceId: string, signal?: AbortSignal) =>
    request<EffectiveRules>(`/api/v1/devices/${encodeURIComponent(deviceId)}/effective-rules`, { signal }),
  deviceSettingResults: (deviceId: string, signal?: AbortSignal) =>
    request<{ items: DeviceSettingResult[] }>(`/api/v1/devices/${encodeURIComponent(deviceId)}/setting-results`, { signal }),
  policyResults: (id: string, result: SettingResult | null, cursor?: string | null, signal?: AbortSignal) =>
    request<PolicyResults>(`/api/v1/policies/${encodeURIComponent(id)}/results`, {
      query: { result: result ?? undefined, cursor: cursor ?? undefined },
      signal,
    }),
  timetableSettings: (signal?: AbortSignal) => request<TimetableSettings>('/api/v1/timetable-settings', { signal }),
  changeTimetableSettings: (timeZone: string, revision: number) =>
    request<TimetableSettings>('/api/v1/timetable-settings', { method: 'PUT', body: { timeZone, revision } }),

  policies: (cursor?: string, signal?: AbortSignal) =>
    request<Page<ListedPolicy>>('/api/v1/policies', { query: { cursor, limit: 200 }, signal }),
  policy: (id: string, signal?: AbortSignal) =>
    request<Policy>(`/api/v1/policies/${encodeURIComponent(id)}`, { signal }),
  createPolicy: (name: string, settings: PolicySettings) =>
    request<Policy>('/api/v1/policies', { method: 'POST', body: { name, settings } }),
  changePolicy: (id: string, change: { name?: string; settings?: PolicySettings }, revision: number) =>
    request<Policy>(`/api/v1/policies/${encodeURIComponent(id)}`, {
      method: 'PATCH',
      body: { ...change, revision },
    }),
  archivePolicy: (id: string) =>
    request<void>(`/api/v1/policies/${encodeURIComponent(id)}`, { method: 'DELETE' }),
  publishPolicy: (id: string, revision: number) =>
    request<{ version: number; revision: number }>(`/api/v1/policies/${encodeURIComponent(id)}/versions`, {
      method: 'POST',
      body: { revision },
    }),
  restorePolicyVersion: (id: string, restoreVersion: number) =>
    request<{ version: number; revision: number }>(`/api/v1/policies/${encodeURIComponent(id)}/versions`, {
      method: 'POST',
      body: { restoreVersion },
    }),
  assignPolicy: (id: string, groupIds: string[], previewOnly: boolean) =>
    request<AssignmentAnswer>(`/api/v1/policies/${encodeURIComponent(id)}/assignments`, {
      method: 'PUT',
      body: { groupIds, previewOnly },
    }),

  auditForTarget: (target: string, signal?: AbortSignal) =>
    request<Page<AuditEvent>>('/api/v1/audit-events', { query: { target, limit: 50 }, signal }),
  organization: (signal?: AbortSignal) => request<OrganizationSettings>('/api/v1/organization', { signal }),
  renameOrganization: (name: string, revision: number) =>
    request<OrganizationSettings>('/api/v1/organization', { method: 'PATCH', body: { name, revision } }),
  organizations: (cursor: string | undefined, signal?: AbortSignal) =>
    request<Page<ListedOrganization>>('/api/v1/organizations', { query: { cursor, limit: 50 }, signal }),
  /** D-232: the first owner gets an account with a one-time password, shown once. */
  createOrganization: (body: { name: string; signInName: string; ownerEmail: string; ownerName: string; recoveryContact: string | null; kind?: OrganizationKind }) =>
    request<{ id: string; ownerTemporaryPassword: string }>('/api/v1/organizations', { method: 'POST', body }),
  /** FR-IAM-006 (D-247): the operator's view of an organization's recovery contact and access recoveries. */
  accessRecoveryOverview: (id: string, signal?: AbortSignal) =>
    request<AccessRecoveryOverview>(`/api/v1/organizations/${encodeURIComponent(id)}/access-recovery`, { signal }),
  startAccessRecovery: (id: string, body: { ownerEmail: string; lost: AccessRecoveryLost; contactNote: string }) =>
    request<StartedAccessRecovery>(`/api/v1/organizations/${encodeURIComponent(id)}/access-recovery`, { method: 'POST', body }),
  /** The owner's view: open recoveries and those of the last 30 days. */
  accessRecoveries: (signal?: AbortSignal) => request<{ items: AccessRecovery[] }>('/api/v1/access-recoveries', { signal }),
  stopAccessRecovery: (id: string) =>
    request<void>(`/api/v1/access-recoveries/${encodeURIComponent(id)}`, { method: 'DELETE' }),
  recoveryContact: (signal?: AbortSignal) => request<RecoveryContact>('/api/v1/organization/recovery-contact', { signal }),
  changeRecoveryContact: (contact: string | null) =>
    request<RecoveryContact>('/api/v1/organization/recovery-contact', { method: 'PUT', body: { contact } }),
  changeOrganizationState: (id: string, state: 'active' | 'suspended', reason: string) =>
    request<{ id: string; state: string }>(`/api/v1/organizations/${encodeURIComponent(id)}`, { method: 'PATCH', body: { state, reason } }),
  securityEvents: (days: number, signal?: AbortSignal) =>
    request<SecurityEvents>('/api/v1/security-events', { query: { days }, signal }),
  auditEvents: (filter: { from?: string; to?: string; action?: string; actor?: string; target?: string; cursor?: string },
    signal?: AbortSignal) =>
    request<Page<AuditEvent>>('/api/v1/audit-events', { query: { ...filter, limit: 50 }, signal }),

  enrollmentTokens: (state: EnrollmentTokenState | undefined, cursor?: string, signal?: AbortSignal) =>
    request<Page<EnrollmentToken>>('/api/v1/enrollment-tokens', { query: { state, cursor, limit: 50 }, signal }),
  createEnrollmentTokens: (count: number, label: string | null) =>
    request<{ tokens: CreatedEnrollmentToken[] }>('/api/v1/enrollment-tokens', {
      method: 'POST',
      body: label ? { count, label } : { count },
    }),
  cancelEnrollmentToken: (id: string) =>
    request<void>(`/api/v1/enrollment-tokens/${encodeURIComponent(id)}`, { method: 'DELETE' }),

  roomEnrollmentCodes: (roomId: string, signal?: AbortSignal) =>
    request<{ items: RoomEnrollmentCode[]; serverTime: string }>(
      `/api/v1/rooms/${encodeURIComponent(roomId)}/enrollment-codes`, { signal }),
  createRoomEnrollmentCode: (roomId: string, maxUses: number, label: string | null) =>
    request<CreatedRoomEnrollmentCode>(`/api/v1/rooms/${encodeURIComponent(roomId)}/enrollment-codes`, {
      method: 'POST',
      body: label ? { maxUses, label } : { maxUses },
    }),
  cancelRoomEnrollmentCode: (id: string) =>
    request<void>(`/api/v1/room-enrollment-codes/${encodeURIComponent(id)}`, { method: 'DELETE' }),
};

/** A ready-made starting list for a website rule set (POL-01, GET /api/v1/site-rule-templates). */
export interface SiteRuleTemplate {
  id: string;
  name: string;
  description: string;
  domains: string[];
}

/** A name pattern of unwanted software (APP-01, GET /api/v1/unwanted-software). */
export interface UnwantedPattern {
  id: string;
  pattern: string;
  note: string | null;
  createdAt: string;
  createdByName: string;
  devices: number;
}

/** A program on a device that matches an unwanted pattern (GET /api/v1/unwanted-software/findings). */
export interface UnwantedFinding {
  deviceId: string;
  deviceName: string;
  program: string;
  version: string | null;
  patternId: string;
  pattern: string;
}

/** Kinds of device alerts (map section 12). */
export type AlertKind = 'offline_long' | 'metrics_missing' | 'agent_restarts' | 'rules_failing' | 'disk_low'
  | 'cpu_high' | 'memory_high' | 'suspected_copy' | 'disk_health' | 'battery_worn';

/** An alert on a device (GET /api/v1/alerts). */
export interface DeviceAlert {
  id: string;
  deviceId: string;
  deviceName: string;
  kind: AlertKind;
  level: 'warning' | 'critical';
  openedAt: string;
  seenAt: string;
  closedAt: string | null;
  acknowledgedAt: string | null;
  acknowledgedByName: string | null;
  /** When nobody had acknowledged it for the escalation delay (D-226). */
  escalatedAt: string | null;
}

/** The kinds an organization does not raise and the escalation delay (GET /api/v1/alert-settings). */
export interface AlertSettings {
  disabledKinds: AlertKind[];
  /** 0 = escalation off; else 5 to 1440 minutes. */
  escalateAfterMinutes: number;
  revision: number;
  kinds: AlertKind[];
}

/** A user's own alert choices (GET /api/v1/me/alert-preferences). */
export interface AlertPreferences {
  mutedKinds: AlertKind[];
  email: boolean;
  /** Whether the organization sends e-mail at all. */
  emailAvailable: boolean;
}

/** The organization's SMTP server (map 12.7, D-225); the password is never returned. */
export interface EmailSettings {
  configured: boolean;
  enabled: boolean;
  host: string | null;
  port: number;
  security: 'starttls' | 'tls';
  username: string | null;
  passwordSet: boolean;
  fromAddress: string | null;
  revision: number;
}

/** PUT /api/v1/email-settings; password null keeps the stored one, '' removes it. */
export interface EmailSettingsChange {
  enabled: boolean;
  host: string;
  port: number;
  security: 'starttls' | 'tls';
  username: string | null;
  password: string | null;
  fromAddress: string;
  revision: number;
}

export interface EmailTestResult {
  result: 'sent' | 'failed';
  recipient: string | null;
  failure: string | null;
}

/** An alert e-mail (GET /api/v1/email-messages). */
export interface EmailMessage {
  id: string;
  reason: 'alert_opened' | 'alert_escalated' | 'test';
  recipient: string;
  subject: string;
  createdAt: string;
  state: 'queued' | 'sent' | 'failed';
  attempts: number;
  finishedAt: string | null;
  failure: string | null;
}

/** A report of the catalog (map section 15). */
export interface ReportEntry {
  id: string;
  title: string;
  description: string;
  permission: string;
  /** Covers a period; otherwise the state now. */
  periodic: boolean;
}

/** A built report: tables of display texts. */
export interface BuiltReport extends ReportEntry {
  from: string | null;
  to: string | null;
  generatedAt: string;
  sections: { title: string; columns: string[]; rows: (string | null)[][] }[];
}

export interface ReportSchedule {
  id: string;
  reportId: string;
  frequency: 'daily' | 'weekly';
  periodDays: number;
  nextRunAt: string;
  createdAt: string;
  createdByName: string;
  /** D-237: users who get each run by e-mail; receives is false when one may no longer get the report. */
  recipients?: { id: string; name: string; receives: boolean }[];
}

export interface ReportRecipientChoice {
  emailAvailable: boolean;
  users: { id: string; name: string }[];
}

export interface ReportRun {
  id: string;
  scheduleId: string | null;
  reportId: string;
  title: string;
  from: string | null;
  to: string | null;
  generatedAt: string;
  rows: number;
}
