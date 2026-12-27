import '@testing-library/jest-dom/vitest';
import { afterEach, expect } from 'vitest';
import { cleanup } from '@testing-library/react';
import { MotionGlobalConfig } from 'framer-motion';
import { accessibilityProblems } from './accessibility';

// Animations finish at once in tests, so what a test reads is the final state of the page.
MotionGlobalConfig.skipAnimations = true;

// Map 20.15: the page as each test leaves it must meet the basic accessibility rules (test/accessibility.ts).
afterEach(() => {
  const problems = accessibilityProblems();
  cleanup();
  expect(problems, 'accessibility problems on the page').toEqual([]);
});
