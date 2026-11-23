import { ComponentFixture, TestBed } from '@angular/core/testing';
import { ConfirmDialogComponent } from './confirm-dialog.component';
import { By } from '@angular/platform-browser';

describe('ConfirmDialogComponent', () => {
  let component: ConfirmDialogComponent;
  let fixture: ComponentFixture<ConfirmDialogComponent>;

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [ConfirmDialogComponent],
    }).compileComponents();

    fixture = TestBed.createComponent(ConfirmDialogComponent);
    component = fixture.componentInstance;
  });

  it('should emit confirmed once when confirmationText is empty and confirm button is clicked', async () => {
    let confirmedCount = 0;
    component.confirmed.subscribe(() => {
      confirmedCount++;
    });

    fixture.componentRef.setInput('open', true);
    fixture.componentRef.setInput('title', 'Delete App');
    fixture.detectChanges();
    await fixture.whenStable();

    const buttons = fixture.debugElement.queryAll(By.css('button'));
    // buttons: [0] = close button in header, [1] = cancel, [2] = confirm
    const confirmButton = buttons.find((b) => b.nativeElement.textContent.trim() === 'Confirm')
      ?.nativeElement as HTMLButtonElement;

    expect(confirmButton).toBeTruthy();
    expect(confirmButton.disabled).toBe(false);
    confirmButton.click();
    fixture.detectChanges();

    expect(confirmedCount).toBe(1);
  });

  it('should disable confirm button when confirmationText is "acme" until "acme" is typed', async () => {
    fixture.componentRef.setInput('open', true);
    fixture.componentRef.setInput('title', 'Delete App');
    fixture.componentRef.setInput('confirmationText', 'acme');
    fixture.detectChanges();
    await fixture.whenStable();

    const confirmButton = fixture.debugElement
      .queryAll(By.css('button'))
      .find((b) => b.nativeElement.textContent.trim() === 'Confirm')
      ?.nativeElement as HTMLButtonElement;

    expect(confirmButton.disabled).toBe(true);

    const input = fixture.debugElement.query(By.css('input')).nativeElement as HTMLInputElement;
    input.value = 'wrong';
    input.dispatchEvent(new Event('input'));
    fixture.detectChanges();
    await fixture.whenStable();

    expect(confirmButton.disabled).toBe(true);

    input.value = 'acme';
    input.dispatchEvent(new Event('input'));
    fixture.detectChanges();
    await fixture.whenStable();

    expect(confirmButton.disabled).toBe(false);
  });

  it('should disable confirm button and display "Working…" when busy is true, and hide close button', async () => {
    fixture.componentRef.setInput('open', true);
    fixture.componentRef.setInput('title', 'Delete App');
    fixture.componentRef.setInput('busy', true);
    fixture.detectChanges();
    await fixture.whenStable();

    const buttons = fixture.debugElement.queryAll(By.css('button'));
    const confirmButton = buttons.find((b) => b.nativeElement.textContent.includes('Working…'))
      ?.nativeElement as HTMLButtonElement;

    expect(confirmButton).toBeTruthy();
    expect(confirmButton.disabled).toBe(true);

    const closeBtn = fixture.nativeElement.querySelector('button[aria-label="Close"]');
    expect(closeBtn).toBeNull();
  });

  it('should set open to false when cancel button is clicked', async () => {
    fixture.componentRef.setInput('open', true);
    fixture.componentRef.setInput('title', 'Delete App');
    fixture.detectChanges();
    await fixture.whenStable();

    expect(component.open()).toBe(true);

    const cancelButton = fixture.debugElement
      .queryAll(By.css('button'))
      .find((b) => b.nativeElement.textContent.trim() === 'Cancel')
      ?.nativeElement as HTMLButtonElement;

    cancelButton.click();
    fixture.detectChanges();
    await fixture.whenStable();

    expect(component.open()).toBe(false);
  });
});
