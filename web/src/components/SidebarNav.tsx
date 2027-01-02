import React, { useState } from 'react';
import { AnimatePresence, motion } from 'framer-motion';
import {
  Activity,
  BarChart3,
  Bot,
  Brain,
  Camera,
  CheckSquare,
  ChevronDown,
  ChevronLeft,
  ChevronRight,
  Compass,
  Cpu,
  Database,
  Eye,
  Film,
  Gamepad2,
  Globe,
  Home,
  LayoutDashboard,
  MessageCircle,
  MessageSquare,
  Mic,
  Music2,
  Settings,
  ShieldAlert,
  Smartphone,
  UserCheck,
  Wrench,
  X,
  Youtube,
  Zap,
} from 'lucide-react';
import { ScreenId } from '../types/jarvis';
import { AMReactor } from './AMReactor';

export type NavCommandAction =
  | { id: 'home'; screen: 'dashboard' }
  | { id: 'ai_chat'; screen: 'chat' }
  | { id: 'messages'; screen: 'messages' }
  | { id: 'voice_assistant'; screen: 'voice' }
  | { id: 'youtube'; screen: 'media_control'; section: 'youtube' }
  | { id: 'browser'; screen: 'media_control'; section: 'browser' }
  | { id: 'memory_vault'; screen: 'memory' }
  | { id: 'tasks_notes'; screen: 'productivity'; productivityFilter: 'ALL'; productivityTab: 'all' }
  | { id: 'settings'; screen: 'settings' }
  | { id: string; screen: ScreenId; openSessionsDrawer?: boolean };

interface CoreNavItem {
  key: string;
  label: string;
  shortLabel: string;
  icon: React.ComponentType<{ className?: string }>;
  action: NavCommandAction;
}

/**
 * Streamlined 8 Primary Navigation Items:
 * Home, AI Chat, Voice Assistant, AM Player, Browser, Memory, Tasks & Notes, Settings
 */
const CORE_NAV_ITEMS: CoreNavItem[] = [
  {
    key: 'home',
    label: 'Home',
    shortLabel: 'Home',
    icon: Home,
    action: { id: 'home', screen: 'dashboard' },
  },
  {
    key: 'ai_chat',
    label: 'AI Chat',
    shortLabel: 'Chat',
    icon: MessageSquare,
    action: { id: 'ai_chat', screen: 'chat' },
  },
  {
    key: 'messages',
    label: 'AM AI Messages',
    shortLabel: 'Messages',
    icon: MessageCircle,
    action: { id: 'messages', screen: 'messages' },
  },
  {
    key: 'voice_assistant',
    label: 'Voice Assistant',
    shortLabel: 'Voice',
    icon: Mic,
    action: { id: 'voice_assistant', screen: 'voice' },
  },
  {
    key: 'youtube',
    label: 'AM Player',
    shortLabel: 'Player',
    icon: Youtube,
    action: { id: 'youtube', screen: 'media_control', section: 'youtube' },
  },
  {
    key: 'browser',
    label: 'Browser',
    shortLabel: 'Browser',
    icon: Globe,
    action: { id: 'browser', screen: 'media_control', section: 'browser' },
  },
  {
    key: 'memory_vault',
    label: 'Memory',
    shortLabel: 'Memory',
    icon: Brain,
    action: { id: 'memory_vault', screen: 'memory' },
  },
  {
    key: 'tasks',
    label: 'Tasks & Notes',
    shortLabel: 'Tasks',
    icon: CheckSquare,
    action: { id: 'tasks_notes', screen: 'productivity', productivityFilter: 'ALL', productivityTab: 'all' },
  },
  {
    key: 'settings',
    label: 'Settings',
    shortLabel: 'Settings',
    icon: Settings,
    action: { id: 'settings', screen: 'settings' },
  },
];

interface SubsystemNavItem {
  id: ScreenId;
  label: string;
  icon: React.ComponentType<{ className?: string }>;
}

