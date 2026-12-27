import { useEffect, useState, type ComponentType } from 'react';
import { NavLink, Outlet, useLocation, useNavigate } from 'react-router';
import { AnimatePresence, motion } from 'framer-motion';
import { NoticeBell } from './NoticeBell';
import { AlertIndicator } from './AlertIndicator';
import {
  Briefcase,
  DatabaseBackup,
  Inbox,
  Landmark,
  CircleUser,
  Contact,
  ShieldCheck,
  Plug,
  ShieldAlert,
  Gauge,
  Siren,
  FileClock,
  LayoutDashboard,
  FileBarChart,
  UserCog,
  Building2,
  Network,
  ChevronRight,
  ClipboardCheck,
  Globe,
  Layers,
  KeyRound,
  LogOut,
  Menu,
  Monitor,
  TriangleAlert,
  PackageSearch,
  Moon,
  ScrollText,
  Sun,
  Users,
  Activity,
  X,
} from 'lucide-react';
import { goToLanding } from '../lib/landing';
import { useAuth } from '../auth/AuthContext';
import type { Feature } from '../api/operations';
import { MaintenanceBanner, ServiceStateContext, useLoadedServiceState } from './ServiceState';
import { useToast } from './Toasts';
import { describeError } from '../api/client';
import { cn } from '../lib/utils';
import { Logo } from './Logo';
import { Avatar } from './ui/avatar';
import { useTheme } from './Theme';
import { Button } from './ui/button';

const ROLE: Record<string, string> = {
  owner: 'Owner',
  it_administrator: 'IT Administrator',
  read_only_operator: 'Read-only Operator',
};

interface Item {
  to: string;
  label: string;
  icon: ComponentType<{ className?: string }>;
  /** Empty: every signed-in user. */
  permission: string;
  /** Map 18.11: hidden when the operator turned this feature off for the organization. */
  feature?: Feature;
}

/** Marks an item for every signed-in user of an organization, whatever the role. */
const ORGANIZATION_MEMBER = 'organization-member';

const SECTIONS: { title: string; items: Item[] }[] = [
  {
    title: 'Fleet',
    items: [
      { to: '/dashboard', label: 'Dashboard', icon: LayoutDashboard, permission: ORGANIZATION_MEMBER },
      { to: '/devices', label: 'Devices', icon: Monitor, permission: 'device.read' },
      { to: '/alerts', label: 'Alerts', icon: TriangleAlert, permission: 'device.read' },
      { to: '/structure', label: 'Structure', icon: Network, permission: 'device.read' },
      { to: '/monitoring', label: 'Monitoring', icon: Activity, permission: 'device.read' },
      { to: '/rooms', label: 'Rooms', icon: Building2, permission: 'device.read' },
      { to: '/departments', label: 'Departments', icon: Briefcase, permission: 'device.read' },
      { to: '/groups', label: 'Groups', icon: Users, permission: 'device.read' },
    ],
  },
  {
    title: 'Protection',
    items: [
      { to: '/site-rules', label: 'Website rules', icon: Globe, permission: 'policy.read' },
      { to: '/site-rule-levels', label: 'Rule levels', icon: Layers, permission: 'policy.read' },
      { to: '/site-rule-compliance', label: 'Compliance', icon: ClipboardCheck, permission: 'policy.read' },
      { to: '/policies', label: 'Policies', icon: ScrollText, permission: 'policy.read' },
      { to: '/unwanted-software', label: 'Unwanted software', icon: PackageSearch, permission: 'device.read',
        feature: 'unwanted_software' },
    ],
  },
  {
    title: 'Setup',
    items: [{ to: '/enrollment-tokens', label: 'Enrollment tokens', icon: KeyRound, permission: 'device.enroll' }],
  },
  {
    title: 'Administration',
    items: [
      { to: '/users', label: 'Users', icon: UserCog, permission: 'user.manage' },
      { to: '/roles', label: 'Roles', icon: ShieldCheck, permission: 'user.manage' },
      { to: '/integrations', label: 'Integrations', icon: Plug, permission: 'user.manage' },
      { to: '/audit', label: 'Audit log', icon: FileClock, permission: 'audit.read' },
      { to: '/security', label: 'Security events', icon: ShieldAlert, permission: 'audit.read' },
      { to: '/incidents', label: 'Security incidents', icon: Siren, permission: 'audit.read' },
      // Map section 15: the page shows the reports the user's permissions allow.
      { to: '/reports', label: 'Reports', icon: FileBarChart, permission: ORGANIZATION_MEMBER, feature: 'reports' },
    ],
  },
  {
    // Platform Operator pages (SRS §5): organizations and the backup of the service (map section 16, D-216).
    title: 'Platform',
    items: [
      { to: '/organizations', label: 'Organizations', icon: Landmark, permission: 'org.manage' },
      { to: '/inquiries', label: 'Inquiries', icon: Inbox, permission: 'org.manage' },
      { to: '/operations', label: 'Operations', icon: Gauge, permission: 'service.view' },
      { to: '/backup', label: 'Backup', icon: DatabaseBackup, permission: 'service.view' },
    ],
  },
  {
    title: 'Account',
    items: [
      // Map 4.12: every console user of an organization (no permission); not for a platform operator.
      { to: '/directory', label: 'Directory', icon: Contact, permission: ORGANIZATION_MEMBER },
      { to: '/profile', label: 'Profile', icon: CircleUser, permission: '' },
    ],
  },
];

