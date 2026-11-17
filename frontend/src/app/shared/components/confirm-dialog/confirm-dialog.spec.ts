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
    // buttons: [0] = cancel, [1] = confirm
    const confirmButton = buttons[1].nativeElement as HTMLButtonElement;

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

    const buttons = fixture.debugElement.queryAll(By.css('button'));
    const confirmButton = buttons[1].nativeElement as HTMLButtonElement;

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

  it('should disable confirm button and display "Working..." when busy is true', async () => {
    fixture.componentRef.setInput('open', true);
    fixture.componentRef.setInput('title', 'Delete App');
    fixture.componentRef.setInput('busy', true);
    fixture.detectChanges();
    await fixture.whenStable();

    const buttons = fixture.debugElement.queryAll(By.css('button'));
    const confirmButton = buttons[1].nativeElement as HTMLButtonElement;

    expect(confirmButton.disabled).toBe(true);
    expect(confirmButton.textContent?.trim()).toBe('Working...');
  });

  it('should set open to false when cancel button is clicked', async () => {
    fixture.componentRef.setInput('open', true);
    fixture.componentRef.setInput('title', 'Delete App');
    fixture.detectChanges();
    await fixture.whenStable();

    expect(component.open()).toBe(true);

    const buttons = fixture.debugElement.queryAll(By.css('button'));
    const cancelButton = buttons[0].nativeElement as HTMLButtonElement;

    cancelButton.click();
    fixture.detectChanges();
    await fixture.whenStable();

    expect(component.open()).toBe(false);
  });
});
