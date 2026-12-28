import { useEffect, useRef, useState, type ComponentType, type KeyboardEvent } from 'react';
import { NavLink, Outlet, useLocation, useNavigate } from 'react-router';
import { AnimatePresence, motion } from 'framer-motion';
import { NoticeBell } from './NoticeBell';
import { useFocusOnPageChange, useWideScreen } from './PageAnnouncer';
import { AlertIndicator } from './AlertIndicator';
import {
  Briefcase,
  DatabaseBackup,
  PackageCheck,
  ListFilter,
  PackagePlus,
  FileUp,
  Inbox,
  Landmark,
  CircleUser,
  Contact,
  ShieldCheck,
  Plug,
  BadgeCheck,
  Receipt,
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
  BellRing,
  DoorOpen,
  Radio,
  Moon,
  ScrollText,
  Sun,
  Users,
  Activity,
  Sparkles,
  X,
  PanelLeftClose,
  PanelLeftOpen,
} from 'lucide-react';
import { goToLanding } from '../lib/landing';
import { useAuth } from '../auth/AuthContext';
import type { Feature } from '../api/operations';
import { MaintenanceBanner, ServiceStateContext, useLoadedServiceState } from './ServiceState';
import { SubscriptionBanner, SubscriptionBlocked } from './SubscriptionBanner';
import { subscriptionApi } from '../api/subscriptions';
import { useLoad } from './useLoad';
import { EmailVerificationBanner } from './EmailVerificationBanner';
import { OwnPendingReset } from './PendingResetNotice';
import { useToast } from './Toasts';
import { describeError } from '../api/client';
import { cn } from '../lib/utils';
import { Logo } from './Logo';
import { Avatar } from './ui/avatar';
import { useTheme } from './Theme';
import { Button } from './ui/button';
import { L, t } from '../i18n';
import { LanguageSwitcher } from './LanguageSwitcher';
import { Dialog } from './Dialog';

const ROLE: Record<string, string> = {
  owner: L('Owner'),
  it_administrator: L('IT Administrator'),
  read_only_operator: L('Read-only Operator'),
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
    title: L('Fleet'),
    items: [
      { to: '/dashboard', label: L('Dashboard'), icon: LayoutDashboard, permission: ORGANIZATION_MEMBER },
      { to: '/devices', label: L('Devices'), icon: Monitor, permission: 'device.read' },
      { to: '/alerts', label: L('Alerts'), icon: TriangleAlert, permission: 'device.read' },
      { to: '/structure', label: L('Structure'), icon: Network, permission: 'device.read' },
      { to: '/monitoring', label: L('Monitoring'), icon: Activity, permission: 'device.read' },
      { to: '/insights', label: L('AI insights'), icon: Sparkles, permission: 'device.read' },
      { to: '/rooms', label: L('Rooms'), icon: Building2, permission: 'device.read' },
      { to: '/departments', label: L('Departments'), icon: Briefcase, permission: 'device.read' },
      { to: '/groups', label: L('Groups'), icon: Users, permission: 'device.read' },
      { to: '/software', label: L('Software'), icon: PackagePlus, permission: 'device.read' },
      { to: '/files', label: L('Files'), icon: FileUp, permission: 'device.read' },
    ],
  },
  {
    title: L('Protection'),
    items: [
      { to: '/site-rules', label: L('Website rules'), icon: Globe, permission: 'policy.read' },
      { to: '/site-rule-levels', label: L('Rule levels'), icon: Layers, permission: 'policy.read' },
      { to: '/site-rule-compliance', label: L('Compliance'), icon: ClipboardCheck, permission: 'policy.read' },
      { to: '/policies', label: L('Policies'), icon: ScrollText, permission: 'policy.read' },
      { to: '/unwanted-software', label: L('Unwanted software'), icon: PackageSearch, permission: 'device.read',
        feature: 'unwanted_software' },
    ],
  },
  {
    // AI Smart Classroom (D-275, D-276): rooms, never people.
    title: L('Smart classroom'),
    items: [
      { to: '/smart-classroom', label: L('Rooms now'), icon: DoorOpen, permission: 'device.read' },
      { to: '/room-sensors', label: L('Room devices'), icon: Radio, permission: 'device.read' },
      { to: '/smart-bell', label: L('Smart bell'), icon: BellRing, permission: 'policy.read' },
    ],
  },
  {
    title: L('Setup'),
    items: [{ to: '/enrollment-tokens', label: L('Enrollment tokens'), icon: KeyRound, permission: 'device.enroll' }],
  },
  {
    title: L('Administration'),
    items: [
      { to: '/users', label: L('Users'), icon: UserCog, permission: 'user.manage' },
      { to: '/roles', label: L('Roles'), icon: ShieldCheck, permission: 'user.manage' },
      { to: '/integrations', label: L('Integrations'), icon: Plug, permission: 'user.manage' },
      // Map section 17 (D-218 to D-221): the own subscription; the owner enters activation codes there.
      { to: '/subscription', label: L('Subscription'), icon: BadgeCheck, permission: 'organization.manage' },
      { to: '/audit', label: L('Audit log'), icon: FileClock, permission: 'audit.read' },
      { to: '/security', label: L('Security events'), icon: ShieldAlert, permission: 'audit.read' },
      { to: '/incidents', label: L('Security incidents'), icon: Siren, permission: 'audit.read' },
      // Map section 15: the page shows the reports the user's permissions allow.
      { to: '/reports', label: L('Reports'), icon: FileBarChart, permission: ORGANIZATION_MEMBER, feature: 'reports' },
    ],
  },
  {
    // Platform Operator pages (SRS §5): organizations and the backup of the service (map section 16, D-216).
    title: L('Platform'),
    items: [
      { to: '/organizations', label: L('Organizations'), icon: Landmark, permission: 'org.manage' },
      { to: '/inquiries', label: L('Inquiries'), icon: Inbox, permission: 'org.manage' },
      { to: '/subscriptions', label: L('Subscriptions'), icon: Receipt, permission: 'org.manage' },
      { to: '/operations', label: L('Operations'), icon: Gauge, permission: 'service.view' },
      { to: '/backup', label: L('Backup'), icon: DatabaseBackup, permission: 'service.view' },
      // Map 6.10, 6.11: signed agent versions and their staged rollout.
      { to: '/agent-releases', label: L('Agent releases'), icon: PackageCheck, permission: 'release.manage' },
      // Map 8.6 (D-263): the open lists behind site categories.
      { to: '/site-category-lists', label: L('Site categories'), icon: ListFilter, permission: 'release.manage' },
    ],
  },
  {
    title: L('Account'),
    items: [
      // Map 4.12: every console user of an organization (no permission); not for a platform operator.
      { to: '/directory', label: L('Directory'), icon: Contact, permission: ORGANIZATION_MEMBER },
      { to: '/profile', label: L('Profile'), icon: CircleUser, permission: '' },
    ],
  },
];

