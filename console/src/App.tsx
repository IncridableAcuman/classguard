import { Navigate, Route, Routes } from 'react-router';
import { MotionConfig } from 'framer-motion';
import { ThemeProvider } from './components/Theme';
import { AuthProvider } from './auth/AuthContext';
import { RequireAuth } from './auth/RequireAuth';
import { ToastProvider } from './components/Toasts';
import { VerifyProvider } from './components/VerifyDialog';
import { Layout } from './components/Layout';
import { SignInPage } from './pages/SignInPage';
import { DevicesPage } from './pages/DevicesPage';
import { DeviceDetailsPage } from './pages/DeviceDetailsPage';
import { GroupsPage } from './pages/GroupsPage';
import { GroupDetailsPage } from './pages/GroupDetailsPage';
import { RoomsPage } from './pages/RoomsPage';
import { RoomDetailsPage } from './pages/RoomDetailsPage';
import { StructurePage } from './pages/StructurePage';
import { DepartmentsPage } from './pages/DepartmentsPage';
import { DepartmentDetailsPage } from './pages/DepartmentDetailsPage';
import { OrganizationSettingsPage } from './pages/OrganizationSettingsPage';
import { OrganizationsPage } from './pages/OrganizationsPage';
import { BackupPage } from './pages/BackupPage';
import { AgentReleasesPage } from './pages/AgentReleasesPage';
import { InquiriesPage } from './pages/InquiriesPage';
import { AuditPage } from './pages/AuditPage';
import { SecurityPage } from './pages/SecurityPage';
import { IncidentsPage } from './pages/IncidentsPage';
import { IncidentDetailsPage } from './pages/IncidentDetailsPage';
import { OperationsPage } from './pages/OperationsPage';
import { ServerLogPage } from './pages/ServerLogPage';
import { ServerSettingsPage } from './pages/ServerSettingsPage';
import { SiteRulesPage } from './pages/SiteRulesPage';
import { SiteCategoryListsPage } from './pages/SiteCategoryListsPage';
import { SmartBellPage } from './pages/SmartBellPage';
import { SmartClassroomPage } from './pages/SmartClassroomPage';
import { RoomSensorsPage } from './pages/RoomSensorsPage';
import { SoftwarePage } from './pages/SoftwarePage';
import { FilesPage } from './pages/FilesPage';
import { InsightsPage } from './pages/InsightsPage';
import { ScreenSessionPage } from './pages/ScreenSessionPage';
import { UnwantedSoftwarePage } from './pages/UnwantedSoftwarePage';
import { AlertsPage } from './pages/AlertsPage';
import { ReportsPage } from './pages/ReportsPage';
import { SiteRuleDetailsPage } from './pages/SiteRuleDetailsPage';
import { RuleLevelsPage } from './pages/RuleLevelsPage';
import { CompliancePage } from './pages/CompliancePage';
import { MonitoringPage } from './pages/MonitoringPage';
import { DashboardPage } from './pages/DashboardPage';
import { ErrorState } from './components/States';
import { EnrollmentTokensPage } from './pages/EnrollmentTokensPage';
import { PoliciesPage } from './pages/PoliciesPage';
import { PolicyDetailsPage } from './pages/PolicyDetailsPage';
import { UsersPage } from './pages/UsersPage';
import { RolesPage } from './pages/RolesPage';
import { ProfilePage } from './pages/ProfilePage';
import { IntegrationsPage } from './pages/IntegrationsPage';
import { SubscriptionPage } from './pages/SubscriptionPage';
import { SubscriptionsPage } from './pages/SubscriptionsPage';
import { SubscriptionDetailPage } from './pages/SubscriptionDetailPage';
import { DirectoryPage } from './pages/DirectoryPage';
import { t } from './i18n';

