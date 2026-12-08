import { ComponentFixture, TestBed } from '@angular/core/testing';
import { HttpErrorResponse } from '@angular/common/http';
import { of, throwError } from 'rxjs';
import { describe, it, expect, beforeEach, vi } from 'vitest';
import { PlatformAppClientsComponent } from './platform-app-clients.component';
import { AppDetailStore } from '../app-detail.store';
import { PlatformAppService } from '../../../../../services/platform';
import { ToastService } from '../../../../../shared/ui';
import { ClientResponse } from '../../../../../core/api/model/models';

describe('PlatformAppClientsComponent', () => {
  let component: PlatformAppClientsComponent;
  let fixture: ComponentFixture<PlatformAppClientsComponent>;
  let mockAppService: {
    listClients: ReturnType<typeof vi.fn>;
    createClient: ReturnType<typeof vi.fn>;
    updateClient: ReturnType<typeof vi.fn>;
    rotateClientSecret: ReturnType<typeof vi.fn>;
    enableClient: ReturnType<typeof vi.fn>;
    disableClient: ReturnType<typeof vi.fn>;
    deleteClient: ReturnType<typeof vi.fn>;
  };
  let mockStore: { app: ReturnType<typeof vi.fn> };
  let mockToast: { show: ReturnType<typeof vi.fn> };

  const mockClients: ClientResponse[] = [
    {
      id: 'c1',
      clientId: 'console-client',
      name: 'Authvane Console',
      clientType: 'PUBLIC' as any,
      allowedOrigins: ['https://console.example.com'],
      status: 'ACTIVE' as any,
      builtIn: true,
      appId: 'app-1',
      createdAt: new Date().toISOString(),
      updatedAt: new Date().toISOString(),
    },
    {
      id: 'c2',
      clientId: 'backend-worker',
      name: 'Backend Worker',
      clientType: 'CONFIDENTIAL' as any,
      allowedOrigins: [],
      status: 'ACTIVE' as any,
      builtIn: false,
      appId: 'app-1',
      createdAt: new Date().toISOString(),
      updatedAt: new Date().toISOString(),
    },
  ];

  beforeEach(async () => {
    mockAppService = {
      listClients: vi.fn().mockReturnValue(
        of({
          content: mockClients,
          page: 0,
          size: 20,
          totalElements: 2,
          totalPages: 1,
          first: true,
          last: true,
        }),
      ),
      createClient: vi.fn(),
      updateClient: vi.fn(),
      rotateClientSecret: vi.fn(),
      enableClient: vi.fn(),
      disableClient: vi.fn(),
      deleteClient: vi.fn(),
    };

    mockStore = {
      app: vi.fn().mockReturnValue({
        id: 'app-1',
        name: 'Test App',
        slug: 'test-app',
      }),
    };

    mockToast = { show: vi.fn() };

    await TestBed.configureTestingModule({
      imports: [PlatformAppClientsComponent],
      providers: [
        { provide: PlatformAppService, useValue: mockAppService },
        { provide: AppDetailStore, useValue: mockStore },
        { provide: ToastService, useValue: mockToast },
      ],
    }).compileComponents();

    fixture = TestBed.createComponent(PlatformAppClientsComponent);
    component = fixture.componentInstance;
    fixture.detectChanges();
  });

  it('should create and load clients on init', () => {
    expect(component).toBeTruthy();
    expect(mockAppService.listClients).toHaveBeenCalledWith('app-1', { page: 0, size: 20 });
    expect(component.clients().length).toBe(2);
  });

  it('should render clients in table', () => {
    const compiled = fixture.nativeElement as HTMLElement;
    expect(compiled.textContent).toContain('Authvane Console');
    expect(compiled.textContent).toContain('Backend Worker');
    expect(compiled.textContent).toContain('Built-in');
  });

  it('should not show actions for builtIn clients and show managed by authvane label', () => {
    const compiled = fixture.nativeElement as HTMLElement;
    const managedEl = compiled.querySelector('[aria-label="Managed by Authvane"]');
    expect(managedEl).not.toBeNull();
  });

  it('should open create dialog when Register client is clicked', () => {
    component.openCreateDialog();
    expect(component.formOpen()).toBe(true);
    expect(component.formMode()).toBe('create');
  });

  it('should call updateClient on form submit in edit mode', () => {
    mockAppService.updateClient.mockReturnValue(of({} as any));
    component.selectedClient.set(mockClients[1]);
    component.formMode.set('edit');

    component.onFormSubmit({
      name: 'Updated Name',
      clientType: 'CONFIDENTIAL',
      allowedOrigins: [],
      allowedRedirectUris: ['https://app.example.com/cb'],
    });

    expect(mockAppService.updateClient).toHaveBeenCalledWith('app-1', 'c2', {
      name: 'Updated Name',
      allowedOrigins: [],
      allowedRedirectUris: ['https://app.example.com/cb'],
    });
  });

  it('displays backend validation error on allowedRedirectUris field when submit fails', () => {
    mockAppService.createClient.mockReturnValue(
      throwError(
        () =>
          new HttpErrorResponse({
            status: 400,
            error: {
              code: 'validation_failed',
              errors: {
                'allowedRedirectUris[0]': 'Invalid redirect URI. Must be HTTPS.',
              },
            },
          }),
      ),
    );

    component.openCreateDialog();
    component.onFormSubmit({
      name: 'Bad Client',
      clientType: 'PUBLIC',
      allowedOrigins: ['https://app.example.com'],
      allowedRedirectUris: ['http://example.com/cb'],
    });
    fixture.detectChanges();

    expect(component.formFieldErrors()['allowedRedirectUris']).toBe(
      'Invalid redirect URI. Must be HTTPS.',
    );
    expect((fixture.nativeElement as HTMLElement).textContent).toContain(
      'Invalid redirect URI. Must be HTTPS.',
    );
  });

  it('renders app-error-state on list error and retries listClients on "Try again" click', () => {
    mockAppService.listClients.mockReturnValue(
      throwError(() => ({ status: 500, error: { message: 'Failed to load' } })),
    );

    component.loadClients('app-1');
    fixture.detectChanges();

    const compiled = fixture.nativeElement as HTMLElement;
    const errorState = compiled.querySelector('app-error-state');
    expect(errorState).not.toBeNull();

    mockAppService.listClients.mockReturnValue(
      of({
        content: mockClients,
        page: 0,
        size: 20,
        totalElements: 2,
        totalPages: 1,
        first: true,
        last: true,
      }),
    );

    const retryBtn = errorState?.querySelector('button') as HTMLButtonElement;
    expect(retryBtn).not.toBeNull();
    retryBtn.click();
    fixture.detectChanges();

    expect(mockAppService.listClients).toHaveBeenCalledTimes(3);
  });

  it('CONFIDENTIAL client actions include "Rotate secret", PUBLIC client actions do not', () => {
    const confActions = (component as any).clientActions(mockClients[1]);
    expect(confActions.some((a: any) => a.id === 'rotate')).toBe(true);

    const pubActions = (component as any).clientActions(mockClients[0]);
    expect(pubActions.some((a: any) => a.id === 'rotate')).toBe(false);
  });

  it('delete action opens confirmation dialog with title "Delete client"', () => {
    (component as any).onClientAction(mockClients[1], 'delete');
    expect(component.confirmOpen()).toBe(true);
    expect(component.confirmTitle()).toBe('Delete client');
  });
});
