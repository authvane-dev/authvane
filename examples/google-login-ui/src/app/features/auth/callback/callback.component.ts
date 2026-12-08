import { Component, OnInit, inject } from '@angular/core';
import { CommonModule } from '@angular/common';
import { ActivatedRoute, Router } from '@angular/router';
import { AuthService } from '../../../core/auth/auth.service';
import {
  CardComponent,
  CardContentComponent,
  CardHeaderComponent,
  CardTitleComponent,
  SpinnerComponent,
} from '../../../shared/ui';

@Component({
  selector: 'app-callback',
  standalone: true,
  imports: [
    CommonModule,
    CardComponent,
    CardHeaderComponent,
    CardTitleComponent,
    CardContentComponent,
    SpinnerComponent,
  ],
  template: `
    <div class="min-h-screen flex items-center justify-center bg-background px-4 py-12">
      <div class="w-full max-w-md">
        <app-card>
          <app-card-header>
            <app-card-title>Completing Google sign-in…</app-card-title>
          </app-card-header>
          <app-card-content class="flex items-center gap-3 text-sm text-muted-foreground">
            <app-spinner [size]="18" />
            <span>Exchanging authorization code with Authvane…</span>
          </app-card-content>
        </app-card>
      </div>
    </div>
  `,
})
export class CallbackComponent implements OnInit {
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);
  private readonly authService = inject(AuthService);

  ngOnInit(): void {
    const query = this.route.snapshot.queryParamMap;
    const code = query.get('code');
    const state = query.get('state');
    const error = query.get('error');

    this.authService.completeFederatedLogin({ code, state, error }).subscribe({
      next: () => {
        this.router.navigate(['/token']);
      },
      error: (err) => {
        const message =
          err instanceof Error
            ? err.message
            : 'Google sign-in failed. Please try again.';
        this.router.navigate(['/login'], { queryParams: { error: message } });
      },
    });
  }
}