export function Layout() {
  const { me, can, signOut } = useAuth();
  const service = useLoadedServiceState();
  const toast = useToast();
  const navigate = useNavigate();
  const location = useLocation();
  const { theme, toggle } = useTheme();
  const [menuOpen, setMenuOpen] = useState(false);

  useEffect(() => setMenuOpen(false), [location.pathname]);

  /** After signing out the visitor lands on the public landing page; it leads back to the console. */
  async function onSignOut() {
    try {
      await signOut();
      goToLanding();
    } catch (error) {
      // 503: the server could not confirm the end; the cookie is removed by its answer anyway.
      toast('error', describeError(error));
      navigate('/sign-in', { replace: true });
    }
  }

  const sections = SECTIONS.map((s) => ({ ...s, items: s.items.filter((i) =>
      (i.permission === ORGANIZATION_MEMBER ? !!me?.organization : !i.permission || can(i.permission))
      && !(i.feature && service.disabled.has(i.feature)),
    ) })).filter(
    (s) => s.items.length > 0,
  );
  const current = SECTIONS.flatMap((s) => s.items).find((i) => location.pathname.startsWith(i.to));

  return (
    <ServiceStateContext.Provider value={service}>
    <div className="flex min-h-screen bg-background">
      <a
        className="sr-only z-50 rounded-lg bg-card px-3 py-2 text-sm font-medium shadow-lg ring-1 ring-border focus:not-sr-only focus:absolute focus:top-3 focus:left-3"
        href="#main"
      >
        Skip to content
      </a>

      <AnimatePresence>
        {menuOpen && (
          <motion.div
            key="scrim"
            className="fixed inset-0 z-30 bg-black/40 backdrop-blur-sm lg:hidden"
            initial={{ opacity: 0 }}
            animate={{ opacity: 1 }}
            exit={{ opacity: 0 }}
            onClick={() => setMenuOpen(false)}
            aria-hidden="true"
          />
        )}
      </AnimatePresence>

      <aside
        className={cn(
          'fixed inset-y-0 left-0 z-40 flex w-68 flex-col border-r border-sidebar-border bg-sidebar transition-transform duration-300 ease-out lg:sticky lg:top-0 lg:h-screen lg:translate-x-0',
          menuOpen ? 'translate-x-0 shadow-2xl' : '-translate-x-full',
        )}
      >
        <div className="flex h-16 items-center justify-between px-5">
          <Logo />
          <Button
            variant="ghost"
            size="icon"
            className="size-8 lg:hidden"
            aria-label="Close menu"
            onClick={() => setMenuOpen(false)}
          >
            <X aria-hidden="true" />
          </Button>
        </div>

        {me?.organization && (
          <div className="mx-3 mb-2 flex items-center gap-2.5 rounded-xl border border-sidebar-border bg-card px-3 py-2.5 shadow-xs">
            <span className="inline-grid size-7 place-items-center rounded-lg bg-primary/10 text-primary">
              <Building2 className="size-4" aria-hidden="true" />
            </span>
            <span className="min-w-0 flex-1">
              <span className="block text-[0.68rem] font-medium uppercase tracking-wider text-muted-foreground">
                Organization
              </span>
              <span className="block truncate text-sm font-semibold">{me.organization.name}</span>
            </span>
          </div>
        )}

        <nav className="flex-1 overflow-y-auto px-3 py-3" aria-label="Main">
          {sections.map((section) => (
            <div key={section.title} className="mb-5">
              <p className="mb-1.5 px-3 text-[0.68rem] font-semibold uppercase tracking-[0.12em] text-muted-foreground/80">
                {section.title}
              </p>
              <ul className="m-0 flex list-none flex-col gap-0.5 p-0">
                {section.items.map((item) => (
                  <li key={item.to}>
                    <NavLink
                      to={item.to}
                      className={({ isActive }) =>
                        cn(
                          'group relative flex items-center gap-3 rounded-lg px-3 py-2 text-sm font-medium text-sidebar-foreground transition-colors hover:bg-sidebar-accent/70 hover:text-foreground hover:no-underline',
                          isActive && 'text-primary hover:text-primary',
                        )
                      }
                    >
                      {({ isActive }) => (
                        <>
                          {isActive && (
                            <motion.span
                              layoutId="nav-active"
                              className="absolute inset-0 rounded-lg bg-primary/10 ring-1 ring-primary/15"
                              transition={{ type: 'spring', stiffness: 500, damping: 38 }}
                              aria-hidden="true"
                            />
                          )}
                          <item.icon
                            className={cn(
                              'relative size-4.5 shrink-0 transition-colors',
                              isActive ? 'text-primary' : 'text-muted-foreground group-hover:text-foreground',
                            )}
                          />
                          <span className="relative">{item.label}</span>
                        </>
                      )}
                    </NavLink>
                  </li>
                ))}
              </ul>
            </div>
          ))}
        </nav>

        {me && (
          <div className="border-t border-sidebar-border p-3">
            <div className="flex items-center gap-3 rounded-xl px-2 py-2">
              <Avatar name={me.user.name} />
              <span className="min-w-0 flex-1">
                <span className="block truncate text-sm font-semibold">{me.user.name}</span>
                <span className="block truncate text-xs text-muted-foreground">{ROLE[me.role] ?? me.role}</span>
              </span>
            </div>
            <div className="mt-1 flex gap-1.5">
              <Button
                variant="ghost"
                className="flex-1 justify-start text-muted-foreground"
                onClick={onSignOut}
              >
                <LogOut aria-hidden="true" />
                Sign out
              </Button>
              <Button
                variant="ghost"
                size="icon"
                className="text-muted-foreground"
                onClick={toggle}
                aria-label={theme === 'dark' ? 'Use light theme' : 'Use dark theme'}
                title={theme === 'dark' ? 'Light theme' : 'Dark theme'}
              >
                {theme === 'dark' ? <Sun aria-hidden="true" /> : <Moon aria-hidden="true" />}
              </Button>
            </div>
          </div>
        )}
      </aside>

      <div className="flex min-w-0 flex-1 flex-col">
        <header className="sticky top-0 z-20 flex h-16 items-center gap-3 border-b bg-background/75 px-4 backdrop-blur-xl sm:px-8">
          <Button
            variant="ghost"
            size="icon"
            className="size-8 lg:hidden"
            aria-label="Open menu"
            aria-expanded={menuOpen}
            onClick={() => setMenuOpen(true)}
          >
            <Menu aria-hidden="true" />
          </Button>
          <div className="flex min-w-0 items-center gap-1.5 text-sm text-muted-foreground" aria-hidden="true">
            <span className="hidden sm:inline">{me?.organization?.name ?? 'ClassGuard'}</span>
            {current && (
              <>
                <ChevronRight className="hidden size-4 sm:inline" />
                <span className="flex items-center gap-1.5 truncate font-medium text-foreground">
                  <current.icon className="size-4 text-muted-foreground" />
                  {current.label}
                </span>
              </>
            )}
          </div>
          {me?.organization && (
            <div className="ml-auto flex items-center gap-2">
              {can('device.read') && <AlertIndicator />}
              <NoticeBell />
            </div>
          )}
        </header>

        <main id="main" className="w-full max-w-[1400px] flex-1 px-4 py-6 outline-none sm:px-8 sm:py-8" tabIndex={-1}>
          <motion.div
            key={location.pathname}
            initial={{ opacity: 0, y: 8 }}
            animate={{ opacity: 1, y: 0 }}
            transition={{ duration: 0.28, ease: [0.22, 1, 0.36, 1] }}
          >
            <MaintenanceBanner />
            <Outlet />
          </motion.div>
        </main>
      </div>
    </div>
    </ServiceStateContext.Provider>
  );
}
