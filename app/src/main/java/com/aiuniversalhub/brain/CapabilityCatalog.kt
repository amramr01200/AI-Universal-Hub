package com.aiuniversalhub.brain

data class Capability(val id:String,val titleAr:String,val statusAr:String,val requirementAr:String)
object CapabilityCatalog {
    val all=listOf(
        Capability("master_brain","العقل المركزي","جاهز للتخطيط المحلي","يحتاج ربط محركات AI لتنفيذ المهام المعقدة"),
        Capability("brain_fusion","Brain Fusion","جاهز للتنسيق متعدد النماذج","يحتاج مزودين ومفاتيح API صالحة"),
        Capability("local_memory","الذاكرة المحلية","تعمل على الجهاز","تُخزن المعرفة دون أسرار"),
        Capability("github_scan","مستكشف GitHub","تحليل المستودعات العامة","يحتاج اتصال إنترنت؛ لا ينفذ كوداً تلقائياً"),
        Capability("termux","مركز Termux","مرتبط بوحدة التشغيل الحالية","يتطلب تثبيت Termux وصلاحية RUN_COMMAND"),
        Capability("cloud_pool","مجمع التخزين السحابي","واجهة ربط جاهزة","كل مزود يحتاج OAuth أو API رسمياً"),
        Capability("email_intel","ذكاء البريد","واجهة ربط جاهزة","OAuth وصلاحيات قراءة البريد مطلوبة"),
        Capability("web_ops","إدارة المواقع","واجهة ربط وتجهيز تغييرات","صلاحية الموقع وموافقة قبل النشر"),
        Capability("self_evolution","التطوير الذاتي","مراقبة وتعلم محلي","التغييرات على التطبيق تحتاج اختبارات وإصداراً قابلاً للرجوع")
    )
}
