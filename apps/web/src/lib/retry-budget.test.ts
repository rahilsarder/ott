import { describe, expect, it } from 'vitest';
import { createRetryBudget } from './retry-budget';

describe('createRetryBudget', () => {
  it('allows the maximum number of retries, then refuses', () => {
    const budget = createRetryBudget(2);
    expect([budget.take(), budget.take(), budget.take(), budget.take()]).toEqual([true, true, false, false]);
  });

  it('allows retries again once reset', () => {
    const budget = createRetryBudget(1);
    budget.take();
    budget.reset();
    expect(budget.take()).toBe(true);
    expect(budget.take()).toBe(false);
  });
});
