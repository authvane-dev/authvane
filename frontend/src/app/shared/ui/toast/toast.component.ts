import { Component, inject } from '@angular/core';
import { CommonModule } from '@angular/common';
import { ToastService } from './toast.service';

@Component({
  selector: 'app-toaster',
  standalone: true,
  imports: [CommonModule],
  template: `
    <div class="fixed bottom-0 right-0 z-[100] flex max-h-screen w-full flex-col-reverse p-4 sm:bottom-0 sm:right-0 sm:top-auto sm:flex-col md:max-w-[420px] gap-2">
      @for (toast of toastService.toasts(); track toast.id) {
        <div
          class="pointer-events-auto relative flex w-full items-center justify-between space-x-4 overflow-hidden rounded-md border p-4 pr-8 shadow-lg transition-all"
          [class.bg-background]="!toast.variant || toast.variant === 'default'"
          [class.text-foreground]="!toast.variant || toast.variant === 'default'"
          [class.border-border]="!toast.variant || toast.variant === 'default'"
          [class.bg-destructive]="toast.variant === 'destructive'"
          [class.text-destructive-foreground]="toast.variant === 'destructive'"
          [class.border-destructive]="toast.variant === 'destructive'"
          [class.bg-emerald-600]="toast.variant === 'success'"
          [class.text-white]="toast.variant === 'success'"
        >
          <div class="grid gap-1">
            @if (toast.title) {
              <div class="text-sm font-semibold">{{ toast.title }}</div>
            }
            <div class="text-sm opacity-90">{{ toast.description }}</div>
          </div>
          <button
            (click)="toastService.dismiss(toast.id)"
            class="absolute right-2 top-2 rounded-md p-1 text-foreground/50 opacity-70 transition-opacity hover:opacity-100"
          >
            ✕
          </button>
        </div>
      }
    </div>
  `
})
export class ToasterComponent {
  protected readonly toastService = inject(ToastService);
}
