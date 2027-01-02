import { describe, expect, it } from 'vitest';
import { toUpdate } from './questions';

describe('toUpdate', () => {
  it('records no answers as skipped', () => {
    expect(toUpdate({})).toEqual({ skip: true });
  });

  it('sends null for a question that was skipped', () => {
    expect(toUpdate({ teamSize: '2-10' })).toEqual({
      role: null,
      teamSize: '2-10',
      mainProblem: null,
    });
  });
});
