# Security Policy

## الإبلاغ عن ثغرة
لا تفتح Issue عامًّا لثغرة أمنية. استخدم إحدى هذه القنوات:
- **GitHub Security Advisories** (Private): زر `Report a vulnerability` في تبويب Security.
- أو راسل المشرف عبر بريده المسجل على GitHub.

## ما يجب أن ترفقه
- وصف الثغرة وأثرها.
- خطوات إعادة الإنتاج.
- إصدار التطبيق والبيئة (Android / Termux / Supabase).

## نطاق الأمان في المشروع
- مفاتيح API تُخزَّن محليًا عبر `EncryptedSharedPreferences` (`SecureStore`).
- الاتصالات الخارجية تقتصر على HTTPS أو عناوين الجسر المحلي المعتمدة.
- العمليات الحساسة تتطلب تأكيدًا صريحًا من المستخدم.
