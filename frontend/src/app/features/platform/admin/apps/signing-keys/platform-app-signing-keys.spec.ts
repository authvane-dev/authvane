import { ComponentFixture, TestBed } from '@angular/core/testing';
import { signal } from '@angular/core';
import { of } from 'rxjs';
import { describe, it, expect, beforeEach, vi } from 'vitest';
import { PlatformAppSigningKeysComponent } from './platform-app-signing-keys.component';
import { AppDetailStore } from '../app-detail.store';
import { PlatformAppService } from '../../../../../services/platform';
import { ToastService } from '../../../../../shared/ui';
import { SigningKeyResponse } from '../../../../../core/api/model/models';

describe('PlatformAppSigningKeysComponent', () => {
  let component: PlatformAppSigningKeysComponent;
  let fixture: ComponentFixture<PlatformAppSigningKeysComponent>;
  let mockAppService: {
    listSigningKeys: ReturnType<typeof vi.fn>;
    rotateSigningKey: ReturnType<typeof vi.fn>;
  };
  let isPrimaryOwnerSignal: ReturnType<typeof signal<boolean>>;
  let mockStore: {
    app: ReturnType<typeof signal<any>>;
    isPrimaryOwner: ReturnType<typeof signal<boolean>>;
  };
  let mockToast: { show: ReturnType<typeof vi.fn> };

  const mockKeys: SigningKeyResponse[] = [
    {
      id: 'k1',
      kid: 'key-2026-01',
      algorithm: 'RS256',
      status: 'ACTIVE' as any,
      activatedAt: new Date().toISOString(),
    },
    {
      id: 'k2',
      kid: 'key-2025-12',
      algorithm: 'RS256',
      status: 'RETIRED' as any,
      activatedAt: new Date().toISOString(),
      retiredAt: new Date().toISOString(),
    },
  ];

  beforeEach(async () => {
    mockAppService = {
      listSigningKeys: vi.fn().mockReturnValue(
        of({
          content: mockKeys,
          page: 0,
          size: 20,
          totalElements: 2,
          totalPages: 1,
          first: true,
          last: true,
        }),
      ),
      rotateSigningKey: vi.fn(),
    };

    isPrimaryOwnerSignal = signal<boolean>(false);
    mockStore = {
      app: signal({
        id: 'app-1',
        name: 'Test App',
        slug: 'test-app',
      }),
      isPrimaryOwner: isPrimaryOwnerSignal,
    };

    mockToast = { show: vi.fn() };

    await TestBed.configureTestingModule({
      imports: [PlatformAppSigningKeysComponent],
      providers: [
        { provide: PlatformAppService, useValue: mockAppService },
        { provide: AppDetailStore, useValue: mockStore },
        { provide: ToastService, useValue: mockToast },
      ],
    }).compileComponents();

    fixture = TestBed.createComponent(PlatformAppSigningKeysComponent);
    component = fixture.componentInstance;
    fixture.detectChanges();
  });

  it('should load and render signing keys', () => {
    expect(component).toBeTruthy();
    expect(mockAppService.listSigningKeys).toHaveBeenCalledWith('app-1', { page: 0, size: 20 });
    const compiled = fixture.nativeElement as HTMLElement;
    expect(compiled.textContent).toContain('key-2026-01');
    expect(compiled.textContent).toContain('key-2025-12');
  });

  it('should not show Rotate key button if not primary owner', () => {
    const compiled = fixture.nativeElement as HTMLElement;
    expect(compiled.textContent).not.toContain('Rotate key');
  });

  it('should show Rotate key button if primary owner and call rotateSigningKey on confirmation', () => {
    isPrimaryOwnerSignal.set(true);
    fixture.detectChanges();

    const compiled = fixture.nativeElement as HTMLElement;
    expect(compiled.textContent).toContain('Rotate key');

    mockAppService.rotateSigningKey.mockReturnValue(of(mockKeys[0]));
    component.onRotateConfirmed();

    expect(mockAppService.rotateSigningKey).toHaveBeenCalledWith('app-1');
    expect(mockToast.show).toHaveBeenCalledWith({
      variant: 'success',
      description: 'Signing key rotated.',
    });
  });
});
