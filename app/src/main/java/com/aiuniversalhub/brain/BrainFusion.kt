package com.aiuniversalhub.brain

/** Multi-model orchestration. It does not merge model weights; it compares independent answers. */
class BrainFusion(private val engines: List<FusionEngine>) {
    fun run(prompt:String, maxEngines:Int=3): FusionResult {
        require(prompt.isNotBlank())
        val selected=engines.filter { it.isConfigured() }.take(maxEngines.coerceIn(1,5))
        if(selected.isEmpty()) return FusionResult(emptyList(),"لا يوجد محرك مهيأ. أضف مزوداً ومفتاح API من إعدادات الذكاء الاصطناعي.")
        val answers=selected.map { engine -> runCatching { FusionAnswer(engine.name,engine.answer(prompt)) }.getOrElse { FusionAnswer(engine.name,"تعذر التنفيذ: ${it.message}") } }
        val combined=answers.joinToString("\n\n") { "[${it.engine}]\n${it.text}" }
        return FusionResult(answers,combined)
    }
}
interface FusionEngine { val name:String; fun isConfigured():Boolean; fun answer(prompt:String):String }
data class FusionAnswer(val engine:String,val text:String)
data class FusionResult(val answers:List<FusionAnswer>,val comparison:String)
