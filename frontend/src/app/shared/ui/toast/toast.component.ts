import { Component, inject } from '@angular/core';
import { CommonModule } from '@angular/common';
import {
  LucideCircleCheck as CircleCheck,
  LucideCircleX as CircleX,
  LucideDynamicIcon,
  LucideInfo as Info,
  LucideX as X,
} from '@lucide/angular';
import { ToastService } from './toast.service';

@Component({
  selector: 'app-toaster',
  standalone: true,
  imports: [CommonModule, LucideDynamicIcon],
  templateUrl: './toast.component.html',
  styleUrl: './toast.component.css',
})
export class ToasterComponent {
  protected readonly toastService = inject(ToastService);
  protected readonly icons = { CircleCheck, CircleX, Info, X };
}
