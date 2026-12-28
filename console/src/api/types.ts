// Contracts of api/openapi.yaml (schemas Me, Device, DeviceDetails, DeviceChange, DeviceEvent, Group, Error,
// AuditEvent, User). Field names are the server's; nothing here is invented.

export type DeviceState = 'pending' | 'active' | 'revoked' | 'retired';
export type Connection = 'online' | 'offline' | 'never_connected' | 'checking';
export type Os = 'linux' | 'windows' | 'macos';
export type Ownership = 'corporate' | 'byod' | 'shared' | 'kiosk';

export interface Me {
  user: { id: string; name: string; email: string };
  organization: { id: string; name: string; signInName: string; kind?: OrganizationKind } | null;
  role: string;
  permissions: string[];
  sessionEndsAt: string;
  notices: unknown[];
  /** Still the administrator's one-time password: the console asks for an own one before anything else. */
  passwordChangeRequired?: boolean;
}

export interface SignInAnswer {
  nextStep: 'register_factor' | 'verify_factor' | 'none';
}

/** A new TOTP secret, shown once during the registration (D-181). */
export interface FactorRegistration {
  secret: string;
  otpauthUri: string;
}

/** The answer of the second step; recoveryCodes only right after a registration (shown once). */
export interface SecondStepAnswer {
  /** register_factor (D-247): the code of an access recovery removed the lost factor; register a new one. */
  nextStep: 'none' | 'register_factor';
  recoveryCodes?: string[];
}

/** The organization's recovery contact (FR-IAM-006, D-247); usableFrom is 7 days after an owner's change. */
export interface RecoveryContact {
  contact: string | null;
  changedAt: string | null;
  usableFrom: string | null;
}

export type AccessRecoveryLost = 'password' | 'factor' | 'both';
export type AccessRecoveryState = 'waiting' | 'ready' | 'completed' | 'stopped' | 'expired';

/** An access recovery by the Platform Operator (FR-IAM-006, D-247); never the code. */
export interface AccessRecovery {
  id: string;
  ownerEmail: string;
  lost: AccessRecoveryLost;
  state: AccessRecoveryState;
  startedAt: string;
  earliestCompletion: string;
  waitHours: 24 | 72;
  startedByName: string | null;
  contact: string;
  contactNote: string;
  finishedAt: string | null;
  finishedByName: string | null;
}

export interface AccessRecoveryOverview {
  contact: string | null;
  contactUsableFrom: string | null;
  items: AccessRecovery[];
}

export interface StartedAccessRecovery {
  id: string;
  code: string;
  earliestCompletion: string;
  waitHours: 24 | 72;
}

/** A security notice of the own account (D-182). */
export interface SecurityNotice {
  id: string;
  kind: string;
  details: Record<string, unknown>;
  createdAt: string;
  readAt: string | null;
}

export interface OwnFactor {
  registered: boolean;
  confirmedAt: string | null;
  recoveryCodesLeft: number;
}

export interface Page<T> {
  items: T[];
  nextCursor: string | null;
  serverTime?: string;
}

export interface Device {
  id: string;
  name: string;
  os: Os;
  connection: Connection;
  stale: boolean;
  lastSeen: string | null;
  state: DeviceState;
  agentVersion: string | null;
  /** Map 5.16 (D-248); older servers may leave it out. */
  tags?: string[];
  /** Map 5.17 (D-273): only in the list, and older servers leave them out. */
  room?: { id: string; name: string; branchId: string; branchName: string } | null;
  session?: { account: string; administrator: boolean } | null;
  addresses?: string[];
}

/** A tag used on reached devices (D-248). */
export interface DeviceTagUse {
  tag: string;
  devices: number;
}

export interface DeviceDetails extends Device {
  osVersion: string | null;
  ownership: Ownership;
  groups: { id: string; name: string }[];
  keyProtection: string | null;
  suspectedCopy: boolean;
  possibleEarlierDevice: string | null;
  createdAt: string;
  activatedAt: string | null;
  revokedAt: string | null;
  retirementRequestedAt: string | null;
  retiredAt: string | null;
  removalConfirmed: boolean | null;
  revision: number;
  /** Metadata of the latest credential: the key's fingerprint, never the key. */
  credential: Credential | null;
  /** The room of the device and its branch (classroom track C-1), or null. */
  room?: { id: string; name: string; branchId: string; branchName: string } | null;
  /** The account signed in now, as the last heartbeat reported it (C-5a, D-174); latest value only, no history. */
  session?: { account: string; administrator: boolean } | null;
}

