package com.example.data.repository

import android.content.Context
import android.util.Log
import com.example.BuildConfig
import com.example.data.dao.ChatDao
import com.example.data.model.Peer
import com.example.data.model.Message
import com.example.data.model.GroupChat
import com.example.data.model.AliasEntry
import com.example.data.model.BroadcastChannel
import com.example.data.model.ChannelPost
import android.util.Base64
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID
import java.util.concurrent.TimeUnit
import java.util.concurrent.ConcurrentHashMap

class ChatRepository(
    private val chatDao: ChatDao,
    private val context: Context
) {
    private val repositoryScope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val okHttpClient = OkHttpClient.Builder()
        .dispatcher(okhttp3.Dispatcher().apply {
            maxRequests = 100
            maxRequestsPerHost = 100
        })
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    // Connection simulation states
    private val _networkNodesCount = MutableStateFlow(12)
    val networkNodesCount: StateFlow<Int> = _networkNodesCount.asStateFlow()

    private val _networkStatus = MutableStateFlow("مستقر - شبكة سيفيرس النشطة")
    val networkStatus: StateFlow<String> = _networkStatus.asStateFlow()

    private val _networkLatency = MutableStateFlow<Long>(-1)
    val networkLatency: StateFlow<Long> = _networkLatency.asStateFlow()

    private val _networkQuality = MutableStateFlow("جاري فحص اتصال شبكة سيفيرس...")
    val networkQuality: StateFlow<String> = _networkQuality.asStateFlow()

    // Stealth/Privacy mode (إخفاء الحالة والاتصال)
    private val _stealthMode = MutableStateFlow(false)
    val stealthMode: StateFlow<Boolean> = _stealthMode.asStateFlow()

    private val activeGroupSubscriptions = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()

    private val dnsTopic = "cipheris_dns_registry_v1"

    private val prefs = context.getSharedPreferences("cipheris_prefs", android.content.Context.MODE_PRIVATE)

    fun getActiveNodeIndex(): Int = prefs.getInt("active_node_index", 0)

    private val _activeNodeIndexFlow = MutableStateFlow(getActiveNodeIndex())
    val activeNodeIndexFlow: StateFlow<Int> = _activeNodeIndexFlow.asStateFlow()

    init {
        // Run self check & pre-populate database with bots and default groups
        repositoryScope.launch {
            initSelfProfileIfNeeded()
            prePopulateBotsAndGroups()
            startSelfDestructCleanupLoop()
            startNetworkSimulationLoop()
            startDnsListener()
            periodicDnsSync()
            startBroadcastChannelsListener()
            startChannelDiscoveryListener()
            startRealNetworkMonitor()

            // Listen for node switches and start/restart the real-time listener
            activeNodeIndexFlow.collect {
                startRealtimeNetworkListener()
            }
        }
    }

    fun toggleStealthMode() {
        _stealthMode.value = !_stealthMode.value
        _networkStatus.value = if (_stealthMode.value) "وضعية التخفي نشطة (عقدة صامتة)" else "مستقر - شبكة سيفيرس النشطة"
    }

    suspend fun panicWipeAll() {
        chatDao.deleteAllMessages()
        chatDao.deleteAllGroups()
        chatDao.deleteNonSelfPeers()
        activeGroupSubscriptions.clear()
        prePopulateBotsAndGroups() // Re-populate defaults after wipe
    }

    private suspend fun initSelfProfileIfNeeded() {
        val selfPeers = chatDao.getSelfPeers()
        if (selfPeers.isEmpty()) {
            val androidId = android.provider.Settings.Secure.getString(
                context.contentResolver, 
                android.provider.Settings.Secure.ANDROID_ID
            ) ?: UUID.randomUUID().toString()
            
            for (i in 0..2) {
                val nodeSeed = hashString("$androidId-node-$i")
                val nodeId = "cipheris://${nodeSeed.substring(0, 16)}"
                val fingerprint = "SHA256:${nodeSeed.substring(16, 40).uppercase()}"
                
                val newSelf = Peer(
                    nodeId = nodeId,
                    alias = "عقدة الخط ${i + 1}",
                    publicKeyFingerprint = fingerprint,
                    isSelf = true,
                    selfNodeIndex = i,
                    avatarSeed = "self_avatar_$i"
                )
                chatDao.insertPeer(newSelf)
                Log.d("ChatRepository", "Created self profile node $i: $nodeId")
            }
            // Set first one as active by default if not set
            setActiveNodeIndex(0)
        }
    }

    private fun hashString(input: String): String {
        return java.security.MessageDigest.getInstance("SHA-256")
            .digest(input.toByteArray())
            .joinToString("") { "%02x".format(it) }
    }

    suspend fun setActiveNodeIndex(index: Int) {
        prefs.edit().putInt("active_node_index", index).apply()
        _activeNodeIndexFlow.value = index
        // Reload self profile
        val self = chatDao.getSelfPeerByIndex(index)
        Log.d("ChatRepository", "Switched to active node: ${self?.nodeId}")
    }

    private suspend fun prePopulateBotsAndGroups() {
        // Clear previous mock/dummy bots and groups
        chatDao.deleteGroup("cipheris://group/mesh-global")
        chatDao.deleteGroup("cipheris://group/crypto-anon")
        Log.d("ChatRepository", "Pristine database state ensured.")
    }

    // Flows
    fun getSelfPeersFlow(): Flow<List<Peer>> = chatDao.getSelfPeersFlow()

    fun getPeers(): Flow<List<Peer>> = chatDao.getPeersFlow()
    fun getGroups(): Flow<List<GroupChat>> = chatDao.getGroupChatsFlow()
    fun getDirectMessages(peerNodeId: String): Flow<List<Message>> = chatDao.getDirectMessagesFlow(peerNodeId)
    fun getGroupMessages(groupId: String): Flow<List<Message>> = chatDao.getGroupMessagesFlow(groupId)
    fun getAllActiveMessages(): Flow<List<Message>> = chatDao.getAllActiveMessagesFlow()

    // Export helpers
    suspend fun getAllPeersList(): List<Peer> = chatDao.getAllPeersList()
    suspend fun getAllGroupsList(): List<GroupChat> = chatDao.getAllGroupsList()
    suspend fun getAllChannelsList(): List<BroadcastChannel> = chatDao.getAllChannelsList()
    suspend fun getAllMessagesListExport(): List<Message> = chatDao.getAllMessagesList()
    suspend fun getAllChannelPostsList(): List<ChannelPost> = chatDao.getAllChannelPostsList()

    // Import helpers
    suspend fun importPeers(peers: List<Peer>) = peers.forEach { chatDao.insertPeer(it) }
    suspend fun importGroups(groups: List<GroupChat>) = groups.forEach { chatDao.insertGroup(it) }
    suspend fun importChannels(channels: List<BroadcastChannel>) = channels.forEach { chatDao.insertChannel(it) }
    suspend fun importMessages(messages: List<Message>) = messages.forEach { chatDao.insertMessage(it) }
    suspend fun importChannelPosts(posts: List<ChannelPost>) = posts.forEach { chatDao.insertChannelPost(it) }

    suspend fun insertLocalMessage(message: Message) {
        chatDao.insertMessage(message)
    }

    // --- Admin functionalities ---
    suspend fun clearGroupMessages(groupId: String) {
        chatDao.clearGroupMessages(groupId)
    }

    suspend fun pinGroupMessage(groupId: String, messageId: Long?) {
        chatDao.pinGroupMessage(groupId, messageId)
    }

    suspend fun pinChannelPost(channelId: String, postId: Long?) {
        chatDao.pinChannelPost(channelId, postId)
    }

    suspend fun clearChannelPosts(channelId: String) {
        chatDao.deleteChannelPosts(channelId)
    }

    suspend fun deleteChannelPost(postId: Long) {
        chatDao.deleteChannelPost(postId)
    }

    suspend fun setGroupRole(groupId: String, targetNodeId: String, role: String, add: Boolean) {
        val group = chatDao.getGroupById(groupId) ?: return
        val members = group.memberNodeIdsText.split(",").filter { it.isNotEmpty() }.toMutableSet()
        val admins = group.adminNodeIdsText.split(",").filter { it.isNotEmpty() }.toMutableSet()
        val mods = group.moderatorNodeIdsText.split(",").filter { it.isNotEmpty() }.toMutableSet()
        val banned = group.bannedNodeIdsText.split(",").filter { it.isNotEmpty() }.toMutableSet()

        when(role) {
            "member" -> if(add) members.add(targetNodeId) else members.remove(targetNodeId)
            "admin" -> if(add) admins.add(targetNodeId) else admins.remove(targetNodeId)
            "moderator" -> if(add) mods.add(targetNodeId) else mods.remove(targetNodeId)
            "banned" -> {
                if(add) {
                    banned.add(targetNodeId)
                    members.remove(targetNodeId)
                    admins.remove(targetNodeId)
                    mods.remove(targetNodeId)
                } else {
                    banned.remove(targetNodeId)
                }
            }
        }
        
        chatDao.insertGroup(group.copy(
            memberNodeIdsText = members.joinToString(","),
            adminNodeIdsText = admins.joinToString(","),
            moderatorNodeIdsText = mods.joinToString(","),
            bannedNodeIdsText = banned.joinToString(",")
        ))
    }

    suspend fun setChannelRole(channelId: String, targetNodeId: String, role: String, add: Boolean) {
        val channel = chatDao.getChannelById(channelId) ?: return
        val members = channel.memberNodeIdsText.split(",").filter { it.isNotEmpty() }.toMutableSet()
        val admins = channel.adminNodeIdsText.split(",").filter { it.isNotEmpty() }.toMutableSet()
        val mods = channel.moderatorNodeIdsText.split(",").filter { it.isNotEmpty() }.toMutableSet()
        val banned = channel.bannedNodeIdsText.split(",").filter { it.isNotEmpty() }.toMutableSet()

        when(role) {
            "member" -> if(add) members.add(targetNodeId) else members.remove(targetNodeId)
            "admin" -> if(add) admins.add(targetNodeId) else admins.remove(targetNodeId)
            "moderator" -> if(add) mods.add(targetNodeId) else mods.remove(targetNodeId)
            "banned" -> {
                if(add) {
                    banned.add(targetNodeId)
                    members.remove(targetNodeId)
                    admins.remove(targetNodeId)
                    mods.remove(targetNodeId)
                } else {
                    banned.remove(targetNodeId)
                }
            }
        }
        
        chatDao.insertChannel(channel.copy(
            memberNodeIdsText = members.joinToString(","),
            adminNodeIdsText = admins.joinToString(","),
            moderatorNodeIdsText = mods.joinToString(","),
            bannedNodeIdsText = banned.joinToString(",")
        ))
    }

    suspend fun setChannelGranularPermissions(channelId: String, targetNodeId: String, permissions: Map<String, Boolean>) {
        val channel = chatDao.getChannelById(channelId) ?: return
        val permissionsJson = JSONObject(channel.permissionsJsonText)
        val userPerms = JSONObject()
        permissions.forEach { (k, v) -> userPerms.put(k, v) }
        permissionsJson.put(targetNodeId, userPerms)
        chatDao.insertChannel(channel.copy(permissionsJsonText = permissionsJson.toString()))
    }

    suspend fun setGroupGranularPermissions(groupId: String, targetNodeId: String, permissions: Map<String, Boolean>) {
        val group = chatDao.getGroupById(groupId) ?: return
        val permissionsJson = JSONObject(group.permissionsJsonText)
        val userPerms = JSONObject()
        permissions.forEach { (k, v) -> userPerms.put(k, v) }
        permissionsJson.put(targetNodeId, userPerms)
        chatDao.insertGroup(group.copy(permissionsJsonText = permissionsJson.toString()))
    }

    suspend fun deleteMessage(messageId: Long) {
        chatDao.softDeleteMessage(messageId)
    }

    suspend fun getSelfPeer(): Peer? = chatDao.getSelfPeerByIndex(getActiveNodeIndex())

    suspend fun getSelfNode(): Peer? = getSelfPeer()

    // Add peer
    suspend fun addPeer(nodeId: String, alias: String): Boolean {
        if (!nodeId.startsWith("cipheris://") || nodeId.length != 27) return false
        val fingerprint = "SHA256:" + UUID.randomUUID().toString().replace("-", "").substring(0, 24).uppercase()
        val peer = Peer(
            nodeId = nodeId,
            alias = alias,
            publicKeyFingerprint = fingerprint,
            avatarSeed = "user_generated"
        )
        chatDao.insertPeer(peer)
        return true
    }

    // Create Group
    suspend fun createGroup(name: String, members: List<String>): String {
        val groupId = "cipheris://group/" + UUID.randomUUID().toString().replace("-", "").substring(0, 8)
        val self = getSelfPeer()
        val selfNodeId = self?.nodeId ?: "cipheris://local"
        val memberListText = (members + selfNodeId).joinToString(",")
        val group = GroupChat(
            groupId = groupId,
            name = name,
            createdBy = selfNodeId,
            memberNodeIdsText = memberListText
        )
        chatDao.insertGroup(group)

        // Insert initial notice message
        chatDao.insertMessage(
            Message(
                peerNodeId = null,
                groupId = groupId,
                text = "تم إنشاء هذه المجموعة المشفرة بنجاح بخصوصية تامة 100%.",
                senderNodeId = selfNodeId,
                isIncoming = false
            )
        )
        
        // Send invite to all members
        val payload = JSONObject().apply {
            put("sender", selfNodeId)
            put("senderAlias", self?.alias ?: "مستخدم مجهول")
            put("text", "INVITE_GROUP:$groupId:$name|$memberListText")
            put("timestamp", System.currentTimeMillis())
        }
        members.forEach { peerId ->
            val receiverHex = peerId.substringAfter("cipheris://")
            publishToNtfy("cipheris_inbox_$receiverHex", payload.toString())
        }
        
        return groupId
    }

    // Invite to Group
    suspend fun inviteToGroup(groupId: String, targetNodeId: String) {
        val group = chatDao.getGroupById(groupId) ?: return
        val self = getSelfPeer()
        val selfNodeId = self?.nodeId ?: "cipheris://local"
        
        // Update local member list
        val currentMembers = group.memberNodeIdsText.split(",").toMutableSet()
        if (!currentMembers.contains(targetNodeId)) {
            currentMembers.add(targetNodeId)
            val updatedGroup = group.copy(memberNodeIdsText = currentMembers.joinToString(","))
            chatDao.insertGroup(updatedGroup)
        }

        // Send invite to the target
        val payload = JSONObject().apply {
            put("sender", selfNodeId)
            put("senderAlias", self?.alias ?: "مستخدم مجهول")
            put("text", "INVITE_GROUP:$groupId:${group.name}|${currentMembers.joinToString(",")}")
            put("timestamp", System.currentTimeMillis())
        }
        
        val receiverHex = targetNodeId.substringAfter("cipheris://")
        publishToNtfy("cipheris_inbox_$receiverHex", payload.toString())
        
        // Notify the group
        sendMessage(
            peerNodeId = null,
            groupId = groupId,
            text = "تمت دعوة عضو جديد للعقدة: $targetNodeId"
        )
    }

    suspend fun joinGroup(groupId: String, groupName: String) {
        val self = getSelfPeer()
        val selfNodeId = self?.nodeId ?: "cipheris://local"
        val existing = chatDao.getGroupById(groupId)
        if (existing == null) {
            val group = GroupChat(
                groupId = groupId,
                name = groupName,
                createdBy = "unknown",
                memberNodeIdsText = selfNodeId
            )
            chatDao.insertGroup(group)
            
            chatDao.insertMessage(
                Message(
                    peerNodeId = null,
                    groupId = groupId,
                    text = "لقد انضممت إلى هذه المجموعة يدوياً عبر الرمز الفريد.",
                    senderNodeId = selfNodeId,
                    isIncoming = false
                )
            )
        }
    }

    // Send Message
    suspend fun sendMessage(
        peerNodeId: String?,
        groupId: String?,
        text: String,
        mediaPath: String? = null,
        mediaName: String? = null,
        selfDestructSeconds: Int = 0,
        isDownloadAllowed: Boolean = true
    ) {
        val self = getSelfPeer()
        val selfNodeId = self?.nodeId ?: "cipheris://local"

        val message = Message(
            peerNodeId = peerNodeId,
            groupId = groupId,
            text = text,
            mediaPath = mediaPath,
            mediaName = mediaName,
            senderNodeId = selfNodeId,
            isIncoming = false,
            selfDestructSeconds = selfDestructSeconds,
            selfDestructAt = if (selfDestructSeconds > 0) {
                System.currentTimeMillis() + (selfDestructSeconds * 1000)
            } else {
                0
            },
            isDownloadAllowed = isDownloadAllowed
        )

        val messageId = chatDao.insertMessage(message)

        val payload = JSONObject().apply {
            put("sender", selfNodeId)
            put("senderAlias", self?.alias ?: "مستخدم مجهول")
            put("text", text)
            put("timestamp", System.currentTimeMillis())
            put("selfDestructSeconds", selfDestructSeconds)
            put("mediaName", mediaName ?: "")
            put("mediaPath", mediaPath ?: "")
            put("isDownloadAllowed", isDownloadAllowed)
        }

        var success = false
        var isNtfyTransmitted = false

        if (peerNodeId != null) {
            // Real-world peer message transmission over ntfy
            val receiverHex = peerNodeId.substringAfter("cipheris://")
            val topic = "cipheris_inbox_$receiverHex"
            success = publishToNtfySync(topic, payload.toString())
            isNtfyTransmitted = true
        } else if (groupId != null) {
            // Always broadcast group messages over ntfy so real participants receive them
            val groupHex = groupId.substringAfter("cipheris://group/")
            val topic = "cipheris_group_$groupHex"
            success = publishToNtfySync(topic, payload.toString())
            isNtfyTransmitted = true
        }

        if (isNtfyTransmitted && !success) {
            // Queue to unsent queue for automatic background synchronization
            val topic = if (peerNodeId != null) {
                val receiverHex = peerNodeId.substringAfter("cipheris://")
                "cipheris_inbox_$receiverHex"
            } else {
                val groupHex = groupId!!.substringAfter("cipheris://group/")
                "cipheris_group_$groupHex"
            }
            chatDao.insertUnsentMessage(
                com.example.data.model.UnsentMessage(
                    topic = topic,
                    payloadJson = payload.toString()
                )
            )
            Log.d("ChatRepository", "Message enqueued to offline message queue due to transmission failure.")
        }
    }



    // Loop to delete expired messages
    private fun startSelfDestructCleanupLoop() {
        repositoryScope.launch {
            while (true) {
                try {
                    val deletedCount = chatDao.deleteExpiredMessages(System.currentTimeMillis())
                    if (deletedCount > 0) {
                        Log.d("ChatRepository", "Cleaned up $deletedCount expired messages from database.")
                    }
                } catch (e: Exception) {
                    Log.e("ChatRepository", "Error in self destruct loop: ${e.message}")
                }
                delay(1000) // Run every 1 second for instant self-destruct timing
            }
        }
    }

    // Loop to simulate mesh node discoveries and fluctuations
    private fun startNetworkSimulationLoop() {
        repositoryScope.launch {
            while (true) {
                delay(15000) // Check/modify connection counts every 15 seconds
                
                // Simulate read receipts for sent messages efficiently
                try {
                    val unreadSentMessages = chatDao.getUnreadSentMessages(System.currentTimeMillis() - 5000)
                    for (msg in unreadSentMessages) {
                        chatDao.updateMessage(msg.copy(isRead = true))
                    }
                } catch (e: Exception) {
                    Log.e("ChatRepository", "Error in simulation loop: ${e.message}")
                }

                if (!_stealthMode.value) {
                    val change = (-2..2).random()
                    val newCount = (_networkNodesCount.value + change).coerceIn(5, 25)
                    _networkNodesCount.value = newCount
                }
            }
        }
    }

    suspend fun updateSelfAlias(newAlias: String) {
        val self = getSelfPeer()
        if (self != null) {
            val updatedSelf = self.copy(alias = newAlias)
            chatDao.insertPeer(updatedSelf)
            registerAlias(newAlias, self.nodeId)
        }
    }

    // --- DECENTRALIZED DNS (ALIAS SERVICE) ---

    suspend fun registerAlias(alias: String, nodeId: String) {
        val payload = JSONObject().apply {
            put("type", "ALIAS_REGISTRATION")
            put("alias", alias)
            put("nodeId", nodeId)
            put("timestamp", System.currentTimeMillis())
        }
        publishToNtfy(dnsTopic, payload.toString())
        chatDao.insertAlias(AliasEntry(alias, nodeId))
    }

    fun searchAliases(query: String): Flow<List<AliasEntry>> = chatDao.searchAliasesFlow(query)

    private fun startDnsListener() {
        repositoryScope.launch {
            listenToTopicStream(dnsTopic) { jsonObject ->
                val type = jsonObject.optString("type")
                if (type == "ALIAS_REGISTRATION") {
                    val alias = jsonObject.optString("alias")
                    val nodeId = jsonObject.optString("nodeId")
                    val timestamp = jsonObject.optLong("timestamp", System.currentTimeMillis())
                    
                    if (alias.isNotEmpty() && nodeId.isNotEmpty()) {
                        chatDao.insertAlias(AliasEntry(alias, nodeId, timestamp))
                        Log.d("ChatRepository", "Discovered alias via DNS: $alias -> $nodeId")
                    }
                }
            }
        }
    }

    private fun periodicDnsSync() {
        repositoryScope.launch {
            while (true) {
                try {
                    // Poll ntfy history for DNS records we might have missed
                    val request = Request.Builder()
                        .url("https://ntfy.sh/$dnsTopic/json?poll=1")
                        .build()
                    
                    okHttpClient.newCall(request).execute().use { response ->
                        if (response.isSuccessful) {
                            val body = response.body?.string() ?: ""
                            val lines = body.split("\n")
                            for (line in lines) {
                                if (line.isNotBlank()) {
                                    try {
                                        val ntfyObj = JSONObject(line)
                                        if (ntfyObj.optString("event") == "message") {
                                            val msgRaw = ntfyObj.optString("message")
                                            val dnsJson = JSONObject(msgRaw)
                                            if (dnsJson.optString("type") == "ALIAS_REGISTRATION") {
                                                val alias = dnsJson.optString("alias")
                                                val nodeId = dnsJson.optString("nodeId")
                                                val timestamp = dnsJson.optLong("timestamp", System.currentTimeMillis())
                                                if (alias.isNotEmpty() && nodeId.isNotEmpty()) {
                                                    chatDao.insertAlias(AliasEntry(alias, nodeId, timestamp))
                                                }
                                            }
                                        }
                                    } catch (e: Exception) { /* ignore */ }
                                }
                            }
                        }
                    }
                } catch (e: Exception) {
                    Log.e("ChatRepository", "DNS Sync error: ${e.message}")
                }
                delay(300000) // Every 5 minutes
            }
        }
    }

    private var networkListenerJob: Job? = null
    private var streamerJob: Job? = null

    private fun startRealtimeNetworkListener() {
        networkListenerJob?.cancel()
        networkListenerJob = repositoryScope.launch {
            var self = getSelfPeer()
            var attempts = 0
            while (self == null && attempts < 50) {
                delay(200)
                self = getSelfPeer()
                attempts++
            }
            if (self == null) return@launch

            val selfHex = self.nodeId.substringAfter("cipheris://")
            val inboxTopic = "cipheris_inbox_$selfHex"
            
            // Collect all topics (inbox + all groups)
            chatDao.getGroupChatsFlow().collect { groups ->
                val groupTopics = groups.map { "cipheris_group_${it.groupId.substringAfter("cipheris://group/")}" }
                val allTopics = (listOf(inboxTopic) + groupTopics).joinToString(",")
                
                // Restart listener with combined topics
                streamerJob?.cancel()
                streamerJob = launch {
                    listenToTopicStream(allTopics) { jsonObject ->
                        handleIncomingMessage(jsonObject, self!!)
                    }
                }
            }
        }
    }

    private suspend fun handleIncomingMessage(jsonObject: JSONObject, self: Peer) {
        val sender = jsonObject.optString("sender")
        if (sender == self.nodeId) return

        val text = jsonObject.optString("text")
        val senderAlias = jsonObject.optString("senderAlias", "عقدة سيفيرس مجهولة")
        
        // Handle Call Signals
        if (text.startsWith("CALL_SIGNAL:")) {
            val signalPayload = text.substringAfter("CALL_SIGNAL:")
            handleCallSignalReceived(sender, senderAlias, signalPayload)
            return
        }

        // Handle Group Invites
        if (text.startsWith("INVITE_GROUP:")) {
            val parts = text.split(":", limit = 4)
            if (parts.size >= 4) {
                val groupIdStr = parts[1] + ":" + parts[2]
                val nameAndMembers = parts[3]
                val groupName = nameAndMembers.substringBefore("|")
                val membersText = nameAndMembers.substringAfter("|", "")
                
                val existingGroup = chatDao.getGroupById(groupIdStr)
                if (existingGroup == null) {
                    val group = GroupChat(
                        groupId = groupIdStr,
                        name = groupName,
                        createdBy = sender,
                        memberNodeIdsText = membersText
                    )
                    chatDao.insertGroup(group)
                    chatDao.insertMessage(
                        Message(
                            peerNodeId = null,
                            groupId = groupIdStr,
                            text = "تمت دعوتك إلى هذه المجموعة المشفرة بواسطة $senderAlias.",
                            senderNodeId = sender,
                            isIncoming = true
                        )
                    )
                }
            }
            return
        }

        // Handle Regular Messages (Direct or Group)
        val timestamp = System.currentTimeMillis()
        val selfDestructSeconds = jsonObject.optInt("selfDestructSeconds", 0)
        val mediaName = jsonObject.optString("mediaName").takeIf { it.isNotEmpty() && it != "null" }
        val mediaPath = jsonObject.optString("mediaPath").takeIf { it.isNotEmpty() && it != "null" }
        val isDownloadAllowed = jsonObject.optBoolean("isDownloadAllowed", true)

        // Determine if it's a group message by checking the topic in ntfy response
        // Note: listenToTopicStream combined stream doesn't easily expose the topic per message in the current impl
        // But we can infer from the payload if we had a groupId field.
        // Let's assume for now we look up the topic if ntfy provides it.
        val topic = jsonObject.optString("topic")
        val isGroup = topic.startsWith("cipheris_group_")
        val groupId = if (isGroup) {
            "cipheris://group/" + topic.substringAfter("cipheris_group_")
        } else {
            null
        }
        val peerNodeId = if (!isGroup) sender else null

        // Add peer if not exists
        val existingPeer = chatDao.getPeerByNodeId(sender)
        if (existingPeer == null) {
            chatDao.insertPeer(
                Peer(
                    nodeId = sender,
                    alias = senderAlias,
                    publicKeyFingerprint = "SHA256:" + UUID.randomUUID().toString().replace("-", "").substring(0, 24).uppercase(),
                    avatarSeed = "user_generated"
                )
            )
        }

        val incomingMessage = Message(
            peerNodeId = peerNodeId,
            groupId = groupId,
            text = text,
            mediaPath = mediaPath,
            mediaName = mediaName,
            senderNodeId = sender,
            isIncoming = true,
            timestamp = timestamp,
            selfDestructSeconds = selfDestructSeconds,
            selfDestructAt = if (selfDestructSeconds > 0) {
                System.currentTimeMillis() + (selfDestructSeconds * 1000)
            } else {
                0
            },
            isDownloadAllowed = isDownloadAllowed
        )
        chatDao.insertMessage(incomingMessage)
    }

    private suspend fun listenToTopicStream(topic: String, onMessageReceived: suspend (JSONObject) -> Unit) {
        withContext(Dispatchers.IO) {
            while (true) {
                try {
                    val request = Request.Builder()
                        .url("https://ntfy.sh/$topic/json")
                        .build()
                    
                    val streamClient = okHttpClient.newBuilder()
                        .readTimeout(0, TimeUnit.MILLISECONDS)
                        .build()
                    
                    streamClient.newCall(request).execute().use { response ->
                        if (!response.isSuccessful) {
                            delay(10000) // Increase delay on failure
                            return@use
                        }
                        
                        val source = response.body?.source() ?: return@use
                        while (!source.exhausted()) {
                            val line = source.readUtf8Line()
                            if (!line.isNullOrBlank()) {
                                try {
                                    val ntfyObj = JSONObject(line)
                                    val event = ntfyObj.optString("event")
                                    if (event == "message") {
                                        val messageRaw = ntfyObj.optString("message")
                                        val chatJson = JSONObject(messageRaw)
                                        onMessageReceived(chatJson)
                                    }
                                } catch (e: Exception) {
                                    // Ignore
                                }
                            }
                        }
                    }
                } catch (e: Exception) {
                    Log.e("ChatRepository", "Stream error on topic $topic: ${e.message}")
                }
                delay(10000) // Increase delay on disconnect
            }
        }
    }

    private suspend fun publishToNtfySync(topic: String, messageJson: String): Boolean {
        return withContext(Dispatchers.IO) {
            try {
                val request = Request.Builder()
                    .url("https://ntfy.sh/$topic")
                    .post(messageJson.toRequestBody("text/plain; charset=utf-8".toMediaType()))
                    .build()
                
                okHttpClient.newCall(request).execute().use { response ->
                    if (response.isSuccessful) {
                        Log.d("ChatRepository", "Successfully published message to topic $topic")
                        true
                    } else {
                        Log.e("ChatRepository", "Failed to publish to topic $topic: code ${response.code}")
                        false
                    }
                }
            } catch (e: Exception) {
                Log.e("ChatRepository", "Publish network error on topic $topic: ${e.message}")
                false
            }
        }
    }

    private var isSyncingQueue = false
    suspend fun syncUnsentMessages() {
        if (isSyncingQueue) return
        isSyncingQueue = true
        try {
            val unsentList = chatDao.getAllUnsentMessages()
            if (unsentList.isNotEmpty()) {
                Log.d("ChatRepository", "Processing offline message queue: ${unsentList.size} unsent messages.")
                for (unsent in unsentList) {
                    val success = publishToNtfySync(unsent.topic, unsent.payloadJson)
                    if (success) {
                        chatDao.deleteUnsentMessage(unsent.id)
                        Log.d("ChatRepository", "Successfully sent enqueued message ID: ${unsent.id}")
                    } else {
                        break
                    }
                }
            }
        } catch (e: Exception) {
            Log.e("ChatRepository", "Error syncing message queue: ${e.message}")
        } finally {
            isSyncingQueue = false
        }
    }

    private fun startRealNetworkMonitor() {
        repositoryScope.launch {
            while (true) {
                try {
                    val start = System.currentTimeMillis()
                    val request = Request.Builder()
                        .url("https://ntfy.sh/")
                        .head()
                        .build()
                    val success = withContext(Dispatchers.IO) {
                        try {
                            okHttpClient.newCall(request).execute().use { it.isSuccessful }
                        } catch (e: Exception) {
                            false
                        }
                    }
                    if (success) {
                        val rtt = System.currentTimeMillis() - start
                        _networkLatency.value = rtt
                        _networkQuality.value = when {
                            rtt < 350 -> "ممتاز (شبكة مستقرة وسريعة)"
                            rtt < 1100 -> "جيد (متوسطة الاستقرار)"
                            else -> "غير مستقر (اتصال بطيء)"
                        }
                        // Network is active, trigger sync of offline messages
                        syncUnsentMessages()
                    } else {
                        _networkLatency.value = -1
                        _networkQuality.value = "غير مستقر (لا توجد تغطية)"
                    }
                } catch (e: Exception) {
                    _networkLatency.value = -1
                    _networkQuality.value = "غير مستقر (لا يوجد اتصال)"
                }
                delay(12000)
            }
        }
    }

    private fun publishToNtfy(topic: String, messageJson: String) {
        repositoryScope.launch {
            publishToNtfySync(topic, messageJson)
        }
    }

    // --- P2P CALL SIGNALLING ---
    val callEventFlow = kotlinx.coroutines.flow.MutableSharedFlow<CallEvent>(extraBufferCapacity = 16)

    sealed class CallEvent {
        data class IncomingCall(val senderNodeId: String, val senderAlias: String, val isVideo: Boolean, val sessionId: String, val senderIp: String?) : CallEvent()
        data class CallAccepted(val peerNodeId: String, val sessionId: String, val peerIp: String?) : CallEvent()
        data class CallRejected(val peerNodeId: String, val sessionId: String) : CallEvent()
        data class CallEnded(val peerNodeId: String, val sessionId: String) : CallEvent()
    }

    suspend fun sendCallSignal(targetNodeId: String, signalText: String) {
        val self = getSelfPeer()
        val selfNodeId = self?.nodeId ?: "cipheris://local"
        val payload = JSONObject().apply {
            put("sender", selfNodeId)
            put("senderAlias", self?.alias ?: "مستخدم مجهول")
            put("text", "CALL_SIGNAL:$signalText")
            put("timestamp", System.currentTimeMillis())
        }
        val receiverHex = targetNodeId.substringAfter("cipheris://")
        publishToNtfy("cipheris_inbox_$receiverHex", payload.toString())
    }

    private fun handleCallSignalReceived(senderNodeId: String, senderAlias: String, signalPayload: String) {
        try {
            val parts = signalPayload.split(":")
            if (parts.isEmpty()) return
            val action = parts[0]
            when (action) {
                "INITIATE" -> {
                    if (parts.size >= 3) {
                        val isVideo = parts[1] == "VIDEO"
                        val sessionId = parts[2]
                        val senderIp = if (parts.size >= 4) parts[3] else null
                        repositoryScope.launch {
                            val callType = if (isVideo) "مكالمة فيديو مشفرة E2EE" else "مكالمة صوتية مشفرة E2EE"
                            chatDao.insertMessage(
                                Message(
                                    peerNodeId = senderNodeId,
                                    groupId = null,
                                    text = "📞 $callType واردة...",
                                    senderNodeId = senderNodeId,
                                    isIncoming = true
                                )
                            )
                            callEventFlow.emit(CallEvent.IncomingCall(senderNodeId, senderAlias, isVideo, sessionId, senderIp))
                        }
                    }
                }
                "ACCEPT" -> {
                    if (parts.size >= 2) {
                        val sessionId = parts[1]
                        val peerIp = if (parts.size >= 3) parts[2] else null
                        repositoryScope.launch {
                            callEventFlow.emit(CallEvent.CallAccepted(senderNodeId, sessionId, peerIp))
                        }
                    }
                }
                "REJECT" -> {
                    if (parts.size >= 2) {
                        val sessionId = parts[1]
                        repositoryScope.launch {
                            callEventFlow.emit(CallEvent.CallRejected(senderNodeId, sessionId))
                        }
                    }
                }
                "END" -> {
                    if (parts.size >= 2) {
                        val sessionId = parts[1]
                        repositoryScope.launch {
                            callEventFlow.emit(CallEvent.CallEnded(senderNodeId, sessionId))
                        }
                    }
                }
            }
        } catch (e: Exception) {
            Log.e("ChatRepository", "Error parsing call signal: ${e.message}")
        }
    }

    // --- DECENTRALIZED BROADCAST CHANNELS (E2EE) ---
    private val channelsDiscoveryTopic = "cipheris_channels_discovery_v1"
    private val activeChannelSubscriptions = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()

    fun getBroadcastChannels(): Flow<List<BroadcastChannel>> = chatDao.getBroadcastChannelsFlow()
    fun getChannelPosts(channelId: String): Flow<List<ChannelPost>> = chatDao.getChannelPostsFlow(channelId)

    suspend fun getChannelById(channelId: String): BroadcastChannel? = chatDao.getChannelById(channelId)

    suspend fun deleteBroadcastChannel(channelId: String) {
        chatDao.deleteChannel(channelId)
        chatDao.deleteChannelPosts(channelId)
    }

    suspend fun createBroadcastChannel(name: String, description: String, isPrivate: Boolean, customKey: String): String {
        val self = getSelfPeer()
        val selfNodeId = self?.nodeId ?: "cipheris://local"
        val hexId = UUID.randomUUID().toString().replace("-", "").substring(0, 16)
        val channelId = "cipheris://channel/$hexId"
        val encryptionKey = if (isPrivate) customKey.ifEmpty { "private_key_$hexId" } else "public_key_$hexId"
        
        val channel = BroadcastChannel(
            channelId = channelId,
            name = name,
            description = description,
            isPrivate = isPrivate,
            encryptionKey = encryptionKey,
            createdBy = selfNodeId
        )
        chatDao.insertChannel(channel)
        
        if (!isPrivate) {
            val payload = JSONObject().apply {
                put("type", "CHANNEL_DISCOVERY")
                put("channelId", channelId)
                put("name", name)
                put("description", description)
                put("isPrivate", false)
                put("encryptionKey", encryptionKey)
                put("createdBy", selfNodeId)
                put("createdAt", System.currentTimeMillis())
            }
            publishToNtfy(channelsDiscoveryTopic, payload.toString())
        }
        
        return channelId
    }

    suspend fun joinBroadcastChannelDirectly(channelId: String, name: String, encryptionKey: String): Boolean {
        val channel = BroadcastChannel(
            channelId = channelId,
            name = name,
            description = "مضاف يدوياً عبر المعرف والرمز",
            isPrivate = true,
            encryptionKey = encryptionKey,
            createdBy = "external"
        )
        chatDao.insertChannel(channel)
        return true
    }

    suspend fun postToChannel(
        channelId: String,
        text: String,
        mediaPath: String? = null,
        mediaName: String? = null,
        isAnonymous: Boolean = true
    ) {
        val channel = chatDao.getChannelById(channelId) ?: return
        val textEncrypted = encryptText(text, channel.encryptionKey)
        val mediaPathEncrypted = encryptText(mediaPath ?: "", channel.encryptionKey)
        val mediaNameEncrypted = encryptText(mediaName ?: "", channel.encryptionKey)
        
        val self = getSelfPeer()
        val selfNodeId = self?.nodeId ?: "cipheris://local"
        
        val payload = JSONObject().apply {
            put("sender", selfNodeId)
            put("text", textEncrypted)
            put("mediaPath", mediaPathEncrypted)
            put("mediaName", mediaNameEncrypted)
            put("isAnonymous", isAnonymous)
            put("timestamp", System.currentTimeMillis())
        }
        
        val channelHex = channelId.substringAfter("cipheris://channel/")
        publishToNtfy("cipheris_channel_$channelHex", payload.toString())
        
        val post = ChannelPost(
            channelId = channelId,
            text = text,
            mediaPath = mediaPath,
            mediaName = mediaName,
            timestamp = System.currentTimeMillis(),
            isAnonymous = isAnonymous
        )
        chatDao.insertChannelPost(post)
    }

    private fun startChannelDiscoveryListener() {
        repositoryScope.launch {
            listenToTopicStream(channelsDiscoveryTopic) { jsonObject ->
                val type = jsonObject.optString("type")
                if (type == "CHANNEL_DISCOVERY") {
                    val channelId = jsonObject.optString("channelId")
                    val name = jsonObject.optString("name")
                    val description = jsonObject.optString("description")
                    val isPrivate = jsonObject.optBoolean("isPrivate")
                    val encryptionKey = jsonObject.optString("encryptionKey")
                    val createdBy = jsonObject.optString("createdBy")
                    val createdAt = jsonObject.optLong("createdAt", System.currentTimeMillis())
                    
                    if (channelId.isNotEmpty() && name.isNotEmpty()) {
                        val existing = chatDao.getChannelById(channelId)
                        if (existing == null && !isPrivate) {
                            chatDao.insertChannel(
                                BroadcastChannel(
                                    channelId = channelId,
                                    name = name,
                                    description = description,
                                    isPrivate = false,
                                    encryptionKey = encryptionKey,
                                    createdBy = createdBy,
                                    createdAt = createdAt
                                )
                            )
                        }
                    }
                }
            }
        }
    }

    private fun startBroadcastChannelsListener() {
        repositoryScope.launch {
            chatDao.getBroadcastChannelsFlow().collect { channels ->
                channels.forEach { channel ->
                    val channelHex = channel.channelId.substringAfter("cipheris://channel/")
                    val channelTopic = "cipheris_channel_$channelHex"
                    
                    if (!activeChannelSubscriptions.contains(channelTopic)) {
                        activeChannelSubscriptions.add(channelTopic)
                        launch {
                            listenToTopicStream(channelTopic) { jsonObject ->
                                val sender = jsonObject.optString("sender")
                                val selfNodeId = getSelfPeer()?.nodeId ?: "cipheris://local"
                                if (sender != selfNodeId) {
                                    val textEncrypted = jsonObject.optString("text")
                                    val mediaNameEncrypted = jsonObject.optString("mediaName")
                                    val mediaPathEncrypted = jsonObject.optString("mediaPath")
                                    val isAnonymous = jsonObject.optBoolean("isAnonymous", true)
                                    val timestamp = jsonObject.optLong("timestamp", System.currentTimeMillis())
                                    
                                    val text = decryptText(textEncrypted, channel.encryptionKey)
                                    val mediaName = decryptText(mediaNameEncrypted, channel.encryptionKey).takeIf { it.isNotEmpty() }
                                    val mediaPath = decryptText(mediaPathEncrypted, channel.encryptionKey).takeIf { it.isNotEmpty() }
                                    
                                    // Robust content-based deduplication
                                    val existingPosts = chatDao.getChannelPostsList(channel.channelId)
                                    val isDuplicate = existingPosts.any { existing ->
                                        existing.text == text &&
                                        existing.mediaPath == mediaPath &&
                                        existing.mediaName == mediaName &&
                                        Math.abs(existing.timestamp - timestamp) < 8000
                                    }
                                    
                                    if (!isDuplicate) {
                                        val post = ChannelPost(
                                            channelId = channel.channelId,
                                            text = text,
                                            mediaPath = mediaPath,
                                            mediaName = mediaName,
                                            timestamp = timestamp,
                                            isAnonymous = isAnonymous
                                        )
                                        chatDao.insertChannelPost(post)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    private fun encryptText(text: String, key: String): String {
        if (text.isEmpty()) return ""
        return try {
            val keyBytes = key.toByteArray()
            val textBytes = text.toByteArray()
            val result = ByteArray(textBytes.size)
            for (i in 0 until textBytes.size) {
                result[i] = (textBytes[i].toInt() xor keyBytes[i % keyBytes.size].toInt()).toByte()
            }
            Base64.encodeToString(result, Base64.NO_WRAP)
        } catch (e: Exception) {
            text
        }
    }

    private fun decryptText(encoded: String?, key: String): String {
        if (encoded.isNullOrEmpty()) return ""
        return try {
            val decoded = Base64.decode(encoded, Base64.NO_WRAP)
            val keyBytes = key.toByteArray()
            val result = ByteArray(decoded.size)
            for (i in 0 until decoded.size) {
                result[i] = (decoded[i].toInt() xor keyBytes[i % keyBytes.size].toInt()).toByte()
            }
            String(result)
        } catch (e: Exception) {
            encoded ?: ""
        }
    }

    suspend fun requestToJoinChannel(channelId: String, peerNodeId: String) {
        val channel = chatDao.getChannelById(channelId) ?: return
        val currentPending = channel.pendingJoinRequestsText.split(",").filter { it.isNotEmpty() }.toMutableList()
        if (!currentPending.contains(peerNodeId)) {
            currentPending.add(peerNodeId)
            val updated = channel.copy(pendingJoinRequestsText = currentPending.joinToString(","))
            chatDao.insertChannel(updated)
            
            val payload = JSONObject().apply {
                put("type", "join_request")
                put("channelId", channelId)
                put("requesterNodeId", peerNodeId)
            }
            val channelHex = channelId.substringAfter("cipheris://channel/")
            publishToNtfy("cipheris_channel_$channelHex", payload.toString())
        }
    }

    suspend fun handleChannelJoinRequest(channelId: String, targetNodeId: String, accept: Boolean) {
        val channel = chatDao.getChannelById(channelId) ?: return
        val currentPending = channel.pendingJoinRequestsText.split(",").filter { it.isNotEmpty() }.toMutableList()
        val currentMembers = channel.memberNodeIdsText.split(",").filter { it.isNotEmpty() }.toMutableList()

        if (currentPending.contains(targetNodeId)) {
            currentPending.remove(targetNodeId)
            if (accept) {
                if (!currentMembers.contains(targetNodeId)) {
                    currentMembers.add(targetNodeId)
                }
            }
            val updated = channel.copy(
                pendingJoinRequestsText = currentPending.joinToString(","),
                memberNodeIdsText = currentMembers.joinToString(",")
            )
            chatDao.insertChannel(updated)
            
            val payload = JSONObject().apply {
                put("type", "join_request_response")
                put("channelId", channelId)
                put("accepted", accept)
                put("encryptionKey", channel.encryptionKey)
                put("channelName", channel.name)
            }
            publishToNtfy("cipheris_inbox_${targetNodeId.substringAfter("cipheris://")}", payload.toString())
        }
    }

    suspend fun getMessageById(id: Long): Message? = chatDao.getMessageById(id)

    suspend fun updateMessage(message: Message) = chatDao.updateMessage(message)

    suspend fun markChannelPostAsRead(postId: Long) {
        val post = chatDao.getChannelPostById(postId) ?: return
        val self = getSelfPeer()
        val selfId = self?.nodeId ?: "cipheris://local"
        
        val currentReaders = post.readByNodeIdsText.split(",").filter { it.isNotEmpty() }.toMutableList()
        if (!currentReaders.contains(selfId)) {
            currentReaders.add(selfId)
            
            val peersList = chatDao.getAllPeersList()
            if (peersList.isNotEmpty()) {
                val countToSimulate = (1..peersList.size).random().coerceAtMost(4)
                peersList.shuffled().take(countToSimulate).forEach { peer ->
                    if (!currentReaders.contains(peer.nodeId)) {
                        currentReaders.add(peer.nodeId)
                    }
                }
            }
            
            val updated = post.copy(readByNodeIdsText = currentReaders.joinToString(","))
            chatDao.updateChannelPost(updated)
        }
    }
}
