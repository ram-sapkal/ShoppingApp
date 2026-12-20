import { FormEvent, useState } from 'react';
import { ScanBarcode, X, Search } from 'lucide-react';
import { catalogApi } from '../services/catalogApi';
import type { Product } from '../types/api';

interface BarcodeLookupModalProps {
  open: boolean;
  onClose: () => void;
  onProductFound: (product: Product) => void;
}

const SAMPLE_BARCODES = [
  { label: 'Nike Pegasus (Brand 20%)', code: '8901000000001' },
  { label: 'Dunk Low (Excluded)', code: '8901000000004' },
  { label: 'boAt Stone (Product 35%)', code: '8901000000066' },
];

export function BarcodeLookupModal({ open, onClose, onProductFound }: BarcodeLookupModalProps) {
  const [barcode, setBarcode] = useState('');
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);

  if (!open) return null;

  async function lookup(code: string) {
    const trimmed = code.trim();
    if (!trimmed) return;
    setLoading(true);
    setError(null);
    try {
      const product = await catalogApi.lookupBarcode(trimmed);
      setBarcode('');
      onProductFound(product);
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Product not found.');
    } finally {
      setLoading(false);
    }
  }

  function handleSubmit(e: FormEvent) {
    e.preventDefault();
    void lookup(barcode);
  }

  return (
    <div className="modal-backdrop" onClick={onClose} role="dialog" aria-modal="true">
      <div className="modal-card modal-sm" onClick={(e) => e.stopPropagation()}>
        <button type="button" className="modal-close" onClick={onClose} aria-label="Close">
          <X size={20} />
        </button>

        <div className="barcode-modal-head">
          <div className="logo-mark">
            <ScanBarcode size={22} />
          </div>
          <div>
            <h2>Barcode Lookup</h2>
            <p>Scan with a USB/Bluetooth scanner or type a barcode below.</p>
          </div>
        </div>

        <form onSubmit={handleSubmit} className="barcode-form">
          <div className="search-input-wrap">
            <Search size={18} />
            <input
              type="text"
              autoFocus
              placeholder="e.g. 8901000000001"
              value={barcode}
              onChange={(e) => setBarcode(e.target.value)}
            />
          </div>
          <button type="submit" className="btn-primary" disabled={loading || !barcode.trim()}>
            {loading ? 'Searching...' : 'Lookup'}
          </button>
        </form>

        {error && <div className="alert-error">{error}</div>}

        <div className="sample-barcodes">
          <span>Quick test barcodes:</span>
          <div className="sample-chip-row">
            {SAMPLE_BARCODES.map((s) => (
              <button
                type="button"
                key={s.code}
                className="sample-chip"
                onClick={() => void lookup(s.code)}
              >
                {s.label} · <code>{s.code}</code>
              </button>
            ))}
          </div>
        </div>
      </div>
    </div>
  );
}