/** A room of a branch (classroom track C-1); a device is in at most one room. */
export interface Room {
  id: string;
  branchId: string;
  name: string;
  /** Building and floor of the room's branch (D-189), or null. */
  buildingId?: string | null;
  floorId?: string | null;
  /** Department of the room (D-190), or null. */
  departmentId?: string | null;
  deviceCount: number;
  revision: number;
}

/** A floor of a building; `level` orders the floors (0 ground floor, negative below ground). */
export interface Floor {
  id: string;
  buildingId: string;
  name: string;
  level: number;
  revision: number;
}

/** A building of a branch with its floors (map section 3, D-189). */
export interface Building {
  id: string;
  branchId: string;
  name: string;
  floors: Floor[];
  revision: number;
}

export interface Branch {
  id: string;
  name: string;
  rooms: Room[];
  buildings?: Building[];
  revision: number;
}

/** A department (D-190): rooms of any branch and users; gives no access by itself. */
export interface Department {
  id: string;
  name: string;
  description: string;
  roomCount: number;
  memberCount: number;
  revision: number;
}

export interface DepartmentDetails extends Department {
  rooms: { id: string; name: string; branchId: string; branchName: string }[];
  /** Only for a user with user.manage, else null. */
  members: { id: string; name: string; email: string }[] | null;
}

export interface MembershipChange {
  affected: number;
  changed: boolean;
}

/** Website rules (classroom track C-2). `block`: the listed sites are closed; `allow_only`: only they open. */
export type SiteRuleMode = 'block' | 'allow_only';

export interface SiteRuleContent {
  mode: SiteRuleMode;
  /** Each domain also covers its subdomains. */
  domains: string[];
  /** Host and path, with the query, without scheme. */
  pages: string[];
  /** Program rules (map 9.2 to 9.4, D-257); older servers send none, meaning off. */
  appMode?: AppMode;
  /** Program file names (steam.exe) and folders ending with \\ or / . */
  apps?: string[];
  /** Site categories blocked by the agents' DNS filter (map 8.6, D-263); older servers send none. */
  categories?: string[];
}

/** `block`: listed programs are stopped; `allow_only`: only listed programs run in the user's session. */
export type AppMode = 'off' | 'block' | 'allow_only';

export interface RoomRef {
  id: string;
  name: string | null;
}

export interface ListedSiteRules {
  id: string;
  name: string;
  mode: SiteRuleMode;
  entries: number;
  currentVersion: number | null;
  rooms: RoomRef[];
}

/** Map section 7 (D-196 to D-199): the levels a website rule set can be given to, nearest first. */
export type RuleLevel = 'device' | 'group' | 'room' | 'branch' | 'organization';

export interface RuleSetRef {
  id: string;
  name: string;
  /** The current (published) version. */
  version: number;
}

export interface RuleLevelAssignment {
  level: RuleLevel;
  /** Null for the organization. */
  id: string | null;
  name: string;
  ruleSet: RuleSetRef | null;
  /** Only for a group: 1 to 100, the highest wins. */
  priority: number | null;
}

/** GET /api/v1/site-rule-levels. */
export interface RuleLevels {
  organization: RuleSetRef | null;
  branches: RuleLevelAssignment[];
  groups: RuleLevelAssignment[];
  devices: RuleLevelAssignment[];
}

/** One computer of GET /api/v1/site-rule-compliance (map 7.19). */
export interface ComplianceDevice {
  id: string;
  name: string;
  state: string;
  room: RoomRef | null;
  branch: RoomRef | null;
  online: boolean;
  lastSeen: string | null;
  rules: RulesState;
  appliedAt: string | null;
  source: RuleLevelAssignment | null;
}

export interface Compliance {
  serverTime: string;
  total: number;
  summary: Record<RulesState, number>;
  items: ComplianceDevice[];
}

