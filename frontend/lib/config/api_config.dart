import 'package:flutter/foundation.dart';

/// Resolves REST and WebSocket URLs for Android emulator, local desktop/web, or deployed builds.
class ApiConfig {
  static const String _envBaseUrl = String.fromEnvironment(
    'API_BASE_URL',
    defaultValue: '',
  );

  static String get baseUrl {
    if (_envBaseUrl.isNotEmpty) {
      return _envBaseUrl.endsWith('/')
          ? _envBaseUrl.substring(0, _envBaseUrl.length - 1)
          : _envBaseUrl;
    }

    if (!kIsWeb && defaultTargetPlatform == TargetPlatform.android) {
      return 'http://10.0.2.2:8080';
    }
    return 'http://localhost:8080';
  }

  static String get wsUrl {
    final httpBase = baseUrl;
    if (httpBase.startsWith('https://')) {
      return '${httpBase.replaceFirst('https://', 'wss://')}/ws';
    }
    return '${httpBase.replaceFirst('http://', 'ws://')}/ws';
  }
}
