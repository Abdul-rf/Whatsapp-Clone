import 'dart:async';

import 'package:flutter/material.dart';
import 'package:stomp_dart_client/stomp_dart_client.dart';

import '../models/models.dart';
import '../services/api_service.dart';
import '../services/ws_service.dart';

class ChatDetailScreen extends StatefulWidget {
  final ChatModel chat;
  final UserModel currentUser;
  final WsService wsService;

  const ChatDetailScreen({
    super.key,
    required this.chat,
    required this.currentUser,
    required this.wsService,
  });

  @override
  State<ChatDetailScreen> createState() => _ChatDetailScreenState();
}

class _ChatDetailScreenState extends State<ChatDetailScreen> {
  final ApiService _apiService = ApiService();
  final TextEditingController _messageController = TextEditingController();

  List<MessageModel> _messages = [];
  List<StompUnsubscribe> _subscriptions = [];
  bool _loading = true;
  String? _typingUser;
  Timer? _typingTimer;

  @override
  void initState() {
    super.initState();
    _loadMessagesAndSubscribe();
  }

  @override
  void dispose() {
    _typingTimer?.cancel();
    for (final unsub in _subscriptions) {
      unsub();
    }
    _messageController.dispose();
    super.dispose();
  }

  Future<void> _loadMessagesAndSubscribe() async {
    try {
      final history = await _apiService.getMessages(widget.chat.id);
      if (!mounted) return;
      setState(() {
        _messages = history;
        _loading = false;
      });

      await _apiService.markChatAsRead(widget.chat.id);
      widget.wsService.sendRead(widget.chat.id);

      _subscriptions = widget.wsService.subscribeToChat(
        chatId: widget.chat.id,
        onMessage: _handleIncomingMessage,
        onTyping: _handleTypingEvent,
        onReceipt: _handleReadReceipt,
      );
    } catch (e) {
      if (!mounted) return;
      setState(() => _loading = false);
      ScaffoldMessenger.of(context).showSnackBar(
        SnackBar(content: Text(e.toString())),
      );
    }
  }

  void _handleIncomingMessage(MessageModel incoming) {
    if (!mounted) return;
    setState(() {
      final idx = _messages.indexWhere((m) => m.id == incoming.id);
      if (idx >= 0) {
        _messages[idx] = incoming;
      } else {
        _messages.insert(0, incoming);
      }
    });

    if (incoming.senderId != widget.currentUser.id) {
      widget.wsService.sendRead(widget.chat.id);
    }
  }

  void _handleTypingEvent(TypingEventModel event) {
    if (!mounted || event.userId == widget.currentUser.id) return;
    setState(() {
      _typingUser = event.typing ? event.userName : null;
    });
  }

  void _handleReadReceipt(ReadReceiptEventModel receipt) {
    if (!mounted || receipt.readerId == widget.currentUser.id) return;
    setState(() {
      _messages = _messages.map((m) {
        if (m.senderId == widget.currentUser.id && m.status != 'READ') {
          return m.copyWith(status: 'READ');
        }
        return m;
      }).toList();
    });
  }

  Future<void> _sendMessage() async {
    final text = _messageController.text.trim();
    if (text.isEmpty) return;

    _messageController.clear();
    widget.wsService.sendTyping(widget.chat.id, false);

    if (widget.wsService.isConnected) {
      widget.wsService.sendMessage(widget.chat.id, text);
    } else {
      try {
        final sent = await _apiService.sendMessage(widget.chat.id, text);
        _handleIncomingMessage(sent);
      } catch (e) {
        if (!mounted) return;
        ScaffoldMessenger.of(context).showSnackBar(
          SnackBar(content: Text(e.toString())),
        );
      }
    }
  }

  void _onTextChanged(String value) {
    widget.wsService.sendTyping(widget.chat.id, value.trim().isNotEmpty);
    _typingTimer?.cancel();
    _typingTimer = Timer(const Duration(seconds: 2), () {
      widget.wsService.sendTyping(widget.chat.id, false);
    });
  }

  Future<void> _deleteMessage(MessageModel msg) async {
    if (msg.senderId != widget.currentUser.id || msg.deleted) return;
    try {
      final updated = await _apiService.deleteMessage(msg.id);
      _handleIncomingMessage(updated);
    } catch (e) {
      if (!mounted) return;
      ScaffoldMessenger.of(context).showSnackBar(
        SnackBar(content: Text(e.toString())),
      );
    }
  }

