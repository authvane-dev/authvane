import { Component, inject, input, output, signal, computed } from '@angular/core';
import { NgTemplateOutlet } from '@angular/common';
import { toSignal, takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { NavigationEnd, Router, RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';
import { BreakpointObserver } from '@angular/cdk/layout';
import { A11yModule } from '@angular/cdk/a11y';
import { CdkMenu, CdkMenuItem, CdkMenuTrigger } from '@angular/cdk/menu';
import { filter, map } from 'rxjs';
import {
  LucideChevronRight as ChevronRight,
  LucideChevronsUpDown as ChevronsUpDown,
  LucideDynamicIcon,
  LucideLogOut as LogOut,
  LucideMenu as Menu,
  LucidePanelLeft as PanelLeft,
  LucideShieldCheck as ShieldCheck,
  LucideX as X,
  type LucideIcon,
} from '@lucide/angular';
import { AvatarComponent, BadgeDirective, ButtonDirective, TooltipDirective } from '../../ui';
import { ThemeToggleComponent } from '../../components/theme-toggle/theme-toggle.component';
import { LogoComponent } from '../logo/logo.component';
import { BreadcrumbService } from '../breadcrumb.service';

export interface ShellNavItem {
  label: string;
  icon: LucideIcon;
  link: string[];
}

const COLLAPSED_STORAGE_KEY = 'authvane_sidebar_collapsed';

@Component({
  selector: 'app-shell',
  standalone: true,
  imports: [
    NgTemplateOutlet,
    RouterLink,
    RouterLinkActive,
    RouterOutlet,
    A11yModule,
    CdkMenu,
    CdkMenuItem,
    CdkMenuTrigger,
    LucideDynamicIcon,
    AvatarComponent,
    BadgeDirective,
    ButtonDirective,
    TooltipDirective,
    ThemeToggleComponent,
    LogoComponent,
  ],
  templateUrl: './app-shell.component.html',
})
export class AppShellComponent {
  readonly navItems = input.required<ShellNavItem[]>();
  readonly contextLabel = input<string>('');
  readonly contextTitle = input<string>('');
  readonly contextSubtitle = input<string>('');
  readonly accountFirstName = input<string | null | undefined>(null);
  readonly accountLastName = input<string | null | undefined>(null);
  readonly accountEmail = input<string | null | undefined>(null);
  readonly accountRole = input.required<string>();
  readonly accountSecurityLink = input<string[] | null>(null);
  readonly signOut = output<void>();

  protected readonly breadcrumbs = inject(BreadcrumbService).items;
  protected readonly icons = { ChevronRight, ChevronsUpDown, LogOut, Menu, PanelLeft, ShieldCheck, X };

  private readonly breakpoints = inject(BreakpointObserver);
  protected readonly isDesktop = toSignal(
    this.breakpoints.observe('(min-width: 1280px)').pipe(map((state) => state.matches)),
    { initialValue: true },
  );

  protected readonly collapsed = signal(this.readCollapsed());
  protected readonly railMode = computed(() => !this.isDesktop() || this.collapsed());
  protected readonly drawerOpen = signal(false);

  protected readonly accountName = computed(() => {
    const name = [this.accountFirstName(), this.accountLastName()].filter(Boolean).join(' ');
    return name || this.accountEmail() || this.accountRole();
  });

  private readonly router = inject(Router);

  constructor() {
    this.router.events
      .pipe(
        filter((event) => event instanceof NavigationEnd),
        takeUntilDestroyed(),
      )
      .subscribe(() => this.drawerOpen.set(false));
  }

  protected onAccountSecurity(): void {
    const link = this.accountSecurityLink();
    if (!link) return;
    this.drawerOpen.set(false);
    this.router.navigate(link);
  }

  protected toggleCollapsed(): void {
    const next = !this.collapsed();
    this.collapsed.set(next);
    try {
      localStorage.setItem(COLLAPSED_STORAGE_KEY, String(next));
    } catch {
      // Storage may be unavailable; the preference still applies for this page load
    }
  }

  protected onSignOut(): void {
    this.drawerOpen.set(false);
    this.signOut.emit();
  }

  private readCollapsed(): boolean {
    try {
      return localStorage.getItem(COLLAPSED_STORAGE_KEY) === 'true';
    } catch {
      return false;
    }
  }
}
