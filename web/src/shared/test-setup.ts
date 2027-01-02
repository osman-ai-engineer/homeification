import '@testing-library/jest-dom/vitest';
import { configure } from '@testing-library/react';

// A page that is loading may take more than the usual second when the other suites run at the same
// time on the same computer. Waiting longer changes nothing that a test checks.
configure({ asyncUtilTimeout: 5000 });

// The test browser has no scrolling, and would complain each time a link opens another page.
window.scrollTo = () => {};
