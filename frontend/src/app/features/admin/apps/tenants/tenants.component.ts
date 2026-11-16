import { Component, OnInit, inject, input, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormBuilder, FormsModule, ReactiveFormsModule, Validators } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { TenantManagementService } from '../../../../core/api/api/tenant-management.service';
import { TenantSummaryResponse } from '../../../../core/api/model/tenant-summary-response';
import { PagedResponseTenantSummaryResponse } from '../../../../core/api/model/paged-response-tenant-summary-response';

@Component({
  selector: 'app-tenants',
  standalone: true,
  imports: [CommonModule, ReactiveFormsModule, FormsModule, RouterLink],
  template: `
    <div class="space-y-6">
      <!-- Header -->
      <div class="flex items-center justify-between">
        <div>
          <h2 class="text-base font-semibold text-foreground">Tenants</h2>
          <p class="text-xs text-muted-foreground mt-0.5">
            Manage customer organizations and isolated environments under this application.
          </p>
        </div>

        <button
          (click)="openCreateModal()"
          class="px-3.5 py-1.5 bg-primary text-primary-foreground text-xs font-semibold rounded-md hover:bg-primary/90 transition-colors shadow-sm"
        >
          + Create Tenant
        </button>
      </div>

      <!-- Feedback Messages -->
      <div *ngIf="message()" class="p-3 rounded-md bg-green-500/10 border border-green-500/20 text-xs text-green-700 dark:text-green-300">
        {{ message() }}
      </div>
      <div *ngIf="error()" class="p-3 rounded-md bg-destructive/10 border border-destructive/20 text-xs text-destructive">
        {{ error() }}
      </div>

      <!-- Search and Filter Bar -->
      <div class="flex items-center space-x-3">
        <div class="relative flex-1 max-w-sm">
          <input
            type="text"
            [(ngModel)]="searchQuery"
            (ngModelChange)="onSearchChange()"
            placeholder="Search by name or slug..."
            class="w-full pl-3 pr-3 py-1.5 text-xs bg-background border rounded-md focus:outline-none focus:ring-2 focus:ring-primary"
          />
        </div>
      </div>

      <!-- Tenants Table -->
      <div class="border rounded-lg bg-card overflow-hidden">
        <table class="w-full text-left border-collapse text-xs">
          <thead>
            <tr class="border-b bg-muted/50 font-semibold text-muted-foreground uppercase tracking-wider">
              <th class="py-3 px-4">Organization Name</th>
              <th class="py-3 px-4">Slug</th>
              <th class="py-3 px-4">Status</th>
              <th class="py-3 px-4 text-center">Users</th>
              <th class="py-3 px-4 text-right">Actions</th>
            </tr>
          </thead>
          <tbody class="divide-y divide-border">
            <tr *ngIf="tenants().length === 0 && !loading()">
              <td colspan="5" class="py-8 text-center text-muted-foreground">
                No tenants found. Click "Create Tenant" to provision a new tenant.
              </td>
            </tr>
            <tr *ngFor="let t of tenants()" class="hover:bg-muted/20">
              <td class="py-3.5 px-4 font-semibold text-foreground">
                <a
                  [routerLink]="['/admin/apps', appId(), 'tenants', t.id]"
                  class="hover:underline text-primary"
                >
                  {{ t.name }}
                </a>
              </td>
              <td class="py-3.5 px-4 font-mono text-muted-foreground">
                {{ t.slug }}
              </td>
              <td class="py-3.5 px-4">
                <span
                  class="inline-flex items-center px-2 py-0.5 rounded text-[11px] font-medium"
                  [ngClass]="{
                    'bg-green-500/10 text-green-700 dark:text-green-300': t.status === 'ACTIVE',
                    'bg-zinc-500/10 text-zinc-700 dark:text-zinc-400': t.status === 'INACTIVE'
                  }"
                >
                  {{ t.status }}
                </span>
              </td>
              <td class="py-3.5 px-4 text-center">
                <span class="inline-flex items-center px-2 py-0.5 rounded text-[11px] font-medium bg-muted text-muted-foreground">
                  {{ t.userCount || 0 }}
                </span>
              </td>
              <td class="py-3.5 px-4 text-right space-x-2">
                <a
                  [routerLink]="['/admin/apps', appId(), 'tenants', t.id]"
                  class="text-xs text-primary hover:underline font-medium"
                >
                  Manage
                </a>
                <button
                  *ngIf="t.status === 'ACTIVE'"
                  (click)="toggleTenantStatus(t)"
                  class="text-xs text-destructive hover:underline font-medium"
                >
                  Disable
                </button>
                <button
                  *ngIf="t.status === 'INACTIVE'"
                  (click)="toggleTenantStatus(t)"
                  class="text-xs text-green-600 hover:underline font-medium"
                >
                  Enable
                </button>
              </td>
            </tr>
          </tbody>
        </table>

        <!-- Pagination Controls -->
        <div class="px-4 py-3 border-t bg-muted/20 flex items-center justify-between text-xs text-muted-foreground">
          <span>
            Total {{ totalElements() }} tenants (Page {{ page() + 1 }} of {{ totalPages() || 1 }})
          </span>
          <div class="flex space-x-2">
            <button
              (click)="previousPage()"
              [disabled]="page() === 0"
              class="px-2.5 py-1 border rounded bg-background hover:bg-muted disabled:opacity-50 disabled:cursor-not-allowed"
            >
              Previous
            </button>
            <button
              (click)="nextPage()"
              [disabled]="page() >= totalPages() - 1"
              class="px-2.5 py-1 border rounded bg-background hover:bg-muted disabled:opacity-50 disabled:cursor-not-allowed"
            >
              Next
            </button>
          </div>
        </div>
      </div>

      <!-- Create Tenant Modal -->
      <div
        *ngIf="showCreateModal()"
        class="fixed inset-0 z-50 flex items-center justify-center bg-background/80 backdrop-blur-sm p-4"
      >
        <div class="w-full max-w-md bg-card border rounded-lg shadow-lg p-6 space-y-4">
          <div class="flex items-center justify-between pb-2 border-b">
            <div>
              <h2 class="text-base font-bold text-foreground">Create New Tenant</h2>
              <p class="text-xs text-muted-foreground">Provision an isolated customer workspace with default role templates.</p>
            </div>
            <button (click)="closeCreateModal()" class="text-muted-foreground hover:text-foreground text-sm font-semibold">✕</button>
          </div>

          <div *ngIf="modalError()" class="p-3 rounded-md bg-destructive/10 border border-destructive/20 text-xs text-destructive">
            {{ modalError() }}
          </div>

          <form [formGroup]="createTenantForm" (ngSubmit)="onCreateSubmit()" class="space-y-4">
            <div>
              <label class="block text-xs font-medium text-foreground mb-1" for="tenantName">
                Organization / Company Name <span class="text-destructive">*</span>
              </label>
              <input
                id="tenantName"
                type="text"
                formControlName="name"
                (input)="onNameInput()"
                placeholder="e.g. Acme Corp"
                class="w-full px-3 py-2 border rounded-md text-xs bg-background focus:outline-none focus:ring-2 focus:ring-primary"
              />
            </div>

            <div>
              <label class="block text-xs font-medium text-foreground mb-1" for="tenantSlug">
                Slug <span class="text-destructive">*</span>
              </label>
              <input
                id="tenantSlug"
                type="text"
                formControlName="slug"
                placeholder="e.g. acme-corp"
                class="w-full px-3 py-2 border rounded-md text-xs bg-background focus:outline-none focus:ring-2 focus:ring-primary font-mono"
              />
              <p class="text-[11px] text-muted-foreground mt-1">
                Used in URLs and login routing. Only lowercase letters, numbers, and hyphens.
              </p>
            </div>

            <div class="flex items-center space-x-2 pt-1">
              <input
                id="selfReg"
                type="checkbox"
                formControlName="selfRegistrationEnabled"
                class="h-4 w-4 rounded border-gray-300 text-primary focus:ring-primary"
              />
              <label for="selfReg" class="text-xs font-medium text-foreground cursor-pointer">
                Allow user self-registration
              </label>
            </div>

            <div class="flex justify-end space-x-2 pt-4 border-t">
              <button
                type="button"
                (click)="closeCreateModal()"
                class="px-3 py-1.5 border rounded-md text-xs font-semibold hover:bg-muted transition-colors"
              >
                Cancel
              </button>
              <button
                type="submit"
                [disabled]="createTenantForm.invalid || isSubmitting()"
                class="px-3.5 py-1.5 bg-primary text-primary-foreground text-xs font-semibold rounded-md hover:bg-primary/90 transition-colors shadow-sm disabled:opacity-50"
              >
                {{ isSubmitting() ? 'Creating...' : 'Create Tenant' }}
              </button>
            </div>
          </form>
        </div>
      </div>
    </div>
  `
})
export class TenantsComponent implements OnInit {
  appId = input<string>('');