export interface SiteRules {
  /** Only in GET: where else the set is used (map section 7). */
  levels?: RuleLevelAssignment[];
  id: string;
  name: string;
  draft: SiteRuleContent & { published: boolean; changedAt: string; changedBy: string };
  currentVersion: number | null;
  versions: (SiteRuleContent & { version: number; publishedAt: string; publishedBy: { id: string; name: string } })[];
  rooms: RoomRef[];
  createdAt: string;
  archivedAt: string | null;
  revision: number;
}

/** Lesson timetables (classroom track C-3). Weekday 1 is Monday; times are HH:MM of the organization's time zone. */
export interface Lesson {
  id: string;
  weekday: number;
  start: string;
  end: string;
  ruleSet: RoomRef;
}

export interface NewLesson {
  weekday: number;
  start: string;
  end: string;
  ruleSetId: string;
}

export interface Timetable {
  roomId: string;
  roomName: string;
  timeZone: string;
  /** The rule set of the room (website rules), which applies outside lessons. */
  outsideLessons: RoomRef | null;
  lessons: Lesson[];
  revision: number;
  now: { ruleSet: RoomRef | null; lesson: string | null; until: string | null };
}

/** What a computer gets as signed rules (classroom track C-4), shown without the signature. */
export interface EffectiveRules {
  checksum: string;
  keyId: string | null;
  signed: boolean;
  /** What the agent last reported as applied (C-6), or null before it did. */
  applied?: { checksum: string; at: string; current: boolean } | null;
  /** Map 7.10 to 7.12: every level with a set for this computer, nearest first; one wins. */
  resolution?: (RuleLevelAssignment & { wins: boolean; reason: string })[];
  lessonsApply?: boolean;
  content: {
    source?: { level: RuleLevel; id: string | null; name: string } | null;
    room: { id: string; name: string } | null;
    timeZone: string;
    outsideLessons: string | null;
    lessons: { weekday: number; start: string; end: string; ruleSet: string }[];
    ruleSets: Record<string, { name: string; mode: SiteRuleMode; domains: string[]; pages: string[] }>;
    /** D-240: the managed device settings with their winning value and source policies (sorted by name). */
    settings?: Partial<Record<ManagedSetting, EffectiveSetting>>;
  };
}

/** A device setting a policy manages (D-240). */
export type ManagedSetting = 'firewall' | 'screenLockMinutes';

export interface EffectiveSetting {
  value: boolean | number;
  sources: { policyId: string; name: string; version: number }[];
}

/** SRS result terms (D-153). */
export type SettingResult = 'applied' | 'failed' | 'not_supported' | 'pending';

/** The latest result of one managed setting on a device (FR-POL-004). */
export interface DeviceSettingResult {
  setting: ManagedSetting;
  result: SettingResult;
  reason: string | null;
  checksum: string;
  policyId: string | null;
  policyVersion: number | null;
  time: string;
  receivedAt: string;
}

/** One row of a policy's results: a device, a setting and its latest result (FR-POL-004). */
export interface PolicyResult {
  deviceId: string;
  deviceName: string;
  setting: ManagedSetting;
  result: SettingResult;
  reason: string | null;
  version: number | null;
  time: string | null;
}

export interface PolicyResults {
  currentVersion: number;
  items: PolicyResult[];
  nextCursor: string | null;
}

/** How far a computer's applied rules are (C-6). */
export type RulesState = 'current' | 'outdated' | 'waiting' | 'unsigned';

/** One computer of a room now (C-6, GET /api/v1/rooms/{id}/live). */
export interface LiveDevice {
  id: string;
  name: string;
  state: DeviceState;
  online: boolean;
  lastSeen: string | null;
  session: { account: string; administrator: boolean } | null;
  rules: RulesState;
  appliedAt: string | null;
}

export interface RoomLive {
  serverTime: string;
  items: LiveDevice[];
}

export interface TimetableSettings {
  timeZone: string;
  revision: number;
}

export interface RoomDeviceChange {
  affectedDevices: number;
  changed: boolean;
}

export interface Credential {
  fingerprint: string;
  state: 'valid' | 'expired' | 'ended';
  startedAt: string;
  expiresAt: string;
  firstUsedAt: string | null;
  endedAt: string | null;
  endReason: string | null;
  keyProtection: string | null;
}

