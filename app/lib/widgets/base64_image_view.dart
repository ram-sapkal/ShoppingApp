import 'dart:convert';
import 'dart:typed_data';

import 'package:flutter/material.dart';

/// Safely decodes Base64 product images stored in PostgreSQL with placeholder fallback.
class Base64ImageView extends StatefulWidget {
  const Base64ImageView({
    super.key,
    required this.base64Data,
    this.fit = BoxFit.cover,
    this.borderRadius,
  });

  final String? base64Data;
  final BoxFit fit;
  final BorderRadius? borderRadius;

  @override
  State<Base64ImageView> createState() => _Base64ImageViewState();
}

class _Base64ImageViewState extends State<Base64ImageView> {
  Uint8List? _bytes;

  @override
  void initState() {
    super.initState();
    _decode();
  }

  @override
  void didUpdateWidget(covariant Base64ImageView oldWidget) {
    super.didUpdateWidget(oldWidget);
    if (oldWidget.base64Data != widget.base64Data) {
      _decode();
    }
  }

  void _decode() {
    final raw = widget.base64Data;
    if (raw == null || raw.isEmpty) {
      _bytes = null;
      return;
    }
    try {
      final clean = raw.contains(',') ? raw.split(',').last : raw;
      _bytes = base64Decode(clean);
    } catch (_) {
      _bytes = null;
    }
  }

  @override
  Widget build(BuildContext context) {
    final child = _bytes != null
        ? Image.memory(
            _bytes!,
            fit: widget.fit,
            gaplessPlayback: true,
            errorBuilder: (_, __, ___) => _placeholder(context),
          )
        : _placeholder(context);

    if (widget.borderRadius != null) {
      return ClipRRect(borderRadius: widget.borderRadius!, child: child);
    }
    return child;
  }

  Widget _placeholder(BuildContext context) {
    return Container(
      color: Theme.of(context).colorScheme.surfaceContainerHighest,
      alignment: Alignment.center,
      child: Icon(
        Icons.inventory_2_outlined,
        size: 36,
        color: Theme.of(context).colorScheme.onSurfaceVariant,
      ),
    );
  }
}
