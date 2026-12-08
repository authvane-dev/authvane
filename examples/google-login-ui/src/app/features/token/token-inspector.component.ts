import { Component, computed, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { AuthService } from '../../core/auth/auth.service';
import {
  AlertComponent,
  BadgeDirective,
  ButtonDirective,
  CardComponent,
  CardContentComponent,
  CardDescriptionComponent,
  CardHeaderComponent,
  CardTitleComponent,
  CopyButtonComponent,
  SpinnerComponent,
  TableBodyComponent,
  TableCellComponent,
  TableComponent,
  TableHeadComponent,
  TableHeaderComponent,
  TableRowComponent,
} from '../../shared/ui';

interface ClaimRow {
  key: string;
  description: string;
  value: unknown;
  kind: 'text' | 'array' | 'timestamp';
  formattedTimestamp?: string;
}

const CLAIM_DESCRIPTIONS: Record<string, string> = {
  sub: 'Unique user identifier (UUID)',
  iss: 'Token issuer URL',
  aud: 'Intended client audience',
  app_id: 'Application UUID',
  tenant_id: 'Tenant UUID',
  client_id: 'Authenticating client identifier',
  roles: 'Assigned role names',
  role_ids: 'Assigned role UUIDs',
  iat: 'Issued-at timestamp',
  exp: 'Expiration timestamp',
  jti: 'Unique JWT token ID',
  email: 'User email address',
};

const HEADER_DESCRIPTIONS: Record<string, string> = {
  alg: 'Asymmetric signing algorithm',
  typ: 'RFC 9068 access token media type',
  kid: 'Signing key ID published in JWKS',
};

@Component({
  selector: 'app-token-inspector',
  standalone: true,
  imports: [
    CommonModule,
    AlertComponent,
    BadgeDirective,
    ButtonDirective,
    CardComponent,
    CardContentComponent,
    CardDescriptionComponent,
    CardHeaderComponent,
    CardTitleComponent,
    CopyButtonComponent,
    SpinnerComponent,
    TableComponent,
    TableHeaderComponent,
    TableBodyComponent,
    TableRowComponent,
    TableHeadComponent,
    TableCellComponent,
  ],
  template: `
    <div class="space-y-6">
      <div class="flex flex-col sm:flex-row sm:items-center sm:justify-between gap-4">
        <div>
          <h1 class="text-2xl font-bold tracking-tight">Decoded Access Token</h1>
          <p class="text-sm text-muted-foreground mt-1">
            Inspect the JWT header and payload claims issued by Authvane after Google sign-in.
          </p>
        </div>

        <div class="flex items-center gap-2">
          <button
            hlmBtn
            variant="outline"
            size="sm"
            [disabled]="refreshing()"
            (click)="onRefresh()"
          >
            @if (refreshing()) {
              <app-spinner [size]="14" class="mr-2" />
              Refreshing…
            } @else {
              Refresh Token
            }
          </button>
        </div>
      </div>

      @if (statusMessage()) {
        <app-alert [tone]="statusTone()" [title]="statusTone() === 'error' ? 'Refresh failed' : 'Session refreshed'">
          {{ statusMessage() }}
        </app-alert>
      }

      @if (jwt(); as token) {
        <app-card>
          <app-card-header>
            <app-card-title>Payload Claims</app-card-title>
            <app-card-description>
              All decoded claims from the JWT payload segment.
            </app-card-description>
          </app-card-header>
          <app-card-content>
            <div class="overflow-x-auto rounded-md border">
              <table hlmTable class="w-full">
                <thead hlmTableHeader>
                  <tr hlmTableRow>
                    <th hlmTableHead class="w-44">Claim</th>
                    <th hlmTableHead class="w-64">Description</th>
                    <th hlmTableHead>Value</th>
                  </tr>
                </thead>
                <tbody hlmTableBody>
                  @for (row of payloadRows(); track row.key) {
                    <tr hlmTableRow>
                      <td hlmTableCell class="font-mono text-xs font-semibold text-foreground">
                        {{ row.key }}
                      </td>
                      <td hlmTableCell class="text-xs text-muted-foreground">
                        {{ row.description }}
                      </td>
                      <td hlmTableCell>
                        @if (row.kind === 'array') {
                          <div class="flex flex-wrap gap-1.5">
                            @for (item of asArray(row.value); track item) {
                              <span hlmBadge variant="outline" class="font-mono text-xs">
                                {{ item }}
                              </span>
                            }
                            @if (asArray(row.value).length === 0) {
                              <span class="text-xs text-muted-foreground font-mono">[]</span>
                            }
                          </div>
                        } @else if (row.kind === 'timestamp') {
                          <div class="font-mono text-xs text-foreground">
                            {{ row.formattedTimestamp }}
                          </div>
                          <div class="font-mono text-[11px] text-muted-foreground">
                            epoch: {{ row.value }}
                          </div>
                        } @else {
                          <span class="font-mono text-xs text-foreground break-all">
                            {{ formatValue(row.value) }}
                          </span>
                        }
                      </td>
                    </tr>
                  }
                </tbody>
              </table>
            </div>
          </app-card-content>
        </app-card>

        <app-card>
          <app-card-header>
            <app-card-title>JWT Header</app-card-title>
            <app-card-description>
              Cryptographic metadata used by resource servers to verify the token signature.
            </app-card-description>
          </app-card-header>
          <app-card-content>
            <div class="overflow-x-auto rounded-md border">
              <table hlmTable class="w-full">
                <thead hlmTableHeader>
                  <tr hlmTableRow>
                    <th hlmTableHead class="w-44">Header</th>
                    <th hlmTableHead class="w-64">Description</th>
                    <th hlmTableHead>Value</th>
                  </tr>
                </thead>
                <tbody hlmTableBody>
                  @for (row of headerRows(); track row.key) {
                    <tr hlmTableRow>
                      <td hlmTableCell class="font-mono text-xs font-semibold text-foreground">
                        {{ row.key }}
                      </td>
                      <td hlmTableCell class="text-xs text-muted-foreground">
                        {{ row.description }}
                      </td>
                      <td hlmTableCell class="font-mono text-xs text-foreground break-all">
                        {{ formatValue(row.value) }}
                      </td>
                    </tr>
                  }
                </tbody>
              </table>
            </div>
          </app-card-content>
        </app-card>

        <app-card>
          <app-card-header class="flex flex-row items-center justify-between gap-2">
            <div>
              <app-card-title>Raw Access Token</app-card-title>
              <app-card-description>Compact serialized JWT</app-card-description>
            </div>
            <app-copy-button [value]="token.raw" label="Copy access token" />
          </app-card-header>
          <app-card-content>
            <pre class="rounded-md border bg-muted/40 p-3 font-mono text-xs break-all whitespace-pre-wrap text-foreground">{{ token.raw }}</pre>
          </app-card-content>
        </app-card>
      }
    </div>
  `,
})
export class TokenInspectorComponent {
  private readonly authService = inject(AuthService);

  readonly jwt = this.authService.decodedJwt;
  readonly refreshing = signal(false);
  readonly statusMessage = signal<string | null>(null);
  readonly statusTone = signal<'success' | 'error'>('success');

  readonly headerRows = computed<ClaimRow[]>(() => {
    const header = this.jwt()?.header ?? {};
    return Object.entries(header).map(([key, value]) => ({
      key,
      description: HEADER_DESCRIPTIONS[key] ?? 'JWT header parameter',
      value,
      kind: 'text',
    }));
  });

  readonly payloadRows = computed<ClaimRow[]>(() => {
    const payload = this.jwt()?.payload ?? {};
    return Object.entries(payload).map(([key, value]) => {
      if (Array.isArray(value)) {
        return {
          key,
          description: CLAIM_DESCRIPTIONS[key] ?? 'Custom claim',
          value,
          kind: 'array',
        };
      }
      if ((key === 'iat' || key === 'exp' || key === 'nbf') && typeof value === 'number') {
        return {
          key,
          description: CLAIM_DESCRIPTIONS[key] ?? 'Timestamp claim',
          value,
          kind: 'timestamp',
          formattedTimestamp: new Date(value * 1000).toISOString(),
        };
      }
      return {
        key,
        description: CLAIM_DESCRIPTIONS[key] ?? 'Custom claim',
        value,
        kind: 'text',
      };
    });
  });

  asArray(value: unknown): string[] {
    return Array.isArray(value) ? value.map((v) => String(v)) : [];
  }

  formatValue(value: unknown): string {
    if (value === null || value === undefined) return 'null';
    if (typeof value === 'object') return JSON.stringify(value);
    return String(value);
  }

  onRefresh(): void {
    this.refreshing.set(true);
    this.statusMessage.set(null);
    this.authService.refreshToken().subscribe({
      next: () => {
        this.refreshing.set(false);
        this.statusTone.set('success');
        this.statusMessage.set('Rotated refresh token and issued a new access token.');
      },
      error: () => {
        this.refreshing.set(false);
        this.statusTone.set('error');
        this.statusMessage.set('Could not refresh token. Please sign in again.');
      },
    });
  }
}
