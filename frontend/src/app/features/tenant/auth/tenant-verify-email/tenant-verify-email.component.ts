import { Component, OnInit, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { ActivatedRoute } from '@angular/router';
import { TenantAuthService } from '../../../../services/tenant';
import { problemMessage } from '../../../../core/errors/problem-message';

@Component({
  selector: 'app-tenant-verify-email',
  standalone: true,
  imports: [CommonModule],
  templateUrl: './tenant-verify-email.component.html',
  styleUrl: './tenant-verify-email.component.css',
})
export class TenantVerifyEmailComponent implements OnInit {
  private route = inject(ActivatedRoute);
  private tenantAuthService = inject(TenantAuthService);

  appSlug = signal<string>('Application');
  verifying = signal(true);
  success = signal(false);
  errorMessage = signal<string | null>(null);

  ngOnInit(): void {
    const slug =
      this.route.snapshot.paramMap.get('appSlug') ||
      this.route.parent?.snapshot.paramMap.get('appSlug') ||
      '';
    this.appSlug.set(slug);

    const token = this.extractTokenFromFragment();

    if (!token) {
      this.verifying.set(false);
      this.errorMessage.set('No verification token provided in the URL fragment.');
      return;
    }

    if (typeof window !== 'undefined' && window.history) {
      window.history.replaceState(null, '', window.location.pathname + window.location.search);
    }

    this.verifying.set(true);
    this.tenantAuthService.verifyEmail(slug, { token }).subscribe({
      next: () => {
        this.verifying.set(false);
        this.success.set(true);
      },
      error: (err) => {
        this.verifying.set(false);
        this.errorMessage.set(
          problemMessage(err, 'Verification failed. The token may be invalid or expired.'),
        );
      },
    });
  }

  private extractTokenFromFragment(): string | null {
    if (typeof window === 'undefined') {
      return null;
    }

    const hash = window.location.hash;
    if (!hash) {
      return null;
    }

    const match = hash.match(/[#&]token=([^&]+)/);
    return match ? decodeURIComponent(match[1]) : null;
  }
}