  private tenantService = inject(TenantManagementService);
  private fb = inject(FormBuilder);

  tenants = signal<TenantSummaryResponse[]>([]);
  totalElements = signal<number>(0);
  totalPages = signal<number>(0);
  page = signal<number>(0);
  pageSize = 20;

  searchQuery = '';
  loading = signal<boolean>(false);
  message = signal<string | null>(null);
  error = signal<string | null>(null);
  modalError = signal<string | null>(null);

  showCreateModal = signal<boolean>(false);
  isSubmitting = signal<boolean>(false);
  private slugManuallyEdited = false;

  createTenantForm = this.fb.group({
    name: ['', [Validators.required, Validators.maxLength(150)]],
    slug: ['', [Validators.required, Validators.pattern(/^[a-z0-9]+(-[a-z0-9]+)*$/)]],
    selfRegistrationEnabled: [true]
  });

  ngOnInit(): void {
    if (this.appId()) {
      this.loadTenants();
    }
  }

  loadTenants(): void {
    this.loading.set(true);
    const queryParam = this.searchQuery?.trim() ? this.searchQuery.trim() : undefined;
    const pageable = { page: this.page(), size: this.pageSize };

    this.tenantService.listTenants(this.appId(), pageable, queryParam).subscribe({
      next: (res: PagedResponseTenantSummaryResponse) => {
        this.tenants.set(res.content || []);
        this.totalElements.set(res.totalElements || 0);
        this.totalPages.set(res.totalPages || 0);
        this.loading.set(false);
      },
      error: (err) => {
        this.error.set(err?.error?.message || 'Failed to load tenants.');
        this.loading.set(false);
      }
    });
  }