export interface DeviceChange {
  state: DeviceState;
  retirementRequestedAt: string | null;
  revision: number;
}

/** GET /api/v1/devices/{id}/inventory (schema DeviceInventory, FR-INV-001); every value comes from the device. */
export interface DeviceInventory {
  collectedAt: string;
  receivedAt: string;
  confirmedAt: string;
  hostName: string | null;
  manufacturer: string | null;
  model: string | null;
  serialNumber: string | null;
  processor: string | null;
  processorCores: number | null;
  memoryBytes: number | null;
  diskBytes: number | null;
  diskFreeBytes: number | null;
  systemName: string | null;
  systemVersion: string | null;
  systemBuild: string | null;
  architecture: string | null;
  unknown: Record<string, string>;
  /** FR-INV-002, FR-INV-004 (D-239): null before the agent reported one; a null part is unknown. */
  protection?: DeviceProtection | null;
  /** Map 5.17 (D-273): network adapters; null while not reported, absent from older servers. */
  networks?: { name: string; mac: string; ipv4: string[] }[] | null;
}

export type OnOff = 'on' | 'off';

export interface DeviceProtection {
  receivedAt: string;
  diskEncryption: OnOff | null;
  firewall: OnOff | null;
  screenLock: OnOff | null;
  updatesMissing: number | null;
  updatesCheckedAt: string | null;
  /** Reasons by part: diskEncryption, firewall, screenLock, updates. */
  unknown: Record<string, string>;
}

/** GET /api/v1/devices/{id}/software (FR-INV-001 AC-07.2): the installed programs the agent reported. */
export interface DeviceSoftware {
  collectedAt: string;
  total: number;
  items: { name: string; version: string | null; publisher: string | null }[];
}

export interface DeviceEvent {
  id: string;
  time: string;
  type: string;
  summary: string;
}

export interface Group {
  id: string;
  name: string;
  deviceCount: number;
  policies: string[];
  revision: number;
}

export interface MemberChange {
  affectedPolicies: string[];
  affectedDevices: number;
  changed: boolean;
}

export interface AuditParty {
  kind: string | null;
  id: string | null;
  name: string | null;
}

export interface AuditEvent {
  id: string;
  time: string;
  actor: AuditParty;
  action: string;
  target: AuditParty;
  result: 'success' | 'refused' | 'failed';
  address: string | null;
  chainValue: string;
}

export interface ErrorBody {
  code: string;
  message: string;
  field?: string | null;
  requestId?: string;
}

export interface DeviceFilter {
  search?: string;
  state?: DeviceState | '';
  connection?: Connection | '';
  os?: Os | '';
  groupId?: string;
  roomId?: string;
  /** Map 20.2 (D-250): devices in rooms of the branch. */
  branchId?: string;
  /** Map 5.16 (D-248): exact tag, regardless of capital letters. */
  tag?: string;
  sort?: 'name' | 'lastSeen';
  cursor?: string;
  limit?: number;
}

// Policies (FR-POL-001, FR-POL-002; schemas PolicySettings, ListedPolicy, Policy).
export interface PolicySettings {
  firewall: true | null;
  screenLockMinutes: number | null;
}

export interface GroupRef {
  id: string;
  name: string | null;
}

export interface ListedPolicy {
  id: string;
  name: string;
  currentVersion: number | null;
  groups: GroupRef[];
}

export interface PolicyChange {
  setting: string;
  before: unknown;
  after: unknown;
}

export interface PolicyVersion {
  version: number;
  settings: PolicySettings;
  publishedAt: string;
  publishedBy: { id: string; name: string };
  restoredFrom: number | null;
  changes: PolicyChange[];
}

export interface Policy {
  id: string;
  name: string;
  state: 'active' | 'archived';
  currentVersion: number | null;
  draft: { settings: PolicySettings; changedAt: string; changedBy: string; published: boolean };
  versions: PolicyVersion[];
  groups: GroupRef[];
  createdAt: string;
  archivedAt: string | null;
  revision: number;
}

export interface AssignmentAnswer {
  affectedDevices: Record<string, number>;
  totalDevices: number;
  groups: GroupRef[];
  changed: boolean;
}