export function AppRoutes() {
  return (
    <Routes>
      <Route path="/sign-in" element={<SignInPage />} />
      <Route
        element={
          <RequireAuth signedInOnly>
            <Layout />
          </RequireAuth>
        }
      >
        <Route index element={<Navigate to="/dashboard" replace />} />
        <Route path="/dashboard" element={<DashboardPage />} />
        <Route path="/devices" element={<RequireAuth permission="device.read"><DevicesPage /></RequireAuth>} />
        <Route path="/devices/:id" element={<RequireAuth permission="device.read"><DeviceDetailsPage /></RequireAuth>} />
        <Route path="/groups" element={<RequireAuth permission="device.read"><GroupsPage /></RequireAuth>} />
        <Route path="/groups/:id" element={<RequireAuth permission="device.read"><GroupDetailsPage /></RequireAuth>} />
        <Route path="/rooms" element={<RequireAuth permission="device.read"><RoomsPage /></RequireAuth>} />
        <Route path="/rooms/:id" element={<RequireAuth permission="device.read"><RoomDetailsPage /></RequireAuth>} />
        <Route path="/structure" element={<RequireAuth permission="device.read"><StructurePage /></RequireAuth>} />
        <Route path="/departments" element={<RequireAuth permission="device.read"><DepartmentsPage /></RequireAuth>} />
        <Route path="/departments/:id" element={<RequireAuth permission="device.read"><DepartmentDetailsPage /></RequireAuth>} />
        <Route path="/site-rules" element={<RequireAuth permission="policy.read"><SiteRulesPage /></RequireAuth>} />
        <Route path="/software" element={<RequireAuth permission="device.read"><SoftwarePage /></RequireAuth>} />
        <Route path="/files" element={<RequireAuth permission="device.read"><FilesPage /></RequireAuth>} />
        <Route path="/screen-sessions/:id" element={<RequireAuth permission="device.manage"><ScreenSessionPage /></RequireAuth>} />
        <Route path="/unwanted-software" element={<RequireAuth permission="device.read"><UnwantedSoftwarePage /></RequireAuth>} />
        <Route path="/alerts" element={<RequireAuth permission="device.read"><AlertsPage /></RequireAuth>} />
        <Route path="/reports" element={<ReportsPage />} />
        <Route path="/site-rules/:id" element={<RequireAuth permission="policy.read"><SiteRuleDetailsPage /></RequireAuth>} />
        <Route path="/site-rule-levels" element={<RequireAuth permission="policy.read"><RuleLevelsPage /></RequireAuth>} />
        <Route path="/monitoring" element={<RequireAuth permission="device.read"><MonitoringPage /></RequireAuth>} />
        <Route path="/insights" element={<RequireAuth permission="device.read"><InsightsPage /></RequireAuth>} />
        <Route path="/site-rule-compliance" element={<RequireAuth permission="policy.read"><CompliancePage /></RequireAuth>} />
        <Route path="/policies" element={<RequireAuth permission="policy.read"><PoliciesPage /></RequireAuth>} />
        <Route path="/policies/:id" element={<RequireAuth permission="policy.read"><PolicyDetailsPage /></RequireAuth>} />
        <Route path="/enrollment-tokens" element={<RequireAuth permission="device.enroll"><EnrollmentTokensPage /></RequireAuth>} />
        <Route path="/users" element={<RequireAuth permission="user.manage"><UsersPage /></RequireAuth>} />
        <Route path="/roles" element={<RequireAuth permission="user.manage"><RolesPage /></RequireAuth>} />
        <Route path="/organization" element={<RequireAuth permission="device.read"><OrganizationSettingsPage /></RequireAuth>} />
        <Route path="/integrations" element={<RequireAuth permission="user.manage"><IntegrationsPage /></RequireAuth>} />
        <Route path="/subscription" element={<RequireAuth><SubscriptionPage /></RequireAuth>} />
        <Route path="/subscriptions" element={<RequireAuth permission="org.manage"><SubscriptionsPage /></RequireAuth>} />
        <Route path="/subscriptions/:id" element={<RequireAuth permission="org.manage"><SubscriptionDetailPage /></RequireAuth>} />
        <Route path="/audit" element={<RequireAuth permission="audit.read"><AuditPage /></RequireAuth>} />
        <Route path="/security" element={<RequireAuth permission="audit.read"><SecurityPage /></RequireAuth>} />
        <Route path="/incidents" element={<RequireAuth permission="audit.read"><IncidentsPage /></RequireAuth>} />
        <Route path="/incidents/:id" element={<RequireAuth permission="audit.read"><IncidentDetailsPage /></RequireAuth>} />
        <Route path="/organizations" element={<RequireAuth permission="org.manage"><OrganizationsPage /></RequireAuth>} />
        <Route path="/backup" element={<RequireAuth permission="service.view"><BackupPage /></RequireAuth>} />
        <Route path="/agent-releases" element={<RequireAuth permission="release.manage"><AgentReleasesPage /></RequireAuth>} />
        <Route path="/smart-classroom" element={<RequireAuth permission="device.read"><SmartClassroomPage /></RequireAuth>} />
        <Route path="/room-sensors" element={<RequireAuth permission="device.read"><RoomSensorsPage /></RequireAuth>} />
        <Route path="/smart-bell" element={<RequireAuth permission="policy.read"><SmartBellPage /></RequireAuth>} />
        <Route path="/site-category-lists" element={<RequireAuth permission="release.manage"><SiteCategoryListsPage /></RequireAuth>} />
        <Route path="/operations" element={<RequireAuth permission="service.view"><OperationsPage /></RequireAuth>} />
        <Route path="/operations/log" element={<RequireAuth permission="service.view"><ServerLogPage /></RequireAuth>} />
        <Route path="/operations/settings" element={<RequireAuth permission="service.view"><ServerSettingsPage /></RequireAuth>} />
        <Route path="/inquiries" element={<RequireAuth permission="org.manage"><InquiriesPage /></RequireAuth>} />
        <Route path="/directory" element={<DirectoryPage />} />
        <Route path="/profile" element={<ProfilePage />} />
        <Route path="*" element={<ErrorState page title={t('Page not found')} message={t('This page does not exist.')} />} />
      </Route>
    </Routes>
  );
}

export function App() {
  return (
    <MotionConfig reducedMotion="user">
      <ThemeProvider>
        <ToastProvider>
          <AuthProvider>
            <VerifyProvider>
              <AppRoutes />
            </VerifyProvider>
          </AuthProvider>
        </ToastProvider>
      </ThemeProvider>
    </MotionConfig>
  );
}
