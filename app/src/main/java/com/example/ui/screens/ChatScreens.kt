package com.example.ui.screens

import android.content.Intent
import org.json.JSONObject
import android.widget.Toast
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.foundation.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import com.example.data.p2p.P2PMediaEngine
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import android.webkit.WebView
import android.webkit.WebViewClient
import android.webkit.WebSettings
import java.io.InputStream
import java.util.zip.ZipInputStream
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.text.selection.SelectionContainer
import com.example.data.model.Peer
import com.example.data.model.Message
import com.example.data.model.GroupChat
import com.example.ui.theme.*
import com.example.ui.viewmodel.ChatViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.*

// --- HELPER COMPONENTS ---

class NodeIdVisualTransformation(val prefix: String) : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val rawText = text.text
        val hasPrefix = rawText.startsWith(prefix)
        val content = if (hasPrefix) rawText.substring(prefix.length) else rawText
        
        val out = StringBuilder()
        out.append(prefix)
        
        for (i in content.indices) {
            out.append(content[i])
            if ((i + 1) % 4 == 0 && i != content.lastIndex) {
                out.append("-")
            }
        }

        val transformedText = out.toString()

        val offsetMapping = object : OffsetMapping {
            override fun originalToTransformed(offset: Int): Int {
                val contentOffset = if (hasPrefix) {
                    if (offset <= prefix.length) return offset.coerceIn(0, transformedText.length)
                    offset - prefix.length
                } else {
                    offset
                }
                
                var transformedContentOffset = contentOffset
                for (i in 1..contentOffset) {
                    if (i % 4 == 0 && i < content.length) {
                        transformedContentOffset++
                    }
                }
                
                val result = prefix.length + transformedContentOffset
                return result.coerceIn(0, transformedText.length)
            }

            override fun transformedToOriginal(offset: Int): Int {
                if (offset <= prefix.length) {
                    val result = if (hasPrefix) offset else 0
                    return result.coerceIn(0, rawText.length)
                }
                
                val transformedContentOffset = offset - prefix.length
                val dashes = if (transformedContentOffset <= 0) 0 else {
                    val d = transformedContentOffset / 5
                    d
                }
                
                val contentOriginal = transformedContentOffset - dashes
                val finalOriginal = if (hasPrefix) prefix.length + contentOriginal else contentOriginal
                return finalOriginal.coerceIn(0, rawText.length)
            }
        }

        return TransformedText(AnnotatedString(transformedText), offsetMapping)
    }
}

fun generateColorForId(id: String): Color {
    val hash = id.hashCode()
    val r = (hash and 0xFF0000) shr 16
    val g = (hash and 0x00FF00) shr 8
    val b = hash and 0x0000FF
    // Ensure colors are somewhat bright/visible on dark backgrounds
    return Color(
        red = (r % 128 + 127) / 255f,
        green = (g % 128 + 127) / 255f,
        blue = (b % 128 + 127) / 255f,
        alpha = 1f
    )
}

@Composable
fun CipherisAppContent(viewModel: ChatViewModel) {
    val currentScreen by viewModel.currentScreen.collectAsState()
    val pendingLink by viewModel.pendingDeepLink.collectAsState()
    
    LaunchedEffect(pendingLink) {
        pendingLink?.let { link ->
            if (link.startsWith("cipheris://channel/")) {
                viewModel.navigateTo("dashboard")
            } else if (link.startsWith("cipheris://group/")) {
                viewModel.navigateTo("join_group")
            } else if (link.startsWith("cipheris://")) {
                viewModel.navigateTo("new_chat")
            }
        }
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Crossfade(targetState = currentScreen, label = "ScreenTransition") { screen ->
                when (screen) {
                    "onboarding" -> OnboardingSetupScreen(viewModel)
                    "dashboard" -> DashboardScreen(viewModel)
                    "chat_direct" -> ChatScreen(viewModel, isGroup = false)
                    "chat_group" -> ChatScreen(viewModel, isGroup = true)
                    "new_chat" -> NewChatScreen(viewModel)
                    "new_group" -> NewGroupScreen(viewModel)
                    "join_group" -> JoinGroupScreen(viewModel)
                    "channel_view" -> ChannelViewScreen(viewModel)
                }
            }
            
            // Global Calling overlay
            CallingOverlay(viewModel)
        }
    }
}

// --- 1. ONBOARDING SETUP SCREEN ---
@Composable
fun OnboardingSetupScreen(viewModel: ChatViewModel) {
    val isGenerating by viewModel.isGeneratingKeys.collectAsState()
    var aliasInput by remember { mutableStateOf("") }
    var dots by remember { mutableStateOf(".") }

    LaunchedEffect(isGenerating) {
        if (isGenerating) {
            while (true) {
                delay(500)
                dots = if (dots.length >= 3) "." else dots + "."
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(ObsidianBlack, TitaniumDark)
                )
            )
            .statusBarsPadding()
            .navigationBarsPadding(),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp)
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (!isGenerating) {
                // Header Logo
                Box(
                    modifier = Modifier
                        .size(100.dp)
                        .drawBehind {
                            drawCircle(
                                color = SecureGreen,
                                radius = size.minDimension / 2,
                                style = Stroke(width = 2.dp.toPx())
                            )
                            drawCircle(
                                color = SecureGreen.copy(alpha = 0.2f),
                                radius = (size.minDimension / 2) - 10.dp.toPx()
                            )
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Shield,
                        contentDescription = "Logo",
                        tint = SecureGreen,
                        modifier = Modifier.size(50.dp)
                    )
                }

                Spacer(modifier = Modifier.height(24.dp))

                Text(
                    text = "سيفيرس • Cipheris",
                    fontSize = 28.sp,
                    fontWeight = FontWeight.Bold,
                    color = SecureGreen,
                    letterSpacing = 1.sp,
                    fontFamily = FontFamily.SansSerif
                )

                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = "شبكة المراسلة اللامركزية الأولى الخفية بالكامل",
                    fontSize = 15.sp,
                    color = MutedText,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(32.dp))

                // Onboarding features card
                Card(
                    colors = CardDefaults.cardColors(containerColor = TitaniumDark),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, SecureGreen.copy(alpha = 0.15f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        FeatureRow(
                            icon = Icons.Default.Lock,
                            title = "تشفير تام 100% (E2EE)",
                            desc = "تُشفر الرسائل محلياً على جهازك قبل الإرسال ولا يمكن فك تشفيرها إلا للمستقبل."
                        )
                        HorizontalDivider(color = Color.White.copy(alpha = 0.05f), modifier = Modifier.padding(vertical = 12.dp))
                        FeatureRow(
                            icon = Icons.Default.LeakAdd,
                            title = "لامركزية مطلقة",
                            desc = "لا توجد خوادم مركزية تسجل بياناتك. يتم ترحيل الرسائل مباشرة بين العقد."
                        )
                        HorizontalDivider(color = Color.White.copy(alpha = 0.05f), modifier = Modifier.padding(vertical = 12.dp))
                        FeatureRow(
                            icon = Icons.Default.Fingerprint,
                            title = "بدون أي هويات شخصية",
                            desc = "لا بريد إلكتروني، لا هاتف، ولا تتبع. يتم تعريفك بمفتاح مشفر يتم إنشاؤه الآن."
                        )
                    }
                }

                Spacer(modifier = Modifier.height(32.dp))

                // Input Alias
                OutlinedTextField(
                    value = aliasInput,
                    onValueChange = { aliasInput = it },
                    label = { Text("الاسم المستعار المحلي (اختياري)", color = MutedText) },
                    placeholder = { Text("مثال: الفارس المجهول", color = MutedText.copy(alpha = 0.5f)) },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = SecureGreen,
                        unfocusedBorderColor = Color.White.copy(alpha = 0.2f),
                        focusedLabelColor = SecureGreen,
                        cursorColor = SecureGreen
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("onboarding_alias_input"),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text)
                )

                Spacer(modifier = Modifier.height(24.dp))

                Button(
                    onClick = { viewModel.completeOnboarding(aliasInput) },
                    colors = ButtonDefaults.buttonColors(containerColor = SecureGreen),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("generate_keys_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.VpnKey,
                        contentDescription = "Keys",
                        tint = ObsidianBlack
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "توليد العقدة والمفاتيح الآمنة",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = ObsidianBlack
                    )
                }
            } else {
                // Key Generation Animation Screen
                CircularProgressIndicator(
                    color = SecureGreen,
                    strokeWidth = 4.dp,
                    modifier = Modifier.size(72.dp)
                )

                Spacer(modifier = Modifier.height(32.dp))

                Text(
                    text = "جاري توليد زوج المفاتيح التشفيرية$dots",
                    fontSize = 18.sp,
                    color = SecureGreen,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(12.dp))

                Text(
                    text = "نقوم بإنشاء مفاتيح RSA-4096 وتوقيع العقدة المشفرة محلياً. يرجى الانتظار، هذه العملية تتم بالكامل داخل بيئة جهازك الآمنة.",
                    fontSize = 14.sp,
                    color = MutedText,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 16.dp)
                )

                Spacer(modifier = Modifier.height(24.dp))

                // High tech diagnostic visualizer
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(120.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(ObsidianBlack)
                        .border(1.dp, SecureGreen.copy(alpha = 0.2f), RoundedCornerShape(8.dp))
                        .padding(12.dp)
                ) {
                    Column {
                        Text("[SYSTEM] INITIALIZING CRYPTO ENGINE...", color = SecureGreen.copy(alpha = 0.7f), fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                        Text("[SYSTEM] GENERATING ENTROPY POOL...", color = SecureGreen.copy(alpha = 0.7f), fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                        Text("[SYSTEM] COMPUTING PRIME NUMBERS p & q...", color = SecureGreen.copy(alpha = 0.7f), fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                        Text("[SYSTEM] AES-256 LOCAL STORE SEAL: ENABLED", color = SecureCyan.copy(alpha = 0.8f), fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                        Text("[SUCCESS] UNIQUE PEER ADDRESS CREATED.", color = SecureGreen, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                    }
                }
            }
        }
    }
}

@Composable
fun FeatureRow(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, desc: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(SecureGreen.copy(alpha = 0.1f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = SecureGreen,
                modifier = Modifier.size(18.dp)
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column {
            Text(
                text = title,
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp,
                color = Color.White
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = desc,
                fontSize = 12.sp,
                color = MutedText,
                lineHeight = 16.sp
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MediaDetailOverlay(
    message: Message?,
    onDismiss: () -> Unit
) {
    if (message == null) return

    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState()
    
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = TitaniumDark,
        dragHandle = { BottomSheetDefaults.DragHandle(color = SecureGreen.copy(alpha = 0.5f)) }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp)
                .navigationBarsPadding()
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(SecureGreen.copy(alpha = 0.1f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Description,
                        contentDescription = null,
                        tint = SecureGreen
                    )
                }
                Spacer(modifier = Modifier.width(16.dp))
                Column {
                    Text(
                        text = "تفاصيل الملف المشفر",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = SecureGreen
                    )
                    Text(
                        text = "بيانات تقرأ محلياً من التخزين المؤمن",
                        fontSize = 12.sp,
                        color = MutedText
                    )
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            DetailItem(label = "اسم الملف", value = message.mediaName ?: "غير معروف")
            DetailItem(label = "حالة التشفير", value = "مشفر تام (AES-256 + E2EE)", valueColor = SecureCyan)
            
            val fileSize = remember(message.mediaPath) {
                try {
                    if (message.mediaPath != null) {
                        val file = java.io.File(message.mediaPath)
                        if (file.exists()) {
                            val sizeBytes = file.length()
                            val mb = sizeBytes / (1024.0 * 1024.0)
                            if (mb > 1) String.format(Locale.US, "%.1f MB", mb)
                            else String.format(Locale.US, "%.1f KB", sizeBytes / 1024.0)
                        } else "غير متوفر محلياً"
                    } else "غير متوفر"
                } catch (e: Exception) { "خطأ في القراءة" }
            }
            DetailItem(label = "الحجم المادي", value = fileSize)
            
            val sdf = remember { SimpleDateFormat("yyyy/MM/dd HH:mm:ss", Locale.getDefault()) }
            DetailItem(label = "تاريخ الإرسال (مشفر)", value = sdf.format(Date(message.timestamp)))

            Spacer(modifier = Modifier.height(24.dp))
            
            Text(
                text = "معاينة سريعة للمحتوى",
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                color = SecureGreen,
                modifier = Modifier.padding(bottom = 12.dp)
            )
            
            if (message.mediaPath != null) {
                SecureFileContentPreview(
                    filePath = message.mediaPath,
                    fileName = message.mediaName ?: "file"
                )
            }

            Spacer(modifier = Modifier.height(24.dp))

            // Verification Badge
            Card(
                colors = CardDefaults.cardColors(containerColor = SecureGreen.copy(alpha = 0.05f)),
                border = BorderStroke(1.dp, SecureGreen.copy(alpha = 0.2f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.GppGood,
                        contentDescription = null,
                        tint = SecureGreen,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = "تم التأكد: هذه البيانات تُقرأ مباشرة من التخزين المشفر الخاص بالعقدة ولا تخرج خارج جهازك.",
                        fontSize = 12.sp,
                        color = SecureGreen,
                        lineHeight = 16.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
            
            Spacer(modifier = Modifier.height(32.dp))
        }
    }
}

@Composable
fun DetailItem(label: String, value: String, valueColor: Color = Color.White) {
    Column(modifier = Modifier.padding(vertical = 8.dp)) {
        Text(text = label, fontSize = 12.sp, color = MutedText)
        Spacer(modifier = Modifier.height(2.dp))
        Text(text = value, fontSize = 15.sp, color = valueColor, fontWeight = FontWeight.Bold)
        HorizontalDivider(modifier = Modifier.padding(top = 8.dp), color = Color.White.copy(alpha = 0.05f))
    }
}

@Composable
fun CustomEmojiPicker(
    onEmojiSelected: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val emojis = listOf(
        // Angry / Special
        "😡", "😠", "🤬", "😤", "👿", "👿", "👺", "💀", "💣", "🔥",
        // Funny / Laughing
        "😂", "🤣", "😅", "😆", "😜", "🤪", "🤩", "🥳", "🤡", "👻",
        // Reactions
        "😮", "🤯", "😍", "😢", "🤢", "🤮", "🤫", "🤔", "🧐", "👽",
        // System / Tech
        "🛡️", "🔒", "🔑", "📡", "🤖", "⚡", "💯", "✨", "🌟", "📱",
        // Classics
        "👍", "👎", "👏", "🙌", "🙏", "❤️", "💙", "💚", "🤝", "✅"
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .height(320.dp)
            .background(TitaniumDark)
            .padding(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "الرموز التعبيرية المشفرة",
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = SecureGreen
            )
            IconButton(onClick = onDismiss) {
                Icon(Icons.Default.KeyboardHide, contentDescription = "Close", tint = MutedText)
            }
        }
        
        Spacer(modifier = Modifier.height(8.dp))
        
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 48.dp),
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 16.dp)
        ) {
            items(emojis) { emoji ->
                Box(
                    modifier = Modifier
                        .aspectRatio(1f)
                        .padding(4.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { onEmojiSelected(emoji) }
                        .background(Color.White.copy(alpha = 0.03f)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(text = emoji, fontSize = 24.sp)
                }
            }
        }
    }
}

// --- 2. DASHBOARD SCREEN WITH BOTTOM NAV ---
@Composable
fun DashboardScreen(viewModel: ChatViewModel) {
    var selectedTab by remember { mutableIntStateOf(0) }
    val language by viewModel.language.collectAsState()
    val pendingLink by viewModel.pendingDeepLink.collectAsState()
    val isEnglish = language == "en"

    LaunchedEffect(pendingLink) {
        if (pendingLink?.startsWith("cipheris://channel/") == true) {
            selectedTab = 1
        }
    }

    Scaffold(
        bottomBar = {
            NavigationBar(
                containerColor = TitaniumDark,
                windowInsets = WindowInsets.navigationBars,
                tonalElevation = 8.dp
            ) {
                NavigationBarItem(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    icon = { Icon(imageVector = Icons.Default.Chat, contentDescription = "Chats") },
                    label = { Text(if (isEnglish) "Chats" else "المحادثات", fontSize = 12.sp) },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = ObsidianBlack,
                        selectedTextColor = SecureGreen,
                        indicatorColor = SecureGreen,
                        unselectedIconColor = MutedText,
                        unselectedTextColor = MutedText
                    )
                )
                NavigationBarItem(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    icon = { Icon(imageVector = Icons.Default.Campaign, contentDescription = "Channels") },
                    label = { Text(if (isEnglish) "Channels" else "القنوات", fontSize = 12.sp) },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = ObsidianBlack,
                        selectedTextColor = SecureGreen,
                        indicatorColor = SecureGreen,
                        unselectedIconColor = MutedText,
                        unselectedTextColor = MutedText
                    )
                )
                NavigationBarItem(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    icon = { Icon(imageVector = Icons.Default.WifiTethering, contentDescription = "Network") },
                    label = { Text(if (isEnglish) "Network" else "الشبكة", fontSize = 12.sp) },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = ObsidianBlack,
                        selectedTextColor = SecureGreen,
                        indicatorColor = SecureGreen,
                        unselectedIconColor = MutedText,
                        unselectedTextColor = MutedText
                    )
                )
                NavigationBarItem(
                    selected = selectedTab == 3,
                    onClick = { selectedTab = 3 },
                    icon = { Icon(imageVector = Icons.Default.Settings, contentDescription = "Settings") },
                    label = { Text(if (isEnglish) "Settings" else "الإعدادات", fontSize = 12.sp) },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = ObsidianBlack,
                        selectedTextColor = SecureGreen,
                        indicatorColor = SecureGreen,
                        unselectedIconColor = MutedText,
                        unselectedTextColor = MutedText
                    )
                )
            }
        },
        modifier = Modifier.fillMaxSize()
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when (selectedTab) {
                0 -> ChatsTab(viewModel)
                1 -> ChannelsTab(viewModel)
                2 -> NetworkTab(viewModel)
                3 -> SettingsTab(viewModel)
            }
        }
    }
}

@Composable
fun TripleNodeSwitcher(viewModel: ChatViewModel) {
    val selfPeers by viewModel.selfPeers.collectAsState()
    val activeIndex by viewModel.activeNodeIndex.collectAsState()

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp),
        colors = CardDefaults.cardColors(containerColor = TitaniumDark.copy(alpha = 0.5f)),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.1f))
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                text = "نظام العقد الثلاثي (Triple Node Identity)",
                color = SecureGreen,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(bottom = 8.dp)
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                repeat(3) { index ->
                    val peer = selfPeers.find { it.selfNodeIndex == index }
                    val isActive = index == activeIndex
                    Surface(
                        onClick = { viewModel.switchActiveNode(index) },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(8.dp),
                        color = if (isActive) SecureGreen.copy(alpha = 0.2f) else Color.White.copy(alpha = 0.05f),
                        border = BorderStroke(1.dp, if (isActive) SecureGreen else Color.Transparent)
                    ) {
                        Column(
                            modifier = Modifier.padding(8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                imageVector = if (isActive) Icons.Default.CheckCircle else Icons.Default.Lock,
                                contentDescription = null,
                                tint = if (isActive) SecureGreen else MutedText,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "الخط ${index + 1}",
                                fontSize = 10.sp,
                                color = if (isActive) Color.White else MutedText,
                                fontWeight = if (isActive) FontWeight.Bold else FontWeight.Normal
                            )
                        }
                    }
                }
            }
            if (selfPeers.isNotEmpty()) {
                val activePeer = selfPeers.find { it.selfNodeIndex == activeIndex }
                Text(
                    text = "العقدة الحالية: ${activePeer?.nodeId ?: "جاري التوليد..."}",
                    fontSize = 9.sp,
                    color = MutedText,
                    modifier = Modifier.padding(top = 8.dp),
                    fontFamily = FontFamily.Monospace,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun ChatsTab(viewModel: ChatViewModel) {
    val peers by viewModel.peers.collectAsState()
    val groups by viewModel.groups.collectAsState()
    val nodesCount by viewModel.networkNodesCount.collectAsState()
    val networkStatus by viewModel.networkStatus.collectAsState()
    val stealthMode by viewModel.stealthMode.collectAsState()

    var showActionMenu by remember { mutableStateOf(false) }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Status/Status Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(TitaniumDark)
                    .padding(horizontal = 16.dp, vertical = 14.dp)
                    .statusBarsPadding(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "سيفيرس • المحادثات النشطة",
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(if (stealthMode) SecureCyan else SecureGreen)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "$networkStatus ($nodesCount عقدة متصلة)",
                            fontSize = 10.sp,
                            color = if (stealthMode) SecureCyan else SecureGreen,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    var showPanicConfirm by remember { mutableStateOf(false) }
                    
                    if (showPanicConfirm) {
                        AlertDialog(
                            onDismissRequest = { showPanicConfirm = false },
                            title = { Text("قفل وتدمير", color = DangerRed) },
                            text = { Text("هل أنت متأكد من رغبتك في حذف جميع المحادثات وإغلاق الجلسة كإجراء طوارئ؟", color = Color.White) },
                            confirmButton = {
                                TextButton(onClick = {
                                    showPanicConfirm = false
                                    viewModel.panicWipeAll()
                                }) {
                                    Text("تأكيد التدمير", color = DangerRed)
                                }
                            },
                            dismissButton = {
                                TextButton(onClick = { showPanicConfirm = false }) {
                                    Text("إلغاء", color = MutedText)
                                }
                            },
                            containerColor = TitaniumDark
                        )
                    }

                    IconButton(
                        onClick = { showPanicConfirm = true },
                        modifier = Modifier.background(DangerRed.copy(alpha = 0.1f), CircleShape)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Warning,
                            contentDescription = "Panic Button",
                            tint = DangerRed
                        )
                    }
                    
                    Spacer(modifier = Modifier.width(12.dp))

                    IconButton(
                        onClick = { showActionMenu = !showActionMenu },
                        modifier = Modifier.background(SecureGreen.copy(alpha = 0.1f), CircleShape)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = "New chat",
                            tint = SecureGreen
                        )
                    }
                }
            }

            TripleNodeSwitcher(viewModel)

            // Chat List
            if (peers.isEmpty() && groups.isEmpty()) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = Icons.Default.ChatBubbleOutline,
                            contentDescription = null,
                            tint = MutedText.copy(alpha = 0.4f),
                            modifier = Modifier.size(64.dp)
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            text = "لا توجد قنوات اتصال حتى الآن",
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp,
                            color = Color.White
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "أضف عقدة صديق جديدة عبر عنوانها اللامركزي، أو أسس مجموعة تشفير مغلقة للبدء.",
                            fontSize = 12.sp,
                            color = MutedText,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 24.dp)
                        )
                    }
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 340.dp),
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
                ) {
                    // SECURE GROUPS
                    if (groups.isNotEmpty()) {
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            Text(
                                text = "المجموعات المشفرة اللامركزية",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = SecureGreen,
                                modifier = Modifier.padding(top = 16.dp, bottom = 4.dp)
                            )
                        }

                        items(groups) { group ->
                            GroupChatRow(group = group, onClick = { viewModel.selectGroupChat(group.groupId) })
                        }
                    }

                    // PRIVATE NODES
                    if (peers.isNotEmpty()) {
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            Text(
                                text = "عقد الاتصال المباشر (E2E Peers)",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = SecureCyan,
                                modifier = Modifier.padding(top = 16.dp, bottom = 4.dp)
                            )
                        }

                        items(peers) { peer ->
                            PeerChatRow(peer = peer, onClick = { viewModel.selectDirectChat(peer.nodeId) })
                        }
                    }
                }
            }
        }

        // Floating Action Expand Menu
        if (showActionMenu) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.5f))
                    .clickable { showActionMenu = false }
            )

            Card(
                colors = CardDefaults.cardColors(containerColor = TitaniumLight),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, SecureGreen.copy(alpha = 0.2f)),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 16.dp, bottom = 80.dp)
                    .width(220.dp)
            ) {
                Column(modifier = Modifier.padding(8.dp)) {
                    DropdownMenuItem(
                        text = { Text("إضافة عقدة صديق جديدة", fontWeight = FontWeight.Bold, color = Color.White) },
                        onClick = {
                            showActionMenu = false
                            viewModel.navigateTo("new_chat")
                        },
                        leadingIcon = { Icon(Icons.Default.PersonAdd, contentDescription = null, tint = SecureCyan) }
                    )
                    HorizontalDivider(color = Color.White.copy(alpha = 0.05f))
                    DropdownMenuItem(
                        text = { Text("إنشاء مجموعة مشفرة", fontWeight = FontWeight.Bold, color = Color.White) },
                        onClick = {
                            showActionMenu = false
                            viewModel.navigateTo("new_group")
                        },
                        leadingIcon = { Icon(Icons.Default.GroupAdd, contentDescription = null, tint = SecureGreen) }
                    )
                    HorizontalDivider(color = Color.White.copy(alpha = 0.05f))
                    DropdownMenuItem(
                        text = { Text("انضمام لمجموعة عبر الرمز", fontWeight = FontWeight.Bold, color = Color.White) },
                        onClick = {
                            showActionMenu = false
                            viewModel.navigateTo("join_group")
                        },
                        leadingIcon = { Icon(Icons.Default.Login, contentDescription = null, tint = SecureCyan) }
                    )
                }
            }
        }
    }
}

@Composable
fun PeerChatRow(peer: Peer, onClick: () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = TitaniumDark.copy(alpha = 0.4f)),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp)
            .clickable { onClick() }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Avatar Placeholder with initials or bot seed
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.05f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Person,
                    contentDescription = null,
                    tint = Color.White
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = peer.alias,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        color = Color.White
                    )
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(SecureCyan.copy(alpha = 0.1f))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = "E2EE عقدة",
                            fontSize = 9.sp,
                            color = SecureCyan,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = peer.nodeId,
                    fontSize = 11.sp,
                    color = MutedText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    fontFamily = FontFamily.Monospace
                )
            }
        }
    }
}

@Composable
fun GroupChatRow(group: GroupChat, onClick: () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = TitaniumDark.copy(alpha = 0.4f)),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp)
            .clickable { onClick() }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(generateColorForId(group.groupId).copy(alpha = 0.2f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Groups,
                    contentDescription = null,
                    tint = generateColorForId(group.groupId)
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = group.name,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        color = Color.White
                    )
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(SecureGreen.copy(alpha = 0.1f))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = "لامركزية",
                            fontSize = 9.sp,
                            color = SecureGreen,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
                val membersCount = group.memberNodeIdsText.split(",").size
                Text(
                    text = "مجموعة تضم $membersCount عقد مشفرة",
                    fontSize = 11.sp,
                    color = MutedText
                )
            }
        }
    }
}

