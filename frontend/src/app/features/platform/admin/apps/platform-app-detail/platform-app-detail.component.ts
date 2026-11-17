import { Component, OnInit, computed, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormBuilder, ReactiveFormsModule, Validators, FormsModule } from '@angular/forms';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { AppManagementService } from '../../../../../core/api/api/app-management.service';
import { SigningKeysManagementService } from '../../../../../core/api/api/signing-keys-management.service';
import { AppManagerManagementService } from '../../../../../core/api/api/app-manager-management.service';
import { ClientManagementService } from '../../../../../core/api/api/client-management.service';
import { PermissionCatalogManagementService } from '../../../../../core/api/api/permission-catalog-management.service';
import { AppResponse } from '../../../../../core/api/model/app-response';
import { SigningKeyResponse } from '../../../../../core/api/model/signing-key-response';
import { ManagerResponse } from '../../../../../core/api/model/manager-response';
import { ClientResponse } from '../../../../../core/api/model/client-response';
import { PermissionResponse } from '../../../../../core/api/model/permission-response';
import { CreateClientRequestClientTypeEnum } from '../../../../../core/api/model/create-client-request';
import { PlatformRoleTemplatesComponent } from '../platform-role-templates/platform-role-templates.component';
import { PlatformTenantsComponent } from '../tenants/platform-tenants/platform-tenants.component';
import { PlatformAuditEventsListComponent } from '../platform-audit-events-list/platform-audit-events-list.component';

export interface GroupedPermissionList {
  groupName: string;
  items: PermissionResponse[];
}

@Component({
  selector: 'app-platform-app-detail',
  standalone: true,
  imports: [
    CommonModule,
    ReactiveFormsModule,
    FormsModule,
    RouterLink,
    PlatformRoleTemplatesComponent,
    PlatformTenantsComponent,
    PlatformAuditEventsListComponent,
  ],
  templateUrl: './platform-app-detail.component.html',
  styleUrl: './platform-app-detail.component.css',
})
export class PlatformAppDetailComponent implements OnInit {
  private route = inject(ActivatedRoute);
  private router = inject(Router);
  private fb = inject(FormBuilder);
  private appManagementService = inject(AppManagementService);
  private signingKeysManagementService = inject(SigningKeysManagementService);
  private appManagerManagementService = inject(AppManagerManagementService);
  private clientManagementService = inject(ClientManagementService);
  private permissionService = inject(PermissionCatalogManagementService);

  appId = '';
  app = signal<AppResponse | null>(null);
  keys = signal<SigningKeyResponse[]>([]);
  managers = signal<ManagerResponse[]>([]);
  clients = signal<ClientResponse[]>([]);
  permissions = signal<PermissionResponse[]>([]);
  activeTab = signal<
    | 'settings'
    | 'clients'
    | 'permissions'
    | 'role-templates'
    | 'tenants'
    | 'managers'
    | 'keys'
    | 'audit'
  >('settings');

  // Filters for permissions
  permissionSearch = '';
  permissionSourceFilter = 'ALL';
  hideDeprecatedPermissions = false;

  filteredGroups = computed<GroupedPermissionList[]>(() => {
    let list = this.permissions();

    if (this.hideDeprecatedPermissions) {
      list = list.filter((p) => p.status !== 'DEPRECATED');
    }

    if (this.permissionSourceFilter !== 'ALL') {
      list = list.filter((p) => p.source === this.permissionSourceFilter);
    }

    if (this.permissionSearch.trim()) {
      const q = this.permissionSearch.trim().toLowerCase();
      list = list.filter(
        (p) =>
          (p.name && p.name.toLowerCase().includes(q)) ||
          (p.groupName && p.groupName.toLowerCase().includes(q)) ||
          (p.description && p.description.toLowerCase().includes(q)),
      );
    }

    const map = new Map<string, PermissionResponse[]>();
    for (const p of list) {
      const g = p.groupName || 'Default';
      if (!map.has(g)) {
        map.set(g, []);
      }
      map.get(g)!.push(p);
    }

    return Array.from(map.entries())
      .map(([groupName, items]) => ({ groupName, items }))
      .sort((a, b) => a.groupName.localeCompare(b.groupName));
  });

  savingSettings = signal(false);
  rotatingKey = signal(false);
  inviting = signal(false);
  creatingClient = signal(false);
  rotatingSecret = signal(false);
  secretCopied = signal(false);
  creatingPermission = signal(false);
  editingPermission = signal(false);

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

  permissionMessage = signal<string | null>(null);
  permissionError = signal<string | null>(null);
  createPermissionError = signal<string | null>(null);
  editPermissionError = signal<string | null>(null);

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

  showCreatePermissionModal = signal(false);
  showEditPermissionModal = signal(false);
  showDeletePermissionModal = signal(false);

