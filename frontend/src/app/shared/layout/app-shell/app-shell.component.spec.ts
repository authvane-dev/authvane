import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { BreakpointObserver, BreakpointState } from '@angular/cdk/layout';
import { of } from 'rxjs';
import { describe, it, expect, beforeEach, vi } from 'vitest';
import { LucideLayoutGrid as LayoutGrid, LucideUsers as Users } from '@lucide/angular';
import { AppShellComponent, ShellNavItem } from './app-shell.component';
import { BreadcrumbService } from '../breadcrumb.service';

describe('AppShellComponent', () => {
  let fixture: ComponentFixture<AppShellComponent>;
  let component: AppShellComponent;
  let breadcrumbService: BreadcrumbService;

  const mockNavItems: ShellNavItem[] = [
    { label: 'Applications', icon: LayoutGrid, link: ['/admin/apps'] },
    { label: 'Users', icon: Users, link: ['/admin/users'] },
  ];

  beforeEach(async () => {
    localStorage.clear();

    const breakpointObserverMock = {
      observe: vi.fn().mockReturnValue(of({ matches: true, breakpoints: {} } as BreakpointState)),
    };

    await TestBed.configureTestingModule({
      imports: [AppShellComponent],
      providers: [
        provideRouter([]),
        { provide: BreakpointObserver, useValue: breakpointObserverMock },
      ],
    }).compileComponents();

    breadcrumbService = TestBed.inject(BreadcrumbService);
    fixture = TestBed.createComponent(AppShellComponent);
    component = fixture.componentInstance;
    fixture.componentRef.setInput('navItems', mockNavItems);
    fixture.componentRef.setInput('accountRole', 'Platform admin');
    fixture.detectChanges();
  });

  it('1. should render links for all navItems inside nav[aria-label="Main"]', () => {
    const mainNav = fixture.nativeElement.querySelector('nav[aria-label="Main"]');
    const links = mainNav?.querySelectorAll('a');
    expect(links?.length).toBe(2);
    expect(links?.[0]?.textContent).toContain('Applications');
    expect(links?.[1]?.textContent).toContain('Users');
  });

  it('2. should render last breadcrumb item with aria-current="page"', () => {
    breadcrumbService.set([
      { label: 'Applications', link: ['/admin/apps'] },
      { label: 'Settings' },
    ]);
    fixture.detectChanges();

    const breadcrumbNav = fixture.nativeElement.querySelector('nav[aria-label="Breadcrumb"]');
    const currentItem = breadcrumbNav?.querySelector('[aria-current="page"]');
    expect(currentItem).toBeTruthy();
    expect(currentItem?.textContent?.trim()).toBe('Settings');
  });

  it('3. should toggle collapsed state and set localStorage authvane_sidebar_collapsed to true on collapse click', () => {
    const collapseBtn = fixture.nativeElement.querySelector(
      'button[aria-label="Collapse sidebar"]',
    );
    expect(collapseBtn).toBeTruthy();

    collapseBtn.click();
    fixture.detectChanges();

    expect(localStorage.getItem('authvane_sidebar_collapsed')).toBe('true');
  });

  it('4. should emit signOut when Sign out item in account menu is triggered', () => {
    let signedOut = false;
    component.signOut.subscribe(() => (signedOut = true));

    const accountBtn = fixture.nativeElement.querySelector('button[aria-label="Account menu"]');
    accountBtn.click();
    fixture.detectChanges();

    const signOutBtn = document.querySelector('[cdkmenuitem]') as HTMLButtonElement;
    expect(signOutBtn?.textContent).toContain('Sign out');
    signOutBtn.click();

    expect(signedOut).toBe(true);
  });
});
