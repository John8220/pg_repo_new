export interface NavItem {
  path: string;
  label: string;
  icon: string;
  /** Empty means every signed-in user sees the item. */
  roles: readonly string[];
}

/** The ten sections from the brief. The server enforces the same rules on every call. */
export const NAV_ITEMS: readonly NavItem[] = [
  { path: '/dashboard', label: 'Dashboard', icon: 'dashboard', roles: ['ADMIN', 'MANAGER'] },
  { path: '/residents', label: 'Residents', icon: 'people', roles: ['ADMIN', 'MANAGER'] },
  { path: '/rooms', label: 'Rooms and Beds', icon: 'meeting_room', roles: ['ADMIN', 'MANAGER'] },
  { path: '/attendance', label: 'Attendance', icon: 'event_available', roles: ['ADMIN', 'MANAGER'] },
  { path: '/payments', label: 'Payments', icon: 'payments', roles: ['ADMIN', 'MANAGER'] },
  { path: '/housekeeping', label: 'Housekeeping', icon: 'cleaning_services', roles: ['ADMIN', 'MANAGER', 'HOUSEKEEPING_STAFF'] },
  { path: '/work-orders', label: 'Work Orders', icon: 'build', roles: ['ADMIN', 'MANAGER', 'MAINTENANCE_STAFF'] },
  { path: '/staff', label: 'Staff', icon: 'badge', roles: ['ADMIN', 'MANAGER'] },
  { path: '/reports', label: 'Reports', icon: 'bar_chart', roles: ['ADMIN', 'MANAGER'] },
  { path: '/settings', label: 'Settings', icon: 'settings', roles: ['ADMIN'] },
];

export function visibleNav(items: readonly NavItem[], roles: readonly string[]): NavItem[] {
  return items.filter((item) => item.roles.length === 0 || item.roles.some((r) => roles.includes(r)));
}