  targetManager = signal<ManagerResponse | null>(null);
  targetClient = signal<ClientResponse | null>(null);
  targetPermission = signal<PermissionResponse | null>(null);
  revealedSecret = signal<{ name: string; clientId: string; secret: string } | null>(null);

  settingsForm = this.fb.group({
    name: ['', [Validators.required, Validators.minLength(2), Validators.maxLength(100)]],
    description: [''],
    emailLinkBaseUrl: [
      '',
      [
        (control: any) => {
          const val = control.value;
          if (!val || typeof val !== 'string' || val.trim() === '') {
            return null;
          }
          const trimmed = val.trim();
          if (trimmed.length > 500) {
            return { maxLength: true };
          }
          if (trimmed.includes('?') || trimmed.includes('#')) {
            return { invalidQueryOrFragment: true };
          }
          if (
            !trimmed.startsWith('https://') &&
            !trimmed.startsWith('http://localhost') &&
            !trimmed.startsWith('http://127.0.0.1')
          ) {
            return { invalidScheme: true };
          }
          return null;
        },
      ],
    ],
  });

  inviteForm = this.fb.group({
    firstName: ['', [Validators.required, Validators.maxLength(100)]],
    lastName: ['', [Validators.required, Validators.maxLength(100)]],
    email: ['', [Validators.required, Validators.email]],
  });

  createClientForm = this.fb.group({
    name: ['', [Validators.required, Validators.maxLength(150)]],
    clientType: ['CONFIDENTIAL', [Validators.required]],
    allowedOrigins: [''],
  });

  createPermissionForm = this.fb.group({
    name: [
      '',
      [Validators.required, Validators.pattern(/^[a-z0-9:._-]+$/), Validators.maxLength(150)],
    ],
    groupName: ['', [Validators.required, Validators.maxLength(100)]],
    description: ['', [Validators.maxLength(255)]],
  });

