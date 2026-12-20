import { useMemo } from 'react';
import { toDataUri } from '../services/catalogApi';

interface ProductVisualProps {
  name: string;
  brandName: string;
  categoryName: string;
  mimeType?: string | null;
  base64?: string | null;
  className?: string;
}

const PALETTES = [
  ['#1e3a8a', '#3b82f6'],
  ['#0f766e', '#14b8a6'],
  ['#7c2d12', '#f97316'],
  ['#312e81', '#6366f1'],
  ['#14532d', '#22c55e'],
  ['#701a75', '#d946ef'],
  ['#1f2937', '#4b5563'],
  ['#881337', '#f43f5e'],
];

function pickPalette(seed: string): [string, string] {
  let hash = 0;
  for (let i = 0; i < seed.length; i++) {
    hash = (hash * 31 + seed.charCodeAt(i)) | 0;
  }
  return PALETTES[Math.abs(hash) % PALETTES.length] as [string, string];
}

export function ProductVisual({
  name,
  brandName,
  categoryName,
  mimeType,
  base64,
  className = '',
}: ProductVisualProps) {
  const uri = useMemo(() => toDataUri(mimeType, base64), [mimeType, base64]);
  const [from, to] = useMemo(() => pickPalette(brandName), [brandName]);

  if (uri) {
    return <img src={uri} alt={name} className={`product-img ${className}`} loading="lazy" />;
  }

  const initials = brandName
    .split(/\s+/)
    .map((w) => w[0])
    .join('')
    .slice(0, 2)
    .toUpperCase();

  return (
    <div
      className={`product-monogram ${className}`}
      style={{ background: `linear-gradient(135deg, ${from} 0%, ${to} 100%)` }}
      aria-label={name}
    >
      <span className="monogram-initials">{initials}</span>
      <span className="monogram-category">{categoryName}</span>
    </div>
  );
}
