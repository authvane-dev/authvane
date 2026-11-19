import { Component } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { describe, expect, it, vi } from 'vitest';
import { LoadingStateComponent } from './loading-state.component';
import { EmptyStateComponent } from './empty-state.component';
import { ErrorStateComponent } from './error-state.component';
import { By } from '@angular/platform-browser';

describe('State Components', () => {
  it('1. app-loading-state displays default "Loading..." when message input is omitted', () => {
    const fixture = TestBed.createComponent(LoadingStateComponent);
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('Loading...');
  });

  it('2. app-loading-state displays custom message when provided', () => {
    const fixture = TestBed.createComponent(LoadingStateComponent);
    fixture.componentRef.setInput('message', 'Loading clients...');
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('Loading clients...');
  });

  it('3. app-empty-state displays provided message', () => {
    const fixture = TestBed.createComponent(EmptyStateComponent);
    fixture.componentRef.setInput('message', 'No clients registered yet.');
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('No clients registered yet.');
  });

  it('4. app-error-state displays provided message and emits retry event on "Try again" click', () => {
    const fixture = TestBed.createComponent(ErrorStateComponent);
    fixture.componentRef.setInput('message', 'Network failure.');
    const retrySpy = vi.fn();
    fixture.componentInstance.retry.subscribe(retrySpy);
    fixture.detectChanges();

    expect(fixture.nativeElement.textContent).toContain('Network failure.');

    const button = fixture.debugElement.query(By.css('button'));
    expect(button).not.toBeNull();
    button.nativeElement.click();

    expect(retrySpy).toHaveBeenCalledTimes(1);
  });
});