/** FR-DEV-001: "expired" is an open token after its end; the server derives it. */
export type EnrollmentTokenState = 'open' | 'expired' | 'used' | 'cancelled';

/** Metadata of an enrollment token; the value is never listed (GET /api/v1/enrollment-tokens). */
export interface EnrollmentToken {
  id: string;
  label: string | null;
  state: EnrollmentTokenState;
  createdAt: string;
  createdByName: string;
  expiresAt: string;
  cancelledAt: string | null;
  cancelledByName: string | null;
  usedAt: string | null;
  /** The device that used the token (state used), else null. */
  deviceId: string | null;
}

/** A new token as answered once by POST /api/v1/enrollment-tokens; kept in memory only, never stored. */
export interface CreatedEnrollmentToken {
  id: string;
  token: string;
  label: string | null;
  expiresAt: string;
}

/** C-7 (D-176): "expired" and "used_up" are derived by the server for an open code. */
export type RoomEnrollmentCodeState = 'open' | 'expired' | 'used_up' | 'cancelled';

/** Metadata of a room enrollment code; the value is never listed (GET /api/v1/rooms/{id}/enrollment-codes). */
export interface RoomEnrollmentCode {
  id: string;
  roomId: string;
  label: string | null;
  state: RoomEnrollmentCodeState;
  maxUses: number;
  useCount: number;
  createdAt: string;
  createdByName: string;
  expiresAt: string;
  cancelledAt: string | null;
  cancelledByName: string | null;
  lastUsedAt: string | null;
}

/** A new room code as answered once by POST /api/v1/rooms/{id}/enrollment-codes; kept in memory only. */
export interface CreatedRoomEnrollmentCode {
  id: string;
  roomId: string;
  code: string;
  label: string | null;
  maxUses: number;
  expiresAt: string;
}

/** D-288: the kind of an organization (schema OrganizationKind). */
export type OrganizationKind = 'school' | 'college' | 'company' | 'government' | 'other';

/** The own organization (map item 3.5); only the Owner changes the name, the sign-in name never changes. */
export interface OrganizationSettings {
  name: string;
  signInName: string;
  state: 'active' | 'suspended';
  createdAt: string;
  revision: number;
  /** D-236: the language of the e-mails, reports and CSV files the server writes. */
  language: 'uz' | 'ru' | 'en';
  /** D-288: the kind of organization; it chooses the words the console uses. */
  kind: OrganizationKind;
}

/** An organization in the Platform Operator's list (FR-ORG-001, map items 3.1, 3.4). */
export interface ListedOrganization {
  id: string;
  name: string;
  signInName: string;
  state: 'active' | 'suspended';
  deviceCount: number;
}

/** Map section 10 (D-205 to D-208): technical metrics and health of devices. */
export type MetricRange = '24h' | '7d' | '90d';
export type HealthKind =
  | 'disk_low'
  | 'memory_high'
  | 'cpu_high'
  | 'rules_failing'
  | 'agent_restarts'
  | 'metrics_missing'
  | 'offline_long'
  /** Map 10.9 (D-271). */
  | 'disk_health'
  | 'battery_worn';
