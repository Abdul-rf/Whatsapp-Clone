import 'package:flutter/material.dart';

import '../models/models.dart';
import '../services/api_service.dart';
import '../services/auth_storage.dart';
import '../services/ws_service.dart';
import 'chat_detail_screen.dart';
import 'welcome_page.dart';

class ChatsScreen extends StatefulWidget {
  final UserModel currentUser;

  const ChatsScreen({super.key, required this.currentUser});

  @override
  State<ChatsScreen> createState() => _ChatsScreenState();
}

class _ChatsScreenState extends State<ChatsScreen> {
  final ApiService _apiService = ApiService();
  final WsService _wsService = WsService();

  List<ChatModel> _chats = [];
  bool _loading = true;

  @override
  void initState() {
    super.initState();
    _initSession();
  }

  @override
  void dispose() {
    _wsService.disconnect();
    super.dispose();
  }

  Future<void> _initSession() async {
    await _wsService.connect();
    await _refreshChats();
  }

  Future<void> _refreshChats() async {
    try {
      final chats = await _apiService.getChats();
      if (!mounted) return;
      setState(() {
        _chats = chats;
        _loading = false;
      });
    } catch (e) {
      if (!mounted) return;
      setState(() => _loading = false);
      ScaffoldMessenger.of(context).showSnackBar(
        SnackBar(content: Text(e.toString())),
      );
    }
  }

  Future<void> _logout() async {
    _wsService.disconnect();
    await AuthStorage.clearToken();
    if (!mounted) return;
    Navigator.pushAndRemoveUntil(
      context,
      MaterialPageRoute(builder: (_) => const WelcomePage()),
      (route) => false,
    );
  }

