import '@testing-library/jest-dom/vitest';
import { afterEach, expect } from 'vitest';
import { cleanup, configure } from '@testing-library/react';
import { MotionGlobalConfig } from 'framer-motion';
import { accessibilityProblems } from './accessibility';

// findBy… and waitFor wait up to 10 s instead of 1 s: on a busy machine (a full server test run beside the console
// tests) a page may take several seconds to show its data, which made page tests fail at random. A page that never
// shows it still fails, only later.
configure({ asyncUtilTimeout: 10_000 });

// Animations finish at once in tests, so what a test reads is the final state of the page.
MotionGlobalConfig.skipAnimations = true;

// Map 20.15: the page as each test leaves it must meet the basic accessibility rules (test/accessibility.ts).
afterEach(() => {
  const problems = accessibilityProblems();
  cleanup();
  expect(problems, 'accessibility problems on the page').toEqual([]);
});