export interface HealthIssue {
  kind: HealthKind;
  level: 'warning' | 'critical';
}
export interface MetricLatest {
  receivedAt: string;
  uptimeSeconds: number | null;
  agentUptimeSeconds: number | null;
  rulesFailing: boolean | null;
  cpuAvg: number | null;
  memoryUsedBytes: number | null;
  memoryTotalBytes: number | null;
  diskUsedBytes: number | null;
  diskTotalBytes: number | null;
}
export interface MetricPoint {
  at: string;
  cpuAvg: number | null;
  cpuMax: number | null;
  memoryUsedBytes: number | null;
  memoryTotalBytes: number | null;
  diskUsedBytes: number | null;
  diskTotalBytes: number | null;
  netSentBytes: number | null;
  netReceivedBytes: number | null;
}
/** Map 10.9 (D-271): one physical disk as the computer's system reports it. */
export interface DiskHealth {
  name: string;
  model: string | null;
  status: 'ok' | 'warning' | 'failing' | 'unknown';
  temperatureC: number | null;
  wearPercent: number | null;
  powerOnHours: number | null;
}
/** Daily disk readings of one disk (map 23.2), oldest first. */
export interface DiskHistory {
  name: string;
  days: { day: string; status: DiskHealth['status']; temperatureC: number | null; wearPercent: number | null; powerOnHours: number | null }[];
}
export interface BatteryHealth {
  chargePercent: number | null;
  healthPercent: number | null;
  cycles: number | null;
  onPower: boolean | null;
}
export interface DeviceHealthReading {
  readAt: string;
  battery: BatteryHealth | null;
  disks: DiskHealth[];
}
export interface DeviceMetricSeries {
  range: MetricRange;
  latest: MetricLatest | null;
  issues: HealthIssue[];
  /** Older servers send none. */
  health?: DeviceHealthReading | null;
  points: MetricPoint[];
}
export type WatchedConnection = Exclude<Connection, 'checking'>;
export interface WatchedDevice {
  id: string;
  name: string;
  os: string;
  state: 'pending' | 'active';
  connection: WatchedConnection;
  lastSeen: string | null;
  agentVersion: string | null;
  room: RoomRef | null;
  branch: RoomRef | null;
  latest: MetricLatest | null;
  issues: HealthIssue[];
}
export interface Monitoring {
  serverTime: string;
  summary: {
    total: number;
    connections: Record<WatchedConnection, number>;
    withIssues: number;
    critical: number;
    issues: Partial<Record<HealthKind, number>>;
  };
  items: WatchedDevice[];
}

/** GET /api/v1/security-events (device map 13.7): counts per security action and the newest records. */
export interface SecurityEvents {
  days: number;
  since: string;
  counts: Record<string, number>;
  recent: AuditEvent[];
}

/** Map section 14 (D-209 to D-212): the dashboard. */
export type DashboardWidget =
  | 'devices'
  | 'connections'
  | 'security'
  | 'compliance'
  | 'applications'
  | 'web_filtering'
  | 'organization'
  | 'history';
export type DashboardReport = 'devices' | 'connections' | 'security' | 'applications' | 'compliance' | 'web_filtering' | 'history';
export interface NamedCount {
  name: string;
  devices: number;
}
export interface Dashboard {
  serverTime: string;
  devices: {
    total: number;
    byState: Record<string, number>;
    byOs: Record<string, number>;
    byOwnership: Record<string, number>;
    agentVersions: NamedCount[];
  } | null;
  organization: { branches: number; rooms: number; departments: number; groups: number; devicesWithoutRoom: number } | null;
  connections: { online: number; offline: number; neverConnected: number; seenLast24Hours: number; seenLast7Days: number } | null;
  security: {
    suspectedCopies: number;
    keyProtection: Record<string, number>;
    openCritical: number;
    openWarning: number;
    openAlertsByKind: Record<string, number>;
    revokedLast30Days: number;
    devicesWithUnwanted: number;
  } | null;
  applications: {
    devicesWithInventory: number;
    distinctPrograms: number;
    topPrograms: NamedCount[];
    unwantedPatterns: number;
    devicesWithUnwanted: number;
    topUnwanted: NamedCount[];
  } | null;
  compliance: {
    total: number;
    states: Record<'current' | 'outdated' | 'waiting' | 'unsigned', number>;
    branches: { id: string; name: string; current: number; total: number }[];
  } | null;
  webFiltering: {
    ruleSets: number;
    published: number;
    archived: number;
    modes: Record<string, number>;
    domains: number;
    pages: number;
    assignments: Record<string, number>;
    roomsWithTimetable: number;
    lessons: number;
    devicesWithRules: number;
    devicesWithoutRules: number;
    topSets: { id: string; name: string; devices: number }[];
    blockedLast7Days: number;
    blockedLast30Days: number;
  } | null;
  history: boolean;
}
export interface DashboardDay {
  day: string;
  devices: number;
  active: number;
  online: number;
  seenLastDay: number;
  openCritical: number;
  openWarning: number;
  devicesUnwanted: number;
  rulesCurrent: number;
  rulesTotal: number;
}
export interface DashboardWidgets {
  widgets: DashboardWidget[];
  available: DashboardWidget[];
  chosen: boolean;
  revision: number;
}
