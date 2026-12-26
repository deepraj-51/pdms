import {
  LayoutDashboard, GraduationCap, Network, Building2, BriefcaseBusiness,
  UsersRound, ClipboardList, Layers, FileCheck2, ChartColumn, Contact,
  ScrollText, UserRound, type LucideIcon,
} from 'lucide-react'
import type { Account } from '@/stores/session'

export type Page = {
  path: string
  title: string
  icon: LucideIcon
  group: string
  description: string
}

export type Portal = {
  base: string
  name: string
  pages: Page[]
}

const dashboard: Page = {
  path: 'dashboard', title: 'Dashboard', icon: LayoutDashboard,
  group: 'Overview', description: 'Your placement workspace',
}

function page(group: string, path: string, title: string, icon: LucideIcon, description: string): Page {
  return { group, path, title, icon, description }
}

export const portals = {
  TPO_ADMIN: {
    base: '/admin', name: 'Placement office',
    pages: [
      dashboard,
      page('Directory', 'students', 'Students', GraduationCap, 'Student profiles, imports and academic verification'),
      page('Directory', 'branches', 'Branches', Network, 'Academic branches and availability'),
      page('Directory', 'companies', 'Companies', Building2, 'Participating companies and details'),
      page('Directory', 'recruiters', 'Recruiters', Contact, 'Recruiter profiles and company links'),
      page('Recruitment', 'drives', 'Placement drives', BriefcaseBusiness, 'Drive schedules, assignments and eligibility'),
      page('Recruitment', 'applications', 'Applications', ClipboardList, 'Drive applications and applicant status'),
      page('Recruitment', 'rounds', 'Selection rounds', Layers, 'Selection stages and published results'),
      page('Recruitment', 'offers', 'Offers', FileCheck2, 'Offer records and responses'),
      page('Administration', 'reports', 'Reports', ChartColumn, 'Placement analytics and exports'),
      page('Administration', 'accounts', 'Accounts', UsersRound, 'User access and onboarding'),
      page('Administration', 'audit-logs', 'Audit logs', ScrollText, 'Account and placement activity'),
    ],
  },
  STUDENT: {
    base: '/student', name: 'Student portal',
    pages: [
      dashboard,
      page('My placement', 'profile', 'My profile', UserRound, 'Academic details and verification status'),
      page('My placement', 'drives', 'Placement drives', BriefcaseBusiness, 'Available drives and eligibility'),
      page('My placement', 'applications', 'My applications', ClipboardList, 'Application progress and history'),
      page('My placement', 'rounds', 'Selection rounds', Layers, 'Round schedules and results'),
      page('My placement', 'offers', 'My offers', FileCheck2, 'Offer details and responses'),
    ],
  },
  COMPANY_RECRUITER: {
    base: '/recruiter', name: 'Recruiter portal',
    pages: [
      dashboard,
      page('Recruitment', 'company', 'My company', Building2, 'Your company and recruiter profile'),
      page('Recruitment', 'drives', 'Assigned drives', BriefcaseBusiness, 'Drives assigned to your account'),
      page('Recruitment', 'applications', 'Applicants', UsersRound, 'Candidates for assigned drives'),
      page('Recruitment', 'rounds', 'Selection rounds', Layers, 'Selection stages and candidate results'),
      page('Recruitment', 'offers', 'Offers', FileCheck2, 'Offers for assigned drives'),
    ],
  },
} satisfies Record<Exclude<Account['role'], 'TPO_VOLUNTEER'>, Portal>

export function portalFor(account: Account): Portal | null {
  if (!account.active || !account.profileConfigured || account.role === 'TPO_VOLUNTEER') return null
  return portals[account.role]
}

export function home(portal: Portal | null) {
  return portal ? portal.base + '/dashboard' : '/account'
}