const FOLDED_KEY = 'classguard.menu.folded';

export function Layout() {
  const { me, can, signOut } = useAuth();
  const service = useLoadedServiceState();
  const toast = useToast();
  const navigate = useNavigate();
  const location = useLocation();
  const { theme, toggle } = useTheme();
  const [menuOpen, setMenuOpen] = useState(false);
  const [confirmSignOut, setConfirmSignOut] = useState(false);
  // On a wide screen the menu can be folded to its icons; the choice is kept in this browser.
  const [folded, setFolded] = useState(() => localStorage.getItem(FOLDED_KEY) === '1');
  const [tip, setTip] = useState<{ label: string; top: number } | null>(null);
  function toggleFolded() {
    setFolded((value) => {
      localStorage.setItem(FOLDED_KEY, value ? '0' : '1');
      return !value;
    });
    setTip(null);
  }

  useEffect(() => setMenuOpen(false), [location.pathname]);

  // D-285: the subscription of the user's organization, read again on every page change (a payment opens the console).
  const member = !!me?.organization;
  const subscription = useLoad((signal) => (member ? subscriptionApi.own(signal).catch(() => null)
    : Promise.resolve(null)), [member, location.pathname]);
  const blocked = subscription.data?.state === 'blocked';

  // Map 20.15: focus follows a page change; on a phone the closed menu is out of reach of Tab and screen readers,
  // the opened one takes focus, and Escape or its close button closes it and returns focus to the menu button.
  const mainRef = useRef<HTMLElement>(null);
  const openMenuButton = useRef<HTMLButtonElement>(null);
  const closeMenuButton = useRef<HTMLButtonElement>(null);
  const wide = useWideScreen();
  const narrow = folded && wide;
  /** A folded menu shows each item's name beside its icon on hover or keyboard focus. */
  function tipProps(label: string) {
    if (!narrow) return {};
    const show = (event: { currentTarget: HTMLElement }) => {
      const box = event.currentTarget.getBoundingClientRect();
      setTip({ label, top: box.top + box.height / 2 });
    };
    return { onMouseEnter: show, onFocus: show, onMouseLeave: () => setTip(null), onBlur: () => setTip(null) };
  }
  useEffect(() => setTip(null), [location.pathname, narrow]);
  useFocusOnPageChange(mainRef);
  useEffect(() => {
    if (menuOpen && !wide) closeMenuButton.current?.focus();
  }, [menuOpen, wide]);
  function closeMenu() {
    setMenuOpen(false);
    openMenuButton.current?.focus();
  }
  function onMenuKeyDown(event: KeyboardEvent) {
    if (event.key === 'Escape' && menuOpen && !wide) {
      event.stopPropagation();
      closeMenu();
    }
  }

  /** After signing out the visitor lands on the public landing page; it leads back to the console. */
  async function onSignOut() {
    setConfirmSignOut(false);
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
  const current = SECTIONS.flatMap((s) => s.items).find((i) => location.pathname === i.to || location.pathname.startsWith(`${i.to}/`));

  return (
    <ServiceStateContext.Provider value={service}>
    <div className="flex min-h-screen bg-background">
      <a
        className="sr-only z-50 rounded-lg bg-card px-3 py-2 text-sm font-medium shadow-lg ring-1 ring-border focus:not-sr-only focus:absolute focus:top-3 focus:left-3"
        href="#main"
      >
        {t('Skip to content')}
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
          'fixed inset-y-0 left-0 z-40 flex w-68 flex-col border-r border-sidebar-border bg-sidebar transition-[translate,width] duration-300 ease-out lg:sticky lg:top-0 lg:h-screen lg:translate-x-0',
          menuOpen ? 'translate-x-0 shadow-2xl' : '-translate-x-full',
          narrow && 'w-18',
        )}
        id="console-menu"
        inert={!wide && !menuOpen}
        onKeyDown={onMenuKeyDown}
      >
        <Button
          variant="outline"
          size="icon"
          className="absolute top-5 -right-3.5 z-10 hidden size-7 rounded-full bg-card text-muted-foreground shadow-sm hover:text-foreground lg:inline-flex"
          aria-label={narrow ? t('Expand menu') : t('Collapse menu')}
          aria-expanded={!narrow}
          aria-controls="console-menu"
          title={narrow ? t('Expand menu') : t('Collapse menu')}
          onClick={toggleFolded}
        >
          {narrow ? <PanelLeftOpen className="size-3.5" aria-hidden="true" /> : <PanelLeftClose className="size-3.5" aria-hidden="true" />}
        </Button>
        <div className={cn('flex h-16 items-center justify-between px-5', narrow && 'justify-center px-0')}>
          <Logo withName={!narrow} />
          <Button
            variant="ghost"
            size="icon"
            className="size-8 lg:hidden"
            aria-label={t('Close menu')}
            ref={closeMenuButton}
            onClick={closeMenu}
          >
            <X aria-hidden="true" />
          </Button>
        </div>

        {me?.organization && (
          <div
            className={cn(
              'mx-3 mb-2 flex items-center gap-2.5 rounded-xl border border-sidebar-border bg-card px-3 py-2.5 shadow-xs',
              narrow && 'justify-center px-0',
            )}
            {...tipProps(me.organization.name)}
          >
            <span className="inline-grid size-7 place-items-center rounded-lg bg-primary/10 text-primary">
              <Building2 className="size-4" aria-hidden="true" />
            </span>
            <span className={cn('min-w-0 flex-1', narrow && 'sr-only')}>
              <span className="block text-[0.68rem] font-medium uppercase tracking-wider text-muted-foreground">
                {t('Organization')}
              </span>
              <span className="block truncate text-sm font-semibold">{me.organization.name}</span>
            </span>
          </div>
        )}

        <nav className="flex-1 overflow-x-hidden overflow-y-auto px-3 py-3" aria-label={t('Main')} onScroll={() => setTip(null)}>
          {sections.map((section) => (
            <div key={section.title} className={narrow ? 'mb-3' : 'mb-5'}>
              <p className={cn('mb-1.5 px-3 text-[0.68rem] font-semibold uppercase tracking-[0.12em] text-muted-foreground', narrow && 'sr-only')}>
                {t(section.title)}
              </p>
              {narrow && <div aria-hidden="true" className="mx-auto mb-2 h-px w-6 bg-sidebar-border" />}
              <ul className="m-0 flex list-none flex-col gap-0.5 p-0">
                {section.items.map((item) => (
                  <li key={item.to}>
                    <NavLink
                      to={item.to}
                      {...tipProps(t(item.label))}
                      className={({ isActive }) =>
                        cn(
                          'group relative flex items-center gap-3 rounded-lg px-3 py-2 text-sm font-medium text-sidebar-foreground transition-colors hover:bg-sidebar-accent/70 hover:text-foreground hover:no-underline',
                          isActive && 'text-primary hover:text-primary',
                          narrow && 'justify-center px-0 py-2.5',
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
                          <span className={narrow ? 'sr-only' : 'relative'}>{t(item.label)}</span>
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
            <div className={cn('flex items-center gap-3 rounded-xl px-2 py-2', narrow && 'justify-center px-0')} {...tipProps(me.user.name)}>
              <Avatar name={me.user.name} />
              <span className={cn('min-w-0 flex-1', narrow && 'sr-only')}>
                <span className="block truncate text-sm font-semibold">{me.user.name}</span>
                <span className="block truncate text-xs text-muted-foreground">{ROLE[me.role] ? t(ROLE[me.role]!) : me.role}</span>
              </span>
            </div>
            <div className={cn('mt-1 flex gap-1.5', narrow && 'flex-col items-center')}>
              <Button
                variant="ghost"
                size={narrow ? 'icon' : 'default'}
                className={cn('text-muted-foreground', !narrow && 'flex-1 justify-start')}
                onClick={() => setConfirmSignOut(true)}
                {...tipProps(t('Sign out'))}
              >
                <LogOut aria-hidden="true" />
                <span className={narrow ? 'sr-only' : undefined}>{t('Sign out')}</span>
              </Button>
              <Button
                variant="ghost"
                size="icon"
                className="text-muted-foreground"
                onClick={toggle}
                aria-label={theme === 'dark' ? t('Use light theme') : t('Use dark theme')}
                title={narrow ? undefined : theme === 'dark' ? t('Light theme') : t('Dark theme')}
                {...tipProps(theme === 'dark' ? t('Light theme') : t('Dark theme'))}
              >
                {theme === 'dark' ? <Sun aria-hidden="true" /> : <Moon aria-hidden="true" />}
              </Button>
            </div>
          </div>
        )}
      </aside>

      <AnimatePresence>
        {narrow && tip && (
          <motion.div
            key={tip.label}
            role="tooltip"
            className="pointer-events-none fixed left-21 z-50 -translate-y-1/2 rounded-lg bg-foreground px-2.5 py-1.5 text-xs font-medium whitespace-nowrap text-background shadow-lg"
            style={{ top: tip.top }}
            initial={{ opacity: 0, x: -4 }}
            animate={{ opacity: 1, x: 0 }}
            exit={{ opacity: 0 }}
            transition={{ duration: 0.12 }}
          >
            <span aria-hidden="true" className="absolute top-1/2 -left-1 size-2 -translate-y-1/2 rotate-45 bg-foreground" />
            {tip.label}
          </motion.div>
        )}
      </AnimatePresence>

      <div className="flex min-w-0 flex-1 flex-col">
        <header className="sticky top-0 z-20 flex h-16 items-center gap-3 border-b bg-background/75 px-4 backdrop-blur-xl sm:px-8">
          <Button
            variant="ghost"
            size="icon"
            className="size-8 lg:hidden"
            aria-label={t('Open menu')}
            aria-expanded={menuOpen}
            aria-controls="console-menu"
            ref={openMenuButton}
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
                  {t(current.label)}
                </span>
              </>
            )}
          </div>
          <div className="ml-auto flex items-center gap-2">
            <LanguageSwitcher />
            {me?.organization && (
              <>
                {can('device.read') && !blocked && <AlertIndicator />}
                <NoticeBell />
              </>
            )}
          </div>
        </header>

        <main id="main" ref={mainRef} className="w-full max-w-[1400px] flex-1 px-4 py-6 outline-none sm:px-8 sm:py-8" tabIndex={-1}>
          <motion.div
            key={location.pathname}
            initial={{ opacity: 0, y: 8 }}
            animate={{ opacity: 1, y: 0 }}
            transition={{ duration: 0.28, ease: [0.22, 1, 0.36, 1] }}
          >
            <MaintenanceBanner />
            <SubscriptionBanner status={subscription.data ?? null} />
            <OwnPendingReset />
            <EmailVerificationBanner />
            {blocked && subscription.data && location.pathname !== '/subscription' && location.pathname !== '/profile'
              ? <SubscriptionBlocked status={subscription.data} />
              : <Outlet />}
          </motion.div>
        </main>
      </div>
      <AnimatePresence>
        {confirmSignOut && me && (
          <Dialog title={t('Sign out of ClassGuard?')} onClose={() => setConfirmSignOut(false)}>
            <div className="mb-5 flex items-center gap-3 rounded-xl border bg-muted/40 px-3 py-2.5">
              <Avatar name={me.user.name} />
              <span className="min-w-0">
                <span className="block truncate font-semibold">{me.user.name}</span>
                <span className="block truncate text-xs text-muted-foreground">{me.user.email}</span>
              </span>
            </div>
            <p className="text-muted-foreground">{t('You will need to sign in again to open the console.')}</p>
            <div className="mt-6 flex justify-end gap-2">
              <Button variant="outline" data-autofocus onClick={() => setConfirmSignOut(false)}>{t('Cancel')}</Button>
              <Button variant="destructive" onClick={() => void onSignOut()}>
                <LogOut aria-hidden="true" />
                {t('Sign out')}
              </Button>
            </div>
          </Dialog>
        )}
      </AnimatePresence>
    </div>
    </ServiceStateContext.Provider>
  );
}
