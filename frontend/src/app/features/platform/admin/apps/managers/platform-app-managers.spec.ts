import { ComponentFixture, TestBed } from '@angular/core/testing';
import { of } from 'rxjs';
import { describe, it, expect, beforeEach, vi } from 'vitest';
import { Router } from '@angular/router';
import { PlatformAppManagersComponent } from './platform-app-managers.component';
import { AppDetailStore } from '../app-detail.store';
import { PlatformAppService } from '../../../../../services/platform';
import { ToastService } from '../../../../../shared/ui/toast/toast.service';
import { ManagerResponse } from '../../../../../core/api/model/models';

describe('PlatformAppManagersComponent', () => {
  let component: PlatformAppManagersComponent;
  let fixture: ComponentFixture<PlatformAppManagersComponent>;
  let store: AppDetailStore;
  let appService: {
    listManagers: ReturnType<typeof vi.fn>;
    inviteManager: ReturnType<typeof vi.fn>;
    removeManager: ReturnType<typeof vi.fn>;
    transferOwnership: ReturnType<typeof vi.fn>;
  };
  let router: { navigate: ReturnType<typeof vi.fn> };
  let toast: { show: ReturnType<typeof vi.fn> };

  const mockManagers: ManagerResponse[] = [
    {
      id: 'm1',
      appManagerId: 'm1',
      email: 'owner@test.com',
      firstName: 'Alice',
      lastName: 'Owner',
      primaryOwner: true,
      status: 'ACTIVE' as any,
    },
    {
      id: 'm2',
      appManagerId: 'm2',
      email: 'member@test.com',
      firstName: 'Bob',
      lastName: 'Member',
      primaryOwner: false,
      status: 'ACTIVE' as any,
    },
  ];

  beforeEach(async () => {
    appService = {
      listManagers: vi.fn().mockReturnValue(
        of({
          content: mockManagers,
          page: 0,
          size: 20,
          totalElements: 2,
          totalPages: 1,
          first: true,
          last: true,
        }),
      ),
      inviteManager: vi.fn().mockReturnValue(of({})),
      removeManager: vi.fn().mockReturnValue(of(void 0)),
      transferOwnership: vi.fn().mockReturnValue(of(void 0)),
    };
    router = { navigate: vi.fn() };
    toast = { show: vi.fn() };

    await TestBed.configureTestingModule({
      imports: [PlatformAppManagersComponent],
      providers: [
        AppDetailStore,
        { provide: PlatformAppService, useValue: appService },
        { provide: Router, useValue: router },
        { provide: ToastService, useValue: toast },
      ],
    }).compileComponents();

    store = TestBed.inject(AppDetailStore);
    store.appId.set('app-1');
    store.setApp({ id: 'app-1', name: 'Test App', slug: 'test-app', primaryOwner: true });
    store.me.set({ id: 'u1', email: 'owner@test.com' });

    fixture = TestBed.createComponent(PlatformAppManagersComponent);
    component = fixture.componentInstance;
    fixture.detectChanges();
    await fixture.whenStable();
  });

  it('1. non-primary owner sees "Leave application" button in danger zone, primary owner does not', () => {
    // Primary owner check
    let dangerZone = fixture.nativeElement.querySelector('app-danger-zone');
    expect(dangerZone).toBeNull();

    // Non-primary owner check
    store.setApp({ id: 'app-1', name: 'Test App', slug: 'test-app', primaryOwner: false });
    store.me.set({ id: 'u2', email: 'member@test.com' });
    fixture.detectChanges();

    dangerZone = fixture.nativeElement.querySelector('app-danger-zone');
    expect(dangerZone).not.toBeNull();
    expect(dangerZone?.textContent).toContain('Leave application');
  });

  it('2. confirming leave application calls removeManager(appId, me.id) and navigates to /admin/apps', () => {
    store.setApp({ id: 'app-1', name: 'Test App', slug: 'test-app', primaryOwner: false });
    store.me.set({ id: 'u2', email: 'member@test.com' });
    fixture.detectChanges();

    component.onConfirmLeave();

    expect(appService.removeManager).toHaveBeenCalledWith('app-1', 'u2');
    expect(router.navigate).toHaveBeenCalledWith(['/admin/apps']);
    expect(toast.show).toHaveBeenCalledWith(expect.objectContaining({ variant: 'success' }));
  });

  it('3. invite form cannot be submitted with invalid email', () => {
    component.inviteForm.setValue({
      email: 'not-an-email',
      firstName: 'Test',
      lastName: 'User',
    });

    expect(component.inviteForm.valid).toBe(false);

    component.onInviteSubmit();
    expect(appService.inviteManager).not.toHaveBeenCalled();
  });

  it('4. primary owner sees row actions menu for non-primary managers', () => {
    const tableActionButtons = fixture.nativeElement.querySelectorAll(
      'table button[aria-label^="Actions for"]',
    );
    expect(tableActionButtons.length).toBe(1);
    expect(tableActionButtons[0].getAttribute('aria-label')).toBe('Actions for Bob Member');
  });
});