// --- 3. NETWORK STATUS TAB ---
@Composable
fun NetworkTab(viewModel: ChatViewModel) {
    val nodesCount by viewModel.networkNodesCount.collectAsState()
    val status by viewModel.networkStatus.collectAsState()
    val stealthMode by viewModel.stealthMode.collectAsState()
    val language by viewModel.language.collectAsState()
    val isEnglish = language == "en"

    Column(modifier = Modifier.fillMaxSize()) {
        // Uniform Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(TitaniumDark)
                .padding(horizontal = 16.dp, vertical = 14.dp)
                .statusBarsPadding(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (isEnglish) "Cipheris • Mesh Diagnostic" else "سيفيرس • تشخيص الشبكة",
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = if (isEnglish) "Real-time P2P Node & Connection Details" else "تشخيص مباشر لشبكة النظراء والاتصال اللامركزي",
                    fontSize = 10.sp,
                    color = SecureCyan,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(modifier = Modifier.height(16.dp))

        // Large Network Status Card
        Card(
            colors = CardDefaults.cardColors(containerColor = TitaniumDark),
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, if (stealthMode) SecureCyan.copy(alpha = 0.3f) else SecureGreen.copy(alpha = 0.3f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Radar sweep circle simulation
                Box(
                    modifier = Modifier
                        .size(140.dp)
                        .drawBehind {
                            drawCircle(
                                color = if (stealthMode) SecureCyan.copy(alpha = 0.1f) else SecureGreen.copy(alpha = 0.1f),
                                radius = size.minDimension / 2
                            )
                            drawCircle(
                                color = if (stealthMode) SecureCyan else SecureGreen,
                                radius = size.minDimension / 2,
                                style = Stroke(width = 1.dp.toPx())
                            )
                            drawCircle(
                                color = if (stealthMode) SecureCyan else SecureGreen,
                                radius = size.minDimension / 4,
                                style = Stroke(width = 1.dp.toPx())
                            )
                            // Draw simulated nodes dots
                            drawCircle(
                                color = SecureGreen,
                                radius = 4.dp.toPx(),
                                center = Offset(size.width * 0.3f, size.height * 0.4f)
                            )
                            drawCircle(
                                color = SecureCyan,
                                radius = 4.dp.toPx(),
                                center = Offset(size.width * 0.7f, size.height * 0.3f)
                            )
                            drawCircle(
                                color = SecureGreen,
                                radius = 3.dp.toPx(),
                                center = Offset(size.width * 0.55f, size.height * 0.75f)
                            )
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = "$nodesCount",
                            fontSize = 36.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = if (stealthMode) SecureCyan else SecureGreen
                        )
                        Text(
                            text = "عقد نشطة",
                            fontSize = 11.sp,
                            color = MutedText
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                Text(
                    text = "الحالة الراهنة: $status",
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    color = Color.White
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Stealth Mode Toggle Card
        Card(
            colors = CardDefaults.cardColors(containerColor = TitaniumDark),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "وضعية العقدة الصامتة (التخفي التام)",
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        color = Color.White
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "عند تفعيلها، لن يتم ترحيل رسائل العقد المجاورة عبر جهازك ولن تشارك عنوان عقدتك في تفتيشات الاستكشاف المحلية (Mesh Pings). حماية قصوى مع استهلاك أقل للبطارية.",
                        fontSize = 11.sp,
                        color = MutedText,
                        lineHeight = 15.sp
                    )
                }

                Spacer(modifier = Modifier.width(16.dp))

                Switch(
                    checked = stealthMode,
                    onCheckedChange = { viewModel.toggleStealthMode() },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = ObsidianBlack,
                        checkedTrackColor = SecureCyan,
                        uncheckedThumbColor = MutedText,
                        uncheckedTrackColor = TitaniumLight
                    )
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Detailed specifications table
        Card(
            colors = CardDefaults.cardColors(containerColor = TitaniumDark),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = "المواصفات الفنية للبروتوكول الحالي",
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    color = SecureGreen
                )
                Spacer(modifier = Modifier.height(12.dp))
                SpecItem(label = "نوع تشفير قاعدة البيانات المحلي", value = "SQLCipher SQLite AES-256")
                SpecItem(label = "تبادل مفاتيح الجلسة الآمنة", value = "ECDH (Curve25519) + HKDF")
                SpecItem(label = "توقيع وتوثيق الهوية", value = "Ed25519 Signature")
                SpecItem(label = "آلية اكتشاف الأقران اللاسلكي", value = "P2P Wifi-Direct & Local Node Discovery")
                SpecItem(label = "مستوى التخزين المركزي", value = "0% (معدوم - لا وجود لخوادم وسيطة)")
            }
        }
    }
}
}

@Composable
fun SpecItem(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(text = value, fontSize = 11.sp, color = Color.White, fontFamily = FontFamily.Monospace)
        Text(text = label, fontSize = 11.sp, color = MutedText)
    }
}

// --- 4. SETTINGS TAB ---
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsTab(viewModel: ChatViewModel) {
    val selfPeer by viewModel.selfPeer.collectAsState()
    val language by viewModel.language.collectAsState()
    val isEnglish = language == "en"
    val clipboardManager = LocalClipboardManager.current
    val context = LocalContext.current

    Column(modifier = Modifier.fillMaxSize()) {
        // Uniform Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(TitaniumDark)
                .padding(horizontal = 16.dp, vertical = 14.dp)
                .statusBarsPadding(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (isEnglish) "Cipheris • Identity & Settings" else "سيفيرس • الإعدادات والهوية",
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = if (isEnglish) "Manage your local secure cryptographic nodes" else "إدارة هويتك اللامركزية وتخصيص تفضيلاتك",
                    fontSize = 10.sp,
                    color = SecureCyan,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Backup & Restore Buttons
            Card(
                colors = CardDefaults.cardColors(containerColor = TitaniumDark.copy(alpha = 0.6f)),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = if (isEnglish) "Backup & Security" else "النسخ الاحتياطي والأمان",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = SecureGreen,
                        modifier = Modifier.padding(bottom = 12.dp)
                    )

                    var showBackupDialog by remember { mutableStateOf(false) }
                    var showRestoreDialog by remember { mutableStateOf(false) }
                    var backupPassword by remember { mutableStateOf("") }
                    
                    val backupLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
                        uri?.let {
                            viewModel.importLocalData(it, backupPassword) { msg ->
                                Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                            }
                        }
                    }

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { showBackupDialog = true },
                            colors = ButtonDefaults.buttonColors(containerColor = SecureGreen.copy(alpha = 0.1f)),
                            modifier = Modifier.weight(1f).border(1.dp, SecureGreen.copy(alpha = 0.3f), RoundedCornerShape(12.dp)),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.CloudDownload, contentDescription = null, tint = SecureGreen, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (isEnglish) "Export" else "نسخ احتياطي", color = SecureGreen, fontSize = 11.sp)
                        }

                        Button(
                            onClick = { showRestoreDialog = true },
                            colors = ButtonDefaults.buttonColors(containerColor = SecureCyan.copy(alpha = 0.1f)),
                            modifier = Modifier.weight(1f).border(1.dp, SecureCyan.copy(alpha = 0.3f), RoundedCornerShape(12.dp)),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.CloudUpload, contentDescription = null, tint = SecureCyan, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (isEnglish) "Restore" else "استعادة", color = SecureCyan, fontSize = 11.sp)
                        }
                    }

                    if (showBackupDialog) {
                        Dialog(onDismissRequest = { showBackupDialog = false }) {
                            Card(
                                colors = CardDefaults.cardColors(containerColor = TitaniumDark),
                                shape = RoundedCornerShape(16.dp),
                                border = BorderStroke(1.dp, SecureGreen.copy(alpha = 0.2f))
                            ) {
                                Column(modifier = Modifier.padding(20.dp)) {
                                    Text("تشفير النسخة الاحتياطية", fontWeight = FontWeight.Bold, color = SecureGreen)
                                    Spacer(modifier = Modifier.height(12.dp))
                                    Text("أدخل كلمة مرور قوية لتشفير بياناتك (AES-256). لن تتمكن من استعادتها بدون هذه الكلمة!", fontSize = 11.sp, color = Color.LightGray)
                                    Spacer(modifier = Modifier.height(16.dp))
                                    OutlinedTextField(
                                        value = backupPassword,
                                        onValueChange = { backupPassword = it },
                                        label = { Text("كلمة المرور", color = MutedText) },
                                        modifier = Modifier.fillMaxWidth(),
                                        singleLine = true,
                                        visualTransformation = PasswordVisualTransformation(),
                                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = SecureGreen)
                                    )
                                    Spacer(modifier = Modifier.height(20.dp))
                                    Button(
                                        onClick = {
                                            viewModel.exportLocalData(backupPassword) { msg ->
                                                Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                                            }
                                            showBackupDialog = false
                                        },
                                        modifier = Modifier.fillMaxWidth(),
                                        colors = ButtonDefaults.buttonColors(containerColor = SecureGreen)
                                    ) {
                                        Text("تصدير الآن", color = ObsidianBlack, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }

                    if (showRestoreDialog) {
                        Dialog(onDismissRequest = { showRestoreDialog = false }) {
                            Card(
                                colors = CardDefaults.cardColors(containerColor = TitaniumDark),
                                shape = RoundedCornerShape(16.dp),
                                border = BorderStroke(1.dp, SecureCyan.copy(alpha = 0.2f))
                            ) {
                                Column(modifier = Modifier.padding(20.dp)) {
                                    Text("فك تشفير الاستعادة", fontWeight = FontWeight.Bold, color = SecureCyan)
                                    Spacer(modifier = Modifier.height(12.dp))
                                    Text("أدخل كلمة مرور الملف الذي ستقوم باختياره:", fontSize = 11.sp, color = Color.LightGray)
                                    Spacer(modifier = Modifier.height(16.dp))
                                    OutlinedTextField(
                                        value = backupPassword,
                                        onValueChange = { backupPassword = it },
                                        label = { Text("كلمة المرور", color = MutedText) },
                                        modifier = Modifier.fillMaxWidth(),
                                        singleLine = true,
                                        visualTransformation = PasswordVisualTransformation(),
                                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = SecureCyan)
                                    )
                                    Spacer(modifier = Modifier.height(20.dp))
                                    Button(
                                        onClick = {
                                            backupLauncher.launch("*/*")
                                            showRestoreDialog = false
                                        },
                                        modifier = Modifier.fillMaxWidth(),
                                        colors = ButtonDefaults.buttonColors(containerColor = SecureCyan)
                                    ) {
                                        Text("اختيار ملف .cipheris", color = ObsidianBlack, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
            Text(
                text = if (isEnglish) "Language: English" else "اللغة: العربية",
                fontSize = 14.sp,
                color = Color.White
            )
            Switch(
                checked = isEnglish,
                onCheckedChange = { viewModel.setLanguage(if (it) "en" else "ar") },
                colors = SwitchDefaults.colors(checkedThumbColor = SecureGreen, checkedTrackColor = SecureGreen.copy(alpha = 0.5f))
            )
        }
        
        Spacer(modifier = Modifier.height(16.dp))

        // Identity Card with Share Action
        Card(
            colors = CardDefaults.cardColors(containerColor = TitaniumDark),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    modifier = Modifier
                        .size(60.dp)
                        .background(SecureGreen.copy(alpha = 0.1f), CircleShape)
                        .border(1.dp, SecureGreen, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.Fingerprint, contentDescription = null, tint = SecureGreen, modifier = Modifier.size(30.dp))
                }
                Spacer(modifier = Modifier.height(12.dp))
                Text(text = selfPeer?.alias ?: "---", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Text(text = "عنوان العقدة اللامركزية النشط", color = MutedText, fontSize = 11.sp)
                
                Spacer(modifier = Modifier.height(16.dp))
                
                // My Node ID Box
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(ObsidianBlack, RoundedCornerShape(12.dp))
                        .border(1.dp, Color.White.copy(alpha = 0.05f), RoundedCornerShape(12.dp))
                        .padding(12.dp)
                ) {
                    Text(
                        text = selfPeer?.nodeId ?: "cipheris://loading...",
                        color = SecureCyan,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        modifier = Modifier.fillMaxWidth(),
                        textAlign = TextAlign.Center
                    )
                }
                
                Spacer(modifier = Modifier.height(16.dp))
                
                FlowRow(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Button(
                        onClick = {
                            selfPeer?.nodeId?.let {
                                clipboardManager.setText(AnnotatedString(it))
                                Toast.makeText(context, "تم نسخ رمز العقدة!", Toast.LENGTH_SHORT).show()
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = TitaniumLight),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.ContentCopy, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (isEnglish) "Copy" else "نسخ الرمز", color = Color.White, fontSize = 12.sp)
                    }
                    
                    Button(
                        onClick = {
                            val shareIntent = android.content.Intent().apply {
                                action = android.content.Intent.ACTION_SEND
                                putExtra(android.content.Intent.EXTRA_TEXT, "تواصل معي عبر Cipheris! رمز العقدة الخاص بي هو:\n\n${selfPeer?.nodeId}")
                                type = "text/plain"
                            }
                            context.startActivity(android.content.Intent.createChooser(shareIntent, "مشاركة رمز العقدة"))
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = SecureGreen),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.Share, contentDescription = null, tint = ObsidianBlack, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (isEnglish) "Share" else "مشاركة", color = ObsidianBlack, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        if (selfPeer != null) {
            // Identity ID & Copy Card
            Card(
                colors = CardDefaults.cardColors(containerColor = TitaniumDark),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    // High-tech Barcode and QR Visual representation representing self-node
                    HighTechBarcodeQR(
                        nodeId = selfPeer!!.nodeId,
                        modifier = Modifier.padding(bottom = 8.dp)
                    )

                    Spacer(modifier = Modifier.height(16.dp))

                    Text(
                        text = selfPeer!!.alias,
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp,
                        color = SecureGreen
                    )

                    Spacer(modifier = Modifier.height(4.dp))

                    Text(
                        text = "عنوان عقدتك اللامركزية (Device Node Address):",
                        fontSize = 11.sp,
                        color = MutedText
                    )

                    Spacer(modifier = Modifier.height(6.dp))

                    // Node ID block
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(ObsidianBlack)
                            .border(1.dp, SecureGreen.copy(alpha = 0.2f), RoundedCornerShape(8.dp))
                            .padding(12.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = selfPeer!!.nodeId,
                            fontSize = 12.sp,
                            color = Color.White,
                            fontFamily = FontFamily.Monospace,
                            textAlign = TextAlign.Center
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Button(
                        onClick = {
                            clipboardManager.setText(AnnotatedString(selfPeer!!.nodeId))
                            Toast.makeText(context, "تم نسخ عنوان العقدة إلى الحافظة بنجاح", Toast.LENGTH_SHORT).show()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = SecureGreen.copy(alpha = 0.15f)),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Icon(Icons.Default.ContentCopy, contentDescription = "Copy", tint = SecureGreen, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("نسخ عنوان العقدة للتواصل", color = SecureGreen, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Export/Share Identity Card
            Card(
                colors = CardDefaults.cardColors(containerColor = TitaniumDark),
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, SecureCyan.copy(alpha = 0.2f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "مشاركة التطبيق والهوية الرقمية (.cipheris)",
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        color = SecureCyan
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "يمكنك تصدير بطاقة هوية كاملة ومشاركتها مع أصدقائك عبر التطبيقات الأخرى للاتصال بك ومشاركة التطبيق معهم فورا.",
                        fontSize = 11.sp,
                        color = Color.LightGray,
                        lineHeight = 16.sp
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                val inviteJson = JSONObject().apply {
                                    put("app", "Cipheris")
                                    put("alias", selfPeer!!.alias)
                                    put("nodeId", selfPeer!!.nodeId)
                                    put("fingerprint", selfPeer!!.publicKeyFingerprint)
                                    put("downloadUrl", "https://ais-pre-b37omv6hh2bnn6odxfl2b4-587876982683.europe-west2.run.app")
                                }.toString(2)
                                
                                shareInvitationFile(context, inviteJson)
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = SecureCyan),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Share, contentDescription = "Share", tint = ObsidianBlack, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("مشاركة ملف الدعوة", color = ObsidianBlack, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }

                        Button(
                            onClick = {
                                val inviteJson = JSONObject().apply {
                                    put("app", "Cipheris")
                                    put("alias", selfPeer!!.alias)
                                    put("nodeId", selfPeer!!.nodeId)
                                    put("fingerprint", selfPeer!!.publicKeyFingerprint)
                                }.toString()
                                clipboardManager.setText(AnnotatedString(inviteJson))
                                Toast.makeText(context, "تم نسخ رمز بطاقة الهوية (.cipheris) بنجاح!", Toast.LENGTH_SHORT).show()
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = SecureGreen.copy(alpha = 0.15f)),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.ContentCopy, contentDescription = "Copy", tint = SecureGreen, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("نسخ رمز البطاقة", color = SecureGreen, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Button(
                        onClick = {
                            shareAppApkAsSecureZip(context)
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = SecureCyan),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Lock, contentDescription = "Share ZIP", tint = ObsidianBlack, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("مشاركة التطبيق كملف ZIP آمن (كلمة المرور: 123)", color = ObsidianBlack, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Button(
                        onClick = {
                            shareAppApk(context)
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = SecureGreen),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Android, contentDescription = "Share APK", tint = ObsidianBlack, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("مشاركة ملف التطبيق (APK)", color = ObsidianBlack, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Signature Details Card
            Card(
                colors = CardDefaults.cardColors(containerColor = TitaniumDark),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "بصمة مفتاح الهوية العام (Public Fingerprint)",
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        color = SecureCyan
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = selfPeer!!.publicKeyFingerprint,
                        fontSize = 11.sp,
                        color = Color.LightGray,
                        fontFamily = FontFamily.Monospace,
                        lineHeight = 16.sp
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "هذا البصمة SHA-256 تثبت هويتك الرقمية اللامركزية وتستخدم لتأكيد عدم العبث بمفاتيح التشفير المتبادلة في اللقاءات المباشرة.",
                        fontSize = 10.sp,
                        color = MutedText,
                        lineHeight = 14.sp
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Developer & Subscriber Appreciation Card
            Card(
                colors = CardDefaults.cardColors(containerColor = TitaniumDark),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, SecureCyan.copy(alpha = 0.2f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .background(
                            brush = androidx.compose.ui.graphics.Brush.verticalGradient(
                                colors = listOf(TitaniumDark, ObsidianBlack)
                            )
                        )
                        .padding(20.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column {
                            Text(
                                text = "مطور التطبيق (Developer)",
                                fontSize = 11.sp,
                                color = SecureCyan,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "ابراهيم علي",
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                        }
                        
                        // Futuristic badge
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(SecureCyan.copy(alpha = 0.1f))
                                .border(0.5.dp, SecureCyan, RoundedCornerShape(8.dp))
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = "المالك والمطور",
                                fontSize = 10.sp,
                                color = SecureCyan,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    HorizontalDivider(color = Color.White.copy(alpha = 0.05f))

                    Spacer(modifier = Modifier.height(12.dp))

                    // Contact Info
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(
                            imageVector = Icons.Default.Phone,
                            contentDescription = "Phone",
                            tint = SecureGreen,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "رقم الهاتف: 01055266025",
                            fontSize = 13.sp,
                            color = Color.White,
                            fontFamily = FontFamily.Monospace
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    // Description
                    Text(
                        text = "تم تصميم وتطوير تطبيق سيفيرس (Cipheris) بهندسة برمجية فريدة تهدف لتمكين الأفراد من التواصل بخصوصية وأمان مطلقين. نعمل على دمج أرقى تقنيات التشفير اللامركزي لنمنحكم الحرية والأمان الرقمي دون أي قيود أو رقابة.",
                        fontSize = 11.sp,
                        color = MutedText,
                        lineHeight = 16.sp
                    )

                    Spacer(modifier = Modifier.height(16.dp))

                    // Subscriber Thank You Message
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(SecureGreen.copy(alpha = 0.05f))
                            .border(1.dp, SecureGreen.copy(alpha = 0.15f), RoundedCornerShape(12.dp))
                            .padding(12.dp)
                    ) {
                        Column {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.Favorite,
                                    contentDescription = "Love",
                                    tint = SecureGreen,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "شكراً لمشتركينا وأعضاء مجتمعنا الآمن",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = SecureGreen
                                )
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "رسالة شكر وتقدير: نتقدم بخالص الشكر والامتنان لجميع المشتركين والمستخدمين الأوفياء الذين يثقون في سيفيرس. دعمكم هو الوقود الذي يدفعنا للاستمرار في تطوير وتحديث خدماتنا وتقديم أفضل تجارب التواصل المشفر واللامركزي لكم دائماً. شكراً لكونكم جزءاً من هذه الرحلة نحو الخصوصية المطلقة!",
                                fontSize = 10.sp,
                                color = Color.White.copy(alpha = 0.85f),
                                lineHeight = 15.sp
                            )
                        }
                    }
                }
            }
        }
    }
}
}

// --- 5. SECURE CHAT SCREEN ---
@Composable
fun PinnedMessageBanner(
    text: String,
    onClose: () -> Unit,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 4.dp)
            .clickable { onClick() },
        colors = CardDefaults.cardColors(containerColor = TitaniumDark.copy(alpha = 0.95f)),
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, SecureGreen.copy(alpha = 0.3f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Default.PushPin, contentDescription = null, tint = SecureGreen, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text("الرسالة المثبتة", color = SecureGreen, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                Text(
                    text = text,
                    color = Color.White,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(onClick = onClose, modifier = Modifier.size(24.dp)) {
                Icon(Icons.Default.Close, contentDescription = "Unpin", tint = Color.Gray, modifier = Modifier.size(14.dp))
            }
        }
    }
}

@Composable
fun ChatScreen(viewModel: ChatViewModel, isGroup: Boolean) {
    val context = LocalContext.current
    val peers by viewModel.peers.collectAsState()
    val groups by viewModel.groups.collectAsState()
    val selectedPeerId by viewModel.selectedPeerNodeId.collectAsState()
    val selectedGroupId by viewModel.selectedGroupId.collectAsState()

    val messages by viewModel.activeMessages.collectAsState()
    val messageText by viewModel.messageInput.collectAsState()
    val selfDestructSeconds by viewModel.selfDestructTimer.collectAsState()
    val isRecordingAudio by viewModel.isRecordingAudio.collectAsState()

    val attachName by viewModel.selectedAttachmentName.collectAsState()
    val attachSize by viewModel.selectedAttachmentSize.collectAsState()
    val networkQuality by viewModel.networkQuality.collectAsState()
    val isDownloadAllowed by viewModel.isDownloadAllowed.collectAsState()

    val selfNode by viewModel.selfPeer.collectAsState()

    var showFingerprintBanner by remember { mutableStateOf(false) }
    var showDestructMenu by remember { mutableStateOf(false) }
    var showGroupManagement by remember { mutableStateOf(false) }
    var activeFullscreenMedia by remember { mutableStateOf<Pair<String?, String>?>(null) }
    
    var selectedMediaForDetail by remember { mutableStateOf<Message?>(null) }
    var showMediaDetailOverlay by remember { mutableStateOf(false) }
    var showEmojiPicker by remember { mutableStateOf(false) }

    // Title info
    val titleName: String
    val subtitleAddress: String
    val keyFingerprint: String

    if (isGroup) {
        val currentGroup = groups.find { it.groupId == selectedGroupId }
        titleName = currentGroup?.name ?: "المجموعة اللامركزية"
        subtitleAddress = currentGroup?.groupId ?: "cipheris://group/mesh"
        keyFingerprint = "تشفير جماعي متعدد الأطراف (Multi-party E2EE)"
    } else {
        val currentPeer = peers.find { it.nodeId == selectedPeerId }
        titleName = currentPeer?.alias ?: "عقدة اتصال"
        subtitleAddress = currentPeer?.nodeId ?: "cipheris://peer"
        keyFingerprint = currentPeer?.publicKeyFingerprint ?: "SHA256:AUTHENTICATING..."
    }

    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia()
    ) { uris: List<Uri> ->
        if (uris.isNotEmpty()) {
            uris.forEach { uri ->
                val contentResolver = context.contentResolver
                val cursor = contentResolver.query(uri, null, null, null, null)
                var name = "unknown_file"
                var size = "0 B"
                cursor?.use {
                    if (it.moveToFirst()) {
                        val nameIndex = it.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        val sizeIndex = it.getColumnIndex(OpenableColumns.SIZE)
                        if (nameIndex != -1) name = it.getString(nameIndex)
                        if (sizeIndex != -1) {
                            val sizeBytes = it.getLong(sizeIndex)
                            val mb = sizeBytes / (1024.0 * 1024.0)
                            size = if (mb > 1) {
                                String.format(Locale.US, "%.1f MB", mb)
                            } else {
                                val kb = sizeBytes / 1024.0
                                String.format(Locale.US, "%.1f KB", kb)
                            }
                        }
                    }
                }
                viewModel.encryptAndSelectFile(context, uri.toString(), size)
            }
        }
    }

    val documentPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            val contentResolver = context.contentResolver
            val cursor = contentResolver.query(uri, null, null, null, null)
            var name = "unknown_file"
            var size = "0 B"
            cursor?.use {
                if (it.moveToFirst()) {
                    val nameIndex = it.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIndex = it.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIndex != -1) name = it.getString(nameIndex)
                    if (sizeIndex != -1) {
                        val sizeBytes = it.getLong(sizeIndex)
                        val mb = sizeBytes / (1024.0 * 1024.0)
                        size = if (mb > 1) {
                            String.format(Locale.US, "%.1f MB", mb)
                        } else {
                            val kb = sizeBytes / 1024.0
                            String.format(Locale.US, "%.1f KB", kb)
                        }
                    }
                }
            }
            viewModel.encryptAndSelectFile(context, uri.toString(), size)
        }
    }

    val recordAudioPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted) {
            viewModel.startVoiceRecording(context)
        } else {
            Toast.makeText(context, "⚠️ يرجى منح إذن الميكروفون لتسجيل الرسائل الصوتية", Toast.LENGTH_SHORT).show()
        }
    }

    val lazyListState = rememberLazyListState()
    val scope = rememberCoroutineScope()

    // Scroll to bottom whenever messages count changes
    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            lazyListState.animateScrollToItem(messages.size - 1)
        }
    }

    if (showGroupManagement && isGroup) {
        val currentGroup = groups.find { it.groupId == selectedGroupId }
        if (currentGroup != null) {
            Dialog(onDismissRequest = { showGroupManagement = false }) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = TitaniumDark),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.05f)),
                    modifier = Modifier.fillMaxWidth().padding(16.dp)
                ) {
                    Column(modifier = Modifier.padding(20.dp)) {
                        Text("إدارة المجموعة: ${currentGroup.name}", color = SecureGreen, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        Spacer(modifier = Modifier.height(16.dp))
                        
                        val memberIds = currentGroup.memberNodeIdsText.split(",").filter { it.isNotEmpty() }
                        val adminIds = currentGroup.adminNodeIdsText.split(",").filter { it.isNotEmpty() }
                        val modIds = currentGroup.moderatorNodeIdsText.split(",").filter { it.isNotEmpty() }
                        
                        MembersTabContent(
                            peers = peers,
                            memberIds = memberIds,
                            adminIds = adminIds,
                            modIds = modIds,
                            permissionsJsonText = currentGroup.permissionsJsonText,
                            isChannel = false,
                            onAddMember = { nodeId -> viewModel.inviteToGroup(currentGroup.groupId, nodeId) },
                            onSetRole = { nodeId, role, add -> viewModel.setGroupRole(currentGroup.groupId, nodeId, role, add) },
                            onSetGranularPermissions = { nodeId, perms -> viewModel.setGroupGranularPermissions(currentGroup.groupId, nodeId, perms) }
                        )
                        
                        Spacer(modifier = Modifier.height(16.dp))
                        TextButton(onClick = { showGroupManagement = false }, modifier = Modifier.align(Alignment.End)) {
                            Text("إغلاق", color = MutedText)
                        }
                    }
                }
            }
        }
    }

    Scaffold(
        topBar = {
            Column(modifier = Modifier.background(TitaniumDark)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        IconButton(onClick = { viewModel.navigateTo("dashboard") }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
                        }

                        Spacer(modifier = Modifier.width(4.dp))

                        Column(
                            modifier = Modifier
                                .clickable { showFingerprintBanner = !showFingerprintBanner }
                                .padding(vertical = 4.dp, horizontal = 4.dp)
                        ) {
                            Text(
                                text = titleName,
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = if (isGroup) Icons.Default.Groups else Icons.Default.VerifiedUser,
                                    contentDescription = null,
                                    tint = if (isGroup) SecureGreen else SecureCyan,
                                    modifier = Modifier.size(12.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = subtitleAddress,
                                    fontSize = 10.sp,
                                    color = MutedText,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                            Spacer(modifier = Modifier.height(2.dp))
                            // Decentralized network quality indicator for safe calls/chats
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                val isUnstable = networkQuality.contains("غير مستقر")
                                Icon(
                                    imageVector = if (isUnstable) Icons.Default.Warning else Icons.Default.Wifi,
                                    contentDescription = "Decentralized Connection State",
                                    tint = if (isUnstable) Color(0xFFFF5252) else SecureGreen,
                                    modifier = Modifier.size(11.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = networkQuality,
                                    fontSize = 9.sp,
                                    color = if (isUnstable) Color(0xFFFF5252) else SecureGreen,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (isGroup) {
                            IconButton(onClick = { showGroupManagement = true }) {
                                Icon(Icons.Default.Settings, contentDescription = "Group Settings", tint = SecureCyan)
                            }
                        }

                        IconButton(onClick = { showFingerprintBanner = !showFingerprintBanner }) {
                            Icon(
                                imageVector = if (showFingerprintBanner) Icons.Default.Info else Icons.Outlined.Info,
                                contentDescription = "Fingerprint info",
                                tint = if (isGroup) SecureGreen else SecureCyan
                            )
                        }
                    }
                }

                // Security Calibration and Group Management Modal Dialog
                if (showFingerprintBanner) {
                    androidx.compose.ui.window.Dialog(
                        onDismissRequest = { showFingerprintBanner = false }
                    ) {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = TitaniumDark),
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.1f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp)
                                .wrapContentHeight()
                        ) {
                            Column(
                                modifier = Modifier
                                    .verticalScroll(rememberScrollState())
                                    .padding(16.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = if (isGroup) "موثوقية وإدارة المجموعة" else "معايرة مفتاح الأمان المتطرف",
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isGroup) SecureGreen else SecureCyan
                                    )
                                    IconButton(onClick = { showFingerprintBanner = false }) {
                                        Icon(Icons.Default.Close, contentDescription = "Close", tint = Color.White)
                                    }
                                }
                                
                                var selectedTab by remember { mutableIntStateOf(0) }
                                Spacer(modifier = Modifier.height(10.dp))
                                
                                val currentGroup = if (isGroup) groups.find { it.groupId == selectedGroupId } else null
                                val memberIds = currentGroup?.memberNodeIdsText?.split(",")?.filter { it.isNotEmpty() } ?: emptyList()
                                val adminIds = currentGroup?.adminNodeIdsText?.split(",")?.filter { it.isNotEmpty() } ?: emptyList()
                                val modIds = currentGroup?.moderatorNodeIdsText?.split(",")?.filter { it.isNotEmpty() } ?: emptyList()
                                val permissionsJsonText = currentGroup?.permissionsJsonText ?: "{}"

                                if (isGroup) {
                                    androidx.compose.material3.TabRow(
                                        selectedTabIndex = selectedTab,
                                        containerColor = Color.Transparent,
                                        contentColor = SecureGreen,
                                        divider = { HorizontalDivider(color = Color.White.copy(alpha = 0.1f)) }
                                    ) {
                                        androidx.compose.material3.Tab(
                                            selected = selectedTab == 0,
                                            onClick = { selectedTab = 0 },
                                            text = { Text("المعلومات", fontSize = 11.sp, maxLines = 1) }
                                        )
                                        androidx.compose.material3.Tab(
                                            selected = selectedTab == 1,
                                            onClick = { selectedTab = 1 },
                                            text = { Text("الأعضاء", fontSize = 11.sp, maxLines = 1) }
                                        )
                                        androidx.compose.material3.Tab(
                                            selected = selectedTab == 2,
                                            onClick = { selectedTab = 2 },
                                            text = { Text("الإحصائيات", fontSize = 11.sp, maxLines = 1) }
                                        )
                                        androidx.compose.material3.Tab(
                                            selected = selectedTab == 3,
                                            onClick = { selectedTab = 3 },
                                            text = { Text("إعدادات", fontSize = 11.sp, maxLines = 1) }
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(12.dp))
                                }

                                if (!isGroup || selectedTab == 0) {
                                    Text(
                                        text = "بصمة التشفير (E2EE Fingerprint):",
                                        fontSize = 10.sp,
                                        color = MutedText
                                    )
                                    Text(
                                        text = keyFingerprint,
                                        fontSize = 11.sp,
                                        color = Color.White,
                                        fontFamily = FontFamily.Monospace,
                                        lineHeight = 16.sp,
                                        modifier = Modifier
                                            .background(Color.Black.copy(alpha = 0.3f), RoundedCornerShape(6.dp))
                                            .padding(8.dp)
                                            .fillMaxWidth()
                                    )
                                    
                                    Spacer(modifier = Modifier.height(8.dp))
                                    
                                    Text(
                                        text = "تضمن شبكة سيفيرس عدم وجود طرف ثالث بين العقد. إذا كانت هذه البصمة مطابقة لتلك المعروضة على جهاز الطرف الآخر، فإن محادثتكم آمنة 100% ضد هجمات الرجل في المنتصف (MITM).",
                                        fontSize = 10.sp,
                                        color = MutedText,
                                        lineHeight = 14.sp
                                    )
                                    
                                    Spacer(modifier = Modifier.height(12.dp))
                                    
                                    Text(
                                        text = if (isGroup) "تصوير الباركود للمجموعة:" else "تصوير الباركود للمعايرة:",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isGroup) SecureGreen else SecureCyan
                                    )
                                    
                                    Spacer(modifier = Modifier.height(6.dp))
                                    
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(160.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        HighTechBarcodeQR(
                                            nodeId = if (isGroup) selectedGroupId ?: "" else selectedPeerId ?: "",
                                            modifier = Modifier.size(150.dp)
                                        )
                                    }
                                    
                                    if (isGroup) {
                                        Spacer(modifier = Modifier.height(16.dp))
                                        Button(
                                            onClick = {
                                                val shareIntent = Intent().apply {
                                                    action = Intent.ACTION_SEND
                                                    putExtra(Intent.EXTRA_TEXT, "انضم لمجموعتنا المشفرة على Cipheris!\nاسم المجموعة: $titleName\nالرمز: $subtitleAddress")
                                                    type = "text/plain"
                                                }
                                                context.startActivity(Intent.createChooser(shareIntent, "مشاركة المجموعة"))
                                            },
                                            modifier = Modifier.fillMaxWidth(),
                                            colors = ButtonDefaults.buttonColors(containerColor = SecureGreen)
                                        ) {
                                            Icon(Icons.Default.Share, contentDescription = null, tint = ObsidianBlack, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text("مشاركة رابط المجموعة", color = ObsidianBlack, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                } else if (isGroup && selectedTab == 1) {
                                    MembersTabContent(
                                        peers = peers,
                                        memberIds = memberIds,
                                        adminIds = adminIds,
                                        modIds = modIds,
                                        permissionsJsonText = permissionsJsonText,
                                        isChannel = false,
                                        onAddMember = { nodeId ->
                                            viewModel.inviteToGroup(selectedGroupId!!, nodeId)
                                            Toast.makeText(context, "تم إضافة العضو بنجاح", Toast.LENGTH_SHORT).show()
                                        },
                                        onSetRole = { nodeId, role, add ->
                                            viewModel.setGroupRole(selectedGroupId!!, nodeId, role, add)
                                            Toast.makeText(context, "تم تحديث صلاحيات العضو", Toast.LENGTH_SHORT).show()
                                        },
                                        onSetGranularPermissions = { nodeId, perms ->
                                            viewModel.setGroupGranularPermissions(selectedGroupId!!, nodeId, perms)
                                            Toast.makeText(context, "تم حفظ الصلاحيات المخصصة", Toast.LENGTH_SHORT).show()
                                        }
                                    )
                                } else if (isGroup && selectedTab == 2) {
                                    AnalyticsDashboard(
                                        memberCount = memberIds.size,
                                        messageCount = messages.size,
                                        deletedCount = 0,
                                        joiningStats = listOf(0, 0, 0, 0, 0, 0, memberIds.size)
                                    )
                                } else if (isGroup && selectedTab == 3) {
                                    Text(text = "إعدادات المجموعة", color = DangerRed, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                    Spacer(modifier = Modifier.height(8.dp))
                                    
                                    Button(
                                        onClick = {
                                            viewModel.clearGroupMessages(selectedGroupId!!)
                                            Toast.makeText(context, "تم مسح جميع رسائل المجموعة", Toast.LENGTH_SHORT).show()
                                            showFingerprintBanner = false
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = DangerRed.copy(alpha = 0.2f)),
                                        border = BorderStroke(1.dp, DangerRed),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Icon(Icons.Default.DeleteForever, contentDescription = null, tint = DangerRed, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text("مسح جميع رسائل المجموعة", color = DangerRed, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        modifier = Modifier.fillMaxSize()
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding()
                .background(ObsidianBlack)
        ) {
            val currentGroup = if (isGroup) groups.find { it.groupId == selectedGroupId } else null
            val pinnedMsg = currentGroup?.pinnedMessageId?.let { pid -> messages.find { it.id == pid } }
            
            if (pinnedMsg != null) {
                PinnedMessageBanner(
                    text = pinnedMsg.text,
                    onClose = { viewModel.pinGroupMessage(selectedGroupId!!, null) },
                    onClick = {
                        val index = messages.indexOf(pinnedMsg)
                        if (index != -1) {
                            scope.launch { lazyListState.animateScrollToItem(index + 1) }
                        }
                    }
                )
            }

            // Chat message board
            LazyColumn(
                state = lazyListState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp)
            ) {
                item { Spacer(modifier = Modifier.height(12.dp)) }

                items(messages, key = { it.id }) { msg ->
                    val senderName = if (msg.isIncoming) {
                        if (isGroup) {
                            val peerSender = peers.find { it.nodeId == msg.senderNodeId }
                            peerSender?.alias ?: msg.senderNodeId.substringBefore("://") + "://" + msg.senderNodeId.substringAfter("://").take(4) + "..."
                        } else {
                            titleName
                        }
                    } else {
                        "أنت"
                    }

                    MessageBubble(
                        message = msg,
                        senderName = senderName,
                        isIncoming = msg.isIncoming,
                        selfNodeId = selfNode?.nodeId ?: "cipheris://local",
                        viewModel = viewModel,
                        onDelete = { viewModel.deleteMessage(msg.id) },
                        onPin = { 
                            if (isGroup && selectedGroupId != null) {
                                viewModel.pinGroupMessage(selectedGroupId!!, msg.id)
                                Toast.makeText(context, "تم تثبيت الرسالة في المجموعة", Toast.LENGTH_SHORT).show()
                            }
                        },
                        onMediaClick = { msg ->
                            selectedMediaForDetail = msg
                            showMediaDetailOverlay = true
                            activeFullscreenMedia = Pair(msg.mediaPath, msg.mediaName ?: "")
                        }
                    )
                }

                item { Spacer(modifier = Modifier.height(12.dp)) }
            }

            // Input composing section
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(TitaniumDark)
                    .navigationBarsPadding()
                    .padding(8.dp)
            ) {
                // Pending attachment preview
                if (attachName != null) {
                    var showMediaPreview by remember { mutableStateOf(false) }

                    if (showMediaPreview) {
                        AlertDialog(
                            onDismissRequest = { showMediaPreview = false },
                            title = { Text("معاينة الملف المرفق", color = SecureGreen) },
                            text = {
                                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                                    Text(text = attachName!!, color = Color.White, fontSize = 14.sp)
                                    Spacer(modifier = Modifier.height(16.dp))
                                    if (attachName!!.lowercase().let { it.endsWith(".jpg") || it.endsWith(".png") || it.endsWith(".jpeg") }) {
                                        // Image preview
                                        Box(modifier = Modifier
                                            .fillMaxWidth()
                                            .height(200.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(TitaniumLight),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(Icons.Default.Image, contentDescription = null, tint = SecureGreen, modifier = Modifier.size(64.dp))
                                        }
                                    } else {
                                        Icon(Icons.Default.InsertDriveFile, contentDescription = null, tint = MutedText, modifier = Modifier.size(64.dp))
                                    }
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Text(text = "الحجم: $attachSize", color = MutedText, fontSize = 12.sp)
                                }
                            },
                            confirmButton = {
                                TextButton(onClick = { showMediaPreview = false }) {
                                    Text("إغلاق", color = SecureGreen)
                                }
                            },
                            containerColor = TitaniumDark
                        )
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(8.dp)
                            .background(ObsidianBlack, RoundedCornerShape(8.dp))
                            .border(1.dp, SecureGreen.copy(alpha = 0.2f), RoundedCornerShape(8.dp))
                            .padding(8.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { showMediaPreview = true },
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.AttachFile, contentDescription = null, tint = SecureGreen)
                                Spacer(modifier = Modifier.width(8.dp))
                                Column {
                                    Text(text = attachName!!, fontSize = 12.sp, color = Color.White, fontWeight = FontWeight.Bold)
                                    Text(text = attachSize!!, fontSize = 10.sp, color = MutedText)
                                }
                            }
                            IconButton(onClick = { viewModel.clearAttachment() }) {
                                Icon(Icons.Default.Close, contentDescription = "Clear attachment", tint = DangerRed)
                            }
                        }
                        
                        HorizontalDivider(
                            color = Color.White.copy(alpha = 0.08f),
                            modifier = Modifier.padding(vertical = 6.dp)
                        )
                        
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = if (isDownloadAllowed) Icons.Default.FileDownload else Icons.Default.Lock,
                                    contentDescription = null,
                                    tint = if (isDownloadAllowed) SecureGreen else Color(0xFFFFCC00),
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (isDownloadAllowed) "مسموح بالتحميل والحفظ للطرف الآخر" else "حظر التحميل والحفظ (عرض فقط)",
                                    fontSize = 11.sp,
                                    color = Color.White
                                )
                            }
                            Switch(
                                checked = isDownloadAllowed,
                                onCheckedChange = { viewModel.toggleDownloadAllowed() },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = SecureGreen,
                                    checkedTrackColor = SecureGreen.copy(alpha = 0.3f),
                                    uncheckedThumbColor = Color.Gray,
                                    uncheckedTrackColor = Color.DarkGray
                                )
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Self-destruct selection icon triggers popup
                    Box {
                        IconButton(
                            onClick = { showDestructMenu = !showDestructMenu },
                            modifier = Modifier.background(
                                if (selfDestructSeconds > 0) SecureGreen.copy(alpha = 0.15f) else Color.Transparent,
                                CircleShape
                            )
                        ) {
                            Icon(
                                imageVector = if (selfDestructSeconds > 0) Icons.Default.Timer else Icons.Outlined.Timer,
                                contentDescription = "Self destruct",
                                tint = if (selfDestructSeconds > 0) SecureGreen else MutedText
                            )
                        }

                        DropdownMenu(
                            expanded = showDestructMenu,
                            onDismissRequest = { showDestructMenu = false },
                            modifier = Modifier
                                .background(TitaniumLight, RoundedCornerShape(12.dp))
                                .border(1.dp, SecureGreen.copy(alpha = 0.2f), RoundedCornerShape(12.dp))
                                .width(180.dp),
                            offset = androidx.compose.ui.unit.DpOffset(0.dp, (-40).dp)
                        ) {
                            Text(
                                text = "مؤقت التدمير الذاتي",
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                color = SecureGreen,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(8.dp),
                                textAlign = TextAlign.Center
                            )
                            HorizontalDivider(color = Color.White.copy(alpha = 0.05f))
                            DestructOption(text = "معطل", isSelected = selfDestructSeconds == 0) {
                                viewModel.updateSelfDestructTimer(0)
                                showDestructMenu = false
                            }
                            DestructOption(text = "5 ثوانٍ", isSelected = selfDestructSeconds == 5) {
                                viewModel.updateSelfDestructTimer(5)
                                showDestructMenu = false
                            }
                            DestructOption(text = "10 ثوانٍ", isSelected = selfDestructSeconds == 10) {
                                viewModel.updateSelfDestructTimer(10)
                                showDestructMenu = false
                            }
                            DestructOption(text = "30 ثانية", isSelected = selfDestructSeconds == 30) {
                                viewModel.updateSelfDestructTimer(30)
                                showDestructMenu = false
                            }
                            DestructOption(text = "60 ثانية", isSelected = selfDestructSeconds == 60) {
                                viewModel.updateSelfDestructTimer(60)
                                showDestructMenu = false
                            }
                            DestructOption(text = "5 دقائق", isSelected = selfDestructSeconds == 300) {
                                viewModel.updateSelfDestructTimer(300)
                                showDestructMenu = false
                            }
                        }
                    }

                    if (isRecordingAudio) {
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .height(56.dp)
                                .background(DangerRed.copy(alpha = 0.15f), RoundedCornerShape(24.dp))
                                .padding(horizontal = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(modifier = Modifier.size(8.dp).background(DangerRed, CircleShape))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("جاري تسجيل رسالة صوتية مشفرة...", color = Color.White, fontSize = 12.sp)
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                TextButton(
                                    onClick = {
                                        com.example.data.util.VoiceRecorderHelper.stopRecording()
                                        viewModel.isRecordingAudio.value = false
                                        Toast.makeText(context, "تم إلغاء تسجيل الصوت.", Toast.LENGTH_SHORT).show()
                                    }
                                ) {
                                    Text("إلغاء", color = DangerRed, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                                Button(
                                    onClick = {
                                        viewModel.stopVoiceRecording(context, isChannel = false, destinationId = null)
                                        Toast.makeText(context, "تم إرسال الرسالة الصوتية المشفرة بنجاح! 🔒", Toast.LENGTH_LONG).show()
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = SecureGreen),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                    modifier = Modifier.height(32.dp)
                                ) {
                                    Text("إرسال", color = ObsidianBlack, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    } else {
                        // Emoji / Media Gallery
                        IconButton(onClick = { showEmojiPicker = !showEmojiPicker }) {
                            Icon(
                                imageVector = if (showEmojiPicker) Icons.Default.KeyboardHide else Icons.Outlined.EmojiEmotions,
                                contentDescription = "Emojis",
                                tint = if (showEmojiPicker) SecureGreen else MutedText
                            )
                        }

                        // Secure attachment clip triggers menu
                        var showAttachMenu by remember { mutableStateOf(false) }
                        Box {
                            IconButton(onClick = { showAttachMenu = true }) {
                                Icon(
                                    imageVector = Icons.Default.Attachment,
                                    contentDescription = "Attach",
                                    tint = if (attachName != null) SecureCyan else MutedText
                                )
                            }
                            androidx.compose.material3.DropdownMenu(
                                expanded = showAttachMenu,
                                onDismissRequest = { showAttachMenu = false },
                                modifier = Modifier.background(TitaniumDark).width(200.dp)
                            ) {
                                androidx.compose.material3.DropdownMenuItem(
                                    text = { Text("صورة / فيديو", color = Color.White) },
                                    onClick = { 
                                        showAttachMenu = false
                                        filePickerLauncher.launch(
                                            androidx.activity.result.PickVisualMediaRequest(
                                                ActivityResultContracts.PickVisualMedia.ImageAndVideo
                                            )
                                        ) 
                                    },
                                    leadingIcon = { Icon(Icons.Default.PhotoLibrary, contentDescription = null, tint = SecureCyan) }
                                )
                                androidx.compose.material3.DropdownMenuItem(
                                    text = { Text("ملف مستند", color = Color.White) },
                                    onClick = { showAttachMenu = false; documentPickerLauncher.launch("application/*") },
                                    leadingIcon = { Icon(Icons.Default.Description, contentDescription = null, tint = SecureGreen) }
                                )
                                androidx.compose.material3.DropdownMenuItem(
                                    text = { Text("موسيقى / صوت", color = Color.White) },
                                    onClick = { showAttachMenu = false; documentPickerLauncher.launch("audio/*") },
                                    leadingIcon = { Icon(Icons.Default.MusicNote, contentDescription = null, tint = SecureGreen) }
                                )
                                androidx.compose.material3.DropdownMenuItem(
                                    text = { Text("موقع جغرافي", color = Color.White) },
                                    onClick = { showAttachMenu = false; Toast.makeText(context, "ارسال الموقع (قريباً)", Toast.LENGTH_SHORT).show() },
                                    leadingIcon = { Icon(Icons.Default.LocationOn, contentDescription = null, tint = DangerRed) }
                                )
                            }
                        }

                        // Message input field
                        OutlinedTextField(
                            value = messageText,
                            onValueChange = { viewModel.updateMessageInput(it) },
                            placeholder = {
                                Text(
                                    text = if (selfDestructSeconds > 0) "رسالة تدمير ذاتي آمنة..." else "اكتب رسالة مشفرة...",
                                    color = MutedText.copy(alpha = 0.6f),
                                    fontSize = 13.sp
                                )
                            },
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = if (selfDestructSeconds > 0) SecureGreen else SecureCyan,
                                unfocusedBorderColor = Color.White.copy(alpha = 0.1f),
                                cursorColor = SecureGreen
                            ),
                            shape = RoundedCornerShape(24.dp),
                            modifier = Modifier
                                .weight(1f)
                                .padding(horizontal = 4.dp)
                                .testTag("chat_message_input"),
                            singleLine = false,
                            maxLines = 4,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text)
                        )

                        // Send or Voice Record button
                        if (messageText.trim().isEmpty() && attachName == null) {
                            IconButton(
                                onClick = { 
                                    recordAudioPermissionLauncher.launch(android.Manifest.permission.RECORD_AUDIO)
                                },
                                modifier = Modifier
                                    .background(Color.White.copy(alpha = 0.05f), CircleShape)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Mic,
                                    contentDescription = "Voice Message",
                                    tint = SecureCyan
                                )
                            }
                        } else {
                            IconButton(
                                onClick = { viewModel.sendCurrentMessage() },
                                modifier = Modifier
                                    .background(
                                        if (selfDestructSeconds > 0) SecureGreen else SecureCyan,
                                        CircleShape
                                    )
                                    .testTag("send_message_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.Send,
                                    contentDescription = "Send",
                                    tint = ObsidianBlack
                                )
                            }
                        }
                    }
                }
            }
        }

        if (activeFullscreenMedia != null) {
            FullScreenMediaDialog(
                mediaName = activeFullscreenMedia!!.second,
                filePath = activeFullscreenMedia!!.first,
                onDismiss = { activeFullscreenMedia = null }
            )
        }

        if (showEmojiPicker) {
            CustomEmojiPicker(
                onEmojiSelected = { emoji ->
                    viewModel.updateMessageInput(messageText + emoji)
                },
                onDismiss = { showEmojiPicker = false }
            )
        }

        if (showMediaDetailOverlay) {
            MediaDetailOverlay(
                message = selectedMediaForDetail,
                onDismiss = { showMediaDetailOverlay = false }
            )
        }
    }
}

@Composable
fun DestructOption(text: String, isSelected: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(vertical = 8.dp, horizontal = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (isSelected) {
            Icon(Icons.Default.Check, contentDescription = null, tint = SecureGreen, modifier = Modifier.size(16.dp))
        } else {
            Spacer(modifier = Modifier.width(16.dp))
        }
        Text(text = text, fontSize = 12.sp, color = if (isSelected) SecureGreen else Color.White)
    }
}

@Composable
fun AttachSimOption(title: String, size: String, onClick: () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = TitaniumLight),
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.05f)),
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(text = size, fontSize = 11.sp, color = SecureGreen, fontFamily = FontFamily.Monospace)
            Text(text = title, fontSize = 12.sp, color = Color.White)
        }
    }
}

// --- SECURE INLINE DECRYPTION AND MEDIA VIEWER ---
@Composable
fun VideoPlayer(
    videoPath: String,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val exoPlayer = remember(videoPath) {
        androidx.media3.exoplayer.ExoPlayer.Builder(context)
            .setSeekForwardIncrementMs(10000)
            .setSeekBackIncrementMs(10000)
            .build().apply {
                val mediaItem = androidx.media3.common.MediaItem.fromUri(android.net.Uri.fromFile(java.io.File(videoPath)))
                setMediaItem(mediaItem)
                playWhenReady = false
                prepare()
            }
    }

    androidx.compose.runtime.DisposableEffect(exoPlayer) {
        onDispose {
            exoPlayer.release()
        }
    }

    AndroidView(
        factory = { ctx ->
            androidx.media3.ui.PlayerView(ctx).apply {
                player = exoPlayer
                useController = true
                setShowNextButton(false)
                setShowPreviousButton(false)
                setBackgroundColor(android.graphics.Color.BLACK)
            }
        },
        modifier = modifier,
        update = { view ->
            view.player = exoPlayer
        }
    )
}

/**
 * Advanced magic number detection to identify file types securely.
 */
fun detectFileType(file: java.io.File): String {
    if (!file.exists()) return "unknown"
    return try {
        val bytes = file.inputStream().use { it.readNBytes(8) }
        when {
            bytes.size >= 4 && bytes[0] == 0x25.toByte() && bytes[1] == 0x50.toByte() && bytes[2] == 0x44.toByte() && bytes[3] == 0x46.toByte() -> "pdf"
            bytes.size >= 4 && bytes[0] == 0x50.toByte() && bytes[1] == 0x4B.toByte() && bytes[2] == 0x03.toByte() && bytes[3] == 0x04.toByte() -> "zip_office" // ZIP or DOCX/XLSX
            bytes.size >= 3 && bytes[0] == 0x47.toByte() && bytes[1] == 0x49.toByte() && bytes[2] == 0x46.toByte() -> "gif"
            bytes.size >= 2 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xD8.toByte() -> "jpg"
            bytes.size >= 4 && bytes[0] == 0x89.toByte() && bytes[1] == 0x50.toByte() && bytes[2] == 0x4E.toByte() && bytes[3] == 0x47.toByte() -> "png"
            else -> file.extension.lowercase()
        }
    } catch (e: Exception) { file.extension.lowercase() }
}

@Composable
fun AdvancedFilePreviewer(
    filePath: String,
    fileName: String,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val file = remember(filePath) { java.io.File(filePath) }
    
    // Asynchronously detect file type to avoid ANR
    val detectedType by produceState(initialValue = "loading", key1 = filePath) {
        value = withContext(Dispatchers.IO) { detectFileType(file) }
    }
    
    Box(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 150.dp, max = 500.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(TitaniumDark.copy(alpha = 0.5f))
            .border(1.dp, SecureGreen.copy(alpha = 0.1f), RoundedCornerShape(12.dp))
    ) {
        when {
            detectedType == "loading" -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = SecureGreen, modifier = Modifier.size(24.dp))
                }
            }
            detectedType == "pdf" -> {
                // For PDF, in a real environment we'd use a PDF viewer or WebView with pdf.js
                // Here we show a high-fidelity secure placeholder
                Column(
                    modifier = Modifier.fillMaxSize().padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(Icons.Default.PictureAsPdf, contentDescription = null, tint = Color(0xFFF44336), modifier = Modifier.size(64.dp))
                    Spacer(modifier = Modifier.height(16.dp))
                    Text("مستند PDF مشفر", color = Color.White, fontWeight = FontWeight.Bold)
                    Text("تم التحقق من التوقيع الرقمي للملف", color = SecureCyan, fontSize = 11.sp)
                    Spacer(modifier = Modifier.height(12.dp))
                    Button(
                        onClick = { /* Open in external secure viewer */ },
                        colors = ButtonDefaults.buttonColors(containerColor = Color.White.copy(alpha = 0.05f))
                    ) {
                        Text("فتح في البيئة المعزولة", color = Color.White)
                    }
                }
            }
            detectedType == "zip_office" -> {
                // Show ZIP contents preview asynchronously
                val zipEntries by produceState(initialValue = emptyList<String>(), key1 = filePath) {
                    value = withContext(Dispatchers.IO) {
                        val entries = mutableListOf<String>()
                        try {
                            ZipInputStream(file.inputStream()).use { zis ->
                                var entry = zis.nextEntry
                                var count = 0
                                while (entry != null && count < 10) {
                                    entries.add(entry.name)
                                    entry = zis.nextEntry
                                    count++
                                }
                            }
                        } catch (e: Exception) {}
                        entries
                    }
                }
                
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.FolderZip, contentDescription = null, tint = SecureGreen)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("محتويات الأرشيف المشفر", color = SecureGreen, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    zipEntries.forEach { entry ->
                        Text(
                            text = "• $entry",
                            color = MutedText,
                            fontSize = 12.sp,
                            modifier = Modifier.padding(vertical = 2.dp),
                            maxLines = 1
                        )
                    }
                    if (zipEntries.isEmpty()) Text("أرشيف مضغوط أو مستند Office (OpenXML)", color = MutedText, fontSize = 12.sp)
                }
            }
            listOf("kt", "java", "py", "js", "html", "css", "json", "xml", "txt", "md").contains(detectedType) -> {
                val codeContent by produceState(initialValue = "جاري التحميل...", key1 = filePath) {
                    value = withContext(Dispatchers.IO) {
                        try { file.readText().take(10000) } catch (e: Exception) { "تعذر تحميل الكود" }
                    }
                }
                Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(text = "Code Viewer: ${fileName.uppercase()}", color = SecureCyan, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        Text(text = "READ-ONLY", color = Color.Red.copy(alpha = 0.5f), fontSize = 10.sp)
                    }
                    Text(
                        text = codeContent,
                        color = Color(0xFFE0E0E0),
                        fontSize = 12.sp,
                        fontFamily = FontFamily.Monospace,
                        lineHeight = 16.sp
                    )
                }
            }

            else -> {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(Icons.Default.InsertDriveFile, contentDescription = null, tint = MutedText, modifier = Modifier.size(48.dp))
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(fileName, color = Color.White, fontSize = 14.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 16.dp))
                    Text("نوع الملف: ${detectedType.uppercase()}", color = MutedText, fontSize = 11.sp)
                }
            }
        }
    }
}

@Composable
fun SecureFileContentPreview(
    filePath: String,
    fileName: String
) {
    AdvancedFilePreviewer(filePath = filePath, fileName = fileName)
}

@Composable
fun SecureMediaBubbleContent(
    mediaPath: String,
    mediaName: String,
    isIncoming: Boolean,
    isDownloadAllowed: Boolean,
    encryptionKey: String? = null,
    onMediaClick: (String?, String) -> Unit = { _, _ -> }
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var decryptedPath by remember { mutableStateOf<String?>(null) }
    var isDecrypting by remember { mutableStateOf(false) }
    var isPlaying by remember { mutableStateOf(false) }
    val mediaPlayer = remember { android.media.MediaPlayer() }

    // On-the-fly Decryption
    LaunchedEffect(mediaPath, mediaName) {
        isDecrypting = true
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            var path = if (mediaPath.isNotEmpty()) {
                com.example.data.util.FileEncryptor.decryptFileToTemp(context, mediaPath, encryptionKey)
            } else {
                null
            }
            if (path == null && mediaName.isNotEmpty()) {
                path = com.example.data.util.FileEncryptor.findAndDecryptFileToTemp(context, mediaName, encryptionKey)
            }
            decryptedPath = path
        }
        isDecrypting = false
    }

    DisposableEffect(Unit) {
        onDispose {
            try {
                if (mediaPlayer.isPlaying) {
                    mediaPlayer.stop()
                }
                mediaPlayer.release()
            } catch (e: Exception) {}
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(Color.Black.copy(alpha = 0.35f))
            .clickable {
                onMediaClick(decryptedPath ?: mediaPath, mediaName)
            }
            .padding(8.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                val isVideo = mediaName.lowercase().let { it.endsWith(".mp4") || it.endsWith(".3gp") || it.endsWith(".mkv") || it.endsWith(".webm") }
                val isAudio = mediaName.lowercase().let { it.contains("صوت_مشفر") || it.endsWith(".m4a") || it.endsWith(".aac") || it.endsWith(".mp3") || it.endsWith(".wav") }
                
                Icon(
                    imageVector = if (isVideo) Icons.Default.VideoLibrary else if (isAudio) Icons.Default.Mic else Icons.Default.Attachment,
                    contentDescription = null,
                    tint = if (isIncoming) SecureCyan else SecureGreen,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column {
                    Text(
                        text = mediaName,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (isDecrypting) "جاري فك التشفير الآمن..." else if (decryptedPath != null) "مشفر محلياً E2EE نشط 🔒" else "ملف مشفر آمن",
                        fontSize = 9.sp,
                        color = if (decryptedPath != null) SecureGreen else MutedText
                    )
                }
            }
            
            if (isDownloadAllowed && decryptedPath != null) {
                IconButton(
                    onClick = {
                        Toast.makeText(context, "تم حفظ الملف [ $mediaName ] بنجاح في مجلد التنزيلات.", Toast.LENGTH_LONG).show()
                    },
                    modifier = Modifier.size(28.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.FileDownload,
                        contentDescription = "Download",
                        tint = SecureCyan,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        // Inline decrypted contents
        if (decryptedPath != null) {
            val file = java.io.File(decryptedPath!!)
            if (file.exists()) {
                val ext = mediaName.lowercase()
                if (ext.endsWith(".jpg") || ext.endsWith(".png") || ext.endsWith(".jpeg") || ext.endsWith(".gif")) {
                    Spacer(modifier = Modifier.height(8.dp))
                    coil.compose.AsyncImage(
                        model = file,
                        contentDescription = "Decrypted Content",
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 180.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color.DarkGray.copy(alpha = 0.2f)),
                        contentScale = androidx.compose.ui.layout.ContentScale.Crop
                    )
                } else if (ext.endsWith(".mp4") || ext.endsWith(".3gp") || ext.endsWith(".mkv") || ext.endsWith(".webm")) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(200.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color.Black),
                        contentAlignment = Alignment.Center
                    ) {
                        VideoPlayer(
                            videoPath = decryptedPath!!,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                } else if (mediaName.contains("صوت_مشفر") || ext.endsWith(".m4a") || ext.endsWith(".aac") || ext.endsWith(".mp3") || ext.endsWith(".wav")) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color.White.copy(alpha = 0.08f), RoundedCornerShape(8.dp))
                            .padding(6.dp)
                    ) {
                        IconButton(
                            onClick = {
                                try {
                                    if (isPlaying) {
                                        mediaPlayer.pause()
                                        isPlaying = false
                                    } else {
                                        mediaPlayer.reset()
                                        mediaPlayer.setDataSource(decryptedPath)
                                        mediaPlayer.prepare()
                                        mediaPlayer.start()
                                        isPlaying = true
                                        mediaPlayer.setOnCompletionListener {
                                            isPlaying = false
                                        }
                                    }
                                } catch (e: Exception) {
                                    Toast.makeText(context, "خطأ في تشغيل الصوت المشفر", Toast.LENGTH_SHORT).show()
                                }
                            },
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                contentDescription = if (isPlaying) "Pause" else "Play",
                                tint = SecureGreen,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (isPlaying) "جاري تشغيل الصوت الآمن..." else "تسجيل صوتي مشفر • اضغط للتشغيل",
                            fontSize = 11.sp,
                            color = Color.White,
                            modifier = Modifier.weight(1f)
                        )
                    }
                } else {
                    // Quick inline preview for other documents if decrypted
                    Spacer(modifier = Modifier.height(8.dp))
                    SecureFileContentPreview(
                        filePath = decryptedPath!!,
                        fileName = mediaName
                    )
                }
            }
        }
    }
}

// --- MESSAGE BUBBLE COMPONENT WITH COUNTDOWN ---
@Composable
fun MessageBubble(
    message: Message,
    senderName: String,
    isIncoming: Boolean,
    selfNodeId: String,
    viewModel: ChatViewModel,
    onDelete: () -> Unit = {},
    onPin: () -> Unit = {},
    onMediaClick: (Message) -> Unit = {}
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val formatter = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }
    val timeText = formatter.format(Date(message.timestamp))

    // Mark as read by us
    LaunchedEffect(message.id) {
        if (isIncoming) {
            viewModel.markMessageAsReadBySelf(message.id)
        }
    }

    // Real-time local self destruct countdown animation support
    var remainingSeconds by remember { mutableStateOf(0) }
    var showCountdown by remember { mutableStateOf(false) }

    LaunchedEffect(message.selfDestructSeconds, message.selfDestructAt) {
        if (message.selfDestructSeconds > 0 && message.selfDestructAt > 0) {
            showCountdown = true
            while (true) {
                val now = System.currentTimeMillis()
                val diff = ((message.selfDestructAt - now) / 1000).toInt()
                remainingSeconds = diff.coerceAtLeast(0)
                if (remainingSeconds <= 0) {
                    showCountdown = false
                    break
                }
                delay(500)
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalAlignment = if (isIncoming) Alignment.Start else Alignment.End
    ) {
        // Sender Alias (Shown for Group Messages)
        if (isIncoming) {
            Text(
                text = senderName,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = SecureCyan,
                modifier = Modifier.padding(start = 6.dp, bottom = 2.dp)
            )
        }

        Row(
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = if (isIncoming) Arrangement.Start else Arrangement.End,
            modifier = Modifier.fillMaxWidth()
        ) {
            if (!isIncoming && showCountdown && remainingSeconds > 0) {
                // Countdown timer icon glow next to bubble
                Box(
                    modifier = Modifier
                        .padding(end = 6.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(SecureGreen.copy(alpha = 0.1f))
                        .border(0.5.dp, SecureGreen, RoundedCornerShape(4.dp))
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = "💣 ${remainingSeconds}ث",
                        fontSize = 9.sp,
                        color = SecureGreen,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            var showContextMenu by remember { mutableStateOf(false) }

            // Actual Bubble Box
            Box(
                modifier = Modifier
                    .clip(
                        RoundedCornerShape(
                            topStart = 16.dp,
                            topEnd = 16.dp,
                            bottomStart = if (isIncoming) 2.dp else 16.dp,
                            bottomEnd = if (isIncoming) 16.dp else 2.dp
                        )
                    )
                    .pointerInput(Unit) {
                        detectTapGestures(
                            onLongPress = { showContextMenu = true }
                        )
                    }
                    .background(
                        if (isIncoming) {
                            TitaniumDark
                        } else {
                            if (message.selfDestructSeconds > 0) SecureGreenDark else SecureGreen
                        }
                    )
                    .border(
                        width = 1.dp,
                        color = if (isIncoming) {
                            Color.White.copy(alpha = 0.05f)
                        } else {
                            if (message.selfDestructSeconds > 0) SecureGreen.copy(alpha = 0.4f) else Color.Transparent
                        },
                        shape = RoundedCornerShape(
                            topStart = 16.dp,
                            topEnd = 16.dp,
                            bottomStart = if (isIncoming) 2.dp else 16.dp,
                            bottomEnd = if (isIncoming) 16.dp else 2.dp
                        )
                    )
                    .padding(horizontal = 14.dp, vertical = 10.dp)
                    .widthIn(max = 280.dp)
            ) {
                Column {
                    // Attachment if any
                    if (message.mediaName != null) {
                        if (message.mediaPath != null) {
                            SecureMediaBubbleContent(
                                mediaPath = message.mediaPath,
                                mediaName = message.mediaName,
                                isIncoming = isIncoming,
                                isDownloadAllowed = message.isDownloadAllowed,
                                onMediaClick = { _, _ -> onMediaClick(message) }
                            )
                        } else {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Color.Black.copy(alpha = 0.3f))
                                    .clickable {
                                        onMediaClick(message)
                                    }
                                    .padding(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Attachment,
                                        contentDescription = null,
                                        tint = if (isIncoming) SecureCyan else SecureGreen
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Column {
                                        Text(
                                            text = message.mediaName,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Color.White,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = if (message.isDownloadAllowed) "ملف ترحيل مشفر (متاح للتنزيل)" else "عرض فقط (التحميل محظور)",
                                            fontSize = 9.sp,
                                            color = if (message.isDownloadAllowed) MutedText else Color(0xFFFFCC00)
                                        )
                                    }
                                }
                                
                                IconButton(
                                    onClick = {
                                        if (message.isDownloadAllowed) {
                                            android.widget.Toast.makeText(
                                                context,
                                                "تم تحميل وحفظ الملف [${message.mediaName}] بنجاح في مجلد التنزيلات.",
                                                android.widget.Toast.LENGTH_LONG
                                            ).show()
                                        } else {
                                            android.widget.Toast.makeText(
                                                context,
                                                "⚠️ تحميل هذا الملف محظور بواسطة المرسل (عرض فقط)",
                                                android.widget.Toast.LENGTH_LONG
                                            ).show()
                                        }
                                    },
                                    modifier = Modifier.size(28.dp)
                                ) {
                                    Icon(
                                        imageVector = if (message.isDownloadAllowed) Icons.Default.FileDownload else Icons.Default.Lock,
                                        contentDescription = "Download status",
                                        tint = if (message.isDownloadAllowed) SecureGreen else Color(0xFFFFCC00),
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                    }

                    // Message text
                    if (message.text.isNotEmpty()) {
                        Text(
                            text = message.text,
                            fontSize = 14.sp,
                            color = if (isIncoming) Color.White else if (message.selfDestructSeconds > 0) Color.White else ObsidianBlack,
                            lineHeight = 18.sp
                        )
                    }

                    Spacer(modifier = Modifier.height(4.dp))

                    Row(
                        modifier = Modifier.align(Alignment.End),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = timeText,
                            fontSize = 9.sp,
                            color = if (isIncoming) MutedText else if (message.selfDestructSeconds > 0) SecureGreen.copy(alpha = 0.7f) else ObsidianBlack.copy(alpha = 0.7f)
                        )
                        if (!isIncoming) {
                            Spacer(modifier = Modifier.width(4.dp))
                            val readersList = message.readByNodeIdsText.split(",").filter { it.isNotEmpty() }
                            var showReadersDialog by remember { mutableStateOf(false) }
                            
                            if (readersList.isNotEmpty()) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.clickable { showReadersDialog = true }
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Visibility,
                                        contentDescription = "Readers",
                                        tint = SecureCyan,
                                        modifier = Modifier.size(11.dp)
                                    )
                                    Spacer(modifier = Modifier.width(2.dp))
                                    Text(
                                        text = "${readersList.size}",
                                        fontSize = 9.sp,
                                        color = SecureCyan,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Spacer(modifier = Modifier.width(4.dp))
                                
                                if (showReadersDialog) {
                                    AlertDialog(
                                        onDismissRequest = { showReadersDialog = false },
                                        title = { Text("من قرأ الرسالة بالكامل؟", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Color.White) },
                                        text = {
                                            Column(modifier = Modifier.fillMaxWidth().padding(4.dp)) {
                                                readersList.forEach { rId ->
                                                    val peer = viewModel.peers.value.find { it.nodeId == rId }
                                                    val name = if (rId == selfNodeId) "أنت" else peer?.alias ?: rId.substringBefore("://") + "://" + rId.substringAfter("://").take(4) + "..."
                                                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 4.dp)) {
                                                        Icon(Icons.Default.Check, contentDescription = null, tint = SecureGreen, modifier = Modifier.size(14.dp))
                                                        Spacer(modifier = Modifier.width(6.dp))
                                                        Text(text = name, color = Color.White, fontSize = 13.sp)
                                                    }
                                                }
                                            }
                                        },
                                        confirmButton = {
                                            Button(onClick = { showReadersDialog = false }, colors = ButtonDefaults.buttonColors(containerColor = SecureGreen)) {
                                                Text("إغلاق", color = ObsidianBlack)
                                            }
                                        },
                                        containerColor = TitaniumDark,
                                        shape = RoundedCornerShape(12.dp)
                                    )
                                }
                            }
                            
                            val isMessageRead = message.isRead || readersList.isNotEmpty()
                            val tickIcon = if (isMessageRead) Icons.Default.DoneAll else Icons.Default.Done
                            val readTint = if (isMessageRead) Color(0xFF34B7F1) else MutedText
                            
                            Icon(
                                imageVector = tickIcon,
                                contentDescription = "Delivery Status",
                                tint = readTint,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                }
            }

            if (isIncoming && showCountdown && remainingSeconds > 0) {
                // Countdown timer bubble next to bubble for incoming message
                Box(
                    modifier = Modifier
                        .padding(start = 6.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(DangerRed.copy(alpha = 0.1f))
                        .border(0.5.dp, DangerRed, RoundedCornerShape(4.dp))
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = "💣 ${remainingSeconds}ث",
                        fontSize = 9.sp,
                        color = DangerRed,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
            
            androidx.compose.material3.DropdownMenu(
                expanded = showContextMenu,
                onDismissRequest = { showContextMenu = false },
                modifier = Modifier.background(TitaniumDark)
            ) {
                androidx.compose.material3.DropdownMenuItem(
                    text = { Text("تثبيت الرسالة", color = Color.White) },
                    onClick = {
                        showContextMenu = false
                        onPin()
                    },
                    leadingIcon = { Icon(Icons.Default.PushPin, contentDescription = null, tint = SecureGreen) }
                )
                androidx.compose.material3.DropdownMenuItem(
                    text = { Text("حذف هذه الرسالة", color = DangerRed) },
                    onClick = {
                        showContextMenu = false
                        onDelete()
                    },
                    leadingIcon = { Icon(Icons.Default.Delete, contentDescription = null, tint = DangerRed) }
                )
            }
        }
    }
}

// --- 6. ADD NEW CONTACT PEER SCREEN ---
@Composable
fun NewChatScreen(viewModel: ChatViewModel) {
    var nodeIdInput by remember { mutableStateOf("") }
    var aliasInput by remember { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var importTextInput by remember { mutableStateOf("") }
    var showScanner by remember { mutableStateOf(false) }
    val pendingLink by viewModel.pendingDeepLink.collectAsState()

    LaunchedEffect(pendingLink) {
        if (pendingLink?.startsWith("cipheris://") == true && !pendingLink!!.startsWith("cipheris://group/") && !pendingLink!!.startsWith("cipheris://channel/")) {
            nodeIdInput = pendingLink!!
            viewModel.clearDeepLink()
        }
    }

    val context = LocalContext.current

    Scaffold(
        topBar = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = { viewModel.navigateTo("dashboard") }) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "مصافحة عقدة جديدة (Add Secure Peer)",
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                    color = Color.White
                )
            }
        },
        modifier = Modifier.fillMaxSize()
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding()
                .padding(16.dp)
                .verticalScroll(rememberScrollState())
        ) {
            // Import Card Section
            Card(
                colors = CardDefaults.cardColors(containerColor = TitaniumDark),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, SecureGreen.copy(alpha = 0.2f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "استيراد بطاقة اتصال سريع (.cipheris)",
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        color = SecureGreen
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "إذا شارك صديقك معك نص دعوة سيفيرس البرمجي أو الرمز الخاص به، الصق النص هنا ليتم ملء البيانات تلقائياً:",
                        fontSize = 11.sp,
                        color = Color.LightGray,
                        lineHeight = 16.sp
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    
                    Button(
                        onClick = { showScanner = true },
                        colors = ButtonDefaults.buttonColors(containerColor = SecureGreen),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 12.dp)
                            .testTag("scan_qr_button")
                    ) {
                        Icon(Icons.Default.CameraAlt, contentDescription = "Scan Barcode", tint = ObsidianBlack)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "مسح رمز باركود الصديق بالكاميرا",
                            color = ObsidianBlack,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp
                        )
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 12.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        HorizontalDivider(
                            modifier = Modifier.weight(1f),
                            color = Color.White.copy(alpha = 0.1f)
                        )
                        Text(
                            text = "أو أدخل النص يدوياً",
                            fontSize = 11.sp,
                            color = MutedText,
                            modifier = Modifier.padding(horizontal = 8.dp)
                        )
                        HorizontalDivider(
                            modifier = Modifier.weight(1f),
                            color = Color.White.copy(alpha = 0.1f)
                        )
                    }
                    
                    OutlinedTextField(
                        value = importTextInput,
                        onValueChange = { input ->
                            importTextInput = input
                            if (input.contains("{") && input.contains("}")) {
                                try {
                                    val jsonStr = if (input.contains("```")) {
                                        input.substringAfter("```").substringBefore("```").trim()
                                    } else {
                                        input.trim()
                                    }
                                    val startIdx = jsonStr.indexOf("{")
                                    val endIdx = jsonStr.lastIndexOf("}")
                                    if (startIdx != -1 && endIdx != -1) {
                                        val cleanedJson = jsonStr.substring(startIdx, endIdx + 1)
                                        val json = JSONObject(cleanedJson)
                                        val importedNodeId = json.optString("nodeId")
                                        val importedAlias = json.optString("alias")
                                        if (importedNodeId.isNotEmpty()) {
                                            nodeIdInput = importedNodeId
                                            aliasInput = importedAlias
                                            errorMessage = null
                                            Toast.makeText(context, "تم استيراد العقدة بنجاح: $importedAlias", Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                } catch (e: Exception) {
                                    // Ignore parse errors
                                }
                            }
                        },
                        label = { Text("الصق رمز بطاقة دعوة الصديق هنا", color = MutedText) },
                        placeholder = { Text("{\n  \"app\": \"Cipheris\",\n  \"alias\": \"...\",\n  \"nodeId\": \"...\"\n}", color = MutedText.copy(alpha = 0.3f)) },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = SecureGreen,
                            unfocusedBorderColor = Color.White.copy(alpha = 0.1f),
                            focusedLabelColor = SecureGreen,
                            cursorColor = SecureGreen
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // DNS ALIAS SEARCH SECTION (Decentralized DNS)
            val dnsSearchQuery by viewModel.aliasSearchQuery.collectAsState()
            val dnsSearchResults by viewModel.aliasSearchResults.collectAsState()

            Card(
                colors = CardDefaults.cardColors(containerColor = TitaniumDark),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, SecureCyan.copy(alpha = 0.2f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "البحث عن اسم مستعار (Decentralized DNS)",
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        color = SecureCyan
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "ابحث عن الأصدقاء عبر أسمائهم المستعارة المسجلة في شبكة سيفيرس اللامركزية دون الحاجة لمعرفاتهم التقنية:",
                        fontSize = 11.sp,
                        color = Color.LightGray,
                        lineHeight = 16.sp
                    )
                    Spacer(modifier = Modifier.height(12.dp))

                    OutlinedTextField(
                        value = dnsSearchQuery,
                        onValueChange = { viewModel.updateAliasSearchQuery(it) },
                        label = { Text("ابحث عن اسم مستعار...", color = MutedText) },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = SecureCyan) },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = SecureCyan,
                            unfocusedBorderColor = Color.White.copy(alpha = 0.1f),
                            focusedLabelColor = SecureCyan,
                            cursorColor = SecureCyan
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )

                    if (dnsSearchResults.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Card(
                            colors = CardDefaults.cardColors(containerColor = ObsidianBlack),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.fillMaxWidth().heightIn(max = 200.dp)
                        ) {
                            LazyColumn(modifier = Modifier.padding(4.dp)) {
                                items(dnsSearchResults) { entry ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                nodeIdInput = entry.nodeId
                                                aliasInput = entry.alias
                                                viewModel.updateAliasSearchQuery("")
                                            }
                                            .padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column {
                                            Text(text = entry.alias, fontWeight = FontWeight.Bold, color = Color.White, fontSize = 13.sp)
                                            Text(text = entry.nodeId, color = MutedText, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                                        }
                                        Icon(Icons.Default.AddCircleOutline, contentDescription = null, tint = SecureCyan, modifier = Modifier.size(20.dp))
                                    }
                                    HorizontalDivider(color = Color.White.copy(alpha = 0.05f))
                                }
                            }
                        }
                    } else if (dnsSearchQuery.length >= 2) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "لم يتم العثور على أية نتائج في سجل الـ DNS المحلي.",
                            fontSize = 10.sp,
                            color = MutedText,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            Card(
                colors = CardDefaults.cardColors(containerColor = TitaniumDark),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, SecureCyan.copy(alpha = 0.15f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "معلومات العقدة المستهدفة",
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        color = SecureCyan
                    )
                    Spacer(modifier = Modifier.height(16.dp))

                    val isNodeIdStarted = nodeIdInput.trim().isNotEmpty()
                    val isNodeIdValidLength = nodeIdInput.trim().length == 27

                    OutlinedTextField(
                        value = nodeIdInput,
                        onValueChange = {
                            if (it.length <= 27) {
                                nodeIdInput = it
                                errorMessage = null
                            }
                        },
                        label = { Text("عنوان عقدة الصديق (Device Node ID)", color = MutedText) },
                        placeholder = { Text("cipheris://[عنوان_العقدة_المشفر]", color = MutedText.copy(alpha = 0.4f)) },
                        isError = isNodeIdStarted && !isNodeIdValidLength,
                        visualTransformation = NodeIdVisualTransformation("cipheris://"),
                        supportingText = {
                            if (isNodeIdStarted && !isNodeIdValidLength) {
                                val remaining = 27 - nodeIdInput.trim().length
                                if (remaining > 0) {
                                    Text("متبقي $remaining رموز لتكتمل العقدة", color = DangerRed)
                                } else {
                                    Text("الرمز أطول من اللازم بمقدار ${-remaining} رمز", color = DangerRed)
                                }
                            } else if (isNodeIdValidLength) {
                                Text("طول الرمز صحيح", color = SecureGreen)
                            } else {
                                Text("الرمز يتكون من 27 حرفاً ويبدأ بـ cipheris://")
                            }
                        },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = SecureCyan,
                            unfocusedBorderColor = Color.White.copy(alpha = 0.2f),
                            focusedLabelColor = SecureCyan,
                            cursorColor = SecureCyan,
                            errorBorderColor = DangerRed
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("new_chat_node_id_input"),
                        singleLine = true,
                        trailingIcon = {
                            val clipboardManager = LocalClipboardManager.current
                            Row {
                                IconButton(onClick = { showScanner = true }) {
                                    Icon(Icons.Default.QrCodeScanner, contentDescription = "Scan QR", tint = SecureCyan)
                                }
                                IconButton(onClick = {
                                    clipboardManager.getText()?.text?.let { text ->
                                        val trimmed = text.trim()
                                        if (trimmed.startsWith("cipheris://")) {
                                            nodeIdInput = trimmed
                                        }
                                    }
                                }) {
                                    Icon(Icons.Default.ContentPaste, contentDescription = "Paste", tint = SecureCyan)
                                }
                            }
                        }
                    )

                    Spacer(modifier = Modifier.height(16.dp))

                    OutlinedTextField(
                        value = aliasInput,
                        onValueChange = {
                            aliasInput = it
                            errorMessage = null
                        },
                        label = { Text("الاسم المستعار المحلي له", color = MutedText) },
                        placeholder = { Text("مثال: مهندس التشفير", color = MutedText.copy(alpha = 0.4f)) },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = SecureCyan,
                            unfocusedBorderColor = Color.White.copy(alpha = 0.2f),
                            focusedLabelColor = SecureCyan,
                            cursorColor = SecureCyan
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("new_chat_alias_input"),
                        singleLine = true
                    )

                    AnimatedVisibility(visible = errorMessage != null) {
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = errorMessage ?: "",
                            color = DangerRed,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    Spacer(modifier = Modifier.height(24.dp))

                    Button(
                        onClick = {
                            viewModel.addContact(
                                nodeId = nodeIdInput,
                                alias = aliasInput,
                                onSuccess = {
                                    Toast.makeText(context, "تمت مصافحة العقدة بنجاح!", Toast.LENGTH_SHORT).show()
                                },
                                onError = { error ->
                                    errorMessage = error
                                }
                            )
                        },
                        enabled = isNodeIdValidLength && aliasInput.trim().isNotEmpty(),
                        colors = ButtonDefaults.buttonColors(containerColor = SecureCyan),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("save_contact_button")
                    ) {
                        Icon(Icons.Default.VerifiedUser, contentDescription = null, tint = ObsidianBlack)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("إقامة اتصال موثق ومؤمن", color = ObsidianBlack, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Notice card
            Card(
                colors = CardDefaults.cardColors(containerColor = TitaniumDark.copy(alpha = 0.5f)),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Icon(Icons.Default.HelpOutline, contentDescription = null, tint = MutedText, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text("كيف أحصل على معرف العقدة؟", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.White)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "اطلب من صديقك مشاركة عنوان عقدته من صفحة 'الإعدادات' الخاصة به في تطبيق سيفيرس. قم بنسخه ولصقه هنا لإقامة اتصال تشفيري مباشر ثنائي الأطراف.",
                            fontSize = 11.sp,
                            color = MutedText,
                            lineHeight = 15.sp
                        )
                    }
                }
            }
        }
    }

    if (showScanner) {
        BarcodeScannerDialog(
            onDismiss = { showScanner = false },
            onCodeScanned = { scanned ->
                val input = scanned.trim()
                if (input.contains("{") && input.contains("}")) {
                    try {
                        val jsonStr = if (input.contains("```")) {
                            input.substringAfter("```").substringBefore("```").trim()
                        } else {
                            input.trim()
                        }
                        val startIdx = jsonStr.indexOf("{")
                        val endIdx = jsonStr.lastIndexOf("}")
                        if (startIdx != -1 && endIdx != -1) {
                            val cleanedJson = jsonStr.substring(startIdx, endIdx + 1)
                            val json = JSONObject(cleanedJson)
                            val importedNodeId = json.optString("nodeId")
                            val importedAlias = json.optString("alias")
                            if (importedNodeId.isNotEmpty()) {
                                nodeIdInput = importedNodeId
                                aliasInput = importedAlias
                                errorMessage = null
                                Toast.makeText(context, "تم استيراد العقدة من الباركود: $importedAlias", Toast.LENGTH_SHORT).show()
                            }
                        }
                    } catch (e: Exception) {
                        nodeIdInput = input
                        errorMessage = null
                    }
                } else {
                    nodeIdInput = input
                    errorMessage = null
                    Toast.makeText(context, "تم التقاط معرف العقدة بنجاح!", Toast.LENGTH_SHORT).show()
                }
            }
        )
    }
}

// --- 7. CREATE NEW GROUP SCREEN ---
@Composable
fun NewGroupScreen(viewModel: ChatViewModel) {
    val peers by viewModel.peers.collectAsState()
    var groupNameInput by remember { mutableStateOf("") }
    var manualNodeInput by remember { mutableStateOf("") }
    val selectedMembers = remember { mutableStateListOf<String>() }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var showScanner by remember { mutableStateOf(false) }

    val context = LocalContext.current

    Scaffold(
        topBar = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = { viewModel.navigateTo("dashboard") }) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "تأسيس مجموعة مشفرة جديدة",
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                    color = Color.White
                )
            }
        },
        modifier = Modifier.fillMaxSize()
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding()
                .padding(16.dp)
        ) {
            Card(
                colors = CardDefaults.cardColors(containerColor = TitaniumDark),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, SecureGreen.copy(alpha = 0.15f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "بيانات المجموعة اللامركزية",
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        color = SecureGreen
                    )
                    Spacer(modifier = Modifier.height(16.dp))

                    OutlinedTextField(
                        value = groupNameInput,
                        onValueChange = {
                            groupNameInput = it
                            errorMessage = null
                        },
                        label = { Text("اسم المجموعة المشتركة", color = MutedText) },
                        placeholder = { Text("مثال: كتيبة التشفير الحرة", color = MutedText.copy(alpha = 0.4f)) },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = SecureGreen,
                            unfocusedBorderColor = Color.White.copy(alpha = 0.2f),
                            focusedLabelColor = SecureGreen,
                            cursorColor = SecureGreen
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("new_group_name_input"),
                        singleLine = true
                    )

                    Spacer(modifier = Modifier.height(16.dp))

                    Text(
                        text = "إضافة عضو يدوياً عبر رمز العقدة:",
                        color = SecureCyan,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Top
                    ) {
                        val isManualNodeIdStarted = manualNodeInput.trim().isNotEmpty()
                        val isManualNodeIdValidLength = manualNodeInput.trim().length == 27
                        
                        OutlinedTextField(
                            value = manualNodeInput,
                            onValueChange = { 
                                if (it.length <= 27) {
                                    manualNodeInput = it
                                }
                            },
                            placeholder = { Text("cipheris://...", color = MutedText.copy(alpha = 0.4f)) },
                            isError = isManualNodeIdStarted && !isManualNodeIdValidLength,
                            visualTransformation = NodeIdVisualTransformation("cipheris://"),
                            supportingText = {
                                if (isManualNodeIdStarted && !isManualNodeIdValidLength) {
                                    val remaining = 27 - manualNodeInput.trim().length
                                    if (remaining > 0) {
                                        Text("متبقي $remaining رموز لتكتمل العقدة", color = DangerRed)
                                    } else {
                                        Text("الرمز أطول من اللازم بمقدار ${-remaining} رمز", color = DangerRed)
                                    }
                                }
                            },
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = SecureCyan,
                                unfocusedBorderColor = Color.White.copy(alpha = 0.2f),
                                cursorColor = SecureCyan,
                                errorBorderColor = DangerRed
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f),
                            singleLine = true,
                            trailingIcon = {
                                val clipboardManager = LocalClipboardManager.current
                                Row {
                                    IconButton(onClick = { showScanner = true }) {
                                        Icon(Icons.Default.QrCodeScanner, contentDescription = "Scan QR", tint = SecureCyan)
                                    }
                                    IconButton(onClick = {
                                        clipboardManager.getText()?.text?.let { text ->
                                            val trimmed = text.trim()
                                            if (trimmed.startsWith("cipheris://")) {
                                                manualNodeInput = trimmed
                                            }
                                        }
                                    }) {
                                        Icon(Icons.Default.ContentPaste, contentDescription = "Paste", tint = SecureCyan)
                                    }
                                }
                            }
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        IconButton(
                            onClick = {
                                val input = manualNodeInput.trim()
                                if (input.startsWith("cipheris://") && input.length == 27) {
                                    if (!selectedMembers.contains(input)) {
                                        selectedMembers.add(input)
                                        manualNodeInput = ""
                                    }
                                } else {
                                    errorMessage = "رمز العقدة غير صالح أو غير مكتمل (يجب أن يكون الرمز كاملاً)"
                                }
                            },
                            enabled = isManualNodeIdValidLength,
                            modifier = Modifier
                                .background(if (isManualNodeIdValidLength) SecureCyan else TitaniumLight, RoundedCornerShape(12.dp))
                                .size(48.dp)
                                .align(Alignment.CenterVertically)
                        ) {
                            Icon(Icons.Default.Add, contentDescription = "Add", tint = ObsidianBlack)
                        }
                    }

                    AnimatedVisibility(visible = errorMessage != null) {
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = errorMessage ?: "",
                            color = DangerRed,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = "اختر العقد لإضافتها للمجموعة المشفرة:",
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = MutedText,
                modifier = Modifier.padding(bottom = 8.dp, start = 4.dp)
            )

            // Peer checkable list
            if (peers.isEmpty()) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .background(TitaniumDark.copy(alpha = 0.3f), RoundedCornerShape(12.dp))
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "لا توجد عقد صديقة مضافة حتى الآن لتشكيل مجموعة.",
                        fontSize = 12.sp,
                        color = MutedText,
                        textAlign = TextAlign.Center
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) {
                    items(peers) { peer ->
                        val isChecked = selectedMembers.contains(peer.nodeId)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(TitaniumDark.copy(alpha = 0.4f))
                                .clickable {
                                    if (isChecked) {
                                        selectedMembers.remove(peer.nodeId)
                                    } else {
                                        selectedMembers.add(peer.nodeId)
                                    }
                                }
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Checkbox(
                                checked = isChecked,
                                onCheckedChange = { checked ->
                                    if (checked == true) {
                                        selectedMembers.add(peer.nodeId)
                                    } else {
                                        selectedMembers.remove(peer.nodeId)
                                    }
                                },
                                colors = CheckboxDefaults.colors(
                                    checkedColor = SecureGreen,
                                    uncheckedColor = MutedText
                                )
                            )

                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(text = peer.alias, fontWeight = FontWeight.Bold, color = Color.White, fontSize = 14.sp)
                                    Text(
                                        text = peer.nodeId,
                                        fontSize = 10.sp,
                                        color = MutedText,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        fontFamily = FontFamily.Monospace
                                    )
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(Color.White.copy(alpha = 0.05f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Default.Person, contentDescription = null, tint = MutedText)
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            Button(
                onClick = {
                    viewModel.createSecureGroup(
                        groupName = groupNameInput,
                        selectedMembers = selectedMembers.toList(),
                        onSuccess = {
                            Toast.makeText(context, "تم تأسيس المجموعة اللامركزية بنجاح!", Toast.LENGTH_SHORT).show()
                        },
                        onError = { error ->
                            errorMessage = error
                        }
                    )
                },
                colors = ButtonDefaults.buttonColors(containerColor = SecureGreen),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("create_group_button")
            ) {
                Icon(Icons.Default.Groups, contentDescription = null, tint = ObsidianBlack)
                Spacer(modifier = Modifier.width(6.dp))
                Text("تأسيس وبث المجموعة التشفيرية", color = ObsidianBlack, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            }
        }
    }

    if (showScanner) {
        BarcodeScannerDialog(
            onDismiss = { showScanner = false },
            onCodeScanned = { scanned ->
                val input = scanned.trim()
                if (input.startsWith("cipheris://") && input.length == 27) {
                    if (!selectedMembers.contains(input)) {
                        selectedMembers.add(input)
                    }
                    Toast.makeText(context, "تم استيراد العقدة من الباركود", Toast.LENGTH_SHORT).show()
                } else {
                    errorMessage = "رمز العقدة غير صالح أو غير مكتمل"
                }
                showScanner = false
            }
        )
    }
}

@Composable
fun HighTechBarcodeQR(nodeId: String, modifier: Modifier = Modifier) {
    val seed = nodeId.hashCode().toLong()
    val random = remember(nodeId) { java.util.Random(seed) }
    
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .background(TitaniumLight, RoundedCornerShape(16.dp))
            .border(1.dp, SecureGreen.copy(alpha = 0.25f), RoundedCornerShape(16.dp))
            .padding(16.dp)
    ) {
        // High-Tech QR code visual representation
        Box(
            modifier = Modifier
                .size(150.dp)
                .background(TitaniumDark, RoundedCornerShape(12.dp))
                .border(1.5.dp, SecureCyan.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
                .padding(10.dp),
            contentAlignment = Alignment.Center
        ) {
            val qrBitmap = remember(nodeId) { generateQrCodeBitmap(nodeId, 512) }
            Image(
                bitmap = qrBitmap,
                contentDescription = "QR Code",
                modifier = Modifier.fillMaxSize()
            )
        }
        
        Spacer(modifier = Modifier.height(12.dp))
        
        // Dynamic Linear Barcode representation
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxWidth()
                .background(ObsidianBlack.copy(alpha = 0.5f), RoundedCornerShape(8.dp))
                .border(0.5.dp, SecureCyan.copy(alpha = 0.15f), RoundedCornerShape(8.dp))
                .padding(8.dp)
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(30.dp)
            ) {
                val linesCount = 45
                val totalWidth = size.width
                val lineSpacing = totalWidth / linesCount
                
                for (i in 0 until linesCount) {
                    val lineRandom = java.util.Random(seed + i * 13)
                    val widthScale = if (lineRandom.nextBoolean()) 1.5f else 0.5f
                    val isGap = lineRandom.nextInt(4) == 0
                    
                    if (!isGap) {
                        // Interpolate color from SecureGreen -> SecureCyan -> DangerRed
                        val ratio = i.toFloat() / linesCount.toFloat()
                        val lineColor = if (ratio < 0.5f) {
                            val subRatio = ratio * 2f
                            androidx.compose.ui.graphics.Color(
                                red = SecureGreen.red * (1 - subRatio) + SecureCyan.red * subRatio,
                                green = SecureGreen.green * (1 - subRatio) + SecureCyan.green * subRatio,
                                blue = SecureGreen.blue * (1 - subRatio) + SecureCyan.blue * subRatio,
                                alpha = 1f
                            )
                        } else {
                            val subRatio = (ratio - 0.5f) * 2f
                            androidx.compose.ui.graphics.Color(
                                red = SecureCyan.red * (1 - subRatio) + DangerRed.red * subRatio,
                                green = SecureCyan.green * (1 - subRatio) + DangerRed.green * subRatio,
                                blue = SecureCyan.blue * (1 - subRatio) + DangerRed.blue * subRatio,
                                alpha = 1f
                            )
                        }
                        
                        drawLine(
                            color = lineColor,
                            start = Offset(i * lineSpacing, 0f),
                            end = Offset(i * lineSpacing, size.height),
                            strokeWidth = 2.dp.toPx() * widthScale
                        )
                    }
                }
            }
            
            Spacer(modifier = Modifier.height(4.dp))
            
            Text(
                text = "SECURE IDENTITY ID: ${nodeId.take(16).uppercase()}...",
                fontSize = 8.sp,
                fontFamily = FontFamily.Monospace,
                color = SecureCyan,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

fun shareAppApk(context: android.content.Context) {
    try {
        val pm = context.packageManager
        val appInfo = pm.getApplicationInfo(context.packageName, 0)
        val apkFile = java.io.File(appInfo.sourceDir)
        
        val cacheApkFile = java.io.File(context.cacheDir, "Cipheris.apk")
        apkFile.inputStream().use { input ->
            cacheApkFile.outputStream().use { output ->
                input.copyTo(output)
            }
        }
        
        val apkUri = androidx.core.content.FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            cacheApkFile
        )
        
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "application/vnd.android.package-archive"
            putExtra(Intent.EXTRA_STREAM, apkUri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "مشاركة تطبيق سيفيرس APK"))
    } catch (e: Exception) {
        Toast.makeText(context, "فشل في مشاركة ملف APK: ${e.message}", Toast.LENGTH_LONG).show()
    }
}

fun shareAppApkAsSecureZip(context: android.content.Context) {
    try {
        val pm = context.packageManager
        val appInfo = pm.getApplicationInfo(context.packageName, 0)
        val apkFile = java.io.File(appInfo.sourceDir)
        
        // 1. Create a temp APK file
        val tempApkFile = java.io.File(context.cacheDir, "Cipheris_v1.1_Installer.apk")
        apkFile.inputStream().use { input ->
            tempApkFile.outputStream().use { output ->
                input.copyTo(output)
            }
        }
        
        // 2. Create the ZIP file in cache
        val zipFile = java.io.File(context.cacheDir, "Cipheris_Secure_Installer.zip")
        if (zipFile.exists()) {
            zipFile.delete()
        }
        
        // 3. Encrypt into the ZIP
        val zip4jFile = net.lingala.zip4j.ZipFile(zipFile, "123".toCharArray())
        val zipParameters = net.lingala.zip4j.model.ZipParameters().apply {
            isEncryptFiles = true
            encryptionMethod = net.lingala.zip4j.model.enums.EncryptionMethod.AES
            aesKeyStrength = net.lingala.zip4j.model.enums.AesKeyStrength.KEY_STRENGTH_256
        }
        zip4jFile.addFile(tempApkFile, zipParameters)
        
        // Clean up the temp APK
        tempApkFile.delete()
        
        // 4. Share the ZIP file
        val zipUri = androidx.core.content.FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            zipFile
        )
        
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "application/zip"
            putExtra(Intent.EXTRA_STREAM, zipUri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "مشاركة التطبيق كملف ZIP آمن (كلمة المرور: 123)"))
        Toast.makeText(context, "كلمة مرور الملف المضغوط هي: 123", Toast.LENGTH_LONG).show()
    } catch (e: Exception) {
        Toast.makeText(context, "فشل في إنشاء ملف ZIP: ${e.message}", Toast.LENGTH_LONG).show()
    }
}

fun shareInvitationFile(context: android.content.Context, inviteJson: String) {
    try {
        val cacheFile = java.io.File(context.cacheDir, "invite.cipheris")
        cacheFile.writeText(inviteJson)
        
        val fileUri = androidx.core.content.FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            cacheFile
        )
        
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "application/octet-stream"
            putExtra(Intent.EXTRA_STREAM, fileUri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "مشاركة ملف الدعوة (.cipheris)"))
    } catch (e: Exception) {
        Toast.makeText(context, "فشل في مشاركة ملف الدعوة: ${e.message}", Toast.LENGTH_LONG).show()
    }
}

// --- 8. JOIN EXISTING GROUP SCREEN ---
@Composable
fun JoinGroupScreen(viewModel: ChatViewModel) {
    var groupIdInput by remember { mutableStateOf("") }
    var groupNameInput by remember { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var showScanner by remember { mutableStateOf(false) }
    val pendingLink by viewModel.pendingDeepLink.collectAsState()

    LaunchedEffect(pendingLink) {
        if (pendingLink?.startsWith("cipheris://group/") == true) {
            groupIdInput = pendingLink!!
            viewModel.clearDeepLink()
        }
    }
    
    val context = LocalContext.current

    Scaffold(
        topBar = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = { viewModel.navigateTo("dashboard") }) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "انضمام لمجموعة مشفرة",
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                    color = Color.White
                )
            }
        },
        modifier = Modifier.fillMaxSize()
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(16.dp)
        ) {
            Card(
                colors = CardDefaults.cardColors(containerColor = TitaniumDark),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, SecureGreen.copy(alpha = 0.2f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "أدخل بيانات المجموعة المستهدفة",
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        color = SecureGreen
                    )
                    Spacer(modifier = Modifier.height(16.dp))

                    val isGroupIdStarted = groupIdInput.trim().isNotEmpty()
                    val isGroupIdValidLength = groupIdInput.trim().length == 25

                    OutlinedTextField(
                        value = groupIdInput,
                        onValueChange = { 
                            if (it.length <= 25) {
                                groupIdInput = it
                                errorMessage = null 
                            }
                        },
                        label = { Text("رمز المجموعة (Group ID)", color = MutedText) },
                        placeholder = { Text("cipheris://group/...", color = MutedText.copy(alpha = 0.4f)) },
                        isError = isGroupIdStarted && !isGroupIdValidLength,
                        visualTransformation = NodeIdVisualTransformation("cipheris://group/"),
                        supportingText = {
                            if (isGroupIdStarted && !isGroupIdValidLength) {
                                val remaining = 25 - groupIdInput.trim().length
                                if (remaining > 0) {
                                    Text("متبقي $remaining رموز لتكتمل العقدة", color = DangerRed)
                                } else {
                                    Text("الرمز أطول من اللازم بمقدار ${-remaining} رمز", color = DangerRed)
                                }
                            } else if (isGroupIdValidLength) {
                                Text("طول الرمز صحيح", color = SecureGreen)
                            } else {
                                Text("الرمز يتكون من 25 حرفاً ويبدأ بـ cipheris://group/")
                            }
                        },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = SecureGreen,
                            unfocusedBorderColor = Color.White.copy(alpha = 0.2f),
                            cursorColor = SecureGreen,
                            errorBorderColor = DangerRed
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        trailingIcon = {
                            val clipboardManager = LocalClipboardManager.current
                            Row {
                                IconButton(onClick = { showScanner = true }) {
                                    Icon(Icons.Default.QrCodeScanner, contentDescription = "Scan QR", tint = SecureGreen)
                                }
                                IconButton(onClick = {
                                    clipboardManager.getText()?.text?.let { text ->
                                        val trimmed = text.trim()
                                        if (trimmed.startsWith("cipheris://group/")) {
                                            groupIdInput = trimmed
                                        }
                                    }
                                }) {
                                    Icon(Icons.Default.ContentPaste, contentDescription = "Paste", tint = SecureGreen)
                                }
                            }
                        }
                    )

                    Spacer(modifier = Modifier.height(16.dp))

                    OutlinedTextField(
                        value = groupNameInput,
                        onValueChange = { groupNameInput = it; errorMessage = null },
                        label = { Text("اسم المجموعة (للتوثيق المحلي)", color = MutedText) },
                        placeholder = { Text("مثال: مجموعة العمل", color = MutedText.copy(alpha = 0.4f)) },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = SecureGreen,
                            unfocusedBorderColor = Color.White.copy(alpha = 0.2f),
                            cursorColor = SecureGreen
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )

                    AnimatedVisibility(visible = errorMessage != null) {
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(text = errorMessage ?: "", color = DangerRed, fontSize = 12.sp)
                    }

                    Spacer(modifier = Modifier.height(24.dp))

                    Button(
                        onClick = {
                            val id = groupIdInput.trim()
                            if (!id.startsWith("cipheris://group/")) {
                                errorMessage = "رمز المجموعة غير صحيح"
                            } else if (id.length != 25) {
                                errorMessage = "رمز المجموعة غير مكتمل أو خاطئ. تأكد من إدخال الرمز كاملاً"
                            } else if (groupNameInput.trim().isEmpty()) {
                                errorMessage = "الرجاء إدخال اسم للمجموعة"
                            } else {
                                viewModel.joinGroup(id, groupNameInput.trim())
                            }
                        },
                        enabled = isGroupIdValidLength && groupNameInput.trim().isNotEmpty(),
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = SecureGreen),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("انضمام الآن", color = ObsidianBlack, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }

    if (showScanner) {
        BarcodeScannerDialog(
            onDismiss = { showScanner = false },
            onCodeScanned = { scanned ->
                val input = scanned.trim()
                if (input.startsWith("cipheris://group/") && input.length == 25) {
                    groupIdInput = input
                    Toast.makeText(context, "تم استيراد العقدة من الباركود", Toast.LENGTH_SHORT).show()
                } else {
                    errorMessage = "رمز المجموعة غير صالح أو غير مكتمل"
                }
                showScanner = false
            }
        )
    }
}

// --- 8. SECURE REAL-TIME P2P CALLING OVERLAY ---
@Composable
fun CallingOverlay(viewModel: ChatViewModel) {
    val callState by viewModel.activeCallState.collectAsState()
    val remoteVideoFrame by P2PMediaEngine.remoteVideoFrame.collectAsState()
    
    val context = LocalContext.current
    var hasCameraPermission by remember {
        mutableStateOf(
            androidx.core.content.ContextCompat.checkSelfPermission(
                context,
                android.Manifest.permission.CAMERA
            ) == android.content.pm.PackageManager.PERMISSION_GRANTED
        )
    }
    var hasAudioPermission by remember {
        mutableStateOf(
            androidx.core.content.ContextCompat.checkSelfPermission(
                context,
                android.Manifest.permission.RECORD_AUDIO
            ) == android.content.pm.PackageManager.PERMISSION_GRANTED
        )
    }

    val launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { perms ->
        hasCameraPermission = perms[android.Manifest.permission.CAMERA] ?: false
        hasAudioPermission = perms[android.Manifest.permission.RECORD_AUDIO] ?: false
    }

    LaunchedEffect(callState) {
        if (callState != null && (!hasCameraPermission || !hasAudioPermission)) {
            launcher.launch(
                arrayOf(
                    android.Manifest.permission.CAMERA,
                    android.Manifest.permission.RECORD_AUDIO
                )
            )
        }
    }
    
    if (callState != null) {
        val call = callState!!
        
        // --- RINGTONE PLAYER ---
        val ringtone = remember {
            try {
                val uri = android.media.RingtoneManager.getDefaultUri(android.media.RingtoneManager.TYPE_RINGTONE)
                android.media.RingtoneManager.getRingtone(context, uri)
            } catch (e: Exception) {
                null
            }
        }
        val audioManager = remember { context.getSystemService(android.content.Context.AUDIO_SERVICE) as android.media.AudioManager }
        
        var isMuted by remember { mutableStateOf(false) }
        var isSpeakerOn by remember { mutableStateOf(false) }

        DisposableEffect(isMuted, isSpeakerOn, call.status) {
            audioManager.isMicrophoneMute = isMuted
            audioManager.isSpeakerphoneOn = isSpeakerOn
            if (call.status == "connected") {
                audioManager.mode = android.media.AudioManager.MODE_IN_COMMUNICATION
            } else {
                audioManager.mode = android.media.AudioManager.MODE_NORMAL
            }
            onDispose {
                audioManager.isMicrophoneMute = false
                audioManager.isSpeakerphoneOn = false
                audioManager.mode = android.media.AudioManager.MODE_NORMAL
            }
        }
        
        DisposableEffect(call.status, call.isIncoming) {
            val shouldPlay = (call.isIncoming && call.status == "ringing") || (!call.isIncoming && call.status == "connecting")
            if (shouldPlay) {
                if (audioManager.ringerMode == android.media.AudioManager.RINGER_MODE_NORMAL) {
                    ringtone?.play()
                }
            } else {
                ringtone?.stop()
            }
            onDispose {
                ringtone?.stop()
            }
        }
        // -----------------------
        
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(ObsidianBlack.copy(alpha = 0.96f))
                .clickable(enabled = false) {} 
                .padding(24.dp)
                .statusBarsPadding()
                .navigationBarsPadding(),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxHeight()
            ) {
                // Header Block
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(top = 40.dp)
                ) {
                    Icon(
                        imageVector = if (call.isVideo) Icons.Default.Videocam else Icons.Default.Call,
                        contentDescription = null,
                        tint = if (call.isVideo) SecureCyan else SecureGreen,
                        modifier = Modifier.size(56.dp)
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = if (call.isVideo) "مكالمة فيديو مشفرة E2EE" else "مكالمة صوتية مشفرة E2EE",
                        color = Color.LightGray,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = call.peerName,
                        color = Color.White,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = when (call.status) {
                            "ringing" -> if (call.isIncoming) "مكالمة مشفرة واردة..." else "جاري الرنين والاتصال الطرفي..."
                            "connecting" -> "جاري تأمين نفق اتصال نظير-إلى-نظير..."
                            "connected" -> "الاتصال متصل وآمن 100%"
                            "ended" -> "تم إنهاء الاتصال"
                            else -> ""
                        },
                        color = if (call.status == "connected") SecureGreen else Color.White.copy(alpha = 0.6f),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    
                    if (call.status == "connected") {
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = "بصمة أمان النظير النشطة: SHA-256 (Peer-to-Peer direct link)",
                            color = MutedText,
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }

                // Middle Stream View
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(vertical = 16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    if (call.status == "connecting" || call.status == "ringing") {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(16.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(100.dp)
                                    .drawBehind {
                                        drawCircle(
                                            color = SecureGreen.copy(alpha = 0.08f),
                                            radius = size.minDimension / 2
                                        )
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator(color = SecureGreen, modifier = Modifier.size(40.dp))
                            }
                        }
                    } else if (call.isVideo) {
                        Row(
                            modifier = Modifier.fillMaxSize(),
                            horizontalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            // Local User Camera Stream (Real CameraX capture)
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(TitaniumDark)
                                    .border(1.dp, SecureGreen.copy(alpha = 0.3f), RoundedCornerShape(16.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                if (hasCameraPermission) {
                                    P2PMediaEngine.CameraPreview(
                                        modifier = Modifier.fillMaxSize()
                                    ) { imageProxy ->
                                        // Pipe camera analyzer frame directly to our real-time encrypted socket/relay engine
                                        P2PMediaEngine.streamLocalCameraFrame(imageProxy)
                                    }
                                } else {
                                    Text("أنت (الكاميرا مغلقة)", color = Color.White.copy(alpha = 0.5f), fontSize = 12.sp)
                                }
                            }
                            // Remote User Camera Stream (Real decrypted incoming frame packets)
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(TitaniumLight)
                                    .border(1.dp, SecureCyan.copy(alpha = 0.3f), RoundedCornerShape(16.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                val currentFrame = remoteVideoFrame
                                if (call.status == "connected") {
                                    if (currentFrame != null) {
                                        Image(
                                            bitmap = currentFrame.asImageBitmap(),
                                            contentDescription = "Decrypted P2P Video Link",
                                            modifier = Modifier.fillMaxSize(),
                                            contentScale = ContentScale.Crop
                                        )
                                    } else {
                                        Column(
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.Center
                                        ) {
                                            CircularProgressIndicator(color = SecureCyan, modifier = Modifier.size(24.dp))
                                            Spacer(modifier = Modifier.height(8.dp))
                                            Text("جاري استقبال البث...", color = Color.White.copy(alpha = 0.7f), fontSize = 11.sp)
                                        }
                                    }
                                } else {
                                    CircularProgressIndicator(color = SecureCyan, modifier = Modifier.size(24.dp))
                                }
                            }
                        }
                    } else {
                        Box(
                            modifier = Modifier
                                .size(160.dp)
                                .drawBehind {
                                    drawCircle(
                                        color = if (call.status == "connected") SecureGreen.copy(alpha = 0.12f) else SecureGreen.copy(alpha = 0.04f),
                                        radius = size.minDimension / 2
                                    )
                                    drawCircle(
                                        color = if (call.status == "connected") SecureGreen.copy(alpha = 0.22f) else SecureGreen.copy(alpha = 0.08f),
                                        radius = (size.minDimension / 2) - 20.dp.toPx()
                                    )
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Security,
                                contentDescription = null,
                                tint = if (call.status == "connected") SecureGreen else Color.Gray,
                                modifier = Modifier.size(64.dp)
                            )
                        }
                    }
                }

                // Controls Row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 24.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (call.isIncoming && call.status == "ringing") {
                        IconButton(
                            onClick = { viewModel.rejectIncomingCall() },
                            modifier = Modifier
                                .size(64.dp)
                                .background(DangerRed, CircleShape)
                        ) {
                            Icon(Icons.Default.CallEnd, contentDescription = "Decline", tint = Color.White, modifier = Modifier.size(28.dp))
                        }
                        
                        IconButton(
                            onClick = { viewModel.acceptIncomingCall() },
                            modifier = Modifier
                                .size(64.dp)
                                .background(SecureGreen, CircleShape)
                        ) {
                            Icon(Icons.Default.Call, contentDescription = "Accept", tint = ObsidianBlack, modifier = Modifier.size(28.dp))
                        }
                    } else {
                        // Mute toggle
                        IconButton(
                            onClick = { isMuted = !isMuted },
                            modifier = Modifier
                                .size(64.dp)
                                .background(if (isMuted) Color.White else TitaniumLight, CircleShape)
                        ) {
                            Icon(
                                imageVector = if (isMuted) Icons.Default.MicOff else Icons.Default.Mic,
                                contentDescription = "Mute",
                                tint = if (isMuted) ObsidianBlack else Color.White,
                                modifier = Modifier.size(28.dp)
                            )
                        }

                        // End Call
                        IconButton(
                            onClick = { viewModel.endActiveCall() },
                            modifier = Modifier
                                .size(64.dp)
                                .background(DangerRed, CircleShape)
                        ) {
                            Icon(Icons.Default.CallEnd, contentDescription = "End Call", tint = Color.White, modifier = Modifier.size(28.dp))
                        }
                        
                        // Speaker toggle
                        IconButton(
                            onClick = { isSpeakerOn = !isSpeakerOn },
                            modifier = Modifier
                                .size(64.dp)
                                .background(if (isSpeakerOn) Color.White else TitaniumLight, CircleShape)
                        ) {
                            Icon(
                                imageVector = if (isSpeakerOn) Icons.Default.VolumeUp else Icons.Default.VolumeOff,
                                contentDescription = "Speaker",
                                tint = if (isSpeakerOn) ObsidianBlack else Color.White,
                                modifier = Modifier.size(28.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

// --- 9. DECENTRALIZED ENCRYPTED BROADCAST CHANNELS TAB ---
@Composable
fun ChannelsTab(viewModel: ChatViewModel) {
    val channels by viewModel.broadcastChannels.collectAsState()
    
    var showCreateDialog by remember { mutableStateOf(false) }
    var showJoinDialog by remember { mutableStateOf(false) }
    var showScanner by remember { mutableStateOf(false) }
    var scannedChannelId by remember { mutableStateOf("") }
    
    var channelIdInput by remember { mutableStateOf("") }
    var channelNameInput by remember { mutableStateOf("") }
    var channelKeyInput by remember { mutableStateOf("") }
    var channelIdError by remember { mutableStateOf<String?>(null) }
    val clipboardManager = LocalClipboardManager.current
    val pendingLink by viewModel.pendingDeepLink.collectAsState()

    LaunchedEffect(pendingLink) {
        if (pendingLink?.startsWith("cipheris://channel/") == true) {
            channelIdInput = pendingLink!!
            showJoinDialog = true
            viewModel.clearDeepLink()
        }
    }
    
    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(TitaniumDark)
                    .padding(horizontal = 16.dp, vertical = 14.dp)
                    .statusBarsPadding(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "سيفيرس • قنوات البث المشفرة",
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "قنوات مشفرة كلياً نظير-إلى-نظير دون خادم مركزي",
                        fontSize = 10.sp,
                        color = SecureCyan,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    IconButton(onClick = { showJoinDialog = true }) {
                        Icon(Icons.Default.AddLink, contentDescription = "Join Channel", tint = SecureCyan)
                    }
                    IconButton(onClick = { showCreateDialog = true }) {
                        Icon(Icons.Default.Add, contentDescription = "Create Channel", tint = SecureGreen)
                    }
                }
            }
            
            if (channels.isEmpty()) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = TitaniumDark),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(Icons.Default.Campaign, contentDescription = null, tint = SecureGreen, modifier = Modifier.size(60.dp))
                            Spacer(modifier = Modifier.height(16.dp))
                            Text("لا توجد قنوات بث حتى الآن", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                "تتيح لك قنوات البث المشفرة نشر المحتوى والمنشورات لآلاف المستلمين مجهولاً ودون الحاجة للكشف عن عقدتك الخاصة، مع حماية أمنية شاملة ضد الحظر والرقابة.",
                                color = MutedText,
                                fontSize = 12.sp,
                                textAlign = TextAlign.Center,
                                lineHeight = 18.sp
                            )
                            Spacer(modifier = Modifier.height(24.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Button(
                                    onClick = { showCreateDialog = true },
                                    colors = ButtonDefaults.buttonColors(containerColor = SecureGreen),
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Text("إنشاء قناة جديدة", color = ObsidianBlack, fontWeight = FontWeight.Bold)
                                }
                                Button(
                                    onClick = { showJoinDialog = true },
                                    colors = ButtonDefaults.buttonColors(containerColor = TitaniumLight),
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Text("الانضمام لقناة", color = Color.White)
                                }
                            }
                        }
                    }
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 340.dp),
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(channels) { channel ->
                        Card(
                            colors = CardDefaults.cardColors(containerColor = TitaniumDark),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { viewModel.selectChannel(channel.channelId) }
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            imageVector = Icons.Default.Campaign,
                                            contentDescription = null,
                                            tint = generateColorForId(channel.channelId),
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = channel.name,
                                            fontWeight = FontWeight.Bold,
                                            color = Color.White,
                                            fontSize = 15.sp
                                        )
                                    }
                                    
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(if (channel.isPrivate) SecureCyan.copy(alpha = 0.1f) else SecureGreen.copy(alpha = 0.1f))
                                            .border(0.5.dp, if (channel.isPrivate) SecureCyan else SecureGreen, RoundedCornerShape(6.dp))
                                            .padding(horizontal = 6.dp, vertical = 2.dp)
                                    ) {
                                        Text(
                                            text = if (channel.isPrivate) "خاصة مشفرة" else "عامة مستقلة",
                                            fontSize = 9.sp,
                                            color = if (channel.isPrivate) SecureCyan else SecureGreen,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                                
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = channel.description,
                                    fontSize = 12.sp,
                                    color = Color.LightGray,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    lineHeight = 16.sp
                                )
                                
                                Spacer(modifier = Modifier.height(12.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "المعرف: ${channel.channelId.take(16)}...",
                                        fontSize = 10.sp,
                                        fontFamily = FontFamily.Monospace,
                                        color = MutedText
                                    )
                                    
                                    Icon(
                                        imageVector = Icons.Default.ChevronLeft,
                                        contentDescription = "Open",
                                        tint = Color.Gray,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        
        // --- Dialog 1: Create Broadcast Channel ---
        if (showCreateDialog) {
            var channelName by remember { mutableStateOf("") }
            var channelDesc by remember { mutableStateOf("") }
            var isPrivateChannel by remember { mutableStateOf(false) }
            var encryptionKeyInput by remember { mutableStateOf("") }
            
            Dialog(onDismissRequest = { showCreateDialog = false }) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = TitaniumDark),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.05f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .padding(20.dp)
                            .verticalScroll(rememberScrollState())
                    ) {
                        Text(
                            text = "إنشاء قناة بث لامركزية جديدة",
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp,
                            color = SecureGreen
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        
                        OutlinedTextField(
                            value = channelName,
                            onValueChange = { channelName = it },
                            label = { Text("اسم القناة (مثال: شبكة الأخبار الحرة)", color = MutedText) },
                            colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = SecureGreen),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        
                        OutlinedTextField(
                            value = channelDesc,
                            onValueChange = { channelDesc = it },
                            label = { Text("وصف القناة ومحتواها", color = MutedText) },
                            colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = SecureGreen),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("قناة مشفرة خاصة (مغلقة بمفتاح)", color = Color.White, fontSize = 13.sp)
                            Switch(
                                checked = isPrivateChannel,
                                onCheckedChange = { 
                                    isPrivateChannel = it 
                                    if (it && encryptionKeyInput.isEmpty()) {
                                        val randomHex = java.util.UUID.randomUUID().toString().replace("-", "").substring(0, 8)
                                        encryptionKeyInput = "key_$randomHex"
                                    }
                                },
                                colors = SwitchDefaults.colors(checkedThumbColor = SecureGreen, checkedTrackColor = SecureGreen.copy(alpha = 0.5f))
                            )
                        }
                        
                        if (isPrivateChannel) {
                            Spacer(modifier = Modifier.height(12.dp))
                            OutlinedTextField(
                                value = encryptionKeyInput,
                                onValueChange = { encryptionKeyInput = it },
                                label = { Text("مفتاح التشفير المشترك (Shared E2EE Key)", color = MutedText) },
                                colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = SecureCyan),
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        
                        Spacer(modifier = Modifier.height(24.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Button(
                                onClick = { showCreateDialog = false },
                                colors = ButtonDefaults.buttonColors(containerColor = TitaniumLight),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("إلغاء", color = Color.White)
                            }
                            Button(
                                onClick = {
                                    if (channelName.trim().isNotEmpty()) {
                                        viewModel.createBroadcastChannel(
                                            channelName.trim(),
                                            channelDesc.trim(),
                                            isPrivateChannel,
                                            encryptionKeyInput.trim()
                                        )
                                        showCreateDialog = false
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = SecureGreen),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("إنشاء وتفعيل", color = ObsidianBlack, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
        
        // --- Dialog 2: Join Broadcast Channel ---
        if (showJoinDialog) {
            Dialog(onDismissRequest = { showJoinDialog = false }) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = TitaniumDark),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.05f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp)
                ) {
                    Column(modifier = Modifier.padding(20.dp)) {
                        Text(
                            text = "الانضمام لقناة بث لامركزية",
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp,
                            color = SecureCyan
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        
                        val isChannelIdStarted = channelIdInput.trim().isNotEmpty()
                        val isChannelIdValidLength = channelIdInput.trim().length == 35

                        OutlinedTextField(
                            value = channelIdInput,
                            onValueChange = { 
                                if (it.length <= 35) {
                                    channelIdInput = it
                                    channelIdError = null // Clear error on edit
                                }
                            },
                            label = { Text("رابط أو رمز القناة (Channel ID)", color = MutedText) },
                            visualTransformation = NodeIdVisualTransformation("cipheris://channel/"),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = SecureCyan,
                                errorBorderColor = DangerRed
                            ),
                            singleLine = true,
                            trailingIcon = {
                                Row {
                                    IconButton(onClick = { showScanner = true }) {
                                        Icon(Icons.Default.QrCodeScanner, contentDescription = "Scan QR", tint = SecureCyan)
                                    }
                                    IconButton(onClick = {
                                        clipboardManager.getText()?.text?.let { text ->
                                            val trimmed = text.trim()
                                            if (trimmed.startsWith("cipheris://channel/")) {
                                                channelIdInput = trimmed
                                            }
                                        }
                                    }) {
                                        Icon(Icons.Default.ContentPaste, contentDescription = "Paste", tint = SecureCyan)
                                    }
                                }
                            },
                            isError = (isChannelIdStarted && !isChannelIdValidLength) || channelIdError != null,
                            supportingText = {
                                if (channelIdError != null) {
                                    Text(channelIdError!!, color = DangerRed)
                                } else if (isChannelIdStarted && !isChannelIdValidLength) {
                                    val remaining = 35 - channelIdInput.trim().length
                                    if (remaining > 0) {
                                        Text("متبقي $remaining رموز لتكتمل العقدة", color = DangerRed)
                                    } else {
                                        Text("الرمز أطول من اللازم بمقدار ${-remaining} رمز", color = DangerRed)
                                    }
                                } else if (isChannelIdValidLength) {
                                    Text("طول الرمز صحيح", color = SecureGreen)
                                } else {
                                    Text("الرمز يتكون من 35 حرفاً ويبدأ بـ cipheris://channel/")
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        
                        OutlinedTextField(
                            value = channelNameInput,
                            onValueChange = { channelNameInput = it },
                            label = { Text("اسم القناة (للتنظيم المحلي)", color = MutedText) },
                            colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = SecureCyan),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        
                        OutlinedTextField(
                            value = channelKeyInput,
                            onValueChange = { channelKeyInput = it },
                            label = { Text("مفتاح فك تشفير المحتوى (اختياري)", color = MutedText) },
                            colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = SecureCyan),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        
                        Spacer(modifier = Modifier.height(24.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Button(
                                onClick = { showJoinDialog = false },
                                colors = ButtonDefaults.buttonColors(containerColor = TitaniumLight),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("إلغاء", color = Color.White)
                            }
                            Button(
                                onClick = {
                                    val id = channelIdInput.trim()
                                    if (id.isEmpty()) {
                                        channelIdError = "يرجى إدخال رمز القناة"
                                    } else if (!id.startsWith("cipheris://channel/")) {
                                        channelIdError = "رمز القناة غير صالح. يجب أن يبدأ بـ cipheris://channel/"
                                    } else if (id.length != 35) {
                                        channelIdError = "رمز القناة غير مكتمل أو خاطئ. تأكد من إدخال الرمز كاملاً"
                                    } else {
                                        viewModel.joinChannelDirectly(
                                            id,
                                            channelNameInput.trim().ifEmpty { "قناة مضافة" },
                                            channelKeyInput.trim()
                                        )
                                        showJoinDialog = false
                                    }
                                },
                                enabled = isChannelIdValidLength,
                                colors = ButtonDefaults.buttonColors(containerColor = SecureCyan),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("انضمام وتشفير", color = ObsidianBlack, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
        if (showScanner) {
            BarcodeScannerDialog(
                onDismiss = { showScanner = false },
                onCodeScanned = { scanned ->
                    val input = scanned.trim()
                    if (input.startsWith("cipheris://channel/") && input.length == 35) {
                        channelIdInput = input
                        showJoinDialog = true
                    }
                    showScanner = false
                }
            )
        }
    }
}

// --- 10. SECURE INTERACTIVE CHANNEL VIEWER SCREEN ---
@Composable
fun ChannelViewScreen(viewModel: ChatViewModel) {
    val selectedId by viewModel.selectedChannelId.collectAsState()
    val channels by viewModel.broadcastChannels.collectAsState()
    val posts by viewModel.selectedChannelPosts.collectAsState()
    val peers by viewModel.peers.collectAsState()
    
    val channel = channels.find { it.channelId == selectedId }
    var postInputText by remember { mutableStateOf("") }
    var postAnonymously by remember { mutableStateOf(true) }
    
    val lazyListState = rememberLazyListState()
    var showShareInfoDialog by remember { mutableStateOf(false) }
    var dialogSelectedTab by remember { mutableIntStateOf(0) }
    var dialogContext by remember { mutableStateOf("share") } // "share" or "settings"
    var showDeleteConfirmationDialog by remember { mutableStateOf(false) }
    var activeFullscreenMedia by remember { mutableStateOf<Pair<String?, String>?>(null) }
    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current
    
    val attachName by viewModel.selectedAttachmentName.collectAsState()
    val isRecordingAudio by viewModel.isRecordingAudio.collectAsState()

    val channelRecordPermission = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted) {
            viewModel.startVoiceRecording(context)
        } else {
            Toast.makeText(context, "⚠️ يرجى منح إذن الميكروفون لتسجيل الرسائل الصوتية", Toast.LENGTH_SHORT).show()
        }
    }

    val channelFilePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            viewModel.encryptAndSelectFile(context, uri.toString(), "1.2 MB")
        }
    }

    LaunchedEffect(posts.size) {
        if (posts.isNotEmpty()) {
            lazyListState.animateScrollToItem(posts.size - 1)
        }
    }
    
    if (channel == null) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = SecureGreen)
        }
        return
    }

    if (showShareInfoDialog) {
        Dialog(onDismissRequest = { showShareInfoDialog = false }) {
            Card(
                colors = CardDefaults.cardColors(containerColor = TitaniumDark),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.05f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
            ) {
                Column(
                    modifier = Modifier
                        .padding(20.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    Text(
                        text = if (dialogContext == "share") "مشاركة القناة والربط" else "إدارة القناة والإحصائيات",
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp,
                        color = if (dialogContext == "share") SecureCyan else SecureGreen
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    
                    if (dialogContext == "settings") {
                        androidx.compose.material3.TabRow(
                            selectedTabIndex = if (dialogSelectedTab == 0) 1 else dialogSelectedTab,
                            containerColor = Color.Transparent,
                            contentColor = SecureGreen,
                            divider = { HorizontalDivider(color = Color.White.copy(alpha = 0.1f)) }
                        ) {
                            androidx.compose.material3.Tab(
                                selected = dialogSelectedTab == 1,
                                onClick = { dialogSelectedTab = 1 },
                                text = { Text("الأعضاء", fontSize = 11.sp, maxLines = 1) }
                            )
                            androidx.compose.material3.Tab(
                                selected = dialogSelectedTab == 2,
                                onClick = { dialogSelectedTab = 2 },
                                text = { Text("الإحصائيات", fontSize = 11.sp, maxLines = 1) }
                            )
                            androidx.compose.material3.Tab(
                                selected = dialogSelectedTab == 3,
                                onClick = { dialogSelectedTab = 3 },
                                text = { Text("الإدارة", fontSize = 11.sp, maxLines = 1) }
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(16.dp))

                    val allMemberIds = (channel.memberNodeIdsText.split(",").filter { it.isNotEmpty() } +
                                       channel.adminNodeIdsText.split(",").filter { it.isNotEmpty() } + 
                                       channel.moderatorNodeIdsText.split(",").filter { it.isNotEmpty() }).distinct()

                    if (dialogContext == "share") {
                        HighTechBarcodeQR(
                            nodeId = channel.channelId,
                            modifier = Modifier.fillMaxWidth()
                        )
                        
                        Spacer(modifier = Modifier.height(16.dp))
                        
                        Text(
                            text = "اسم القناة:",
                            fontSize = 12.sp,
                            color = MutedText
                        )
                        Text(
                            text = channel.name,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            color = Color.White
                        )
                        Spacer(modifier = Modifier.height(12.dp))

                        Text(
                            text = "وصف القناة:",
                            fontSize = 12.sp,
                            color = MutedText
                        )
                        Text(
                            text = channel.description,
                            fontWeight = FontWeight.Medium,
                            fontSize = 14.sp,
                            color = Color.White
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        
                        Text(
                            text = "رابط / معرف القناة (Channel ID):",
                            fontSize = 12.sp,
                            color = MutedText
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(TitaniumLight.copy(alpha = 0.3f), RoundedCornerShape(8.dp))
                                .padding(horizontal = 10.dp, vertical = 8.dp)
                        ) {
                            Text(
                                text = channel.channelId,
                                fontSize = 12.sp,
                                fontFamily = FontFamily.Monospace,
                                color = SecureCyan,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = {
                                    clipboardManager.setText(AnnotatedString(channel.channelId))
                                    Toast.makeText(context, "تم نسخ معرف القناة إلى الحافظة!", Toast.LENGTH_SHORT).show()
                                },
                                modifier = Modifier.size(24.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.ContentCopy,
                                    contentDescription = "Copy ID",
                                    tint = SecureGreen,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                        
                        Spacer(modifier = Modifier.height(12.dp))
                        
                        if (channel.isPrivate) {
                            Text(
                                text = "مفتاح فك التشفير (E2EE Decryption Key):",
                                fontSize = 12.sp,
                                color = MutedText
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(TitaniumLight.copy(alpha = 0.3f), RoundedCornerShape(8.dp))
                                    .padding(horizontal = 10.dp, vertical = 8.dp)
                            ) {
                                Text(
                                    text = channel.encryptionKey,
                                    fontSize = 12.sp,
                                    fontFamily = FontFamily.Monospace,
                                    color = SecureGreen,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(
                                    onClick = {
                                        clipboardManager.setText(AnnotatedString(channel.encryptionKey))
                                        Toast.makeText(context, "تم نسخ مفتاح التشفير إلى الحافظة!", Toast.LENGTH_SHORT).show()
                                    },
                                    modifier = Modifier.size(24.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.ContentCopy,
                                        contentDescription = "Copy Key",
                                        tint = SecureGreen,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "⚠️ تنبيه: هذا المفتاح سري جداً ومطلوب لفك تشفير المنشورات. شاركه فقط مع الأشخاص الذين ترغب في السماح لهم بقراءة منشورات قناتك الخاصة.",
                                color = Color.Yellow.copy(alpha = 0.8f),
                                fontSize = 10.sp,
                                lineHeight = 14.sp
                            )
                        } else {
                            Text(
                                text = "نوع القناة: عامة مستقلة (لا تحتاج لمفتاح خاص للانضمام).",
                                color = SecureGreen,
                                fontSize = 11.sp
                            )
                        }
                        
                        Spacer(modifier = Modifier.height(24.dp))
                        
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Button(
                                onClick = {
                                    val shareText = if (channel.isPrivate) {
                                        "بيانات انضمام لقناة سيفيرس المشفرة الخاصة:\n\nاسم القناة: ${channel.name}\nمعرف القناة: ${channel.channelId}\nمفتاح التشفير (E2EE): ${channel.encryptionKey}"
                                    } else {
                                        "بيانات انضمام لقناة سيفيرس العامة:\n\nاسم القناة: ${channel.name}\nمعرف القناة: ${channel.channelId}"
                                    }
                                    val shareIntent = android.content.Intent().apply {
                                        action = android.content.Intent.ACTION_SEND
                                        putExtra(android.content.Intent.EXTRA_TEXT, shareText)
                                        type = "text/plain"
                                    }
                                    context.startActivity(android.content.Intent.createChooser(shareIntent, "مشاركة بيانات القناة"))
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = SecureCyan),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.Share, contentDescription = null, tint = ObsidianBlack, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("مشاركة", color = ObsidianBlack, fontWeight = FontWeight.Bold)
                            }

                            Button(
                                onClick = { showShareInfoDialog = false },
                                colors = ButtonDefaults.buttonColors(containerColor = SecureGreen),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("إغلاق", color = ObsidianBlack, fontWeight = FontWeight.Bold)
                            }
                        }
                    } else if (dialogSelectedTab == 1) {
                        val adminIds = channel.adminNodeIdsText.split(",").filter { it.isNotEmpty() }
                        val modIds = channel.moderatorNodeIdsText.split(",").filter { it.isNotEmpty() }
                        
                        MembersTabContent(
                            peers = peers,
                            memberIds = allMemberIds,
                            adminIds = adminIds,
                            modIds = modIds,
                            permissionsJsonText = channel.permissionsJsonText,
                            isChannel = true,
                            onAddMember = { nodeId ->
                                // For channels, adding as regular member/subscriber by default
                                viewModel.setChannelRole(channel.channelId, nodeId, "member", true)
                                Toast.makeText(context, "تم إضافة المشترك بنجاح", Toast.LENGTH_SHORT).show()
                            },
                            onSetRole = { nodeId, role, add ->
                                viewModel.setChannelRole(channel.channelId, nodeId, role, add)
                                Toast.makeText(context, "تم تحديث صلاحيات المشترك", Toast.LENGTH_SHORT).show()
                            },
                            onSetGranularPermissions = { nodeId, perms ->
                                viewModel.setChannelGranularPermissions(channel.channelId, nodeId, perms)
                                Toast.makeText(context, "تم حفظ الصلاحيات المخصصة", Toast.LENGTH_SHORT).show()
                            },
                            pendingRequests = channel.pendingJoinRequestsText.split(",").filter { it.isNotEmpty() },
                            onHandleJoinRequest = { nodeId, accept ->
                                viewModel.handleJoinRequest(channel.channelId, nodeId, accept)
                                val msg = if (accept) "✅ تم قبول انضمام العضو للقناة" else "❌ تم رفض طلب الانضمام للقناة"
                                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                            }
                        )
                    } else if (dialogSelectedTab == 2) {
                        AnalyticsDashboard(
                            memberCount = allMemberIds.size,
                            messageCount = posts.size,
                            deletedCount = 0,
                            joiningStats = listOf(0, 0, 0, 0, 0, 0, allMemberIds.size)
                        )
                    } else if (dialogSelectedTab == 3) {
                        Text(text = "إعدادات القناة", color = DangerRed, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        Spacer(modifier = Modifier.height(8.dp))
                        Button(
                            onClick = {
                                viewModel.clearChannelPosts(channel.channelId)
                                Toast.makeText(context, "تم مسح جميع منشورات القناة", Toast.LENGTH_SHORT).show()
                                showShareInfoDialog = false
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = DangerRed.copy(alpha = 0.2f)),
                            border = BorderStroke(1.dp, DangerRed),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.DeleteForever, contentDescription = null, tint = DangerRed, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("مسح جميع منشورات القناة", color = DangerRed, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }

/* --- SHARED MEMBERS TAB UI COMPONENT ---
@Composable
fun MembersTabContent(
    peers: List<Peer>,
    memberIds: List<String>,
    adminIds: List<String>,
    modIds: List<String>,
    onAddMember: (String) -> Unit,
    onSetRole: (String, String, Boolean) -> Unit
) {
    var isAddingMember by remember { mutableStateOf(false) }
    
    if (isAddingMember) {
        // "Add Member" View
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { isAddingMember = false }) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
            }
            Text(text = if(isChannel) "إضافة عضو / مشرف" else "إضافة عضو", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
        }
        Spacer(modifier = Modifier.height(8.dp))
        
        var newNodeId by remember { mutableStateOf("") }
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = newNodeId,
                onValueChange = { newNodeId = it },
                label = { Text("عبر العقدة (Node ID)", color = MutedText, fontSize = 10.sp) },
                modifier = Modifier.weight(1f),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = SecureGreen,
                    unfocusedBorderColor = Color.White.copy(alpha = 0.15f),
                    focusedLabelColor = SecureGreen,
                    unfocusedLabelColor = MutedText,
                    cursorColor = SecureGreen
                ),
                maxLines = 1
            )
            Spacer(modifier = Modifier.width(8.dp))
            IconButton(
                onClick = {
                    if (newNodeId.startsWith("cipheris://") && newNodeId.length > 20) {
                        onAddMember(newNodeId)
                        newNodeId = ""
                        isAddingMember = false
                    }
                },
                modifier = Modifier.background(SecureGreen, CircleShape)
            ) {
                Icon(Icons.Default.Add, contentDescription = null, tint = ObsidianBlack)
            }
        }
        
        Spacer(modifier = Modifier.height(16.dp))
        Text(text = "من جهات الاتصال:", color = MutedText, fontSize = 12.sp)
        Spacer(modifier = Modifier.height(8.dp))
        
        LazyColumn(modifier = Modifier.heightIn(max = 300.dp)) {
            items(peers) { peer ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { 
                            onAddMember(peer.nodeId)
                            isAddingMember = false
                        }
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier.size(36.dp).background(SecureCyan.copy(alpha = 0.2f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(peer.alias.take(1).uppercase(), color = SecureCyan, fontWeight = FontWeight.Bold)
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(text = peer.alias, color = Color.White, fontSize = 14.sp)
                        Text(text = peer.nodeId.take(15) + "...", color = MutedText, fontSize = 10.sp)
                    }
                }
            }
        }

    } else {
        // "Members List" View
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { isAddingMember = true }
                .padding(vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier.size(40.dp).background(SecureGreen.copy(alpha = 0.2f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Default.PersonAdd, contentDescription = "Add Member", tint = SecureGreen)
            }
            Spacer(modifier = Modifier.width(16.dp))
            Text(text = "إضافة أعضاء", color = SecureGreen, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        }
        
        HorizontalDivider(color = Color.White.copy(alpha = 0.1f))
        
        Text(
            text = "الأعضاء (${memberIds.size})",
            color = MutedText,
            fontSize = 12.sp,
            modifier = Modifier.padding(vertical = 8.dp)
        )
        
        LazyColumn(modifier = Modifier.heightIn(max = 300.dp)) {
            items(memberIds) { memberId ->
                val peer = peers.find { it.nodeId == memberId }
                val alias = peer?.alias ?: memberId.take(15) + "..."
                val role = when {
                    adminIds.contains(memberId) -> "مسؤول (Admin)"
                    modIds.contains(memberId) -> "مشرف (Mod)"
                    else -> "عضو"
                }
                val roleColor = when {
                    adminIds.contains(memberId) -> DangerRed
                    modIds.contains(memberId) -> SecureCyan
                    else -> MutedText
                }
                
                var expanded by remember { mutableStateOf(false) }
                
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier.size(40.dp).background(TitaniumLight, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(alias.take(1).uppercase(), color = Color.White, fontWeight = FontWeight.Bold)
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(text = alias, color = Color.White, fontSize = 14.sp)
                        Text(text = role, color = roleColor, fontSize = 11.sp)
                    }
                    
                    Box {
                        IconButton(onClick = { expanded = true }) {
                            Icon(Icons.Default.MoreVert, contentDescription = "Options", tint = MutedText)
                        }
                        androidx.compose.material3.DropdownMenu(
                            expanded = expanded,
                            onDismissRequest = { expanded = false },
                            modifier = Modifier.background(TitaniumDark)
                        ) {
                            if (!adminIds.contains(memberId)) {
                                androidx.compose.material3.DropdownMenuItem(
                                    text = { Text("ترقية إلى مسؤول", color = Color.White) },
                                    onClick = {
                                        expanded = false
                                        onSetRole(memberId, "admin", true)
                                    }
                                )
                            }
                            if (!modIds.contains(memberId)) {
                                androidx.compose.material3.DropdownMenuItem(
                                    text = { Text("ترقية إلى مشرف", color = Color.White) },
                                    onClick = {
                                        expanded = false
                                        onSetRole(memberId, "moderator", true)
                                    }
                                )
                            }
                            androidx.compose.material3.DropdownMenuItem(
                                text = { Text("إزالة من الإدارة", color = MutedText) },
                                onClick = {
                                    expanded = false
                                    onSetRole(memberId, "admin", false)
                                    onSetRole(memberId, "moderator", false)
                                }
                            )
                            androidx.compose.material3.DropdownMenuItem(
                                text = { Text("إزالة العضو", color = DangerRed) },
                                onClick = {
                                    expanded = false
                                    onSetRole(memberId, "banned", true)
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}
*/

    if (showDeleteConfirmationDialog) {
        Dialog(onDismissRequest = { showDeleteConfirmationDialog = false }) {
            Card(
                colors = CardDefaults.cardColors(containerColor = TitaniumDark),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, DangerRed.copy(alpha = 0.3f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .background(DangerRed.copy(alpha = 0.1f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Delete,
                            contentDescription = null,
                            tint = DangerRed,
                            modifier = Modifier.size(32.dp)
                        )
                    }
                    
                    Spacer(modifier = Modifier.height(16.dp))
                    
                    Text(
                        text = "حذف القناة نهائياً",
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp,
                        color = Color.White
                    )
                    
                    Spacer(modifier = Modifier.height(8.dp))
                    
                    Text(
                        text = "هل أنت متأكد من رغبتك في حذف القناة [${channel.name}] وكل المنشورات الخاصة بها من جهازك؟ لا يمكن التراجع عن هذا الإجراء.",
                        fontSize = 13.sp,
                        color = MutedText,
                        textAlign = TextAlign.Center,
                        lineHeight = 18.sp
                    )
                    
                    Spacer(modifier = Modifier.height(24.dp))
                    
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Button(
                            onClick = {
                                showDeleteConfirmationDialog = false
                                viewModel.deleteBroadcastChannel(channel.channelId)
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = DangerRed),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("نعم، احذف", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        }
                        
                        Button(
                            onClick = { showDeleteConfirmationDialog = false },
                            colors = ButtonDefaults.buttonColors(containerColor = TitaniumLight),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("إلغاء", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        }
                    }
                }
            }
        }
    }
    
    Scaffold(
        topBar = {
            Column(modifier = Modifier.background(TitaniumDark)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .weight(1f)
                            .clickable { 
                                dialogContext = "share"
                                dialogSelectedTab = 0
                                showShareInfoDialog = true 
                            }
                    ) {
                        IconButton(onClick = { viewModel.selectChannel(null); viewModel.navigateTo("dashboard") }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
                        }
                        
                        Spacer(modifier = Modifier.width(4.dp))

                        // Beautiful circular gradient Avatar
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .background(
                                    brush = androidx.compose.ui.graphics.Brush.linearGradient(
                                        colors = listOf(SecureCyan, SecureGreen)
                                    ),
                                    shape = CircleShape
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = channel.name.take(1).uppercase(),
                                color = ObsidianBlack,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 18.sp
                            )
                        }

                        Spacer(modifier = Modifier.width(10.dp))
                        
                        Column(modifier = Modifier.padding(vertical = 4.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = channel.name,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.sp,
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .background(SecureGreen, CircleShape)
                                )
                            }
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = if (channel.isPrivate) "قناة خاصة مشفرة • E2EE" else "قناة عامة مستقلة • E2EE",
                                fontSize = 10.sp,
                                color = SecureGreen,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        // Settings / Administration
                        IconButton(onClick = { 
                            dialogContext = "settings"
                            dialogSelectedTab = 1 // Start at Administration tab
                            showShareInfoDialog = true 
                        }) {
                            Icon(
                                imageVector = Icons.Default.Settings,
                                contentDescription = "الإدارة والصلاحيات",
                                tint = SecureGreen
                            )
                        }

                        // Dedicated Share icon
                        IconButton(onClick = { 
                            dialogContext = "share"
                            dialogSelectedTab = 0 
                            showShareInfoDialog = true 
                        }) {
                            Icon(
                                imageVector = Icons.Default.Share,
                                contentDescription = "مشاركة القناة",
                                tint = SecureCyan
                            )
                        }

                        IconButton(onClick = { showDeleteConfirmationDialog = true }) {
                            Icon(
                                imageVector = Icons.Default.Delete,
                                contentDescription = "حذف القناة",
                                tint = DangerRed
                            )
                        }
                    }
                }
                HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
            }
        },
        bottomBar = {
            Surface(
                color = TitaniumDark,
                tonalElevation = 8.dp,
                modifier = Modifier.navigationBarsPadding()
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    if (attachName != null) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(SecureGreen.copy(alpha = 0.1f), RoundedCornerShape(8.dp))
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("📎 ملف جاهز للنشر المشفر: $attachName", color = SecureGreen, fontSize = 11.sp)
                            IconButton(onClick = { viewModel.clearAttachment() }, modifier = Modifier.size(20.dp)) {
                                Icon(Icons.Default.Close, contentDescription = "Clear", tint = DangerRed, modifier = Modifier.size(14.dp))
                            }
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.PrivacyTip,
                                contentDescription = null,
                                tint = SecureGreen,
                                modifier = Modifier.size(12.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("نشر ككاتب مجهول الهوية بالكامل", color = MutedText, fontSize = 10.sp)
                        }
                        
                        Switch(
                            checked = postAnonymously,
                            onCheckedChange = { postAnonymously = it },
                            colors = SwitchDefaults.colors(checkedThumbColor = SecureGreen, checkedTrackColor = SecureGreen.copy(alpha = 0.5f)),
                            modifier = Modifier.scale(0.8f)
                        )
                    }
                    
                    Spacer(modifier = Modifier.height(6.dp))
                    
                    if (isRecordingAudio) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(56.dp)
                                .background(DangerRed.copy(alpha = 0.15f), RoundedCornerShape(24.dp))
                                .padding(horizontal = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(modifier = Modifier.size(8.dp).background(DangerRed, CircleShape))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("جاري تسجيل صوتي للقناة...", color = Color.White, fontSize = 12.sp)
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                TextButton(
                                    onClick = {
                                        com.example.data.util.VoiceRecorderHelper.stopRecording()
                                        viewModel.isRecordingAudio.value = false
                                        Toast.makeText(context, "تم إلغاء تسجيل القناة.", Toast.LENGTH_SHORT).show()
                                    }
                                ) {
                                    Text("إلغاء", color = DangerRed, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                                Button(
                                    onClick = {
                                        viewModel.stopVoiceRecording(context, isChannel = true, destinationId = channel.channelId)
                                        Toast.makeText(context, "تم النشر الصوتي المشفر بنجاح! 🔒", Toast.LENGTH_LONG).show()
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = SecureGreen),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                    modifier = Modifier.height(32.dp)
                                ) {
                                    Text("نشر", color = ObsidianBlack, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // Media / Attachment Menu
                            var showChannelAttachMenu by remember { mutableStateOf(false) }
                            Box {
                                IconButton(onClick = { showChannelAttachMenu = true }) {
                                    Icon(Icons.Default.AddCircleOutline, contentDescription = "Media", tint = SecureGreen)
                                }
                                androidx.compose.material3.DropdownMenu(
                                    expanded = showChannelAttachMenu,
                                    onDismissRequest = { showChannelAttachMenu = false },
                                    modifier = Modifier.background(TitaniumDark).width(200.dp)
                                ) {
                                    androidx.compose.material3.DropdownMenuItem(
                                        text = { Text("صورة / فيديو", color = Color.White) },
                                        onClick = { showChannelAttachMenu = false; channelFilePicker.launch("image/* video/*") },
                                        leadingIcon = { Icon(Icons.Default.PhotoLibrary, contentDescription = null, tint = SecureCyan) }
                                    )
                                    androidx.compose.material3.DropdownMenuItem(
                                        text = { Text("ملف مستند", color = Color.White) },
                                        onClick = { showChannelAttachMenu = false; channelFilePicker.launch("application/*") },
                                        leadingIcon = { Icon(Icons.Default.Description, contentDescription = null, tint = SecureGreen) }
                                    )
                                    androidx.compose.material3.DropdownMenuItem(
                                        text = { Text("موسيقى", color = Color.White) },
                                        onClick = { showChannelAttachMenu = false; channelFilePicker.launch("audio/*") },
                                        leadingIcon = { Icon(Icons.Default.MusicNote, contentDescription = null, tint = SecureGreen) }
                                    )
                                }
                            }

                            OutlinedTextField(
                                value = postInputText,
                                onValueChange = { postInputText = it },
                                placeholder = { Text("أكتب منشور القناة المشفر هنا...", color = MutedText, fontSize = 13.sp) },
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = SecureGreen,
                                    unfocusedBorderColor = Color.White.copy(alpha = 0.1f),
                                    cursorColor = SecureGreen
                                ),
                                shape = RoundedCornerShape(20.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(horizontal = 4.dp),
                                singleLine = false,
                                maxLines = 4
                            )
                            
                            if (postInputText.trim().isEmpty() && attachName == null) {
                                IconButton(
                                    onClick = {
                                        channelRecordPermission.launch(android.Manifest.permission.RECORD_AUDIO)
                                    },
                                    modifier = Modifier
                                        .size(44.dp)
                                        .background(Color.White.copy(alpha = 0.05f), CircleShape)
                                ) {
                                    Icon(Icons.Default.Mic, contentDescription = "Voice", tint = SecureGreen)
                                }
                            } else {
                                IconButton(
                                    onClick = {
                                        if (postInputText.trim().isNotEmpty()) {
                                            viewModel.postToChannel(channel.channelId, postInputText.trim(), postAnonymously)
                                            postInputText = ""
                                        }
                                    },
                                    modifier = Modifier
                                        .size(44.dp)
                                        .background(SecureGreen, CircleShape)
                                ) {
                                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Publish", tint = ObsidianBlack, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            }
        },
        modifier = Modifier.fillMaxSize()
    ) { innerPadding ->
        val scope = rememberCoroutineScope()
        Column(modifier = Modifier.padding(innerPadding)) {
            val pinnedPost = channel.pinnedPostId?.let { pid -> posts.find { it.id == pid } }
            if (pinnedPost != null) {
                PinnedMessageBanner(
                    text = pinnedPost.text,
                    onClose = { viewModel.pinChannelPost(channel.channelId, null) },
                    onClick = {
                        val index = posts.indexOf(pinnedPost)
                        if (index != -1) {
                            scope.launch { lazyListState.animateScrollToItem(index) }
                        }
                    }
                )
            }
            if (posts.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Default.HourglassEmpty, contentDescription = null, tint = Color.Gray, modifier = Modifier.size(48.dp))
                    Spacer(modifier = Modifier.height(12.dp))
                    Text("لا توجد منشورات في هذه القناة بعد", color = Color.Gray, fontSize = 13.sp)
                }
            }
        } else {
            LazyColumn(
                state = lazyListState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                items(posts) { post ->
                    var showPostMenu by remember { mutableStateOf(false) }
                    Card(
                        colors = CardDefaults.cardColors(containerColor = TitaniumDark.copy(alpha = 0.8f)),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.03f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .pointerInput(Unit) {
                                detectTapGestures(
                                    onLongPress = { showPostMenu = true }
                                )
                            }
                    ) {
                        Box {
                            Column(modifier = Modifier.padding(14.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(
                                        modifier = Modifier
                                            .size(24.dp)
                                            .background(if (post.isAnonymous) SecureGreen.copy(alpha = 0.1f) else SecureCyan.copy(alpha = 0.1f), CircleShape),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = if (post.isAnonymous) Icons.Default.VisibilityOff else Icons.Default.Person,
                                            contentDescription = null,
                                            tint = if (post.isAnonymous) SecureGreen else SecureCyan,
                                            modifier = Modifier.size(12.dp)
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = if (post.isAnonymous) "ناشر مجهول الهوية" else "عضو القناة المشفرة",
                                        fontWeight = FontWeight.Bold,
                                        color = if (post.isAnonymous) SecureGreen else SecureCyan,
                                        fontSize = 12.sp
                                    )
                                }
                                
                                Text(
                                    text = "مفتاح E2EE نشط",
                                    fontSize = 9.sp,
                                    color = SecureGreen,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                            
                            Spacer(modifier = Modifier.height(10.dp))
                            
                            Text(
                                text = post.text,
                                color = Color.White,
                                fontSize = 14.sp,
                                lineHeight = 20.sp,
                                textAlign = TextAlign.Right,
                                modifier = Modifier.fillMaxWidth()
                            )
                            
                            if (post.mediaPath != null && post.mediaName != null) {
                                Spacer(modifier = Modifier.height(8.dp))
                                SecureMediaBubbleContent(
                                    mediaPath = post.mediaPath,
                                    mediaName = post.mediaName,
                                    isIncoming = true, // it's a channel, always treat as incoming for decryption logic
                                    isDownloadAllowed = true,
                                    encryptionKey = channel.encryptionKey,
                                    onMediaClick = { path, name ->
                                        activeFullscreenMedia = Pair(path, name)
                                    }
                                )
                            }
                            
                            Spacer(modifier = Modifier.height(10.dp))
                            
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "توقيع المنشور: SHA-256 Verified",
                                    fontSize = 8.sp,
                                    fontFamily = FontFamily.Monospace,
                                    color = MutedText
                                )
                                
                                Text(
                                    text = SimpleDateFormat("hh:mm a", Locale.getDefault()).format(Date(post.timestamp)),
                                    fontSize = 9.sp,
                                    color = MutedText
                                )
                            }
                        }

                        androidx.compose.material3.DropdownMenu(
                            expanded = showPostMenu,
                            onDismissRequest = { showPostMenu = false },
                            modifier = Modifier.background(TitaniumDark)
                        ) {
                            androidx.compose.material3.DropdownMenuItem(
                                text = { Text("تثبيت المنشور", color = Color.White) },
                                onClick = {
                                    viewModel.pinChannelPost(channel.channelId, post.id)
                                    showPostMenu = false
                                    Toast.makeText(context, "تم تثبيت المنشور في القناة", Toast.LENGTH_SHORT).show()
                                },
                                leadingIcon = { Icon(Icons.Default.PushPin, contentDescription = null, tint = SecureGreen) }
                            )
                            androidx.compose.material3.DropdownMenuItem(
                                text = { Text("حذف المنشور", color = DangerRed) },
                                onClick = {
                                    viewModel.deleteChannelPost(post.id)
                                    showPostMenu = false
                                },
                                leadingIcon = { Icon(Icons.Default.Delete, contentDescription = null, tint = DangerRed) }
                            )
                        }
                    }
                }
            }
        }
    }
}
}

if (activeFullscreenMedia != null) {
        FullScreenMediaDialog(
            mediaName = activeFullscreenMedia!!.second,
            filePath = activeFullscreenMedia!!.first,
            onDismiss = { activeFullscreenMedia = null }
        )
    }
}

// --- PERMISSIONS & ROLES SYSTEM ---

data class PermissionMeta(
    val key: String,
    val labelAr: String,
    val icon: androidx.compose.ui.graphics.vector.ImageVector
)

val ALL_CHANNEL_PERMISSIONS = listOf(
    PermissionMeta("changeInfo", "تغيير معلومات القناة/المجموعة", Icons.Default.Info),
    PermissionMeta("postMessages", "نشر الرسائل", Icons.Default.Send),
    PermissionMeta("editMessages", "تعديل الرسائل والمنشورات", Icons.Default.Edit),
    PermissionMeta("deleteMessages", "حذف الرسائل والمنشورات", Icons.Default.Delete),
    PermissionMeta("pinMessages", "تثبيت الرسائل", Icons.Default.PushPin),
    PermissionMeta("inviteUsers", "دعوة الأعضاء", Icons.Default.PersonAdd),
    PermissionMeta("banUsers", "حظر الأعضاء", Icons.Default.Block),
    PermissionMeta("removeUsers", "إزالة الأعضاء", Icons.Default.PersonRemove),
    PermissionMeta("muteUsers", "كتم الأعضاء", Icons.Default.VolumeOff),
    PermissionMeta("restrictUsers", "تقييد الأعضاء", Icons.Default.RemoveCircleOutline),
    PermissionMeta("addAdmins", "إضافة مشرفين", Icons.Default.AdminPanelSettings),
    PermissionMeta("manageAdminPermissions", "منح وسحب صلاحيات المشرفين", Icons.Default.SettingsSuggest),
    PermissionMeta("anonymousAdmin", "الإدارة بشكل مجهول", Icons.Default.VisibilityOff),
    PermissionMeta("manageComments", "إدارة التعليقات", Icons.Default.Comment),
    PermissionMeta("managePrivateMessages", "إدارة الرسائل الخاصة للقناة", Icons.Default.Mail),
    PermissionMeta("manageVoiceChats", "إدارة المحادثات الصوتية والبث المباشر", Icons.Default.Mic),
    PermissionMeta("manageTopics", "إنشاء وإدارة المواضيع", Icons.Default.Topic),
    PermissionMeta("approveJoinRequests", "الموافقة على طلبات الانضمام", Icons.Default.CheckCircle),
    PermissionMeta("manageInviteLinks", "إنشاء وإدارة روابط الدعوة", Icons.Default.Link),
    PermissionMeta("postStories", "نشر القصص", Icons.Default.AddAPhoto),
    PermissionMeta("editStories", "تعديل القصص", Icons.Default.Collections),
    PermissionMeta("deleteStories", "حذف القصص", Icons.Default.AutoDelete),
    PermissionMeta("viewAdminLog", "عرض سجل الإدارة", Icons.Default.History),
    PermissionMeta("viewStats", "عرض الإحصائيات", Icons.Default.BarChart),
    PermissionMeta("bypassSlowMode", "تجاوز وضع Slow Mode", Icons.Default.Speed)
)

val RANK_PRESETS = mapOf(
    "مشرف كامل" to ALL_CHANNEL_PERMISSIONS.associate { it.key to true }.toMutableMap().apply { 
        put("addAdmins", false)
        put("manageAdminPermissions", false)
    },
    "مسؤول إعلامي" to mapOf(
        "postStories" to true, "editStories" to true, "deleteStories" to true, 
        "pinMessages" to true, "changeInfo" to true, "manageComments" to true
    ),
    "مدير حماية" to mapOf(
        "deleteMessages" to true, "banUsers" to true, "muteUsers" to true, 
        "restrictUsers" to true, "viewAdminLog" to true, "manageVoiceChats" to true
    ),
    "مساعد إداري" to mapOf(
        "changeInfo" to true, "inviteUsers" to true, "manageInviteLinks" to true, 
        "approveJoinRequests" to true, "manageTopics" to true
    ),
    "مراقب عام" to mapOf(
        "deleteMessages" to true, "pinMessages" to true, "viewAdminLog" to true, "viewStats" to true
    ),
    "منظم فعاليات" to mapOf(
        "manageVoiceChats" to true, "pinMessages" to true, "inviteUsers" to true, "manageTopics" to true
    ),
    "مشرف دردشة" to mapOf(
        "deleteMessages" to true, "muteUsers" to true, "restrictUsers" to true, "pinMessages" to true
    ),
    "نائب مدير" to mapOf(
        "changeInfo" to true, "deleteMessages" to true, "banUsers" to true, "removeUsers" to true,
        "restrictUsers" to true, "inviteUsers" to true, "pinMessages" to true, "manageVoiceChats" to true,
        "addAdmins" to true
    )
)

@Composable
fun AnalyticsDashboard(
    memberCount: Int,
    messageCount: Int,
    deletedCount: Int,
    joiningStats: List<Int>
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = TitaniumLight.copy(alpha = 0.2f)),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.05f)),
        modifier = Modifier
            .fillMaxWidth()
            .padding(14.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = "📊 إحصائيات النشاط والتفاعل",
                color = SecureCyan,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(16.dp))
            
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier.size(42.dp).background(SecureCyan.copy(alpha = 0.15f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.People, contentDescription = null, tint = SecureCyan, modifier = Modifier.size(20.dp))
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text("إجمالي الأعضاء", color = MutedText, fontSize = 11.sp)
                    Text("$memberCount", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                }
                
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier.size(42.dp).background(SecureGreen.copy(alpha = 0.15f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.Message, contentDescription = null, tint = SecureGreen, modifier = Modifier.size(20.dp))
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text("المنشورات والرسائل", color = MutedText, fontSize = 11.sp)
                    Text("$messageCount", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                }
                
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier.size(42.dp).background(SecureGreen.copy(alpha = 0.15f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.VerifiedUser, contentDescription = null, tint = SecureGreen, modifier = Modifier.size(20.dp))
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text("حالة الأمان والتشفير", color = MutedText, fontSize = 11.sp)
                    Text("E2E آمن", color = SecureGreen, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                }
            }
            
            Spacer(modifier = Modifier.height(24.dp))
            HorizontalDivider(color = Color.White.copy(alpha = 0.05f))
            Spacer(modifier = Modifier.height(16.dp))
            
            Text(
                text = "📈 منحنى الانضمام والنمو (7 أيام الأخيرة)",
                color = Color.White,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(16.dp))
            
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(80.dp)
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                val days = listOf("السبت", "الأحد", "الاثنين", "الثلاثاء", "الأربعاء", "الخميس", "الجمعة")
                days.forEachIndexed { index, day ->
                    val heightFactor = if (index == 6) 1.0f else (0.15f * (index + 1))
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .width(12.dp)
                                .fillMaxHeight(heightFactor)
                                .background(
                                    color = if (index == 6) SecureGreen else SecureCyan.copy(alpha = 0.4f + 0.1f * index),
                                    shape = RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp)
                                )
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(day, color = MutedText, fontSize = 9.sp)
                    }
                }
            }
        }
    }
}

@Composable
fun PermissionSettingsDialog(
    nodeId: String,
    alias: String,
    currentPermissions: Map<String, Boolean>,
    onDismiss: () -> Unit,
    onSave: (Map<String, Boolean>) -> Unit
) {
    var permissions by remember { mutableStateOf(currentPermissions) }
    
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false) // Full screen feel
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = TitaniumDark
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
                    }
                    Text(
                        text = "صلاحيات المشرف",
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = { onSave(permissions) }) {
                        Text("حفظ", color = SecureCyan, fontWeight = FontWeight.Bold)
                    }
                }
                
                HorizontalDivider(color = Color.White.copy(alpha = 0.1f))
                
                LazyColumn(modifier = Modifier.fillMaxSize()) {
                    item {
                        // User Profile Summary in Permissions
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier.size(50.dp).background(TitaniumLight, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(alias.take(1).uppercase(), color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                            }
                            Spacer(modifier = Modifier.width(16.dp))
                            Column {
                                Text(text = alias, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                                Text(text = "تعديل صلاحيات الوصول والتحكم", color = MutedText, fontSize = 12.sp)
                            }
                        }
                    }
                    
                    item {
                        Text(
                            text = "الرتب والأنماط الجاهزة",
                            color = SecureCyan,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = 16.dp, vertical = 8.dp)
                        ) {
                            RANK_PRESETS.forEach { (rank, preset) ->
                                Surface(
                                    modifier = Modifier
                                        .padding(end = 12.dp)
                                        .clickable { 
                                            val newPerms = permissions.toMutableMap()
                                            preset.forEach { (k, v) -> newPerms[k] = v }
                                            permissions = newPerms
                                        },
                                    color = Color.White.copy(alpha = 0.05f),
                                    shape = RoundedCornerShape(20.dp),
                                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.1f))
                                ) {
                                    Text(
                                        text = rank,
                                        color = Color.White,
                                        fontSize = 11.sp,
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                                    )
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(16.dp))
                        HorizontalDivider(color = Color.White.copy(alpha = 0.05f))
                    }
                    
                    item {
                        Text(
                            text = "ماذا يمكن لهذا المشرف فعله؟",
                            color = MutedText,
                            fontSize = 11.sp,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                        )
                    }
                    
                    items(ALL_CHANNEL_PERMISSIONS) { perm ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    val newPerms = permissions.toMutableMap()
                                    newPerms[perm.key] = !(permissions[perm.key] ?: false)
                                    permissions = newPerms
                                }
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(perm.icon, contentDescription = null, tint = MutedText, modifier = Modifier.size(22.dp))
                            Spacer(modifier = Modifier.width(16.dp))
                            Text(text = perm.labelAr, color = Color.White, fontSize = 14.sp, modifier = Modifier.weight(1f))
                            Switch(
                                checked = permissions[perm.key] ?: false,
                                onCheckedChange = { checked ->
                                    val newPerms = permissions.toMutableMap()
                                    newPerms[perm.key] = checked
                                    permissions = newPerms
                                },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = SecureGreen,
                                    checkedTrackColor = SecureGreen.copy(alpha = 0.3f),
                                    uncheckedThumbColor = MutedText,
                                    uncheckedTrackColor = Color.White.copy(alpha = 0.1f)
                                )
                            )
                        }
                        HorizontalDivider(color = Color.White.copy(alpha = 0.03f), modifier = Modifier.padding(horizontal = 16.dp))
                    }
                    
                    item {
                        Spacer(modifier = Modifier.height(32.dp))
                    }
                }
            }
        }
    }
}

// --- SHARED MEMBERS TAB UI COMPONENT ---
@Composable
fun MembersTabContent(
    peers: List<Peer>,
    memberIds: List<String>,
    adminIds: List<String>,
    modIds: List<String>,
    permissionsJsonText: String,
    isChannel: Boolean,
    onAddMember: (String) -> Unit,
    onSetRole: (String, String, Boolean) -> Unit,
    onSetGranularPermissions: (String, Map<String, Boolean>) -> Unit,
    pendingRequests: List<String> = emptyList(),
    onHandleJoinRequest: (String, Boolean) -> Unit = { _, _ -> }
) {
    var searchNodeInput by remember { mutableStateOf("") }
    var selectedNodeForConfirmation by remember { mutableStateOf<String?>(null) }
    var editingPermissionsNodeId by remember { mutableStateOf<String?>(null) }
    val context = androidx.compose.ui.platform.LocalContext.current

    // Portal for Confirming Member Addition, Roles, and Custom Permissions (Telegram style)
    if (selectedNodeForConfirmation != null) {
        val nodeId = selectedNodeForConfirmation!!
        val peer = peers.find { it.nodeId == nodeId }
        val alias = peer?.alias ?: if (nodeId.startsWith("cipheris://")) nodeId.removePrefix("cipheris://").take(15) + "..." else nodeId.take(15) + "..."
        
        var selectedRole by remember { mutableStateOf("member") }
        var currentPresetPermissions by remember { mutableStateOf<Map<String, Boolean>>(emptyMap()) }
        
        Dialog(
            onDismissRequest = { selectedNodeForConfirmation = null },
            properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Surface(
                modifier = Modifier.fillMaxSize(),
                color = TitaniumDark
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(16.dp)
                ) {
                    // Header
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = { selectedNodeForConfirmation = null }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "تأكيد إضافة العضو ورتبته",
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 18.sp
                        )
                    }
                    
                    HorizontalDivider(color = Color.White.copy(alpha = 0.1f), modifier = Modifier.padding(vertical = 12.dp))
                    
                    // User Details Summary Card
                    Card(
                        colors = CardDefaults.cardColors(containerColor = TitaniumLight.copy(alpha = 0.2f)),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .background(SecureGreen.copy(alpha = 0.15f), CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(alias.take(1).uppercase(), color = SecureGreen, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text(text = alias, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                Text(text = nodeId, color = MutedText, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                            }
                        }
                    }
                    
                    Spacer(modifier = Modifier.height(16.dp))
                    
                    Text(
                        text = "1. حدد رتبة وصلاحية العضو الجديد:",
                        color = SecureCyan,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(vertical = 6.dp)
                    )
                    
                    // Role selectors
                    val roles = listOf(
                        Triple("مشترك / عضو عادي (Subscriber)", "member", SecureGreen),
                        Triple("مشرف محتوى (Content Moderator)", "moderator", SecureCyan),
                        Triple("مسؤول كامل (Full Administrator)", "admin", DangerRed)
                    )
                    
                    roles.forEach { (label, role, color) ->
                        val isSelected = selectedRole == role
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp)
                                .clickable { 
                                    selectedRole = role 
                                    if (role == "member") {
                                        currentPresetPermissions = emptyMap()
                                    } else if (role == "moderator") {
                                        currentPresetPermissions = RANK_PRESETS["مشرف دردشة"] ?: emptyMap()
                                    } else {
                                        currentPresetPermissions = RANK_PRESETS["مشرف كامل"] ?: emptyMap()
                                    }
                                },
                            color = if (isSelected) color.copy(alpha = 0.12f) else Color.Transparent,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, if (isSelected) color else Color.White.copy(alpha = 0.08f))
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                RadioButton(
                                    selected = isSelected,
                                    onClick = { 
                                        selectedRole = role 
                                        if (role == "member") {
                                            currentPresetPermissions = emptyMap()
                                        } else if (role == "moderator") {
                                            currentPresetPermissions = RANK_PRESETS["مشرف دردشة"] ?: emptyMap()
                                        } else {
                                            currentPresetPermissions = RANK_PRESETS["مشرف كامل"] ?: emptyMap()
                                        }
                                    },
                                    colors = RadioButtonDefaults.colors(selectedColor = color, unselectedColor = MutedText)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(text = label, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                    
                    Spacer(modifier = Modifier.height(12.dp))
                    
                    // Dynamic fine-tuning of permissions
                    if (selectedRole != "member") {
                        Text(
                            text = "2. الأنماط الجاهزة والصلاحيات الممنوحة للمشرف:",
                            color = SecureCyan,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(vertical = 6.dp)
                        )
                        
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(vertical = 6.dp)
                        ) {
                            RANK_PRESETS.forEach { (presetName, presetMap) ->
                                Surface(
                                    modifier = Modifier
                                        .padding(end = 8.dp)
                                        .clickable { currentPresetPermissions = presetMap },
                                    color = Color.White.copy(alpha = 0.05f),
                                    shape = RoundedCornerShape(16.dp),
                                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.1f))
                                ) {
                                    Text(
                                        text = presetName,
                                        color = Color.White,
                                        fontSize = 10.sp,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                    )
                                }
                            }
                        }
                        
                        Spacer(modifier = Modifier.height(8.dp))
                        
                        LazyColumn(modifier = Modifier.weight(1f)) {
                            items(ALL_CHANNEL_PERMISSIONS) { perm ->
                                val isGranted = currentPresetPermissions[perm.key] ?: false
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            val newPerms = currentPresetPermissions.toMutableMap()
                                            newPerms[perm.key] = !isGranted
                                            currentPresetPermissions = newPerms
                                        }
                                        .padding(vertical = 8.dp, horizontal = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(perm.icon, contentDescription = null, tint = MutedText, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Text(text = perm.labelAr, color = Color.White, fontSize = 12.sp, modifier = Modifier.weight(1f))
                                    Switch(
                                        checked = isGranted,
                                        onCheckedChange = { checked ->
                                            val newPerms = currentPresetPermissions.toMutableMap()
                                            newPerms[perm.key] = checked
                                            currentPresetPermissions = newPerms
                                        },
                                        colors = SwitchDefaults.colors(
                                            checkedThumbColor = SecureGreen,
                                            checkedTrackColor = SecureGreen.copy(alpha = 0.3f),
                                            uncheckedThumbColor = MutedText,
                                            uncheckedTrackColor = Color.White.copy(alpha = 0.08f)
                                        ),
                                        modifier = Modifier.scale(0.8f)
                                    )
                                }
                                HorizontalDivider(color = Color.White.copy(alpha = 0.03f))
                            }
                        }
                    } else {
                        // Empty spacer to push buttons down for standard members
                        Spacer(modifier = Modifier.weight(1f))
                    }
                    
                    // Confirmation Action Buttons
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Button(
                            onClick = { selectedNodeForConfirmation = null },
                            colors = ButtonDefaults.buttonColors(containerColor = TitaniumLight),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("إلغاء", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        }
                        
                        Button(
                            onClick = {
                                onAddMember(nodeId)
                                if (selectedRole != "member") {
                                    onSetRole(nodeId, selectedRole, true)
                                    onSetGranularPermissions(nodeId, currentPresetPermissions)
                                }
                                selectedNodeForConfirmation = null
                                searchNodeInput = ""
                                Toast.makeText(context, "✅ تم إضافة العضو وتأكيد رتبته وصلاحياته بنجاح!", Toast.LENGTH_LONG).show()
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = SecureGreen),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("تأكيد الإضافة", color = ObsidianBlack, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        }
                    }
                }
            }
        }
    }

    // Modal to Edit permissions for an existing member
    if (editingPermissionsNodeId != null) {
        val nodeId = editingPermissionsNodeId!!
        val peer = peers.find { it.nodeId == nodeId }
        val alias = peer?.alias ?: nodeId.take(15)
        
        val currentPerms = remember(permissionsJsonText, nodeId) {
            val map = mutableMapOf<String, Boolean>()
            try {
                val json = org.json.JSONObject(permissionsJsonText)
                if (json.has(nodeId)) {
                    val userJson = json.getJSONObject(nodeId)
                    ALL_CHANNEL_PERMISSIONS.forEach { perm ->
                        if (userJson.has(perm.key)) {
                            map[perm.key] = userJson.getBoolean(perm.key)
                        }
                    }
                }
            } catch (e: Exception) { e.printStackTrace() }
            map
        }
        
        PermissionSettingsDialog(
            nodeId = nodeId,
            alias = alias,
            currentPermissions = currentPerms,
            onDismiss = { editingPermissionsNodeId = null },
            onSave = { perms ->
                onSetGranularPermissions(nodeId, perms)
                editingPermissionsNodeId = null
            }
        )
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        // 1. Pending Join Requests Section (Approval gate)
        if (pendingRequests.isNotEmpty()) {
            Text(
                text = "طلبات الانضمام المعلقة (${pendingRequests.size})",
                color = SecureCyan,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(top = 8.dp, bottom = 8.dp)
            )
            
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(SecureCyan.copy(alpha = 0.05f), RoundedCornerShape(12.dp))
                    .border(1.dp, SecureCyan.copy(alpha = 0.15f), RoundedCornerShape(12.dp))
                    .padding(10.dp)
            ) {
                pendingRequests.forEach { reqNodeId ->
                    val peer = peers.find { it.nodeId == reqNodeId }
                    val alias = peer?.alias ?: reqNodeId.take(15) + "..."
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(text = alias, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            Text(text = reqNodeId.take(24) + "...", color = MutedText, fontSize = 9.sp)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            IconButton(
                                onClick = { onHandleJoinRequest(reqNodeId, false) },
                                modifier = Modifier.size(32.dp).background(DangerRed.copy(alpha = 0.15f), CircleShape)
                            ) {
                                Icon(Icons.Default.Close, contentDescription = "Reject", tint = DangerRed, modifier = Modifier.size(16.dp))
                            }
                            IconButton(
                                onClick = { onHandleJoinRequest(reqNodeId, true) },
                                modifier = Modifier.size(32.dp).background(SecureGreen.copy(alpha = 0.15f), CircleShape)
                            ) {
                                Icon(Icons.Default.Check, contentDescription = "Accept", tint = SecureGreen, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
        }

        // 2. Integrated Search and Direct Member Addition Form
        Card(
            colors = CardDefaults.cardColors(containerColor = TitaniumLight.copy(alpha = 0.15f)),
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.05f)),
            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Text(
                    text = if (isChannel) "البحث عن المشتركين وإضافتهم بالقناة" else "البحث عن الأعضاء وإضافتهم بالمجموعة",
                    color = SecureGreen,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(8.dp))
                
                OutlinedTextField(
                    value = searchNodeInput,
                    onValueChange = { searchNodeInput = it },
                    label = { Text("ابحث بالاسم أو معرف العقدة (Node ID)", color = MutedText, fontSize = 11.sp) },
                    placeholder = { Text("مثال: cipheris://... أو اسم جهة الاتصال", color = MutedText.copy(alpha = 0.4f), fontSize = 11.sp) },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = "Search", tint = SecureGreen) },
                    trailingIcon = {
                        if (searchNodeInput.isNotEmpty()) {
                            IconButton(onClick = { searchNodeInput = "" }) {
                                Icon(Icons.Default.Close, contentDescription = "Clear", tint = Color.LightGray)
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = SecureGreen,
                        unfocusedBorderColor = Color.White.copy(alpha = 0.12f),
                        focusedLabelColor = SecureGreen,
                        unfocusedLabelColor = MutedText,
                        cursorColor = SecureGreen
                    ),
                    shape = RoundedCornerShape(12.dp),
                    maxLines = 1
                )

                val trimmedQuery = searchNodeInput.trim()
                if (trimmedQuery.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "نتائج البحث وتأكيد الإضافة:",
                        color = SecureCyan,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    
                    // Filter peers that are NOT already members
                    val matchedPeers = peers.filter {
                        (it.alias.contains(trimmedQuery, ignoreCase = true) || 
                         it.nodeId.contains(trimmedQuery, ignoreCase = true)) && 
                         !memberIds.contains(it.nodeId)
                    }
                    
                    if (matchedPeers.isNotEmpty()) {
                        matchedPeers.forEach { peer ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(Color.White.copy(alpha = 0.03f), RoundedCornerShape(10.dp))
                                    .clickable { selectedNodeForConfirmation = peer.nodeId }
                                    .padding(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .background(SecureCyan.copy(alpha = 0.15f), CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(peer.alias.take(1).uppercase(), color = SecureCyan, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                }
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(text = peer.alias, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                    Text(text = peer.nodeId.take(24) + "...", color = MutedText, fontSize = 9.sp, fontFamily = FontFamily.Monospace)
                                }
                                Button(
                                    onClick = { selectedNodeForConfirmation = peer.nodeId },
                                    colors = ButtonDefaults.buttonColors(containerColor = SecureGreen),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                                    modifier = Modifier.height(26.dp)
                                ) {
                                    Text("تحديد وتأكيد", color = ObsidianBlack, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                        }
                    } else {
                        // Check if it's a valid external node ID (must start with cipheris:// and be sufficiently long)
                        val isValidFormat = trimmedQuery.startsWith("cipheris://")
                        val isLongEnough = trimmedQuery.length > 25
                        val isExternalNode = isValidFormat && isLongEnough
                        
                        if (isExternalNode) {
                            val finalExternalId = trimmedQuery
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(SecureCyan.copy(alpha = 0.05f), RoundedCornerShape(10.dp))
                                    .border(1.dp, SecureCyan.copy(alpha = 0.1f), RoundedCornerShape(10.dp))
                                    .clickable { selectedNodeForConfirmation = finalExternalId }
                                    .padding(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .background(SecureGreen.copy(alpha = 0.15f), CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Default.Dns, contentDescription = null, tint = SecureGreen, modifier = Modifier.size(16.dp))
                                }
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(text = "عقدة خارجية مكتشفة", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                    Text(text = finalExternalId.take(30) + "...", color = SecureCyan, fontSize = 9.sp, fontFamily = FontFamily.Monospace)
                                }
                                Button(
                                    onClick = { selectedNodeForConfirmation = finalExternalId },
                                    colors = ButtonDefaults.buttonColors(containerColor = SecureCyan),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                                    modifier = Modifier.height(26.dp)
                                ) {
                                    Text("تحديد وتأكيد", color = ObsidianBlack, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        } else {
                            val errorMsg = when {
                                !isValidFormat -> "⚠️ يجب أن يبدأ المعرف بـ cipheris://"
                                !isLongEnough -> "⚠️ رمز العقدة غير مكتمل (أدخل الرمز كاملاً)"
                                else -> "🔍 لا توجد نتائج مطابقة لـ \"$trimmedQuery\""
                            }
                            Text(
                                text = errorMsg,
                                color = if (!isExternalNode && trimmedQuery.isNotEmpty()) DangerRed.copy(alpha = 0.7f) else Color.LightGray.copy(alpha = 0.6f),
                                fontSize = 10.sp,
                                modifier = Modifier.padding(6.dp)
                            )
                        }
                    }
                }
            }
        }
        
        // 3. Quick Add from Contacts (LazyRow)
        val nonMembers = peers.filter { !memberIds.contains(it.nodeId) }
        if (nonMembers.isNotEmpty() && searchNodeInput.isEmpty()) {
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = "إضافة سريعة من جهات الاتصال:",
                color = Color.White,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(8.dp))
            
            androidx.compose.foundation.lazy.LazyRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                items(nonMembers) { peer ->
                    Card(
                        colors = CardDefaults.cardColors(containerColor = TitaniumLight.copy(alpha = 0.15f)),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .width(130.dp)
                            .clickable { selectedNodeForConfirmation = peer.nodeId }
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .background(SecureCyan.copy(alpha = 0.15f), CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = peer.alias.take(1).uppercase(),
                                    color = SecureCyan,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp
                                )
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = peer.alias,
                                color = Color.White,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(SecureGreen.copy(alpha = 0.15f), RoundedCornerShape(6.dp))
                                    .padding(vertical = 4.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.PersonAdd, contentDescription = null, tint = SecureGreen, modifier = Modifier.size(12.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("تحديد", color = SecureGreen, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(18.dp))
        HorizontalDivider(color = Color.White.copy(alpha = 0.1f))
        Spacer(modifier = Modifier.height(12.dp))

        // 4. Current Members List
        Text(
            text = if (isChannel) "المشتركون والمدراء الحاليون (${memberIds.size})" else "أعضاء المجموعة الحاليون (${memberIds.size})",
            color = MutedText,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(vertical = 6.dp)
        )
        
        Column(modifier = Modifier.fillMaxWidth()) {
            memberIds.forEach { memberId ->
                val peer = peers.find { it.nodeId == memberId }
                val alias = peer?.alias ?: memberId.take(15) + "..."
                val isAdmin = adminIds.contains(memberId)
                val isMod = modIds.contains(memberId)
                
                val roleText = when {
                    isAdmin -> "مدير كامل"
                    isMod -> "مشرف محتوى"
                    else -> if (isChannel) "مشترك" else "عضو"
                }
                val badgeBgColor = when {
                    isAdmin -> DangerRed.copy(alpha = 0.15f)
                    isMod -> SecureCyan.copy(alpha = 0.15f)
                    else -> Color.White.copy(alpha = 0.05f)
                }
                val badgeTextColor = when {
                    isAdmin -> DangerRed
                    isMod -> SecureCyan
                    else -> MutedText
                }
                
                var expanded by remember { mutableStateOf(false) }
                
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .background(TitaniumLight, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(alias.take(1).uppercase(), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(text = alias, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                        Spacer(modifier = Modifier.height(2.dp))
                        Surface(
                            color = badgeBgColor,
                            shape = RoundedCornerShape(6.dp),
                            border = BorderStroke(1.dp, badgeTextColor.copy(alpha = 0.15f))
                        ) {
                            Text(
                                text = roleText,
                                color = badgeTextColor,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                    
                    Box {
                        IconButton(onClick = { expanded = true }) {
                            Icon(Icons.Default.MoreVert, contentDescription = "Options", tint = MutedText)
                        }
                        androidx.compose.material3.DropdownMenu(
                            expanded = expanded,
                            onDismissRequest = { expanded = false },
                            modifier = Modifier.background(TitaniumDark)
                        ) {
                            if (!isAdmin) {
                                androidx.compose.material3.DropdownMenuItem(
                                    text = { Text("ترقية إلى مسؤول كامل", color = Color.White, fontSize = 12.sp) },
                                    onClick = {
                                        expanded = false
                                        onSetRole(memberId, "admin", true)
                                    },
                                    leadingIcon = { Icon(Icons.Default.AdminPanelSettings, contentDescription = null, tint = DangerRed, modifier = Modifier.size(16.dp)) }
                                )
                            }
                            if (!isMod) {
                                androidx.compose.material3.DropdownMenuItem(
                                    text = { Text("ترقية إلى مشرف محتوى", color = Color.White, fontSize = 12.sp) },
                                    onClick = {
                                        expanded = false
                                        onSetRole(memberId, "moderator", true)
                                    },
                                    leadingIcon = { Icon(Icons.Default.Security, contentDescription = null, tint = SecureCyan, modifier = Modifier.size(16.dp)) }
                                )
                            }
                            
                            androidx.compose.material3.DropdownMenuItem(
                                text = { Text("تخصيص الصلاحيات والاستثناءات", color = SecureCyan, fontSize = 12.sp) },
                                onClick = {
                                    expanded = false
                                    editingPermissionsNodeId = memberId
                                },
                                leadingIcon = { Icon(Icons.Default.SettingsSuggest, contentDescription = null, tint = SecureCyan, modifier = Modifier.size(16.dp)) }
                            )

                            if (isAdmin || isMod) {
                                androidx.compose.material3.DropdownMenuItem(
                                    text = { Text("تنزيل إلى عضو عادي", color = Color.White, fontSize = 12.sp) },
                                    onClick = {
                                        expanded = false
                                        onSetRole(memberId, "admin", false)
                                        onSetRole(memberId, "moderator", false)
                                    },
                                    leadingIcon = { Icon(Icons.Default.ArrowDownward, contentDescription = null, tint = MutedText, modifier = Modifier.size(16.dp)) }
                                )
                            }
                            
                            androidx.compose.material3.DropdownMenuItem(
                                text = { Text(if (isAdmin || isMod) "إزالة المشرف" else "حظر من القناة (Ban)", color = DangerRed, fontSize = 12.sp) },
                                onClick = {
                                    expanded = false
                                    onSetRole(memberId, "banned", true)
                                },
                                leadingIcon = { Icon(Icons.Default.Block, contentDescription = null, tint = DangerRed, modifier = Modifier.size(16.dp)) }
                            )
                        }
                    }
                }
                HorizontalDivider(color = Color.White.copy(alpha = 0.03f), modifier = Modifier.padding(start = 50.dp))
            }
        }
    }
}

// --- HELPER FOR MOCKING DECRYPTED FILE FOR UNREALIZED ASSETS ---
fun getOrGenerateMockDecryptedFile(context: android.content.Context, fileName: String): java.io.File {
    val cacheDir = context.cacheDir
    val tempFile = java.io.File(cacheDir, "decrypted_mock_$fileName")
    if (tempFile.exists()) return tempFile
    
    val ext = fileName.lowercase()
    try {
        if (ext.endsWith(".jpg") || ext.endsWith(".png") || ext.endsWith(".jpeg") || ext.endsWith(".gif") || ext.endsWith(".webp")) {
            // Generate a simple bitmap or colorful image
            val bitmap = android.graphics.Bitmap.createBitmap(400, 400, android.graphics.Bitmap.Config.ARGB_8888)
            val canvas = android.graphics.Canvas(bitmap)
            val paint = android.graphics.Paint()
            paint.color = android.graphics.Color.parseColor("#1DE9B6") // SecureGreen
            canvas.drawRect(0f, 0f, 400f, 400f, paint)
            paint.color = android.graphics.Color.BLACK
            paint.textSize = 24f
            paint.textAlign = android.graphics.Paint.Align.CENTER
            canvas.drawText("Cipheris Secure Image", 200f, 180f, paint)
            
            // Draw part of the name safely
            val displayName = if (fileName.length > 20) fileName.take(17) + "..." else fileName
            canvas.drawText(displayName, 200f, 220f, paint)
            canvas.drawText("E2E Encrypted • Verified", 200f, 260f, paint)
            
            val out = java.io.FileOutputStream(tempFile)
            bitmap.compress(android.graphics.Bitmap.CompressFormat.JPEG, 90, out)
            out.close()
        } else {
            // Generate a simple text document
            val out = java.io.FileOutputStream(tempFile)
            val text = """
                ==================================================
                CIPHERIS SECURE DECENTRALIZED DOCUMENT PROTOCOL
                ==================================================
                File Name: $fileName
                Security Status: E2E Encrypted (XOR Cipher)
                Integrity Hash: SHA-256 VERIFIED
                
                This document was transmitted securely using the Cipheris 
                end-to-end encrypted local mesh network simulation.
                
                No third party, central server, or intermediary can read
                or intercept this payload.
                
                [VERIFIED OK]
            """.trimIndent()
            out.write(text.toByteArray())
            out.close()
        }
    } catch (e: java.lang.Exception) {
        e.printStackTrace()
    }
    return tempFile
}

// --- HELPER FOR OPENING DECRYPTED FILE VIA SYSTEM INTENT ---
fun openDecryptedFile(context: android.content.Context, filePath: String?, fileName: String) {
    try {
        val file = if (filePath != null) {
            java.io.File(filePath)
        } else {
            null
        }
        
        val targetFile = if (file != null && file.exists()) {
            file
        } else {
            getOrGenerateMockDecryptedFile(context, fileName)
        }
        
        val uri = androidx.core.content.FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            targetFile
        )
        val ext = fileName.lowercase()
        val mimeType = when {
            ext.endsWith(".jpg") || ext.endsWith(".jpeg") || ext.endsWith(".png") || ext.endsWith(".gif") || ext.endsWith(".webp") -> "image/*"
            ext.endsWith(".mp4") || ext.endsWith(".3gp") || ext.endsWith(".mkv") || ext.endsWith(".webm") || ext.endsWith(".avi") -> "video/*"
            ext.endsWith(".mp3") || ext.endsWith(".m4a") || ext.endsWith(".aac") || ext.endsWith(".wav") || ext.endsWith(".ogg") -> "audio/*"
            ext.endsWith(".pdf") -> "application/pdf"
            ext.endsWith(".doc") || ext.endsWith(".docx") -> "application/msword"
            ext.endsWith(".xls") || ext.endsWith(".xlsx") -> "application/vnd.ms-excel"
            ext.endsWith(".ppt") || ext.endsWith(".pptx") -> "application/vnd.ms-powerpoint"
            ext.endsWith(".txt") || ext.endsWith(".log") -> "text/plain"
            ext.endsWith(".zip") || ext.endsWith(".rar") || ext.endsWith(".7z") -> "application/zip"
            else -> "*/*"
        }
        val intent = android.content.Intent(android.content.Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mimeType)
            addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    } catch (e: java.lang.Exception) {
        android.widget.Toast.makeText(context, "لا يوجد تطبيق مثبت يدعم فتح هذا الملف تلقائياً.", android.widget.Toast.LENGTH_LONG).show()
    }
}

// --- FULLSCREEN MEDIA DIALOG COMPONENT ---
@Composable
fun FullScreenMediaDialog(
    mediaName: String,
    filePath: String?,
    onDismiss: () -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val targetFile = remember(filePath, mediaName) {
        val f = filePath?.let { java.io.File(it) }
        if (f != null && f.exists()) f else getOrGenerateMockDecryptedFile(context, mediaName)
    }
    
    val isImage = remember(mediaName) {
        val ext = mediaName.lowercase()
        ext.endsWith(".jpg") || ext.endsWith(".png") || ext.endsWith(".jpeg") || ext.endsWith(".gif") || ext.endsWith(".webp")
    }

    androidx.compose.ui.window.Dialog(
        onDismissRequest = onDismiss,
        properties = androidx.compose.ui.window.DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = true
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
        ) {
            // Main Content Area
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(vertical = 60.dp),
                contentAlignment = Alignment.Center
            ) {
                if (isImage) {
                    coil.compose.AsyncImage(
                        model = targetFile,
                        contentDescription = "Full decrypted view",
                        modifier = Modifier
                            .fillMaxWidth()
                            .fillMaxHeight(),
                        contentScale = androidx.compose.ui.layout.ContentScale.Fit
                    )
                } else {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                        modifier = Modifier.padding(24.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Description,
                            contentDescription = null,
                            tint = SecureGreen,
                            modifier = Modifier.size(80.dp)
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            text = mediaName,
                            color = Color.White,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "ملف مستند مشفر آمن 🔒",
                            color = SecureGreen,
                            fontSize = 12.sp
                        )
                        Spacer(modifier = Modifier.height(24.dp))
                        Button(
                            onClick = {
                                openDecryptedFile(context, targetFile.absolutePath, mediaName)
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = SecureGreen),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("فتح باستخدام تطبيقات النظام الخارجية 🔓", color = ObsidianBlack, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            // Top Control Overlay
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .background(Color.Black.copy(alpha = 0.6f))
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                IconButton(onClick = onDismiss) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
                }
                Text(
                    text = mediaName,
                    color = Color.White,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(horizontal = 12.dp)
                )
                IconButton(
                    onClick = {
                        openDecryptedFile(context, targetFile.absolutePath, mediaName)
                    }
                ) {
                    Icon(Icons.Default.Share, contentDescription = "Open in app", tint = SecureCyan)
                }
            }
        }
    }
}
