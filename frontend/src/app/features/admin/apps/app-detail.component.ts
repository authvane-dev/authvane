import { Component, OnInit, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { AppManagementService } from '../../../core/api/api/app-management.service';
import { SigningKeysManagementService } from '../../../core/api/api/signing-keys-management.service';
import { AppManagerManagementService } from '../../../core/api/api/app-manager-management.service';
import { ClientManagementService } from '../../../core/api/api/client-management.service';
import { AppResponse } from '../../../core/api/model/app-response';
import { SigningKeyResponse } from '../../../core/api/model/signing-key-response';
import { ManagerResponse } from '../../../core/api/model/manager-response';
import { ClientResponse } from '../../../core/api/model/client-response';
import { CreateClientRequestClientTypeEnum } from '../../../core/api/model/create-client-request';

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
          (click)="activeTab.set('clients')"
          class="pb-2.5 font-medium border-b-2 transition-colors"
          [ngClass]="activeTab() === 'clients' ? 'border-primary text-primary' : 'border-transparent text-muted-foreground hover:text-foreground'"
        >
          Clients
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

      <!-- Tab Content: Clients -->
      <div *ngIf="activeTab() === 'clients'" class="space-y-6">
        <div class="flex items-center justify-between">
          <div>
            <h2 class="text-base font-semibold text-foreground">Clients & Applications</h2>
            <p class="text-xs text-muted-foreground mt-0.5">Manage confidential service credentials and public web/mobile clients.</p>
          </div>

          <button
            (click)="openCreateClientModal()"
            class="px-3.5 py-1.5 bg-primary text-primary-foreground text-xs font-semibold rounded-md hover:bg-primary/90 transition-colors shadow-sm"
          >
            + Create Client
          </button>
        </div>

        <div *ngIf="clientMessage()" class="p-3 rounded-md bg-green-500/10 border border-green-500/20 text-xs text-green-700 dark:text-green-300">
          {{ clientMessage() }}
        </div>
        <div *ngIf="clientError()" class="p-3 rounded-md bg-destructive/10 border border-destructive/20 text-xs text-destructive">
          {{ clientError() }}
        </div>

        <div class="border rounded-lg bg-card overflow-hidden">
          <table class="w-full text-left border-collapse text-xs">
            <thead>
              <tr class="border-b bg-muted/50 font-semibold text-muted-foreground uppercase tracking-wider">
                <th class="py-3 px-4">Name</th>
                <th class="py-3 px-4">Client ID</th>
                <th class="py-3 px-4">Type</th>
                <th class="py-3 px-4">Status</th>
                <th class="py-3 px-4">Allowed Origins</th>
                <th class="py-3 px-4 text-right">Actions</th>
              </tr>
            </thead>
            <tbody class="divide-y divide-border">
              <tr *ngFor="let c of clients()">
                <td class="py-3.5 px-4 font-medium text-foreground">
                  <div class="flex items-center space-x-2">
                    <span>{{ c.name }}</span>
                    <span
                      *ngIf="c.builtIn"
                      class="inline-flex items-center px-1.5 py-0.5 rounded text-[10px] font-medium bg-muted text-muted-foreground"
                    >
                      Built-in
                    </span>
                  </div>
                </td>
                <td class="py-3.5 px-4 font-mono text-muted-foreground">{{ c.clientId }}</td>
                <td class="py-3.5 px-4">
                  <span
                    class="inline-flex items-center px-2 py-0.5 rounded text-[11px] font-medium"
                    [ngClass]="{
                      'bg-purple-500/10 text-purple-700 dark:text-purple-300': c.clientType === 'CONFIDENTIAL',
                      'bg-blue-500/10 text-blue-700 dark:text-blue-300': c.clientType === 'PUBLIC'
                    }"
                  >
                    {{ c.clientType }}
                  </span>
                </td>
                <td class="py-3.5 px-4">
                  <span
                    class="inline-flex items-center px-2 py-0.5 rounded text-[11px] font-medium"
                    [ngClass]="{
                      'bg-green-500/10 text-green-700 dark:text-green-300': c.status === 'ACTIVE',
                      'bg-zinc-500/10 text-zinc-700 dark:text-zinc-400': c.status === 'INACTIVE'
                    }"
                  >
                    {{ c.status }}
                  </span>
                </td>
                <td class="py-3.5 px-4 text-muted-foreground">
                  <div *ngIf="c.clientType === 'PUBLIC' && c.allowedOrigins && c.allowedOrigins.length > 0" class="flex flex-wrap gap-1">
                    <span
                      *ngFor="let origin of c.allowedOrigins"
                      class="inline-flex items-center px-1.5 py-0.5 rounded text-[10px] font-mono bg-muted text-foreground"
                    >
                      {{ origin }}
                    </span>
                  </div>
                  <span *ngIf="c.clientType === 'CONFIDENTIAL' || !c.allowedOrigins || c.allowedOrigins.length === 0">—</span>
                </td>
                <td class="py-3.5 px-4 text-right space-x-2">
                  <ng-container *ngIf="!c.builtIn">
                    <button
                      *ngIf="c.clientType === 'CONFIDENTIAL'"
                      (click)="openRotateSecretModal(c)"
                      class="text-xs text-primary hover:underline font-medium"
                    >
                      Rotate Secret
                    </button>
                    <button
                      *ngIf="c.status === 'ACTIVE'"
                      (click)="openDisableClientModal(c)"
                      class="text-xs text-amber-600 dark:text-amber-400 hover:underline font-medium"
                    >
                      Disable
                    </button>
                    <button
                      *ngIf="c.status === 'INACTIVE'"
                      (click)="onEnableClient(c)"
                      class="text-xs text-primary hover:underline font-medium"
                    >
                      Enable
                    </button>
                    <button
                      (click)="openDeleteClientModal(c)"
                      class="text-xs text-destructive hover:underline font-medium"
                    >
                      Delete
                    </button>
                  </ng-container>
                  <span *ngIf="c.builtIn" class="text-xs text-muted-foreground italic">Protected</span>
                </td>
              </tr>
            </tbody>
          </table>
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

      <!-- Create Client Modal -->
      <div
        *ngIf="showCreateClientModal()"
        class="fixed inset-0 z-50 flex items-center justify-center bg-background/80 backdrop-blur-sm p-4"
      >
        <div class="w-full max-w-md bg-card border rounded-lg shadow-lg p-6 space-y-4">
          <div class="flex items-center justify-between">
            <h2 class="text-lg font-bold text-foreground">Create New Client</h2>
            <button (click)="closeCreateClientModal()" class="text-muted-foreground hover:text-foreground text-sm font-semibold">✕</button>
          </div>

          <div *ngIf="createClientError()" class="p-3 rounded-md bg-destructive/10 border border-destructive/20 text-xs text-destructive">
            {{ createClientError() }}
          </div>

          <form [formGroup]="createClientForm" (ngSubmit)="onCreateClientSubmit()" class="space-y-4">
            <div>
              <label class="block text-xs font-medium text-foreground mb-1" for="clientName">Client Name</label>
              <input
                id="clientName"
                type="text"
                formControlName="name"
                placeholder="e.g. Orders Service or Web Dashboard"
                class="w-full px-3 py-2 border rounded-md text-sm bg-background focus:outline-none focus:ring-2 focus:ring-primary"
              />
            </div>

            <div>
              <label class="block text-xs font-medium text-foreground mb-1">Client Type</label>
              <div class="grid grid-cols-2 gap-3">
                <label
                  class="flex items-center p-3 border rounded-md cursor-pointer transition-colors"
                  [ngClass]="createClientForm.get('clientType')?.value === 'CONFIDENTIAL' ? 'border-primary bg-primary/5' : 'hover:bg-muted'"
                >
                  <input
                    type="radio"
                    formControlName="clientType"
                    value="CONFIDENTIAL"
                    class="sr-only"
                  />
                  <div>
                    <div class="text-xs font-semibold text-foreground">Confidential</div>
                    <div class="text-[11px] text-muted-foreground">Server-side backend / API service</div>
                  </div>
                </label>

                <label
                  class="flex items-center p-3 border rounded-md cursor-pointer transition-colors"
                  [ngClass]="createClientForm.get('clientType')?.value === 'PUBLIC' ? 'border-primary bg-primary/5' : 'hover:bg-muted'"
                >
                  <input
                    type="radio"
                    formControlName="clientType"
                    value="PUBLIC"
                    class="sr-only"
                  />
                  <div>
                    <div class="text-xs font-semibold text-foreground">Public</div>
                    <div class="text-[11px] text-muted-foreground">Browser SPA / Mobile app</div>
                  </div>
                </label>
              </div>
            </div>

            <div *ngIf="createClientForm.get('clientType')?.value === 'PUBLIC'">
              <label class="block text-xs font-medium text-foreground mb-1" for="origins">Allowed Origins</label>
              <textarea
                id="origins"
                rows="3"
                formControlName="allowedOrigins"
                placeholder="https://app.example.com&#10;http://localhost:3000"
                class="w-full px-3 py-2 border rounded-md text-xs font-mono bg-background focus:outline-none focus:ring-2 focus:ring-primary"
              ></textarea>
              <p class="text-[11px] text-muted-foreground mt-1">One per line or comma-separated. Must use HTTPS or http://localhost.</p>
            </div>

            <div class="flex justify-end space-x-2 pt-2">
              <button
                type="button"
                (click)="closeCreateClientModal()"
                class="px-4 py-2 border rounded-md text-sm font-medium hover:bg-muted transition-colors"
              >
                Cancel
              </button>
              <button
                type="submit"
                [disabled]="createClientForm.invalid || creatingClient()"
                class="px-4 py-2 bg-primary text-primary-foreground text-sm font-medium rounded-md hover:bg-primary/90 disabled:opacity-50 transition-colors"
              >
                <span *ngIf="creatingClient()">Creating...</span>
                <span *ngIf="!creatingClient()">Create Client</span>
              </button>
            </div>
          </form>
        </div>
      </div>

      <!-- Secret Display Modal (One-Time View) -->
      <div
        *ngIf="showSecretModal() && revealedSecret()"
        class="fixed inset-0 z-50 flex items-center justify-center bg-background/80 backdrop-blur-sm p-4"
      >
        <div class="w-full max-w-md bg-card border rounded-lg shadow-lg p-6 space-y-4">
          <h2 class="text-lg font-bold text-foreground">Save Client Secret</h2>
          <div class="p-3 rounded-md bg-amber-500/10 border border-amber-500/20 text-xs text-amber-700 dark:text-amber-300">
            <strong>Important:</strong> This secret will only be shown once. Please copy and store it securely. If lost, you will need to rotate the secret.
          </div>

          <div class="space-y-3">
            <div>
              <span class="block text-[11px] font-medium text-muted-foreground">Client ID</span>
              <span class="font-mono text-xs text-foreground select-all">{{ revealedSecret()?.clientId }}</span>
            </div>

            <div>
              <span class="block text-[11px] font-medium text-muted-foreground mb-1">Client Secret</span>
              <div class="flex items-center space-x-2">
                <input
                  type="text"
                  [value]="revealedSecret()?.secret"
                  readonly
                  class="w-full px-3 py-2 border rounded-md font-mono text-xs bg-muted text-foreground select-all"
                />
                <button
                  type="button"
                  (click)="copySecret()"
                  class="px-3 py-2 bg-secondary text-secondary-foreground text-xs font-semibold rounded-md border hover:bg-secondary/80 transition-colors shrink-0"
                >
                  {{ secretCopied() ? 'Copied!' : 'Copy' }}
                </button>
              </div>
            </div>
          </div>

          <div class="flex justify-end pt-2">
            <button
              type="button"
              (click)="closeSecretModal()"
              class="px-4 py-2 bg-primary text-primary-foreground text-sm font-medium rounded-md hover:bg-primary/90 transition-colors"
            >
              I have saved this secret
            </button>
          </div>
        </div>
      </div>

      <!-- Rotate Secret Confirmation Modal -->
      <div
        *ngIf="showRotateSecretModal()"
        class="fixed inset-0 z-50 flex items-center justify-center bg-background/80 backdrop-blur-sm p-4"
      >
        <div class="w-full max-w-md bg-card border rounded-lg shadow-lg p-6 space-y-4">
          <h2 class="text-lg font-bold text-foreground">Rotate Client Secret?</h2>
          <p class="text-xs text-muted-foreground">
            Are you sure you want to rotate the secret for <strong>{{ targetClient()?.name }}</strong>? The existing secret will be immediately revoked and any application using it will fail to authenticate until updated with the new secret.
          </p>
          <div class="flex justify-end space-x-2 pt-2">
            <button
              type="button"
              (click)="showRotateSecretModal.set(false)"
              class="px-4 py-2 border rounded-md text-sm font-medium hover:bg-muted transition-colors"
            >
              Cancel
            </button>
            <button
              type="button"
              (click)="onConfirmRotateSecret()"
              [disabled]="rotatingSecret()"
              class="px-4 py-2 bg-primary text-primary-foreground text-sm font-medium rounded-md hover:bg-primary/90 transition-colors"
            >
              <span *ngIf="rotatingSecret()">Rotating...</span>
              <span *ngIf="!rotatingSecret()">Rotate Secret</span>
            </button>
          </div>
        </div>
      </div>

      <!-- Disable Client Confirmation Modal -->
      <div
        *ngIf="showDisableClientModal()"
        class="fixed inset-0 z-50 flex items-center justify-center bg-background/80 backdrop-blur-sm p-4"
      >
        <div class="w-full max-w-md bg-card border rounded-lg shadow-lg p-6 space-y-4">
          <h2 class="text-lg font-bold text-foreground">Disable Client?</h2>
          <p class="text-xs text-muted-foreground">
            Are you sure you want to disable <strong>{{ targetClient()?.name }}</strong>? All active refresh tokens issued for this client will be immediately revoked.
          </p>
          <div class="flex justify-end space-x-2 pt-2">
            <button
              type="button"
              (click)="showDisableClientModal.set(false)"
              class="px-4 py-2 border rounded-md text-sm font-medium hover:bg-muted transition-colors"
            >
              Cancel
            </button>
            <button
              type="button"
              (click)="onConfirmDisableClient()"
              class="px-4 py-2 bg-destructive text-destructive-foreground text-sm font-medium rounded-md hover:bg-destructive/90 transition-colors"
            >
              Disable Client
            </button>
          </div>
        </div>
      </div>

      <!-- Delete Client Confirmation Modal -->
      <div
        *ngIf="showDeleteClientModal()"
        class="fixed inset-0 z-50 flex items-center justify-center bg-background/80 backdrop-blur-sm p-4"
      >
        <div class="w-full max-w-md bg-card border rounded-lg shadow-lg p-6 space-y-4">
          <h2 class="text-lg font-bold text-foreground">Delete Client?</h2>
          <p class="text-xs text-muted-foreground">
            Are you sure you want to delete <strong>{{ targetClient()?.name }}</strong>? All active user sessions and refresh tokens for this client will be permanently removed. Registered API permissions will remain intact.
          </p>
          <div class="flex justify-end space-x-2 pt-2">
            <button
              type="button"
              (click)="showDeleteClientModal.set(false)"
              class="px-4 py-2 border rounded-md text-sm font-medium hover:bg-muted transition-colors"
            >
              Cancel
            </button>
            <button
              type="button"
              (click)="onConfirmDeleteClient()"
              class="px-4 py-2 bg-destructive text-destructive-foreground text-sm font-medium rounded-md hover:bg-destructive/90 transition-colors"
            >
              Delete Client
            </button>
          </div>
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
  private clientManagementService = inject(ClientManagementService);

  appId = '';
  app = signal<AppResponse | null>(null);
  keys = signal<SigningKeyResponse[]>([]);
  managers = signal<ManagerResponse[]>([]);
  clients = signal<ClientResponse[]>([]);
  activeTab = signal<'settings' | 'clients' | 'managers' | 'keys'>('settings');

  savingSettings = signal(false);
  rotatingKey = signal(false);
  inviting = signal(false);
  creatingClient = signal(false);
  rotatingSecret = signal(false);
  secretCopied = signal(false);

  settingsMessage = signal<string | null>(null);
  settingsError = signal<string | null>(null);
  keyMessage = signal<string | null>(null);
  keyError = signal<string | null>(null);
  managerMessage = signal<string | null>(null);
  managerError = signal<string | null>(null);
  inviteError = signal<string | null>(null);

  clientMessage = signal<string | null>(null);
  clientError = signal<string | null>(null);
  createClientError = signal<string | null>(null);

  showDisableConfirm = signal(false);
  showRotateConfirm = signal(false);
  showInviteModal = signal(false);
  showRemoveModal = signal(false);
  showTransferModal = signal(false);

  showCreateClientModal = signal(false);
  showSecretModal = signal(false);
  showRotateSecretModal = signal(false);
  showDisableClientModal = signal(false);
  showDeleteClientModal = signal(false);

  targetManager = signal<ManagerResponse | null>(null);
  targetClient = signal<ClientResponse | null>(null);
  revealedSecret = signal<{ name: string; clientId: string; secret: string } | null>(null);

  settingsForm = this.fb.group({
    name: ['', [Validators.required, Validators.minLength(2), Validators.maxLength(100)]],
    description: ['']
  });

  inviteForm = this.fb.group({
    firstName: ['', [Validators.required, Validators.maxLength(100)]],
    lastName: ['', [Validators.required, Validators.maxLength(100)]],
    email: ['', [Validators.required, Validators.email]]
  });

  createClientForm = this.fb.group({
    name: ['', [Validators.required, Validators.maxLength(150)]],
    clientType: ['CONFIDENTIAL', [Validators.required]],
    allowedOrigins: ['']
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
    this.loadClients();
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

  loadClients(): void {
    this.clientManagementService.listClients(this.appId).subscribe({
      next: (clients) => {
        this.clients.set(clients || []);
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

  // --- Clients Management ---

  openCreateClientModal(): void {
    this.createClientForm.reset({
      name: '',
      clientType: 'CONFIDENTIAL',
      allowedOrigins: ''
    });
    this.createClientError.set(null);
    this.showCreateClientModal.set(true);
  }

  closeCreateClientModal(): void {
    this.showCreateClientModal.set(false);
  }

  onCreateClientSubmit(): void {
    if (this.createClientForm.invalid) {
      return;
    }

    this.creatingClient.set(true);
    this.createClientError.set(null);

    const val = this.createClientForm.value;
    const clientType = val.clientType as CreateClientRequestClientTypeEnum;

    let origins: string[] | undefined = undefined;
    if (clientType === 'PUBLIC' && val.allowedOrigins) {
      origins = val.allowedOrigins
        .split(/[\n,]+/)
        .map(s => s.trim())
        .filter(s => s.length > 0);
    }

    this.clientManagementService.createClient(this.appId, {
      name: val.name!,
      clientType,
      allowedOrigins: origins
    }).subscribe({
      next: (res) => {
        this.creatingClient.set(false);
        this.closeCreateClientModal();
        this.clientMessage.set(`Client "${res.name}" created successfully.`);
        this.loadClients();

        if (res.clientSecret) {
          this.revealedSecret.set({
            name: res.name || '',
            clientId: res.clientId || '',
            secret: res.clientSecret
          });
          this.showSecretModal.set(true);
        }
      },
      error: (err) => {
        this.creatingClient.set(false);
        this.createClientError.set(err?.error?.detail || err?.message || 'Failed to create client.');
      }
    });
  }

  copySecret(): void {
    const sec = this.revealedSecret()?.secret;
    if (sec && navigator?.clipboard) {
      navigator.clipboard.writeText(sec).then(() => {
        this.secretCopied.set(true);
        setTimeout(() => this.secretCopied.set(false), 2000);
      });
    }
  }

  closeSecretModal(): void {
    this.showSecretModal.set(false);
    this.revealedSecret.set(null);
  }

  openRotateSecretModal(client: ClientResponse): void {
    this.targetClient.set(client);
    this.showRotateSecretModal.set(true);
  }

  onConfirmRotateSecret(): void {
    const target = this.targetClient();
    if (!target || !target.clientId) {
      return;
    }

    this.rotatingSecret.set(true);
    this.clientManagementService.rotateSecret(this.appId, target.clientId).subscribe({
      next: (res) => {
        this.rotatingSecret.set(false);
        this.showRotateSecretModal.set(false);
        this.clientMessage.set(`Secret for "${target.name}" rotated successfully.`);
        this.revealedSecret.set({
          name: res.name || target.name || '',
          clientId: res.clientId || target.clientId || '',
          secret: res.clientSecret || ''
        });
        this.showSecretModal.set(true);
      },
      error: (err) => {
        this.rotatingSecret.set(false);
        this.showRotateSecretModal.set(false);
        this.clientError.set(err?.error?.detail || err?.message || 'Failed to rotate secret.');
      }
    });
  }

  openDisableClientModal(client: ClientResponse): void {
    this.targetClient.set(client);
    this.showDisableClientModal.set(true);
  }

  onConfirmDisableClient(): void {
    const target = this.targetClient();
    if (!target || !target.clientId) {
      return;
    }

    this.showDisableClientModal.set(false);
    this.clientManagementService.disableClient(this.appId, target.clientId).subscribe({
      next: () => {
        this.clientMessage.set(`Client "${target.name}" disabled.`);
        this.loadClients();
      },
      error: (err) => {
        this.clientError.set(err?.error?.detail || err?.message || 'Failed to disable client.');
      }
    });
  }

  onEnableClient(client: ClientResponse): void {
    if (!client.clientId) {
      return;
    }

    this.clientManagementService.enableClient(this.appId, client.clientId).subscribe({
      next: () => {
        this.clientMessage.set(`Client "${client.name}" enabled.`);
        this.loadClients();
      },
      error: (err) => {
        this.clientError.set(err?.error?.detail || err?.message || 'Failed to enable client.');
      }
    });
  }

  openDeleteClientModal(client: ClientResponse): void {
    this.targetClient.set(client);
    this.showDeleteClientModal.set(true);
  }

  onConfirmDeleteClient(): void {
    const target = this.targetClient();
    if (!target || !target.clientId) {
      return;
    }

    this.showDeleteClientModal.set(false);
    this.clientManagementService.deleteClient(this.appId, target.clientId).subscribe({
      next: () => {
        this.clientMessage.set(`Client "${target.name}" deleted.`);
        this.loadClients();
      },
      error: (err) => {
        this.clientError.set(err?.error?.detail || err?.message || 'Failed to delete client.');
      }
    });
  }
}
