import { Component, effect, inject, input, signal } from '@angular/core';
import { FormBuilder, FormsModule, ReactiveFormsModule, Validators } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import {
  LucideDynamicIcon,
  LucidePlus as Plus,
  LucidePower as Power,
  LucideSearch as Search,
  LucideSettings as Settings,
} from '@lucide/angular';
import { PlatformTenantService } from '../../../../../../services/platform';
import {
  PagedResponseTenantSummaryResponse,
  TenantSummaryResponse,
} from '../../../../../../core/api/model/models';
import { problemMessage } from '../../../../../../core/errors/problem-message';
import {
  ButtonDirective,
  InputDirective,
  LabelDirective,
  DialogComponent,
  TableComponent,
  TableHeaderComponent,
  TableBodyComponent,
  TableRowComponent,
  TableHeadComponent,
  TableCellComponent,
  FormFieldComponent,
  FormHintComponent,
  PaginationComponent,
  ToastService,
  StatusBadgeComponent,
  RowAction,
  RowActionsComponent,
  CheckboxDirective,
} from '../../../../../../shared/ui';
import { SectionHeaderComponent } from '../../../../../../shared/layout';
import {
  LoadingStateComponent,
  EmptyStateComponent,
  ErrorStateComponent,
} from '../../../../../../shared/components/state';

@Component({
  selector: 'app-platform-tenants',
  standalone: true,
  imports: [
    ReactiveFormsModule,
    FormsModule,
    RouterLink,
    ButtonDirective,
    InputDirective,
    LabelDirective,
    DialogComponent,
    TableComponent,
    TableHeaderComponent,
    TableBodyComponent,
    TableRowComponent,
    TableHeadComponent,
    TableCellComponent,
    FormFieldComponent,
    FormHintComponent,
    PaginationComponent,
    LoadingStateComponent,
    EmptyStateComponent,
    ErrorStateComponent,
    StatusBadgeComponent,
    RowActionsComponent,
    CheckboxDirective,
    SectionHeaderComponent,
    LucideDynamicIcon,
  ],
  templateUrl: './platform-tenants.component.html',
})
export class PlatformTenantsComponent {
  readonly appId = input.required<string>();

  private readonly router = inject(Router);
  private platformTenantService = inject(PlatformTenantService);
  private toastService = inject(ToastService);
  private fb = inject(FormBuilder);

  protected readonly Plus = Plus;
  protected readonly Search = Search;

  tenants = signal<TenantSummaryResponse[]>([]);
  totalElements = signal<number>(0);
  totalPages = signal<number>(0);
  page = signal<number>(0);
  pageSize = 20;

  searchQuery = '';
  loading = signal<boolean>(false);
  error = signal<string | null>(null);
  modalError = signal<string | null>(null);

  showCreateModal = signal<boolean>(false);
  isSubmitting = signal<boolean>(false);
  private slugManuallyEdited = false;

  createTenantForm = this.fb.group({
    name: ['', [Validators.required, Validators.maxLength(150)]],
    slug: ['', [Validators.required, Validators.pattern(/^[a-z0-9]+(-[a-z0-9]+)*$/)]],
    selfRegistrationEnabled: [true],
  });

  constructor() {
    effect(() => {
      const id = this.appId();
      if (id) {
        this.loadTenants();
      }
    });
  }

  loadTenants(): void {
    this.loading.set(true);
    const queryParam = this.searchQuery?.trim() ? this.searchQuery.trim() : undefined;
    const pageable = { page: this.page(), size: this.pageSize };

    this.platformTenantService.listTenants(this.appId(), pageable, queryParam).subscribe({
      next: (res: PagedResponseTenantSummaryResponse) => {
        this.tenants.set(res.content || []);
        this.totalElements.set(res.totalElements || 0);
        this.totalPages.set(res.totalPages || 0);
        this.loading.set(false);
      },
      error: (err) => {
        this.error.set(problemMessage(err, "Couldn't load tenants."));
        this.loading.set(false);
      },
    });
  }

  onSearchChange(): void {
    this.page.set(0);
    this.loadTenants();
  }

  clearSearch(): void {
    this.searchQuery = '';
    this.onSearchChange();
  }

  goToPage(page: number): void {
    this.page.set(page);
    this.loadTenants();
  }

  protected tenantActions(t: TenantSummaryResponse): RowAction[] {
    return [
      {
        id: 'open',
        label: 'Manage tenant',
        icon: Settings,
      },
      {
        id: 'toggle',
        label: t.status === 'ACTIVE' ? 'Disable' : 'Enable',
        icon: Power,
      },
    ];
  }

  protected onTenantAction(t: TenantSummaryResponse, actionId: string): void {
    if (actionId === 'open') {
      this.router.navigate(['/admin/apps', this.appId(), 'tenants', t.id]);
    } else if (actionId === 'toggle') {
      this.toggleTenantStatus(t);
    }
  }

  openCreateModal(): void {
    this.createTenantForm.reset({
      name: '',
      slug: '',
      selfRegistrationEnabled: true,
    });
    this.slugManuallyEdited = false;
    this.modalError.set(null);
    this.showCreateModal.set(true);
  }

  closeCreateModal(): void {
    this.showCreateModal.set(false);
    this.modalError.set(null);
  }

  onNameInput(): void {
    if (!this.slugManuallyEdited) {
      const name = this.createTenantForm.get('name')?.value || '';
      const generatedSlug = name
        .toLowerCase()
        .trim()
        .replace(/[^a-z0-9\s-]/g, '')
        .replace(/\s+/g, '-')
        .replace(/-+/g, '-');
      this.createTenantForm.patchValue({ slug: generatedSlug });
    }
  }

  onCreateSubmit(): void {
    if (this.createTenantForm.invalid) return;

    this.isSubmitting.set(true);
    this.modalError.set(null);

    const val = this.createTenantForm.value;
    const request = {
      name: val.name!.trim(),
      slug: val.slug!.trim().toLowerCase(),
      selfRegistrationEnabled: val.selfRegistrationEnabled ?? true,
    };

    this.platformTenantService.createTenant(this.appId(), request).subscribe({
      next: (created) => {
        this.isSubmitting.set(false);
        this.closeCreateModal();
        this.toastService.show({
          variant: 'success',
          description: `Tenant "${created.name}" created successfully.`,
        });
        this.loadTenants();
      },
      error: (err) => {
        this.isSubmitting.set(false);
        this.modalError.set(problemMessage(err, 'Failed to create tenant.'));
      },
    });
  }

  toggleTenantStatus(tenant: TenantSummaryResponse): void {
    if (tenant.status === 'ACTIVE') {
      this.platformTenantService.disableTenant(this.appId(), tenant.id!).subscribe({
        next: () => {
          this.toastService.show({
            variant: 'success',
            description: `Tenant "${tenant.name}" disabled.`,
          });
          this.loadTenants();
        },
        error: (err) => this.error.set(problemMessage(err, 'Failed to disable tenant.')),
      });
    } else {
      this.platformTenantService.enableTenant(this.appId(), tenant.id!).subscribe({
        next: () => {
          this.toastService.show({
            variant: 'success',
            description: `Tenant "${tenant.name}" enabled.`,
          });
          this.loadTenants();
        },
        error: (err) => this.error.set(problemMessage(err, 'Failed to enable tenant.')),
      });
    }
  }
}
