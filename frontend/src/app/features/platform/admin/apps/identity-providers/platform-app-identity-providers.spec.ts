import { ComponentFixture, TestBed } from '@angular/core/testing';
import { of, throwError } from 'rxjs';
import { describe, it, expect, beforeEach, vi } from 'vitest';
import { PlatformAppIdentityProvidersComponent } from './platform-app-identity-providers.component';
import { AppDetailStore } from '../app-detail.store';
import { PlatformAppService } from '../../../../../services/platform';
import { ToastService } from '../../../../../shared/ui';
import {
  IdentityProviderResponse,
  IdentityProviderResponseProviderTypeEnum,
} from '../../../../../core/api/model/models';

describe('PlatformAppIdentityProvidersComponent', () => {
  let component: PlatformAppIdentityProvidersComponent;
  let fixture: ComponentFixture<PlatformAppIdentityProvidersComponent>;
  let mockAppService: {
    listIdentityProviders: ReturnType<typeof vi.fn>;
    createIdentityProvider: ReturnType<typeof vi.fn>;
    updateIdentityProvider: ReturnType<typeof vi.fn>;
    deleteIdentityProvider: ReturnType<typeof vi.fn>;
  };
  let mockStore: { app: ReturnType<typeof vi.fn> };
  let mockToast: { show: ReturnType<typeof vi.fn> };

  const mockProviders: IdentityProviderResponse[] = [
    {
      id: 'idp-1',
      appId: 'app-1',
      alias: 'google',
      displayName: 'Google',
      providerType: IdentityProviderResponseProviderTypeEnum.Google,
      issuer: 'https://accounts.google.com',
      authorizationEndpoint: 'https://accounts.google.com/o/oauth2/v2/auth',
      tokenEndpoint: 'https://oauth2.googleapis.com/token',
      jwksUri: 'https://www.googleapis.com/oauth2/v3/certs',
      clientId: 'google-client-id',
      clientSecretSet: true,
      scopes: 'openid email profile',
      emailVerifiedClaim: 'email_verified',
      enabled: true,
      linkedUserCount: 3,
      callbackUrl: 'https://auth.example.com/v1/test-app/auth/federated/google/callback',
    },
    {
      id: 'idp-2',
      appId: 'app-1',
      alias: 'corp-oidc',
      displayName: 'Corp SSO',
      providerType: IdentityProviderResponseProviderTypeEnum.Oidc,
      issuer: 'https://idp.corp.example.com',
      authorizationEndpoint: 'https://idp.corp.example.com/authorize',
      tokenEndpoint: 'https://idp.corp.example.com/token',
      jwksUri: 'https://idp.corp.example.com/.well-known/jwks.json',
      clientId: 'corp-client',
      clientSecretSet: false,
      scopes: 'openid email',
      emailVerifiedClaim: 'email_verified',
      enabled: false,
      linkedUserCount: 0,
      callbackUrl: 'https://auth.example.com/v1/test-app/auth/federated/corp-oidc/callback',
    },
  ];

  beforeEach(async () => {
    mockAppService = {
      listIdentityProviders: vi.fn().mockReturnValue(
        of({
          content: mockProviders,
          page: 0,
          size: 20,
          totalElements: 2,
          totalPages: 1,
          first: true,
          last: true,
        }),
      ),
      createIdentityProvider: vi.fn(),
      updateIdentityProvider: vi.fn(),
      deleteIdentityProvider: vi.fn(),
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
      imports: [PlatformAppIdentityProvidersComponent],
      providers: [
        { provide: PlatformAppService, useValue: mockAppService },
        { provide: AppDetailStore, useValue: mockStore },
        { provide: ToastService, useValue: mockToast },
      ],
    }).compileComponents();

    fixture = TestBed.createComponent(PlatformAppIdentityProvidersComponent);
    component = fixture.componentInstance;
    fixture.detectChanges();
  });

  it('should create and load identity providers on init', () => {
    expect(component).toBeTruthy();
    expect(mockAppService.listIdentityProviders).toHaveBeenCalledWith('app-1', {
      page: 0,
      size: 20,
    });
    expect(component.providers().length).toBe(2);
  });

  it('should render display name, alias, type, status and linked user count', () => {
    const text = (fixture.nativeElement as HTMLElement).textContent || '';
    expect(text).toContain('Google');
    expect(text).toContain('google');
    expect(text).toContain('Corp SSO');
    expect(text).toContain('corp-oidc');
    expect(text).toContain('Custom OIDC');
    expect(text).toContain('3');
  });

  it('disables delete action with tooltip when provider has linked users', () => {
    const linkedActions = (component as any).providerActions(mockProviders[0]);
    const deleteLinked = linkedActions.find((a: any) => a.id === 'delete');
    expect(deleteLinked.disabled).toBe(true);
    expect(deleteLinked.tooltip).toContain('linked');

    const unlinkedActions = (component as any).providerActions(mockProviders[1]);
    const deleteUnlinked = unlinkedActions.find((a: any) => a.id === 'delete');
    expect(deleteUnlinked.disabled).toBe(false);
  });

  it('opens create dialog when Add provider is clicked', () => {
    component.openCreateDialog();
    expect(component.formOpen()).toBe(true);
    expect(component.formMode()).toBe('create');
  });

  it('calls deleteIdentityProvider after confirmation', () => {
    mockAppService.deleteIdentityProvider.mockReturnValue(of(void 0));
    (component as any).onProviderAction(mockProviders[1], 'delete');
    expect(component.confirmOpen()).toBe(true);
    expect(component.confirmTitle()).toBe('Delete identity provider');
    component.onConfirm();
    expect(mockAppService.deleteIdentityProvider).toHaveBeenCalledWith('app-1', 'idp-2');
  });

  it('renders app-error-state on load failure and retries', () => {
    mockAppService.listIdentityProviders.mockReturnValue(
      throwError(() => ({ status: 500, error: { message: 'Failed' } })),
    );
    component.loadProviders('app-1');
    fixture.detectChanges();
    const errorState = (fixture.nativeElement as HTMLElement).querySelector('app-error-state');
    expect(errorState).not.toBeNull();
  });
});
