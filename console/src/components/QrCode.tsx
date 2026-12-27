import { useMemo } from 'react';
import { encodeQr, qrPath } from '../lib/qr';

/** A QR code drawn as SVG (map 1.11): dark modules on white, with the quiet zone, readable in both themes. */
export function QrCode({ text, label, size = 192 }: { text: string; label: string; size?: number }) {
  const { path, units } = useMemo(() => {
    const matrix = encodeQr(text);
    return { path: qrPath(matrix), units: matrix.size + 8 };
  }, [text]);
  return (
    <svg role="img" aria-label={label} width={size} height={size} viewBox={`0 0 ${units} ${units}`}
      shapeRendering="crispEdges" className="rounded-lg bg-white" data-testid="qr-code">
      <rect width={units} height={units} fill="#fff" />
      <path d={path} fill="#000" />
    </svg>
  );
}
