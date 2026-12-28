'use client';

import { useMemo } from 'react';
import { QR_BORDER, qrMatrix } from '@/lib/qrCode';

/** A sharp QR code for a link. Pure black on white, so every phone camera reads it. className sizes it. */
export default function QrCode({ value, label, className = 'h-36 w-36' }) {
  const { path, size } = useMemo(() => {
    const matrix = qrMatrix(value);
    if (!matrix) return { path: '', size: 0 };
    const squares = matrix.flatMap((row, y) => row.map((dark, x) => (dark ? `M${x + QR_BORDER} ${y + QR_BORDER}h1v1h-1z` : '')));
    return { path: squares.join(''), size: matrix.length + QR_BORDER * 2 };
  }, [value]);

  if (!path) {
    return (
      <span className={`flex items-center justify-center bg-paper p-2 text-center text-sm text-black ${className}`}>
        This address is too long for a QR code
      </span>
    );
  }
  // MODIFY: the colour of the QR is fill below. Keep it dark, or phones cannot read it.
  return (
    <svg viewBox={`0 0 ${size} ${size}`} role="img" aria-label={label} shapeRendering="crispEdges" className={`block bg-paper ${className}`}>
      <path d={path} fill="#000000" />
    </svg>
  );
}
