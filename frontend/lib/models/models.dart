class UserModel {
  final int id;
  final String name;
  final String email;
  final String phone;
  final String? about;
  final String? profilePictureUrl;
  final bool online;
  final DateTime? lastSeen;

  UserModel({
    required this.id,
    required this.name,
    required this.email,
    required this.phone,
    this.about,
    this.profilePictureUrl,
    this.online = false,
    this.lastSeen,
  });

  factory UserModel.fromJson(Map<String, dynamic> json) {
    return UserModel(
      id: (json['id'] as num).toInt(),
      name: (json['name'] ?? '') as String,
      email: (json['email'] ?? '') as String,
      phone: (json['phone'] ?? '') as String,
      about: json['about'] as String?,
      profilePictureUrl: json['profilePictureUrl'] as String?,
      online: (json['online'] ?? false) as bool,
      lastSeen: json['lastSeen'] != null
          ? DateTime.tryParse(json['lastSeen'] as String)
          : null,
    );
  }
}

class ChatParticipantModel {
  final int userId;
  final String name;
  final String phone;
  final String? about;
  final String? profilePictureUrl;
  final bool online;
  final String role;

  ChatParticipantModel({
    required this.userId,
    required this.name,
    required this.phone,
    this.about,
    this.profilePictureUrl,
    this.online = false,
    this.role = 'MEMBER',
  });

  factory ChatParticipantModel.fromJson(Map<String, dynamic> json) {
    return ChatParticipantModel(
      userId: (json['userId'] as num).toInt(),
      name: (json['name'] ?? '') as String,
      phone: (json['phone'] ?? '') as String,
      about: json['about'] as String?,
      profilePictureUrl: json['profilePictureUrl'] as String?,
      online: (json['online'] ?? false) as bool,
      role: (json['role'] ?? 'MEMBER') as String,
    );
  }
}

class MessageModel {
  final int id;
  final int chatId;
  final int senderId;
  final String senderName;
  final String? content;
  final String messageType;
  final String? mediaUrl;
  final int? replyToMessageId;
  final String status;
  final bool deleted;
  final DateTime? createdAt;

  MessageModel({
    required this.id,
    required this.chatId,
    required this.senderId,
    required this.senderName,
    this.content,
    this.messageType = 'TEXT',
    this.mediaUrl,
    this.replyToMessageId,
    this.status = 'SENT',
    this.deleted = false,
    this.createdAt,
  });

  factory MessageModel.fromJson(Map<String, dynamic> json) {
    return MessageModel(
      id: (json['id'] as num).toInt(),
      chatId: (json['chatId'] as num).toInt(),
      senderId: (json['senderId'] as num).toInt(),
      senderName: (json['senderName'] ?? '') as String,
      content: json['content'] as String?,
      messageType: (json['messageType'] ?? 'TEXT') as String,
      mediaUrl: json['mediaUrl'] as String?,
      replyToMessageId: (json['replyToMessageId'] as num?)?.toInt(),
      status: (json['status'] ?? 'SENT') as String,
      deleted: (json['deleted'] ?? false) as bool,
      createdAt: json['createdAt'] != null
          ? DateTime.tryParse(json['createdAt'] as String)
          : null,
    );
  }

  MessageModel copyWith({String? status, bool? deleted, String? content}) {
    return MessageModel(
      id: id,
      chatId: chatId,
      senderId: senderId,
      senderName: senderName,
      content: content ?? this.content,
      messageType: messageType,
      mediaUrl: mediaUrl,
      replyToMessageId: replyToMessageId,
      status: status ?? this.status,
      deleted: deleted ?? this.deleted,
      createdAt: createdAt,
    );
  }
}

class ChatModel {
  final int id;
  final String? chatName;
  final String? chatImageUrl;
  final bool group;
  final int createdById;
  final DateTime? updatedAt;
  final MessageModel? lastMessage;
  final int unreadCount;
  final List<ChatParticipantModel> participants;

  ChatModel({
    required this.id,
    this.chatName,
    this.chatImageUrl,
    required this.group,
    required this.createdById,
    this.updatedAt,
    this.lastMessage,
    this.unreadCount = 0,
    required this.participants,
  });

  factory ChatModel.fromJson(Map<String, dynamic> json) {
    final rawParticipants = (json['participants'] as List<dynamic>? ?? []);
    return ChatModel(
      id: (json['id'] as num).toInt(),
      chatName: json['chatName'] as String?,
      chatImageUrl: json['chatImageUrl'] as String?,
      group: (json['group'] ?? false) as bool,
      createdById: (json['createdById'] as num).toInt(),
      updatedAt: json['updatedAt'] != null
          ? DateTime.tryParse(json['updatedAt'] as String)
          : null,
      lastMessage: json['lastMessage'] != null
          ? MessageModel.fromJson(json['lastMessage'] as Map<String, dynamic>)
          : null,
      unreadCount: (json['unreadCount'] as num?)?.toInt() ?? 0,
      participants: rawParticipants
          .map((e) => ChatParticipantModel.fromJson(e as Map<String, dynamic>))
          .toList(),
    );
  }

  String displayTitle(int currentUserId) {
    if (group && chatName != null && chatName!.isNotEmpty) {
      return chatName!;
    }
    final other = otherParticipant(currentUserId);
    return other?.name ?? 'Chat';
  }

  ChatParticipantModel? otherParticipant(int currentUserId) {
    if (group) return null;
    for (final p in participants) {
      if (p.userId != currentUserId) return p;
    }
    return participants.isNotEmpty ? participants.first : null;
  }
}

class TypingEventModel {
  final int chatId;
  final int userId;
  final String userName;
  final bool typing;

  TypingEventModel({
    required this.chatId,
    required this.userId,
    required this.userName,
    required this.typing,
  });

  factory TypingEventModel.fromJson(Map<String, dynamic> json) {
    return TypingEventModel(
      chatId: (json['chatId'] as num).toInt(),
      userId: (json['userId'] as num).toInt(),
      userName: (json['userName'] ?? '') as String,
      typing: (json['typing'] ?? false) as bool,
    );
  }
}

class ReadReceiptEventModel {
  final int chatId;
  final int readerId;
  final int updatedCount;

  ReadReceiptEventModel({
    required this.chatId,
    required this.readerId,
    required this.updatedCount,
  });

  factory ReadReceiptEventModel.fromJson(Map<String, dynamic> json) {
    return ReadReceiptEventModel(
      chatId: (json['chatId'] as num).toInt(),
      readerId: (json['readerId'] as num).toInt(),
      updatedCount: (json['updatedCount'] as num?)?.toInt() ?? 0,
    );
  }
}
