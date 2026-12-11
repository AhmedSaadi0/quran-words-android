# خطة معالجة تحذيرات Play Console للعرض من الحافة إلى الحافة وإقرار خدمة المقدمة

> التاريخ: 2026-12-11 · الحالة: مسودة للمراجعة · الإصدار: 0.8.3 (versionCode 11)
> النطاق: التحذيران الظاهرَان على الإصدار 10 (0.8.2)، وخطأ إقرار صلاحيات خدمة المقدمة الناتج عن خدمة تنزيل قاعدة البيانات.

---

## الخلاصة

- التطبيق يستخدم العرض من الحافة إلى الحافة أصلًا: الاستدعاء `enableEdgeToEdge()` موجود في `MainActivity` منذ أول commit، لكن R8 يحذف الرمز من الـ DEX أثناء الدمج (inlining)، فلا يجد فحص Play Console ما يتعرّف عليه.
- تحذير واجهات API المهجورة (deprecated) مصدره مكتبة AndroidX نفسها (دعم API الأقدم من 35) إضافة إلى سطر واحد في كودنا. لا يمكن إزالته بالكامل دون التخلي عن `enableEdgeToEdge()` نفسها، وهذا ما لا نوصي به.
- الإصلاحات الحقيقية: إضافة احتياطي شريط التنقل السفلي في شاشات المحفوظات والإعداد وقائمة الجذور، وحذف استدعاء `navigationBarColor` الخاص بنا، وإضافة قاعدة R8 تُبقي رمز `enableEdgeToEdge` ظاهرًا، ثم التحقق برفع AAB جديد.
- خدمة المقدمة مسموحة: النوع `dataSync` هو الصحيح لتنزيل يبدأه المستخدم. المطلوب تعبئة إقرار في Play Console وفيديو قصير مرة واحدة. لا حاجة لتغيير الكود ولا للترحيل إلى `DownloadManager` الآن.

---

## ١) السبب الجذري والدليل من المستودع

### ١.١ التطبيق يفعّل النمط بالفعل

- الاستدعاء موجود في الملف `app/src/main/java/com/quranwords/MainActivity.kt` في السطر 32، وهو موجود منذ أول commit في المستودع (`b9bca3f`) وما زال موجودًا على الرأس الحالي (`a0449b8`).

### ١.٢ محرّك R8 يحذف رمز التفعيل من الـ DEX

- بناء الإصدار يستخدم R8 لأن الخيار `isMinifyEnabled = true` مفعّل في `app/build.gradle.kts` السطر 51.
- فحصنا الحزمة المبنية `app/release/app-release.aab` (versionCode 11)، فوجدنا أن جدول نصوص الـ DEX لا يحتوي على الرمز `enableEdgeToEdge` ولا على `EdgeToEdge.enable` إطلاقًا.
- ملف `BUNDLE-METADATA/com.android.tools.build.obfuscation/proguard.map` داخل الحزمة يحتوي على إطارات الدمج (inline frames) التي تثبت أن الاستدعاء دُمج داخل `MainActivity.onCreate`.
- بقيت فئة `androidx.activity.EdgeToEdge` في الـ DEX بحقليها `DefaultLightScrim` و`DefaultDarkScrim` فقط، وحُذفت دالة `enable` منها.

### ١.٣ ما زالت الـ DEX تشير إليه (هدف فحص الـ API المهجورة)

- في `androidx.activity.EdgeToEdgeApi23.setUp`: استدعاء `Window.setStatusBarColor` و`Window.setNavigationBarColor`.
- في `androidx.activity.EdgeToEdgeApi26.setUp`: الاستدعاء نفسه.
- في `androidx.activity.EdgeToEdgeApi29.setUp`: الاستدعاء نفسه مع ضبط التباين.
- في `androidx.activity.EdgeToEdgeApi28.adjustLayoutInDisplayCutoutMode`: ضبط `LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES`.
- في `androidx.core.view.WindowCompat` (تطبيقا `Api30Impl` و`Api35Impl`): استدعاء `Window.setDecorFitsSystemWindows`.
- في كودنا: `com.quranwords.ui.theme.SystemBarsKt.applySystemBarAppearance` يستدعي `Window.setNavigationBarColor` عندما يكون إصدار Android أقل من 26.

