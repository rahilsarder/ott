/** A retry allowance that lives until something proves the trouble is over. */
export function createRetryBudget(max: number) {
  let used = 0;
  return {
    /** Spends one retry. False means there are none left. */
    take(): boolean {
      if (used >= max) return false;
      used += 1;
      return true;
    },
    reset(): void {
      used = 0;
    },
  };
}
