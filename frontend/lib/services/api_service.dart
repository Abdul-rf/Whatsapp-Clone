import 'dart:convert';

import 'package:http/http.dart' as http;

import '../config/api_config.dart';
import '../models/models.dart';
import 'auth_storage.dart';

class ApiException implements Exception {
  final int statusCode;
  final String message;

  ApiException(this.statusCode, this.message);

  @override
  String toString() => message;
}

/// REST client connecting Flutter to the Spring Boot WhatsApp backend.
class ApiService {
  Future<Map<String, String>> _headers({bool authenticated = true}) async {
    final headers = <String, String>{
      'Content-Type': 'application/json',
      'Accept': 'application/json',
    };
    if (authenticated) {
      final token = await AuthStorage.getToken();
      if (token != null && token.isNotEmpty) {
        headers['Authorization'] = 'Bearer $token';
      }
    }
    return headers;
  }

  dynamic _decodeResponse(http.Response response) {
    final body = response.body.isNotEmpty ? jsonDecode(response.body) : null;
    if (response.statusCode >= 200 && response.statusCode < 300) {
      return body;
    }

    String message = 'Request failed (${response.statusCode})';
    if (body is Map<String, dynamic>) {
      if (body['errors'] is Map<String, dynamic> &&
          (body['errors'] as Map).isNotEmpty) {
        final firstError = (body['errors'] as Map).values.first;
        message = firstError.toString();
      } else if (body['message'] != null) {
        message = body['message'].toString();
      }
    }
    throw ApiException(response.statusCode, message);
  }

  Future<UserModel> register({
    required String name,
    required String email,
    required String phone,
    required String password,
  }) async {
    final response = await http.post(
      Uri.parse('${ApiConfig.baseUrl}/users'),
      headers: await _headers(authenticated: false),
      body: jsonEncode({
        'name': name,
        'email': email,
        'phone': phone,
        'password': password,
      }),
    );
    final json = _decodeResponse(response) as Map<String, dynamic>;
    return UserModel.fromJson(json);
  }

  Future<String> login({
    required String email,
    required String password,
  }) async {
    final response = await http.post(
      Uri.parse('${ApiConfig.baseUrl}/auth/login'),
      headers: await _headers(authenticated: false),
      body: jsonEncode({'email': email, 'password': password}),
    );
    final json = _decodeResponse(response) as Map<String, dynamic>;
    final token = json['token'] as String;
    await AuthStorage.saveToken(token);
    return token;
  }

  Future<UserModel> getCurrentUser() async {
    final response = await http.get(
      Uri.parse('${ApiConfig.baseUrl}/users/me'),
      headers: await _headers(),
    );
    final json = _decodeResponse(response) as Map<String, dynamic>;
    return UserModel.fromJson(json);
  }

  Future<List<UserModel>> searchUsers(String query) async {
    final uri = Uri.parse('${ApiConfig.baseUrl}/users/search')
        .replace(queryParameters: {'query': query});
    final response = await http.get(uri, headers: await _headers());
    final list = _decodeResponse(response) as List<dynamic>;
    return list
        .map((e) => UserModel.fromJson(e as Map<String, dynamic>))
        .toList();
  }

  Future<List<ChatModel>> getChats() async {
    final response = await http.get(
      Uri.parse('${ApiConfig.baseUrl}/chats'),
      headers: await _headers(),
    );
    final list = _decodeResponse(response) as List<dynamic>;
    return list
        .map((e) => ChatModel.fromJson(e as Map<String, dynamic>))
        .toList();
  }

  Future<ChatModel> createOrGetPrivateChat(int targetUserId) async {
    final response = await http.post(
      Uri.parse('${ApiConfig.baseUrl}/chats/private'),
      headers: await _headers(),
      body: jsonEncode({'targetUserId': targetUserId}),
    );
    final json = _decodeResponse(response) as Map<String, dynamic>;
    return ChatModel.fromJson(json);
  }

  Future<ChatModel> createGroupChat({
    required String chatName,
    required List<int> participantIds,
  }) async {
    final response = await http.post(
      Uri.parse('${ApiConfig.baseUrl}/chats/group'),
      headers: await _headers(),
      body: jsonEncode({
        'chatName': chatName,
        'participantIds': participantIds,
      }),
    );
    final json = _decodeResponse(response) as Map<String, dynamic>;
    return ChatModel.fromJson(json);
  }

  Future<List<MessageModel>> getMessages(
    int chatId, {
    int page = 0,
    int size = 50,
  }) async {
    final uri = Uri.parse('${ApiConfig.baseUrl}/chats/$chatId/messages')
        .replace(queryParameters: {'page': '$page', 'size': '$size'});
    final response = await http.get(uri, headers: await _headers());
    final json = _decodeResponse(response) as Map<String, dynamic>;
    final content = json['content'] as List<dynamic>? ?? [];
    return content
        .map((e) => MessageModel.fromJson(e as Map<String, dynamic>))
        .toList();
  }

  Future<MessageModel> sendMessage(int chatId, String content) async {
    final response = await http.post(
      Uri.parse('${ApiConfig.baseUrl}/chats/$chatId/messages'),
      headers: await _headers(),
      body: jsonEncode({
        'content': content,
        'messageType': 'TEXT',
      }),
    );
    final json = _decodeResponse(response) as Map<String, dynamic>;
    return MessageModel.fromJson(json);
  }

  Future<void> markChatAsRead(int chatId) async {
    final response = await http.patch(
      Uri.parse('${ApiConfig.baseUrl}/chats/$chatId/messages/read'),
      headers: await _headers(),
    );
    _decodeResponse(response);
  }

  Future<MessageModel> deleteMessage(int messageId) async {
    final response = await http.delete(
      Uri.parse('${ApiConfig.baseUrl}/messages/$messageId'),
      headers: await _headers(),
    );
    final json = _decodeResponse(response) as Map<String, dynamic>;
    return MessageModel.fromJson(json);
  }
}
