import { Component, OnInit, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { Router, RouterLink } from '@angular/router';
import { PlatformAuthService } from '../../../../services/platform';
import { problemMessage } from '../../../../core/errors/problem-message';

@Component({
  selector: 'app-platform-verify-email',
  standalone: true,
  imports: [CommonModule, RouterLink],
  templateUrl: './platform-verify-email.component.html',
  styleUrl: './platform-verify-email.component.css',
})
export class PlatformVerifyEmailComponent implements OnInit {
  private authService = inject(PlatformAuthService);
  private router = inject(Router);

  verifying = signal(true);
  success = signal(false);
  errorMessage = signal<string | null>(null);

  ngOnInit(): void {
    const token = this.extractTokenFromFragment();

    if (!token) {
      this.verifying.set(false);
      this.errorMessage.set('No verification token provided in the URL fragment.');
      return;
    }

    // Clear fragment immediately from browser history so token is not exposed in logs or back navigation
    if (typeof window !== 'undefined' && window.history) {
      window.history.replaceState(null, '', window.location.pathname + window.location.search);
    }

    this.authService.verifyEmail(token).subscribe({
      next: () => {
        this.verifying.set(false);
        this.success.set(true);
      },
      error: (err) => {
        this.verifying.set(false);
        this.errorMessage.set(problemMessage(err, 'Verification link is invalid or has expired.'));
      },
    });
  }

  private extractTokenFromFragment(): string | null {
    if (typeof window === 'undefined') {
      return null;
    }

    const hash = window.location.hash; // e.g. "#token=abc123xyz"
    if (!hash) {
      return null;
    }

    const match = hash.match(/[#&]token=([^&]+)/);
    return match ? decodeURIComponent(match[1]) : null;
  }
}
