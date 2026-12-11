import { durationLabel } from './credit.model';

describe('durationLabel', () => {
  it('reads like a person would say it', () => {
    expect(durationLabel(null)).toBe('—');
    expect(durationLabel(42)).toBe('42 s');
    expect(durationLabel(90)).toBe('1 min 30 s');
    expect(durationLabel(7200)).toBe('2 h');
    expect(durationLabel(8100)).toBe('2 h 15 min');
    expect(durationLabel(93600)).toBe('1 d 2 h');
  });
});
