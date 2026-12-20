package com.youssef.teb.data

/** YouTube wants the network to prove it is not a bot before it hands out streams. */
class PlaybackBlockedException(val report: String = "") :
    Exception("يوتيوب طلب التحقق من الشبكة. جرّب شبكة أخرى (بيانات الهاتف أو Wi-Fi آخر) ثم أعد المحاولة.")

/** The video itself cannot be played right now (private, removed, region, live not started). */
class PlaybackUnavailableException(val report: String = "") :
    Exception("هذا الفيديو غير متاح للتشغيل الآن. جرّب فيديو آخر.")
