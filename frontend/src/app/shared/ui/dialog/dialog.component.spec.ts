import { ComponentFixture, TestBed } from '@angular/core/testing';
import { describe, it, expect, beforeEach } from 'vitest';
import { DialogComponent } from './dialog.component';

describe('DialogComponent', () => {
  let fixture: ComponentFixture<DialogComponent>;
  let component: DialogComponent;

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [DialogComponent],
    }).compileComponents();

    fixture = TestBed.createComponent(DialogComponent);
    component = fixture.componentInstance;
  });

  it('should have aria-labelledby referring to title id when title is provided', () => {
    component.isOpen = true;
    fixture.componentRef.setInput('title', 'Test Dialog');
    fixture.detectChanges();

    const dialog = fixture.nativeElement.querySelector('div[role="dialog"]');
    expect(dialog?.getAttribute('aria-labelledby')).toBeTruthy();
    const titleEl = fixture.nativeElement.querySelector(
      `#${dialog?.getAttribute('aria-labelledby')}`,
    );
    expect(titleEl?.textContent?.trim()).toBe('Test Dialog');
  });

  it('should emit false on isOpenChange when Close button is clicked', () => {
    component.isOpen = true;
    fixture.componentRef.setInput('title', 'Test Dialog');
    fixture.detectChanges();

    let emitted: boolean | undefined;
    component.isOpenChange.subscribe((val) => (emitted = val));

    const closeBtn = fixture.nativeElement.querySelector('button[aria-label="Close"]');
    expect(closeBtn).toBeTruthy();
    closeBtn.click();

    expect(emitted).toBe(false);
  });

  it('should not render Close button and not close on Escape when dismissible is false', () => {
    component.isOpen = true;
    fixture.componentRef.setInput('title', 'Undismissible Dialog');
    fixture.componentRef.setInput('dismissible', false);
    fixture.detectChanges();

    const closeBtn = fixture.nativeElement.querySelector('button[aria-label="Close"]');
    expect(closeBtn).toBeNull();

    let emitted = false;
    component.isOpenChange.subscribe(() => (emitted = true));

    component.onEscape();
    expect(emitted).toBe(false);
  });
});
