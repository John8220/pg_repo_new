import { Routes } from '@angular/router';

import { authGuard, roleGuard } from './core/auth/auth.guard';
import { ShellComponent } from './layout/shell.component';
import type { ResourceConfig } from './shared/resource-list/resource-list.component';

const resource = (path: string, roles: string[], config: ResourceConfig) => ({
  path,
  data: { title: config.title, roles, resource: config },
  canActivate: [roleGuard],
  loadComponent: () => import('./shared/resource-list/resource-list.component').then((m) => m.ResourceListComponent),
});

const section = (path: string, title: string, roles: string[] = []) => ({
  path,
  data: { title, roles },
  canActivate: [roleGuard],
  loadComponent: () => import('./features/placeholder/placeholder.component').then((m) => m.PlaceholderComponent),
});

export const routes: Routes = [
  {
    path: 'login',
    loadComponent: () => import('./features/login/login.component').then((m) => m.LoginComponent),
  },
  {
    path: '',
    component: ShellComponent,
    canActivate: [authGuard],
    children: [
      { path: '', pathMatch: 'full', redirectTo: 'work-orders' },
      {
        path: 'dashboard',
        data: { roles: ['ADMIN', 'MANAGER'] },
        canActivate: [roleGuard],
        loadComponent: () => import('./features/dashboard/dashboard.component').then((m) => m.DashboardComponent),
      },
      {
        path: 'rooms/:id',
        data: { roles: ['ADMIN', 'MANAGER'] },
        canActivate: [roleGuard],
        loadComponent: () => import('./features/rooms/room-detail.component').then((m) => m.RoomDetailComponent),
      },
      {
        path: 'residents/:id',
        data: { roles: ['ADMIN', 'MANAGER'] },
        canActivate: [roleGuard],
        loadComponent: () => import('./features/residents/resident-detail.component').then((m) => m.ResidentDetailComponent),
      },
      {
        path: 'residents',
        data: { roles: ['ADMIN', 'MANAGER'] },
        canActivate: [roleGuard],
        loadComponent: () => import('./features/residents/residents.component').then((m) => m.ResidentsComponent),
      },
      {
        path: 'rooms',
        data: { roles: ['ADMIN', 'MANAGER'] },
        canActivate: [roleGuard],
        loadComponent: () => import('./features/rooms/rooms.component').then((m) => m.RoomsComponent),
      },
      resource('attendance', ['ADMIN', 'MANAGER'], {
        title: 'Attendance (today)', path: '/api/attendance/daily', todayParam: true,
        columns: [
          { key: 'residentId', label: 'Resident' }, { key: 'date', label: 'Date' },
          { key: 'status', label: 'Status' }, { key: 'remarks', label: 'Remarks' },
        ],
      }),
      {
        path: 'payments',
        data: { roles: ['ADMIN', 'MANAGER'] },
        canActivate: [roleGuard],
        loadComponent: () => import('./features/payments/payments.component').then((m) => m.PaymentsComponent),
      },
      resource('housekeeping', ['ADMIN', 'MANAGER', 'HOUSEKEEPING_STAFF'], {
        title: 'Housekeeping', path: '/api/cleaning-tasks',
        columns: [
          { key: 'roomCode', label: 'Room' }, { key: 'priority', label: 'Priority' }, { key: 'status', label: 'Status' },
          { key: 'assignedStaffId', label: 'Assigned to' }, { key: 'scheduledFor', label: 'Scheduled', format: 'date' },
        ],
      }),
      {
        path: 'work-orders',
        data: { roles: ['ADMIN', 'MANAGER', 'MAINTENANCE_STAFF'] },
        canActivate: [roleGuard],
        loadComponent: () => import('./features/work-orders/work-orders.component').then((m) => m.WorkOrdersComponent),
      },
      resource('staff', ['ADMIN', 'MANAGER'], {
        title: 'Staff', path: '/api/staff',
        columns: [
          { key: 'name', label: 'Name' }, { key: 'employeeCode', label: 'Employee code' },
          { key: 'role', label: 'Role' }, { key: 'active', label: 'Active', format: 'bool' },
        ],
      }),
      section('reports', 'Reports', ['ADMIN', 'MANAGER']),
      {
        path: 'settings',
        data: { roles: ['ADMIN'] },
        canActivate: [roleGuard],
        loadComponent: () => import('./features/settings/settings.component').then((m) => m.SettingsComponent),
      },
    ],
  },
  { path: '**', redirectTo: '' },
];
