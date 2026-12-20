/// Runtime configuration injected via --dart-define at build/run time.
/// Never commit real production AES keys into source control.
class AppConfig {
  AppConfig._();

  static const String apiBaseUrl = String.fromEnvironment(
    'API_BASE_URL',
    defaultValue: 'http://localhost:8081',
  );

  static const String aesKeyId = String.fromEnvironment(
    'AES_KEY_ID',
    defaultValue: 'v1',
  );

  static const String aesKeyBase64 = String.fromEnvironment(
    'AES_KEY_BASE64',
    defaultValue: '',
  );

  static String get normalizedBaseUrl =>
      apiBaseUrl.endsWith('/') ? apiBaseUrl.substring(0, apiBaseUrl.length - 1) : apiBaseUrl;

  static void assertConfigured() {
    if (aesKeyBase64.trim().isEmpty) {
      throw StateError(
        'AES_KEY_BASE64 is missing. Run with '
        '--dart-define=AES_KEY_BASE64=<32-byte-base64-key>',
      );
    }
  }
}
