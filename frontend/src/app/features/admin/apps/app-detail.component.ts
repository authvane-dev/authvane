import { Component, OnInit, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { AppManagementService } from '../../../core/api/api/app-management.service';
import { SigningKeysManagementService } from '../../../core/api/api/signing-keys-management.service';
import { AppManagerManagementService } from '../../../core/api/api/app-manager-management.service';
import { AppResponse } from '../../../core/api/model/app-response';
import { SigningKeyResponse } from '../../../core/api/model/signing-key-response';
import { ManagerResponse } from '../../../core/api/model/manager-response';

@Component({
  selector: 'app-admin-app-detail',
  standalone: true,
  imports: [CommonModule, ReactiveFormsModule, RouterLink],
  template: `
    <div class="space-y-6">
      <!-- Breadcrumbs and Header -->
      <div>
        <div class="flex items-center space-x-2 text-xs text-muted-foreground mb-2">
          <a routerLink="/admin/apps" class="hover:underline">Applications</a>
          <span>/</span>
          <span class="text-foreground font-medium">{{ app()?.name || 'Loading...' }}</span>
        </div>
        <div class="flex items-center justify-between">
          <div class="flex items-center space-x-3">
            <h1 class="text-2xl font-bold tracking-tight text-foreground">{{ app()?.name }}</h1>
            <span
              *ngIf="app()"
              class="inline-flex items-center px-2 py-0.5 rounded-full text-xs font-medium"
              [ngClass]="{
                'bg-green-500/10 text-green-700 dark:text-green-300': app()?.status === 'ACTIVE',
                'bg-zinc-500/10 text-zinc-700 dark:text-zinc-400': app()?.status === 'DISABLED'
              }"
            >
              {{ app()?.status }}
            </span>
            <span
              *ngIf="app()?.primaryOwner"
              class="inline-flex items-center px-2 py-0.5 rounded text-xs font-medium bg-blue-500/10 text-blue-700 dark:text-blue-300"
            >
              Primary Owner
            </span>
          </div>
        </div>
      </div>

      <!-- Tabs Navigation -->
      <div class="border-b flex space-x-6 text-sm">
        <button
          (click)="activeTab.set('settings')"
          class="pb-2.5 font-medium border-b-2 transition-colors"
          [ngClass]="activeTab() === 'settings' ? 'border-primary text-primary' : 'border-transparent text-muted-foreground hover:text-foreground'"
        >
          Settings
        </button>
        <button
          (click)="activeTab.set('managers')"
          class="pb-2.5 font-medium border-b-2 transition-colors"
          [ngClass]="activeTab() === 'managers' ? 'border-primary text-primary' : 'border-transparent text-muted-foreground hover:text-foreground'"
        >
          Managers
        </button>
        <button
          (click)="activeTab.set('keys')"
          class="pb-2.5 font-medium border-b-2 transition-colors"
          [ngClass]="activeTab() === 'keys' ? 'border-primary text-primary' : 'border-transparent text-muted-foreground hover:text-foreground'"
        >
          Signing Keys
        </button>
      </div>

      <!-- Tab Content: Settings -->
      <div *ngIf="activeTab() === 'settings'" class="space-y-6 max-w-2xl">
        <div *ngIf="settingsMessage()" class="p-3 rounded-md bg-green-500/10 border border-green-500/20 text-xs text-green-700 dark:text-green-300">
          {{ settingsMessage() }}
        </div>
        <div *ngIf="settingsError()" class="p-3 rounded-md bg-destructive/10 border border-destructive/20 text-xs text-destructive">
          {{ settingsError() }}
        </div>

        <form [formGroup]="settingsForm" (ngSubmit)="onSaveSettings()" class="p-6 bg-card border rounded-lg space-y-4">
          <h2 class="text-base font-semibold text-foreground">General Information</h2>

          <div>
            <label class="block text-xs font-medium text-foreground mb-1">Application Slug</label>
            <input
              type="text"
              [value]="app()?.slug"
              disabled
              class="w-full px-3 py-2 border rounded-md text-sm bg-muted text-muted-foreground cursor-not-allowed font-mono text-xs"
            />
            <p class="text-[11px] text-muted-foreground mt-1">Application slug is immutable once created.</p>
          </div>

          <div>
            <label class="block text-xs font-medium text-foreground mb-1" for="name">Application Name</label>
            <input
              id="name"
              type="text"
              formControlName="name"
              class="w-full px-3 py-2 border rounded-md text-sm bg-background focus:outline-none focus:ring-2 focus:ring-primary"
            />
          </div>

          <div>
            <label class="block text-xs font-medium text-foreground mb-1" for="description">Description</label>
            <textarea
              id="description"
              rows="3"
              formControlName="description"
              placeholder="Brief description of this application..."
              class="w-full px-3 py-2 border rounded-md text-sm bg-background focus:outline-none focus:ring-2 focus:ring-primary"
            ></textarea>
          </div>

          <div class="pt-2">
            <button
              type="submit"
              [disabled]="settingsForm.invalid || savingSettings()"
              class="px-4 py-2 bg-primary text-primary-foreground text-sm font-medium rounded-md hover:bg-primary/90 disabled:opacity-50 transition-colors"
            >
              <span *ngIf="savingSettings()">Saving...</span>
              <span *ngIf="!savingSettings()">Save Changes</span>
            </button>
          </div>
        </form>

        <!-- Status Management (Primary Owner Only) -->
        <div *ngIf="app()?.primaryOwner" class="p-6 bg-card border rounded-lg space-y-4">
          <h2 class="text-base font-semibold text-foreground">Application Status</h2>
          <p class="text-xs text-muted-foreground">
            Disabling this application will immediately revoke all active refresh tokens and reject further user logins.
          </p>

          <div class="pt-2">
            <button
              *ngIf="app()?.status === 'ACTIVE'"
              type="button"
              (click)="showDisableConfirm.set(true)"
              class="px-4 py-2 bg-destructive text-destructive-foreground text-sm font-medium rounded-md hover:bg-destructive/90 transition-colors"
            >
              Disable Application
            </button>

            <button
              *ngIf="app()?.status === 'DISABLED'"
              type="button"
              (click)="onEnableApp()"
              class="px-4 py-2 bg-primary text-primary-foreground text-sm font-medium rounded-md hover:bg-primary/90 transition-colors"
            >
              Enable Application
            </button>
          </div>
        </div>
      </div>

      <!-- Tab Content: Managers -->
      <div *ngIf="activeTab() === 'managers'" class="space-y-6">
        <div class="flex items-center justify-between">
          <div>
            <h2 class="text-base font-semibold text-foreground">Application Managers</h2>
            <p class="text-xs text-muted-foreground mt-0.5">Manage team members with administrative access to this application.</p>
          </div>

          <button
            (click)="openInviteModal()"
            class="px-3.5 py-1.5 bg-primary text-primary-foreground text-xs font-semibold rounded-md hover:bg-primary/90 transition-colors shadow-sm"
          >
            + Invite Manager
          </button>
        </div>

        <div *ngIf="managerMessage()" class="p-3 rounded-md bg-green-500/10 border border-green-500/20 text-xs text-green-700 dark:text-green-300">
          {{ managerMessage() }}
        </div>
        <div *ngIf="managerError()" class="p-3 rounded-md bg-destructive/10 border border-destructive/20 text-xs text-destructive">
          {{ managerError() }}
        </div>

        <div class="border rounded-lg bg-card overflow-hidden">
          <table class="w-full text-left border-collapse text-xs">
            <thead>
              <tr class="border-b bg-muted/50 font-semibold text-muted-foreground uppercase tracking-wider">
                <th class="py-3 px-4">Name</th>
                <th class="py-3 px-4">Email</th>
                <th class="py-3 px-4">Status</th>
                <th class="py-3 px-4">Role</th>
                <th class="py-3 px-4 text-right">Actions</th>
              </tr>
            </thead>
            <tbody class="divide-y divide-border">
              <tr *ngFor="let m of managers()">
                <td class="py-3.5 px-4 font-medium text-foreground">{{ m.firstName }} {{ m.lastName }}</td>
                <td class="py-3.5 px-4 text-muted-foreground">{{ m.email }}</td>
                <td class="py-3.5 px-4">
                  <span
                    class="inline-flex items-center px-2 py-0.5 rounded text-[11px] font-medium"
                    [ngClass]="{
                      'bg-green-500/10 text-green-700 dark:text-green-300': m.status === 'ACTIVE',
                      'bg-amber-500/10 text-amber-700 dark:text-amber-300': m.status === 'INVITED'
                    }"
                  >
                    {{ m.status }}
                  </span>
                </td>
                <td class="py-3.5 px-4">
                  <span
                    class="inline-flex items-center px-2 py-0.5 rounded text-[11px] font-medium"
                    [ngClass]="{
                      'bg-blue-500/10 text-blue-700 dark:text-blue-300': m.primaryOwner,
                      'bg-muted text-muted-foreground': !m.primaryOwner
                    }"
                  >
                    {{ m.primaryOwner ? 'Primary Owner' : 'Member' }}
                  </span>
                </td>
                <td class="py-3.5 px-4 text-right space-x-2">
                  <button
                    *ngIf="app()?.primaryOwner && !m.primaryOwner && m.status === 'ACTIVE'"
                    (click)="openTransferModal(m)"
                    class="text-xs text-primary hover:underline font-medium"
                  >
                    Transfer Ownership
                  </button>
                  <button
                    *ngIf="app()?.primaryOwner && !m.primaryOwner"
                    (click)="openRemoveModal(m)"
                    class="text-xs text-destructive hover:underline font-medium"
                  >
                    Remove
                  </button>
                </td>
              </tr>
            </tbody>
          </table>
        </div>
      </div>

      <!-- Tab Content: Signing Keys -->
      <div *ngIf="activeTab() === 'keys'" class="space-y-6">
        <div class="flex items-center justify-between">
          <div>
            <h2 class="text-base font-semibold text-foreground">Asymmetric Signing Keys (RS256)</h2>
            <p class="text-xs text-muted-foreground mt-0.5">Manage token signing keys and initiate key rotations.</p>
          </div>

          <button
            *ngIf="app()?.primaryOwner"
            (click)="showRotateConfirm.set(true)"
            [disabled]="rotatingKey()"
            class="px-3.5 py-1.5 bg-secondary text-secondary-foreground text-xs font-semibold rounded-md hover:bg-secondary/80 border transition-colors shadow-sm"
          >
            Rotate Key
          </button>
        </div>

        <div *ngIf="keyMessage()" class="p-3 rounded-md bg-green-500/10 border border-green-500/20 text-xs text-green-700 dark:text-green-300">
          {{ keyMessage() }}
        </div>
        <div *ngIf="keyError()" class="p-3 rounded-md bg-destructive/10 border border-destructive/20 text-xs text-destructive">
          {{ keyError() }}
        </div>

        <div class="border rounded-lg bg-card overflow-hidden">
          <table class="w-full text-left border-collapse text-xs">
            <thead>
              <tr class="border-b bg-muted/50 font-semibold text-muted-foreground uppercase tracking-wider">
                <th class="py-3 px-4">Key ID (kid)</th>
                <th class="py-3 px-4">Status</th>
                <th class="py-3 px-4">Algorithm</th>
                <th class="py-3 px-4">Activated At</th>
                <th class="py-3 px-4">Retired At</th>
              </tr>
            </thead>
            <tbody class="divide-y divide-border">
              <tr *ngFor="let k of keys()">
                <td class="py-3 px-4 font-mono font-medium text-foreground">{{ k.kid }}</td>
                <td class="py-3 px-4">
                  <span
                    class="inline-flex items-center px-2 py-0.5 rounded text-[11px] font-medium"
                    [ngClass]="{
                      'bg-green-500/10 text-green-700 dark:text-green-300': k.status === 'ACTIVE',
                      'bg-amber-500/10 text-amber-700 dark:text-amber-300': k.status === 'RETIRING',
                      'bg-zinc-500/10 text-zinc-700 dark:text-zinc-400': k.status === 'RETIRED'
                    }"
                  >
                    {{ k.status }}
                  </span>
                </td>
                <td class="py-3 px-4 font-mono">{{ k.algorithm || 'RS256' }}</td>
                <td class="py-3 px-4 text-muted-foreground">{{ k.activatedAt ? (k.activatedAt | date:'medium') : '—' }}</td>
                <td class="py-3 px-4 text-muted-foreground">{{ k.retiredAt ? (k.retiredAt | date:'medium') : '—' }}</td>
              </tr>
            </tbody>
          </table>
        </div>
      </div>

      <!-- Invite Manager Modal -->
      <div
        *ngIf="showInviteModal()"
        class="fixed inset-0 z-50 flex items-center justify-center bg-background/80 backdrop-blur-sm p-4"
      >
        <div class="w-full max-w-md bg-card border rounded-lg shadow-lg p-6 space-y-4">
          <div class="flex items-center justify-between">
            <h2 class="text-lg font-bold text-foreground">Invite Application Manager</h2>
            <button (click)="closeInviteModal()" class="text-muted-foreground hover:text-foreground text-sm font-semibold">✕</button>
          </div>

          <div *ngIf="inviteError()" class="p-3 rounded-md bg-destructive/10 border border-destructive/20 text-xs text-destructive">
            {{ inviteError() }}
          </div>

          <form [formGroup]="inviteForm" (ngSubmit)="onInviteSubmit()" class="space-y-4">
            <div class="grid grid-cols-2 gap-4">
              <div>
                <label class="block text-xs font-medium text-foreground mb-1" for="inviteFirst">First Name</label>
                <input
                  id="inviteFirst"
                  type="text"
                  formControlName="firstName"
                  class="w-full px-3 py-2 border rounded-md text-sm bg-background focus:outline-none focus:ring-2 focus:ring-primary"
                />
              </div>
              <div>
                <label class="block text-xs font-medium text-foreground mb-1" for="inviteLast">Last Name</label>
                <input
                  id="inviteLast"
                  type="text"
                  formControlName="lastName"
                  class="w-full px-3 py-2 border rounded-md text-sm bg-background focus:outline-none focus:ring-2 focus:ring-primary"
                />
              </div>
            </div>

            <div>
              <label class="block text-xs font-medium text-foreground mb-1" for="inviteEmail">Email Address</label>
              <input
                id="inviteEmail"
                type="email"
                formControlName="email"
                class="w-full px-3 py-2 border rounded-md text-sm bg-background focus:outline-none focus:ring-2 focus:ring-primary"
              />
            </div>

            <div class="flex justify-end space-x-2 pt-2">
              <button
                type="button"
                (click)="closeInviteModal()"
                class="px-4 py-2 border rounded-md text-sm font-medium hover:bg-muted transition-colors"
              >
                Cancel
              </button>
              <button
                type="submit"
                [disabled]="inviteForm.invalid || inviting()"
                class="px-4 py-2 bg-primary text-primary-foreground text-sm font-medium rounded-md hover:bg-primary/90 disabled:opacity-50 transition-colors"
              >
                <span *ngIf="inviting()">Sending...</span>
                <span *ngIf="!inviting()">Send Invitation</span>
              </button>
            </div>
          </form>
        </div>
      </div>

      <!-- Remove Member Confirmation Modal -->
      <div
        *ngIf="showRemoveModal()"
        class="fixed inset-0 z-50 flex items-center justify-center bg-background/80 backdrop-blur-sm p-4"
      >
        <div class="w-full max-w-md bg-card border rounded-lg shadow-lg p-6 space-y-4">
          <h2 class="text-lg font-bold text-foreground">Remove Manager?</h2>
          <p class="text-xs text-muted-foreground">
            Are you sure you want to remove <strong>{{ targetManager()?.firstName }} {{ targetManager()?.lastName }}</strong> from {{ app()?.name }}? Their management access to this application will be revoked immediately.
          </p>
          <div class="flex justify-end space-x-2 pt-2">
            <button
              type="button"
              (click)="showRemoveModal.set(false)"
              class="px-4 py-2 border rounded-md text-sm font-medium hover:bg-muted transition-colors"
            >
              Cancel
            </button>
            <button
              type="button"
              (click)="onConfirmRemove()"
              class="px-4 py-2 bg-destructive text-destructive-foreground text-sm font-medium rounded-md hover:bg-destructive/90 transition-colors"
            >
              Remove
            </button>
          </div>
        </div>
      </div>

      <!-- Transfer Ownership Confirmation Modal -->
      <div
        *ngIf="showTransferModal()"
        class="fixed inset-0 z-50 flex items-center justify-center bg-background/80 backdrop-blur-sm p-4"
      >
        <div class="w-full max-w-md bg-card border rounded-lg shadow-lg p-6 space-y-4">
          <h2 class="text-lg font-bold text-foreground">Transfer Primary Ownership?</h2>
          <p class="text-xs text-muted-foreground">
            Transfer primary ownership of <strong>{{ app()?.name }}</strong> to <strong>{{ targetManager()?.firstName }} {{ targetManager()?.lastName }}</strong>? You will remain a regular member and will relinquish primary ownership permissions (such as key rotation and app deletion).
          </p>
          <div class="flex justify-end space-x-2 pt-2">
            <button
              type="button"
              (click)="showTransferModal.set(false)"
              class="px-4 py-2 border rounded-md text-sm font-medium hover:bg-muted transition-colors"
            >
              Cancel
            </button>
            <button
              type="button"
              (click)="onConfirmTransfer()"
              class="px-4 py-2 bg-primary text-primary-foreground text-sm font-medium rounded-md hover:bg-primary/90 transition-colors"
            >
              Transfer Ownership
            </button>
          </div>
        </div>
      </div>

      <!-- Disable Confirmation Modal -->
      <div
        *ngIf="showDisableConfirm()"
        class="fixed inset-0 z-50 flex items-center justify-center bg-background/80 backdrop-blur-sm p-4"
      >
        <div class="w-full max-w-md bg-card border rounded-lg shadow-lg p-6 space-y-4">
          <h2 class="text-lg font-bold text-foreground">Disable Application?</h2>
          <p class="text-xs text-muted-foreground">
            Are you sure you want to disable <strong>{{ app()?.name }}</strong>? All active user sessions and refresh tokens will be immediately invalidated.
          </p>
          <div class="flex justify-end space-x-2 pt-2">
            <button
              type="button"
              (click)="showDisableConfirm.set(false)"
              class="px-4 py-2 border rounded-md text-sm font-medium hover:bg-muted transition-colors"
            >
              Cancel
            </button>
            <button
              type="button"
              (click)="onDisableApp()"
              class="px-4 py-2 bg-destructive text-destructive-foreground text-sm font-medium rounded-md hover:bg-destructive/90 transition-colors"
            >
              Yes, Disable App
            </button>
          </div>
        </div>
      </div>

      <!-- Rotate Key Confirmation Modal -->
      <div
        *ngIf="showRotateConfirm()"
        class="fixed inset-0 z-50 flex items-center justify-center bg-background/80 backdrop-blur-sm p-4"
      >
        <div class="w-full max-w-md bg-card border rounded-lg shadow-lg p-6 space-y-4">
          <h2 class="text-lg font-bold text-foreground">Rotate Signing Key?</h2>
          <p class="text-xs text-muted-foreground">
            A new RS256 key pair will be generated. The existing active key will enter a 24-hour retirement period to allow existing access tokens to expire smoothly before full retirement.
          </p>
          <div class="flex justify-end space-x-2 pt-2">
            <button
              type="button"
              (click)="showRotateConfirm.set(false)"
              class="px-4 py-2 border rounded-md text-sm font-medium hover:bg-muted transition-colors"
            >
              Cancel
            </button>
            <button
              type="button"
              (click)="onRotateKey()"
              class="px-4 py-2 bg-primary text-primary-foreground text-sm font-medium rounded-md hover:bg-primary/90 transition-colors"
            >
              Rotate Key
            </button>
          </div>
        </div>
      </div>
    </div>
  `
})
export class AppDetailComponent implements OnInit {
  private route = inject(ActivatedRoute);
  private router = inject(Router);
  private fb = inject(FormBuilder);
  private appManagementService = inject(AppManagementService);
  private signingKeysManagementService = inject(SigningKeysManagementService);
  private appManagerManagementService = inject(AppManagerManagementService);

  appId = '';
  app = signal<AppResponse | null>(null);
  keys = signal<SigningKeyResponse[]>([]);
  managers = signal<ManagerResponse[]>([]);
  activeTab = signal<'settings' | 'managers' | 'keys'>('settings');

  savingSettings = signal(false);
  rotatingKey = signal(false);
  inviting = signal(false);

  settingsMessage = signal<string | null>(null);
  settingsError = signal<string | null>(null);
  keyMessage = signal<string | null>(null);
  keyError = signal<string | null>(null);
  managerMessage = signal<string | null>(null);
  managerError = signal<string | null>(null);
  inviteError = signal<string | null>(null);

  showDisableConfirm = signal(false);
  showRotateConfirm = signal(false);
  showInviteModal = signal(false);
  showRemoveModal = signal(false);
  showTransferModal = signal(false);

  targetManager = signal<ManagerResponse | null>(null);

  settingsForm = this.fb.group({
    name: ['', [Validators.required, Validators.minLength(2), Validators.maxLength(100)]],
    description: ['']
  });

  inviteForm = this.fb.group({
    firstName: ['', [Validators.required, Validators.maxLength(100)]],
    lastName: ['', [Validators.required, Validators.maxLength(100)]],
    email: ['', [Validators.required, Validators.email]]
  });

  ngOnInit(): void {
    this.appId = this.route.snapshot.paramMap.get('appId') || '';
    if (!this.appId) {
      this.router.navigate(['/admin/apps']);
      return;
    }

    this.loadApp();
    this.loadKeys();
    this.loadManagers();
  }

  loadApp(): void {
    this.appManagementService.getApp(this.appId).subscribe({
      next: (app) => {
        this.app.set(app);
        this.settingsForm.patchValue({
          name: app.name,
          description: app.description || ''
        });
      },
      error: () => {
        this.router.navigate(['/admin/apps']);
      }
    });
  }

  loadKeys(): void {
    this.signingKeysManagementService.listKeys(this.appId).subscribe({
      next: (keys) => {
        this.keys.set(keys || []);
      },
      error: () => {}
    });
  }

  loadManagers(): void {
    this.appManagerManagementService.listManagers(this.appId).subscribe({
      next: (mgrs) => {
        this.managers.set(mgrs || []);
      },
      error: () => {}
    });
  }

  onSaveSettings(): void {
    if (this.settingsForm.invalid) {
      return;
    }

    this.savingSettings.set(true);
    this.settingsMessage.set(null);
    this.settingsError.set(null);

    const { name, description } = this.settingsForm.value;

    this.appManagementService.updateApp(this.appId, { name: name!, description: description || undefined }).subscribe({
      next: (updated) => {
        this.savingSettings.set(false);
        this.app.set(updated);
        this.settingsMessage.set('Application settings updated successfully.');
      },
      error: (err) => {
        this.savingSettings.set(false);
        this.settingsError.set(err?.error?.detail || err?.message || 'Failed to update settings.');
      }
    });
  }

  onDisableApp(): void {
    this.showDisableConfirm.set(false);
    this.appManagementService.disableApp(this.appId).subscribe({
      next: () => {
        this.loadApp();
      },
      error: (err) => {
        this.settingsError.set(err?.error?.detail || err?.message || 'Failed to disable application.');
      }
    });
  }

  onEnableApp(): void {
    this.appManagementService.enableApp(this.appId).subscribe({
      next: () => {
        this.loadApp();
      },
      error: (err) => {
        this.settingsError.set(err?.error?.detail || err?.message || 'Failed to enable application.');
      }
    });
  }

  onRotateKey(): void {
    this.showRotateConfirm.set(false);
    this.rotatingKey.set(true);
    this.keyMessage.set(null);
    this.keyError.set(null);

    this.signingKeysManagementService.rotateKey(this.appId).subscribe({
      next: () => {
        this.rotatingKey.set(false);
        this.keyMessage.set('Signing key rotated successfully. New active key generated.');
        this.loadKeys();
      },
      error: (err) => {
        this.rotatingKey.set(false);
        this.keyError.set(err?.error?.detail || err?.message || 'Failed to rotate signing key.');
      }
    });
  }

  openInviteModal(): void {
    this.inviteForm.reset();
    this.inviteError.set(null);
    this.showInviteModal.set(true);
  }

  closeInviteModal(): void {
    this.showInviteModal.set(false);
  }

  onInviteSubmit(): void {
    if (this.inviteForm.invalid) {
      return;
    }

    this.inviting.set(true);
    this.inviteError.set(null);

    const val = this.inviteForm.value;
    const req = {
      email: val.email!,
      firstName: val.firstName!,
      lastName: val.lastName!
    };

    this.appManagerManagementService.inviteManager(this.appId, req).subscribe({
      next: () => {
        this.inviting.set(false);
        this.closeInviteModal();
        this.managerMessage.set('Invitation sent successfully.');
        this.loadManagers();
      },
      error: (err) => {
        this.inviting.set(false);
        this.inviteError.set(err?.error?.detail || err?.message || 'Failed to send invitation.');
      }
    });
  }

  openRemoveModal(m: ManagerResponse): void {
    this.targetManager.set(m);
    this.showRemoveModal.set(true);
  }

  onConfirmRemove(): void {
    const target = this.targetManager();
    if (!target || !target.appManagerId) {
      return;
    }

    this.showRemoveModal.set(false);
    this.appManagerManagementService.removeManager(this.appId, target.appManagerId).subscribe({
      next: () => {
        this.managerMessage.set('Manager removed successfully.');
        this.loadManagers();
      },
      error: (err) => {
        this.managerError.set(err?.error?.detail || err?.message || 'Failed to remove manager.');
      }
    });
  }

  openTransferModal(m: ManagerResponse): void {
    this.targetManager.set(m);
    this.showTransferModal.set(true);
  }

  onConfirmTransfer(): void {
    const target = this.targetManager();
    if (!target || !target.appManagerId) {
      return;
    }

    this.showTransferModal.set(false);
    this.appManagerManagementService.transferOwnership(this.appId, target.appManagerId).subscribe({
      next: () => {
        this.managerMessage.set('Primary ownership transferred successfully.');
        this.loadApp();
        this.loadManagers();
      },
      error: (err) => {
        this.managerError.set(err?.error?.detail || err?.message || 'Failed to transfer ownership.');
      }
    });
  }
}
