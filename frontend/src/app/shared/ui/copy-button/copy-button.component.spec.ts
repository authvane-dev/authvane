import { ComponentFixture, TestBed } from '@angular/core/testing';
import { Clipboard } from '@angular/cdk/clipboard';
import { vi, describe, it, expect, beforeEach } from 'vitest';
import { CopyButtonComponent } from './copy-button.component';
import { ToastService } from '../toast/toast.service';

describe('CopyButtonComponent', () => {
  let fixture: ComponentFixture<CopyButtonComponent>;
  let clipboardSpy: { copy: ReturnType<typeof vi.fn> };
  let toastSpy: { show: ReturnType<typeof vi.fn> };

  beforeEach(async () => {
    clipboardSpy = { copy: vi.fn().mockReturnValue(true) };
    toastSpy = { show: vi.fn() };

    await TestBed.configureTestingModule({
      imports: [CopyButtonComponent],
      providers: [
        { provide: Clipboard, useValue: clipboardSpy },
        { provide: ToastService, useValue: toastSpy },
      ],
    }).compileComponents();

    fixture = TestBed.createComponent(CopyButtonComponent);
    fixture.componentRef.setInput('value', 'secret-123');
    fixture.componentRef.setInput('label', 'Copy client secret');
    fixture.detectChanges();
  });

  it('should have aria-label set to the given label', () => {
    const button = fixture.nativeElement.querySelector('button');
    expect(button?.getAttribute('aria-label')).toBe('Copy client secret');
  });

  it('should call clipboard.copy with value and show Copied toast when clicked', () => {
    const button = fixture.nativeElement.querySelector('button');
    button?.click();
    fixture.detectChanges();

    expect(clipboardSpy.copy).toHaveBeenCalledWith('secret-123');
    expect(toastSpy.show).toHaveBeenCalledWith({ description: 'Copied', variant: 'success' });
  });
});
