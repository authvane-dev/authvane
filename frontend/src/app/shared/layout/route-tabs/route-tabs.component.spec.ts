import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { describe, it, expect, beforeEach } from 'vitest';
import { LucideKeyRound as KeyRound, LucideUsers as Users } from '@lucide/angular';
import { RouteTabsComponent, RouteTab } from './route-tabs.component';

describe('RouteTabsComponent', () => {
  let fixture: ComponentFixture<RouteTabsComponent>;

  const mockTabs: RouteTab[] = [
    { label: 'Users', icon: Users, link: ['/users'] },
    { label: 'Keys', icon: KeyRound, link: ['/keys'] },
  ];

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [RouteTabsComponent],
      providers: [provideRouter([])],
    }).compileComponents();

    fixture = TestBed.createComponent(RouteTabsComponent);
    fixture.componentRef.setInput('tabs', mockTabs);
    fixture.componentRef.setInput('ariaLabel', 'Application tabs');
    fixture.detectChanges();
  });

  it('should render a link for each tab and set aria-label on nav element', () => {
    const nav = fixture.nativeElement.querySelector('nav');
    expect(nav?.getAttribute('aria-label')).toBe('Application tabs');

    const links = fixture.nativeElement.querySelectorAll('a');
    expect(links.length).toBe(2);
    expect(links[0].textContent).toContain('Users');
    expect(links[1].textContent).toContain('Keys');
  });
});
