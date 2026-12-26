import { NAV_ITEMS, visibleNav } from './navigation';

describe('visibleNav', () => {
  const paths = (roles: string[]) => visibleNav(NAV_ITEMS, roles).map((i) => i.path);

  it('shows the dashboard to everyone', () => {
    expect(paths([])).toEqual(['/dashboard']);
  });

  it('shows settings only to admins', () => {
    expect(paths(['ADMIN'])).toContain('/settings');
    expect(paths(['MANAGER'])).not.toContain('/settings');
  });

  it('shows work orders to maintenance staff but not residents', () => {
    expect(paths(['MAINTENANCE_STAFF'])).toContain('/work-orders');
    expect(paths(['MAINTENANCE_STAFF'])).not.toContain('/residents');
  });
});
