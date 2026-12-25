import { describe, expect, it } from 'vitest';
import { jobTypes } from './job-types';

describe('jobTypes', () => {
  it('turns character names into one "Actor"', () => {
    expect(jobTypes(['Kevin', 'Stuart', 'Bob'])).toEqual(['Actor']);
  });

  it('keeps crew jobs and separates voice work', () => {
    expect(jobTypes(['Director', 'Bob (voice)', 'Writer', 'Self'])).toEqual(['Director', 'Writer', 'Voice actor', 'Actor']);
  });

  it('is empty for someone with no credits', () => {
    expect(jobTypes([])).toEqual([]);
  });
});
