import { describe, expect, it } from 'vitest';
import { accessibilityProblems } from './accessibility';

function problemsOf(html: string) {
  const root = document.createElement('div');
  root.innerHTML = html;
  document.body.append(root);
  try {
    return accessibilityProblems(root);
  } finally {
    root.remove();
  }
}

describe('accessibility rules (map 20.15)', () => {
  it('finds controls without a name, images without alt, repeated ids and broken references', () => {
    expect(problemsOf('<button><svg></svg></button>')[0]).toMatch(/^no accessible name/);
    expect(problemsOf('<input type="text">')[0]).toMatch(/^no accessible name/);
    expect(problemsOf('<img src="x.png">')[0]).toMatch(/^image without/);
    expect(problemsOf('<p id="a"></p><p id="a"></p>')).toEqual(['id "a" is used 2 times']);
    expect(problemsOf('<label for="nope">Name</label>')[0]).toMatch(/^label for a missing field/);
    expect(problemsOf('<div role="dialog" aria-label="Edit" aria-describedby="t"></div>')[0]).toMatch(/names a missing element/);
  });

  it('accepts named controls and hidden decoration', () => {
    expect(problemsOf(
      '<button aria-label="Close"><svg aria-hidden="true"></svg></button><label for="n">Name</label><input id="n">'
        + '<img src="x.png" alt=""><a href="/x">Devices</a><span aria-hidden="true"><button></button></span>',
    )).toEqual([]);
  });

  it('checks the page every test leaves behind', () => {
    // setup.ts runs accessibilityProblems() after each test; this test leaves a valid page.
    document.body.innerHTML = '<main><h1>Title</h1></main>';
    expect(accessibilityProblems()).toEqual([]);
  });
});
