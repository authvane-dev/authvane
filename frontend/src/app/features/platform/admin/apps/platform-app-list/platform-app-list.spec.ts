import { ComponentFixture, TestBed } from '@angular/core/testing';
import { PlatformAppListComponent } from './platform-app-list.component';
import { PlatformAppService } from '../../../../../services/platform';
import { provideRouter } from '@angular/router';
import { of } from 'rxjs';
import {
  AppSummaryResponse,
  AppSummaryResponseStatusEnum,
} from '../../../../../core/api/model/models';
import { vi, describe, it, expect, beforeEach } from 'vitest';

describe('PlatformAppListComponent', () => {
  let fixture: ComponentFixture<PlatformAppListComponent>;
  let component: PlatformAppListComponent;
  let mockAppService: {
    listApps: ReturnType<typeof vi.fn>;
    createApp: ReturnType<typeof vi.fn>;
  };

  const mockApps: AppSummaryResponse[] = [
    {
      id: 'app-1',
      name: 'Alpha App',
      slug: 'alpha-app',
      status: AppSummaryResponseStatusEnum.Active,
      primaryOwner: true,
    },
    {
      id: 'app-2',
      name: 'Beta App',
      slug: 'beta-app',
      status: AppSummaryResponseStatusEnum.Disabled,
      primaryOwner: false,
    },
  ];

  beforeEach(async () => {
    mockAppService = {
      listApps: vi.fn().mockReturnValue(
        of({
          content: mockApps,
          page: 0,
          size: 20,
          totalElements: 2,
          totalPages: 1,
          first: true,
          last: true,
        }),
      ),
      createApp: vi.fn(),
    };

    await TestBed.configureTestingModule({
      imports: [PlatformAppListComponent],
      providers: [
        provideRouter([{ path: 'admin/apps/:appId', children: [] }]),
        { provide: PlatformAppService, useValue: mockAppService },
      ],
    }).compileComponents();

    fixture = TestBed.createComponent(PlatformAppListComponent);
    component = fixture.componentInstance;
    fixture.detectChanges();
  });

  it('should load and render applications on initialization', () => {
    expect(mockAppService.listApps).toHaveBeenCalled();
    expect(component.apps().length).toBe(2);
    expect(component.loading()).toBe(false);
  });

  it('should open and close the create app modal', () => {
    expect(component.showModal()).toBe(false);

    component.openCreateModal();
    expect(component.showModal()).toBe(true);

    component.closeCreateModal();
    expect(component.showModal()).toBe(false);
  });

  it('should create an app and refresh the list', () => {
    mockAppService.createApp.mockReturnValue(
      of({
        id: 'app-3',
        name: 'Gamma App',
        slug: 'gamma-app',
        status: AppSummaryResponseStatusEnum.Active,
        primaryOwner: true,
      }),
    );

    component.openCreateModal();
    component.createForm.setValue({
      name: 'Gamma App',
      slug: 'gamma-app',
    });

    component.onCreateSubmit();

    expect(mockAppService.createApp).toHaveBeenCalledWith({
      name: 'Gamma App',
      slug: 'gamma-app',
    });
    expect(component.showModal()).toBe(false);
    expect(component.creating()).toBe(false);
  });

  it('should render a Manage link with aria-label="Manage {name}" navigating to /admin/apps/{id} for each row', () => {
    const manageLinks = fixture.nativeElement.querySelectorAll('table a[aria-label^="Manage "]');
    expect(manageLinks.length).toBe(2);
    expect(manageLinks[0].getAttribute('aria-label')).toBe('Manage Alpha App');
    expect(manageLinks[0].getAttribute('href')).toBe('/admin/apps/app-1');
    expect(manageLinks[1].getAttribute('aria-label')).toBe('Manage Beta App');
    expect(manageLinks[1].getAttribute('href')).toBe('/admin/apps/app-2');
  });
});
