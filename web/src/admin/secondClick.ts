import type { MouseEvent } from 'react';

/**
 * Whether this click is the second one of a double click. Once the first click is saved, the button
 * may be gone and the next row's button in its place, or the same button may mean the opposite. A
 * button like that leaves the second click alone, so a double click never pays the next bill too.
 */
export function isSecondClick(event: MouseEvent): boolean {
  return event.detail > 1;
}
