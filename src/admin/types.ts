import { OfficialVybeBadge } from '../types';

export type AdminSectionId =
  | 'overview'
  | 'users'
  | 'staff'
  | 'verifications'
  | 'businesses'
  | 'content'
  | 'reports'
  | 'support'
  | 'appeals'
  | 'experiences'
  | 'circles'
  | 'grow'
  | 'audio'
  | 'broadcast'
  | 'diagnostics'
  | 'audit'
  | 'settings';

export type AdminThemeMode = 'dark' | 'light';

export interface VerificationApp {
  id: string;
  userId: string;
  username: string;
  displayName: string;
  avatarUrl?: string;
  badge: OfficialVybeBadge;
  category: string;
  proof: string;
  submittedAt: string;
}

export interface AuditRecord {
  id: string;
  action: string;
  admin: string;
  target: string;
  details: string;
  time: string;
}

export interface AdminConfirmRequest {
  title: string;
  description: string;
  confirmLabel: string;
  tone?: 'danger' | 'primary';
  onConfirm: () => Promise<void> | void;
}

export interface AdminToastState {
  message: string;
  tone: 'success' | 'error' | 'info';
}

export interface SectionMetadata {
  title: string;
  group: string;
  subtitle: string;
}

export const ADMIN_SECTION_META: Record<AdminSectionId, SectionMetadata> = {
  overview: {
    title: 'Command Overview',
    group: 'Overview',
    subtitle: 'Live Supabase platform metrics, growth trends, and operational queues',
  },
  diagnostics: {
    title: 'Egress & System Health',
    group: 'Overview',
    subtitle: 'Real-time client caching telemetry and egress bandwidth conservation',
  },
  users: {
    title: 'Users Directory',
    group: 'User Management',
    subtitle: 'Inspect profiles, user safety histories, official badges, and bulk enforcement',
  },
  staff: {
    title: 'Staff Roles & Access',
    group: 'User Management',
    subtitle: 'Owner-gated RBAC assignment for moderator, support, analyst, and admin teams',
  },
  verifications: {
    title: 'Verification Queue',
    group: 'User Management',
    subtitle: 'Review creator, VIP, business storefront, and staff badge requests',
  },
  businesses: {
    title: 'Business Applications',
    group: 'User Management',
    subtitle: 'Inspect GSTIN/registration details and approve or reject shop storefronts',
  },
  content: {
    title: 'Posts & Media',
    group: 'Content & Safety',
    subtitle: 'Inspect published posts and videos with archive, restore, or removal actions',
  },
  reports: {
    title: 'Safety Reports',
    group: 'Content & Safety',
    subtitle: 'Investigate community violation reports and take enforcement actions',
  },
  support: {
    title: 'Support & Grievance Desk',
    group: 'Content & Safety',
    subtitle: 'Triage user tickets, manage priorities, and reply directly to user threads',
  },
  appeals: {
    title: 'Moderation Appeals',
    group: 'Content & Safety',
    subtitle: 'Review account and content appeals with instant restore or rejection workflow',
  },
  experiences: {
    title: 'Experiences Moderation',
    group: 'Ecosystem',
    subtitle: 'Manage active Unload rooms, What Next polls, Double Takes, Capsules & Stories',
  },
  circles: {
    title: 'Circles Moderation',
    group: 'Ecosystem',
    subtitle: 'Oversee Growth Circles verification, archives, and community safety reports',
  },
  grow: {
    title: 'GROW 2.0 Moderation',
    group: 'Ecosystem',
    subtitle: 'Moderate Growth Programs, showcase projects, opportunities, and reports',
  },
  audio: {
    title: 'Stories Audio Catalog',
    group: 'Ecosystem',
    subtitle: 'Manage verified audio tracks available in Stories 2.0 across web and Android',
  },
  broadcast: {
    title: 'Push Broadcasts & Campaigns',
    group: 'Communication',
    subtitle: 'Send targeted or platform-wide announcements and audit campaign delivery',
  },
  audit: {
    title: 'Audit Logs',
    group: 'System',
    subtitle: 'Immutable administrator action trail recorded in Supabase',
  },
  settings: {
    title: 'Platform Controls',
    group: 'System',
    subtitle: 'Live feature flags, maintenance mode, banners, Android versioning & limits',
  },
};
