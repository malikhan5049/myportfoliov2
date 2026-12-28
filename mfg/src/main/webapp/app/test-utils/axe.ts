import axe from 'axe-core';

/**
 * Rules that cannot produce meaningful results under happy-dom and are disabled for every `runAxe` call.
 *
 * - `color-contrast`: happy-dom has no layout/paint engine, so computed colours and visual contrast
 *   cannot be evaluated. Contrast remains a manual review item.
 */
export const HAPPY_DOM_DISABLED_RULES = ['color-contrast'] as const;

export interface AxeViolationSummary {
  id: string;
  impact?: string | null;
  help: string;
  targets: string[];
}

export const summarizeAxeViolations = (violations: axe.Result[]): AxeViolationSummary[] =>
  violations.map(violation => ({
    id: violation.id,
    impact: violation.impact,
    help: violation.help,
    targets: violation.nodes.map(node => node.target.join(' ')),
  }));

/**
 * Runs axe-core against a rendered container and returns its violations.
 * `color-contrast` is disabled because happy-dom cannot evaluate visual contrast.
 */
export const runAxe = async (container: Element): Promise<axe.Result[]> => {
  const results = await axe.run(container, {
    rules: {
      'color-contrast': { enabled: false },
    },
  });
  return results.violations;
};