كل مواضع `EdgeToEdgeApi*` هي كود توافق داخلي في AndroidX لإصدارات API 23–29، ويبقى موجودًا في الحزمة لأن الاختيار بين التطبيقات يتم وقت التشغيل حسب `SDK_INT`، حتى لو كان الجهاز يعمل بـ Android 15 فلا يُنفَّذ منه شيء.

### ١.٤ كيف يقيّم Play Console هذه الأمور

- التحذير ناتج عن فحص ثابت (static) للحزمة المرفوعة، وليس عن سلوك التطبيق وقت التشغيل.
- بلاغ Google رقم 477270486 يوضح أن Play Console يرفع علمًا على `SHORT_EDGES` و`setStatusBarColor` و`setNavigationBarColor` حتى عندما تكون داخل AndroidX ومحمية بفحص `SDK_INT` ولا تُنفَّذ على Android 15.
- ردّ Google في البلاغ نفسه (يونيو 2026) قال إن الحالة أُصلحت على جانب Play Console، لكن تطبيقات كثيرة ما زالت ترى التحذير على أحدث إصدارات AndroidX.
- تحذير «قد لا يظهر العرض من الحافة إلى الحافة لكل المستخدمين» هو نتيجة عدم عثور الفحص على استدعاء التفعيل الموصى به. تطبيق Flutter عانى الأمر نفسه، وأكّد فريق Flutter أن التحذير لا يؤثر على المستخدمين، وأن إضافة الاستدعاء هي ما يزيله، بينما يبقى تحذير الـ API المهجورة من كود المكتبات.
- الخلاصة: الكود موجود لكن R8 أزال رمزه، فلا يراه الفحص. أما تحذير الـ API المهجورة فلا يمكن إزالته بالكامل ما دامت `enableEdgeToEdge()` مستخدمة، لأن هدفها هو التوافق مع الإصدارات الأقدم من 35.

### ١.٥ ثغرات حقيقية في التعامل مع الحواف (تُصلح بغض النظر عن التحذيرات)

الشاشات غير الرئيسية (التي يختفي عندها شريط التنقل السفلي في `AppNavigation`) تضبط `contentWindowInsets = WindowInsets(0, 0, 0, 0)` ولا تضيف أي احتياطي لشريط التنقل:

- في `ui/bookmarks/BookmarksScreen.kt` السطر 74: المسافة السفلية للقائمة 16dp فقط، بينما شريط التنقل حوالي 24–48dp.
- في `ui/setup/DatabaseSetupScreen.kt` السطر 67: المسافة السفلية 20dp فقط.
- في `ui/roots/detail/RootDetailScreen.kt` السطر 80: قوائم التبويبات تنتهي بمسافة 24dp، والرأس يعالج شريط الحالة فقط.

المقارنة: شاشة `SettingsScreen` تستخدم `navigationBarsPadding()` بالفعل، وشاشة `WordAyatScreen` تعتمد على احتياطي `Scaffold` الافتراضي، والشاشات الرئيسية (الرئيسية وفهرس السور والجذور والبحث والدليل) تقع فوق شريط التنقل السفلي في `AppNavigation`. قارئ السور بنمط الغمر (24dp و8dp) تصميم مقصود، ولذلك لا نغيّره في هذه الخطة.

### ١.٦ خدمة المقدمة

- خدمة التنزيل هي `DatabaseDownloadService` بنوع `foregroundServiceType="dataSync"`، ومعلنة في `AndroidManifest.xml` مع الصلاحيات `FOREGROUND_SERVICE` و`FOREGROUND_SERVICE_DATA_SYNC` و`POST_NOTIFICATIONS`.
- سياسة Play Console الخاصة بصلاحيات خدمة المقدمة تدرج النوع `TYPE_DATA_SYNC` وحالة الاستخدام «Network transfer: Upload or download» كحالة صحيحة يبدأها المستخدم.
- نص متطلب الفيديو في السياسة هو: «Show a user-initiating an upload, download, data sync, or server side processing». أي أن المطلوب تصوير المستخدم وهو يبدأ التنزيل، وهذا متوفر عندنا.
- الخطأ الظاهر هو إقرار مطلوب لم يُعبَّأ، وليس مخالفة سياسة.
- توصي Google باستخدام مهام نقل البيانات التي يبدأها المستخدم على API 34 وما فوق، لكن النوع `dataSync` يبقى مسموحًا وهو الأنسب لتنزيل ملف بحجم 118 ميجابايت مع `minSdk 24`.