  @override
  Widget build(BuildContext context) {
    final title = widget.chat.displayTitle(widget.currentUser.id);
    final other = widget.chat.otherParticipant(widget.currentUser.id);

    String? subtitle;
    if (_typingUser != null) {
      subtitle = widget.chat.group ? '$_typingUser is typing...' : 'typing...';
    } else if (other != null && other.online) {
      subtitle = 'online';
    } else if (widget.chat.group) {
      subtitle = '${widget.chat.participants.length} participants';
    }

    return Scaffold(
      backgroundColor: const Color(0xFF0B141A),
      appBar: AppBar(
        backgroundColor: const Color(0xFF202C33),
        iconTheme: const IconThemeData(color: Colors.white),
        title: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Text(
              title,
              style: const TextStyle(color: Colors.white, fontSize: 17),
            ),
            if (subtitle != null)
              Text(
                subtitle,
                style: TextStyle(
                  color: _typingUser != null
                      ? const Color(0xFF25D366)
                      : const Color(0xFF8696A0),
                  fontSize: 12,
                ),
              ),
          ],
        ),
      ),
      body: Column(
        children: [
          Expanded(
            child: _loading
                ? const Center(
                    child: CircularProgressIndicator(color: Color(0xFF00A884)),
                  )
                : ListView.builder(
                    reverse: true,
                    padding: const EdgeInsets.symmetric(
                      horizontal: 12,
                      vertical: 8,
                    ),
                    itemCount: _messages.length,
                    itemBuilder: (context, index) {
                      final msg = _messages[index];
                      final isMine = msg.senderId == widget.currentUser.id;
                      return GestureDetector(
                        onLongPress: isMine ? () => _deleteMessage(msg) : null,
                        child: Align(
                          alignment: isMine
                              ? Alignment.centerRight
                              : Alignment.centerLeft,
                          child: Container(
                            margin: const EdgeInsets.symmetric(vertical: 4),
                            padding: const EdgeInsets.symmetric(
                              horizontal: 12,
                              vertical: 8,
                            ),
                            constraints: BoxConstraints(
                              maxWidth:
                                  MediaQuery.of(context).size.width * 0.75,
                            ),
                            decoration: BoxDecoration(
                              color: isMine
                                  ? const Color(0xFF005C4B)
                                  : const Color(0xFF202C33),
                              borderRadius: BorderRadius.circular(12),
                            ),
                            child: Column(
                              crossAxisAlignment: CrossAxisAlignment.start,
                              children: [
                                if (widget.chat.group && !isMine)
                                  Padding(
                                    padding: const EdgeInsets.only(bottom: 2),
                                    child: Text(
                                      msg.senderName,
                                      style: const TextStyle(
                                        color: Color(0xFF25D366),
                                        fontSize: 12,
                                        fontWeight: FontWeight.w600,
                                      ),
                                    ),
                                  ),
                                Text(
                                  msg.deleted
                                      ? 'This message was deleted'
                                      : (msg.content ?? '[${msg.messageType}]'),
                                  style: TextStyle(
                                    color: msg.deleted
                                        ? const Color(0xFF8696A0)
                                        : Colors.white,
                                    fontStyle: msg.deleted
                                        ? FontStyle.italic
                                        : FontStyle.normal,
                                    fontSize: 15,
                                  ),
                                ),
                                if (isMine && !msg.deleted) ...[
                                  const SizedBox(height: 2),
                                  Row(
                                    mainAxisSize: MainAxisSize.min,
                                    children: [
                                      Icon(
                                        msg.status == 'SENT'
                                            ? Icons.done
                                            : Icons.done_all,
                                        size: 15,
                                        color: msg.status == 'READ'
                                            ? const Color(0xFF53BDEB)
                                            : const Color(0xFF8696A0),
                                      ),
                                    ],
                                  ),
                                ],
                              ],
                            ),
                          ),
                        ),
                      );
                    },
                  ),
          ),
          SafeArea(
            child: Padding(
              padding: const EdgeInsets.all(8),
              child: Row(
                children: [
                  Expanded(
                    child: TextField(
                      controller: _messageController,
                      onChanged: _onTextChanged,
                      style: const TextStyle(color: Colors.white),
                      decoration: InputDecoration(
                        hintText: 'Message',
                        hintStyle: const TextStyle(color: Color(0xFF8696A0)),
                        filled: true,
                        fillColor: const Color(0xFF202C33),
                        contentPadding: const EdgeInsets.symmetric(
                          horizontal: 16,
                          vertical: 10,
                        ),
                        border: OutlineInputBorder(
                          borderRadius: BorderRadius.circular(24),
                          borderSide: BorderSide.none,
                        ),
                      ),
                    ),
                  ),
                  const SizedBox(width: 8),
                  CircleAvatar(
                    backgroundColor: const Color(0xFF00A884),
                    child: IconButton(
                      icon: const Icon(Icons.send, color: Colors.white),
                      onPressed: _sendMessage,
                    ),
                  ),
                ],
              ),
            ),
          ),
        ],
      ),
    );
  }
}
