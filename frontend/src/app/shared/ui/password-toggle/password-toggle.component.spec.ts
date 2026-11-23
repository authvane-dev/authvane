import { ComponentFixture, TestBed } from '@angular/core/testing';
import { Component } from '@angular/core';
import { describe, it, expect, beforeEach } from 'vitest';
import { PasswordToggleComponent } from './password-toggle.component';

@Component({
  standalone: true,
  imports: [PasswordToggleComponent],
  template: `
    <div class="relative">
      <input #pwdInput type="password" />
      <app-password-toggle [target]="pwdInput" />
    </div>
  `,
})
class TestPasswordHostComponent {}

describe('PasswordToggleComponent', () => {
  let fixture: ComponentFixture<TestPasswordHostComponent>;

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [TestPasswordHostComponent],
    }).compileComponents();

    fixture = TestBed.createComponent(TestPasswordHostComponent);
    fixture.detectChanges();
  });

  it('should toggle input type to text and change aria-label to Hide password when clicked', () => {
    const input = fixture.nativeElement.querySelector('input');
    const button = fixture.nativeElement.querySelector('button');

    expect(input.type).toBe('password');
    expect(button?.getAttribute('aria-label')).toBe('Show password');

    button.click();
    fixture.detectChanges();

    expect(input.type).toBe('text');
    expect(button?.getAttribute('aria-label')).toBe('Hide password');

    button.click();
    fixture.detectChanges();

    expect(input.type).toBe('password');
    expect(button?.getAttribute('aria-label')).toBe('Show password');
  });
});
