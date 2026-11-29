import 'dart:convert';

import 'package:stomp_dart_client/stomp_dart_client.dart';

import '../config/api_config.dart';
import '../models/models.dart';
import 'auth_storage.dart';

/// Manages the STOMP-over-WebSocket connection authenticated with JWT.
class WsService {
  StompClient? _client;
  bool _connected = false;

  bool get isConnected => _connected;

  Future<void> connect({
    void Function()? onConnected,
    void Function(String error)? onError,
  }) async {
    final token = await AuthStorage.getToken();
    if (token == null || token.isEmpty) {
      return;
    }

    disconnect();

    _client = StompClient(
      config: StompConfig(
        url: ApiConfig.wsUrl,
        stompConnectHeaders: {'Authorization': 'Bearer $token'},
        onConnect: (_) {
          _connected = true;
          onConnected?.call();
        },
        onDisconnect: (_) {
          _connected = false;
        },
        onStompError: (frame) {
          _connected = false;
          onError?.call(frame.body ?? 'WebSocket STOMP error');
        },
        onWebSocketError: (error) {
          _connected = false;
          onError?.call(error.toString());
        },
      ),
    );

    _client?.activate();
  }

  List<StompUnsubscribe> subscribeToChat({
    required int chatId,
    required void Function(MessageModel message) onMessage,
    required void Function(TypingEventModel typing) onTyping,
    required void Function(ReadReceiptEventModel receipt) onReceipt,
  }) {
    final client = _client;
    if (client == null || !_connected) {
      return [];
    }

    final unsubMsg = client.subscribe(
      destination: '/topic/chats/$chatId',
      callback: (frame) {
        if (frame.body == null) return;
        final json = jsonDecode(frame.body!) as Map<String, dynamic>;
        onMessage(MessageModel.fromJson(json));
      },
    );

    final unsubTyping = client.subscribe(
      destination: '/topic/chats/$chatId/typing',
      callback: (frame) {
        if (frame.body == null) return;
        final json = jsonDecode(frame.body!) as Map<String, dynamic>;
        onTyping(TypingEventModel.fromJson(json));
      },
    );

    final unsubReceipt = client.subscribe(
      destination: '/topic/chats/$chatId/receipts',
      callback: (frame) {
        if (frame.body == null) return;
        final json = jsonDecode(frame.body!) as Map<String, dynamic>;
        onReceipt(ReadReceiptEventModel.fromJson(json));
      },
    );

    return [unsubMsg, unsubTyping, unsubReceipt];
  }

  void sendMessage(int chatId, String content) {
    if (_client == null || !_connected) return;
    _client!.send(
      destination: '/app/chat.send',
      body: jsonEncode({
        'chatId': chatId,
        'content': content,
        'messageType': 'TEXT',
      }),
    );
  }

  void sendTyping(int chatId, bool typing) {
    if (_client == null || !_connected) return;
    _client!.send(
      destination: '/app/chat.typing',
      body: jsonEncode({'chatId': chatId, 'typing': typing}),
    );
  }

  void sendRead(int chatId) {
    if (_client == null || !_connected) return;
    _client!.send(
      destination: '/app/chat.read',
      body: jsonEncode({'chatId': chatId}),
    );
  }

  void disconnect() {
    _connected = false;
    _client?.deactivate();
    _client = null;
  }
}
