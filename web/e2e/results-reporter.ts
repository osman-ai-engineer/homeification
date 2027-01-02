import type { FullResult, Reporter, TestCase, TestResult } from '@playwright/test/reporter';
import { execSync } from 'node:child_process';
import { readFileSync } from 'node:fs';
import { dirname, resolve } from 'node:path';
import { fileURLToPath } from 'node:url';
import { recordTestResult } from './demo';

const WEB = resolve(dirname(fileURLToPath(import.meta.url)), '..');

/** The website's version, with the commit it was built from when git knows it. */
function version(): string {
  const number = JSON.parse(readFileSync(resolve(WEB, 'package.json'), 'utf8')).version as string;
  try {
    const commit = execSync('git rev-parse --short HEAD', { cwd: WEB, stdio: ['ignore', 'pipe', 'ignore'] }).toString().trim();
    return commit ? `${number} (${commit})` : number;
  } catch {
    return number;
  }
}

/**
 * When a whole run of the browser tests is over, writes its result on Technology's "Test results"
 * page: the version, how many passed and how many failed. A run of only some of the tests writes
 * nothing, and neither does HOMEIFICATION_RECORD_RESULTS=off. A result that can't be written never
 * fails the run.
 */
export default class ResultsReporter implements Reporter {
  private readonly last = new Map<string, string>();

  onTestEnd(test: TestCase, result: TestResult): void {
    this.last.set(test.id, result.status === 'skipped' ? 'skipped' : test.outcome());
  }

  async onEnd(result: FullResult): Promise<void> {
    if (process.env.HOMEIFICATION_RECORD_RESULTS === 'off' || result.status === 'interrupted' || !wholeRun()) return;
    const outcomes = [...this.last.values()];
    const passed = outcomes.filter((each) => each === 'expected').length;
    const failed = outcomes.filter((each) => each === 'unexpected' || each === 'flaky').length;
    if (passed + failed === 0) return;
    try {
      await recordTestResult('Browser', version(), passed, failed);
      console.log(`\nWritten on "Test results": ${passed} passed, ${failed} failed.`);
    } catch (error) {
      console.log(`\nThe result could not be written on "Test results": ${error instanceof Error ? error.message.split('\n')[0] : error}`);
    }
  }
}

/** `npm run e2e` or `playwright test` with nothing after it: no file, no line, no --grep. */
function wholeRun(): boolean {
  const args = process.argv.slice(process.argv.indexOf('test') + 1);
  return process.argv.includes('test') && args.length === 0;
}