const SUBSYSTEM_ITEMS: SubsystemNavItem[] = [
  { id: 'decision_center', label: 'Decision Center', icon: CheckSquare },
  { id: 'phone_bridge', label: 'Connect Phone', icon: Smartphone },
  { id: 'openjarvis', label: 'OpenJarvis Core', icon: Cpu },
  { id: 'brain_center', label: 'Multi-AI Brain', icon: Database },
  { id: 'multi_agent', label: 'Agents & Workflows', icon: Bot },
  { id: 'research', label: 'Research Studio', icon: Compass },
  { id: 'automation', label: 'Smart Automation', icon: Zap },
  { id: 'freefall', label: 'Freefall', icon: Eye },
  { id: 'security', label: 'Security Audit', icon: ShieldAlert },
  { id: 'telemetry', label: 'Telemetry & CLI', icon: Activity },
  { id: 'plugins', label: 'Plugins & Tools', icon: Wrench },
  { id: 'insights', label: 'Usage & Insights', icon: BarChart3 },
  { id: 'smart_home', label: 'Smart Home', icon: LayoutDashboard },
  { id: 'vision', label: 'Vision Scanner', icon: Camera },
  { id: 'music_studio', label: 'Lyria Music Core', icon: Music2 },
  { id: 'video_studio', label: 'Omni Video Studio', icon: Film },
  { id: 'orbital_game', label: 'Orbital Aegis 3D', icon: Gamepad2 },
];

interface SidebarNavProps {
  activeScreen: ScreenId;
  activeNavKey?: string;
  mediaSection?: 'youtube' | 'browser';
  messagingUnreadCount?: number;
  isOpenMobile: boolean;
  reducedMotion?: boolean;
  onSelect: (screen: ScreenId, action?: NavCommandAction, navKey?: string) => void;
  onCloseMobile: () => void;
  onLockScreen: () => void;
}

