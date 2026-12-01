package com.aiuniversalhub.brain

import com.aiuniversalhub.brain.KnowledgeItem

/** Plans tasks and delegates only to explicitly registered capabilities. */
class MasterBrain(private val memory: HubKnowledgeStore, private val tools: List<BrainTool> = emptyList()) {
    fun plan(request: String): BrainPlan {
        require(request.isNotBlank()) { "اكتب المهمة أولاً" }
        val text=request.trim()
        val steps=when {
            text.contains("github",true) || text.contains("مستودع",true) -> listOf("تحليل رابط المستودع وملفات README والاعتماديات", "تقييم توافق Android وTermux والموارد", "عرض تقرير وخطة تنفيذ قبل أي تعديل")
            text.contains("termux",true) || text.contains("تيرمكس",true) -> listOf("التحقق من وجود Termux والصلاحيات", "اختيار أمر مسموح ومحدد", "طلب موافقة منفصلة قبل أوامر التثبيت أو التغيير", "تنفيذ ومراجعة النتيجة")
            text.contains("نموذج",true) || text.contains("model",true) || text.contains("ai",true) -> listOf("تحديد نوع المهمة والقدرات المطلوبة", "اختيار مزود/نموذج متاح وفق التكلفة والخصوصية", "مقارنة النتائج عند تفعيل Brain Fusion", "حفظ الدروس المستفادة")
            text.contains("موقع",true) || text.contains("website",true) -> listOf("تحديد الموقع ووسيلة الوصول المصرح بها", "فحص الملفات أو API المتاحة", "اقتراح التغييرات واختبارها", "طلب موافقة قبل النشر الخارجي")
            else -> listOf("فهم الهدف والقيود", "استرجاع المعرفة السابقة ذات الصلة", "اختيار الأدوات والنماذج المناسبة", "تنفيذ الخطوات المسموح بها", "التحقق من النتيجة وحفظ الدروس")
        }
        val context=memory.search(text,8)
        return BrainPlan(text,steps,context,tools.map { it.id })
    }
    fun executeLocal(plan: BrainPlan): List<ToolExecution> = plan.steps.map { step ->
        val matching=tools.firstOrNull { it.canHandle(step) }
        if(matching==null) ToolExecution(step,false,"لا توجد أداة مسجلة لهذه الخطوة؛ لم يتم تنفيذ إجراء خارجي.")
        else matching.execute(step)
    }
    fun record(plan:BrainPlan,status:String,result:String) {
        memory.saveRun(plan.request,status,plan.steps.joinToString("\n"),result)
        memory.audit("master_brain", "plan_${status}", plan.request, status, result)
    }
}
data class BrainPlan(val request:String,val steps:List<String>,val relevantMemory:List<KnowledgeItem>,val registeredTools:List<String>)
data class ToolExecution(val step:String,val success:Boolean,val message:String)
interface BrainTool { val id:String; fun canHandle(step:String):Boolean; fun execute(step:String):ToolExecution }