---

## ٢) النهج المختار

- نُبقي `enableEdgeToEdge()` من مكتبة activity 1.10.1. لا نستبدلها بضبط يدوي عبر `setDecorFitsSystemWindows`، لأن هذا الأخير نفسه مهجور ومعطّل على API 35، ويفقدنا طبقات الحماية (scrims) على الإصدارات الأقدم، ولن يزيل تحذير المكتبة.
- نجعل التفعيل مرئيًا للفحص الثابت: قاعدة R8 واحدة تُبقي فئة `androidx.activity.EdgeToEdge`، وبالتالي يبقى استدعاء `enable` ظاهرًا في الـ DEX. هذه هي الفروق الوحيدة التي نتحكم بها بين حزمتنا وحزمة تنجح في فحص «قد لا يظهر». نتحقق برفع AAB جديد، ونحذف القاعدة إن لم يتغيّر شيء.
- نحذف استدعاء `window.navigationBarColor` الخاص بنا عند API أقل من 26، لأنه زائد: `enableEdgeToEdge()` تضبط أصلًا طبقة داكنة (darkScrim) خلف الأيقونات البيضاء على API 23–25.
- نُصلح ثغرات الحواف الحقيقية في الشاشات الثلاث غير الرئيسية بجعل `Scaffold` يستهلك `WindowInsets.navigationBars`.
- لا نطارد تحذير الـ API المهجورة الداخلي في AndroidX. نوثّقه في سجل القرارات كإنذار كاذب معروف من Play Console. التطبيق سليم وقت التشغيل، وإزالته تتطلب حذف واجهة التفعيل الموصى بها والتضحية بالعرض من الحافة إلى الحافة على API 24–34.
- خدمة المقدمة: نُبقي `dataSync` ونعبّئ الإقرار والفيديو في Play Console، بدون تغيير كود. نُبقي الترحيل إلى `DownloadManager` كخيار مستقبلي منفصل.

---

## ٣) الملفات المتأثرة

- نعدّل `app/src/main/java/com/quranwords/ui/theme/SystemBars.kt` (حذف فرع API أقل من 26).
- نعدّل `app/src/main/java/com/quranwords/ui/bookmarks/BookmarksScreen.kt` (سطر واحد).
- نعدّل `app/src/main/java/com/quranwords/ui/setup/DatabaseSetupScreen.kt` (سطر واحد).
- نعدّل `app/src/main/java/com/quranwords/ui/roots/detail/RootDetailScreen.kt` (سطر واحد).
- نعدّل `app/proguard-rules.pro` (قاعدة R8 مع تعليق يوضح السبب).
- نحدّث `AGENTS.md` بإضافة القرار رقم 58 في سجل القرارات.
- لا تغييرات في الاعتماديات، ولا ملفات جديدة داخل `app/src/main`.

---

## ٤) خطوات التنفيذ

### ٤.١ حذف كتابة لون شريط التنقل الخاصة بنا

- في `SystemBars.kt` نحذف الفرع الذي يضبط `window.navigationBarColor` عندما يكون `SDK_INT < O`، ونحذف الاستيراد `android.os.Build`.
- نُبقي فقط ضبط `isAppearanceLightStatusBars` و`isAppearanceLightNavigationBars`.
- السبب في الأمان: تطبيق `EdgeToEdgeApi23.setUp` في activity 1.10.1 يضبط `window.navigationBarColor` إلى `navigationBarStyle.darkScrim` على API 23–25، وقيمة `DefaultDarkScrim` هي `0x801b1b1b`، أي خلفية داكنة كافية للأيقونات البيضاء.
- نتحقق بصريًا على محاكي API 24 أو 25 أن الأيقونات ما زالت ظاهرة فوق سطح التطبيق الفاتح.

### ٤.٢ إبقاء رمز التفعيل الموصى به عبر R8

- نضيف في نهاية `app/proguard-rules.pro` القاعدة التالية:

```proguard
-keep class androidx.activity.EdgeToEdge { *; }
```

- نضيف فوقها تعليقًا عربيًا يوضح أن Play Console يفحص الـ DEX بحثًا عن استدعاء التفعيل، وأن R8 يدمج الاستدعاء في `MainActivity.onCreate` ويمحو الرمز، وأن هذه القاعدة تُعيده للظهور، وأنها تُحذف إذا لم يعد الفحص يحتاجها.
- بعد إعادة البناء يجب أن يحتوي الـ DEX على `androidx.activity.EdgeToEdge.enable` أو `enable$default`، وأن يستدعيها `MainActivity.onCreate` بدل أن يحتوي جسمها مدمجًا.