export const SidebarNav: React.FC<SidebarNavProps> = ({
  activeScreen,
  activeNavKey,
  mediaSection,
  messagingUnreadCount = 0,
  isOpenMobile,
  reducedMotion = false,
  onSelect,
  onCloseMobile,
  onLockScreen,
}) => {
  const [subsystemsOpen, setSubsystemsOpen] = useState(false);
  const [desktopCollapsed, setDesktopCollapsed] = useState(false);

  const isCoreActive = (item: CoreNavItem) => {
    if (activeScreen === 'media_control') {
      if (item.key === 'browser') {
        return activeNavKey === 'browser' || mediaSection === 'browser';
      }
      if (item.key === 'youtube') {
        return activeNavKey === 'youtube' || (activeNavKey !== 'browser' && mediaSection !== 'browser');
      }
      return false;
    }
    if (activeNavKey) {
      if (activeNavKey === item.key) return true;
      if (item.key === 'home' && activeNavKey === 'command_center') return true;
      if (item.key === 'ai_chat' && activeNavKey === 'ai_core') return true;
      if (item.key === 'voice_assistant' && activeNavKey === 'voice') return true;
      if (item.key === 'memory_vault' && activeNavKey === 'memory') return true;
      if (item.key === 'tasks' && (activeNavKey === 'productivity' || activeNavKey === 'notes')) return true;
    }
    return activeScreen === item.action.screen && item.key !== 'browser';
  };

  const renderSidebarBody = (collapsed: boolean, scope: 'desktop' | 'mobile') => (
    <div
      className={`h-full flex flex-col bg-[#030916]/95 backdrop-blur-xl border-r border-cyan-500/25 shadow-[4px_0_36px_rgba(0,229,255,0.08)] transition-[width] duration-200 ${
        collapsed ? 'w-[74px]' : 'w-60'
      }`}
    >
      {/* Top Brand Logo + Miniature AM Reactor */}
      <div className="px-3.5 py-4 border-b border-cyan-500/15 flex items-center justify-between gap-2 bg-gradient-to-b from-[#00E5FF]/8 to-transparent">
        <button
          type="button"
          onClick={() => {
            onSelect('dashboard', { id: 'home', screen: 'dashboard' }, 'home');
            onCloseMobile();
          }}
          className="flex items-center gap-2.5 text-left cursor-pointer group min-w-0"
          title="AM AI – Cosmic Intelligence"
        >
          <AMReactor size="xs" reducedMotion={reducedMotion} interactive={false} />
          {!collapsed && (
            <div className="min-w-0">
              <span className="font-display text-base font-black tracking-[0.2em] text-slate-100 group-hover:text-[#00E5FF] transition-colors">
                AM <span className="text-[#00E5FF]">AI</span>
              </span>
              <p className="font-mono-hud text-[9px] text-cyan-300/75 tracking-[0.18em] truncate">
                COSMIC INTEL
              </p>
            </div>
          )}
        </button>

        <button
          type="button"
          onClick={() => setDesktopCollapsed((v) => !v)}
          aria-label={collapsed ? 'Expand sidebar' : 'Collapse sidebar'}
          title={collapsed ? 'Expand Navigation' : 'Compact Rail Mode'}
          className="hidden lg:inline-flex items-center justify-center w-7 h-7 rounded-lg border border-cyan-500/20 bg-[#071326]/90 text-cyan-300 hover:border-cyan-400 cursor-pointer shrink-0"
        >
          {collapsed ? <ChevronRight className="w-4 h-4" /> : <ChevronLeft className="w-4 h-4" />}
        </button>

        <button
          type="button"
          onClick={onCloseMobile}
          aria-label="Close navigation menu"
          className="lg:hidden min-w-[44px] min-h-[44px] flex items-center justify-center rounded-lg text-slate-400 hover:text-white hover:bg-cyan-500/10 cursor-pointer"
        >
          <X className="w-5 h-5" />
        </button>
      </div>

      {/* 8 Clean Primary Navigation Items + Collapsible Subsystems Accordion */}
      <nav aria-label="Primary AM AI navigation" className="flex-1 overflow-y-auto px-2.5 py-3 space-y-1">
        {CORE_NAV_ITEMS.map((item) => {
          const Icon = item.icon;
          const active = isCoreActive(item);
          return (
            <motion.button
              key={item.key}
              type="button"
              data-testid={`nav-core-${item.key}`}
              aria-current={active ? 'page' : undefined}
              onClick={() => {
                onSelect(item.action.screen, item.action, item.key);
                onCloseMobile();
              }}
              whileHover={reducedMotion ? undefined : { x: collapsed ? 0 : 3 }}
              whileTap={reducedMotion ? undefined : { scale: 0.98 }}
              transition={{ type: 'spring', stiffness: 420, damping: 28 }}
              title={item.label}
              className={`relative w-full min-h-[44px] flex items-center ${
                collapsed ? 'justify-center px-2' : 'gap-3 px-3.5'
              } py-2.5 rounded-xl text-[13px] transition-colors cursor-pointer ${
                active
                  ? 'text-white'
                  : 'text-slate-300/90 hover:text-cyan-100 hover:bg-[#071326]/80 border border-transparent'
              }`}
            >
              {active && (
                <motion.span
                  layoutId={`sidebarActivePill-${scope}`}
                  aria-hidden="true"
                  transition={
                    reducedMotion
                      ? { duration: 0 }
                      : { type: 'spring', stiffness: 380, damping: 32 }
                  }
                  className="pointer-events-none absolute inset-0 rounded-xl bg-gradient-to-r from-[#00E5FF]/20 via-[#2F8BFF]/12 to-transparent border border-[#00E5FF]/55 shadow-[0_0_22px_rgba(0,229,255,0.18)]"
                >
                  <span className="absolute left-0 top-2 bottom-2 w-[3px] rounded-full bg-[#00E5FF] shadow-[0_0_10px_#00E5FF]" />
                </motion.span>
              )}
              <Icon className={`relative z-10 w-4 h-4 shrink-0 ${active ? 'text-[#00E5FF]' : 'text-cyan-300/65'}`} />
              {!collapsed && <span className="relative z-10 font-medium truncate">{item.label}</span>}
              {item.key === 'messages' && messagingUnreadCount > 0 && (
                <span
                  data-testid="sidebar-messages-unread-badge"
                  className={`${
                    collapsed ? 'absolute -top-1 -right-1' : 'relative z-10 ml-auto'
                  } min-w-[18px] h-[18px] px-1 rounded-full bg-gradient-to-r from-[#00E5FF] to-[#7C3AED] text-white font-mono-hud text-[9px] font-bold flex items-center justify-center`}
                >
                  {messagingUnreadCount > 99 ? '99+' : messagingUnreadCount}
                </span>
              )}
              {!collapsed && active && !(item.key === 'messages' && messagingUnreadCount > 0) && (
                <span className="relative z-10 ml-auto w-1.5 h-1.5 rounded-full bg-[#00E5FF] shadow-[0_0_8px_#00E5FF]" />
              )}
            </motion.button>
          );
        })}

        {/* Dedicated Web-Only Connect Phone Feature Entry */}
        <div className="pt-2">
          <button
            type="button"
            data-testid="nav-connect-phone"
            onClick={() => {
              onSelect('phone_bridge', undefined, 'phone_bridge');
              onCloseMobile();
            }}
            title="Connect Phone (Web)"
            className={`w-full min-h-[44px] flex items-center ${
              collapsed ? 'justify-center px-2' : 'gap-3 px-3.5'
            } py-2.5 rounded-xl text-[13px] transition-all cursor-pointer ${
              activeScreen === 'phone_bridge'
                ? 'bg-gradient-to-r from-amber-500/20 via-amber-400/10 to-transparent text-amber-100 border border-amber-400/60 shadow-[0_0_20px_rgba(255,176,32,0.18)]'
                : 'text-amber-200/90 hover:text-amber-100 hover:bg-amber-500/10 border border-amber-500/25'
            }`}
          >
            <Smartphone className="w-4 h-4 shrink-0 text-amber-300" />
            {!collapsed && <span className="font-medium truncate">Connect Phone</span>}
          </button>

          <button
            type="button"
            data-testid="nav-user-profile"
            onClick={() => {
              onSelect('profile', undefined, 'profile');
              onCloseMobile();
            }}
            title="User Info & Profile"
            className={`w-full mt-1.5 min-h-[44px] flex items-center ${
              collapsed ? 'justify-center px-2' : 'gap-3 px-3.5'
            } py-2.5 rounded-xl text-[13px] transition-all cursor-pointer ${
              activeScreen === 'profile'
                ? 'bg-gradient-to-r from-[#00E5FF]/18 via-[#2F8BFF]/12 to-transparent text-white border border-[#00E5FF]/55 shadow-[0_0_20px_rgba(0,229,255,0.16)]'
                : 'text-cyan-200/90 hover:text-white hover:bg-[#071326]/80 border border-cyan-500/20'
            }`}
          >
            <UserCheck className="w-4 h-4 shrink-0 text-[#00E5FF]" />
            {!collapsed && <span className="font-medium truncate">User Profile</span>}
          </button>
        </div>

        {/* Collapsible Subsystems Accordion */}
        <div className="pt-3 mt-3 border-t border-cyan-500/15">
          <button
            type="button"
            data-testid="nav-subsystems-toggle"
            aria-expanded={subsystemsOpen}
            aria-controls={`sidebar-subsystems-list-${scope}`}
            onClick={() => setSubsystemsOpen((v) => !v)}
            className={`w-full min-h-[40px] ${
              collapsed ? 'justify-center px-1' : 'justify-between px-3'
            } py-1.5 flex items-center font-mono-hud text-[10px] tracking-[0.16em] text-slate-400 hover:text-[#00E5FF] cursor-pointer transition-colors`}
            title="Toggle Specialized Subsystems"
          >
            {collapsed ? (
              <Cpu className="w-4 h-4" />
            ) : (
              <>
                <span>SUBSYSTEMS ({SUBSYSTEM_ITEMS.length})</span>
                {subsystemsOpen ? (
                  <ChevronDown className="w-3.5 h-3.5 text-[#00E5FF]" />
                ) : (
                  <ChevronRight className="w-3.5 h-3.5" />
                )}
              </>
            )}
          </button>

          <AnimatePresence initial={false}>
            {subsystemsOpen && (
              <motion.div
                id={`sidebar-subsystems-list-${scope}`}
                initial={reducedMotion ? false : { height: 0, opacity: 0 }}
                animate={{ height: 'auto', opacity: 1 }}
                exit={reducedMotion ? { opacity: 0 } : { height: 0, opacity: 0 }}
                transition={{ duration: reducedMotion ? 0 : 0.22, ease: 'easeInOut' }}
                className="overflow-hidden"
              >
                <div className="space-y-1 mt-1">
                  {SUBSYSTEM_ITEMS.map((item) => {
                    const Icon = item.icon;
                    const active = activeScreen === item.id;
                    return (
                      <button
                        key={item.id}
                        type="button"
                        data-testid={`nav-sub-${item.id}`}
                        aria-current={active ? 'page' : undefined}
                        onClick={() => {
                          onSelect(item.id, undefined, item.id);
                          onCloseMobile();
                        }}
                        title={item.label}
                        className={`w-full min-h-[40px] flex items-center ${
                          collapsed ? 'justify-center px-2' : 'gap-2.5 px-3'
                        } py-1.5 rounded-xl text-xs transition-all cursor-pointer ${
                          active
                            ? 'bg-[#2F8BFF]/20 text-cyan-100 border border-[#2F8BFF]/55 shadow-[0_0_14px_rgba(0,229,255,0.14)]'
                            : 'text-slate-400 hover:text-slate-100 hover:bg-[#071326]/70 border border-transparent'
                        }`}
                      >
                        <Icon className={`w-3.5 h-3.5 shrink-0 ${active ? 'text-[#00E5FF]' : 'text-slate-400'}`} />
                        {!collapsed && <span className="truncate">{item.label}</span>}
                      </button>
                    );
                  })}
                </div>
              </motion.div>
            )}
          </AnimatePresence>
        </div>
      </nav>

      {/* Clean Cosmic Intelligence Footer Identity + Lock Gate Action */}
      <div className="p-3 border-t border-cyan-500/15 space-y-2">
        {!collapsed ? (
          <div className="rounded-xl bg-[#071326]/85 border border-cyan-500/25 px-3 py-2.5 text-center">
            <p className="font-display text-[11px] font-bold tracking-[0.18em] text-cyan-100 leading-tight">
              COSMIC
              <br />
              INTELLIGENCE
            </p>
            <p className="font-mono-hud text-[9px] text-cyan-300/70 mt-1">Powered by AM AI</p>
          </div>
        ) : null}

        <button
          type="button"
          onClick={onLockScreen}
          title="Lock & Opening Gate"
          className="w-full min-h-[40px] py-2 px-2.5 rounded-xl border border-cyan-500/20 hover:border-cyan-400/50 bg-[#050E1E]/90 text-[10px] font-mono-hud text-slate-400 hover:text-cyan-200 flex items-center justify-center gap-2 transition-colors cursor-pointer"
        >
          <LayoutDashboard className="w-3.5 h-3.5 shrink-0" />
          {!collapsed && <span>LOCK GATE</span>}
        </button>
      </div>
    </div>
  );

  return (
    <>
      <aside className="hidden lg:block shrink-0 h-screen sticky top-0 z-20">
        {renderSidebarBody(desktopCollapsed, 'desktop')}
      </aside>

      <AnimatePresence>
        {isOpenMobile && (
          <div className="fixed inset-0 z-50 lg:hidden flex">
            <motion.div
              initial={reducedMotion ? false : { opacity: 0 }}
              animate={{ opacity: 1 }}
              exit={{ opacity: 0 }}
              transition={{ duration: reducedMotion ? 0 : 0.2 }}
              className="fixed inset-0 bg-black/80 backdrop-blur-sm"
              onClick={onCloseMobile}
              aria-hidden="true"
            />
            <motion.div
              initial={reducedMotion ? false : { x: '-100%' }}
              animate={{ x: 0 }}
              exit={reducedMotion ? { opacity: 0 } : { x: '-100%' }}
              transition={
                reducedMotion
                  ? { duration: 0 }
                  : { type: 'spring', stiffness: 360, damping: 34 }
              }
              className="relative z-10 h-full"
            >
              {renderSidebarBody(false, 'mobile')}
            </motion.div>
          </div>
        )}
      </AnimatePresence>

      {/* Mobile Sticky Quick Nav Bar (48dp compliant touch targets) */}
      <nav
        aria-label="Mobile quick dock"
        className="lg:hidden fixed bottom-0 inset-x-0 z-30 bg-[#02050B]/95 border-t border-cyan-500/25 backdrop-blur-md px-1 py-1 flex items-center justify-around"
      >
        {[
          CORE_NAV_ITEMS[0],
          CORE_NAV_ITEMS[1],
          CORE_NAV_ITEMS[2],
          CORE_NAV_ITEMS[3],
          CORE_NAV_ITEMS[6],
        ].map((item) => {
          const Icon = item.icon;
          const active = isCoreActive(item);
          return (
            <button
              key={`mob-${item.key}`}
              type="button"
              aria-current={active ? 'page' : undefined}
              onClick={() => onSelect(item.action.screen, item.action, item.key)}
              className={`relative min-h-[48px] min-w-[56px] px-2 rounded-xl flex flex-col items-center justify-center gap-0.5 cursor-pointer transition-colors ${
                active ? 'text-[#00E5FF]' : 'text-slate-400 hover:text-cyan-200'
              }`}
            >
              {active && (
                <motion.span
                  layoutId="mobileDockActiveGlow"
                  aria-hidden="true"
                  transition={
                    reducedMotion
                      ? { duration: 0 }
                      : { type: 'spring', stiffness: 420, damping: 32 }
                  }
                  className="pointer-events-none absolute inset-0 rounded-xl bg-[#00E5FF]/12 border border-[#00E5FF]/35 shadow-[0_0_16px_rgba(0,229,255,0.18)]"
                />
              )}
              <Icon className="relative z-10 w-4 h-4" />
              <span className="relative z-10 font-mono-hud text-[9px] font-bold">{item.shortLabel}</span>
            </button>
          );
        })}
      </nav>
    </>
  );
};
