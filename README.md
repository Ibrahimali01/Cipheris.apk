# 🛡️ Cipheris (سيفيرس) - نظام المراسلة اللامركزي والمشفر الفائق
### Next-Generation Sovereign, Encrypted P2P & Mesh Communications Architecture

<div align="center">

![Cipheris Banner](https://img.shields.io/badge/Security-AES--256--GCM%20%7C%20Curve25519-00E676?style=for-the-badge&logo=shield)
![Decentralized](https://img.shields.io/badge/Architecture-P2P%20%7C%20Nostr%20%7C%20Blossom%20%7C%20IPFS-00B0FF?style=for-the-badge&logo=ipfs)
![Platform](https://img.shields.io/badge/Android-Jetpack%20Compose%20%7C%20Kotlin-7C4DFF?style=for-the-badge&logo=android)
![Zero-Knowledge](https://img.shields.io/badge/Privacy-100%25%20Zero--Knowledge%20Local--First-FFAB00?style=for-the-badge)
![Status](https://img.shields.io/badge/Build-Passing-brightgreen?style=for-the-badge)

<p align="center">
  <b>منظومة تواصل سيادية متكاملة ومفتوحة المصدر مصممة للعمل في أصعب الظروف والشبكات المعزولة، مع معمارية لامركزية بالكامل متعددة الطبقات (P2P + Nostr/Blossom + Mesh Gossip Relay) وتشفير عسكري من الطرف إلى الطرف (E2EE).</b>
</p>

[✨ المميزات الرئيسية](#-المميزات-الرئيسية-core-features) •
[🗺️ الخريطة المعمارية](#️-الخريطة-المعمارية-architecture-map) •
[🔐 منظومة التشفير](#-منظومة-التشفير-cryptographic-suite) •
[📡 نقل الملفات اللامركزي](#-نقل-الملفات-والوسائط-اللامركزية-blossom--ipfs) •
[🚀 البدء والتثبيت](#-دليل-التثبيت-والبدء-quickstart) •
[🤝 المساهمة](#-المساهمة-والتطوير-contributing)

---

</div>

---

## 🌟 نظرة عامة (Overview)

**Cipheris** ليس مجرد تطبيق مراسلة تقليدي، بل هو **بروتوكول اتصالات لامركزي مستقل** صُمم لحماية حرية التواصل وخصوصية المستخدمين المطلقة.
يعمل التطبيق بدون أي خوادم مركزية للتحكم أو تجميع البيانات، معتمداً على تمثيل كل هاتف كـ **عقدة مستقلة ذاتية السيادة (Sovereign Node)** قادرة على بث واستقبال الرسائل، تداول الملفات الضخمة، والتحقق من الهويات الرقمية بطريقة صفرية المعرفة (**Zero-Knowledge**).

---

## 🗺️ الخريطة المعمارية (Architecture Map)

```
                               ┌──────────────────────────────────────────────┐
                               │             📱 Cipheris Client Node          │
                               │  (Jetpack Compose + Clean MVVM + Room DB)    │
                               └──────────────────────┬───────────────────────┘
                                                      │
                         ┌────────────────────────────┼────────────────────────────┐
                         │                            │                            │
                         ▼                            ▼                            ▼
            ┌─────────────────────────┐  ┌─────────────────────────┐  ┌─────────────────────────┐
            │   🔒 Cryptographic Core │  │  📡 Hybrid Transport    │  │  📁 Safe Storage Engine │
            │  • Curve25519 Key Exch. │  │  • Nostr NIP-01 Relay   │  │  • AES-256-GCM at Rest  │
            │  • AES-256-GCM / HMAC   │  │  • Direct P2P Channel   │  │  • In-Memory RAM Player │
            │  • Double-Ratchet Style │  │  • Blossom Blob CDN     │  │  • Zero Cache Leakage   │
            │  • Ed25519 Signatures   │  │  • Gossip Node Mesh     │  │  • Secure Sandbox App   │
            └────────────┬────────────┘  └────────────┬────────────┘  └────────────┬────────────┘
                         │                            │                            │
                         └────────────────────────────┼────────────────────────────┘
                                                      │
                                                      ▼
                       ┌─────────────────────────────────────────────────────────────┐
                       │                   🌐 Decentralized Fabric                    │
                       │   [Nostr Relays] ⟷ [Blossom CDN] ⟷ [P2P Peers] ⟷ [IPFS]    │
                       └─────────────────────────────────────────────────────────────┘
```

---

## ✨ المميزات الرئيسية (Core Features)

### 💬 1. المراسلة الفردية والمجموعات والقنوات (Chats, Groups & Channels)
* 🔒 **محادثات مباشرة (1-on-1 Direct Chats):** اتصال مباشر ومتبادل بين العقد مع مفاتيح مشتقة فريدة لكل محادثة وصندوق تسليم مخصص `cipheris_inbox_<nodeId>`.
* 👥 **مجموعات مشفرة لا مركزية (Encrypted Groups):** تدار المجموعة بدون خادم مركزي، مع تقنية الترحيل المزدوج (**Dual-Path Gossip Relay**) التي تبث الرسائل لموضوع المجموعة وتوزع نسخاً مشفرة في صناديق الأعضاء لضمان وصول الرسالة فوراً.
* 📢 **قنوات البث المفتوحة والمشفرة (Broadcast Channels):** قنوات عامة وخاصة تتيح نشر المحتوى والملفات مع نظام صلاحيات للمالك والمشرفين والمحررين موثق رقمياً.
* ⏳ **مؤقت التدمير الذاتي (Self-Destruct Messages):** حذف فيزيائي للرسائل والوسائط بعد انقضاء الوقت المحدد من جميع الأطراف.

---

### 📡 2. المحرك الهجين لنقل الوسائط والملفات (Smart Hybrid Blossom / P2P Transmission)
* 🌸 **دعم مصفوفة خوادم Blossom & Nostr Relays:** رفع وتنزيل الملفات والوسائط ككتل ثنائية مشفرة بالكامل (Blobs) مع التحقق من سلامة البيانات عبر بصمة **SHA-256**.
* ⚡ **نقل مباشر من نظير إلى نظير (Direct P2P Sockets):** تبادل الملفات والبيانات الحساسة مباشرة عبر اتصالات P2P مشفرة دون الحاجة لوسطاء.
* 📦 **تقطيع الكتل والتحميل الموازي (Chunked Parallel Streams):** إرسال واستقبال الملفات الضخمة كحزم مجزأة لضمان استقرار الإرسال حتى في أسوأ حالات الشبكة.
* 🔗 **روابط عميقة مخصصة (`cipheris://`):** مشاركة الروابط والانضمام للمجموعات والقنوات وتثبيت العقد بلمسة واحدة مع نافذة تأكيد أمنية ذكية.

---

### 📂 3. عارض الملفات والمستندات المشفرة المدمج (Secure Sandbox File Viewer)
* 📑 **عارض ملفات PDF مدمج:** تصفح المستندات وتكبيرها والبحث فيها محلياً دون تسريب أي صفحات للقرص العام.
* 💻 **مستعرض الأكواد البرمجية (Syntax Highlighter):** قراءة وتلوين الشيفرات البرمجية للغات متعددة (Kotlin, Java, Python, C++, HTML, JS, JSON).
* 🗜️ **مستكشف الأرشيف (ZIP / RAR Viewer):** استعراض محتويات الملفات المضغوطة وفك محتوياتها مؤقتاً بأمان.
* 🎵 **مشغلات وسائط متقدمة (Native Audio & Video Players):** مشغل صوتي تفاعلي مع موجة ترددية ومشغل فيديو عالي الدقة مع أدوات تحكم سريعة (5 ثوانٍ تقديم/ترجيع).
* 🔍 **محلل الطبقات الثنائية (Hex & Strings Inspector):** فحص البيانات الثنائية واستخراج النصوص الداخلية من أي ملف مشبوه للتحقق الأمني.
* 📲 **تثبيت التطبيقات (Direct APK Installer):** إمكانية مشاركة وتثبيت تطبيقات الأندرويد مباشرة عبر `FileProvider` رسمي وآمن.

---

### 🛡️ 4. واجهة مستخدم سيادية ومريحة (Polished Sovereign UI)
* 🎨 **تصميم مظلم فائق الأناقة (Titanium & Obsidian Dark Theme):** ألوان مريحة للعين مع إبراز لحالة الأمان بالأخضر الزمردي (`#00E676`) والسيان السيبراني (`#00E5FF`).
* 📶 **أيقونة مراقب الاتصال الذكية (Smart Network Status):** فحص مستمر لجودة الشبكة وسرعة الاستجابة (Latency / Ping) مدمجة في الشريط العلوي بنقرة واحدة لعرض تفاصيل العقد.
* 🔙 **نظام الخروج والرجوع الآمن (Smart Back Navigation & Exit Confirmation):** حماية من الخروج غير المقصود ونافذة تأكيد للحفاظ على الجلسات المشفرة.
* 🚫 **منع التلصص وتصوير الشاشة (`FLAG_SECURE`):** حظر لقطات الشاشة وتسجيل الفيديو على الأجهزة لمنع تسريب المحادثات.

---

## 🔐 منظومة التشفير (Cryptographic Suite)

| الطبقة / الغرض | الخوارزمية المستخدمة | الوصف الفني |
| :--- | :--- | :--- |
| **تشفير الرسائل الفورية** | `Curve25519 + AES-256-GCM` | تشفير تام من النهاية إلى النهاية (E2EE) بمفاتيح فريدة لكل طرف |
| **تشفير الملفات والوسائط** | `XOR Dynamic Stream + AES-GCM` | تعمية فورية لتدفق البايتات قبل لمس القرص أو الإرسال للشبكة |
| **التحقق من سلامة البيانات** | `SHA-256 Checksum` | منع التلاعب بالبيانات وضمان مطابقة الملفات 100% |
| **التوقيعات الرقمية** | `Ed25519 Signatures` | إثبات ملكية العقدة والمصادقة على هوية ناشري القنوات والمجموعات |
| **التخزين المشفر في الراحة** | `Android EncryptedSharedPreferences & Room` | حفظ إعدادات المحفظة والهوية محلياً بمفاتيح أجهزة الأمان (Keystore) |

---

## 📁 هيكلية المشروع البرمجية (Project Structure)

```
app/src/main/java/com/example/
├── MainActivity.kt                      # نقطة الدخول الرئيسية وإدارة النوافذ والـ Intent
├── data/
│   ├── decentralized/
│   │   ├── SmartHybridTransmissionEngine.kt # محرك النقل الهجين بين Blossom و P2P
│   │   ├── NostrBlossomRelayService.kt      # خدمات الترحيل عبر مصفوفة Nostr
│   │   ├── DirectP2PChannelService.kt       # الاتصال المباشر عبر السوكيت بين الأجهزة
│   │   ├── IpfsChunkingService.kt           # تقطيع الكتل الثنائية وإدارتها
│   │   └── DecentralizedModels.kt           # نماذج البيانات والقياسات اللاسلكية
│   ├── local/
│   │   ├── AppDatabase.kt                   # قاعدة بيانات Room المحلية
│   │   ├── ChatDao.kt                       # واجهة الاستعلامات والعمليات المحلية
│   │   └── ChatEntities.kt                  # جداول الرسائل والعقد والمجموعات والقنوات
│   ├── repository/
│   │   └── ChatRepository.kt                # مستودع إدارة البيانات والربط اللامركزي
│   └── util/
│       ├── FileEncryptor.kt                 # محرك التشفير وتدوير المفاتيح
│       └── IdentityCryptoUtil.kt            # توليد الهويات والمفاتيح العامة والخاصة
└── ui/
    ├── screens/
    │   ├── ChatScreens.kt                   # الشاشات التفاعلية للمحادثات والقنوات والمجموعات
    │   ├── DocumentViewer.kt                # عارض المستندات وملفات الأكواد و PDF
    │   └── BarcodeScanner.kt                # ماسح ومولد الرموز الشريطية و QR
    ├── theme/
    │   ├── Color.kt                         # لوحة الألوان السيادية
    │   └── Theme.kt                         # سمة Material Design 3 المخصصة
    └── viewmodel/
        └── ChatViewModel.kt                 # إدارة الحالة والمنطق البرمجي (StateFlow)
```

---

## 🚀 دليل التثبيت والبدء (Quickstart)

### المتطلبات الأساسية
* نظام تشغيل **Android 8.0 (API 26)** أو أحدث.
* بيئة تطوير **Android Studio Ladybug (2024.2+)** أو أحدث.
* حزمة تطوير جافا **JDK 17**.

### خطوات البناء والتشغيل
1. **استنساخ المستودع:**
   ```bash
   git clone https://github.com/your-username/Cipheris.git
   cd Cipheris
   ```
2. **مزامنة الحزم والاعتمادات:**
   افتح المشروع في Android Studio، ودع Gradle ينهي عملية المزامنة التلقائية.
3. **توليد حزمة التثبيت (APK):**
   ```bash
   ./gradlew assembleDebug
   ```
   ستجد ملف الـ APK الناتج في المسار:
   `app/build/outputs/apk/debug/app-debug.apk`

---

## 🤝 المساهمة والتطوير (Contributing)

نرحب بكافة المساهمات من مجتمع المطورين ومهندسي الأمن السيبراني:
1. قم بعمل **Fork** للمشروع.
2. أنشئ فرعاً لميزتك الجديدة: `git checkout -b feature/DecentralizedFeature`.
3. قم بعمل Commit واضح للتعديلات: `git commit -m 'Add support for dynamic P2P chunk routing'`.
4. ارفع الفرع الخاص بك: `git push origin feature/DecentralizedFeature`.
5. افتح **Pull Request** ووضح ما تم تنفيذه بالتفصيل.

---

## 📄 الترخيص (License)

هذا المشروع مرخص تحت رخصة **MIT License** - يمنحك الحرية الكاملة في الاستخدام والتطوير والتوزيع مع الحفاظ على حقوق الملكية المفتوحة.

<div align="center">
  <sub>تم تطوير وصياغة هذا النظام لضمان السيادة الرقمية والحرية المطلقة للتواصل الآمن 🛡️✨</sub>
</div>