  onSearchChange(): void {
    this.page.set(0);
    this.loadTenants();
  }

  previousPage(): void {
    if (this.page() > 0) {
      this.page.set(this.page() - 1);
      this.loadTenants();
    }
  }

  nextPage(): void {
    if (this.page() < this.totalPages() - 1) {
      this.page.set(this.page() + 1);
      this.loadTenants();
    }
  }

  openCreateModal(): void {
    this.createTenantForm.reset({
      name: '',
      slug: '',
      selfRegistrationEnabled: true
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
      selfRegistrationEnabled: val.selfRegistrationEnabled ?? true
    };

    this.tenantService.createTenant(this.appId(), request).subscribe({
      next: (created) => {
        this.isSubmitting.set(false);
        this.closeCreateModal();
        this.message.set(`Tenant "${created.name}" created successfully.`);
        this.loadTenants();
      },
      error: (err) => {
        this.isSubmitting.set(false);
        this.modalError.set(err?.error?.message || 'Failed to create tenant.');
      }
    });
  }

  toggleTenantStatus(tenant: TenantSummaryResponse): void {
    if (tenant.status === 'ACTIVE') {
      this.tenantService.disableTenant(this.appId(), tenant.id!).subscribe({
        next: () => {
          this.message.set(`Tenant "${tenant.name}" disabled.`);
          this.loadTenants();
        },
        error: (err) => this.error.set(err?.error?.message || 'Failed to disable tenant.')
      });
    } else {
      this.tenantService.enableTenant(this.appId(), tenant.id!).subscribe({
        next: () => {
          this.message.set(`Tenant "${tenant.name}" enabled.`);
          this.loadTenants();
        },
        error: (err) => this.error.set(err?.error?.message || 'Failed to enable tenant.')
      });
    }
  }
}
