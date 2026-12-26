import '@testing-library/jest-dom/vitest';
import { afterEach } from 'vitest';
import { cleanup } from '@testing-library/react';
import { MotionGlobalConfig } from 'framer-motion';

// Animations finish at once in tests, so what a test reads is the final state of the page.
MotionGlobalConfig.skipAnimations = true;

afterEach(() => cleanup());