  editPermissionForm = this.fb.group({
    groupName: ['', [Validators.required, Validators.maxLength(100)]],
    description: ['', [Validators.maxLength(255)]],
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
    this.loadPermissions();
  }

  loadApp(): void {
    this.appManagementService.getApp(this.appId).subscribe({
      next: (app) => {
        this.app.set(app);
        this.settingsForm.patchValue({
          name: app.name,
          description: app.description || '',
          emailLinkBaseUrl: app.emailLinkBaseUrl || '',
        });
      },
      error: () => {
        this.router.navigate(['/admin/apps']);
      },
    });
  }

  loadKeys(): void {
    this.signingKeysManagementService.listKeys(this.appId).subscribe({
      next: (keys) => {
        this.keys.set(keys || []);
      },
      error: () => {},
    });
  }

  loadManagers(): void {
    this.appManagerManagementService.listManagers(this.appId).subscribe({
      next: (mgrs) => {
        this.managers.set(mgrs || []);
      },
      error: () => {},
    });
  }

  loadClients(): void {
    this.clientManagementService.listClients(this.appId).subscribe({
      next: (clients) => {
        this.clients.set(clients || []);
      },
      error: () => {},
    });
  }

  loadPermissions(): void {
    this.permissionService.listPermissions(this.appId).subscribe({
      next: (perms) => {
        this.permissions.set(perms || []);
      },
      error: () => {},
    });
  }

  onSaveSettings(): void {
    if (this.settingsForm.invalid) {
      return;
    }

    this.savingSettings.set(true);
    this.settingsMessage.set(null);
    this.settingsError.set(null);

    const { name, description, emailLinkBaseUrl } = this.settingsForm.value;

    this.appManagementService
      .updateApp(this.appId, {
        name: name!,
        description: description || undefined,
        emailLinkBaseUrl:
          emailLinkBaseUrl !== undefined ? emailLinkBaseUrl?.trim() || '' : undefined,
      })
      .subscribe({
        next: (updated) => {
          this.savingSettings.set(false);
          this.app.set(updated);
          this.settingsMessage.set('Application settings updated successfully.');
        },
        error: (err) => {
          this.savingSettings.set(false);
          this.settingsError.set(
            err?.error?.detail || err?.message || 'Failed to update settings.',
          );
        },
      });
  }

  onDisableApp(): void {
    this.showDisableConfirm.set(false);
    this.appManagementService.disableApp(this.appId).subscribe({
      next: () => {
        this.loadApp();
      },
      error: (err) => {
        this.settingsError.set(
          err?.error?.detail || err?.message || 'Failed to disable application.',
        );
      },
    });
  }

  onEnableApp(): void {
    this.appManagementService.enableApp(this.appId).subscribe({
      next: () => {
        this.loadApp();
      },
      error: (err) => {
        this.settingsError.set(
          err?.error?.detail || err?.message || 'Failed to enable application.',
        );
      },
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
      },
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
      lastName: val.lastName!,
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
      },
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
      },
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
        this.managerError.set(
          err?.error?.detail || err?.message || 'Failed to transfer ownership.',
        );
      },
    });
  }

  // --- Clients Management ---

  openCreateClientModal(): void {
    this.createClientForm.reset({
      name: '',
      clientType: 'CONFIDENTIAL',
      allowedOrigins: '',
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
        .map((s) => s.trim())
        .filter((s) => s.length > 0);
    }

    this.clientManagementService
      .createClient(this.appId, {
        name: val.name!,
        clientType,
        allowedOrigins: origins,
      })
      .subscribe({
        next: (res) => {
          this.creatingClient.set(false);
          this.closeCreateClientModal();
          this.clientMessage.set(`Client "${res.name}" created successfully.`);
          this.loadClients();

          if (res.clientSecret) {
            this.revealedSecret.set({
              name: res.name || '',
              clientId: res.clientId || '',
              secret: res.clientSecret,
            });
            this.showSecretModal.set(true);
          }
        },
        error: (err) => {
          this.creatingClient.set(false);
          this.createClientError.set(
            err?.error?.detail || err?.message || 'Failed to create client.',
          );
        },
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
          secret: res.clientSecret || '',
        });
        this.showSecretModal.set(true);
      },
      error: (err) => {
        this.rotatingSecret.set(false);
        this.showRotateSecretModal.set(false);
        this.clientError.set(err?.error?.detail || err?.message || 'Failed to rotate secret.');
      },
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
      },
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
      },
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
      },
    });
  }

  // --- Permissions Management ---

  openCreatePermissionModal(): void {
    this.createPermissionForm.reset();
    this.createPermissionError.set(null);
    this.showCreatePermissionModal.set(true);
  }

  closeCreatePermissionModal(): void {
    this.showCreatePermissionModal.set(false);
  }

  onCreatePermissionSubmit(): void {
    if (this.createPermissionForm.invalid) {
      return;
    }

    this.creatingPermission.set(true);
    this.createPermissionError.set(null);

    const val = this.createPermissionForm.value;

    this.permissionService
      .createPermission(this.appId, {
        name: val.name!,
        groupName: val.groupName!,
        description: val.description || undefined,
      })
      .subscribe({
        next: (res) => {
          this.creatingPermission.set(false);
          this.closeCreatePermissionModal();
          this.permissionMessage.set(`Permission "${res.name}" created successfully.`);
          this.loadPermissions();
        },
        error: (err) => {
          this.creatingPermission.set(false);
          this.createPermissionError.set(
            err?.error?.detail || err?.message || 'Failed to create permission.',
          );
        },
      });
  }

  openEditPermissionModal(permission: PermissionResponse): void {
    this.targetPermission.set(permission);
    this.editPermissionError.set(null);
    this.editPermissionForm.patchValue({
      groupName: permission.groupName || '',
      description: permission.description || '',
    });
    this.showEditPermissionModal.set(true);
  }

  closeEditPermissionModal(): void {
    this.showEditPermissionModal.set(false);
  }

  onEditPermissionSubmit(): void {
    const target = this.targetPermission();
    if (!target || !target.id || this.editPermissionForm.invalid) {
      return;
    }

    this.editingPermission.set(true);
    this.editPermissionError.set(null);

    const val = this.editPermissionForm.value;

    this.permissionService
      .updatePermission(this.appId, target.id, {
        groupName: val.groupName || undefined,
        description: val.description || undefined,
      })
      .subscribe({
        next: () => {
          this.editingPermission.set(false);
          this.closeEditPermissionModal();
          this.permissionMessage.set(`Permission "${target.name}" updated successfully.`);
          this.loadPermissions();
        },
        error: (err) => {
          this.editingPermission.set(false);
          this.editPermissionError.set(
            err?.error?.detail || err?.message || 'Failed to update permission.',
          );
        },
      });
  }

  openDeletePermissionModal(permission: PermissionResponse): void {
    this.targetPermission.set(permission);
    this.showDeletePermissionModal.set(true);
  }

  onConfirmDeletePermission(): void {
    const target = this.targetPermission();
    if (!target || !target.id) {
      return;
    }

    this.showDeletePermissionModal.set(false);
    this.permissionService.deletePermission(this.appId, target.id).subscribe({
      next: () => {
        this.permissionMessage.set(`Permission "${target.name}" deleted successfully.`);
        this.loadPermissions();
      },
      error: (err) => {
        this.permissionError.set(
          err?.error?.detail || err?.message || 'Failed to delete permission.',
        );
      },
    });
  }
}
