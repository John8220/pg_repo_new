import { BreakpointObserver } from '@angular/cdk/layout';
import { AsyncPipe } from '@angular/common';
import { Component, inject } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { MatListModule } from '@angular/material/list';
import { MatSidenavModule } from '@angular/material/sidenav';
import { MatToolbarModule } from '@angular/material/toolbar';
import { Router, RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';
import { map } from 'rxjs';

import { AuthService } from '../core/auth/auth.service';
import { NAV_ITEMS, visibleNav } from './navigation';

@Component({
  selector: 'app-shell',
  standalone: true,
  imports: [AsyncPipe, RouterOutlet, RouterLink, RouterLinkActive, MatToolbarModule, MatSidenavModule, MatListModule, MatIconModule, MatButtonModule],
  template: `
    <mat-sidenav-container class="shell">
      <mat-sidenav [mode]="(isHandset$ | async) ? 'over' : 'side'" [opened]="(isHandset$ | async) === false" class="shell__nav">
        <mat-nav-list>
          @for (item of navItems(); track item.path) {
            <a mat-list-item [routerLink]="item.path" routerLinkActive="active">
              <mat-icon matListItemIcon>{{ item.icon }}</mat-icon>
              <span matListItemTitle>{{ item.label }}</span>
            </a>
          }
        </mat-nav-list>
      </mat-sidenav>
      <mat-sidenav-content>
        <mat-toolbar class="shell__toolbar">
          <span>PG Management</span>
          <span class="spacer"></span>
          <button mat-button (click)="signOut()">Sign out</button>
        </mat-toolbar>
        <div class="shell__body">
          <router-outlet />
        </div>
      </mat-sidenav-content>
    </mat-sidenav-container>
  `,
  styles: [
    `
      .shell { height: 100vh; }
      .shell__nav { width: 240px; background: linear-gradient(180deg, #ffffff 0%, #f5f3ff 100%); border-right: 1px solid #ede9fe; }
      .shell__toolbar { background: linear-gradient(90deg, #6d28d9 0%, #0891b2 100%); color: #ffffff; box-shadow: 0 2px 8px rgba(76,29,149,.25); }
      .spacer { flex: 1 1 auto; }
      .shell__body { padding: 24px; }
      a.active { background: #ede9fe; color: #5b21b6; font-weight: 600; border-radius: 0 24px 24px 0; }
      a.active mat-icon { color: #7c3aed; }
      .shell__body { min-height: calc(100vh - 64px); }
    `,
  ],
})
export class ShellComponent {
  private readonly auth = inject(AuthService);
  private readonly router = inject(Router);
  private readonly breakpoints = inject(BreakpointObserver);

  readonly isHandset$ = this.breakpoints.observe('(max-width: 800px)').pipe(map((r) => r.matches));
  readonly navItems = () => visibleNav(NAV_ITEMS, this.auth.roles());

  signOut(): void {
    this.auth.logout().subscribe({ complete: () => void this.router.navigate(['/login']) });
  }
}