### ٤.٣ استهلاك احتياطي شريط التنقل في الشاشات غير الرئيسية

- نغيّر قيمة `contentWindowInsets` في الملفات الثلاثة التالية إلى `WindowInsets.navigationBars` بدل `WindowInsets(0, 0, 0, 0)`:
- في `app/src/main/java/com/quranwords/ui/bookmarks/BookmarksScreen.kt` السطر 74.
- في `app/src/main/java/com/quranwords/ui/setup/DatabaseSetupScreen.kt` السطر 67.
- في `app/src/main/java/com/quranwords/ui/roots/detail/RootDetailScreen.kt` السطر 80.
- بعد التغيير يضمّ `Scaffold` احتياطي الحافة السفلية (والجانبية في الوضع الأفقي) إلى `innerPadding`، وهذه الشاشات تطبّق `innerPadding` على قائمتها أصلًا، وتبقى مسافات المحتوى الحالية 16–24dp فوق ذلك.
- شريط العنوان العلوي (`TopAppBar`) يبقى مسؤولًا عن احتياطي شريط الحالة كما هو.

### ٤.٤ توثيق القرار

- نضيف في `AGENTS.md` القسم 20 (سجل القرارات) قرارًا جديدًا برقم 58 وبنفس صيغة القرارات 54–57.
- مضمون القرار: التطبيق يستدعي `enableEdgeToEdge()`، وR8 أخفى الرمز من الفحص الثابت في Play Console، فأضفنا قاعدة إبقاء؛ ومراجع الـ API المهجورة داخل AndroidX إنذار كاذب موثّق ولا نكسر التطبيق لأجله؛ وأصلحنا ثغرات الحواف في الشاشات غير الرئيسية.
- مضمون القرار لخدمة المقدمة: تنزيل `dataSync` الذي يبدأه المستخدم حالة صحيحة، ونُعلنها في Play Console مع فيديو، ونؤجل الترحيل إلى `DownloadManager`.

### ٤.٥ إقرار خدمة المقدمة في Play Console (بدون كود)

- المسار: Play Console ثم App content ثم Foreground Service Permissions (رابط الخطأ في لوحة الإصدار يوصل إلى الصفحة نفسها).
- نجيب «نعم، التطبيق يستخدم صلاحيات خدمة المقدمة».
- نختار النوع `dataSync` (`TYPE_DATA_SYNC`).
- نختار حالة الاستخدام «Network transfer: Upload or download».
- نكتب الوصف التالي بالإنجليزية (جاهز للنسخ):

> The app is a fully offline Quran dictionary. The user taps “Download database” on the setup/settings screen to fetch a ~118 MB zip from the project’s GitHub release, verify its SHA-256, extract it, and atomically install the offline database. The dataSync foreground service keeps this user-initiated transfer alive if the user leaves the screen and shows progress/cancel notifications. If deferred, the database stays unavailable and the setup screen waits; if interrupted, the partial file is deleted and the user can retry, with no data corruption because installation is atomic.

- نرفع فيديو غير عام على YouTube (أو رابط Drive عام) مدته دقيقتان أو أقل، ويُظهر الخطوات التالية:
- الدقيقة 0:00 — شاشة الإعداد بلا قاعدة بيانات (تثبيت جديد أو حذف القاعدة من الإعدادات).
- الدقيقة 0:10 — الضغط على زر «تحميل قاعدة البيانات» ثم ظهور إشعار التقدم.
- الدقيقة 0:25 — الضغط على زر الرئيسية (تطبيق في الخلفية) مع بقاء الإشعار، ثم العودة إلى التطبيق واستمرار التقدم.
- الدقيقة 1:00 — اكتمال التنزيل، ثم فتح سورة وجذر مع تفعيل وضع الطيران لإثبات العمل دون إنترنت.
- نُظهر أيضًا زر الإلغاء في الإشعار إن كانت الخدمة تعرضه.
- بعد الإرسال يختفي الخطأ من لوحة الإصدار بعد مراجعة الإقرار، وهو إقرار على مستوى التطبيق وليس لكل إصدار.

---

## ٥) التحقق

