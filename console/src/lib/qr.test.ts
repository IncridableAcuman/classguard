import { describe, expect, it } from 'vitest';
import { encodeQr, qrPath } from './qr';

/**
 * Made by the reference encoder qrcode 1.5.4 (byte mode, level M, mask 2). Before the first commit the encoder was
 * also compared with it for 259 text lengths (versions 1 to 20) and all 8 masks: 2072 matrices, all equal.
 */
const REFERENCE = [
      '#######..#####...#.##.##..#######',
      '#.....#..###.###.#..##..#.#.....#',
      '#.###.#.##...#...######...#.###.#',
      '#.###.#.####..###...#.....#.###.#',
      '#.###.#.#.####.#..#..##...#.###.#',
      '#.....#.#.##.####...##....#.....#',
      '#######.#.#.#.#.#.#.#.#.#.#######',
      '........##..#..#.....#.#.........',
      '#.#####.....####.#........#####..',
      '##.#.#..###...#.#.#.##.#.###.####',
      '#...#.#.#.###..#..#.#....#.#..##.',
      '#..#.#.#...#..##...#.###...######',
      '#..##.##.##.#..#..#..###....##.##',
      '#....#..#.#.#####...#....##...###',
      '########.#.###....##..#...#..#.#.',
      '.###....####....#..######.#..####',
      '.#..###.#..####..#.####.#..##..##',
      '..#.#.........####.###.#..#...###',
      '###.#.##.#.#.#####..###.####..#..',
      '##..##..##.#...#.###.#...#...##.#',
      '..#..##....######...###..#.##...#',
      '#.##......#....#..#..##......##.#',
      '#.###.#.#.#########.#...########.',
      '#.#....#..#...##..#..#######.##..',
      '#..#.####.#..#.#.#..#.#.#####....',
      '........#....##.#.####.##...#.###',
      '#######...######..#.##.##.#.####.',
      '#.....#.#..#.#.......#.##...####.',
      '#.###.#.#.........#..#..######.#.',
      '#.###.#.#####..##...#..#....#.###',
      '#.###.#.##.#..#....#.###..#..#...',
      '#.....#....#.#..#.####..#.#..##..',
      '#######.#..#.##.####..###.#..#.#.',
];

describe('QR encoder (map 1.11)', () => {
  it('gives the reference matrix', () => {
    const qr = encodeQr('otpauth://totp/ClassGuard:a@b.uz?secret=JBSWY3DP', 2);
    expect(qr.version).toBe(4);
    expect(qr.modules.map((row) => row.map((dark) => (dark ? '#' : '.')).join(''))).toEqual(REFERENCE);
  });

  it('fits a real setup link and chooses a mask by itself', () => {
    const uri = 'otpauth://totp/ClassGuard:aziza%40example.org?secret=JBSWY3DPEHPK3PXPJBSWY3DPEHPK3PXP'
      + '&issuer=ClassGuard&algorithm=SHA1&digits=6&period=30';
    const qr = encodeQr(uri);
    expect(qr.size).toBe(qr.version * 4 + 17);
    expect(qr.mask).toBeGreaterThanOrEqual(0);
    expect(qrPath(qr)).toMatch(/^M4,4h1v1h-1z/);
    expect(() => encodeQr('x'.repeat(700))).toThrow('too long');
  });
});
