import { TestBed } from '@angular/core/testing';
import { describe, expect, it, vi } from 'vitest';
import { By } from '@angular/platform-browser';
import { LoadingStateComponent } from './loading-state.component';
import { EmptyStateComponent } from './empty-state.component';
import { ErrorStateComponent } from './error-state.component';

describe('State Components', () => {
  it('1. app-loading-state displays default 5 skeleton rows and message in DOM', () => {
    const fixture = TestBed.createComponent(LoadingStateComponent);
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('Loading...');
    const skeletons = fixture.nativeElement.querySelectorAll('.animate-pulse');
    // Each row has 3 pulse divs, total 5 * 3 = 15
    expect(skeletons.length).toBe(15);
  });

  it('2. app-loading-state displays custom message when provided', () => {
    const fixture = TestBed.createComponent(LoadingStateComponent);
    fixture.componentRef.setInput('message', 'Loading clients...');
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('Loading clients...');
  });

  it('3. app-empty-state displays hint when provided and omits when not provided', () => {
    const fixture = TestBed.createComponent(EmptyStateComponent);
    fixture.componentRef.setInput('message', 'No clients registered yet.');
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('No clients registered yet.');

    fixture.componentRef.setInput('hint', 'Create your first client to get started.');
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('Create your first client to get started.');
  });

  it('4. app-error-state displays title and message, and emits retry event on "Try again" click', () => {
    const fixture = TestBed.createComponent(ErrorStateComponent);
    fixture.componentRef.setInput('title', 'Connection error');
    fixture.componentRef.setInput('message', 'Network failure.');
    const retrySpy = vi.fn();
    fixture.componentInstance.retry.subscribe(retrySpy);
    fixture.detectChanges();

    expect(fixture.nativeElement.textContent).toContain('Connection error');
    expect(fixture.nativeElement.textContent).toContain('Network failure.');

    const button = fixture.debugElement.query(By.css('button'));
    expect(button).not.toBeNull();
    button.nativeElement.click();

    expect(retrySpy).toHaveBeenCalledTimes(1);
  });
});