- نشغّل الأوامر التالية يدويًا ونراجع ناتجها (لا يشغّلها الوكيل):

```bash
./gradlew :app:testDebugUnitTest
./gradlew ktlintCheck detekt lintDebug
./gradlew :app:bundleRelease
```

- المصفوفة اليدوية على محاكي أو جهاز:
- على إصدار API 35 مع تنقل بثلاثة أزرار: شاشات المحفوظات والإعداد وقائمة الجذور، ويجب أن يظهر آخر عنصر كاملًا فوق شريط التنقل بدون احتياطي مزدوج في الشاشات الرئيسية.
- على إصدار API 35 مع تنقل بالإيماءات: الشاشات نفسها، ويجب أن يكون آخر عنصر قابلًا للوصول.
- سمة التطبيق داكنة فوق نظام فاتح وفاتحة فوق نظام داكن: أيقونات شريط الحالة وشريط التنقل مقروءة في كل الشاشات، وسلوك القرار 57 بلا تغيير.
- محاكي API 24 أو 25: شريط التنقل داكن بما يكفي للأيقونات البيضاء بعد حذف كتابتنا للون.
- قارئ السور (الوضع الرأسي ووضع الصفحات، والغمر مفعّل وملغى): لا تراجع في إعادة القياس أو الاهتزاز.

- فحص الإصدار (هو التجربة الفعلية):
- نرفع الحزمة الجديدة (versionCode 11) إلى الاختبار الداخلي.
- بعد معالجة Play Console نفتح لوحة الإصدار ثم قسم تجربة المستخدم.
- النتيجة المتوقعة لتحذير «قد لا يظهر العرض من الحافة إلى الحافة لكل المستخدمين»: يختفي إذا جعلت قاعدة الإبقاء التفعيل مرئيًا؛ وإن بقي فنحذف القاعدة في البناء التالي ونوثّق أن التحذير غير قابل للإزالة لهذا التطبيق.
- النتيجة المتوقعة لتحذير «التطبيق يستخدم واجهات API أو معاملات مهجورة»: قد يبقى ويذكر `androidx.activity.EdgeToEdgeApi*`؛ هذا هو الإنذار الكاذب الموثّق، ويجب ألا يظهر أصل `SystemBarsKt` الخاص بنا بعد الآن.
- النتيجة المتوقعة لخطأ خدمة المقدمة: يختفي بعد مراجعة الإقرار.
- نتأكد من أن ملف الـ mapping الجديد يحتوي على `androidx.activity.EdgeToEdge.enable` بعد فك الحزمة وفحص `BUNDLE-METADATA/com.android.tools.build.obfuscation/proguard.map`.

---

## ٦) المخاطر والملاحظات

- قاعدة الإبقاء تجربة عملية على فحص غير موثّق. تكلفتها حوالي 1 كيلوبايت، ولا تغيّر السلوك وقت التشغيل، ويمكن التراجع عنها بسهولة.
- تحذير الـ API المهجورة يأتي من فحص Google لمراجع AndroidX الداخلية. الطريقة الوحيدة لإزالته بالكامل هي التخلي عن `enableEdgeToEdge()` وكتابة النمط يدويًا دون أي مرجع إلى `setStatusBarColor` أو `setDecorFitsSystemWindows` أو `SHORT_EDGES`. هذا يضر بمظهر الإصدارات 24–34 وقد يعيد تحذير «قد لا يظهر»؛ لا نوصي به.
- البديل لخدمة المقدمة إذا رُفض الإقرار مستقبلًا: استبدال نقل التنزيل بـ `DownloadManager` (خدمة نظام، بلا صلاحية خدمة مقدمة وبلا إقرار، وتنجو من قتل العملية) مع الاحتفاظ بمسار فك الضغط والتحقق والتثبيت الحالي. هذه تغيير منفصل وليست جزءًا من هذه الخطة.
- تحذير `libsqlcipher.so` وحجم الصفحة 16 كيلوبايت يخص تطبيقًا آخر: حزمتنا تحتوي فقط على `libandroidx.graphics.path.so` و`libdatastore_shared_counter.so`، ولا تحتوي على SQLCipher.
- لا اختبارات جديدة: التغييرات هي حذف فرع واحد وضبط ثلاثة معاملات `Scaffold`. اختبار `SystemBarsAppearanceTest` الحالي يغطي عقد مظهر الأيقونات ويجب أن يبقى ناجحًا.
