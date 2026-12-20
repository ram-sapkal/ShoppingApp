import 'package:flutter/material.dart';
import 'package:mobile_scanner/mobile_scanner.dart';

/// Camera barcode scanner with manual barcode input fallback (helpful on desktop/web testing).
class BarcodeScannerScreen extends StatefulWidget {
  const BarcodeScannerScreen({super.key, this.title = 'Scan Barcode'});

  final String title;

  @override
  State<BarcodeScannerScreen> createState() => _BarcodeScannerScreenState();
}

class _BarcodeScannerScreenState extends State<BarcodeScannerScreen> {
  final _manualCtrl = TextEditingController();
  bool _handled = false;

  @override
  void dispose() {
    _manualCtrl.dispose();
    super.dispose();
  }

  void _returnBarcode(String code) {
    final trimmed = code.trim();
    if (_handled || trimmed.isEmpty) return;
    _handled = true;
    Navigator.of(context).pop(trimmed);
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      appBar: AppBar(title: Text(widget.title)),
      body: Column(
        children: [
          Expanded(
            flex: 3,
            child: MobileScanner(
              onDetect: (capture) {
                for (final barcode in capture.barcodes) {
                  final raw = barcode.rawValue;
                  if (raw != null && raw.isNotEmpty) {
                    _returnBarcode(raw);
                    break;
                  }
                }
              },
            ),
          ),
          Padding(
            padding: const EdgeInsets.all(16),
            child: Row(
              children: [
                Expanded(
                  child: TextField(
                    controller: _manualCtrl,
                    decoration: const InputDecoration(
                      labelText: 'Or type barcode manually',
                      prefixIcon: Icon(Icons.keyboard_outlined),
                    ),
                    onSubmitted: _returnBarcode,
                  ),
                ),
                const SizedBox(width: 8),
                FilledButton(
                  onPressed: () => _returnBarcode(_manualCtrl.text),
                  child: const Text('Use'),
                ),
              ],
            ),
          ),
        ],
      ),
    );
  }
}
