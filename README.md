# TEB

تطبيق يوتيوب بلا إعلانات لأندرويد — Kotlin + Jetpack Compose، واجهة عربية RTL.

## البناء

    ./gradlew assembleDebug

- JDK 17
- compileSdk / targetSdk 36، minSdk 26
- AGP 8.13.2، Gradle 8.14.9، Kotlin 2.3.21

## الملاحظات التقنية

- استخراج البيانات عبر NewPipe Extractor v0.27.2، مثبت على commit كامل عبر JitPack:
  `com.github.TeamNewPipe:NewPipeExtractor:e76654f392ba369199e9bbbed4fcd846cfc3b10d`
- المشغل: Media3 ExoPlayer، ودمج فيديو DASH + صوت في MergingMediaSource، مع احتياطي الملف المدمج.
- بلا حساب يوتيوب: لا فيد شخصي ولا اشتراكات. الرئيسية = trending الفئات (موسيقى/ألعاب/أفلام/مباشر/بودكاست)، تُجلب من جديد في كل تشغيل بلا كاش.
- إحساس الضغط: صوت + اهتزاز + scale 0.95 بلا ripple (مأخوذ من نزلة).
