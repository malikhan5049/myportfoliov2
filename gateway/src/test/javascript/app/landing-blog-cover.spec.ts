import { existsSync, readFileSync } from 'node:fs';
import path from 'node:path';

import { describe, expect, it } from 'vitest';

const candidates = [
  'src/main/webapp/content/images/landing-blog-cover.svg',
  'gateway/src/main/webapp/content/images/landing-blog-cover.svg',
  'content/images/landing-blog-cover.svg',
];
const coverPath = candidates.map(candidate => path.resolve(process.cwd(), candidate)).find(existsSync);
const coverSvg = coverPath ? readFileSync(coverPath, 'utf8') : '';

describe('landing blog cover artwork', () => {
  it('ships the blog-journal 480x160 decorative SVG at the seeded asset path', () => {
    expect(coverPath).toBeDefined();
    expect(coverSvg).toMatch(/^<svg[^>]*viewBox="0 0 480 160"/);
    expect(coverSvg).toContain('role="img"');
    expect(coverSvg).toContain('aria-hidden="true"');
    expect(coverSvg).toContain('focusable="false"');
    expect(coverSvg).toContain('id="landingBlogCoverGradient"');
    expect(coverSvg).toContain('data-artwork="blog-journal"');
    expect(coverSvg).not.toContain('landingDefaultCoverGradient');
  });
});
