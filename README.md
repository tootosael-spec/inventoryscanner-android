# InventoryScanner

تطبيق أندرويد عربي لمسح الباركود وإعداد جرد المنتجات.

## المزايا
- معاينة كاميرا مباشرة عبر CameraX.
- قراءة الباركود محلياً عبر ML Kit.
- محاولة جلب اسم المنتج من Open Food Facts.
- إدخال الكمية وتجميع الكميات المتكررة وحذف الصفوف.
- تصدير ملف XLSX ومشاركته.

## البناء
يتطلب JDK 17 وGradle 8.9 وAndroid SDK:
`gradle assembleDebug`

ينتج APK في:
`app/build/outputs/apk/debug/app-debug.apk`

## APK عبر GitHub Actions
كل push إلى main يشغل سير العمل Android APK. افتح Actions ثم آخر تشغيل ناجح ونزّل Artifact باسم InventoryScanner-debug-apk.

ملاحظة: المنتجات غير الموجودة في Open Food Facts تظهر باسم "منتج غير معروف" ويمكن تحسين إدخال الاسم يدوياً في إصدار لاحق.