  Future<void> _openNewChatDialog() async {
    final searchController = TextEditingController();
    List<UserModel> results = [];

    await showModalBottomSheet(
      context: context,
      backgroundColor: const Color(0xFF202C33),
      isScrollControlled: true,
      builder: (sheetContext) {
        return StatefulBuilder(
          builder: (context, setModalState) {
            return SizedBox(
              height: MediaQuery.of(context).size.height * 0.75,
              child: Padding(
                padding: const EdgeInsets.all(16),
                child: Column(
                  children: [
                  const Text(
                    'Start New Chat',
                    style: TextStyle(
                      color: Colors.white,
                      fontSize: 18,
                      fontWeight: FontWeight.w600,
                    ),
                  ),
                  const SizedBox(height: 12),
                  TextField(
                    controller: searchController,
                    style: const TextStyle(color: Colors.white),
                    decoration: InputDecoration(
                      hintText: 'Search by name or phone...',
                      hintStyle: const TextStyle(color: Color(0xFF8696A0)),
                      prefixIcon: const Icon(Icons.search, color: Colors.white70),
                      filled: true,
                      fillColor: const Color(0xFF111B21),
                      border: OutlineInputBorder(
                        borderRadius: BorderRadius.circular(12),
                        borderSide: BorderSide.none,
                      ),
                    ),
                    onChanged: (query) async {
                      if (query.trim().isEmpty) {
                        setModalState(() => results = []);
                        return;
                      }
                      final users = await _apiService.searchUsers(query);
                      setModalState(() => results = users);
                    },
                  ),
                  const SizedBox(height: 12),
                  Expanded(
                    child: ListView.builder(
                      itemCount: results.length,
                      itemBuilder: (context, index) {
                        final user = results[index];
                        return ListTile(
                          leading: CircleAvatar(
                            backgroundColor: const Color(0xFF00A884),
                            child: Text(
                              user.name.isNotEmpty
                                  ? user.name[0].toUpperCase()
                                  : '?',
                              style: const TextStyle(color: Colors.white),
                            ),
                          ),
                          title: Text(
                            user.name,
                            style: const TextStyle(color: Colors.white),
                          ),
                          subtitle: Text(
                            user.phone,
                            style: const TextStyle(color: Color(0xFF8696A0)),
                          ),
                          onTap: () async {
                            Navigator.pop(sheetContext);
                            final chat = await _apiService
                                .createOrGetPrivateChat(user.id);
                            if (!mounted) return;
                            await Navigator.push(
                              this.context,
                              MaterialPageRoute(
                                builder: (_) => ChatDetailScreen(
                                  chat: chat,
                                  currentUser: widget.currentUser,
                                  wsService: _wsService,
                                ),
                              ),
                            );
                            _refreshChats();
                          },
                        );
                      },
                    ),
                  ),
                ],
                ),
              ),
            );
          },
        );
      },
    );
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      backgroundColor: const Color(0xFF111B21),
      appBar: AppBar(
        backgroundColor: const Color(0xFF202C33),
        title: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            const Text(
              'WhatsApp',
              style: TextStyle(color: Colors.white, fontWeight: FontWeight.w600),
            ),
            Text(
              widget.currentUser.name,
              style: const TextStyle(color: Color(0xFF8696A0), fontSize: 12),
            ),
          ],
        ),
        actions: [
          IconButton(
            icon: const Icon(Icons.refresh, color: Colors.white),
            onPressed: _refreshChats,
          ),
          IconButton(
            icon: const Icon(Icons.logout, color: Colors.white),
            onPressed: _logout,
          ),
        ],
      ),
      body: _loading
          ? const Center(
              child: CircularProgressIndicator(color: Color(0xFF00A884)),
            )
          : _chats.isEmpty
              ? const Center(
                  child: Text(
                    'No chats yet. Tap + to message someone!',
                    style: TextStyle(color: Color(0xFF8696A0)),
                  ),
                )
              : RefreshIndicator(
                  onRefresh: _refreshChats,
                  child: ListView.builder(
                    itemCount: _chats.length,
                    itemBuilder: (context, index) {
                      final chat = _chats[index];
                      final title = chat.displayTitle(widget.currentUser.id);
                      final lastMsg = chat.lastMessage;
                      final subtitle = lastMsg == null
                          ? 'No messages yet'
                          : (lastMsg.deleted
                              ? 'This message was deleted'
                              : (lastMsg.content ?? '[${lastMsg.messageType}]'));

                      return ListTile(
                        leading: CircleAvatar(
                          backgroundColor: const Color(0xFF00A884),
                          child: Icon(
                            chat.group ? Icons.group : Icons.person,
                            color: Colors.white,
                          ),
                        ),
                        title: Text(
                          title,
                          style: const TextStyle(
                            color: Colors.white,
                            fontWeight: FontWeight.w600,
                          ),
                        ),
                        subtitle: Text(
                          subtitle,
                          maxLines: 1,
                          overflow: TextOverflow.ellipsis,
                          style: const TextStyle(color: Color(0xFF8696A0)),
                        ),
                        trailing: chat.unreadCount > 0
                            ? CircleAvatar(
                                radius: 11,
                                backgroundColor: const Color(0xFF25D366),
                                child: Text(
                                  '${chat.unreadCount}',
                                  style: const TextStyle(
                                    color: Colors.black,
                                    fontSize: 11,
                                    fontWeight: FontWeight.bold,
                                  ),
                                ),
                              )
                            : null,
                        onTap: () async {
                          await Navigator.push(
                            context,
                            MaterialPageRoute(
                              builder: (_) => ChatDetailScreen(
                                chat: chat,
                                currentUser: widget.currentUser,
                                wsService: _wsService,
                              ),
                            ),
                          );
                          _refreshChats();
                        },
                      );
                    },
                  ),
                ),
      floatingActionButton: FloatingActionButton(
        backgroundColor: const Color(0xFF00A884),
        onPressed: _openNewChatDialog,
        child: const Icon(Icons.chat, color: Colors.white),
      ),
    );
  }
}
