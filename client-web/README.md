# Barcode Shop — Client Viewer Web Frontend

React 19 + TypeScript + Vite storefront wired to the AES-256-GCM encrypted Java backend using the **native browser Web Crypto API** (zero third-party crypto dependencies).

## Features
- **Live Brand Sales ticker** (click any active sale brand to filter immediately)
- **Full ecommerce catalog:** search (name/barcode), categories, brands w/ discount badges, dynamic sizes, price range, `On Sale Only`, `In Stock Only`, sorting, and pagination
- **Product Detail Modal:** Base64 multi-image gallery, copyable barcode, stock status, full discount breakdown (`Original MRP`, `Product Discount`, `Brand Sale`, `Best Offer Applied`, `Final Price`)
- **Barcode Lookup Modal:** works with USB/Bluetooth scanners or manual entry (with sample barcodes)
- **Client Auth:** Sign In & Register Client Viewer (`sessionStorage` tokens + automatic 401 refresh-token rotation)
- **Zero-CORS local dev:** Vite proxies `/api` to `http://localhost:8081` on port `5174`

## Run Locally
```powershell
cd D:\AAA_RAM_SAPKAL\BarcodeShoppngApp\ShopingApp\client-web
npm install
npm run dev
```
Open **`http://localhost:5174`**.

## Tests & Production Build
```powershell
npm test
npm run build
```
*(In production, set `VITE_API_BASE_URL` to your HTTPS API URL and serve over HTTPS.)*
